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

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.helper.MaintenanceHelper.OperationResult;
import org.codelibs.fess.helper.MaintenanceHelper.Outcome;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.lastaflute.core.message.UserMessage;
import org.lastaflute.core.message.UserMessages;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.token.TokenErrorHook;
import org.lastaflute.web.response.pushed.PushedFormOption;
import org.lastaflute.web.validation.VaErrorHook;
import org.lastaflute.web.validation.VaMessenger;
import org.lastaflute.web.validation.VaMore;
import org.lastaflute.web.validation.ValidationSuccess;

public class AdminMaintenanceActionTest extends UnitFessTestCase {

    // ===================================================================================
    //                                                                    reloadDocIndex
    //                                                                    ==============

    @Test
    public void test_reloadDocIndex_isIgnoredWithoutThePlugins() {
        // the button is hidden without the plugins, so only a hand-made request gets here. ActionForm has
        // validator annotations: LastaFlute answers 500 if the method returns without calling validate()
        for (final String type : new String[] { "vanilla", "aws", "cloud" }) {
            final List<Class<?>> redirects = new ArrayList<>();
            final List<Object> validated = new ArrayList<>();
            final AdminMaintenanceAction action = new AdminMaintenanceAction() {
                {
                    fessConfig = new FessConfig.SimpleImpl() {
                        private static final long serialVersionUID = 1L;

                        @Override
                        public String getSearchEngineType() {
                            return type;
                        }
                    };
                    maintenanceHelper = new MaintenanceHelper() {
                        @Override
                        public OperationResult reloadDocIndex() {
                            throw new AssertionError("the index must not be closed and reopened");
                        }
                    };
                }

                @Override
                public ValidationSuccess validate(final Object form, final VaMore<FessMessages> moreValidationLambda,
                        final VaErrorHook validationErrorLambda) {
                    validated.add(form);
                    return null;
                }

                @Override
                protected HtmlResponse redirect(final Class<?> actionType) {
                    redirects.add(actionType);
                    return HtmlResponse.undefined();
                }
            };

            action.reloadDocIndex(new ActionForm());

            assertEquals(type, 1, validated.size());
            assertEquals(type, 1, redirects.size());
            assertTrue(type, AdminMaintenanceAction.class.isAssignableFrom(redirects.get(0)));
        }
    }

    // ===================================================================================
    //                                                                       running jobs
    //                                                                       ============

    @Test
    public void test_operations_nameTheRunningJobs() {
        final OperationResult refused = new OperationResult(Outcome.JOBS_RUNNING, null, null, null, "Default Crawler, Suggest Indexer");
        final List<FessMessages> errors = new ArrayList<>();
        final AdminMaintenanceAction action = new AdminMaintenanceAction() {
            {
                fessConfig = new FessConfig.SimpleImpl() {
                    private static final long serialVersionUID = 1L;

                    @Override
                    public String getSearchEngineType() {
                        return "default";
                    }
                };
                maintenanceHelper = new MaintenanceHelper() {
                    @Override
                    public OperationResult startReindex(final boolean replaceAliases, final boolean resetDictionaries,
                            final String numberOfShards, final String autoExpandReplicas) {
                        return refused;
                    }

                    @Override
                    public OperationResult reloadDocIndex() {
                        return refused;
                    }

                    @Override
                    public OperationResult clearCrawlerIndex() {
                        return refused;
                    }

                    @Override
                    public OperationResult rebuildConfigIndices(final boolean loadBulkData, final Set<String> targetPrefixes) {
                        return refused;
                    }
                };
            }

            @Override
            public ValidationSuccess validate(final Object form, final VaMore<FessMessages> moreValidationLambda,
                    final VaErrorHook validationErrorLambda) {
                return null;
            }

            @Override
            protected void verifyToken(final TokenErrorHook errorResponseLambda) {
                // no session in the unit test
            }

            @Override
            protected void saveError(final VaMessenger<FessMessages> validationMessagesLambda) {
                final FessMessages messages = new FessMessages();
                validationMessagesLambda.message(messages);
                errors.add(messages);
            }

            @Override
            protected HtmlResponse redirect(final Class<?> actionType) {
                return HtmlResponse.undefined();
            }
        };

        action.reindexOnly(new ActionForm());
        action.reloadDocIndex(new ActionForm());
        action.clearCrawlerIndex(new ActionForm());
        final ActionForm rebuild = new ActionForm();
        rebuild.rebuildConfigIndex = "on";
        action.reindexConfigIndices(rebuild);

        assertEquals(4, errors.size());
        for (final FessMessages messages : errors) {
            final UserMessage message = messages.accessByIteratorOf(UserMessages.GLOBAL_PROPERTY_KEY).next();
            assertEquals(FessMessages.ERRORS_operation_while_jobs_running, "{" + message.getMessageKey() + "}");
            assertEquals("Default Crawler, Suggest Indexer", message.getValues()[0]);
        }
    }

