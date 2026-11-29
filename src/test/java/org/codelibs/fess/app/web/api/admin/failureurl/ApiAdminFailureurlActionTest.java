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
package org.codelibs.fess.app.web.api.admin.failureurl;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.codelibs.fess.app.pager.FailureUrlPager;
import org.codelibs.fess.app.service.FailureUrlService;
import org.codelibs.fess.app.web.base.FessBaseAction;
import org.codelibs.fess.helper.ProcessHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class ApiAdminFailureurlActionTest extends UnitFessTestCase {

    @Test
    public void test_deleteAll_deletesWithAPagerThatHasNoCondition() throws Exception {
        final List<FailureUrlPager> pagers = new ArrayList<>();
        final ApiAdminFailureurlAction action = injectAction(new ApiAdminFailureurlAction());
        final Field field = ApiAdminFailureurlAction.class.getDeclaredField("failureUrlService");
        field.setAccessible(true);
        field.set(action, new FailureUrlService() {
            @Override
            public void deleteAll(final FailureUrlPager failureUrlPager) {
                pagers.add(failureUrlPager);
            }
        });

        action.delete$all();
        action.delete$all();

        // DELETE /api/admin/failureurl/all deletes every failure URL: the pager carries no search condition, and it is
        // not the session-scoped component that the admin screen keeps its search in
        assertEquals(2, pagers.size());
        for (final FailureUrlPager pager : pagers) {
            assertNull(pager.url);
            assertNull(pager.errorCountMin);
            assertNull(pager.errorCountMax);
            assertNull(pager.errorName);
        }
        assertFalse(pagers.get(0) == pagers.get(1), "each call builds its own pager");
    }

    /**
     * Injects the framework fields that {@code saveInfo()} and {@code throwValidationErrorApi()} need.
     */
    private <T extends FessBaseAction> T injectAction(final T action) throws Exception {
        suppressBindingOf(org.codelibs.fess.app.web.base.login.FessLoginAssist.class);
        suppressBindingOf(org.codelibs.fess.app.service.AccessTokenService.class);
        suppressBindingOf(FailureUrlService.class);
        suppressBindingOf(ProcessHelper.class);
        inject(action);

        final SystemHelper systemHelper = new SystemHelper();
        final Field systemHelperField = FessBaseAction.class.getDeclaredField("systemHelper");
        systemHelperField.setAccessible(true);
        if (systemHelperField.get(action) == null) {
            systemHelperField.set(action, systemHelper);
        }
        ComponentUtil.register(systemHelper, "systemHelper");

        final Field fessConfigField = FessBaseAction.class.getDeclaredField("fessConfig");
        fessConfigField.setAccessible(true);
        if (fessConfigField.get(action) == null) {
            fessConfigField.set(action, ComponentUtil.getFessConfig());
        }
        return action;
    }
}
