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
package org.codelibs.fess.app.service;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.codelibs.fesen.opensearch.action.index.IndexAction;
import org.codelibs.fesen.opensearch.action.index.IndexRequestBuilder;
import org.codelibs.fess.Constants;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.opensearch.config.allcommon.EsAbstractEntity.RequestOptionCall;
import org.codelibs.fess.opensearch.config.cbean.JobLogCB;
import org.codelibs.fess.opensearch.config.exbhv.JobLogBhv;
import org.codelibs.fess.opensearch.config.exentity.JobLog;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.bhv.readable.CBCall;
import org.dbflute.bhv.readable.EntityRowHandler;
import org.dbflute.cbean.result.ListResultBean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

public class JobLogServiceTest extends UnitFessTestCase {

    private JobLogService jobLogService;

    private StaleJobLogBhv jobLogBhv;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        jobLogBhv = new StaleJobLogBhv();
        jobLogService = new JobLogService();
        jobLogService.jobLogBhv = jobLogBhv;
    }

    @Test
    public void test_expiredJobInterval_default() {
        assertEquals(10 * 60 * 1000L, jobLogService.expiredJobInterval);
    }

    @Test
    public void test_updateStatus_marksEveryStaleJobAsFailed() {
        for (int i = 0; i < 25; i++) {
            jobLogBhv.add("log" + i, i);
        }

        jobLogService.updateStatus();

        assertEquals(25, jobLogBhv.updated.size());
        jobLogBhv.updated.forEach(jobLog -> {
            assertEquals(Constants.FAIL, jobLog.getJobStatus());
            assertEquals("No response from Job.", jobLog.getScriptResult());
            assertNotNull(jobLog.getEndTime());
        });
    }

    @Test
    public void test_updateStatus_writesOnlyIfUnchanged() {
        jobLogBhv.add("log", 7L);

        jobLogService.updateStatus();

        assertEquals(1, jobLogBhv.requests.size());
        assertEquals(7L, jobLogBhv.requests.get(0).request().ifSeqNo());
        assertEquals(3L, jobLogBhv.requests.get(0).request().ifPrimaryTerm());
    }

    @Test
    public void test_updateStatus_continuesAfterFailedWrite() {
        jobLogBhv.add("conflict", 1L);
        jobLogBhv.add("broken", 2L);
        jobLogBhv.add("stale", 3L);

        jobLogService.updateStatus();

        assertEquals(1, jobLogBhv.updated.size());
        assertEquals("stale", jobLogBhv.updated.get(0).getId());
    }

    // while the engine refuses the write this happens every minute for every stale log: one line, the trace at DEBUG only
    @Test
    public void test_updateStatus_reportsAFailedWriteInOneLine() {
        jobLogBhv.add("broken", 2L);
        final LogCapturingAppender appender = LogCapturingAppender.attach(JobLogService.class);
        try {
            jobLogService.updateStatus();

            final List<LogEvent> warns = appender.events().stream().filter(e -> e.getLevel() == Level.WARN).toList();
            assertEquals(1, warns.size());
            assertNull(warns.get(0).getThrown());
            final String message = warns.get(0).getMessage().getFormattedMessage();
            assertEquals("Failed to mark a job as failed: id=broken, reason=java.lang.IllegalStateException: broken", message);
            assertTrue(appender.events().stream().anyMatch(e -> e.getLevel() == Level.DEBUG && e.getThrown() != null));
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_getRunningJobLogList_asksForLogsThatHaveNoEndAndWereUpdatedRecently() {
        ComponentUtil.register(new SystemHelper() {
            @Override
            public long getCurrentTimeAsLong() {
                return 100_000_000L;
            }
        }, "systemHelper");
        jobLogService.fessConfig = ComponentUtil.getFessConfig();

        jobLogService.getRunningJobLogList();

        final JobLogCB cb = jobLogBhv.listConditions.get(0);
        final String query = cb.query().getQuery().toString().replaceAll("\\s", "");
        assertTrue(query, query.contains("\"must_not\":[{\"exists\":{\"field\":\"endTime\""));
        // a log not updated for the expired job interval is one of a job that is gone
        assertTrue(query, query.contains("\"filter\":[{\"range\":{\"lastUpdated\":{\"from\":99400000,\"to\":null,\"include_lower\":false"));
        assertEquals(ComponentUtil.getFessConfig().getPageScheduledJobMaxFetchSizeAsInteger().intValue(), cb.getFetchSize());
    }

    private static class StaleJobLogBhv extends JobLogBhv {
        final List<JobLog> stale = new ArrayList<>();
        final List<JobLogCB> listConditions = new ArrayList<>();
        final List<JobLog> updated = new ArrayList<>();
        final List<IndexRequestBuilder> requests = new ArrayList<>();

        void add(final String id, final long seqNo) {
            final JobLog jobLog = new JobLog();
            jobLog.setId(id);
            jobLog.setJobStatus(Constants.RUNNING);
            jobLog.asDocMeta().seqNo(seqNo);
            jobLog.asDocMeta().primaryTerm(3L);
            stale.add(jobLog);
        }

        @Override
        public void selectCursor(final CBCall<JobLogCB> cbLambda, final EntityRowHandler<JobLog> entityLambda) {
            stale.forEach(entityLambda::handle);
        }

        @Override
        public ListResultBean<JobLog> selectList(final CBCall<JobLogCB> cbLambda) {
            final JobLogCB cb = new JobLogCB();
            cbLambda.callback(cb);
            listConditions.add(cb);
            return new ListResultBean<>();
        }

        @Override
        public void update(final JobLog entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
            final IndexRequestBuilder builder = new IndexRequestBuilder(null, IndexAction.INSTANCE);
            opLambda.callback(builder);
            requests.add(builder);
            if ("conflict".equals(entity.getId())) {
                throw new IllegalStateException("type=version_conflict_engine_exception");
            }
            if ("broken".equals(entity.getId())) {
                throw new IllegalStateException("broken");
            }
            updated.add(entity);
        }
    }
}