    // ===================================================================================
    //                                                                     FessMessages
    //                                                                     ==============

    @Test
    public void test_operationAlreadyRunningMessageKey() {
        assertEquals("{errors.operation_already_running}", FessMessages.ERRORS_operation_already_running);
    }

    @Test
    public void test_addErrorsOperationAlreadyRunning() {
        final FessMessages messages = new FessMessages();
        final FessMessages result = messages.addErrorsOperationAlreadyRunning("testProperty", "host1");
        assertNotNull(result);
        assertFalse(result.isEmpty());
        assertTrue(result.hasMessageOf("testProperty"));
    }

    @Test
    public void test_addErrorsOperationAlreadyRunning_withDifferentHosts() {
        final FessMessages messages1 = new FessMessages();
        messages1.addErrorsOperationAlreadyRunning("prop", "host1");
        assertFalse(messages1.isEmpty());

        final FessMessages messages2 = new FessMessages();
        messages2.addErrorsOperationAlreadyRunning("prop", "node1@host2");
        assertFalse(messages2.isEmpty());
    }

    // ===================================================================================
    //                                                                         Constants
    //                                                                         ==========

    @Test
    public void test_roleConstant() {
        assertEquals("admin-maintenance", AdminMaintenanceAction.ROLE);
    }

    // ===================================================================================
    //                                                                         ActionForm
    //                                                                         ===========

    @Test
    public void test_actionForm_defaults() {
        final ActionForm form = new ActionForm();
        assertNull(form.replaceAliases);
        assertNull(form.resetDictionaries);
        // numberOfShardsForDoc and autoExpandReplicasForDoc have defaults from FessConfig
        assertNotNull(form.numberOfShardsForDoc);
        assertNotNull(form.autoExpandReplicasForDoc);
        assertNull(form.loadBulkData);
        // an unchecked box is not sent, so a submitted form must start unchecked
        assertNull(form.rebuildConfigIndex);
        assertNull(form.rebuildUserIndex);
        assertNull(form.rebuildLogIndex);
    }

    @Test
    public void test_actionForm_setValues() {
        final ActionForm form = new ActionForm();
        form.replaceAliases = "on";
        form.resetDictionaries = "on";
        form.numberOfShardsForDoc = "5";
        form.autoExpandReplicasForDoc = "0-1";
        form.loadBulkData = "on";
        form.rebuildConfigIndex = "on";
        form.rebuildUserIndex = "on";
        form.rebuildLogIndex = "on";

        assertEquals("on", form.replaceAliases);
        assertEquals("on", form.resetDictionaries);
        assertEquals("5", form.numberOfShardsForDoc);
        assertEquals("0-1", form.autoExpandReplicasForDoc);
        assertEquals("on", form.loadBulkData);
        assertEquals("on", form.rebuildConfigIndex);
        assertEquals("on", form.rebuildUserIndex);
        assertEquals("on", form.rebuildLogIndex);
    }

    /** The screen starts with fess_config checked, and it stays unchecked once the box is cleared. */
    @Test
    @SuppressWarnings("unchecked")
    public void test_index_checksConfigIndexAtFirst() {
        suppressBindingOf(FessLoginAssist.class);
        final AdminMaintenanceAction action = new AdminMaintenanceAction();
        inject(action);
        final PushedFormOption<ActionForm> option =
                (PushedFormOption<ActionForm>) action.asIndexHtml().getPushedFormInfo().get().getFormOption().get();
        final ActionForm form = new ActionForm();
        option.getFormSetupper().accept(form);

        assertEquals("on", form.rebuildConfigIndex);
        assertEquals("on", form.replaceAliases);
    }

    // ===================================================================================
    //                                                                  During a rebuild
    //                                                                  ================

    @Test
    public void test_verifyToken_passesWhileTheSettingsAreReadOnly() {
        registerReadOnly();
        suppressBindingOf(FessLoginAssist.class);
        final AdminMaintenanceAction action = new AdminMaintenanceAction();
        inject(action);
        mockTokenRequested(AdminMaintenanceAction.class);

        action.verifyToken(() -> {
            throw new AssertionError("the maintenance operations stay available");
        });

        assertTokenVerified();
    }

    private static void registerReadOnly() {
        ComponentUtil.register(new MaintenanceHelper() {
            @Override
            public boolean isReadOnly() {
                return true;
            }
        }, MaintenanceHelper.class.getCanonicalName());
    }
}
