/*
 * Copyright 2012-2025 CodeLibs Project and the Others.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language
 * governing permissions and limitations under the License.
 */
package org.codelibs.fess.helper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.timer.TimeoutManager;
import org.codelibs.core.timer.TimeoutTask;
import org.codelibs.curl.CurlResponse;
import org.codelibs.fess.exception.FessSystemException;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/**
 * Helper for inter-instance coordination via OpenSearch.
 * Provides heartbeat registration, distributed operation locking, registration of running jobs, and event notification
 * to prevent concurrent execution of maintenance operations across multiple Fess instances.
 */
public class CoordinatorHelper {

    private static final Logger logger = LogManager.getLogger(CoordinatorHelper.class);

    private static final String INDEX_NAME = "fess_config.coordinator";

    private static final String TYPE_HEARTBEAT = "heartbeat";

    private static final String TYPE_OPERATION = "operation";

    private static final String TYPE_EVENT = "event";

    private static final String TYPE_JOB = "job";

    private static final String STATUS_ACTIVE = "active";

    private static final String STATUS_RUNNING = "running";

    private static final String TARGET_ALL = "*";

    private static final int MAX_RUNNING_JOBS = 1000;

    /**
     * The connect and read timeout of the requests that the poll loop, or a job, waits for. The poll does not run
     * again until it returns, so a request that gets no answer must end.
     */
    private static final int REQUEST_TIMEOUT = 10 * 1000;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String instanceId;

    private TimeoutTask pollTask;

    private long lastEventCheckTime;

    private final Map<String, List<Consumer<EventInfo>>> eventHandlers = new ConcurrentHashMap<>();

    /** The leases held by this instance. */
    private final Set<String> leases = ConcurrentHashMap.newKeySet();

    /** The jobs that this instance is running: the ID of each registration and the job name. */
    private final Map<String, String> runningJobs = new ConcurrentHashMap<>();

    /** Whether a poll is running. */
    private final AtomicBoolean polling = new AtomicBoolean();

    /**
     * Default constructor.
     */
    public CoordinatorHelper() {
        // Default constructor
    }

    /**
     * Initializes the coordinator by sending an initial heartbeat and starting the poll loop.
     */
    @PostConstruct
    public void init() {
        instanceId = ComponentUtil.getSystemHelper().getInstanceId();
        lastEventCheckTime = System.currentTimeMillis();

        sendHeartbeat();

        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final int interval = fessConfig.getCoordinatorPollIntervalAsInteger();
        pollTask = TimeoutManager.getInstance().addTimeoutTarget(this::poll, interval, true);

        if (logger.isInfoEnabled()) {
            logger.info("CoordinatorHelper started: instanceId={}", instanceId);
        }
    }

    /**
     * Stops the poll loop and removes the heartbeat document when the web application is destroyed. A shutdown of
     * the embedded server does not destroy it, so the heartbeat then stays until it expires.
     */
    @PreDestroy
    public void destroy() {
        if (pollTask != null) {
            pollTask.cancel();
        }
        try {
            removeHeartbeat();
        } catch (final Exception e) {
            logger.debug("Failed to remove heartbeat on shutdown.", e);
        }
        if (logger.isInfoEnabled()) {
            logger.info("CoordinatorHelper stopped: instanceId={}", instanceId);
        }
    }

    // ===================================================================================
    //                                                                           Heartbeat
    //                                                                           =========

