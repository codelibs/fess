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
package org.codelibs.fess.app.web.api.admin.maintenance;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.codelibs.fess.app.web.api.ApiResult;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.helper.MaintenanceHelper.OperationResult;
import org.codelibs.fess.helper.MaintenanceHelper.OperationStatus;
import org.codelibs.fess.helper.MaintenanceHelper.Outcome;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.lastaflute.web.response.JsonResponse;
import org.lastaflute.web.validation.exception.ValidationErrorException;

public class ApiAdminMaintenanceActionTest extends UnitFessTestCase {

    private static class StubMaintenanceHelper extends MaintenanceHelper {

        OperationResult result = new OperationResult(Outcome.STARTED, null, null, null, null);

        final List<List<Object>> calls = new ArrayList<>();

        List<OperationStatus> statuses = List.of();

        @Override
        public OperationResult startReindex(final boolean replaceAliases, final boolean resetDictionaries, final String numberOfShards,
                final String autoExpandReplicas) {
            calls.add(List.of("reindex", replaceAliases, resetDictionaries, numberOfShards, autoExpandReplicas));
            return result;
        }

        @Override
        public OperationResult reloadDocIndex() {
            calls.add(List.of("reload"));
            return result;
        }

        @Override
        public OperationResult clearCrawlerIndex() {
            calls.add(List.of("crawler"));
            return result;
        }

        @Override
        public OperationResult rebuildConfigIndices(final boolean loadBulkData, final Set<String> targetPrefixes) {
            calls.add(List.of("rebuild", loadBulkData, targetPrefixes));
            return result;
        }

        @Override
        public List<OperationStatus> getOperationStatuses() {
            return statuses;
        }
    }

    private final StubMaintenanceHelper helper = new StubMaintenanceHelper();

    // ===================================================================================
    //                                                                         put$reindex
    //                                                                         ===========

    @Test
    public void test_put$reindex_emptyBody_usesDefaults() throws Exception {
        assertOkResponse(createInjectedAction().put$reindex(new ReindexBody()));

        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        assertEquals(List.of(List.of("reindex", true, false, fessConfig.getIndexNumberOfShards(), fessConfig.getIndexAutoExpandReplicas())),
                helper.calls);
    }

    @Test
    public void test_put$reindex_blankShards_usesDefault() throws Exception {
        final ReindexBody body = new ReindexBody();
        body.numberOfShardsForDoc = " ";
        body.autoExpandReplicasForDoc = "";

        assertOkResponse(createInjectedAction().put$reindex(body));

        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        assertEquals(List.of(List.of("reindex", true, false, fessConfig.getIndexNumberOfShards(), fessConfig.getIndexAutoExpandReplicas())),
                helper.calls);
    }

    @Test
    public void test_put$reindex_passesValues() throws Exception {
        final ReindexBody body = new ReindexBody();
        body.replaceAliases = false;
        body.resetDictionaries = true;
        body.numberOfShardsForDoc = "5";
        body.autoExpandReplicasForDoc = "0-1";

        assertOkResponse(createInjectedAction().put$reindex(body));

        assertEquals(List.of(List.of("reindex", false, true, "5", "0-1")), helper.calls);
    }

    @Test
    public void test_put$reindex_alreadyRunning() throws Exception {
        helper.result = new OperationResult(Outcome.ALREADY_RUNNING, "host1", null, null, null);
        final ApiAdminMaintenanceAction action = createInjectedAction();

        assertValidationError(FessMessages.ERRORS_operation_already_running,
                assertThrows(ValidationErrorException.class, () -> action.put$reindex(new ReindexBody())));
    }

    @Test
    public void test_put$reindex_failed() throws Exception {
        helper.result = new OperationResult(Outcome.FAILED, null, "fess.update", "fess.new", null);
        final ApiAdminMaintenanceAction action = createInjectedAction();

        assertValidationError(FessMessages.ERRORS_failed_to_reindex,
                assertThrows(ValidationErrorException.class, () -> action.put$reindex(new ReindexBody())));
    }

    // ===================================================================================
    //                                                                         put$rebuild
    //                                                                         ===========

    @Test
    public void test_put$rebuild_noTarget() throws Exception {
        final RebuildBody allFalse = new RebuildBody();
        allFalse.rebuildConfigIndex = false;
        allFalse.rebuildUserIndex = false;
        allFalse.rebuildLogIndex = false;
        allFalse.loadBulkData = true;
        final ApiAdminMaintenanceAction action = createInjectedAction();

        for (final RebuildBody body : List.of(new RebuildBody(), allFalse)) {
            assertValidationError(FessMessages.ERRORS_no_target_index_selected,
                    assertThrows(ValidationErrorException.class, () -> action.put$rebuild(body)));
        }
        assertTrue(helper.calls.isEmpty());
    }

    @Test
    public void test_put$rebuild_targets() throws Exception {
        final RebuildBody body = new RebuildBody();
        body.rebuildConfigIndex = true;
        body.rebuildLogIndex = true;

        assertOkResponse(createInjectedAction().put$rebuild(body));

        assertEquals(List.of(List.of("rebuild", false, Set.of("fess_config", "fess_log"))), helper.calls);
    }

    // ===================================================================================
    //                                                              put$reload / delete
    //                                                              ====================

