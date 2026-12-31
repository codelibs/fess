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
import java.io.OutputStream;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.commons.text.StringEscapeUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.io.CopyUtil;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.curl.CurlResponse;
import org.codelibs.fesen.opensearch.action.admin.indices.delete.DeleteIndexRequestBuilder;
import org.codelibs.fesen.opensearch.action.support.IndicesOptions;
import org.codelibs.fesen.opensearch.core.action.ActionListener;
import org.codelibs.fess.Constants;
import org.codelibs.fess.app.web.admin.backup.AdminBackupAction;
import org.codelibs.fess.app.web.admin.systeminfo.AdminSysteminfoAction;
import org.codelibs.fess.exception.FessSystemException;
import org.codelibs.fess.exception.JobProcessingException;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.mylasta.direction.FessConfig.SimpleImpl;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.CredentialUrlUtil;
import org.codelibs.fess.util.IpAddressUtil;
import org.codelibs.fess.util.SearchEngineUtil;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Helper for the maintenance operations offered by the maintenance screen and the admin API. None of them is started
 * while a scheduled job is running on any instance.
 */
public class MaintenanceHelper {

    private static final Logger logger = LogManager.getLogger(MaintenanceHelper.class);

    private static final Pattern TEXT_LINE_PATTERN = Pattern.compile("[^\\r\\n]+");

    /** A name=value line: the value is not empty, and not only the = signs that end a line of base64. */
    private static final Pattern PARAMETER_LINE_PATTERN = Pattern.compile("(\\s*[\\w.:\\-]+\\s*=)(?![=\\s]*$).*");

    /** What stands between // (\\/\\/ in a regular expression) and the last at sign before the path. */
    private static final Pattern URL_USER_INFO_PATTERN = Pattern.compile("(\\\\?/\\\\?/)[^/\\r\\n]*@");

    /** A query or path parameter of a URL, whatever its name. */
    private static final Pattern URL_PARAMETER_PATTERN = Pattern.compile("([?&#;][^=?&#;\\s]+=)[^&#\\r\\n]+");

    /** Name of the lock of the document reindex. */
    public static final String REINDEX = "reindex";

    /** Name of the lock of the reload of the document index. */
    public static final String RELOAD_DOC_INDEX = "reload_doc_index";

    /** Name of the lock of the removal of the crawler indices. */
    public static final String CLEAR_CRAWLER_INDEX = "clear_crawler_index";

    /** Name of the lock of the rebuild of the configuration indices. */
    public static final String REINDEX_CONFIG = "reindex_config";

    /** Name of the lease held while the configuration and user indices are rebuilt. */
    public static final String CONFIG_READ_ONLY = "config_read_only";

    private static final String LOG_PREFIX = "fess_log";

    private static final String[] CAT_NAMES =
            { "aliases", "allocation", "count", "fielddata", "health", "indices", "master", "nodeattrs", "nodes", "pending_tasks",
                    "plugins", "recovery", "repositories", "thread_pool", "shards", "segments", "snapshots", "templates" };

    /**
     * Default constructor.
     */
    public MaintenanceHelper() {
    }

    /**
     * Result of a request to start a maintenance operation.
     */
    public enum Outcome {
        /** The operation was started; it runs asynchronously. */
        STARTED,
        /** The operation is already running, so nothing was started. */
        ALREADY_RUNNING,
        /** Nothing was started, because scheduled jobs are running. */
        JOBS_RUNNING,
        /** The operation could not be started. */
        FAILED
    }

    /**
     * Result of a request to start a maintenance operation.
     *
     * @param outcome what happened
     * @param hostname the host running the operation when it is already running, otherwise null
     * @param fromIndex the source index of a reindex that could not be started, otherwise null
     * @param toIndex the destination index of a reindex that could not be started, otherwise null
     * @param jobNames the names of the jobs that kept the operation from starting, otherwise null
     */
    public record OperationResult(Outcome outcome, String hostname, String fromIndex, String toIndex, String jobNames) {

        /**
         * Creates the result of a request that no running job kept from starting.
         *
         * @param outcome what happened
         * @param hostname the host running the operation when it is already running, otherwise null
         * @param fromIndex the source index of a reindex that could not be started, otherwise null
         * @param toIndex the destination index of a reindex that could not be started, otherwise null
         */
        public OperationResult(final Outcome outcome, final String hostname, final String fromIndex, final String toIndex) {
            this(outcome, hostname, fromIndex, toIndex, null);
        }
    }