    /**
     * Sends a heartbeat document to OpenSearch to indicate this instance is active.
     */
    public void sendHeartbeat() {
        final long now = System.currentTimeMillis();
        final long ttl = ComponentUtil.getFessConfig().getCoordinatorHeartbeatTtlAsInteger().longValue();
        final String hostname = ComponentUtil.getSystemHelper().getHostname();
        final String targetName = ComponentUtil.getFessConfig().getSchedulerTargetName();

        final String body = toJson(Map.of( //
                "type", TYPE_HEARTBEAT, //
                "instanceId", instanceId, //
                "hostname", hostname, //
                "name", StringUtil.isNotBlank(targetName) ? targetName : hostname, //
                "status", STATUS_ACTIVE, //
                "createdTime", now, //
                "expiredTime", now + ttl));

        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .put("/" + getIndexName() + "/_doc/" + instanceId + "?refresh=true") //
                .body(body)
                .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT)
                .execute()) {
            if (response.getHttpStatusCode() != 200 && response.getHttpStatusCode() != 201) {
                logger.warn("Failed to send heartbeat: status={}", response.getHttpStatusCode());
            }
        } catch (final Exception e) {
            logger.debug("Failed to send heartbeat.", e);
        }
    }

    /**
     * Removes the heartbeat document for this instance from OpenSearch.
     */
    protected void removeHeartbeat() {
        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .delete("/" + getIndexName() + "/_doc/" + instanceId + "?refresh=true") //
                .execute()) {
            if (logger.isDebugEnabled()) {
                logger.debug("Removed heartbeat: status={}", response.getHttpStatusCode());
            }
        } catch (final Exception e) {
            logger.debug("Failed to remove heartbeat.", e);
        }
    }

    /**
     * Returns a list of currently active instances based on non-expired heartbeat documents.
     *
     * @return the list of active instances.
     */
    public List<InstanceInfo> getActiveInstances() {
        final List<InstanceInfo> instances = new ArrayList<>();
        final long now = System.currentTimeMillis();
        final String query = toJson(Map.of( //
                "query", Map.of("bool", Map.of("must", List.of( //
                        Map.of("term", Map.of("type", TYPE_HEARTBEAT)), //
                        Map.of("range", Map.of("expiredTime", Map.of("gte", now)))))), //
                "size", 100));

        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .post("/" + getIndexName() + "/_search") //
                .body(query)
                .execute()) {
            if (response.getHttpStatusCode() == 200) {
                final Map<String, Object> result = parseJson(response.getContentAsString());
                final Map<String, Object> hits = getMapValue(result, "hits");
                if (hits != null) {
                    final List<Map<String, Object>> hitList = getListValue(hits, "hits");
                    if (hitList != null) {
                        for (final Map<String, Object> hit : hitList) {
                            final Map<String, Object> source = getMapValue(hit, "_source");
                            if (source != null) {
                                final InstanceInfo info = new InstanceInfo();
                                info.instanceId = getStringValue(source, "instanceId");
                                info.hostname = getStringValue(source, "hostname");
                                info.name = getStringValue(source, "name");
                                info.lastSeen = getLongValue(source, "createdTime");
                                instances.add(info);
                            }
                        }
                    }
                }
            }
        } catch (final Exception e) {
            logger.warn("Failed to get active instances.", e);
        }
        return instances;
    }

    /**
     * Checks whether the specified instance is currently active, by reading its heartbeat document. An instance
     * whose heartbeat cannot be read counts as active, so that its locks are not taken for stale ones.
     *
     * @param targetInstanceId the instance ID to check.
     * @return {@code false} if the instance has no heartbeat or an expired one.
     */
    public boolean isInstanceActive(final String targetInstanceId) {
        // read by ID, because a search that fails answers like one that finds nothing
        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .get("/" + getIndexName() + "/_doc/" + targetInstanceId) //
                .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT)
                .execute()) {
            if (response.getHttpStatusCode() == 404) {
                return false;
            }
            if (response.getHttpStatusCode() == 200) {
                final Map<String, Object> source = getMapValue(parseJson(response.getContentAsString()), "_source");
                if (source != null) {
                    return getLongValue(source, "expiredTime") >= System.currentTimeMillis();
                }
            }
            logger.warn("Failed to read a heartbeat: instanceId={}, status={}", targetInstanceId, response.getHttpStatusCode());
        } catch (final Exception e) {
            logger.warn("Failed to read a heartbeat: instanceId={}", targetInstanceId, e);
        }
        return true;
    }

    // ===================================================================================
    //                                                                    Operation State
    //                                                                    ================

    /**
     * Attempts to acquire a distributed lock for the specified operation.
     *
     * @param operationName the operation name used as the lock document ID.
     * @return {@code true} if the lock was acquired.
     */
    public boolean tryStartOperation(final String operationName) {
        return tryStartOperation(operationName, null);
    }

    /**
     * Attempts to acquire a distributed lock for the specified operation with optional data.
     *
     * @param operationName the operation name used as the lock document ID.
     * @param data optional data to store with the operation document.
     * @return {@code true} if the lock was acquired.
     */
    public boolean tryStartOperation(final String operationName, final String data) {
        final int maxRetry = ComponentUtil.getFessConfig().getCoordinatorOperationRetryAsInteger();
        return tryStartOperation(operationName, data, maxRetry);
    }

    /**
     * Internal method to acquire a distributed lock with retry control.
     *
     * @param operationName the operation name used as the lock document ID.
     * @param data optional data to store with the operation document.
     * @param remainingRetries the number of remaining retry attempts for stale lock cleanup.
     * @return {@code true} if the lock was acquired.
     */
    protected boolean tryStartOperation(final String operationName, final String data, final int remainingRetries) {
        return tryStartOperation(operationName, data, ComponentUtil.getFessConfig().getCoordinatorOperationTtlAsInteger().longValue(),
                remainingRetries);
    }

    private boolean tryStartOperation(final String operationName, final String data, final long ttl, final int remainingRetries) {
        final long now = System.currentTimeMillis();
        final String hostname = ComponentUtil.getSystemHelper().getHostname();

        final Map<String, Object> bodyMap = new java.util.LinkedHashMap<>();
        bodyMap.put("type", TYPE_OPERATION);
        bodyMap.put("name", operationName);
        bodyMap.put("instanceId", instanceId);
        bodyMap.put("hostname", hostname);
        bodyMap.put("status", STATUS_RUNNING);
        bodyMap.put("createdTime", now);
        bodyMap.put("expiredTime", now + ttl);
        if (data != null) {
            bodyMap.put("data", data);
        }

        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .put("/" + getIndexName() + "/_create/" + operationName + "?refresh=true") //
                .body(toJson(bodyMap))
                .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT)
                .execute()) {
            if (response.getHttpStatusCode() == 201) {
                if (logger.isInfoEnabled()) {
                    logger.info("Acquired operation lock: operation={}, instanceId={}", operationName, instanceId);
                }
                return true;
            }
        } catch (final Exception e) {
            logger.debug("Failed to create operation document: operation={}", operationName, e);
        }

        if (remainingRetries <= 0) {
            if (logger.isDebugEnabled()) {
                logger.debug("No remaining retries for operation lock: operation={}", operationName);
            }
            return false;
        }

        // Document already exists - check if it's stale
        return tryCleanupAndRetry(operationName, data, ttl, remainingRetries);
    }

    /**
     * Checks if the existing operation lock is stale (expired or owner inactive) and retries acquisition.
     *
     * @param operationName the operation name.
     * @param data optional data for the operation.
     * @param remainingRetries the number of remaining retry attempts.
     * @return {@code true} if the lock was acquired after cleanup.
     */
    protected boolean tryCleanupAndRetry(final String operationName, final String data, final int remainingRetries) {
        return tryCleanupAndRetry(operationName, data, ComponentUtil.getFessConfig().getCoordinatorOperationTtlAsInteger().longValue(),
                remainingRetries);
    }

    private boolean tryCleanupAndRetry(final String operationName, final String data, final long ttl, final int remainingRetries) {
        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .get("/" + getIndexName() + "/_doc/" + operationName) //
                .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT)
                .execute()) {
            if (response.getHttpStatusCode() != 200) {
                return false;
            }

            final Map<String, Object> result = parseJson(response.getContentAsString());
            final Map<String, Object> source = getMapValue(result, "_source");
            if (source == null) {
                return false;
            }

            final long expiredTime = getLongValue(source, "expiredTime");
            final String ownerInstanceId = getStringValue(source, "instanceId");
            final long now = System.currentTimeMillis();

            // Check if expired or owner is no longer active
            if (expiredTime < now || !isInstanceActive(ownerInstanceId)) {
                final long seqNo = getLongValue(result, "_seq_no");
                final long primaryTerm = getLongValue(result, "_primary_term");

                // Try to delete with optimistic concurrency
                try (CurlResponse deleteResponse = ComponentUtil.getCurlHelper() //
                        .delete("/" + getIndexName() + "/_doc/" + operationName //
                                + "?refresh=true&if_seq_no=" + seqNo + "&if_primary_term=" + primaryTerm) //
                        .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT)
                        .execute()) {
                    if (deleteResponse.getHttpStatusCode() == 200) {
                        if (logger.isInfoEnabled()) {
                            logger.info("Cleaned up stale operation: operation={}, previousOwner={}", operationName, ownerInstanceId);
                        }
                        // Retry creation
                        return tryStartOperation(operationName, data, ttl, remainingRetries - 1);
                    }
                }
            }
        } catch (final Exception e) {
            logger.warn("Failed to check existing operation: operation={}", operationName, e);
        }
        return false;
    }

    // ===================================================================================
    //                                                                              Lease
    //                                                                              =====

    /**
     * Acquires a lease, which is an operation lock that expires after {@code coordinator.heartbeat.ttl} unless
     * this instance renews it. The poll loop renews it until {@link #completeLease(String)} is called, however
     * long that takes. It therefore ends by itself soon after the instance that holds it stops.
     *
     * @param leaseName the lease name used as the lock document ID.
     * @return {@code true} if the lease was acquired.
     */
    public boolean tryStartLease(final String leaseName) {
        // The owner of a lock is told apart by its instance only, so a lease that lapsed here is not taken a
        // second time: whatever ended first would release it for both.
        if (leases.contains(leaseName)) {
            return false;
        }
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        if (!tryStartOperation(leaseName, null, fessConfig.getCoordinatorHeartbeatTtlAsInteger().longValue(),
                fessConfig.getCoordinatorOperationRetryAsInteger())) {
            return false;
        }
        leases.add(leaseName);
        return true;
    }

    /**
     * Releases a lease. It is no longer renewed even if the lock document cannot be deleted.
     *
     * @param leaseName the lease name.
     */
    public synchronized void completeLease(final String leaseName) {
        // synchronized with renewLeases(), so that a renewal does not change the document while it is deleted
        leases.remove(leaseName);
        completeOperation(leaseName);
    }

    /**
     * Extends the expiry of the leases held by this instance.
     */
    protected synchronized void renewLeases() {
        final long now = System.currentTimeMillis();
        leases.forEach(leaseName -> renewLease(leaseName, now));
    }

    private void renewLease(final String leaseName, final long now) {
        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .get("/" + getIndexName() + "/_doc/" + leaseName) //
                .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT)
                .execute()) {
            if (response.getHttpStatusCode() == 404) {
                // It lapsed and was removed as expired, while what it stands for still goes on. Only created, so
                // that a lease which another instance has taken meanwhile is left to it.
                if (tryStartOperation(leaseName, null, ComponentUtil.getFessConfig().getCoordinatorHeartbeatTtlAsInteger().longValue(),
                        0)) {
                    logger.warn("Took a lapsed lease again: lease={}", leaseName);
                } else {
                    logger.warn("Failed to take a lapsed lease again: lease={}", leaseName);
                }
                return;
            }
            if (response.getHttpStatusCode() != 200) {
                logger.warn("Failed to read a lease: lease={}, status={}", leaseName, response.getHttpStatusCode());
                return;
            }
            final Map<String, Object> result = parseJson(response.getContentAsString());
            final Map<String, Object> source = getMapValue(result, "_source");
            if (source == null || !instanceId.equals(getStringValue(source, "instanceId"))) {
                logger.warn("Lease is not held by this instance: lease={}", leaseName);
                return;
            }
            final Map<String, Object> bodyMap = new java.util.LinkedHashMap<>(source);
            bodyMap.put("expiredTime", now + ComponentUtil.getFessConfig().getCoordinatorHeartbeatTtlAsInteger().longValue());
            try (CurlResponse putResponse = ComponentUtil.getCurlHelper() //
                    .put("/" + getIndexName() + "/_doc/" + leaseName //
                            + "?refresh=true&if_seq_no=" + getLongValue(result, "_seq_no") //
                            + "&if_primary_term=" + getLongValue(result, "_primary_term")) //
                    .body(toJson(bodyMap))
                    .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT)
                    .execute()) {
                if (putResponse.getHttpStatusCode() != 200) {
                    logger.warn("Failed to renew a lease: lease={}, status={}", leaseName, putResponse.getHttpStatusCode());
                }
            }
        } catch (final Exception e) {
            logger.warn("Failed to renew a lease: lease={}", leaseName, e);
        }
    }

    /**
     * Releases the operation lock by deleting the operation document.
     * Safe to call multiple times; does nothing if the document is already deleted.
     *
     * @param operationName the operation name whose lock should be released.
     */
    public void completeOperation(final String operationName) {
        try (CurlResponse getResponse = ComponentUtil.getCurlHelper() //
                .get("/" + getIndexName() + "/_doc/" + operationName) //
                .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT)
                .execute()) {
            if (getResponse.getHttpStatusCode() != 200) {
                logger.debug("Operation document not found: operation={}", operationName);
                return;
            }
            final Map<String, Object> result = parseJson(getResponse.getContentAsString());
            final Map<String, Object> source = getMapValue(result, "_source");
            if (source == null) {
                return;
            }

            // Verify ownership before deleting
            final String ownerInstanceId = getStringValue(source, "instanceId");
            if (!instanceId.equals(ownerInstanceId)) {
                logger.warn("Cannot release operation lock owned by another instance: operation={}, owner={}", operationName,
                        ownerInstanceId);
                return;
            }

            // Delete with optimistic concurrency control
            final long seqNo = getLongValue(result, "_seq_no");
            final long primaryTerm = getLongValue(result, "_primary_term");
            try (CurlResponse deleteResponse = ComponentUtil.getCurlHelper() //
                    .delete("/" + getIndexName() + "/_doc/" + operationName //
                            + "?refresh=true&if_seq_no=" + seqNo + "&if_primary_term=" + primaryTerm) //
                    .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT)
                    .execute()) {
                if (deleteResponse.getHttpStatusCode() == 200) {
                    if (logger.isInfoEnabled()) {
                        logger.info("Released operation lock: operation={}, instanceId={}", operationName, instanceId);
                    }
                } else {
                    logger.warn("Failed to release operation lock: operation={}, status={}", operationName,
                            deleteResponse.getHttpStatusCode());
                }
            }
        } catch (final Exception e) {
            logger.warn("Failed to release operation lock: operation={}", operationName, e);
        }
    }

    /**
     * Checks whether the specified operation is currently running (lock held by an active instance). A lease of
     * this instance counts until it is released, even while its document is missing or cannot be read.
     *
     * @param operationName the operation name to check.
     * @return {@code true} if the operation is running.
     */
    public boolean isOperationRunning(final String operationName) {
        try {
            return isOperationRunningOrThrow(operationName);
        } catch (final Exception e) {
            logger.debug("Failed to check operation status: operation={}", operationName, e);
        }
        return false;
    }

    /**
     * Same as {@link #isOperationRunning(String)}, for a caller that must not take a lock that cannot be read for
     * one that is free.
     *
     * @param operationName the operation name to check.
     * @return {@code true} if the operation is running.
     * @throws RuntimeException if the lock cannot be read.
     */
    public boolean isOperationRunningOrThrow(final String operationName) {
        if (leases.contains(operationName)) {
            return true;
        }
        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .get("/" + getIndexName() + "/_doc/" + operationName) //
                .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT) //
                .execute()) {
            if (response.getHttpStatusCode() == 404) {
                return false;
            }
            if (response.getHttpStatusCode() != 200) {
                throw new FessSystemException("Failed to read the lock of " + operationName + ": status=" + response.getHttpStatusCode());
            }

            final Map<String, Object> result = parseJson(response.getContentAsString());
            final Boolean found = (Boolean) result.get("found");
            if (found == null) {
                // what parseJson returns for a body it cannot read
                throw new FessSystemException("Failed to read the lock of " + operationName + ": the response has no result.");
            }
            if (!found) {
                return false;
            }

            final Map<String, Object> source = getMapValue(result, "_source");
            if (source == null) {
                return false;
            }

            final long expiredTime = getLongValue(source, "expiredTime");
            if (expiredTime < System.currentTimeMillis()) {
                return false;
            }

            final String ownerInstanceId = getStringValue(source, "instanceId");
            return isInstanceActive(ownerInstanceId);
        } catch (final IOException e) {
            throw new FessSystemException("Failed to read the lock of " + operationName, e);
        }
    }

    /**
     * Retrieves information about the specified operation.
     *
     * @param operationName the operation name to look up.
     * @return an {@link Optional} containing the operation info, or empty if not found.
     */
    public Optional<OperationInfo> getOperationInfo(final String operationName) {
        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .get("/" + getIndexName() + "/_doc/" + operationName) //
                .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT) //
                .execute()) {
            if (response.getHttpStatusCode() == 200) {
                final Map<String, Object> result = parseJson(response.getContentAsString());
                final Boolean found = (Boolean) result.get("found");
                if (found != null && found) {
                    final Map<String, Object> source = getMapValue(result, "_source");
                    if (source != null) {
                        final OperationInfo info = new OperationInfo();
                        info.name = getStringValue(source, "name");
                        info.instanceId = getStringValue(source, "instanceId");
                        info.hostname = getStringValue(source, "hostname");
                        info.status = getStringValue(source, "status");
                        info.createdTime = getLongValue(source, "createdTime");
                        info.data = getStringValue(source, "data");
                        return Optional.of(info);
                    }
                }
            }
        } catch (final Exception e) {
            logger.debug("Failed to get operation info: operation={}", operationName, e);
        }
        return Optional.empty();
    }

    // ===================================================================================
    //                                                                         Running Job
    //                                                                         ===========

    /**
     * Registers a job that this instance is running, so that every instance can see it. The poll loop renews the
     * registration until {@link #completeJob(String)} is called, however long the job takes, and the registration
     * expires after {@code coordinator.heartbeat.ttl} if this instance stops. A failure is logged and does not stop
     * the job; the next renewal writes the registration again.
     *
     * @param jobName the job name.
     * @return the ID of the registration.
     */
    public String startJob(final String jobName) {
        final String jobId = "job-" + UUID.randomUUID().toString().replace("-", "");
        runningJobs.put(jobId, jobName);
        writeRunningJob(jobId, jobName);
        return jobId;
    }

    /**
     * Removes the registration of a job that has ended.
     *
     * @param jobId the ID returned by {@link #startJob(String)}.
     */
    public void completeJob(final String jobId) {
        // removed first, so that a renewal that is writing the document finds the job gone and deletes it again
        runningJobs.remove(jobId);
        deleteRunningJob(jobId);
    }

    private void deleteRunningJob(final String jobId) {
        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .delete("/" + getIndexName() + "/_doc/" + jobId + "?refresh=true") //
                .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT) //
                .execute()) {
            // 404: it was never written, or it expired and was cleaned up
            if (response.getHttpStatusCode() != 200 && response.getHttpStatusCode() != 404) {
                logger.warn("Failed to remove a running job: id={}, status={}", jobId, response.getHttpStatusCode());
            }
        } catch (final Exception e) {
            logger.warn("Failed to remove a running job: id={}", jobId, e);
        }
    }

    /**
     * Returns the names of the jobs that are running on any instance.
     *
     * @return the job names, one for each running job.
     * @throws FessSystemException if the jobs cannot be listed.
     */
    public List<String> getRunningJobNames() {
        final String query = toJson(Map.of( //
                "query", Map.of("bool", Map.of("filter", List.of( //
                        Map.of("term", Map.of("type", TYPE_JOB)), //
                        Map.of("range", Map.of("expiredTime", Map.of("gte", System.currentTimeMillis())))))), //
                "size", MAX_RUNNING_JOBS));

        // no partial result, because a job that is missed would be taken for one that is not running
        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .post("/" + getIndexName() + "/_search?allow_partial_search_results=false") //
                .body(query)
                .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT)
                .execute()) {
            if (response.getHttpStatusCode() != 200) {
                throw new FessSystemException("Failed to list the running jobs: status=" + response.getHttpStatusCode());
            }
            final Map<String, Object> hits = getMapValue(parseJson(response.getContentAsString()), "hits");
            final List<Map<String, Object>> hitList = hits != null ? getListValue(hits, "hits") : null;
            if (hitList == null) {
                throw new FessSystemException("Failed to list the running jobs: the response has no hits.");
            }
            // the jobs of this instance count even if they could not be registered
            final Map<String, String> jobs = new HashMap<>(runningJobs);
            hitList.forEach(hit -> jobs.put(getStringValue(hit, "_id"), getStringValue(getMapValue(hit, "_source"), "data")));
            return new ArrayList<>(jobs.values());
        } catch (final IOException e) {
            throw new FessSystemException("Failed to list the running jobs.", e);
        }
    }

    /**
     * Extends the expiry of the jobs that this instance is running.
     */
    protected void renewRunningJobs() {
        // no lock, because a request that gets no answer would keep the jobs of this instance from ending
        runningJobs.forEach((jobId, jobName) -> {
            writeRunningJob(jobId, jobName);
            if (!runningJobs.containsKey(jobId)) {
                deleteRunningJob(jobId);
            }
        });
    }

    private void writeRunningJob(final String jobId, final String jobName) {
        final long now = System.currentTimeMillis();
        final String body = toJson(Map.of( //
                "type", TYPE_JOB, //
                "instanceId", instanceId, //
                "hostname", ComponentUtil.getSystemHelper().getHostname(), //
                "status", STATUS_RUNNING, //
                "data", jobName, //
                "createdTime", now, //
                "expiredTime", now + ComponentUtil.getFessConfig().getCoordinatorHeartbeatTtlAsInteger().longValue()));

        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .put("/" + getIndexName() + "/_doc/" + jobId + "?refresh=true") //
                .body(body)
                .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT)
                .execute()) {
            if (response.getHttpStatusCode() != 200 && response.getHttpStatusCode() != 201) {
                logger.warn("Failed to register a running job: job={}, status={}", jobName, response.getHttpStatusCode());
            }
        } catch (final Exception e) {
            logger.warn("Failed to register a running job: job={}", jobName, e);
        }
    }

    // ===================================================================================
    //                                                                              Event
    //                                                                              ======

    /**
     * Publishes an event to all instances.
     *
     * @param eventName the event name.
     * @param data optional event data.
     */
    public void publishEvent(final String eventName, final String data) {
        publishEvent(eventName, TARGET_ALL, data);
    }

    /**
     * Publishes an event to a specific instance or all instances.
     *
     * @param eventName the event name.
     * @param targetInstanceId the target instance ID, or {@code "*"} for all instances.
     * @param data optional event data.
     */
    public void publishEvent(final String eventName, final String targetInstanceId, final String data) {
        final long now = System.currentTimeMillis();
        final long ttl = ComponentUtil.getFessConfig().getCoordinatorEventTtlAsInteger().longValue();

        final Map<String, Object> bodyMap = new java.util.LinkedHashMap<>();
        bodyMap.put("type", TYPE_EVENT);
        bodyMap.put("name", eventName);
        bodyMap.put("instanceId", instanceId);
        bodyMap.put("targetInstanceId", targetInstanceId);
        bodyMap.put("createdTime", now);
        bodyMap.put("expiredTime", now + ttl);
        if (data != null) {
            bodyMap.put("data", data);
        }

        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .post("/" + getIndexName() + "/_doc?refresh=true") //
                .body(toJson(bodyMap))
                .execute()) {
            if (response.getHttpStatusCode() != 201) {
                logger.warn("Failed to publish event: eventName={}, status={}", eventName, response.getHttpStatusCode());
            }
        } catch (final Exception e) {
            logger.warn("Failed to publish event: eventName={}", eventName, e);
        }
    }

    /**
     * Registers an event handler for the specified event name.
     *
     * @param eventName the event name to handle.
     * @param handler the consumer to invoke when the event is received.
     */
    public void addEventHandler(final String eventName, final Consumer<EventInfo> handler) {
        eventHandlers.computeIfAbsent(eventName, k -> new ArrayList<>()).add(handler);
    }

    /**
     * Fetches new events from OpenSearch that were created after the last check time.
     *
     * @return the list of new events.
     */
    protected List<EventInfo> fetchNewEvents() {
        final List<EventInfo> events = new ArrayList<>();
        final String query = toJson(Map.of( //
                "query", Map.of("bool", Map.of( //
                        "must", List.of( //
                                Map.of("term", Map.of("type", TYPE_EVENT)), //
                                Map.of("range", Map.of("createdTime", Map.of("gt", lastEventCheckTime)))), //
                        "should", List.of( //
                                Map.of("term", Map.of("targetInstanceId", TARGET_ALL)), //
                                Map.of("term", Map.of("targetInstanceId", instanceId))), //
                        "minimum_should_match", 1, //
                        "must_not", List.of( //
                                Map.of("term", Map.of("instanceId", instanceId))))), //
                "size", 100, //
                "sort", List.of(Map.of("createdTime", "asc"))));

        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .post("/" + getIndexName() + "/_search") //
                .body(query)
                .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT)
                .execute()) {
            if (response.getHttpStatusCode() == 200) {
                final Map<String, Object> result = parseJson(response.getContentAsString());
                final Map<String, Object> hits = getMapValue(result, "hits");
                if (hits != null) {
                    final List<Map<String, Object>> hitList = getListValue(hits, "hits");
                    if (hitList != null) {
                        for (final Map<String, Object> hit : hitList) {
                            final Map<String, Object> source = getMapValue(hit, "_source");
                            if (source != null) {
                                final EventInfo info = new EventInfo();
                                info.name = getStringValue(source, "name");
                                info.instanceId = getStringValue(source, "instanceId");
                                info.targetInstanceId = getStringValue(source, "targetInstanceId");
                                info.createdTime = getLongValue(source, "createdTime");
                                info.data = getStringValue(source, "data");
                                events.add(info);

                                if (info.createdTime >= lastEventCheckTime) {
                                    lastEventCheckTime = info.createdTime + 1;
                                }
                            }
                        }
                    }
                }
            }
        } catch (final Exception e) {
            logger.debug("Failed to fetch events.", e);
        }
        return events;
    }

    // ===================================================================================
    //                                                                         Poll Loop
    //                                                                         ===========

    /**
     * Periodic poll. It does nothing while another poll is running: the timer submits it again every second until it
     * returns, and those runs would fill the threads that all timer tasks share.
     */
    protected void poll() {
        if (!polling.compareAndSet(false, true)) {
            return;
        }
        try {
            pollOnce();
        } finally {
            polling.set(false);
        }
    }

    /**
     * Sends a heartbeat, renews leases and running jobs, processes new events, and cleans up expired documents.
     */
    private void pollOnce() {
        try {
            sendHeartbeat();
        } catch (final Exception e) {
            logger.debug("Failed to send heartbeat in poll.", e);
        }

        try {
            renewLeases();
        } catch (final Exception e) {
            logger.warn("Failed to renew leases in poll.", e);
        }

        try {
            renewRunningJobs();
        } catch (final Exception e) {
            logger.warn("Failed to renew running jobs in poll.", e);
        }

        try {
            final List<EventInfo> events = fetchNewEvents();
            for (final EventInfo event : events) {
                dispatchEvent(event);
            }
        } catch (final Exception e) {
            logger.debug("Failed to process events in poll.", e);
        }

        try {
            cleanupExpiredDocuments();
        } catch (final Exception e) {
            logger.debug("Failed to cleanup expired documents in poll.", e);
        }
    }

    /**
     * Dispatches an event to all registered handlers for the event name.
     *
     * @param event the event to dispatch.
     */
    protected void dispatchEvent(final EventInfo event) {
        final List<Consumer<EventInfo>> handlers = eventHandlers.get(event.name);
        if (handlers != null) {
            for (final Consumer<EventInfo> handler : handlers) {
                try {
                    handler.accept(event);
                } catch (final Exception e) {
                    logger.warn("Failed to handle event: eventName={}", event.name, e);
                }
            }
        }
    }

    /**
     * Deletes expired heartbeat, operation, job, and event documents from the coordinator index.
     */
    protected void cleanupExpiredDocuments() {
        final long now = System.currentTimeMillis();
        final String query = toJson(Map.of( //
                "query", Map.of("range", Map.of("expiredTime", Map.of("lt", now)))));

        try (CurlResponse response = ComponentUtil.getCurlHelper() //
                .post("/" + getIndexName() + "/_delete_by_query?refresh=true") //
                .body(query)
                .timeout(REQUEST_TIMEOUT, REQUEST_TIMEOUT)
                .execute()) {
            if (response.getHttpStatusCode() == 200) {
                final Map<String, Object> result = parseJson(response.getContentAsString());
                final Number deleted = (Number) result.get("deleted");
                if (deleted != null && deleted.longValue() > 0 && logger.isDebugEnabled()) {
                    logger.debug("Cleaned up expired documents: count={}", deleted);
                }
            }
        } catch (final Exception e) {
            logger.debug("Failed to cleanup expired documents.", e);
        }
    }

    // ===================================================================================
    //                                                                        Index Name
    //                                                                        ============

    /**
     * Returns the coordinator index name, adjusted for the configured index prefix.
     *
     * @return the coordinator index name.
     */
    protected String getIndexName() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return INDEX_NAME.replaceFirst("fess_config", fessConfig.getIndexConfigIndex());
    }

    // ===================================================================================
    //                                                                         JSON Util
    //                                                                         ===========

    /**
     * Serializes a map to a JSON string.
     *
     * @param map the map to serialize.
     * @return the JSON string, or {@code "{}"} on failure.
     */
    protected String toJson(final Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (final Exception e) {
            logger.warn("Failed to serialize JSON.", e);
            return "{}";
        }
    }

    /**
     * Parses a JSON string into a map.
     *
     * @param json the JSON string to parse.
     * @return the parsed map, or an empty map on failure.
     */
    protected Map<String, Object> parseJson(final String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (final Exception e) {
            logger.warn("Failed to parse JSON.", e);
            return Map.of();
        }
    }

    /**
     * Gets a nested map value from the given map.
     *
     * @param map the source map.
     * @param key the key to look up.
     * @return the map value, or {@code null} if not found or not a map.
     */
    @SuppressWarnings("unchecked")
    protected Map<String, Object> getMapValue(final Map<String, Object> map, final String key) {
        final Object value = map.get(key);
        if (value instanceof Map) {
            return (Map<String, Object>) value;
        }
        return null;
    }

    /**
     * Gets a list value from the given map.
     *
     * @param map the source map.
     * @param key the key to look up.
     * @return the list value, or {@code null} if not found or not a list.
     */
    @SuppressWarnings("unchecked")
    protected List<Map<String, Object>> getListValue(final Map<String, Object> map, final String key) {
        final Object value = map.get(key);
        if (value instanceof List) {
            return (List<Map<String, Object>>) value;
        }
        return null;
    }

    /**
     * Gets a string value from the given map.
     *
     * @param map the source map.
     * @param key the key to look up.
     * @return the string value, or {@code null} if not found.
     */
    protected String getStringValue(final Map<String, Object> map, final String key) {
        final Object value = map.get(key);
        if (value != null) {
            return value.toString();
        }
        return null;
    }

    /**
     * Gets a long value from the given map.
     *
     * @param map the source map.
     * @param key the key to look up.
     * @return the long value, or {@code 0L} if not found or not a number.
     */
    protected long getLongValue(final Map<String, Object> map, final String key) {
        final Object value = map.get(key);
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return 0L;
    }

    // ===================================================================================
    //                                                                         Data Class
    //                                                                         ===========

    /**
     * Represents an active Fess instance discovered via heartbeat.
     */
    public static class InstanceInfo {
        /** Default constructor. */
        public InstanceInfo() {
        }

        /** The unique instance ID. */
        public String instanceId;
        /** The hostname of the instance. */
        public String hostname;
        /** The display name of the instance. */
        public String name;
        /** The timestamp when the instance was last seen. */
        public long lastSeen;
    }

    /**
     * Represents the state of a distributed operation lock.
     */
    public static class OperationInfo {
        /** Default constructor. */
        public OperationInfo() {
        }

        /** The operation name. */
        public String name;
        /** The instance ID that owns the lock. */
        public String instanceId;
        /** The hostname of the lock owner. */
        public String hostname;
        /** The operation status. */
        public String status;
        /** The time when the operation was started. */
        public long createdTime;
        /** Optional data associated with the operation. */
        public String data;
    }

    /**
     * Represents an inter-instance event notification.
     */
    public static class EventInfo {
        /** Default constructor. */
        public EventInfo() {
        }

        /** The event name. */
        public String name;
        /** The instance ID that published the event. */
        public String instanceId;
        /** The target instance ID, or {@code "*"} for all instances. */
        public String targetInstanceId;
        /** The time when the event was created. */
        public long createdTime;
        /** Optional data associated with the event. */
        public String data;
    }
}
