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
package org.codelibs.fess.app.web.admin.maintenance;

import java.util.HashSet;
import java.util.Set;

import org.codelibs.fess.Constants;
import org.codelibs.fess.annotation.Secured;
import org.codelibs.fess.app.web.base.FessAdminAction;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.helper.MaintenanceHelper.OperationResult;
import org.lastaflute.web.Execute;
import org.lastaflute.web.response.ActionResponse;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.ruts.process.ActionRuntime;
import org.lastaflute.web.token.TokenErrorHook;

import jakarta.annotation.Resource;

/**
 * Admin action for maintenance operations including reindexing, log management,
 * and system diagnostics.
 */
public class AdminMaintenanceAction extends FessAdminAction {

    /**
     * Default constructor for AdminMaintenanceAction.
     */
    public AdminMaintenanceAction() {
    }

    /**
     * Role identifier for admin maintenance operations.
     */
    public static final String ROLE = "admin-maintenance";

    // ===================================================================================
    //                                                                           Attribute
    //

    /**
     * Helper that runs the maintenance operations, shared with the admin API.
     */
    @Resource
    protected MaintenanceHelper maintenanceHelper;

    // ===================================================================================
    //                                                                               Hook
    //                                                                              ======
    @Override
    protected void setupHtmlData(final ActionRuntime runtime) {
        super.setupHtmlData(runtime);
        runtime.registerData("helpLink", systemHelper.getHelpLink(fessConfig.getOnlineHelpNameMaintenance()));
    }

    @Override
    protected String getActionRole() {
        return ROLE;
    }

    // ===================================================================================
    //                                                                      Search Execute
    //                                                                      ==============

    /**
     * Displays the main maintenance page.
     *
     * @return HTML response for the maintenance index page
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public HtmlResponse index() {
        saveToken();
        return asIndexHtml();
    }

    // the operations of this screen are not changes of the settings or users, and the rebuild is started here
    @Override
    protected void verifyToken(final TokenErrorHook validationErrorLambda) {
        verifyTokenWhileReadOnly(validationErrorLambda);
    }

    // the boxes checked at first are set here: an unchecked box sends nothing, so a default on the form would stay
    protected HtmlResponse asIndexHtml() {
        return asHtml(path_AdminMaintenance_AdminMaintenanceJsp).useForm(ActionForm.class, op -> op.setup(f -> {
            f.replaceAliases = Constants.ON;
            f.resetDictionaries = null;
            f.rebuildConfigIndex = Constants.ON;
        }));
    }

    /**
     * Starts a reindex operation based on the provided form parameters.
     *
     * @param form the action form containing reindex configuration
     * @return HTML response redirecting to the maintenance page
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse reindexOnly(final ActionForm form) {
        validate(form, messages -> {}, this::asIndexHtml);
        verifyToken(this::asIndexHtml);
        saveResultMessage(maintenanceHelper.startReindex(isCheckboxEnabled(form.replaceAliases), isCheckboxEnabled(form.resetDictionaries),
                form.numberOfShardsForDoc, form.autoExpandReplicasForDoc));
        return redirect(getClass());
    }

    /**
     * Reloads the document index by closing and reopening it, which makes the search engine read
     * the dictionaries again. The screen hides the button when the search engine runs without the
     * CodeLibs plugins, as there are no dictionaries to reload; a request made anyway is ignored.
     *
     * @param form the action form (validated but not used for configuration)
     * @return HTML response redirecting to the maintenance page
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse reloadDocIndex(final ActionForm form) {
        // ActionForm has validator annotations, so validate() must be called even for an ignored request
        validate(form, messages -> {}, this::asIndexHtml);
        if (fessConfig.isFesenPluginless()) {
            return redirect(getClass());
        }
        verifyToken(this::asIndexHtml);
        saveResultMessage(maintenanceHelper.reloadDocIndex());
        return redirect(getClass());
    }

    /**
     * Clears all crawler indices including queue, data, and filter indices.
     *
     * @param form the action form (validated but not used for configuration)
     * @return HTML response redirecting to the maintenance page
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse clearCrawlerIndex(final ActionForm form) {
        validate(form, messages -> {}, this::asIndexHtml);
        verifyToken(this::asIndexHtml);
        saveResultMessage(maintenanceHelper.clearCrawlerIndex());
        return redirect(getClass());
    }

    /**
     * Downloads diagnostic logs and system information as a ZIP file.
     *
     * @param form the action form (validated but not used for configuration)
     * @return streaming response containing the diagnostic ZIP file
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public ActionResponse downloadLogs(final ActionForm form) {
        validate(form, messages -> {}, this::asIndexHtml);
        verifyTokenKeep(this::asIndexHtml);

        final String diagnosticId = maintenanceHelper.createDiagnosticId();
        return asStream(diagnosticId + ".zip").contentTypeOctetStream()
                .stream(out -> maintenanceHelper.writeDiagnostic(out.stream(), diagnosticId));
    }

    /**
     * Rebuilds selected configuration indices with the latest mappings.
     * Executes asynchronously in a background thread.
     *
     * @param form the action form containing the target index checkboxes and loadBulkData flag
     * @return HTML response redirecting to the maintenance page
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse reindexConfigIndices(final ActionForm form) {
        validate(form, messages -> {}, this::asIndexHtml);
        verifyToken(this::asIndexHtml);

        final boolean loadBulkData = isCheckboxEnabled(form.loadBulkData);
        final Set<String> targetPrefixes = new HashSet<>();
        if (isCheckboxEnabled(form.rebuildConfigIndex)) {
            targetPrefixes.add("fess_config");
        }
        if (isCheckboxEnabled(form.rebuildUserIndex)) {
            targetPrefixes.add("fess_user");
        }
        if (isCheckboxEnabled(form.rebuildLogIndex)) {
            targetPrefixes.add("fess_log");
        }

        if (targetPrefixes.isEmpty()) {
            saveError(messages -> messages.addErrorsNoTargetIndexSelected(GLOBAL));
            return redirect(getClass());
        }

        saveResultMessage(maintenanceHelper.rebuildConfigIndices(loadBulkData, targetPrefixes));
        return redirect(getClass());
    }

    private void saveResultMessage(final OperationResult result) {
        switch (result.outcome()) {
        case STARTED -> saveInfo(messages -> messages.addSuccessStartedDataUpdate(GLOBAL));
        case ALREADY_RUNNING -> saveError(messages -> messages.addErrorsOperationAlreadyRunning(GLOBAL, result.hostname()));
        case JOBS_RUNNING -> saveError(messages -> messages.addErrorsOperationWhileJobsRunning(GLOBAL, result.jobNames()));
        case FAILED -> saveError(messages -> messages.addErrorsFailedToReindex(GLOBAL, result.fromIndex(), result.toIndex()));
        }
    }

}