    @Test
    public void test_put$reload_pluginless() throws Exception {
        for (final String type : new String[] { "vanilla", "aws", "cloud" }) {
            final ApiAdminMaintenanceAction action = createInjectedAction();
            final Field fessConfigField = org.codelibs.fess.app.web.base.FessBaseAction.class.getDeclaredField("fessConfig");
            fessConfigField.setAccessible(true);
            fessConfigField.set(action, new FessConfig.SimpleImpl() {
                private static final long serialVersionUID = 1L;

                @Override
                public String getSearchEngineType() {
                    return type;
                }
            });

            final JsonResponse<ApiResult> response = action.put$reload();

            assertEquals(type, Integer.valueOf(404), response.getHttpStatus().get());
        }
        assertTrue(helper.calls.isEmpty());
    }

    @Test
    public void test_put$reload_and_delete$crawler() throws Exception {
        final ApiAdminMaintenanceAction action = createInjectedAction();

        assertOkResponse(action.put$reload());
        assertOkResponse(action.delete$crawler());
        assertEquals(List.of(List.of("reload"), List.of("crawler")), helper.calls);

        helper.result = new OperationResult(Outcome.ALREADY_RUNNING, "host1", null, null, null);
        assertValidationError(FessMessages.ERRORS_operation_already_running,
                assertThrows(ValidationErrorException.class, action::put$reload));
        assertValidationError(FessMessages.ERRORS_operation_already_running,
                assertThrows(ValidationErrorException.class, action::delete$crawler));
    }

    @Test
    public void test_operations_jobsRunning() throws Exception {
        helper.result = new OperationResult(Outcome.JOBS_RUNNING, null, null, null, "Default Crawler");
        final RebuildBody body = new RebuildBody();
        body.rebuildLogIndex = true;
        final ApiAdminMaintenanceAction action = createInjectedAction();

        assertValidationError(FessMessages.ERRORS_operation_while_jobs_running,
                assertThrows(ValidationErrorException.class, () -> action.put$reindex(new ReindexBody())));
        assertValidationError(FessMessages.ERRORS_operation_while_jobs_running,
                assertThrows(ValidationErrorException.class, action::put$reload));
        assertValidationError(FessMessages.ERRORS_operation_while_jobs_running,
                assertThrows(ValidationErrorException.class, action::delete$crawler));
        assertValidationError(FessMessages.ERRORS_operation_while_jobs_running,
                assertThrows(ValidationErrorException.class, () -> action.put$rebuild(body)));
    }

    // ===================================================================================
    //                                                                           get$index
    //                                                                           =========

    @Test
    @SuppressWarnings("unchecked")
    public void test_get$index() throws Exception {
        helper.statuses =
                List.of(new OperationStatus("reindex", true, "host1", 1000L), new OperationStatus("reindex_config", false, null, null));

        final Object apiResponse = responseOf(createInjectedAction().get$index());

        final Field operationsField = ApiResult.ApiMaintenanceResponse.class.getDeclaredField("operations");
        operationsField.setAccessible(true);
        final List<Map<String, Object>> operations = (List<Map<String, Object>>) operationsField.get(apiResponse);
        assertEquals(2, operations.size());
        assertEquals(Map.of("name", "reindex", "running", true, "hostname", "host1", "created_time", 1000L), operations.get(0));
        assertEquals(Map.of("name", "reindex_config", "running", false), operations.get(1));
    }

    // ===================================================================================
    //                                                                              Helper
    //                                                                              ======

    private ApiAdminMaintenanceAction createInjectedAction() throws Exception {
        suppressBindingOf(org.codelibs.fess.app.web.base.login.FessLoginAssist.class);
        // see ApiAdminThemeActionTest: the token service cannot be assembled in the unit container
        suppressBindingOf(org.codelibs.fess.app.service.AccessTokenService.class);
        // app.xml, which registers the helper, is not part of the unit container
        suppressBindingOf(MaintenanceHelper.class);
        final ApiAdminMaintenanceAction action = new ApiAdminMaintenanceAction();
        inject(action);
        action.maintenanceHelper = helper;

        final org.codelibs.fess.helper.SystemHelper systemHelperInstance = new org.codelibs.fess.helper.SystemHelper();
        final Field systemHelperField = org.codelibs.fess.app.web.base.FessBaseAction.class.getDeclaredField("systemHelper");
        systemHelperField.setAccessible(true);
        if (systemHelperField.get(action) == null) {
            systemHelperField.set(action, systemHelperInstance);
        }
        ComponentUtil.register(systemHelperInstance, "systemHelper");

        final Field fessConfigField = org.codelibs.fess.app.web.base.FessBaseAction.class.getDeclaredField("fessConfig");
        fessConfigField.setAccessible(true);
        if (fessConfigField.get(action) == null) {
            fessConfigField.set(action, ComponentUtil.getFessConfig());
        }
        return action;
    }

    private void assertValidationError(final String messageKey, final ValidationErrorException e) {
        assertTrue(e.getMessages().toString(), e.getMessages().toString().contains(messageKey.replaceAll("[{}]", "")));
    }

    private Object responseOf(final JsonResponse<ApiResult> response) throws Exception {
        final Field responseField = ApiResult.class.getDeclaredField("response");
        responseField.setAccessible(true);
        return responseField.get(response.getJsonResult());
    }

    private void assertOkResponse(final JsonResponse<ApiResult> response) throws Exception {
        final Field statusField = ApiResult.ApiResponse.class.getDeclaredField("status");
        statusField.setAccessible(true);
        assertEquals(ApiResult.Status.OK.getId(), ((Integer) statusField.get(responseOf(response))).intValue());
    }

    @Test
    public void test_isAllowedWhileReadOnly_everyOperation() {
        final ApiAdminMaintenanceAction action = new ApiAdminMaintenanceAction();

        for (final String execute : new String[] { "put$reindex", "put$reload", "delete$crawler", "put$rebuild" }) {
            assertTrue(execute, action.isAllowedWhileReadOnly(execute));
        }
    }
}
