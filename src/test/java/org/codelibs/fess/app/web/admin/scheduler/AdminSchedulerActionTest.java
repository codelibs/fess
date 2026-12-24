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
package org.codelibs.fess.app.web.admin.scheduler;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.codelibs.fess.Constants;
import org.codelibs.fess.app.service.ScheduledJobService;
import org.codelibs.fess.app.web.CrudMode;
import org.codelibs.fess.app.web.base.FessBaseAction;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.opensearch.config.exentity.ScheduledJob;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalEntity;
import org.junit.jupiter.api.Test;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.response.pushed.PushedFormOption;

public class AdminSchedulerActionTest extends UnitFessTestCase {

    private static final String NAME = Base64.getUrlEncoder().withoutPadding().encodeToString("crawler".getBytes(Constants.CHARSET_UTF_8));

    private AdminSchedulerAction schedulerAction() throws Exception {
        suppressBindingOf(FessLoginAssist.class);
        suppressBindingOf(ScheduledJobService.class);
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        final AdminSchedulerAction action = new AdminSchedulerAction();
        inject(action);
        // systemHelper is defined in fess.xml, which the unit test container does not load
        final Field systemHelper = FessBaseAction.class.getDeclaredField("systemHelper");
        systemHelper.setAccessible(true);
        if (systemHelper.get(action) == null) {
            systemHelper.set(action, new SystemHelper());
        }
        return action;
    }

    @SuppressWarnings("unchecked")
    private CreateForm formOf(final HtmlResponse response) {
        final PushedFormOption<CreateForm> option = (PushedFormOption<CreateForm>) response.getPushedFormInfo().get().getFormOption().get();
        final CreateForm form = new CreateForm();
        option.getFormSetupper().accept(form);
        return form;
    }

    @Test
    public void test_createnewjob_acceptsAnOrdinaryConfigId() throws Exception {
        mockTokenRequested(AdminSchedulerAction.class);
        final CreateForm form = formOf(schedulerAction().createnewjob(Constants.WEB_CRAWLER_TYPE, "W1a2b3", NAME));

        assertTrue(form.scriptData, form.scriptData.contains(".webConfigIds([\"W1a2b3\"])"));
        assertTrue(form.scriptData, form.scriptData.contains(".fileConfigIds([])"));
    }

    @Test
    public void test_createnewjob_acceptsAGeneratedIdWithDashAndUnderscore() throws Exception {
        mockTokenRequested(AdminSchedulerAction.class);
        final CreateForm form = formOf(schedulerAction().createnewjob(Constants.DATA_CRAWLER_TYPE, "Ab-_9xYz", NAME));

        assertTrue(form.scriptData, form.scriptData.contains(".dataConfigIds([\"Ab-_9xYz\"])"));
    }

    @Test
    public void test_createnewjob_refusesAnIdWithAQuote() throws Exception {
        final AdminSchedulerAction action = schedulerAction();

        assertValidationError(() -> action.createnewjob(Constants.WEB_CRAWLER_TYPE, "a\"b", NAME)).handle(data -> {
            data.requiredMessageOf("_global", "errors.invalid_str_is_included");
        });
    }

    @Test
    public void test_createnewjob_refusesAnIdWithABracket() throws Exception {
        final AdminSchedulerAction action = schedulerAction();

        assertValidationError(() -> action.createnewjob(Constants.FILE_CRAWLER_TYPE, "a]).x(", NAME)).handle(data -> {
            data.requiredMessageOf("_global", "errors.invalid_str_is_included");
        });
    }

    @Test
    public void test_createnewjob_refusesAnEmptyOrMissingId() throws Exception {
        final AdminSchedulerAction action = schedulerAction();

        assertValidationError(() -> action.createnewjob(Constants.WEB_CRAWLER_TYPE, "", NAME));
        assertValidationError(() -> action.createnewjob(Constants.WEB_CRAWLER_TYPE, null, NAME));
    }

    @Test
    public void test_createnewjob_refusesAnUnknownType() throws Exception {
        final AdminSchedulerAction action = schedulerAction();

        assertValidationError(() -> action.createnewjob("other_crawling", "W1a2b3", NAME)).handle(data -> {
            data.requiredMessageOf("_global", "errors.invalid_str_is_included");
        });
        assertValidationError(() -> action.createnewjob(null, "W1a2b3", NAME));
    }

    @Test
    public void test_createnewjob_refusesANameThatIsNotBase64OrMissing() throws Exception {
        mockTokenRequested(AdminSchedulerAction.class);
        final AdminSchedulerAction action = schedulerAction();
        assertValidationError(() -> action.createnewjob(Constants.WEB_CRAWLER_TYPE, "W1a2b3", "not base64!")).handle(data -> {
            data.requiredMessageOf("_global", "errors.invalid_str_is_included");
        });
        assertValidationError(() -> action.createnewjob(Constants.WEB_CRAWLER_TYPE, "W1a2b3", null));
    }

    @Test
    public void test_stop_stopsAJobWhileTheSettingsAreReadOnly() throws Exception {
        ComponentUtil.register(new MaintenanceHelper() {
            @Override
            public boolean isReadOnly() {
                return true;
            }
        }, MaintenanceHelper.class.getCanonicalName());
        final List<String> stopped = new ArrayList<>();
        final AdminSchedulerAction action = schedulerAction();
        final ScheduledJobService service = new ScheduledJobService() {
            @Override
            public OptionalEntity<ScheduledJob> getScheduledJob(final String id) {
                return OptionalEntity.of(new ScheduledJob() {
                    private static final long serialVersionUID = 1L;

                    @Override
                    public void stop() {
                        stopped.add(id);
                    }
                });
            }
        };
        final Field serviceField = AdminSchedulerAction.class.getDeclaredField("scheduledJobService");
        serviceField.setAccessible(true);
        serviceField.set(action, service);
        final EditForm form = new EditForm();
        form.crudMode = CrudMode.DETAILS;
        form.id = "job1";
        form.name = "Job";
        form.target = "all";
        form.scriptType = Constants.DEFAULT_SCRIPT;
        form.sortOrder = 0;
        form.versionNo = 1;
        mockTokenRequested(AdminSchedulerAction.class);

        action.stop(form);

        assertTokenVerified();
        assertEquals(List.of("job1"), stopped);
    }
}
