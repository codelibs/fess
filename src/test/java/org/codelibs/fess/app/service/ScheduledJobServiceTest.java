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

import org.codelibs.fess.opensearch.config.cbean.ScheduledJobCB;
import org.codelibs.fess.opensearch.config.exbhv.ScheduledJobBhv;
import org.codelibs.fess.opensearch.config.exentity.ScheduledJob;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.dbflute.bhv.readable.CBCall;
import org.dbflute.bhv.readable.EntityRowHandler;
import org.junit.jupiter.api.Test;

public class ScheduledJobServiceTest extends UnitFessTestCase {

    @Test
    public void test_getScheduledJobListAfter_returnsEveryChangedJob() {
        final List<String> queries = new ArrayList<>();
        final ScheduledJobService service = new ScheduledJobService();
        service.scheduledJobBhv = new ScheduledJobBhv() {
            @Override
            public void selectCursor(final CBCall<ScheduledJobCB> cbLambda, final EntityRowHandler<ScheduledJob> entityLambda) {
                final ScheduledJobCB cb = new ScheduledJobCB();
                cbLambda.callback(cb);
                queries.add(cb.query().getQuery().toString());
                // more than page.scheduled.job.max.fetch.size
                for (int i = 0; i < 150; i++) {
                    final ScheduledJob scheduledJob = new ScheduledJob();
                    scheduledJob.setId("job-" + i);
                    entityLambda.handle(scheduledJob);
                }
            }
        };

        final List<ScheduledJob> scheduledJobList = service.getScheduledJobListAfter(1_234_567L);

        assertEquals(150, scheduledJobList.size());
        assertEquals("job-149", scheduledJobList.get(149).getId());
        assertEquals(1, queries.size());
        assertTrue(queries.get(0).contains("\"available\""));
        assertTrue(queries.get(0).contains("\"updatedTime\""));
        assertTrue(queries.get(0).contains("1234567"));
    }
}