    /**
     * Running state of a maintenance operation.
     *
     * @param name the name of the operation
     * @param running true if an active instance holds the lock of the operation
     * @param hostname the host running the operation, null if it is not running
     * @param createdTime the time the operation was started, null if it is not running
     */
    public record OperationStatus(String name, boolean running, String hostname, Long createdTime) {
    }

    /**
     * Starts to copy the documents into a new index.
     *
     * @param replaceAliases whether to replace aliases after reindexing
     * @param resetDictionaries whether to reset dictionaries during reindexing
     * @param numberOfShards the number of shards for the new index
     * @param autoExpandReplicas the auto expand replicas setting for the new index
     * @return the result of the request
     */
    public OperationResult startReindex(final boolean replaceAliases, final boolean resetDictionaries, final String numberOfShards,
            final String autoExpandReplicas) {
        // before the lock is taken and the new index is created, so that a refused request leaves neither behind
        final List<String> jobNames = getRunningJobNames();
        if (!jobNames.isEmpty()) {
            return refusedWhileJobsRun(REINDEX, jobNames);
        }
        final CoordinatorHelper coordinator = coordinator();
        // a lease, which is renewed for as long as the copy takes
        if (!coordinator.tryStartLease(REINDEX)) {
            return alreadyRunning(coordinator, REINDEX);
        }

        try {
            // looked up again under the lock, so that a job starting meanwhile is either found or sees the lock
            final List<String> startingJobNames = getRunningJobNames();
            if (!startingJobNames.isEmpty()) {
                coordinator.completeLease(REINDEX);
                return refusedWhileJobsRun(REINDEX, startingJobNames);
            }
            // a reload closes the index that is copied from, which fails the copy; looked up under the lock, so
            // that one of the two sees the other
            if (coordinator.isOperationRunningOrThrow(RELOAD_DOC_INDEX)) {
                coordinator.completeLease(REINDEX);
                return refusedWhileRunning(coordinator, REINDEX, RELOAD_DOC_INDEX);
            }
            final SearchEngineClient client = searchEngineClient();
            final String docIndex = "fess";
            final String fromIndex = fessConfig().getIndexDocumentUpdateIndex();
            final String toIndex = docIndex + "." + new SimpleDateFormat(Constants.DOCUMENT_INDEX_SUFFIX_PATTERN).format(new Date());
            if (!client.createIndex(docIndex, toIndex, numberOfShards, autoExpandReplicas, resetDictionaries)) {
                coordinator.completeLease(REINDEX);
                return new OperationResult(Outcome.FAILED, null, fromIndex, toIndex);
            }
            newReindexThread(reindexTask(coordinator, client, fromIndex, toIndex, replaceAliases)).start();
        } catch (final RuntimeException | Error e) {
            // no thread will release it
            coordinator.completeLease(REINDEX);
            throw e;
        }
        return started();
    }

    /**
     * Creates the task that copies the documents once the new index is ready and releases the
     * lock of the reindex.
     *
     * <p>It blocks until the copy ends, so it must not run as a listener of a request of the search
     * engine client: listeners run on the thread pool of the client, which searches share.</p>
     *
     * @param coordinator the helper holding the lock
     * @param client the search engine client
     * @param fromIndex the index to copy from
     * @param toIndex the new index
     * @param replaceAliases whether to replace aliases after reindexing
     * @return the task
     */
    protected Runnable reindexTask(final CoordinatorHelper coordinator, final SearchEngineClient client, final String fromIndex,
            final String toIndex, final boolean replaceAliases) {
        return () -> {
            try {
                client.admin()
                        .cluster()
                        .prepareHealth(toIndex)
                        .setWaitForYellowStatus()
                        .execute()
                        .actionGet(fessConfig().getIndexHealthTimeout());
                client.addMapping("fess", "doc", toIndex);
                // waited for even without replacing the aliases, so that the lock is held while the documents are copied
                if (client.copyDocIndex(fromIndex, toIndex, true) && replaceAliases && !client.updateAlias(toIndex)) {
                    logger.warn("Failed to update aliases for {} and {}", fromIndex, toIndex);
                }
            } catch (final Exception e) {
                logger.warn("Failed to reindex from {} to {}", fromIndex, toIndex, e);
            } finally {
                coordinator.completeLease(REINDEX);
            }
        };
    }

