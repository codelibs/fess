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

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.codelibs.core.timer.TimeoutManager;
import org.codelibs.core.timer.TimeoutTask;
import org.codelibs.fess.Constants;
import org.codelibs.fess.exception.JobProcessingException;
import org.codelibs.fess.exception.ScriptEngineException;
import org.codelibs.fess.helper.JobHelper;
import org.codelibs.fess.helper.CoordinatorHelper;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.job.JobExecutor;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.config.exentity.JobLog;
import org.codelibs.fess.opensearch.config.exentity.ScheduledJob;
import org.codelibs.fess.script.ScriptEngine;
import org.codelibs.fess.script.ScriptEngineFactory;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalThing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.lastaflute.job.LaJob;
import org.lastaflute.job.LaJobRuntime;
import org.lastaflute.job.LaScheduledJob;
import org.lastaflute.job.JobManager;
import org.lastaflute.job.exception.JobStoppedException;
import org.lastaflute.job.key.LaJobUnique;
import org.lastaflute.job.mock.MockJobRuntime;

public class ScriptExecutorJobTest extends UnitFessTestCase {

    @Override
    protected boolean isUseOneTimeContainer() {
        return true;
    }

    /** What a run did, in order: the registration of the job, its job log, its script and the release. */
    private final List<String> steps = new ArrayList<>();

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        ComponentUtil.register(new CoordinatorHelper() {
            @Override
            public String startJob(final String jobName) {
                steps.add("start:" + jobName);
                return "job-1";
            }

            @Override
            public void completeJob(final String jobId) {
                steps.add("complete:" + jobId);
            }
        }, "coordinatorHelper");
        registerReadOnly(false);
    }

    private static void registerReadOnly(final boolean readOnly) {
        ComponentUtil.register(new MaintenanceHelper() {
            @Override
            public boolean isReadOnly() {
                return readOnly;
            }
        }, MaintenanceHelper.class.getCanonicalName());
    }

    @Test
    public void test_process_doesNotStartAJobWhileTheSettingsAreReadOnly() {
        for (final boolean logging : new boolean[] { true, false }) {
            final ScheduledJob scheduledJob = createTestScheduledJob("readonly-" + logging, logging);
            final AtomicReference<JobLog> storedJobLog = new AtomicReference<>();
            final List<String> executed = new ArrayList<>();
            registerComponents(scheduledJob, storedJobLog, new JobExecutor() {
                @Override
                public Object execute(final String scriptType, final String script) {
                    executed.add(script);
                    return "OK";
                }
            });
            ComponentUtil.register(new JobHelper() {
                @Override
                public boolean isAvailable(final String id) {
                    throw new AssertionError("the index of the jobs may not exist now");
                }
            }, "jobHelper");
            registerReadOnly(true);

            final LogCapturingAppender appender = LogCapturingAppender.attach(ScriptExecutorJob.class);
            try {
                runJob(scheduledJob);

                final List<LogEvent> events = appender.events()
                        .stream()
                        .filter(e -> e.getMessage().getFormattedMessage().startsWith("Job is not started"))
                        .toList();
                assertEquals(1, events.size());
                assertEquals(logging ? Level.WARN : Level.INFO, events.get(0).getLevel());
            } finally {
                appender.detach();
            }
            assertTrue(executed.isEmpty());
            assertNull(storedJobLog.get());
            assertTrue(steps.isEmpty(), steps.toString());
        }
    }

    @Test
    public void test_process_removesTheRegistrationOfADeletedJob() {
        assertEquals(List.of("job-1"), runJobThatWasNotFound(false, false));
    }

    @Test
    public void test_process_keepsTheRegistrationWhileTheSettingsAreReadOnly() {
        assertEquals(List.of(), runJobThatWasNotFound(true, false));
    }

    @Test
    public void test_process_keepsTheRegistrationOfAJobThatIsFoundAgain() {
        assertEquals(List.of(), runJobThatWasNotFound(false, true));
    }

    /** Runs a job that was not found when its run began, and returns the ids of the jobs that the run removed. */
    private List<String> runJobThatWasNotFound(final boolean readOnly, final boolean foundAgain) {
        final List<String> removed = new ArrayList<>();
        registerReadOnly(readOnly);
        ComponentUtil.register(new JobHelper() {
            @Override
            public boolean isAvailable(final String id) {
                return foundAgain;
            }

            @Override
            public void remove(final ScheduledJob scheduledJob) {
                removed.add(scheduledJob.getId());
            }
        }, "jobHelper");

        new ScriptExecutorJob().run(MockJobRuntime.of(ScriptExecutorJob.class, op -> op.uniqueBy("job-1")));
        return removed;
    }

    @Test
    public void test_process_registersEveryRunUntilItsResultIsStored() {
        for (final boolean logging : new boolean[] { true, false }) {
            for (final boolean failing : new boolean[] { false, true }) {
                final ScheduledJob scheduledJob = createTestScheduledJob("running-" + logging + "-" + failing, logging);
                steps.clear();
                registerComponents(scheduledJob, new AtomicReference<>(), new JobExecutor() {
                    @Override
                    public Object execute(final String scriptType, final String script) {
                        steps.add("execute");
                        if (failing) {
                            throw new IllegalStateException("failed");
                        }
                        return "OK";
                    }
                });
                ComponentUtil.register(new JobHelper() {
                    @Override
                    public boolean isAvailable(final String id) {
                        return true;
                    }

                    @Override
                    public void store(final JobLog jobLog) {
                        steps.add("store:" + jobLog.getJobStatus());
                    }

                    @Override
                    public TimeoutTask startMonitorTask(final JobLog jobLog) {
                        return null;
                    }
                }, "jobHelper");

                runJob(scheduledJob);

                final String result = failing ? Constants.FAIL : Constants.OK;
                assertEquals(logging ? List.of("start:Test Job", "store:running", "execute", "store:" + result, "complete:job-1")
                        : List.of("start:Test Job", "execute", "complete:job-1"), steps);
            }
        }
    }

    @Test
    public void test_process_doesNotRunAJobWithoutALogWhenARebuildStartsBeforeItIsRegistered() {
        final ScheduledJob scheduledJob = createTestScheduledJob("readonly-unlogged", false);
        registerComponents(scheduledJob, new AtomicReference<>(), new JobExecutor() {
            @Override
            public Object execute(final String scriptType, final String script) {
                steps.add("execute");
                return "OK";
            }
        });
        // the rebuild takes the lease after the first check and does not see the run that is not registered yet
        ComponentUtil.register(new MaintenanceHelper() {
            @Override
            public boolean isReadOnly() {
                return !steps.isEmpty();
            }
        }, MaintenanceHelper.class.getCanonicalName());

        runJob(scheduledJob);

        assertEquals(List.of("start:Test Job", "complete:job-1"), steps);
    }

    @Test
    public void test_process_doesNotRunAJobWhenARebuildStartsWhileItsLogIsStored() {
        final ScheduledJob scheduledJob = createTestScheduledJob("readonly-race", true);
        final AtomicReference<JobLog> storedJobLog = new AtomicReference<>();
        final List<String> executed = new ArrayList<>();
        registerComponents(scheduledJob, storedJobLog, new JobExecutor() {
            @Override
            public Object execute(final String scriptType, final String script) {
                executed.add(script);
                return "OK";
            }
        });
        // the rebuild takes the lease after the first check and does not see the job log that is not stored yet
        ComponentUtil.register(new MaintenanceHelper() {
            @Override
            public boolean isReadOnly() {
                return storedJobLog.get() != null;
            }
        }, MaintenanceHelper.class.getCanonicalName());

        runJob(scheduledJob);

        assertTrue(executed.isEmpty());
        assertEquals(Constants.FAIL, storedJobLog.get().getJobStatus());
        assertEquals("The job was not started because the configuration indices are being rebuilt.", storedJobLog.get().getScriptResult());
        assertNotNull(storedJobLog.get().getEndTime());
        assertEquals(List.of("start:Test Job", "complete:job-1"), steps);
    }

    public void test_ScriptExecutorJob_implementsLaJob() {
        final ScriptExecutorJob job = new ScriptExecutorJob();
        assertTrue(job instanceof LaJob);
    }

    public void test_ScriptExecutorJob_creation() {
        final ScriptExecutorJob job = new ScriptExecutorJob();
        assertNotNull(job);
    }

    // ===================================================================================
    //                                                   process() with JOB_LOG_ID
    //                                                   ============================

    @Test
    public void test_process_withJobLogId_setsIdOnJobLog() {
        final ScheduledJob scheduledJob = createTestScheduledJob("proc-1", true);
        final AtomicReference<JobLog> storedJobLog = new AtomicReference<>();

        registerComponents(scheduledJob, storedJobLog);

        // Create runtime with JOB_LOG_ID parameter
        final Map<String, Object> params = new HashMap<>();
        params.put(Constants.SCHEDULED_JOB, scheduledJob);
        params.put(Constants.JOB_LOG_ID, "pregenerated-abc123");

        final MockJobRuntime runtime = MockJobRuntime.of(ScriptExecutorJob.class, op -> op.params(() -> params));

        // Execute the real process() method
        final TestableScriptExecutorJob job = new TestableScriptExecutorJob();
        job.process(runtime);

        // Verify the JobLog was stored with the pre-generated ID
        assertNotNull(storedJobLog.get());
        assertEquals("pregenerated-abc123", storedJobLog.get().getId());
        assertEquals(Constants.OK, storedJobLog.get().getJobStatus());
    }

    @Test
    public void test_process_withoutJobLogId_assignsOne() {
        final ScheduledJob scheduledJob = createTestScheduledJob("proc-2", true);
        final AtomicReference<JobLog> storedJobLog = new AtomicReference<>();

        registerComponents(scheduledJob, storedJobLog);

        // Create runtime WITHOUT JOB_LOG_ID parameter
        final Map<String, Object> params = new HashMap<>();
        params.put(Constants.SCHEDULED_JOB, scheduledJob);

        final MockJobRuntime runtime = MockJobRuntime.of(ScriptExecutorJob.class, op -> op.params(() -> params));

        final TestableScriptExecutorJob job = new TestableScriptExecutorJob();
        job.process(runtime);

        // Verify the JobLog was stored with an ID of its own
        assertNotNull(storedJobLog.get());
        assertNotNull(storedJobLog.get().getId());
        assertEquals(Constants.OK, storedJobLog.get().getJobStatus());
    }

    @Test
    public void test_process_withNullJobLogId_assignsOne() {
        final ScheduledJob scheduledJob = createTestScheduledJob("proc-3", true);
        final AtomicReference<JobLog> storedJobLog = new AtomicReference<>();

        registerComponents(scheduledJob, storedJobLog);

        final Map<String, Object> params = new HashMap<>();
        params.put(Constants.SCHEDULED_JOB, scheduledJob);
        params.put(Constants.JOB_LOG_ID, null);

        final MockJobRuntime runtime = MockJobRuntime.of(ScriptExecutorJob.class, op -> op.params(() -> params));

        final TestableScriptExecutorJob job = new TestableScriptExecutorJob();
        job.process(runtime);

        assertNotNull(storedJobLog.get());
        assertNotNull(storedJobLog.get().getId());
    }

    @Test
    public void test_process_loggingDisabled_noJobLogStored() {
        final ScheduledJob scheduledJob = createTestScheduledJob("proc-4", false);
        final AtomicReference<JobLog> storedJobLog = new AtomicReference<>();

        registerComponents(scheduledJob, storedJobLog);

        final Map<String, Object> params = new HashMap<>();
        params.put(Constants.SCHEDULED_JOB, scheduledJob);
        params.put(Constants.JOB_LOG_ID, "should-not-be-stored");

        final MockJobRuntime runtime = MockJobRuntime.of(ScriptExecutorJob.class, op -> op.params(() -> params));

        final TestableScriptExecutorJob job = new TestableScriptExecutorJob();
        job.process(runtime);

        // When logging is disabled, store() is never called
        assertNull(storedJobLog.get());
    }

    // ===================================================================================
    //                                                                        Monitor task
    //                                                                        ============

    /** A canceled task is removed from TimeoutManager, which keeps a stopped one for the life of the process. */
    @Test
    public void test_process_cancelsTheMonitorTask() {
        final ScheduledJob scheduledJob = createTestScheduledJob("monitor-1", true);
        registerComponents(scheduledJob, new AtomicReference<>());
        final MonitorTaskJobHelper jobHelper = new MonitorTaskJobHelper(false);
        ComponentUtil.register(jobHelper, "jobHelper");

        runJob(scheduledJob);

        assertTrue(jobHelper.task.isCanceled());
    }

    @Test
    public void test_process_cancelsTheMonitorTaskWhenTheResultCannotBeStored() {
        final ScheduledJob scheduledJob = createTestScheduledJob("monitor-2", true);
        registerComponents(scheduledJob, new AtomicReference<>());
        final MonitorTaskJobHelper jobHelper = new MonitorTaskJobHelper(true);
        ComponentUtil.register(jobHelper, "jobHelper");

        try {
            runJob(scheduledJob);
            fail();
        } catch (final IllegalStateException e) {
            assertEquals("no search engine", e.getMessage());
        }

        assertTrue(jobHelper.task.isCanceled());
    }

    private void runJob(final ScheduledJob scheduledJob) {
        final Map<String, Object> params = new HashMap<>();
        params.put(Constants.SCHEDULED_JOB, scheduledJob);
        final MockJobRuntime runtime = MockJobRuntime.of(ScriptExecutorJob.class, op -> op.params(() -> params));
        new TestableScriptExecutorJob().process(runtime);
    }

    private static class MonitorTaskJobHelper extends JobHelper {
        private final boolean failToStoreResult;
        private TimeoutTask task;
        private int stores;

        MonitorTaskJobHelper(final boolean failToStoreResult) {
            this.failToStoreResult = failToStoreResult;
        }

        @Override
        public boolean isAvailable(final String id) {
            return true;
        }

        @Override
        public void store(final JobLog jobLog) {
            // the first store is the one at the start of the job
            if (++stores > 1 && failToStoreResult) {
                throw new IllegalStateException("no search engine");
            }
        }

        @Override
        public TimeoutTask startMonitorTask(final JobLog jobLog) {
            task = TimeoutManager.getInstance().addTimeoutTarget(() -> {}, 3600, true);
            return task;
        }
    }

    // ===================================================================================
    //                                                                       Script result
    //                                                                       =============

    private static final int LOG_OUTPUT_LIMIT = 4000;

    private JobLog runJobReturning(final Object result) {
        final ScheduledJob scheduledJob = createTestScheduledJob("proc-result", true);
        final AtomicReference<JobLog> storedJobLog = new AtomicReference<>();
        registerComponents(scheduledJob, storedJobLog, result);

        final Map<String, Object> params = new HashMap<>();
        params.put(Constants.SCHEDULED_JOB, scheduledJob);
        final MockJobRuntime runtime = MockJobRuntime.of(ScriptExecutorJob.class, op -> op.params(() -> params));

        new TestableScriptExecutorJob().process(runtime);
        return storedJobLog.get();
    }

    /**
     * A script result is a keyword field of the job log, and the search engine refuses a term of
     * 32,766 bytes or more, which left the log row unfinished. The result is cut like a failure message.
     */
    @Test
    public void test_process_aLongScriptResultIsAbbreviatedBeforeItIsStored() {
        final JobLog jobLog = runJobReturning("x".repeat(40_000));

        assertEquals(Constants.OK, jobLog.getJobStatus());
        assertEquals(LOG_OUTPUT_LIMIT, jobLog.getScriptResult().length());
        assertTrue(jobLog.getScriptResult().endsWith("..."));
        assertTrue(jobLog.getScriptResult().getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32_766);
    }

    @Test
    public void test_process_aMultibyteScriptResultStaysBelowTheTermLimit() {
        final JobLog jobLog = runJobReturning("\u3042".repeat(40_000));

        assertEquals(Constants.OK, jobLog.getJobStatus());
        assertTrue(jobLog.getScriptResult().getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32_766);
    }

    @Test
    public void test_process_aShortScriptResultIsStoredAsIs() {
        assertEquals("result text", runJobReturning("result text").getScriptResult());
        assertEquals("12345", runJobReturning(12345).getScriptResult());
        assertNull(runJobReturning(null).getScriptResult());
    }

    // ===================================================================================
    //                                                                       Helpers
    //                                                                       ========

    // ===================================================================================
    //                                                          Missing script engine
    //                                                          =====================

    private List<LogEvent> runFailingJob(final String id, final ScriptEngineFactory scriptEngineFactory, final int times) {
        final ScheduledJob scheduledJob = createTestScheduledJob(id, true);
        final AtomicReference<JobLog> storedJobLog = new AtomicReference<>();
        registerComponents(scheduledJob, storedJobLog, new JobExecutor() {
            @Override
            public Object execute(final String scriptType, final String script) {
                return ComponentUtil.getScriptEngineFactory().getScriptEngine(scriptType).evaluate(script, new HashMap<>());
            }
        });
        ComponentUtil.register(scriptEngineFactory, "scriptEngineFactory");

        final Map<String, Object> params = new HashMap<>();
        params.put(Constants.SCHEDULED_JOB, scheduledJob);
        final LogCapturingAppender appender = LogCapturingAppender.attach(ScriptExecutorJob.class);
        try {
            for (int i = 0; i < times; i++) {
                final MockJobRuntime runtime = MockJobRuntime.of(ScriptExecutorJob.class, op -> op.params(() -> params));
                new TestableScriptExecutorJob().process(runtime);
                assertEquals(Constants.FAIL, storedJobLog.get().getJobStatus());
            }
            return appender.eventsAt(Level.WARN);
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_process_missingScriptEngine_warnsOnceWithoutStackTrace() {
        final List<LogEvent> warnings = runFailingJob("missing-engine-1", new ScriptEngineFactory(), 3);

        assertEquals(1, warnings.size());
        assertNull(warnings.get(0).getThrown());
        final String message = warnings.get(0).getMessage().getFormattedMessage();
        assertTrue(message, message.contains("missing-engine-1"));
        assertTrue(message, message.contains("fess-script-groovy"));
    }

    @Test
    public void test_process_scriptFailure_keepsTheStackTrace() {
        final ScriptEngineFactory factory = new ScriptEngineFactory();
        factory.add("groovy", new ScriptEngine() {
            @Override
            public Object evaluate(final String template, final Map<String, Object> paramMap) {
                throw new ScriptEngineException("Failed to evaluate the script");
            }
        });

        final List<LogEvent> warnings = runFailingJob("failing-script-1", factory, 2);

        assertEquals(2, warnings.size());
        assertNotNull(warnings.get(0).getThrown());
    }

    @Test
    public void test_process_stoppedJob_warnsWithoutStackTrace() {
        final ScriptEngineFactory factory = new ScriptEngineFactory();
        factory.add("groovy", new ScriptEngine() {
            @Override
            public Object evaluate(final String template, final Map<String, Object> paramMap) {
                throw new JobProcessingException("Crawler Process terminated.", new InterruptedException());
            }
        });

        final List<LogEvent> warnings = runFailingJob("stopped-job-1", factory, 1);

        assertEquals(1, warnings.size());
        assertNull(warnings.get(0).getThrown());
        final String message = warnings.get(0).getMessage().getFormattedMessage();
        assertTrue(message, message.contains("stopped-job-1"));
        assertTrue(message, message.contains("Crawler Process terminated."));
    }

    @Test
    public void test_process_stoppedBeforeTheScriptStarts_storesAFailedJobLog() {
        final ScheduledJob scheduledJob = createTestScheduledJob("early-stop-1", true);
        final AtomicReference<JobLog> storedJobLog = new AtomicReference<>();
        final AtomicReference<String> executed = new AtomicReference<>();
        registerComponents(scheduledJob, storedJobLog, new JobExecutor() {
            @Override
            public Object execute(final String scriptType, final String script) {
                executed.set(script);
                return "OK";
            }
        });

        new TestableScriptExecutorJob().process(stoppedRuntime(scheduledJob));

        assertNull(executed.get());
        assertNotNull(storedJobLog.get());
        assertEquals(Constants.FAIL, storedJobLog.get().getJobStatus());
        assertNotNull(storedJobLog.get().getEndTime());
        assertEquals("The job was stopped before it started.", storedJobLog.get().getScriptResult());
    }

    @Test
    public void test_process_stoppedBeforeTheScriptStarts_writesTheJobLogWithoutTheInterrupt() {
        final ScheduledJob scheduledJob = createTestScheduledJob("early-stop-2", true);
        final AtomicReference<JobLog> storedJobLog = new AtomicReference<>();
        final List<Boolean> interruptedAtStore = new ArrayList<>();
        registerComponents(scheduledJob, storedJobLog);
        ComponentUtil.register(new JobHelper() {
            @Override
            public boolean isAvailable(final String id) {
                interruptedAtStore.add(Thread.currentThread().isInterrupted());
                return true;
            }

            @Override
            public void store(final JobLog jobLog) {
                interruptedAtStore.add(Thread.currentThread().isInterrupted());
                storedJobLog.set(jobLog);
            }

            @Override
            public TimeoutTask startMonitorTask(final JobLog jobLog) {
                return null;
            }
        }, "jobHelper");

        try {
            // stopping a job interrupts its thread as well as requesting the stop
            Thread.currentThread().interrupt();
            new TestableScriptExecutorJob().process(stoppedRuntime(scheduledJob));
        } finally {
            Thread.interrupted();
        }

        assertEquals(Constants.FAIL, storedJobLog.get().getJobStatus());
        assertFalse(interruptedAtStore.contains(Boolean.TRUE));
    }

    @Test
    public void test_process_theFirstWriteIsInterrupted_theResultGoesToTheSameJobLog() {
        final ScheduledJob scheduledJob = createTestScheduledJob("early-stop-3", true);
        final List<String> storedIds = new ArrayList<>();
        registerComponents(scheduledJob, new AtomicReference<>());
        ComponentUtil.register(new JobHelper() {
            @Override
            public boolean isAvailable(final String id) {
                return true;
            }

            @Override
            public void store(final JobLog jobLog) {
                storedIds.add(jobLog.getId());
                if (storedIds.size() == 1) {
                    // the engine may have applied a write whose answer was interrupted by a stop
                    throw new IllegalStateException(new InterruptedException());
                }
            }

            @Override
            public TimeoutTask startMonitorTask(final JobLog jobLog) {
                return null;
            }
        }, "jobHelper");

        final Map<String, Object> params = new HashMap<>();
        params.put(Constants.SCHEDULED_JOB, scheduledJob);
        new TestableScriptExecutorJob().process(MockJobRuntime.of(ScriptExecutorJob.class, op -> op.params(() -> params)));

        assertEquals(2, storedIds.size());
        assertNotNull(storedIds.get(0));
        assertEquals(storedIds.get(0), storedIds.get(1));
    }

    private LaJobRuntime stoppedRuntime(final ScheduledJob scheduledJob) {
        final Map<String, Object> params = new HashMap<>();
        params.put(Constants.SCHEDULED_JOB, scheduledJob);
        return (LaJobRuntime) Proxy.newProxyInstance(LaJobRuntime.class.getClassLoader(), new Class<?>[] { LaJobRuntime.class },
                (proxy, method, args) -> switch (method.getName()) {
                case "getParameterMap" -> params;
                case "stopIfNeeds" -> throw new JobStoppedException("stop requested");
                default -> null;
                });
    }

    private ScheduledJob createTestScheduledJob(final String id, final boolean loggingEnabled) {
        final ScheduledJob scheduledJob = new ScheduledJob();
        scheduledJob.setId(id);
        scheduledJob.setName("Test Job");
        scheduledJob.setScriptType("groovy");
        scheduledJob.setScriptData("println 'test'");
        scheduledJob.setJobLogging(loggingEnabled ? Constants.T : Constants.F);
        scheduledJob.setAvailable(Constants.T);
        scheduledJob.setTarget("all");
        return scheduledJob;
    }

    private void registerComponents(final ScheduledJob scheduledJob, final AtomicReference<JobLog> storedJobLog) {
        registerComponents(scheduledJob, storedJobLog, "OK");
    }

    private void registerComponents(final ScheduledJob scheduledJob, final AtomicReference<JobLog> storedJobLog, final Object result) {
        // JobExecutor that returns a simple result
        registerComponents(scheduledJob, storedJobLog, new JobExecutor() {
            @Override
            public Object execute(final String scriptType, final String script) {
                return result;
            }
        });
    }

    private void registerComponents(final ScheduledJob scheduledJob, final AtomicReference<JobLog> storedJobLog,
            final JobExecutor jobExecutor) {
        // FessConfig that accepts our target
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public boolean isSchedulerTarget(final String target) {
                return true;
            }

            @Override
            public String getSchedulerTargetName() {
                return Constants.DEFAULT_JOB_TARGET;
            }

            @Override
            public Integer getMaxLogOutputLengthAsInteger() {
                return Integer.valueOf(LOG_OUTPUT_LIMIT);
            }
        };
        ComponentUtil.setFessConfig(fessConfig);

        // JobManager that finds our job
        final JobManager jobManager = new JobManager() {
            @Override
            public OptionalThing<LaScheduledJob> findJobByUniqueOf(final LaJobUnique jobUnique) {
                return OptionalThing.of(new MinimalLaScheduledJob());
            }

            @Override
            public OptionalThing<LaScheduledJob> findJobByKey(final org.lastaflute.job.key.LaJobKey jobKey) {
                return OptionalThing.empty();
            }

            @Override
            public boolean isSchedulingDone() {
                return true;
            }

            @Override
            public void schedule(final org.lastaflute.job.subsidiary.CronConsumer cron) {
            }

            @Override
            public java.util.List<LaScheduledJob> getJobList() {
                return Collections.emptyList();
            }

            @Override
            public java.util.List<org.lastaflute.job.LaJobHistory> searchJobHistoryList() {
                return Collections.emptyList();
            }

            @Override
            public void reboot() {
            }

            @Override
            public void destroy() {
            }
        };
        ComponentUtil.register(jobManager, JobManager.class.getCanonicalName());

        // JobHelper that captures stored JobLog
        final JobHelper jobHelper = new JobHelper() {
            @Override
            public boolean isAvailable(final String id) {
                return true;
            }

            @Override
            public void store(final JobLog jobLog) {
                storedJobLog.set(jobLog);
            }

            @Override
            public TimeoutTask startMonitorTask(final JobLog jobLog) {
                return null;
            }

            @Override
            public void unregister(final ScheduledJob scheduledJob) {
            }
        };
        ComponentUtil.register(jobHelper, "jobHelper");

        ComponentUtil.register(jobExecutor, "scriptJobExecutor");
    }

    /**
     * Testable subclass that exposes the protected process() method.
     */
    private static class TestableScriptExecutorJob extends ScriptExecutorJob {
        @Override
        public void process(final org.lastaflute.job.LaJobRuntime runtime) {
            super.process(runtime);
        }
    }

    /**
     * Minimal LaScheduledJob stub for JobManager.findJobByUniqueOf().
     */
    private static class MinimalLaScheduledJob implements LaScheduledJob {
        @Override
        public org.lastaflute.job.subsidiary.LaunchedProcess launchNow() {
            return null;
        }

        @Override
        public org.lastaflute.job.subsidiary.LaunchedProcess launchNow(final org.lastaflute.job.subsidiary.LaunchNowOpCall opLambda) {
            return null;
        }

        @Override
        public void stopNow() {
        }

        @Override
        public void reschedule(final String cronExp, final org.lastaflute.job.subsidiary.VaryingCronOpCall opLambda) {
        }

        @Override
        public void unschedule() {
        }

        @Override
        public void disappear() {
        }

        @Override
        public void becomeNonCron() {
        }

        @Override
        public void registerNext(final org.lastaflute.job.key.LaJobKey triggeredJob) {
        }

        @Override
        public org.lastaflute.job.key.LaJobKey getJobKey() {
            return null;
        }

        @Override
        public OptionalThing<org.lastaflute.job.key.LaJobNote> getJobNote() {
            return OptionalThing.empty();
        }

        @Override
        public OptionalThing<LaJobUnique> getJobUnique() {
            return OptionalThing.empty();
        }

        @Override
        public OptionalThing<String> getCronExp() {
            return OptionalThing.empty();
        }

        @Override
        public Class<? extends LaJob> getJobType() {
            return null;
        }

        @Override
        public OptionalThing<org.lastaflute.job.subsidiary.CronParamsSupplier> getParamsSupplier() {
            return OptionalThing.empty();
        }

        @Override
        public org.lastaflute.job.log.JobNoticeLogLevel getNoticeLogLevel() {
            return org.lastaflute.job.log.JobNoticeLogLevel.INFO;
        }

        @Override
        public org.lastaflute.job.subsidiary.JobConcurrentExec getConcurrentExec() {
            return null;
        }

        @Override
        public boolean isOutlawParallelGranted() {
            return false;
        }

        @Override
        public boolean isUnscheduled() {
            return false;
        }

        @Override
        public boolean isDisappeared() {
            return false;
        }

        @Override
        public boolean isNonCron() {
            return false;
        }

        @Override
        public boolean isExecutingNow() {
            return false;
        }

        @Override
        public <RESULT> OptionalThing<RESULT> mapExecutingNow(
                final java.util.function.Function<org.lastaflute.job.subsidiary.SnapshotExecState, RESULT> oneArgLambda) {
            return OptionalThing.empty();
        }

        @Override
        public org.dbflute.optional.OptionalThingIfPresentAfter ifExecutingNow(
                final java.util.function.Consumer<org.lastaflute.job.subsidiary.SnapshotExecState> oneArgLambda) {
            return processor -> processor.process();
        }

        @Override
        public java.util.Set<org.lastaflute.job.key.LaJobKey> getTriggeredJobKeySet() {
            return Collections.emptySet();
        }

        @Override
        public java.util.List<org.lastaflute.job.subsidiary.NeighborConcurrentGroup> getNeighborConcurrentGroupList() {
            return Collections.emptyList();
        }

        @Override
        public java.util.Map<String, org.lastaflute.job.subsidiary.NeighborConcurrentGroup> getNeighborConcurrentGroupMap() {
            return Collections.emptyMap();
        }

        @Override
        public String toIdentityDisp() {
            return "MockJob";
        }

        @Override
        public org.lastaflute.job.subsidiary.JobExecutingSnapshot takeSnapshotNow() {
            return null;
        }
    }
}
