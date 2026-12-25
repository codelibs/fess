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

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.codelibs.fess.app.service.JobLogService;
import org.codelibs.fess.app.service.ScheduledJobService;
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
    public void test_updateJobLogStatus_skipsRunWhileUpdating() throws Exception {
        final AtomicInteger calls = new AtomicInteger();
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch block = new CountDownLatch(1);
        final AllJobScheduler scheduler = new AllJobScheduler();
        scheduler.jobLogService = new JobLogService() {
            @Override
            public void updateStatus() {
                calls.incrementAndGet();
                entered.countDown();
                try {
                    block.await(5L, TimeUnit.SECONDS);
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        final Thread first = new Thread(scheduler::updateJobLogStatus);
        first.start();
        assertTrue(entered.await(5L, TimeUnit.SECONDS));

        final Thread second = new Thread(scheduler::updateJobLogStatus);
        second.start();
        second.join(5000L);
        final boolean secondReturned = !second.isAlive();
        block.countDown();
        first.join(5000L);
        second.join(5000L);

        assertTrue(secondReturned);
        assertEquals(1, calls.get());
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
    public void test_updateScheduledJobs_skipsRunWhileUpdating() throws Exception {
        final AtomicInteger calls = new AtomicInteger();
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch block = new CountDownLatch(1);
        final AllJobScheduler scheduler = new AllJobScheduler();
        scheduler.systemHelper = new SystemHelper();
        scheduler.scheduledJobService = new ScheduledJobService() {
            @Override
            public List<ScheduledJob> getScheduledJobListAfter(final long updateTime) {
                calls.incrementAndGet();
                entered.countDown();
                try {
                    block.await(5L, TimeUnit.SECONDS);
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return List.of();
            }
        };
        final Thread first = new Thread(scheduler::updateScheduledJobs);
        first.start();
        assertTrue(entered.await(5L, TimeUnit.SECONDS));

        final Thread second = new Thread(scheduler::updateScheduledJobs);
        second.start();
        second.join(1000L);
        final boolean secondReturned = !second.isAlive();
        block.countDown();
        first.join(5000L);
        second.join(5000L);

        assertTrue(secondReturned);
        assertEquals(1, calls.get());
    }

    @Test
    public void test_updateScheduledJobs_runsAgainAfterFailure() {
        final AtomicInteger calls = new AtomicInteger();
        final AllJobScheduler scheduler = new AllJobScheduler();
        scheduler.systemHelper = new SystemHelper();
        scheduler.scheduledJobService = new ScheduledJobService() {
            @Override
            public List<ScheduledJob> getScheduledJobListAfter(final long updateTime) {
                calls.incrementAndGet();
                throw new IllegalStateException("no search engine");
            }
        };

        assertThrows(IllegalStateException.class, scheduler::updateScheduledJobs);
        assertThrows(IllegalStateException.class, scheduler::updateScheduledJobs);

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

    // Test job class for testing setJobClass
    public static class TestJob implements LaJob {
        @Override
        public void run(final org.lastaflute.job.LaJobRuntime runtime) {
            // Empty implementation for testing
        }
    }
}
