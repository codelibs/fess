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
package org.codelibs.fess.app.web.admin.storage;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.codelibs.fess.exception.StorageException;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.token.exception.DoubleSubmittedRequestException;

public class AdminStorageActionTest extends UnitFessTestCase {

    /**
     * gcs is served by fess-storage-gcs, so on an installation without that plugin no client is
     * registered for it. That is the configuration the storage screen used to render as an empty
     * list.
     */
    private void useAStorageTypeNoPluginServes() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getStorageType() {
                return "gcs";
            }
        });
    }

    @Test
    public void test_getFileItems_handsTheFailureToTheCaller() {
        useAStorageTypeNoPluginServes();

        final List<Exception> failures = new ArrayList<>();
        final List<Map<String, Object>> items = AdminStorageAction.getFileItems("", failures::add);

        // still an empty list rather than an exception: what changed is that the caller is told why
        assertTrue(items.isEmpty());
        assertEquals(1, failures.size());
        final Exception e = failures.get(0);
        assertTrue(e instanceof StorageException, "unexpected failure: " + e);
        // the message the storage screen shows names the component and the plugin to install
        assertTrue(e.getMessage().contains("gcsStorageClient"), e.getMessage());
        assertTrue(e.getMessage().contains("fess-storage-gcs"), e.getMessage());
    }

    @Test
    public void test_getFileItems_withoutAHandlerStillDiscardsTheFailure() {
        useAStorageTypeNoPluginServes();

        // the form ApiAdminStorageAction uses: unchanged, an empty list and no exception
        assertTrue(AdminStorageAction.getFileItems("").isEmpty());
    }

    private AdminStorageAction storageAction() throws Exception {
        suppressBindingOf(org.codelibs.fess.app.web.base.login.FessLoginAssist.class);
        final AdminStorageAction action = new AdminStorageAction();
        inject(action);
        final java.lang.reflect.Field field = org.codelibs.fess.app.web.base.FessBaseAction.class.getDeclaredField("systemHelper");
        field.setAccessible(true);
        if (field.get(action) == null) {
            field.set(action, new SystemHelper());
        }
        return action;
    }

    /** The ID of an object, as the storage list links to it. */
    private String objectId() {
        return AdminStorageAction.encodeId("dir/report.txt");
    }

    private TagForm tagForm() {
        final TagForm form = new TagForm();
        form.path = "dir";
        form.name = "report.txt";
        return form;
    }

    @Test
    public void test_delete_withoutTheTokenIsRefused() throws Exception {
        useAStorageTypeNoPluginServes();
        final AdminStorageAction action = storageAction();

        // reaching the storage would end in a validation error instead, as no plugin serves it
        assertException(DoubleSubmittedRequestException.class, () -> action.delete(objectId()));
    }

    @Test
    public void test_updateTags_withoutTheTokenIsRefused() throws Exception {
        useAStorageTypeNoPluginServes();
        final AdminStorageAction action = storageAction();

        assertException(DoubleSubmittedRequestException.class, () -> action.updateTags(tagForm()));
    }

    /** The list shown after a failed deletion has delete buttons of its own, so it needs a new token. */
    @Test
    public void test_delete_aFailureShowsTheListWithAFreshToken() throws Exception {
        useAStorageTypeNoPluginServes();
        final AdminStorageAction action = storageAction();
        mockTokenRequested(action.getClass());

        assertValidationError(() -> action.delete(objectId())).handle(data -> {
            data.requiredMessageOf("_global", "{errors.failed_to_delete_file}");
            final HtmlResponse response = (HtmlResponse) data.hookError();
            // the directory the file was in, as the forms of the list send it back
            assertEquals("dir", validateHtmlData(response).required("path", String.class));
        });

        assertTokenVerified();
        assertTokenSaved(action.getClass());
    }

    @Test
    public void test_index_savesTheTokenOfItsForms() throws Exception {
        useAStorageTypeNoPluginServes();
        final AdminStorageAction action = storageAction();

        action.index();

        assertTokenSaved(action.getClass());
    }

    @Test
    public void test_editTags_savesTheTokenOfItsForm() throws Exception {
        useAStorageTypeNoPluginServes();
        final AdminStorageAction action = storageAction();

        action.editTags(tagForm());

        assertTokenSaved(action.getClass());
    }
}
