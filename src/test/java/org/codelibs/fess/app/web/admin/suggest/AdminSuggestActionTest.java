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
package org.codelibs.fess.app.web.admin.suggest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.helper.SuggestHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.lastaflute.web.LastaWebKey;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.token.exception.DoubleSubmittedRequestException;

public class AdminSuggestActionTest extends UnitFessTestCase {

    @Test
    public void test_deleteAllWords_withTheTokenDeletes() throws Exception {
        final List<String> deleted = new ArrayList<>();
        final AdminSuggestAction action = createAction(deleted);
        mockTokenRequested(action.getClass());

        final HtmlResponse response = action.deleteAllWords();

        assertTokenVerified();
        assertEquals(List.of("all"), deleted);
        validateHtmlData(response).assertRedirect(AdminSuggestAction.class);
    }

    @Test
    public void test_deleteAllWords_withoutTheTokenDeletesNothing() throws Exception {
        assertRefusedWithoutToken(AdminSuggestAction::deleteAllWords);
    }

    @Test
    public void test_deleteAllWords_withAnInvalidTokenDeletesNothing() throws Exception {
        assertRefusedWithInvalidToken(AdminSuggestAction::deleteAllWords);
    }

    @Test
    public void test_deleteDocumentWords_withTheTokenDeletes() throws Exception {
        final List<String> deleted = new ArrayList<>();
        final AdminSuggestAction action = createAction(deleted);
        mockTokenRequested(action.getClass());

        action.deleteDocumentWords();

        assertTokenVerified();
        assertEquals(List.of("document"), deleted);
    }

    @Test
    public void test_deleteDocumentWords_withoutTheTokenDeletesNothing() throws Exception {
        assertRefusedWithoutToken(AdminSuggestAction::deleteDocumentWords);
    }

    @Test
    public void test_deleteDocumentWords_withAnInvalidTokenDeletesNothing() throws Exception {
        assertRefusedWithInvalidToken(AdminSuggestAction::deleteDocumentWords);
    }

    @Test
    public void test_deleteQueryWords_withTheTokenDeletes() throws Exception {
        final List<String> deleted = new ArrayList<>();
        final AdminSuggestAction action = createAction(deleted);
        mockTokenRequested(action.getClass());

        action.deleteQueryWords();

        assertTokenVerified();
        assertEquals(List.of("query"), deleted);
    }

    @Test
    public void test_deleteQueryWords_withoutTheTokenDeletesNothing() throws Exception {
        assertRefusedWithoutToken(AdminSuggestAction::deleteQueryWords);
    }

    @Test
    public void test_deleteQueryWords_withAnInvalidTokenDeletesNothing() throws Exception {
        assertRefusedWithInvalidToken(AdminSuggestAction::deleteQueryWords);
    }

    /** Every change of the admin screens goes through verifyToken(), which refuses it during a rebuild. */
    @Test
    public void test_deleteAllWords_whileTheSettingsAreReadOnlyDeletesNothing() throws Exception {
        final List<String> deleted = new ArrayList<>();
        final AdminSuggestAction action = createAction(deleted);
        ComponentUtil.register(new MaintenanceHelper() {
            @Override
            public boolean isReadOnly() {
                return true;
            }
        }, MaintenanceHelper.class.getCanonicalName());
        mockTokenRequested(action.getClass());

        assertValidationError(() -> action.deleteAllWords())
                .handle(data -> data.requiredMessageOf("_global", "errors.read_only_during_rebuild"));

        assertTrue(deleted.isEmpty());
    }

    private void assertRefusedWithoutToken(final Function<AdminSuggestAction, HtmlResponse> call) throws Exception {
        final List<String> deleted = new ArrayList<>();
        final AdminSuggestAction action = createAction(deleted);

        assertException(DoubleSubmittedRequestException.class, () -> call.apply(action));

        assertTrue(deleted.isEmpty());
    }

    private void assertRefusedWithInvalidToken(final Function<AdminSuggestAction, HtmlResponse> call) throws Exception {
        final List<String> deleted = new ArrayList<>();
        final AdminSuggestAction action = createAction(deleted);
        mockTokenRequested(action.getClass());
        getMockRequest().setParameter(LastaWebKey.TRANSACTION_TOKEN_KEY, "invalid-token");

        assertException(DoubleSubmittedRequestException.class, () -> call.apply(action));

        assertTrue(deleted.isEmpty());
    }

    private AdminSuggestAction createAction(final List<String> deleted) throws Exception {
        suppressBindingOf(FessLoginAssist.class);
        final AdminSuggestAction action = new AdminSuggestAction();
        inject(action);
        action.suggestHelper = new SuggestHelper() {
            @Override
            public boolean deleteAllWords() {
                deleted.add("all");
                return true;
            }

            @Override
            public boolean deleteDocumentWords() {
                deleted.add("document");
                return true;
            }

            @Override
            public boolean deleteQueryWords() {
                deleted.add("query");
                return true;
            }
        };
        final java.lang.reflect.Field sysField = org.codelibs.fess.app.web.base.FessBaseAction.class.getDeclaredField("systemHelper");
        sysField.setAccessible(true);
        if (sysField.get(action) == null) {
            sysField.set(action, new SystemHelper());
        }
        return action;
    }
}
