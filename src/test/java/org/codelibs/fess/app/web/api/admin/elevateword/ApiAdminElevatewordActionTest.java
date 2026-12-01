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
package org.codelibs.fess.app.web.api.admin.elevateword;

import org.codelibs.fess.Constants;
import org.codelibs.fess.helper.PermissionHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

public class ApiAdminElevatewordActionTest extends UnitFessTestCase {

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        final SystemHelper sysHelper = new SystemHelper();
        ComponentUtil.register(sysHelper, "systemHelper");
        ComponentUtil.register(new PermissionHelper() {
            {
                systemHelper = sysHelper;
            }
        }, "permissionHelper");
    }

    @Test
    public void test_validatePermissions_refusesADenyEntry() {
        final FessMessages messages = new FessMessages();
        new ApiAdminElevatewordAction().validatePermissions("{group}sgbg\n(deny){user}sgbu2", messages);
        assertTrue(messages.hasMessageOf(Constants.PERMISSIONS, FessMessages.ERRORS_elevate_word_deny_permission));
    }

    @Test
    public void test_validatePermissions_acceptsAllowEntries() {
        final FessMessages messages = new FessMessages();
        new ApiAdminElevatewordAction().validatePermissions("{group}sgbg\n(allow){user}sgbu2", messages);
        assertTrue(messages.isEmpty());
    }

    @Test
    public void test_validatePermissions_reportsTheSpacingFirst() {
        final FessMessages messages = new FessMessages();
        new ApiAdminElevatewordAction().validatePermissions("{role}guest\n(deny) {user}sgbu1", messages);
        assertTrue(messages.hasMessageOf(Constants.PERMISSIONS, FessMessages.ERRORS_invalid_permission_spacing));
        assertFalse(messages.hasMessageOf(Constants.PERMISSIONS, FessMessages.ERRORS_elevate_word_deny_permission));
    }
}