    /**
     * Creates the thread that copies the documents of a reindex.
     *
     * @param reindex the task of the reindex
     * @return the daemon thread, which is not started
     */
    protected Thread newReindexThread(final Runnable reindex) {
        final Thread thread = new Thread(reindex, "reindex");
        thread.setDaemon(true);
        return thread;
    }

    /**
     * Reloads the document index by closing and reopening it, which makes the search engine read
     * the dictionaries again. The caller must not request this when the search engine runs without
     * the CodeLibs plugins, as there are no dictionaries to reload.
     *
     * @return the result of the request
     */
    public OperationResult reloadDocIndex() {
        final List<String> jobNames = getRunningJobNames();
        if (!jobNames.isEmpty()) {
            return refusedWhileJobsRun(RELOAD_DOC_INDEX, jobNames);
        }
        final CoordinatorHelper coordinator = coordinator();
        if (!coordinator.tryStartOperation(RELOAD_DOC_INDEX)) {
            return alreadyRunning(coordinator, RELOAD_DOC_INDEX);
        }
        try {
            // a closed index fails a reindex that copies from it; looked up under the lock, as startReindex does
            if (coordinator.isOperationRunningOrThrow(REINDEX)) {
                coordinator.completeOperation(RELOAD_DOC_INDEX);
                return refusedWhileRunning(coordinator, RELOAD_DOC_INDEX, REINDEX);
            }
            final SearchEngineClient client = searchEngineClient();
            client.flushConfigFiles(() -> {
                final String docIndex = fessConfig().getIndexDocumentUpdateIndex();
                client.admin().indices().prepareClose(docIndex).execute(ActionListener.wrap(res -> {
                    logger.info("Closing index: {}", docIndex);
                    client.admin().indices().prepareOpen(docIndex).execute(ActionListener.wrap(res2 -> {
                        logger.info("Opened index: {}", docIndex);
                        coordinator.completeOperation(RELOAD_DOC_INDEX);
                    }, e -> {
                        logger.warn("Failed to open index: {}", docIndex, e);
                        coordinator.completeOperation(RELOAD_DOC_INDEX);
                    }));
                }, e -> {
                    logger.warn("Failed to close index: {}", docIndex, e);
                    coordinator.completeOperation(RELOAD_DOC_INDEX);
                }));
            });
        } catch (final Exception e) {
            coordinator.completeOperation(RELOAD_DOC_INDEX);
            throw e;
        }
        return started();
    }

    /**
     * Deletes the crawler indices, that is the queue, data and filter indices.
     *
     * @return the result of the request
     */
    public OperationResult clearCrawlerIndex() {
        final List<String> jobNames = getRunningJobNames();
        if (!jobNames.isEmpty()) {
            return refusedWhileJobsRun(CLEAR_CRAWLER_INDEX, jobNames);
        }
        final CoordinatorHelper coordinator = coordinator();
        if (!coordinator.tryStartOperation(CLEAR_CRAWLER_INDEX)) {
            return alreadyRunning(coordinator, CLEAR_CRAWLER_INDEX);
        }
        try {
            final String crawlerIndex = fessConfig().getIndexDocumentCrawlerIndex();
            final DeleteIndexRequestBuilder deletion = searchEngineClient().admin()
                    .indices()
                    .prepareDelete(crawlerIndex + ".queue", crawlerIndex + ".data", crawlerIndex + ".filter");
            // the crawler creates them on its first run, and one missing index would fail the whole request
            deletion.request().indicesOptions(IndicesOptions.lenientExpandOpen());
            deletion.execute(ActionListener.wrap(res -> {
                logger.info("Deleted the crawler indices.");
                coordinator.completeOperation(CLEAR_CRAWLER_INDEX);
            }, e -> {
                logger.warn("Failed to delete the crawler indices.", e);
                coordinator.completeOperation(CLEAR_CRAWLER_INDEX);
            }));
        } catch (final Exception e) {
            coordinator.completeOperation(CLEAR_CRAWLER_INDEX);
            throw e;
        }
        return started();
    }

