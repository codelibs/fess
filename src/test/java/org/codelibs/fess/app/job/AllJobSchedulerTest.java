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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.codelibs.fess.app.service.JobLogService;
import org.codelibs.fess.app.service.ScheduledJobService;
import org.codelibs.fess.helper.JobHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.opensearch.config.exentity.ScheduledJob;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;
import org.lastaflute.job.LaJob;
import org.lastaflute.job.LaJobScheduler;

public class AllJobSchedulerTest extends UnitFessTestCase {

    public void test_AllJobScheduler_implementsLaJobScheduler() {
        final AllJobScheduler scheduler = new AllJobScheduler();
        assertTrue(scheduler instanceof LaJobScheduler);
    }

    public void test_AllJobScheduler_creation() {
        final AllJobScheduler scheduler = new AllJobScheduler();
        assertNotNull(scheduler);
    }

    public void test_setJobClass() {
        final AllJobScheduler scheduler = new AllJobScheduler();
        scheduler.setJobClass(TestJob.class);
        // No exception means success
    }

    @Test
    public void test_updateJobLogStatus_runsAgainAfterFailure() {
        final AtomicInteger calls = new AtomicInteger();
        final AllJobScheduler scheduler = new AllJobScheduler();
        scheduler.jobLogService = new JobLogService() {
            @Override
            public void updateStatus() {
                calls.incrementAndGet();
                throw new IllegalStateException("no search engine");
            }
        };

        scheduler.updateJobLogStatus();
        scheduler.updateJobLogStatus();

        assertEquals(2, calls.get());
    }

    @Test
    public void test_describe_oneLineWithRootCause() {
        final Exception failure = new IllegalStateException("all shards failed", new java.net.ConnectException("Connection refused"));
        final String text = AllJobScheduler.describe(failure);
        assertFalse(text.contains("\n"));
        assertTrue(text.startsWith("java.lang.IllegalStateException: all shards failed"));
        assertTrue(text.endsWith("(cause: java.net.ConnectException: Connection refused)"));
        assertEquals("java.lang.IllegalStateException: alone", AllJobScheduler.describe(new IllegalStateException("alone")));
    }

    /**
     * The update time of a job is set before the job is written, so a sync can run in between and not find the job.
     */
    @Test
    public void test_updateScheduledJobs_registersJobWrittenDuringPreviousSync() {
        final JobSync sync = new JobSync(1_000_000L);
        final ScheduledJob job = sync.newJob("job1", 1_029_990L);

        sync.runAt(1_030_000L);
        assertEquals(List.of(), sync.registered);

        sync.stored.add(job);
        sync.runAt(1_060_000L);
        assertEquals(List.of("job1@1029990"), sync.registered);
    }

    @Test
    public void test_updateScheduledJobs_registersEachChangeOnce() {
        final JobSync sync = new JobSync(1_000_000L);
        final ScheduledJob job = sync.newJob("job1", 1_010_000L);
        sync.stored.add(job);

        for (long time = 1_030_000L; time <= 1_150_000L; time += 30_000L) {
            sync.runAt(time);
        }
        assertEquals(List.of("job1@1010000"), sync.registered);

        job.setUpdatedTime(1_160_000L);
        sync.runAt(1_180_000L);
        job.setUpdatedTime(1_190_000L);
        sync.runAt(1_210_000L);
        sync.runAt(1_240_000L);
        assertEquals(List.of("job1@1010000", "job1@1160000", "job1@1190000"), sync.registered);
    }

    /**
     * A sync that cannot read the jobs does not throw, and the next one still finds the jobs changed before it.
     */
    @Test
    public void test_updateScheduledJobs_keepsSyncPositionWhenReadFails() {
        final JobSync sync = new JobSync(1_000_000L);
        sync.stored.add(sync.newJob("job1", 1_010_000L));
        sync.runAt(1_030_000L);

        sync.stored.add(sync.newJob("job2", 1_040_000L));
        sync.failure = new IllegalStateException("no search engine");
        sync.runAt(1_060_000L);
        sync.runAt(1_200_000L);
        assertEquals(1_030_000L, sync.scheduler.schedulerTime);
        assertEquals(Map.of("job1", 1_010_000L), sync.scheduler.lastUpdatedJobs);

        sync.failure = null;
        sync.runAt(1_230_000L);
        assertEquals(List.of("job1@1010000", "job2@1040000"), sync.registered);
    }

    // Runs the sync of a scheduler at given times against jobs kept in memory
    private static class JobSync {
        private final List<ScheduledJob> stored = new ArrayList<>();
        private final List<String> registered = new ArrayList<>();
        private final AllJobScheduler scheduler = new AllJobScheduler();
        private long now;
        private RuntimeException failure;

        JobSync(final long startTime) {
            scheduler.schedulerTime = startTime;
            scheduler.systemHelper = new SystemHelper() {
                @Override
                public long getCurrentTimeAsLong() {
                    return now;
                }
            };
            scheduler.scheduledJobService = new ScheduledJobService() {
                @Override
                public List<ScheduledJob> getScheduledJobListAfter(final long updateTime) {
                    if (failure != null) {
                        throw failure;
                    }
                    return stored.stream().filter(job -> job.getUpdatedTime() > updateTime).toList();
                }
            };
            scheduler.jobHelper = new JobHelper() {
                @Override
                public void register(final ScheduledJob scheduledJob) {
                    registered.add(scheduledJob.getId() + "@" + scheduledJob.getUpdatedTime());
                }
            };
        }

        ScheduledJob newJob(final String id, final long updatedTime) {
            final ScheduledJob job = new ScheduledJob();
            job.setId(id);
            job.setUpdatedTime(updatedTime);
            return job;
        }

        void runAt(final long time) {
            now = time;
            scheduler.updateScheduledJobs();
        }
    }

    // Test job class for testing setJobClass
    public static class TestJob implements LaJob {
        @Override
        public void run(final org.lastaflute.job.LaJobRuntime runtime) {
            // Empty implementation for testing
        }
    }
}
