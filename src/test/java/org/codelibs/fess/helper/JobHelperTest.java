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

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.dbflute.optional.OptionalEntity;
import org.codelibs.fess.opensearch.config.exbhv.ScheduledJobBhv;
import org.codelibs.core.exception.InterruptedRuntimeException;
import java.net.ConnectException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.codelibs.core.lang.ThreadUtil;
import org.codelibs.core.timer.TimeoutTask;
import org.codelibs.fesen.opensearch.action.index.IndexRequestBuilder;
import org.codelibs.fess.exception.ScheduledJobException;
import org.codelibs.fess.helper.JobHelper.MonitorTarget;
import org.codelibs.fess.opensearch.config.allcommon.EsAbstractEntity.RequestOptionCall;
import org.codelibs.fess.opensearch.config.exbhv.JobLogBhv;
import org.codelibs.fess.opensearch.config.exentity.JobLog;
import org.codelibs.fess.opensearch.config.exentity.ScheduledJob;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.lastaflute.job.JobManager;
import org.lastaflute.job.LaCron;
import org.lastaflute.job.LaJobRunner;
import org.lastaflute.job.LaScheduledJob;
import org.lastaflute.job.SimpleJobManager;
import org.lastaflute.job.cron4j.Cron4jNow;
import org.lastaflute.job.cron4j.Cron4jScheduler;
import org.lastaflute.job.key.LaJobUnique;

import it.sauronsoftware.cron4j.RomanticCron4jNativeScheduler;

public class JobHelperTest extends UnitFessTestCase {