    /**
     * Rebuilds the selected configuration indices with the latest mappings in a background thread.
     *
     * @param loadBulkData whether to load the bundled bulk data
     * @param targetPrefixes the prefixes of the indices to rebuild, which must not be empty
     * @return the result of the request
     */
    public OperationResult rebuildConfigIndices(final boolean loadBulkData, final Set<String> targetPrefixes) {
        // looked up before any lock is taken, so that a request that is refused or fails here leaves none behind
        final List<String> runningJobNames = getRunningJobNames();
        if (!runningJobNames.isEmpty()) {
            return refusedWhileJobsRun(REINDEX_CONFIG, runningJobNames);
        }
        final CoordinatorHelper coordinator = coordinator();
        final Set<String> settingPrefixes = targetPrefixes.stream().filter(p -> !LOG_PREFIX.equals(p)).collect(Collectors.toSet());
        // both this and the read-only state are leases, which are renewed for as long as the rebuild takes
        if (!coordinator.tryStartLease(REINDEX_CONFIG)) {
            return alreadyRunning(coordinator, REINDEX_CONFIG);
        }

        if (!settingPrefixes.isEmpty()) {
            // acquired here, so that every node refuses changes by the time the request is answered
            final boolean readOnly;
            try {
                readOnly = coordinator.tryStartLease(CONFIG_READ_ONLY);
            } catch (final RuntimeException | Error e) {
                coordinator.completeLease(REINDEX_CONFIG);
                throw e;
            }
            if (!readOnly) {
                coordinator.completeLease(REINDEX_CONFIG);
                return alreadyRunning(coordinator, CONFIG_READ_ONLY);
            }
            // looked up again under the lease, so that a job starting meanwhile is either found or does not run
            final List<String> jobNames;
            try {
                jobNames = getRunningJobNames();
            } catch (final RuntimeException | Error e) {
                releaseRebuildLocks(coordinator, settingPrefixes);
                throw e;
            }
            if (!jobNames.isEmpty()) {
                releaseRebuildLocks(coordinator, settingPrefixes);
                return refusedWhileJobsRun(REINDEX_CONFIG, jobNames);
            }
        }

        final Runnable rebuild = () -> {
            try {
                boolean success = true;
                if (!settingPrefixes.isEmpty()) {
                    try {
                        success = searchEngineClient().reindexConfigIndices(loadBulkData, settingPrefixes);
                    } finally {
                        coordinator.completeLease(CONFIG_READ_ONLY);
                    }
                }
                // the log indices are written by the system all the time, and rebuilding them can take long
                if (targetPrefixes.contains(LOG_PREFIX)) {
                    success &= searchEngineClient().reindexConfigIndices(loadBulkData, Set.of(LOG_PREFIX));
                }
                if (!success) {
                    logger.warn("Failed to rebuild config indices");
                }
            } catch (final Exception e) {
                logger.warn("Failed to rebuild config indices", e);
            } finally {
                coordinator.completeLease(REINDEX_CONFIG);
            }
        };
        try {
            newRebuildThread(rebuild).start();
        } catch (final RuntimeException | Error e) {
            // no thread will release them, and the lease would be renewed for as long as this node runs
            releaseRebuildLocks(coordinator, settingPrefixes);
            throw e;
        }
        return started();
    }

    private OperationResult refusedWhileJobsRun(final String operationName, final List<String> jobNames) {
        logger.info("Did not start the maintenance operation, because jobs are running: operation={}, jobs={}", operationName, jobNames);
        return new OperationResult(Outcome.JOBS_RUNNING, null, null, null, String.join(", ", jobNames));
    }

    private OperationResult refusedWhileRunning(final CoordinatorHelper coordinator, final String operationName, final String runningName) {
        logger.info("Did not start the maintenance operation, because another one is running: operation={}, running={}", operationName,
                runningName);
        return alreadyRunning(coordinator, runningName);
    }

    private void releaseRebuildLocks(final CoordinatorHelper coordinator, final Set<String> settingPrefixes) {
        if (!settingPrefixes.isEmpty()) {
            coordinator.completeLease(CONFIG_READ_ONLY);
        }
        coordinator.completeLease(REINDEX_CONFIG);
    }

    /**
     * Returns the names of the jobs that keep the maintenance operations from being started. These are all jobs
     * running on any instance, because they may be writing what an operation copies, closes or deletes.
     *
     * @return the job names in alphabetical order, empty if no job is running
     * @throws FessSystemException if the jobs cannot be listed
     */
    protected List<String> getRunningJobNames() {
        return coordinator().getRunningJobNames().stream().distinct().sorted().toList();
    }

    /**
     * Creates the thread that rebuilds the configuration indices.
     *
     * @param rebuild the rebuild
     * @return the thread, which is not started
     */
    protected Thread newRebuildThread(final Runnable rebuild) {
        return new Thread(rebuild, "rebuild-config-indices");
    }

