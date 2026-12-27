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
package org.codelibs.fess.app.job;

import java.util.UUID;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.timer.TimeoutTask;
import org.codelibs.fess.Constants;
import org.codelibs.fess.exception.ScheduledJobException;
import org.codelibs.fess.exception.ScriptEngineException;
import org.codelibs.fess.helper.CoordinatorHelper;
import org.codelibs.fess.helper.JobHelper;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.job.JobExecutor;
import org.codelibs.fess.opensearch.config.exentity.JobLog;
import org.codelibs.fess.opensearch.config.exentity.ScheduledJob;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.lastaflute.job.JobManager;
import org.lastaflute.job.LaJob;
import org.lastaflute.job.LaJobRuntime;
import org.lastaflute.job.exception.JobStoppedException;
import org.lastaflute.job.key.LaJobUnique;

/**
 * This job executes a script.
 */
public class ScriptExecutorJob implements LaJob {
    /**
     * Constructor.
     */
    public ScriptExecutorJob() {
    }

    private static final Logger logger = LogManager.getLogger(ScriptExecutorJob.class);

    @Override
    public void run(final LaJobRuntime runtime) {
        final JobHelper jobHelper = ComponentUtil.getJobHelper();
        try {
            jobHelper.setJobRuntime(runtime);
            process(runtime);
        } finally {
            jobHelper.setJobRuntime(null);
        }
    }

    /**
     * Processes the job.
     * @param runtime The job runtime.
     */
    protected void process(final LaJobRuntime runtime) {
        if (!runtime.getParameterMap().containsKey(Constants.SCHEDULED_JOB)) {
            logger.warn("Scheduled job is empty: key={}", Constants.SCHEDULED_JOB);
            runtime.getJobUnique().ifPresent(jobUnique -> removeDeletedJob(jobUnique.value()));
            return;
        }
        // Stopping a job also interrupts its thread, and an interrupted thread cannot read or write the job log.
        // The stop stays requested, so it is checked again just before the script runs.
        Thread.interrupted();

        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
        final JobManager jobManager = ComponentUtil.getJobManager();
        final ScheduledJob scheduledJob = (ScheduledJob) runtime.getParameterMap().get(Constants.SCHEDULED_JOB);
        final String id = scheduledJob.getId();
        final String target = scheduledJob.getTarget();
        if (!ComponentUtil.getFessConfig().isSchedulerTarget(target)) {
            logger.info("Ignoring job: name={}, id={}, target={}", scheduledJob.getName(), id, scheduledJob.getTarget());
            return;
        }

        // Checked before isAvailable(), which unregisters a job that it cannot find while its index is rebuilt.
        if (ComponentUtil.getComponent(MaintenanceHelper.class).isReadOnly()) {
            reportNotStartedDuringRebuild(scheduledJob);
            return;
        }

        final JobHelper jobHelper = ComponentUtil.getJobHelper();
        if (!jobHelper.isAvailable(id)) {
            logger.info("Job is unavailable, unregistering: id={}", id);
            jobHelper.unregister(scheduledJob);
            return;
        }

        final JobLog jobLog = new JobLog(scheduledJob);
        final String jobLogId = (String) runtime.getParameterMap().get(Constants.JOB_LOG_ID);
        // The id is fixed before the first write: a stop can interrupt that write after the engine has applied it,
        // and the result has to go to the same job log.
        jobLog.setId(jobLogId != null ? jobLogId : UUID.randomUUID().toString().replace("-", ""));
        final String scriptType = scheduledJob.getScriptType();
        final String script = scheduledJob.getScriptData();

        final JobExecutor jobExecutor = ComponentUtil.getJobExecutor(scriptType);
        if (jobExecutor == null) {
            throw new ScheduledJobException("No jobExecutor: " + scriptType);
        }

        if (!jobManager.findJobByUniqueOf(LaJobUnique.of(id)).isPresent()) {
            if (logger.isDebugEnabled()) {
                logger.debug("Job is running: id={}", id);
            }
            return;
        }

        // Every run is registered, with or without a job log, so that a maintenance operation on any instance sees it.
        final CoordinatorHelper coordinatorHelper = ComponentUtil.getCoordinatorHelper();
        final String runningJobId = coordinatorHelper.startJob(scheduledJob.getName());
        TimeoutTask task = null;
        try {
            if (scheduledJob.isLoggingEnabled()) {
                jobHelper.store(jobLog);
                task = jobHelper.startMonitorTask(jobLog);
            }

            // A rebuild can have started since the check above. It takes the lease before it looks for running
            // jobs, so one that did not see this run registered is seen now.
            if (ComponentUtil.getComponent(MaintenanceHelper.class).isReadOnly()) {
                reportNotStartedDuringRebuild(scheduledJob);
                jobLog.setJobStatus(Constants.FAIL);
                jobLog.setScriptResult("The job was not started because the configuration indices are being rebuilt.");
                return;
            }

            if (isStopRequested(runtime)) {
                logger.warn("Job was stopped before it started: id={}", id);
                jobLog.setJobStatus(Constants.FAIL);
                jobLog.setScriptResult("The job was stopped before it started.");
                return;
            }

            if (logger.isDebugEnabled()) {
                logger.debug("Starting job: id={}, scriptType={}, script={}", id, scriptType, script);
            } else if (scheduledJob.isLoggingEnabled() && logger.isInfoEnabled()) {
                logger.info("Starting job: id={}", id);
            }

            final Object ret = jobExecutor.execute(scriptType, script);
            if (ret == null) {
                if (scheduledJob.isLoggingEnabled() && logger.isInfoEnabled()) {
                    logger.info("Finished job: id={}", id);
                }
            } else {
                if (scheduledJob.isLoggingEnabled() && logger.isInfoEnabled()) {
                    logger.info("Finished job: id={}, returnValue:\n{}", id, ret);
                }
                // the result is a keyword field, which the search engine refuses at 32,766 bytes or
                // more; the failure message below is cut the same way
                jobLog.setScriptResult(systemHelper.abbreviateLongText(ret.toString()));
            }
            jobLog.setJobStatus(Constants.OK);
        } catch (final Throwable t) {
            if (isMissingScriptEngine(scriptType, t)) {
                reportMissingScriptEngine(id, scriptType, t);
            } else if (isInterruptedJob(t)) {
                reportInterruptedJob(id, script, t);
            } else {
                logger.warn("Failed to execute job: id={}, script={}", id, script, t);
            }
            jobLog.setJobStatus(Constants.FAIL);
            jobLog.setScriptResult(systemHelper.abbreviateLongText(t.getLocalizedMessage()));
        } finally {
            jobLog.setEndTime(ComponentUtil.getSystemHelper().getCurrentTimeAsLong());
            if (logger.isDebugEnabled()) {
                logger.debug("jobLog={}", jobLog);
            }
            try {
                if (scheduledJob.isLoggingEnabled()) {
                    // a stop that arrived meanwhile must not keep the result from being written
                    Thread.interrupted();
                    jobHelper.store(jobLog);
                }
            } finally {
                if (task != null) {
                    // TimeoutManager removes a canceled task, and keeps a stopped one.
                    task.cancel();
                }
                // after the result is stored, which a rebuild must not miss either
                coordinatorHelper.completeJob(runningJobId);
            }
        }
    }