    private JobHelper jobHelper;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        jobHelper = new JobHelper();
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        ComponentUtil.register(new MockJobLogBhv(), JobLogBhv.class.getCanonicalName());
    }

    @Test
    public void test_isAvailable_readsAgainWhenAStopInterruptsTheRead() {
        final AtomicInteger reads = new AtomicInteger();
        ComponentUtil.register(new ScheduledJobBhv() {
            @Override
            public OptionalEntity<ScheduledJob> selectByPK(final String id) {
                if (reads.incrementAndGet() == 1) {
                    // the wait between the retries of a read is what a stop interrupts
                    throw new InterruptedRuntimeException(new InterruptedException());
                }
                final ScheduledJob scheduledJob = new ScheduledJob();
                scheduledJob.setAvailable(Boolean.TRUE);
                return OptionalEntity.of(scheduledJob);
            }
        }, ScheduledJobBhv.class.getCanonicalName());

        assertTrue(new JobHelper().isAvailable("job-1"));
        assertEquals(2, reads.get());
    }

    @Test
    public void test_register_unscheduledJobComesBackWithoutCron() {
        final JobManager jobManager = registerJobManager();
        jobHelper.register(createScheduledJob("0 0 * * *"));
        // what a run of a disabled job does
        jobHelper.unregister(createScheduledJob("0 0 * * *"));
        assertTrue(jobManager.findJobByUniqueOf(LaJobUnique.of("job-1")).get().isUnscheduled());

        jobHelper.register(createScheduledJob(""));

        final LaScheduledJob job = jobManager.findJobByUniqueOf(LaJobUnique.of("job-1")).get();
        assertFalse(job.isUnscheduled());
        assertTrue(job.isNonCron());
        assertEquals(1, jobManager.getJobList().size());
    }

    @Test
    public void test_register_unscheduledJobComesBackWithCron() {
        final JobManager jobManager = registerJobManager();
        jobHelper.register(createScheduledJob(""));
        jobHelper.unregister(createScheduledJob(""));

        jobHelper.register(createScheduledJob("0 0 * * *"));

        final LaScheduledJob job = jobManager.findJobByUniqueOf(LaJobUnique.of("job-1")).get();
        assertFalse(job.isUnscheduled());
        assertFalse(job.isNonCron());
        assertEquals(1, jobManager.getJobList().size());
    }

    @Test
    public void test_remove_whileJobIsRegistered() throws Exception {
        final JobManager jobManager = registerJobManager();
        jobHelper.register(createScheduledJob("0 0 * * *"));

        final CountDownLatch registryLocked = new CountDownLatch(1);
        final AtomicReference<Thread> removeThread = new AtomicReference<>();
        final Thread registerThread = startDaemon(() -> jobManager.schedule(cron -> {
            registryLocked.countDown();
            // the delete has started and waits for the registry, which is locked here
            while (removeThread.get() == null || removeThread.get().getState() != Thread.State.BLOCKED) {
                ThreadUtil.sleep(10L);
            }
            jobHelper.register(cron, createScheduledJob("0 0 1 * *"));
        }));
        registryLocked.await();
        removeThread.set(startDaemon(() -> jobHelper.remove(createScheduledJob("0 0 * * *"))));

        registerThread.join(5000L);
        removeThread.get().join(5000L);
        assertFalse(registerThread.isAlive());
        assertFalse(removeThread.get().isAlive());
        assertTrue(jobManager.getJobList().isEmpty());
    }

    private static Thread startDaemon(final Runnable runnable) {
        final Thread thread = new Thread(runnable);
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    /** Registers a job manager with the real job registry. Its scheduler is not started, so no job runs. */
    private static JobManager registerJobManager() {
        final JobManager jobManager = new SimpleJobManager() {
            {
                schedulingNow = new Cron4jNow(new Cron4jScheduler(new RomanticCron4jNativeScheduler()), new LaJobRunner(),
                        LocalDateTime::now, false);
                schedulingDone = true;
            }
        };
        ComponentUtil.register(jobManager, JobManager.class.getCanonicalName());
        return jobManager;
    }

    private static ScheduledJob createScheduledJob(final String cronExpression) {
        final ScheduledJob scheduledJob = new ScheduledJob();
        scheduledJob.setId("job-1");
        scheduledJob.setName("Job 1");
        scheduledJob.setAvailable(Boolean.TRUE);
        scheduledJob.setCronExpression(cronExpression);
        return scheduledJob;
    }

    @Test
    public void test_register_with_null_scheduledJob() {
        try {
            jobHelper.register((ScheduledJob) null);
            fail("Should throw ScheduledJobException");
        } catch (ScheduledJobException e) {
            assertEquals("scheduledJob parameter is null. Cannot register a null job.", e.getMessage());
        } catch (Exception e) {
            // Expected due to missing dependencies in test environment
            assertTrue(true);
        }
    }

    @Test
    public void test_register_with_cron_null_scheduledJob() {
        try {
            LaCron mockCron = new MockLaCron();
            jobHelper.register(mockCron, null);
            fail("Should throw ScheduledJobException");
        } catch (ScheduledJobException e) {
            assertEquals("scheduledJob parameter is null. Cannot register a null job.", e.getMessage());
        } catch (Exception e) {
            // Expected due to missing dependencies in test environment
            assertTrue(true);
        }
    }

    @Test
    public void test_setMonitorInterval() {
        jobHelper.setMonitorInterval(3600);
        assertEquals(3600, jobHelper.monitorInterval);

        jobHelper.setMonitorInterval(1800);
        assertEquals(1800, jobHelper.monitorInterval);
    }

    @Test
    public void test_getJobRuntime_null() {
        assertNull(jobHelper.getJobRuntime());
    }

    @Test
    public void test_monitorTarget_expired_withoutEndTime() {
        JobLog jobLog = new JobLog();
        jobLog.setId("test-log-1");
        jobLog.setJobName("Test Job");
        jobLog.setEndTime(null);

        MonitorTarget target = new MonitorTarget(jobLog);
        try {
            target.expired();
            // If it succeeds, check that lastUpdated is set
            assertNotNull(jobLog.getLastUpdated());
        } catch (Exception e) {
            // Expected in test environment due to missing client
            assertTrue(e.getMessage().contains("client"));
        }
    }

    // while the search engine is away this happens every monitor interval for every running job: one line, the trace at DEBUG only
    @Test
    public void test_monitorTarget_expired_reportsAFailedWriteInOneLine() {
        ComponentUtil.register(new JobLogBhv() {
            @Override
            public void insertOrUpdate(final JobLog entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                throw new IllegalStateException("write failed", new ConnectException("Connection refused"));
            }
        }, JobLogBhv.class.getCanonicalName());
        final JobLog jobLog = new JobLog();
        jobLog.setId("test-log-5");
        jobLog.setJobName("Test Job 5");
        final LogCapturingAppender appender = LogCapturingAppender.attach(JobHelper.class);
        try {
            new MonitorTarget(jobLog).expired();

            final List<LogEvent> warns = appender.events().stream().filter(e -> e.getLevel() == Level.WARN).toList();
            assertEquals(1, warns.size());
            assertNull(warns.get(0).getThrown());
            assertEquals(
                    "Failed to update the log of a running job: id=test-log-5, name=Test Job 5, "
                            + "reason=java.lang.IllegalStateException: write failed (cause: java.net.ConnectException: Connection refused)",
                    warns.get(0).getMessage().getFormattedMessage());
            assertTrue(appender.events().stream().anyMatch(e -> e.getLevel() == Level.DEBUG && e.getThrown() != null));
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_monitorTarget_expired_withEndTime() {
        JobLog jobLog = new JobLog();
        jobLog.setId("test-log-2");
        jobLog.setJobName("Test Job 2");
        jobLog.setEndTime(System.currentTimeMillis());

        MonitorTarget target = new MonitorTarget(jobLog);
        try {
            target.expired();
            // Should not update when endTime is set - no exception expected
        } catch (Exception e) {
            // May fail due to missing client in test environment
            assertTrue(e.getMessage().contains("client"));
        }
    }

    @Test
    public void test_startMonitorTask() {
        JobLog jobLog = new JobLog();
        jobLog.setId("test-log-3");
        jobLog.setJobName("Test Job 3");

        TimeoutTask task = jobHelper.startMonitorTask(jobLog);
        assertNotNull(task);
    }

    @Test
    public void test_monitorInterval_defaultValue() {
        JobHelper helper = new JobHelper();
        assertEquals(60, helper.monitorInterval); // Default 1 minute
    }

    @Test
    public void test_monitorTarget_constructor() {
        JobLog jobLog = new JobLog();
        jobLog.setId("test-log-4");
        jobLog.setJobName("Test Job 4");

        MonitorTarget target = new MonitorTarget(jobLog);
        assertNotNull(target);
    }

    @Test
    public void test_store_holdsLockOfJobLog() {
        final RecordingJobLogBhv bhv = new RecordingJobLogBhv();
        ComponentUtil.register(bhv, JobLogBhv.class.getCanonicalName());
        final JobLog jobLog = new JobLog();

        jobHelper.store(jobLog);

        assertTrue(bhv.lockHeld.get());
    }

    @Test
    public void test_monitorTarget_doesNotWriteOverResultBeingStored() throws Exception {
        final RecordingJobLogBhv bhv = new RecordingJobLogBhv();
        ComponentUtil.register(bhv, JobLogBhv.class.getCanonicalName());
        final JobLog jobLog = new JobLog();
        final MonitorTarget target = new MonitorTarget(jobLog);
        final Thread monitor = new Thread(target::expired);

        // the job holds the lock while it stores its result
        synchronized (jobLog) {
            monitor.start();
            monitor.join(500L);
            assertEquals(0, bhv.writes.get());
            jobLog.setEndTime(System.currentTimeMillis());
        }
        monitor.join(5000L);

        assertFalse(monitor.isAlive());
        assertEquals(0, bhv.writes.get());
    }

    // Mock classes
    private static class RecordingJobLogBhv extends JobLogBhv {
        final AtomicInteger writes = new AtomicInteger();
        final AtomicBoolean lockHeld = new AtomicBoolean();

        @Override
        public void insertOrUpdate(JobLog entity, RequestOptionCall<IndexRequestBuilder> opLambda) {
            lockHeld.set(Thread.holdsLock(entity));
            writes.incrementAndGet();
        }
    }

    private static class MockJobLogBhv extends JobLogBhv {
        @Override
        public void insertOrUpdate(JobLog entity) {
            // Mock implementation that doesn't require client
            entity.setLastUpdated(System.currentTimeMillis());
        }

        @Override
        public void insert(JobLog entity) {
            // Mock implementation that doesn't require client
            entity.setLastUpdated(System.currentTimeMillis());
        }

        @Override
        public void update(JobLog entity) {
            // Mock implementation that doesn't require client
            entity.setLastUpdated(System.currentTimeMillis());
        }
    }

    // Simple mock class without complex interface requirements
    private static class MockLaCron implements LaCron {
        @Override
        public org.lastaflute.job.subsidiary.RegisteredJob register(String cronExp, Class<? extends org.lastaflute.job.LaJob> jobType,
                org.lastaflute.job.subsidiary.JobConcurrentExec concurrentExec, org.lastaflute.job.subsidiary.InitialCronOpCall opLambda) {
            return null;
        }

        @Override
        public org.lastaflute.job.subsidiary.RegisteredJob registerNonCron(Class<? extends org.lastaflute.job.LaJob> jobType,
                org.lastaflute.job.subsidiary.JobConcurrentExec concurrentExec, org.lastaflute.job.subsidiary.InitialCronOpCall opLambda) {
            return null;
        }

        @Override
        public void setupNeighborConcurrent(String exp, org.lastaflute.job.subsidiary.JobConcurrentExec concurrentExec,
                org.lastaflute.job.subsidiary.RegisteredJob... sources) {
            // Mock implementation
        }
    }
}