    /**
     * Tells whether the settings and users must not be changed now, because a node is rebuilding the
     * configuration or user indices.
     *
     * @return true while the indices are rebuilt
     */
    public boolean isReadOnly() {
        return coordinator().isOperationRunning(CONFIG_READ_ONLY);
    }

    /**
     * Tells whether a node is copying the documents into a new index now. What is written to the documents meanwhile
     * is missing from the new index.
     *
     * @return true while the documents are reindexed
     */
    public boolean isReindexing() {
        return coordinator().isOperationRunning(REINDEX);
    }

    /**
     * Refuses to go on while the documents are reindexed. A job that writes documents calls this before it writes,
     * and after it has been registered as running: a reindex takes its lock before it looks for running jobs, so one
     * of the two sees the other.
     *
     * @throws JobProcessingException while the documents are reindexed
     */
    public void checkNotReindexing() {
        if (isReindexing()) {
            throw new JobProcessingException("The job was not run because documents are being reindexed. Run it again after the reindex.");
        }
    }

    /**
     * Returns the running state of the maintenance operations.
     *
     * @return the state of each operation
     */
    public List<OperationStatus> getOperationStatuses() {
        final CoordinatorHelper coordinator = coordinator();
        return Stream.of(REINDEX, RELOAD_DOC_INDEX, CLEAR_CRAWLER_INDEX, REINDEX_CONFIG)
                .map(name -> getOperationStatus(coordinator, name))
                .toList();
    }

    private OperationStatus getOperationStatus(final CoordinatorHelper coordinator, final String name) {
        final OperationStatus idle = new OperationStatus(name, false, null, null);
        if (!coordinator.isOperationRunning(name)) {
            return idle;
        }
        // the operation may end between the two reads, which leaves no information
        return coordinator.getOperationInfo(name)
                .map(info -> new OperationStatus(name, true, info.hostname, info.createdTime))
                .orElse(idle);
    }

    private OperationResult started() {
        return new OperationResult(Outcome.STARTED, null, null, null);
    }

    private OperationResult alreadyRunning(final CoordinatorHelper coordinator, final String name) {
        final String hostname = coordinator.getOperationInfo(name).map(info -> info.hostname).orElse("unknown");
        return new OperationResult(Outcome.ALREADY_RUNNING, hostname, null, null);
    }

    /**
     * Creates the ID of a diagnostic download, which names the ZIP file and its top directory.
     *
     * @return the diagnostic ID
     */
    public String createDiagnosticId() {
        return "log" + new SimpleDateFormat("yyyyMMddHHmm").format(ComponentUtil.getSystemHelper().getCurrentTime());
    }