    /**
     * Removes the registration of a job that does not exist any more. It is left when the job was deleted on another
     * instance, or while this one synced the job schedules, because the sync only registers jobs.
     *
     * @param id the id of the job
     */
    protected void removeDeletedJob(final String id) {
        // A job is not found either while its index is rebuilt, so it is read again when no rebuild is running.
        final JobHelper jobHelper = ComponentUtil.getJobHelper();
        if (ComponentUtil.getComponent(MaintenanceHelper.class).isReadOnly() || jobHelper.isAvailable(id)) {
            return;
        }
        logger.info("Job is deleted, removing its registration: id={}", id);
        final ScheduledJob scheduledJob = new ScheduledJob();
        scheduledJob.setId(id);
        jobHelper.remove(scheduledJob);
    }

    /**
     * Reports a job that is not started because the configuration indices are being rebuilt.
     *
     * @param scheduledJob the job
     */
    protected void reportNotStartedDuringRebuild(final ScheduledJob scheduledJob) {
        final String message = "Job is not started while the configuration indices are rebuilt: name={}, id={}";
        if (scheduledJob.isLoggingEnabled()) {
            logger.warn(message, scheduledJob.getName(), scheduledJob.getId());
        } else {
            logger.info(message, scheduledJob.getName(), scheduledJob.getId());
        }
    }

    /**
     * Tells whether a stop of the job has been requested.
     *
     * @param runtime the job runtime
     * @return true if the job has been asked to stop
     */
    protected boolean isStopRequested(final LaJobRuntime runtime) {
        try {
            runtime.stopIfNeeds();
            return false;
        } catch (final JobStoppedException e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Stop is requested.", e);
            }
            return true;
        }
    }

    /**
     * Tells whether a job ended because its thread was interrupted, which is what stopping a running job does.
     *
     * @param t the failure
     * @return true if an {@link InterruptedException} is the failure or one of its causes
     */
    protected boolean isInterruptedJob(final Throwable t) {
        for (Throwable cause = t; cause != null; cause = cause.getCause()) {
            if (cause instanceof InterruptedException) {
                return true;
            }
        }
        return false;
    }

    /**
     * Reports a job that was interrupted. A stop requested by an operator is not a fault of the job, so the
     * stack trace is written at debug level only.
     *
     * @param id the id of the job
     * @param script the script of the job
     * @param t the failure
     */
    protected void reportInterruptedJob(final String id, final String script, final Throwable t) {
        logger.warn("Job was interrupted before it finished: id={}, script={}, message={}", id, script, t.getMessage());
        if (logger.isDebugEnabled()) {
            logger.debug("Interrupted job: id={}", id, t);
        }
    }

    /**
     * Tells whether a job failed only because its script engine is not registered.
     *
     * @param scriptType the script type of the job
     * @param t the failure
     * @return true if the failure is the missing engine
     */
    protected boolean isMissingScriptEngine(final String scriptType, final Throwable t) {
        return t instanceof ScriptEngineException && !ComponentUtil.getScriptEngineFactory().hasScriptEngine(scriptType);
    }

    /**
     * Reports a job whose script engine is not registered.
     *
     * <p>The failure repeats on every run of the job and its message already names the plugin to
     * install, so it is logged once per job, without the stack trace of a failure inside a script.
     * The failure is still recorded in the job log.</p>
     *
     * @param id the job id
     * @param scriptType the script type of the job
     * @param t the failure
     */
    protected void reportMissingScriptEngine(final String id, final String scriptType, final Throwable t) {
        if (!LogUtil.warnOnce(logger, id,
                "Failed to execute job: id={}, scriptType={}. {} This is not logged again for this job until Fess restarts.", id,
                scriptType, t.getMessage()) && logger.isDebugEnabled()) {
            logger.debug("Failed to execute job: id={}, scriptType={}", id, scriptType, t);
        }
    }

}
