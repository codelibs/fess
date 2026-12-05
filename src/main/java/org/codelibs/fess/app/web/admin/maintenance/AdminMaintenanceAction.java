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

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.fess.Constants;
import org.codelibs.fess.annotation.Secured;
import org.codelibs.fess.app.web.base.FessAdminAction;
import org.codelibs.fess.helper.CoordinatorHelper;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.util.ComponentUtil;
import org.lastaflute.web.Execute;
import org.lastaflute.web.response.ActionResponse;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.ruts.process.ActionRuntime;
import org.codelibs.fesen.opensearch.core.action.ActionListener;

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
    //                                                                            Constant
    //
    private static final Logger logger = LogManager.getLogger(AdminMaintenanceAction.class);

    // ===================================================================================
    //                                                                           Attribute
    //

    /**
     * Search engine client for performing maintenance operations on indices.
     */
    @Resource
    protected SearchEngineClient searchEngineClient;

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

    private HtmlResponse asIndexHtml() {
        return asHtml(path_AdminMaintenance_AdminMaintenanceJsp).useForm(ActionForm.class, op -> op.setup(f -> {
            f.replaceAliases = Constants.ON;
            f.resetDictionaries = null;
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
        if (startReindex(isCheckboxEnabled(form.replaceAliases), isCheckboxEnabled(form.resetDictionaries), form.numberOfShardsForDoc,
                form.autoExpandReplicasForDoc)) {
            saveInfo(messages -> messages.addSuccessStartedDataUpdate(GLOBAL));
        }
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
        final CoordinatorHelper coordinator = ComponentUtil.getCoordinatorHelper();
        if (!coordinator.tryStartOperation("reload_doc_index")) {
            saveError(messages -> messages.addErrorsOperationAlreadyRunning(GLOBAL,
                    coordinator.getOperationInfo("reload_doc_index").map(o -> o.hostname).orElse("unknown")));
            return redirect(getClass());
        }
        try {
            searchEngineClient.flushConfigFiles(() -> {
                final String docIndex = fessConfig.getIndexDocumentUpdateIndex();
                searchEngineClient.admin().indices().prepareClose(docIndex).execute(ActionListener.wrap(res -> {
                    logger.info("Closing index: {}", docIndex);
                    searchEngineClient.admin().indices().prepareOpen(docIndex).execute(ActionListener.wrap(res2 -> {
                        logger.info("Opened index: {}", docIndex);
                        coordinator.completeOperation("reload_doc_index");
                    }, e -> {
                        logger.warn("Failed to open index: {}", docIndex, e);
                        coordinator.completeOperation("reload_doc_index");
                    }));
                }, e -> {
                    logger.warn("Failed to close index: {}", docIndex, e);
                    coordinator.completeOperation("reload_doc_index");
                }));
            });
        } catch (final Exception e) {
            coordinator.completeOperation("reload_doc_index");
            throw e;
        }
        saveInfo(messages -> messages.addSuccessStartedDataUpdate(GLOBAL));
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
        final CoordinatorHelper coordinator = ComponentUtil.getCoordinatorHelper();
        if (!coordinator.tryStartOperation("clear_crawler_index")) {
            saveError(messages -> messages.addErrorsOperationAlreadyRunning(GLOBAL,
                    coordinator.getOperationInfo("clear_crawler_index").map(o -> o.hostname).orElse("unknown")));
            return redirect(getClass());
        }
        try {
            searchEngineClient.admin()
                    .indices()
                    .prepareDelete(//
                            fessConfig.getIndexDocumentCrawlerIndex() + ".queue", //
                            fessConfig.getIndexDocumentCrawlerIndex() + ".data", //
                            fessConfig.getIndexDocumentCrawlerIndex() + ".filter")
                    .execute(ActionListener.wrap(res -> {
                        logger.info("Deleted .crawler indices.");
                        coordinator.completeOperation("clear_crawler_index");
                    }, e -> {
                        logger.warn("Failed to delete .crawler.* indices.", e);
                        coordinator.completeOperation("clear_crawler_index");
                    }));
        } catch (final Exception e) {
            coordinator.completeOperation("clear_crawler_index");
            throw e;
        }
        saveInfo(messages -> messages.addSuccessStartedDataUpdate(GLOBAL));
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

        final CoordinatorHelper coordinator = ComponentUtil.getCoordinatorHelper();
        if (!coordinator.tryStartOperation("reindex_config")) {
            saveError(messages -> messages.addErrorsOperationAlreadyRunning(GLOBAL,
                    coordinator.getOperationInfo("reindex_config").map(o -> o.hostname).orElse("unknown")));
            return redirect(getClass());
        }

        new Thread(() -> {
            try {
                if (!searchEngineClient.reindexConfigIndices(loadBulkData, targetPrefixes)) {
                    logger.warn("Failed to rebuild config indices");
                }
            } catch (final Exception e) {
                logger.warn("Failed to rebuild config indices", e);
            } finally {
                coordinator.completeOperation("reindex_config");
            }
        }, "rebuild-config-indices").start();

        saveInfo(messages -> messages.addSuccessStartedDataUpdate(GLOBAL));
        return redirect(getClass());
    }

    /**
     * Starts a reindex operation with the specified parameters.
     *
     * @param replaceAliases whether to replace aliases after reindexing
     * @param resetDictionaries whether to reset dictionaries during reindexing
     * @param numberOfShards the number of shards for the new index
     * @param autoExpandReplicas the auto expand replicas setting for the new index
     * @return true if the reindex operation started successfully, false otherwise
     */
    protected boolean startReindex(final boolean replaceAliases, final boolean resetDictionaries, final String numberOfShards,
            final String autoExpandReplicas) {
        final CoordinatorHelper coordinator = ComponentUtil.getCoordinatorHelper();
        if (!coordinator.tryStartOperation("reindex")) {
            saveError(messages -> messages.addErrorsOperationAlreadyRunning(GLOBAL,
                    coordinator.getOperationInfo("reindex").map(o -> o.hostname).orElse("unknown")));
            return false;
        }

        final String docIndex = "fess";
        final String fromIndex = fessConfig.getIndexDocumentUpdateIndex();
        final String toIndex = docIndex + "." + new SimpleDateFormat(Constants.DOCUMENT_INDEX_SUFFIX_PATTERN).format(new Date());
        if (searchEngineClient.createIndex(docIndex, toIndex, numberOfShards, autoExpandReplicas, resetDictionaries)) {
            try {
                searchEngineClient.admin()
                        .cluster()
                        .prepareHealth(toIndex)
                        .setWaitForYellowStatus()
                        .execute(ActionListener.wrap(response -> {
                            try {
                                searchEngineClient.addMapping(docIndex, "doc", toIndex);
                                if (searchEngineClient.copyDocIndex(fromIndex, toIndex, replaceAliases) && replaceAliases
                                        && !searchEngineClient.updateAlias(toIndex)) {
                                    logger.warn("Failed to update aliases for {} and {}", fromIndex, toIndex);
                                }
                            } finally {
                                coordinator.completeOperation("reindex");
                            }
                        }, e -> {
                            coordinator.completeOperation("reindex");
                            logger.warn("Failed to reindex from {} to {}", fromIndex, toIndex, e);
                        }));
            } catch (final Exception e) {
                coordinator.completeOperation("reindex");
                throw e;
            }
            return true;
        }
        coordinator.completeOperation("reindex");
        saveError(messages -> messages.addErrorsFailedToReindex(GLOBAL, fromIndex, toIndex));
        return false;
    }

}