    /**
     * Writes the diagnostic logs and system information as a ZIP file.
     *
     * @param out the stream to write the ZIP file to
     * @param diagnosticId the ID returned by {@link #createDiagnosticId()}
     * @throws IOException if the ZIP file cannot be written
     */
    public void writeDiagnostic(final OutputStream out, final String diagnosticId) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            writeLogFiles(zos, diagnosticId);
            writeSystemProperties(zos, diagnosticId);
            writeFessBasicConfig(zos, diagnosticId);
            writeFessConfig(zos, diagnosticId);
            writeFesenCat(zos, diagnosticId);
            writeFesenJson(zos, diagnosticId);
        }
    }

    /**
     * Writes OpenSearch JSON API responses to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     */
    protected void writeFesenJson(final ZipOutputStream zos, final String id) {
        writeElastisearchJsonApi(zos, id, "cluster", "health");
        writeElastisearchJsonApi(zos, id, "cluster", "state");
        writeElastisearchJsonApi(zos, id, "cluster", "stats");
        writeElastisearchJsonApi(zos, id, "cluster", "pending_tasks");
        writeElastisearchJsonApi(zos, id, "nodes", "stats");
        writeElastisearchJsonApi(zos, id, "nodes", "_all");
        writeElastisearchJsonApi(zos, id, "nodes", "usage");
        writeElastisearchJsonApi(zos, id, "remote", "info");
        writeElastisearchJsonApi(zos, id, "tasks", "");
        writeElastisearchJsonApi(zos, id, "nodes", "hot_threads");
    }

    /**
     * Writes a specific OpenSearch API response to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     * @param v1 the first part of the API path (e.g., "cluster", "nodes")
     * @param v2 the second part of the API path (e.g., "health", "stats")
     */
    protected void writeElastisearchJsonApi(final ZipOutputStream zos, final String id, final String v1, final String v2) {
        final ZipEntry entry = new ZipEntry(id + "/es_" + v1 + "_" + v2 + ".json");
        try {
            zos.putNextEntry(entry);
            try (CurlResponse response = ComponentUtil.getCurlHelper().get("/_" + v1 + "/" + v2).execute()) {
                CopyUtil.copy(response.getContentAsStream(), zos);
            }
        } catch (final Exception e) {
            logger.warn("Failed to access /_{}/{}", v1, v2, e);
        }
    }

    /**
     * Writes OpenSearch CAT API responses to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     */
    protected void writeFesenCat(final ZipOutputStream zos, final String id) {
        Arrays.stream(CAT_NAMES).forEach(name -> {
            final ZipEntry entry = new ZipEntry(id + "/es_cat_" + name + ".txt");
            try {
                zos.putNextEntry(entry);
                try (CurlResponse response = ComponentUtil.getCurlHelper().get("/_cat/" + getCatEndpoint(name)).param("v", "").execute()) {
                    CopyUtil.copy(response.getContentAsStream(), zos);
                }
            } catch (final Exception e) {
                logger.warn("Failed to access /_cat/{}", name, e);
            }
        });
    }

    /**
     * Returns the CAT endpoint that serves the given diagnostic name. {@code _cat/master} is a deprecated alias of
     * {@code _cat/cluster_manager}, and the engine logs a deprecation for every use of it; the entry in the ZIP keeps
     * the name {@code master}.
     *
     * @param name the diagnostic name in {@link #CAT_NAMES}
     * @return the name of the CAT endpoint to request
     */
    protected String getCatEndpoint(final String name) {
        return "master".equals(name) ? "cluster_manager" : name;
    }

    /**
     * Writes Fess configuration properties to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     */
    protected void writeFessConfig(final ZipOutputStream zos, final String id) {
        final FessConfig fessConfig = fessConfig();
        if (fessConfig instanceof SimpleImpl) {
            final Properties prop = new Properties();
            ((SimpleImpl) fessConfig).keySet().stream().forEach(k -> prop.setProperty(k, maskIfSensitive(k, fessConfig.get(k))));

            final ZipEntry entry = new ZipEntry(id + "/fess_config.properties");
            try {
                zos.putNextEntry(entry);
                prop.store(zos, getHostInfo());
            } catch (final IOException e) {
                logger.warn("Failed to access fess_config.properties.", e);
            }
        }
    }

    /**
     * Writes Fess basic configuration data in bulk format to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     */
    protected void writeFessBasicConfig(final ZipOutputStream zos, final String id) {
        final String index = AdminBackupAction.resolveBackupIndex("fess_basic_config");
        final ZipEntry entry = new ZipEntry(id + "/fess_basic_config.bulk");
        try {
            zos.putNextEntry(entry);
            SearchEngineUtil.scroll(index, hit -> {
                if (isAccessTokenIndex(hit.getIndex())) {
                    // The diagnostic is sent to support, and a token is a credential of the admin API.
                    return true;
                }
                final String data = "{\"index\":{\"_index\":\"" + index + "\",\"_id\":\"" + StringEscapeUtils.escapeJson(hit.getId())
                        + "\"}}\n" + toDiagnosticSource(hit.getIndex(), hit.getSourceAsString()) + "\n";
                try {
                    zos.write(data.getBytes(Constants.CHARSET_UTF_8));
                } catch (final IOException e) {
                    logger.warn("Failed to access /{}/{}.", index, hit.getId(), e);
                }
                return true;
            });
        } catch (final IOException e) {
            logger.warn("Failed to access /{}.", index, e);
        }
    }

    /**
     * Writes system properties to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     */
    protected void writeSystemProperties(final ZipOutputStream zos, final String id) {
        final ZipEntry entry = new ZipEntry(id + "/system.properties");
        try {
            zos.putNextEntry(entry);
            final Properties prop = new Properties();
            ComponentUtil.getSystemProperties()
                    .entrySet()
                    .forEach(e -> prop.setProperty(e.getKey().toString(), maskIfSensitive(e.getKey().toString(), e.getValue().toString())));
            prop.store(zos, getHostInfo());
        } catch (final IOException e) {
            logger.warn("Failed to access system.properties.", e);
        }
    }

    /**
     * Replaces the value of a sensitive key with the placeholder shown on the system info screen.
     * The key stays so that the diagnostic still tells which settings exist. Any other value has the
     * secrets of its {@code -D} options masked and the userinfo of the URLs in it removed, as the system
     * info screen shows it. The diagnostic is sent to support, so the value of a query parameter that
     * carries a credential, such as {@code ?key=}, is masked too.
     *
     * @param key the property key
     * @param value the property value
     * @return the placeholder if the key is sensitive, otherwise the value without those secrets
     */
    protected static String maskIfSensitive(final String key, final String value) {
        return AdminSysteminfoAction.isMaskedValue(key) ? AdminSysteminfoAction.MASKED_VALUE
                : CredentialUrlUtil.maskCredentialQueryInText(
                        CredentialUrlUtil.removeUserInfoInText(AdminSysteminfoAction.maskSettingValue(key, value)),
                        AdminSysteminfoAction.MASKED_VALUE);
    }

    /**
     * Returns the source of a fess_basic_config document as it is written to the diagnostic. The diagnostic
     * is sent to support and never restored, so the values that can carry a credential are replaced with the
     * placeholder shown on the system info screen: the value of a request header, the password of a web or
     * file authentication (even one in the {@code {cipher}} form), the script of a scheduled job and a script
     * used as the replacement of a path mapping as a whole, and the value of every {@code name=value} line of the parameters and of a data store script. A
     * line of those that is not of that form is replaced as a whole. The URLs and paths of a crawl
     * configuration, a path mapping and a label, which may be regular expressions, lose their userinfo and
     * the value of every query parameter. The names and the other fields stay so that the diagnostic still tells which settings
     * exist. A document of any other index is returned as it is.
     *
     * @param index the name of the index the document was read from
     * @param source the source of the document
     * @return the source to write to the diagnostic
     */
    protected static String toDiagnosticSource(final String index, final String source) {
        if (index == null || source == null) {
            return source;
        }
        final Map<String, UnaryOperator<String>> masks = getDiagnosticMasks(index.substring(index.lastIndexOf('.') + 1));
        if (masks.isEmpty()) {
            return source;
        }
        try {
            final ObjectMapper mapper = new ObjectMapper();
            final Map<String, Object> doc = mapper.readValue(source, new TypeReference<Map<String, Object>>() {
            });
            boolean masked = false;
            for (final Map.Entry<String, UnaryOperator<String>> entry : masks.entrySet()) {
                if (doc.get(entry.getKey()) instanceof final String value && !value.isEmpty()) {
                    final String maskedValue = entry.getValue().apply(value);
                    if (!maskedValue.equals(value)) {
                        doc.put(entry.getKey(), maskedValue);
                        masked = true;
                    }
                }
            }
            return masked ? mapper.writeValueAsString(doc) : source;
        } catch (final RuntimeException e) {
            logger.warn("Failed to mask the stored credentials of a document in {}.", index, e);
            return "{}";
        }
    }

    private static Map<String, UnaryOperator<String>> getDiagnosticMasks(final String type) {
        final UnaryOperator<String> whole = value -> AdminSysteminfoAction.MASKED_VALUE;
        final UnaryOperator<String> lines = MaintenanceHelper::maskParameterLines;
        final UnaryOperator<String> urls = MaintenanceHelper::maskUrls;
        return switch (type) {
        case "request_header" -> Map.of("value", whole);
        case "web_authentication", "file_authentication" -> Map.of("password", whole, "parameters", lines);
        case "data_config" -> Map.of("handlerParameter", lines, "handlerScript", lines);
        case "web_config" -> Map.of("configParameter", lines, "urls", urls, "includedUrls", urls, "excludedUrls", urls, "includedDocUrls",
                urls, "excludedDocUrls", urls);
        case "file_config" -> Map.of("configParameter", lines, "paths", urls, "includedPaths", urls, "excludedPaths", urls,
                "includedDocPaths", urls, "excludedDocPaths", urls);
        case "path_mapping" -> Map.of("regex", urls, "replacement", MaintenanceHelper::maskReplacement);
        case "label_type" -> Map.of("includedPaths", urls, "excludedPaths", urls);
        case "scheduled_job" -> Map.of("scriptData", whole);
        default -> Map.of();
        };
    }

    private static String maskParameterLines(final String text) {
        return TEXT_LINE_PATTERN.matcher(text).replaceAll(result -> {
            final String line = result.group();
            if (StringUtil.isBlank(line)) {
                return Matcher.quoteReplacement(line);
            }
            final Matcher matcher = PARAMETER_LINE_PATTERN.matcher(line);
            return Matcher.quoteReplacement(
                    matcher.matches() ? matcher.group(1) + AdminSysteminfoAction.MASKED_VALUE : AdminSysteminfoAction.MASKED_VALUE);
        });
    }

    /** A replacement of a path mapping is either a URL or, after the name of a script engine, a script. */
    private static String maskReplacement(final String replacement) {
        final int separatorIndex = replacement.indexOf(':');
        if (separatorIndex > 0) {
            final String engineName = replacement.substring(0, separatorIndex);
            // the names of SCRIPT_ENGINE_NAMES too: their scripts stay stored when the engine plugin is removed
            if (PathMappingHelper.SCRIPT_ENGINE_NAMES.contains(engineName.toLowerCase(Locale.ROOT))
                    || ComponentUtil.getScriptEngineFactory().hasScriptEngine(engineName)) {
                return engineName + ":" + AdminSysteminfoAction.MASKED_VALUE;
            }
        }
        return maskUrls(replacement);
    }

    private static String maskUrls(final String text) {
        return URL_PARAMETER_PATTERN.matcher(URL_USER_INFO_PATTERN.matcher(text).replaceAll("$1"))
                .replaceAll("$1" + AdminSysteminfoAction.MASKED_VALUE);
    }

    /**
     * Checks if an index of fess_basic_config holds access tokens.
     *
     * @param index the name of the index a document was read from
     * @return true if the index holds access tokens
     */
    protected static boolean isAccessTokenIndex(final String index) {
        return index != null && index.contains(".access_token");
    }

    /**
     * Writes log files from the log directory to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     */
    protected void writeLogFiles(final ZipOutputStream zos, final String id) {
        final String logFilePath = ComponentUtil.getSystemHelper().getLogFilePath();
        if (StringUtil.isNotBlank(logFilePath)) {
            final Path logDirPath = Paths.get(logFilePath);
            try (Stream<Path> stream = Files.list(logDirPath)) {
                stream.filter(entry -> isLogFilename(entry.getFileName().toString())).forEach(filePath -> {
                    final ZipEntry entry = new ZipEntry(id + "/" + filePath.getFileName().toString());
                    try {
                        zos.putNextEntry(entry);
                        final long len = Files.copy(filePath, zos);
                        if (logger.isDebugEnabled()) {
                            logger.debug("Log file: name={}, size={}", filePath.getFileName(), len);
                        }
                    } catch (final IOException e) {
                        logger.warn("Failed to access {}", filePath, e);
                    }
                });
            } catch (final Exception e) {
                logger.warn("Failed to access log files.", e);
            }
        }
    }

    /**
     * Gets host information including hostname and IP address.
     *
     * @return formatted string containing hostname and IP address
     */
    protected String getHostInfo() {
        final StringBuilder buf = new StringBuilder();
        try {
            final InetAddress ia = InetAddress.getLocalHost();
            final String hostname = ia.getHostName();
            if (StringUtil.isNotBlank(hostname)) {
                buf.append(hostname);
            }
            final String ip = IpAddressUtil.getUrlHost(ia);
            if (StringUtil.isNotBlank(ip)) {
                if (buf.length() > 0) {
                    buf.append(" : ");
                }
                buf.append(ip);
            }
        } catch (final Exception e) {
            // ignore
        }
        return buf.toString();
    }

    /**
     * Checks if the given filename is a log file based on its extension.
     *
     * @param name the filename to check
     * @return true if the file is a log file (.log or .log.gz), false otherwise
     */
    protected boolean isLogFilename(final String name) {
        return name.endsWith(".log") || name.endsWith(".log.gz");
    }

    /**
     * Returns the Fess configuration.
     *
     * @return the Fess configuration
     */
    protected FessConfig fessConfig() {
        return ComponentUtil.getFessConfig();
    }

    /**
     * Returns the helper that locks the maintenance operations across the instances.
     *
     * @return the coordinator helper
     */
    protected CoordinatorHelper coordinator() {
        return ComponentUtil.getCoordinatorHelper();
    }

    /**
     * Returns the search engine client.
     *
     * @return the search engine client
     */
    protected SearchEngineClient searchEngineClient() {
        return ComponentUtil.getSearchEngineClient();
    }
}
