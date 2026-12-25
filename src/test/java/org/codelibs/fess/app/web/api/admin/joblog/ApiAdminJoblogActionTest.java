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
package org.codelibs.fess.app.web.api.admin.joblog;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.codelibs.fess.app.pager.JobLogPager;
import org.codelibs.fess.app.service.AccessTokenService;
import org.codelibs.fess.app.service.JobLogService;
import org.codelibs.fess.app.web.base.FessBaseAction;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.helper.ProcessHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.opensearch.config.exentity.JobLog;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class ApiAdminJoblogActionTest extends UnitFessTestCase {

    @Test
    public void test_logs_passesTheFiltersToTheService() throws Exception {
        final List<JobLogPager> pagers = new ArrayList<>();
        final ApiAdminJoblogAction action = new ApiAdminJoblogAction();
        suppressBindingOf(FessLoginAssist.class);
        suppressBindingOf(AccessTokenService.class);
        suppressBindingOf(JobLogService.class);
        suppressBindingOf(ProcessHelper.class);
        inject(action);
        final Field systemHelperField = FessBaseAction.class.getDeclaredField("systemHelper");
        systemHelperField.setAccessible(true);
        final SystemHelper systemHelper = new SystemHelper();
        systemHelperField.set(action, systemHelper);
        ComponentUtil.register(systemHelper, "systemHelper");
        final Field field = ApiAdminJoblogAction.class.getDeclaredField("jobLogService");
        field.setAccessible(true);
        field.set(action, new JobLogService() {
            @Override
            public List<JobLog> getJobLogList(final JobLogPager jobLogPager) {
                pagers.add(jobLogPager);
                return new ArrayList<>();
            }
        });
        final SearchBody body = new SearchBody();
        body.id = "log1";
        body.jobName = "Crawler";

        action.logs(body);

        assertEquals("log1", pagers.get(0).id);
        assertEquals("Crawler", pagers.get(0).jobName);
    }
}
