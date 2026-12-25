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

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.app.web.api.ApiResult;
import org.codelibs.fess.app.web.api.admin.FessApiAdminAction;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.helper.MaintenanceHelper.OperationResult;
import org.codelibs.fess.helper.MaintenanceHelper.OperationStatus;
import org.lastaflute.web.Execute;
import org.lastaflute.web.response.JsonResponse;
import org.lastaflute.web.response.StreamResponse;

import jakarta.annotation.Resource;

/**
 * API action for the maintenance operations of the maintenance screen. An operation runs
 * asynchronously: an OK response means that it was started.
 */
public class ApiAdminMaintenanceAction extends FessApiAdminAction {

    // ===================================================================================
    //                                                                         Constructor
    //                                                                         ===========
    /**
     * Default constructor.
     */
    public ApiAdminMaintenanceAction() {
    }

    // ===================================================================================
    //                                                                           Attribute
    //                                                                           =========
    /** Helper that runs the maintenance operations, shared with the maintenance screen. */
    @Resource
    protected MaintenanceHelper maintenanceHelper;

    // ===================================================================================
    //                                                                      Search Execute
    //                                                                      ==============

    /**
     * Returns the running state of the maintenance operations. An operation that is not running
     * may have failed.
     *
     * @return JSON response containing the state of each operation
     */
    // GET /api/admin/maintenance
    @Execute
    public JsonResponse<ApiResult> get$index() {
        final List<Map<String, Object>> operations = maintenanceHelper.getOperationStatuses().stream().map(this::toMap).toList();
        return asJson(new ApiResult.ApiMaintenanceResponse().operations(operations).status(ApiResult.Status.OK).result());
    }

    /**
     * Starts to copy the documents into a new index.
     *
     * @param body the reindex settings
     * @return JSON response
     */
    // PUT /api/admin/maintenance/reindex
    @Execute
    public JsonResponse<ApiResult> put$reindex(final ReindexBody body) {
        validateApi(body, messages -> {});
        final String numberOfShards =
                StringUtil.isBlank(body.numberOfShardsForDoc) ? fessConfig.getIndexNumberOfShards() : body.numberOfShardsForDoc;
        final String autoExpandReplicas =
                StringUtil.isBlank(body.autoExpandReplicasForDoc) ? fessConfig.getIndexAutoExpandReplicas() : body.autoExpandReplicasForDoc;
        return asResultResponse(maintenanceHelper.startReindex(!Boolean.FALSE.equals(body.replaceAliases),
                Boolean.TRUE.equals(body.resetDictionaries), numberOfShards, autoExpandReplicas));
    }

    /**
     * Reloads the document index, which makes the search engine read the dictionaries again.
     *
     * @return JSON response, with HTTP 404 when the search engine runs without the CodeLibs plugins
     */
    // PUT /api/admin/maintenance/reload
    @Execute
    public JsonResponse<ApiResult> put$reload() {
        if (fessConfig.isFesenPluginless()) {
            return asPluginsRequiredResponse();
        }
        return asResultResponse(maintenanceHelper.reloadDocIndex());
    }

    /**
     * Deletes the crawler indices.
     *
     * @return JSON response
     */
    // DELETE /api/admin/maintenance/crawler
    @Execute
    public JsonResponse<ApiResult> delete$crawler() {
        return asResultResponse(maintenanceHelper.clearCrawlerIndex());
    }

    /**
     * Rebuilds the selected configuration indices with the latest mappings.
     *
     * @param body the targets of the rebuild
     * @return JSON response
     */
    // PUT /api/admin/maintenance/rebuild
    @Execute
    public JsonResponse<ApiResult> put$rebuild(final RebuildBody body) {
        validateApi(body, messages -> {});
        final Set<String> targetPrefixes = new HashSet<>();
        if (Boolean.TRUE.equals(body.rebuildConfigIndex)) {
            targetPrefixes.add("fess_config");
        }
        if (Boolean.TRUE.equals(body.rebuildUserIndex)) {
            targetPrefixes.add("fess_user");
        }
        if (Boolean.TRUE.equals(body.rebuildLogIndex)) {
            targetPrefixes.add("fess_log");
        }
        if (targetPrefixes.isEmpty()) {
            throwValidationErrorApi(messages -> messages.addErrorsNoTargetIndexSelected(GLOBAL));
        }
        return asResultResponse(maintenanceHelper.rebuildConfigIndices(Boolean.TRUE.equals(body.loadBulkData), targetPrefixes));
    }

    /**
     * Downloads diagnostic logs and system information as a ZIP file.
     *
     * @return streaming response containing the diagnostic ZIP file
     */
    // GET /api/admin/maintenance/diagnostic
    @Execute
    public StreamResponse get$diagnostic() {
        final String diagnosticId = maintenanceHelper.createDiagnosticId();
        return asStream(diagnosticId + ".zip").contentTypeOctetStream()
                .stream(out -> maintenanceHelper.writeDiagnostic(out.stream(), diagnosticId));
    }

    // ===================================================================================
    //                                                                        Assist Logic
    //                                                                        ============

    private JsonResponse<ApiResult> asResultResponse(final OperationResult result) {
        switch (result.outcome()) {
        case ALREADY_RUNNING -> throwValidationErrorApi(messages -> messages.addErrorsOperationAlreadyRunning(GLOBAL, result.hostname()));
        case JOBS_RUNNING -> throwValidationErrorApi(messages -> messages.addErrorsOperationWhileJobsRunning(GLOBAL, result.jobNames()));
        case FAILED -> throwValidationErrorApi(messages -> messages.addErrorsFailedToReindex(GLOBAL, result.fromIndex(), result.toIndex()));
        case STARTED -> {
            // nothing to report
        }
        }
        return asJson(new ApiResult.ApiResponse().status(ApiResult.Status.OK).result());
    }

    private Map<String, Object> toMap(final OperationStatus status) {
        final Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", status.name());
        map.put("running", status.running());
        if (status.running()) {
            map.put("hostname", status.hostname());
            map.put("created_time", status.createdTime());
        }
        return map;
    }

    @Override
    protected boolean isAllowedWhileReadOnly(final String executeName) {
        return true;
    }

}
