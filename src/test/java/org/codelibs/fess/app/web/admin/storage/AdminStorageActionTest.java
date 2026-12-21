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

import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.apache.logging.log4j.Level;
import org.codelibs.fess.exception.StorageException;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.storage.StorageClient;
import org.codelibs.fess.storage.StorageItem;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.lastaflute.core.message.UserMessage;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.ruts.multipart.MultipartFormFile;
import org.lastaflute.web.servlet.session.SessionManager;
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

            @Override
            public Integer getStorageMaxItemsInPageAsInteger() {
                return 100;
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

    /**
     * Registers a client for the gcs type of {@link #useAStorageTypeNoPluginServes()} that lists nothing and only knows the tags
     * of an object.
     */
    private void useAStorageHolding(final Supplier<Map<String, String>> tags) {
        ComponentUtil.register(new StorageClient() {
            @Override
            public void init() {
            }

            @Override
            public void uploadObject(final String objectName, final InputStream inputStream, final long size, final String contentType) {
                throw new UnsupportedOperationException();
            }

            @Override
            public void downloadObject(final String objectName, final OutputStream outputStream) {
                throw new UnsupportedOperationException();
            }

            @Override
            public void deleteObject(final String objectName) {
                throw new UnsupportedOperationException();
            }

            @Override
            public List<StorageItem> listObjects(final String prefix, final int maxItems) {
                return List.of();
            }

            @Override
            public Map<String, String> getObjectTags(final String objectName) {
                return tags.get();
            }

            @Override
            public void setObjectTags(final String objectName, final Map<String, String> newTags) {
                throw new UnsupportedOperationException();
            }

            @Override
            public void ensureBucketExists() {
            }

            @Override
            public boolean isAvailable() {
                return true;
            }

            @Override
            public void close() {
            }
        }, "gcsStorageClient");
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
        useAStorageHolding(() -> Map.of("env", "test"));
        final AdminStorageAction action = storageAction();

        final HtmlResponse response = action.editTags(tagForm());

        assertEquals("env", validateHtmlData(response).required("savedTags", Map.class).get("name1"));
        assertTokenSaved(action.getClass());
    }

    /** The edit form is filled with the current tags, so a form without them would overwrite them with nothing. */
    @Test
    public void test_editTags_unreadableTagsShowTheList() throws Exception {
        useAStorageTypeNoPluginServes();
        final AdminStorageAction action = storageAction();

        final HtmlResponse response = action.editTags(tagForm());

        validateHtmlData(response).required("fileItems", List.class);
        assertEquals("dir", validateHtmlData(response).required("path", String.class));
        assertTokenSaved(action.getClass());
    }

    /** The listing may work while the tags can not be read, as with a storage that denies reading tags. */
    @Test
    public void test_editTags_unreadableTagsAreReported() throws Exception {
        useAStorageTypeNoPluginServes();
        useAStorageHolding(() -> {
            throw new StorageException("Tagging is denied.");
        });
        final AdminStorageAction action = storageAction();

        validateHtmlData(action.editTags(tagForm())).required("fileItems", List.class);

        final UserMessage message =
                ComponentUtil.getComponent(SessionManager.class).errors().get().get().silentAccessByIteratorOf("_global").next();
        assertEquals("errors.storage_access_error", message.getMessageKey());
        assertTrue(String.valueOf(message.getValues()[0]).contains("dir/report.txt"));
        assertTrue(String.valueOf(message.getValues()[0]).contains("Tagging is denied."));
    }

    /** A client wraps the answer of its SDK, and getObjectTags wraps the client's exception again: the answer is the innermost cause. */
    @Test
    public void test_editTags_theReasonIsWhatTheStorageAnswered() throws Exception {
        useAStorageTypeNoPluginServes();
        useAStorageHolding(() -> {
            throw new StorageException("Failed to get tags from dir/report.txt",
                    new IllegalArgumentException("Access Denied (Status Code: 403)"));
        });
        final AdminStorageAction action = storageAction();

        validateHtmlData(action.editTags(tagForm())).required("fileItems", List.class);

        final UserMessage message =
                ComponentUtil.getComponent(SessionManager.class).errors().get().get().silentAccessByIteratorOf("_global").next();
        assertEquals("Failed to get tags from dir/report.txt: Access Denied (Status Code: 403)", message.getValues()[0]);
    }

    @Test
    public void test_editTags_aCauseWithoutAMessageIsNamedByItsClass() throws Exception {
        useAStorageTypeNoPluginServes();
        useAStorageHolding(() -> {
            throw new IllegalStateException();
        });
        final AdminStorageAction action = storageAction();

        validateHtmlData(action.editTags(tagForm())).required("fileItems", List.class);

        final UserMessage message =
                ComponentUtil.getComponent(SessionManager.class).errors().get().get().silentAccessByIteratorOf("_global").next();
        assertEquals("Failed to get tags from dir/report.txt: IllegalStateException", message.getValues()[0]);
    }

    @Test
    public void test_updateTags_aFailureShowsTheListWhenTagsAreUnreadable() throws Exception {
        useAStorageTypeNoPluginServes();
        final AdminStorageAction action = storageAction();
        mockTokenRequested(action.getClass());

        assertValidationError(() -> action.updateTags(tagForm())).handle(data -> {
            data.requiredMessageOf("_global", "{errors.storage_tags_update_failure}");
            final HtmlResponse response = (HtmlResponse) data.hookError();
            validateHtmlData(response).required("fileItems", List.class);
        });
    }

    /**
     * Registers a client for the gcs type of {@link #useAStorageTypeNoPluginServes()} that only records which of its methods
     * were asked about an object.
     */
    private List<String> useARecordingStorage() {
        final List<String> calls = new ArrayList<>();
        ComponentUtil.register(Proxy.newProxyInstance(StorageClient.class.getClassLoader(), new Class<?>[] { StorageClient.class },
                (proxy, method, args) -> {
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    if ("equals".equals(method.getName())) {
                        return proxy == args[0];
                    }
                    if (args != null) {
                        calls.add(method.getName());
                    }
                    if ("listObjects".equals(method.getName())) {
                        return List.of();
                    }
                    return "getObjectTags".equals(method.getName()) ? Map.of() : null;
                }), "gcsStorageClient");
        return calls;
    }

    private MultipartFormFile emptyFile() {
        return (MultipartFormFile) Proxy.newProxyInstance(MultipartFormFile.class.getClassLoader(),
                new Class<?>[] { MultipartFormFile.class }, (proxy, method, args) -> {
                    if ("getInputStream".equals(method.getName())) {
                        return InputStream.nullInputStream();
                    }
                    return "getFileSize".equals(method.getName()) ? 0 : null;
                });
    }

    @Test
    public void test_storageOperations_aNameWithAControlCharacterIsRefused() {
        useAStorageTypeNoPluginServes();
        final List<String> calls = useARecordingStorage();
        final String message = "The object name has a control character: dir/a?b";

        for (final char c : new char[] { '\n', '\r', '\t', 0, 0x7f, 0x85, 0x2028, 0x2029 }) {
            final String objectName = "dir/a" + c + "b";
            assertException(StorageException.class, () -> AdminStorageAction.uploadObject(objectName, emptyFile()))
                    .handle(e -> assertEquals(message, e.getMessage()));
            assertException(StorageException.class, () -> AdminStorageAction.downloadObject(objectName, null))
                    .handle(e -> assertEquals(message, e.getMessage()));
            assertException(StorageException.class, () -> AdminStorageAction.deleteObject(objectName))
                    .handle(e -> assertEquals(message, e.getMessage()));
            assertException(StorageException.class, () -> AdminStorageAction.getObjectTags(objectName))
                    .handle(e -> assertEquals(message, e.getMessage()));
            assertException(StorageException.class, () -> AdminStorageAction.updateObjectTags(objectName, Map.of()))
                    .handle(e -> assertEquals(message, e.getMessage()));
        }

        assertTrue(calls.isEmpty(), calls.toString());
    }

    @Test
    public void test_getFileItems_aPrefixWithAControlCharacterIsRefused() {
        useAStorageTypeNoPluginServes();
        final List<String> calls = useARecordingStorage();
        final List<Exception> failures = new ArrayList<>();

        assertTrue(AdminStorageAction.getFileItems("dir\nb", failures::add).isEmpty());

        assertEquals(1, failures.size());
        assertEquals("The object name has a control character: dir?b", failures.get(0).getMessage());
        assertTrue(calls.isEmpty(), calls.toString());
    }

    @Test
    public void test_storageOperations_anOrdinaryNameReachesTheStorage() {
        useAStorageTypeNoPluginServes();
        final List<String> calls = useARecordingStorage();
        // a C1 character, as a misread Windows-1252 name carries, breaks no line
        final String objectName = "dir/報告 書 (1)" + (char) 0x92 + ".txt";

        AdminStorageAction.uploadObject(objectName, emptyFile());
        AdminStorageAction.deleteObject(objectName);
        AdminStorageAction.getObjectTags(objectName);
        AdminStorageAction.updateObjectTags(objectName, Map.of());
        AdminStorageAction.getFileItems(null);

        assertEquals(List.of("uploadObject", "deleteObject", "getObjectTags", "setObjectTags", "listObjects"), calls);
    }

    /** The DEBUG line is for investigating, so it keeps the whole tags and only stays on one line. */
    @Test
    public void test_updateObjectTags_theDebugLineStaysOneLine() {
        useAStorageTypeNoPluginServes();
        useARecordingStorage();
        final String rest = "x".repeat(200);
        final LogCapturingAppender appender = LogCapturingAppender.attach(AdminStorageAction.class);
        try {
            AdminStorageAction.updateObjectTags("dir/report.txt", Map.of("name1", "env", "value1", "a\nb" + (char) 0x2028 + rest));

            final List<String> messages =
                    appender.eventsOnThisThreadAt(Level.DEBUG).stream().map(e -> e.getMessage().getFormattedMessage()).toList();
            assertEquals(1, messages.size());
            final String message = messages.get(0);
            assertTrue(message.contains("value1=a?b?" + rest), message);
            assertTrue(message.contains("env=a?b?" + rest), message);
            assertEquals(-1, message.indexOf('\n'));
            assertEquals(-1, message.indexOf(0x2028));
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_createPathItems_aPathAsLongAsAnObjectNameCanBe() {
        final String path = "a/".repeat(511) + "bb";

        final List<Map<String, String>> items = AdminStorageAction.createPathItems(path);

        assertEquals(1024, path.length());
        assertEquals(512, items.size());
        assertEquals(AdminStorageAction.encodeId(path), items.get(511).get("id"));
    }

    @Test
    public void test_createPathItems_aLongerPathHasNoBreadcrumb() {
        assertTrue(AdminStorageAction.createPathItems("a/".repeat(511) + "bbb").isEmpty());
    }
}
