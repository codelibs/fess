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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.timer.TimeoutManager;
import org.codelibs.fess.app.logic.AccessContextLogic;
import org.codelibs.fess.app.service.JobLogService;
import org.codelibs.fess.app.service.ScheduledJobService;
import org.codelibs.fess.app.service.UserService;
import org.codelibs.fess.helper.JobHelper;
import org.codelibs.fess.helper.MissingScriptEngineReporter;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.config.exentity.ScheduledJob;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.SystemUtil;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.core.time.TimeManager;
import org.lastaflute.job.LaCron;
import org.lastaflute.job.LaJob;
import org.lastaflute.job.LaJobRunner;
import org.lastaflute.job.LaJobScheduler;

import jakarta.annotation.Resource;

/**
 * Job scheduler for managing all scheduled jobs in Fess.
 * Implements LaJobScheduler to handle job scheduling and execution.
 */
public class AllJobScheduler implements LaJobScheduler {

    private static final Logger logger = LogManager.getLogger(AllJobScheduler.class);

    /** Application type identifier for job context */
    protected static final String APP_TYPE = "JOB";

    /**
     * Default constructor.
     */
    public AllJobScheduler() {
        // Default constructor
    }

    @Resource
    private TimeManager timeManager;

    @Resource
    private FessConfig fessConfig;

    @Resource
    private AccessContextLogic accessContextLogic;

    /** The service that reads the scheduled jobs */
    @Resource
    protected ScheduledJobService scheduledJobService;

    /** The helper that tells the current time */
    @Resource
    protected SystemHelper systemHelper;

    /** The helper that registers the jobs */
    @Resource
    protected JobHelper jobHelper;

    /** The service that closes the job logs of jobs that stopped updating them */
    @Resource
    protected JobLogService jobLogService;

    /** Interval in seconds to check for job logs that are no longer updated */
    protected int jobLogCheckInterval = 60;

    /** The job class to be executed by this scheduler */
    protected Class<? extends LaJob> jobClass = ScriptExecutorJob.class;

    /** The timestamp when the scheduler was last updated */
    protected long schedulerTime;

    /**
     * Time in seconds to look back before the last sync. The update time of a job is set before the job is written,
     * so a job can show up in the index with a time before a sync that did not find it.
     */
    protected int syncOverlap = 60;

    /** The update times, by job ID, of the jobs found by the last sync */
    protected Map<String, Long> lastUpdatedJobs = Map.of();

    @Override
    public void schedule(final LaCron cron) {
        schedulerTime = systemHelper.getCurrentTimeAsLong();
        scheduledJobService.start(cron);
        // Every script engine plugin has registered by now, and nothing has run yet.
        new MissingScriptEngineReporter().report();
        // The user index exists by now. Only the webapp reports: it is the process that stores users.
        if (SystemUtil.isWebappProcess()) {
            try {
                ComponentUtil.getComponent(UserService.class).reportLocalUsernameProblems();
            } catch (final RuntimeException e) {
                logger.debug("Could not report the local user names.", e);
            }
        }

        updateJobLogStatus();
        TimeoutManager.getInstance().addTimeoutTarget(this::updateJobLogStatus, jobLogCheckInterval, true);

        TimeoutManager.getInstance().addTimeoutTarget(this::updateScheduledJobs, fessConfig.getSchedulerMonitorIntervalAsInteger(), true);
    }

    /**
     * Registers the jobs that were changed since the last run, on this or another instance.
     */
    protected void updateScheduledJobs() {
        if (logger.isDebugEnabled()) {
            logger.debug("Updating scheduled jobs: time={}", schedulerTime);
        }
        final long now = systemHelper.getCurrentTimeAsLong();
        final List<ScheduledJob> scheduledJobs;
        try {
            scheduledJobs = scheduledJobService.getScheduledJobListAfter(schedulerTime - syncOverlap * 1000L);
        } catch (final Exception e) {
            // Repeats while the search engine is away. The sync position stays, so the next run reads these jobs again.
            logger.warn("Failed to read the scheduled jobs: reason={}", describe(e));
            if (logger.isDebugEnabled()) {
                logger.debug("Failed to read the scheduled jobs.", e);
            }
            return;
        }
        final Map<String, Long> updatedJobs = new HashMap<>();
        scheduledJobs.forEach(scheduledJob -> {
            final Long updatedTime = scheduledJob.getUpdatedTime();
            updatedJobs.put(scheduledJob.getId(), updatedTime);
            if (updatedTime.equals(lastUpdatedJobs.get(scheduledJob.getId()))) {
                return;
            }
            if (logger.isDebugEnabled()) {
                logger.debug("Updating job schedule: name={}", scheduledJob.getName());
            }
            try {
                jobHelper.register(scheduledJob);
            } catch (final Exception e) {
                logger.error("Failed to update schedule: job={}", scheduledJob, e);
            }
        });
        lastUpdatedJobs = updatedJobs;
        schedulerTime = now;
    }

    /**
     * Marks the job logs of running jobs that stopped updating them as failed. Every instance does this, so a log
     * left by an instance that is gone is closed by any other one, or by the same one after a restart.
     */
    protected void updateJobLogStatus() {
        try {
            jobLogService.updateStatus();
        } catch (final Exception e) {
            // Every minute while the search engine is away: one line with the root cause, the stack trace is at DEBUG.
            logger.warn("Failed to update the status of job logs: reason={}", describe(e));
            if (logger.isDebugEnabled()) {
                logger.debug("Failed to update the status of job logs.", e);
            }
        }
    }

    /**
     * Describes a failure in one line: the exception and, if it differs, its root cause.
     *
     * @param e the failure
     * @return the description
     */
    protected static String describe(final Exception e) {
        final Throwable root = ExceptionUtils.getRootCause(e);
        return root == null || root == e ? e.toString() : e + " (cause: " + root + ")";
    }

    @Override
    public LaJobRunner createRunner() {
        return new LaJobRunner().useAccessContext(
                resource -> accessContextLogic.create(resource, OptionalThing::empty, OptionalThing::empty, () -> APP_TYPE));
    }

    /**
     * Sets the job class to be executed by this scheduler.
     *
     * @param jobClass the job class to set
     */
    public void setJobClass(final Class<? extends LaJob> jobClass) {
        this.jobClass = jobClass;
    }
}
