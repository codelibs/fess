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
package org.codelibs.fess.app.web.admin.backup;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.io.Serializable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import java.util.stream.Collectors;
import java.nio.charset.StandardCharsets;
import org.codelibs.fess.helper.CurlHelper;
import org.codelibs.curl.io.ContentCache;
import org.codelibs.curl.CurlResponse;
import org.codelibs.curl.CurlRequest;
import org.codelibs.curl.Curl;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.Layout;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.codelibs.core.io.ResourceUtil;
import org.codelibs.core.misc.DynamicProperties;
import org.codelibs.fess.app.web.base.FessBaseAction;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.entity.FessUser;
import org.codelibs.fess.helper.ActivityHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.client.SearchEngineClientException;
import org.codelibs.fess.opensearch.log.exbhv.SearchLogBhv;
import org.codelibs.fess.opensearch.log.exentity.SearchLog;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.BooleanFunction;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.ParameterUtil;
import org.dbflute.optional.OptionalThing;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.lastaflute.web.response.ActionResponse;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.response.StreamResponse;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fesen.opensearch.action.search.SearchResponse;
import org.codelibs.fesen.opensearch.search.SearchHit;

public class AdminBackupActionTest extends UnitFessTestCase {

    /**
     * Closing a single member of the alias, which reindexing and rolling restarts both do, makes
     * the point in time fail. That failure used to happen inside the stream callback, once the
     * framework had already committed 200 and the Content-Disposition header, so the browser saved
     * a named attachment of 0 bytes where the same request had served 93,858 bytes a moment
     * earlier, and fess.log gained no line at all. The download must instead fail while the
     * response can still say so.
     */
    @Test
    public void test_download_failsBeforeTheResponseIsCommitted() throws Exception {
        registerFailingClient("[fess_config] Failed to open a point in time.");

        final SearchEngineClientException e =
                Assertions.assertThrows(SearchEngineClientException.class, () -> newAction().download("fess_config.bulk"));
        assertTrue(e.getMessage().contains("fess_config"), "the failure must name the index: " + e.getMessage());
    }

    /** The log exports are streamed too, so an unreadable index has to fail before that as well. */
    @Test
    public void test_download_failsBeforeALogExportIsCommitted() throws Exception {
        registerFailingClient("[fess_log.search_log] Failed to open a point in time.");

        Assertions.assertThrows(SearchEngineClientException.class, () -> newAction().download("search_log.ndjson"));
    }

    /**
     * Whatever else happens, the failure has to be diagnosable: the log must carry the index that
     * could not be read and the cause underneath it.
     */
    @Test
    public void test_download_logsTheIndexAndTheCause() throws Exception {
        registerFailingClient("[fess_config] Failed to open a point in time.");
        final CapturingAppender appender = new CapturingAppender();
        final org.apache.logging.log4j.core.Logger logger =
                (org.apache.logging.log4j.core.Logger) LogManager.getLogger(AdminBackupAction.class);
        appender.start();
        logger.addAppender(appender);
        try {
            Assertions.assertThrows(SearchEngineClientException.class, () -> newAction().download("fess_config.bulk"));
        } finally {
            logger.removeAppender(appender);
            appender.stop();
        }

        final List<LogEvent> warnings = appender.warnings();
        assertEquals(1, warnings.size(), "exactly one warning must be reported: " + warnings);
        final LogEvent event = warnings.get(0);
        Assertions.assertEquals(org.apache.logging.log4j.Level.WARN, event.getLevel(),
                "a backup that cannot be read does not stop the system, so it is a warning, not an error");
        assertTrue(event.getMessage().getFormattedMessage().contains("fess_config"),
                "the log line must name the index: " + event.getMessage().getFormattedMessage());
        assertNotNull(event.getThrown(), "the log line must carry the cause");
        assertEquals(SearchEngineClientException.class, event.getThrown().getClass());
    }

    /**
     * Restoring a 15.8 backup onto a 15.9 install must not put the 15.8 copy of a bundled job
     * (updatedTime 0, Groovy) over the 15.9 one, but must still bring back what was changed or
     * created after the install, and documents that carry no updatedTime.
     */
    @Test
    public void test_writeNewerThanStored_importsOnlyWhatIsNewer() throws Exception {
        final Path dir = Files.createTempDirectory("restore_test");
        try {
            final Path src = dir.resolve("src.bulk");
            Files.writeString(src, String.join("\n", "{\"index\":{\"_index\":\".fess_config.scheduled_job\",\"_id\":\"bundled\"}}",
                    "{\"name\":\"b\",\"updatedTime\":0}", "{\"index\":{\"_index\":\"fess_config.scheduled_job\",\"_id\":\"edited\"}}",
                    "{\"name\":\"e\",\"updatedTime\":200}", "{\"index\":{\"_index\":\"fess_config.scheduled_job\",\"_id\":\"older\"}}",
                    "{\"name\":\"o\",\"updatedTime\":100}", "{\"index\":{\"_index\":\"fess_config.scheduled_job\",\"_id\":\"new\"}}",
                    "{\"name\":\"n\",\"updatedTime\":50}", "{\"index\":{\"_index\":\"fess_config.label_type\",\"_id\":\"nostamp\"}}",
                    "{\"name\":\"l\"}", ""));
            final Path dst = dir.resolve("dst.bulk");
            final AdminBackupAction action = new AdminBackupAction() {
                @Override
                protected Long getStoredUpdatedTime(final String index, final String id) {
                    switch (id) {
                    case "bundled":
                        return 0L;
                    case "edited":
                        return 100L;
                    case "older":
                        return 300L;
                    default:
                        return null;
                    }
                }
            };
            final AtomicBoolean resetJobs = new AtomicBoolean(false);

            final int count = action.writeNewerThanStored(new ObjectMapper(), src.toFile(), dst.toFile(), resetJobs, "src.bulk");

            final String out = Files.readString(dst);
            assertEquals(3, count);
            assertFalse(out.contains("\"bundled\""), out);
            assertFalse(out.contains("\"older\""), out);
            assertTrue(out.contains("\"edited\""), out);
            assertTrue(out.contains("\"new\""), out);
            assertTrue(out.contains("\"nostamp\""), out);
            assertTrue(resetJobs.get());
        } finally {
            deleteRecursively(dir);
        }
    }

    /**
     * When every scheduled job in the backup is skipped, the jobs are not reset.
     */
    @Test
    public void test_writeNewerThanStored_doesNotResetJobsWhenAllSkipped() throws Exception {
        final Path dir = Files.createTempDirectory("restore_test");
        try {
            final Path src = dir.resolve("src.bulk");
            Files.writeString(src, "{\"index\":{\"_index\":\"fess_config.scheduled_job\",\"_id\":\"bundled\"}}\n"
                    + "{\"name\":\"b\",\"updatedTime\":0}\n");
            final Path dst = dir.resolve("dst.bulk");
            final AdminBackupAction action = new AdminBackupAction() {
                @Override
                protected Long getStoredUpdatedTime(final String index, final String id) {
                    return 0L;
                }
            };
            final AtomicBoolean resetJobs = new AtomicBoolean(false);

            assertEquals(0, action.writeNewerThanStored(new ObjectMapper(), src.toFile(), dst.toFile(), resetJobs, "src.bulk"));
            assertEquals("", Files.readString(dst));
            assertFalse(resetJobs.get());
        } finally {
            deleteRecursively(dir);
        }
    }

    // ===================================================================================
    //                                                                              Import
    //                                                                              ======

    /** The engine answers 200 to a _bulk request even if documents failed, so the items are read. */
    @Test
    public void test_importBulk_reportsFailedDocuments() throws Exception {
        final String warnings = importBulk(200,
                "{\"errors\":true,\"items\":[{\"index\":{\"_id\":\"a\",\"status\":201}},"
                        + "{\"index\":{\"_index\":\"fess_user.user\",\"_id\":\"b\",\"status\":400,\"error\":"
                        + "{\"type\":\"mapper_parsing_exception\",\"reason\":\"Preview of field's value: 'secret-hash'\"}}}]}",
                "{\"index\":{\"_index\":\"fess_config.label_type\",\"_id\":\"a\"}}\n{\"name\":\"a\"}\n", true);

        assertTrue(warnings.contains("failed=1, _index=fess_user.user, _id=b, type=mapper_parsing_exception"), warnings);
        assertFalse(warnings.contains("secret-hash"), warnings);
    }

    /** A file that is not a bulk file has no document to count, and is still posted and reported. */
    @Test
    public void test_importBulk_reportsARejectedFile() throws Exception {
        final String warnings =
                importBulk(400, "{\"error\":{\"type\":\"illegal_argument_exception\",\"reason\":\"[secret-hash]\"},\"status\":400}",
                        "this is not a bulk file\n", false);

        assertTrue(warnings.contains("status=400"), warnings);
        assertTrue(warnings.contains("type=illegal_argument_exception"), warnings);
        assertFalse(warnings.contains("secret-hash"), warnings);
    }

    @Test
    public void test_importBulk_withoutFailuresHasNoWarning() throws Exception {
        assertEquals("", importBulk(200, "{\"errors\":false,\"items\":[]}",
                "{\"index\":{\"_index\":\"fess_config.label_type\",\"_id\":\"a\"}}\n{\"name\":\"a\"}\n", true));
    }

    /** A file that ends with an action line has lost that document, which the result does not show. */
    @Test
    public void test_importBulk_warnsOfALastActionWithoutDocument() throws Exception {
        final String action = "{\"index\":{\"_index\":\"fess_config.label_type\",\"_id\":\"b\"}}\n";

        final String warnings = importBulk(200, "{\"errors\":false,\"items\":[]}",
                "{\"index\":{\"_index\":\"fess_config.label_type\",\"_id\":\"a\"}}\n{\"name\":\"a\"}\n" + action, true);
        assertTrue(warnings.endsWith("fileName=fess_config.bulk, index=fess_config.label_type, id=b"), warnings);

        // nothing is posted when that is all the file has
        final String skipped = importBulk(200, "{\"errors\":false,\"items\":[]}", action, false);
        assertTrue(skipped.endsWith("index=fess_config.label_type, id=b"), skipped);

        // a delete action has no document line
        assertEquals("", importBulk(200, "{\"errors\":false,\"items\":[]}",
                "{\"delete\":{\"_index\":\"fess_config.label_type\",\"_id\":\"c\"}}\n", true));
    }

    private String importBulk(final int status, final String answer, final String content, final boolean reloaded) throws Exception {
        final AtomicBoolean reload = new AtomicBoolean(false);
        ComponentUtil.register(new CurlHelper() {
            @Override
            public CurlRequest post(final String path) {
                return new CurlRequest(Curl.Method.POST, "http://localhost:9200") {
                    @Override
                    public CurlResponse execute() {
                        final CurlResponse response = new CurlResponse();
                        response.setHttpStatusCode(status);
                        response.setEncoding("UTF-8");
                        response.setContentCache(new ContentCache(answer.getBytes(StandardCharsets.UTF_8)));
                        return response;
                    }
                };
            }
        }, "curlHelper");
        final AdminBackupAction action = newAction();
        final SystemHelper systemHelper = new SystemHelper() {
            @Override
            public void reloadConfiguration(final boolean resetJobs) {
                reload.set(true);
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        setField(action, "systemHelper", systemHelper);
        final File uploaded = File.createTempFile("fess_restore_", ".tmp");
        Files.writeString(uploaded.toPath(), content);
        final Method method = AdminBackupAction.class.getDeclaredMethod("importBulk", String.class, File.class);
        method.setAccessible(true);
        final CapturingAppender appender = new CapturingAppender();
        final org.apache.logging.log4j.core.Logger logger =
                (org.apache.logging.log4j.core.Logger) LogManager.getLogger(AdminBackupAction.class);
        appender.start();
        logger.addAppender(appender);
        try {
            method.invoke(action, "fess_config.bulk", uploaded);
        } finally {
            logger.removeAppender(appender);
            appender.stop();
            uploaded.delete();
        }
        assertEquals(reloaded, reload.get());
        return appender.warnings().stream().map(event -> event.getMessage().getFormattedMessage()).collect(Collectors.joining("\n"));
    }

    // ===================================================================================
    //                                                                           Passwords
    //                                                                           =========

    private static Map<String, Object> toMap(final String json) throws Exception {
        return new ObjectMapper().readValue(json, new TypeReference<Map<String, Object>>() {
        });
    }

    /**
     * A password that is still stored in plain text, because it was saved before the passwords were
     * encrypted, is not written to the backup file as it is.
     */
    @Test
    public void test_isSessionIndex() throws Exception {
        assertTrue(AdminBackupAction.isSessionIndex("fess_config.session"));
        assertTrue(AdminBackupAction.isSessionIndex("fess_config.session.backup.20261110000000"));
        assertTrue(AdminBackupAction.isSessionIndex("myconfig.session"));
        assertFalse(AdminBackupAction.isSessionIndex("fess_config.web_config"));
        assertFalse(AdminBackupAction.isSessionIndex("fess_config.coordinator"));
        assertFalse(AdminBackupAction.isSessionIndex("session"));
        assertFalse(AdminBackupAction.isSessionIndex(null));
    }

    /** The export reads an alias of the configuration indices, so the session index is defined with none. */
    @Test
    public void test_sessionIndex_joinsNoAlias() throws Exception {
        assertNotNull(ResourceUtil.getResourceNoException("fess_indices/fess_config.session.json"));
        assertNull(ResourceUtil.getResourceNoException("fess_indices/fess_config.session/alias/fess_config.json"));
    }

    @Test
    public void test_isSessionIndex_configIndexNameWithDots() throws Exception {
        for (final String prefix : new String[] { "my.fess_config", ".fess_config" }) {
            ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
                private static final long serialVersionUID = 1L;

                @Override
                public String getIndexConfigIndex() {
                    return prefix;
                }
            });
            assertTrue(AdminBackupAction.isSessionIndex(prefix + ".session"), prefix);
            assertTrue(AdminBackupAction.isSessionIndex(prefix + ".session.backup.20261110000000"), prefix);
            assertFalse(AdminBackupAction.isSessionIndex(prefix + ".web_config"), prefix);
            assertFalse(AdminBackupAction.isSessionIndex(prefix + ".sessions"), prefix);
        }
    }

    @Test
    public void test_encryptPassword_encryptsLegacyPlainText() throws Exception {
        for (final String index : new String[] { "fess_config.web_authentication", "fess_config.file_authentication",
                "myprefix.web_authentication" }) {
            final String source = "{\"password\":\"s3cr\\\"et p\\u00e4ss\",\"username\":\"u\",\"port\":8080,\"updatedTime\":1}";

            final String exported = AdminBackupAction.encryptPassword(index, source);

            assertFalse(exported, exported.contains("s3cr"));
            final Map<String, Object> doc = toMap(exported);
            final String password = (String) doc.get("password");
            assertTrue(password, password.startsWith("{cipher}"));
            assertEquals("s3cr\"et p\u00e4ss", ParameterUtil.decryptCredential(password, null, "password"));
            assertEquals("u", doc.get("username"));
            assertEquals(8080, doc.get("port"));
            assertEquals(1, doc.get("updatedTime"));
        }
    }

    /**
     * A stored password is exported as stored: it is not encrypted twice, and neither an empty or
     * missing one, nor a document of another index, is touched.
     */
    @Test
    public void test_encryptPassword_leavesOtherValuesAlone() throws Exception {
        final String stored = "{\"password\":\"" + ParameterUtil.encryptCredential("abc") + "\"}";
        assertSame(stored, AdminBackupAction.encryptPassword("fess_config.web_authentication", stored));

        for (final String source : new String[] { "{\"password\":\"\"}", "{\"password\":null}", "{\"username\":\"u\"}" }) {
            assertSame(source, AdminBackupAction.encryptPassword("fess_config.web_authentication", source));
        }
        final String other = "{\"password\":\"abc\"}";
        assertSame(other, AdminBackupAction.encryptPassword("fess_user.user", other));
        assertSame(other, AdminBackupAction.encryptPassword("fess_config.web_config", other));
        // the token of an access token is looked up as stored, so it is not encrypted
        final String token = "{\"token\":\"abc\"}";
        assertSame(token, AdminBackupAction.encryptPassword("fess_config.access_token", token));
    }

    /**
     * The restore stores the text of the file as it is: an encrypted password stays encrypted, and a
     * plain text one from an older file stays as it is.
     */
    @Test
    public void test_writeNewerThanStored_carriesPasswordsAsTheyAre() throws Exception {
        final Path dir = Files.createTempDirectory("restore_test");
        try {
            final String encrypted = ParameterUtil.encryptCredential("s3cret");
            final Path src = dir.resolve("src.bulk");
            Files.writeString(src,
                    "{\"index\":{\"_index\":\"fess_config.web_authentication\",\"_id\":\"a\"}}\n{\"username\":\"u\",\"password\":\""
                            + encrypted + "\",\"updatedTime\":10}\n"
                            + "{\"index\":{\"_index\":\"fess_config.web_authentication\",\"_id\":\"b\"}}\n"
                            + "{\"username\":\"v\",\"password\":\"legacy\",\"updatedTime\":10}\n");
            final Path dst = dir.resolve("dst.bulk");
            final AdminBackupAction action = new AdminBackupAction() {
                @Override
                protected Long getStoredUpdatedTime(final String index, final String id) {
                    return null;
                }
            };

            assertEquals(2, action.writeNewerThanStored(new ObjectMapper(), src.toFile(), dst.toFile(), new AtomicBoolean(), "src.bulk"));

            final String out = Files.readString(dst);
            assertTrue(out, out.contains("\"password\":\"" + encrypted + "\""));
            assertTrue(out, out.contains("\"password\":\"legacy\""));
            assertFalse(out, out.contains("s3cret"));
        } finally {
            deleteRecursively(dir);
        }
    }

    /**
     * system.properties holds the client secrets and keys of the SSO and storage settings in plain
     * text, the configuration bulk files hold the access tokens and the user bulk file the password
     * hashes, so a user with only the view role gets none of them: the request is recorded as denied
     * and sent to the root, as for a screen the user may not see.
     */
    @Test
    public void test_download_refusesTheItemsWithCredentialsToTheViewRole() throws Exception {
        for (final String id : new String[] { "system.properties", "fess_config.bulk", "fess_basic_config.bulk", "fess_user.bulk" }) {
            final List<String> denied = new ArrayList<>();
            final AdminBackupAction action = newActionOf(denied, "admin-backup-view");

            final ActionResponse response = action.download(id);

            assertTrue(response instanceof HtmlResponse, id + ": " + response);
            assertEquals(id, "/", ((HtmlResponse) response).getRoutingPath());
            assertEquals(id, List.of("viewer"), denied);
        }
    }

    /**
     * The index definitions hold no credential, so the view role still downloads them. The log
     * exports are open to it as well ({@link #test_isViewableItem()}); writing one needs the log
     * behaviors, which this test does not have.
     */
    @Test
    public void test_download_servesTheItemsWithoutCredentialsToTheViewRole() throws Exception {
        for (final String id : new String[] { "fess.json", "doc.json" }) {
            final List<String> denied = new ArrayList<>();
            final AdminBackupAction action = newActionOf(denied, "admin-backup-view");

            final ActionResponse response = action.download(id);

            assertTrue(response instanceof StreamResponse, id + ": " + response);
            assertTrue(denied.isEmpty(), id);
        }
    }

    /** The backup role and the administrator role download system.properties as before. */
    @Test
    public void test_download_servesSystemPropertiesToTheBackupRole() throws Exception {
        for (final String role : new String[] { "admin-backup", "admin" }) {
            final List<String> denied = new ArrayList<>();
            final AdminBackupAction action = newActionOf(denied, role);

            final ActionResponse response = action.download("system.properties");

            assertTrue(response instanceof StreamResponse, role + ": " + response);
            assertTrue(denied.isEmpty(), role);
        }
    }

    /**
     * Only the index definitions and the log exports are open to the view role; an index that an
     * administrator adds to the targets is not.
     */
    @Test
    public void test_isViewableItem() throws Exception {
        for (final String id : new String[] { "fess.json", "doc.json", "chat_log.ndjson", "click_log.ndjson", "favorite_log.ndjson",
                "search_log.ndjson", "user_info.ndjson" }) {
            assertTrue(AdminBackupAction.isViewableItem(id), id);
        }
        for (final String id : new String[] { "system.properties", "fess_config.bulk", "fess_basic_config.bulk", "fess_user.bulk",
                "fess_config", "fess_user", "fess_config.access_token", "other.ndjson", "", null }) {
            assertFalse(AdminBackupAction.isViewableItem(id), String.valueOf(id));
        }
    }

    /** The list offers the view role only what it may download, and the backup role everything. */
    @Test
    public void test_getDownloadableItems() throws Exception {
        final List<String> all = ids(newActionOf(new ArrayList<>(), "admin-backup").getDownloadableItems());
        assertEquals(ids(AdminBackupAction.getBackupItems()), all);
        assertTrue(all.contains("system.properties"), all.toString());

        final List<String> viewable = ids(newActionOf(new ArrayList<>(), "admin-backup-view").getDownloadableItems());
        assertEquals(List.of("fess.json", "doc.json", "chat_log.ndjson", "click_log.ndjson", "favorite_log.ndjson", "search_log.ndjson",
                "user_info.ndjson"), viewable);
    }

    // ===================================================================================
    //                                                                            Helpers
    //                                                                            =======

    /** A restored system.properties is written to the file, so that it is still there after a restart. */
    @Test
    public void test_importSystemProperties_writesTheFile() throws Exception {
        final DynamicProperties systemProperties = ComponentUtil.getSystemProperties();
        final Map<String, String> original = new HashMap<>();
        systemProperties.stringPropertyNames().forEach(key -> original.put(key, systemProperties.getProperty(key)));
        final Field field = DynamicProperties.class.getDeclaredField("propertiesFile");
        field.setAccessible(true);
        final File file = (File) field.get(systemProperties);
        final File uploaded = File.createTempFile("fess_restore_", ".tmp");
        try {
            Files.writeString(uploaded.toPath(), "restored.key=restored\n");
            final Method method = AdminBackupAction.class.getDeclaredMethod("importSystemProperties", String.class, File.class);
            method.setAccessible(true);

            method.invoke(newAction(), "system.properties", uploaded);

            final Properties stored = new Properties();
            try (InputStream in = Files.newInputStream(file.toPath())) {
                stored.load(in);
            }
            assertEquals("restored", stored.getProperty("restored.key"));
            assertFalse(uploaded.exists());
        } finally {
            uploaded.delete();
            systemProperties.clear();
            original.forEach(systemProperties::setProperty);
            systemProperties.store();
        }
    }

    private AdminBackupAction newAction() throws Exception {
        final AdminBackupAction action = new AdminBackupAction() {
            @Override
            protected boolean isEditable() {
                return true;
            }
        };
        final Field field = FessBaseAction.class.getDeclaredField("fessConfig");
        field.setAccessible(true);
        field.set(action, ComponentUtil.getFessConfig());
        return action;
    }

    /**
     * Creates an action for a logged-in user named viewer who has the given role, and records the
     * user of each request that is denied.
     */
    private AdminBackupAction newActionOf(final List<String> denied, final String role) throws Exception {
        // FessLoginAssist needs UserBhv, so the user bean is given instead
        suppressBindingOf(FessLoginAssist.class);
        final AdminBackupAction action = new AdminBackupAction() {
            @Override
            protected OptionalThing<FessUserBean> getUserBean() {
                return OptionalThing.of(new FessUserBean(new RoleUser("viewer", role)));
            }
        };
        inject(action);
        setField(action, "activityHelper", new ActivityHelper() {
            @Override
            public void accessDenied(final OptionalThing<FessUserBean> user, final String path) {
                denied.add(user.map(FessUserBean::getUserId).orElse("-"));
            }
        });
        setField(action, "systemHelper", new SystemHelper());
        return action;
    }

    private static void setField(final AdminBackupAction action, final String name, final Object value) throws Exception {
        final Field field = FessBaseAction.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(action, value);
    }

    private static List<String> ids(final List<Map<String, String>> items) {
        return items.stream().map(item -> item.get("id")).toList();
    }

    /**
     * Registers a search engine client that cannot walk anything, the way a closed member index
     * makes the real one behave.
     */
    private void registerFailingClient(final String message) {
        ComponentUtil.register(new SearchEngineClient() {
            @Override
            public <T> long scrollSearch(final String index, final SearchCondition<SearchRequestBuilder> condition,
                    final EntityCreator<T, SearchResponse, SearchHit> creator, final BooleanFunction<T> cursor) {
                throw new SearchEngineClientException(message);
            }
        }, "searchEngineClient");
    }

    /**
     * The mapping files the backup carries are the ones the search engine client creates the index
     * from, which for the plugin-less types are the files under {@code fess_indices/_vanilla}.
     */
    @Test
    public void test_resolveIndexConfigPath_usesTheDirectoryOfTheResourceType() throws Exception {
        final Path classesDir = Files.createTempDirectory("fess_backup_classes");
        try {
            final Path indicesDir = Files.createDirectories(classesDir.resolve("fess_indices"));
            Files.createDirectories(indicesDir.resolve("_vanilla").resolve("fess"));
            Files.writeString(indicesDir.resolve("_vanilla").resolve("fess.json"), "{}");
            Files.writeString(indicesDir.resolve("_vanilla").resolve("fess").resolve("doc.json"), "{}");

            assertEquals(indicesDir.resolve("_vanilla").resolve("fess.json"),
                    AdminBackupAction.resolveIndexConfigPath(classesDir, "vanilla", "fess.json"));
            assertEquals(indicesDir.resolve("_vanilla").resolve("fess").resolve("doc.json"),
                    AdminBackupAction.resolveIndexConfigPath(classesDir, "vanilla", "fess", "doc.json"));
        } finally {
            deleteRecursively(classesDir);
        }
    }

    @Test
    public void test_resolveIndexConfigPath_fallsBackToTheDefaultFiles() throws Exception {
        final Path classesDir = Files.createTempDirectory("fess_backup_classes");
        try {
            final Path indicesDir = Files.createDirectories(classesDir.resolve("fess_indices"));
            // no _default directory, as in the distribution; _vanilla holds only fess.json
            Files.createDirectories(indicesDir.resolve("_vanilla"));
            Files.writeString(indicesDir.resolve("_vanilla").resolve("fess.json"), "{}");

            assertEquals(indicesDir.resolve("fess.json"), AdminBackupAction.resolveIndexConfigPath(classesDir, "default", "fess.json"));
            assertEquals(indicesDir.resolve("fess").resolve("doc.json"),
                    AdminBackupAction.resolveIndexConfigPath(classesDir, "vanilla", "fess", "doc.json"));
            assertEquals(indicesDir.resolve("fess.json"), AdminBackupAction.resolveIndexConfigPath(classesDir, "opensearch", "fess.json"));
        } finally {
            deleteRecursively(classesDir);
        }
    }

    /**
     * The files the backup carries are the ones the index is created from, so they follow the
     * resource type of the search engine type. The classes directory is the source tree here,
     * which holds the shipped index definitions and cannot be stale.
     */
    @Test
    public void test_getFessJsonPathAndGetDocJsonPath_followTheResourceTypeOfTheSearchEngine() {
        final Path classesDir = Paths.get("src/main/resources");
        for (final String type : new String[] { "vanilla", "aws", "cloud" }) {
            useSearchEngineType(type);

            final Path fessJson = AdminBackupAction.getFessJsonPath(classesDir);
            final Path docJson = AdminBackupAction.getDocJsonPath(classesDir);

            assertTrue(type + ": " + fessJson, fessJson.endsWith(Paths.get("fess_indices", "_vanilla", "fess.json")));
            assertTrue(type + ": " + docJson, docJson.endsWith(Paths.get("fess_indices", "_vanilla", "fess", "doc.json")));
            assertTrue(type, Files.exists(fessJson));
            assertTrue(type, Files.exists(docJson));
        }
        for (final String type : new String[] { "default", "opensearch", "" }) {
            useSearchEngineType(type);

            final Path fessJson = AdminBackupAction.getFessJsonPath(classesDir);
            final Path docJson = AdminBackupAction.getDocJsonPath(classesDir);

            assertTrue(type + ": " + fessJson, fessJson.endsWith(Paths.get("fess_indices", "fess.json")));
            assertTrue(type + ": " + docJson, docJson.endsWith(Paths.get("fess_indices", "fess", "doc.json")));
            assertTrue(type, Files.exists(fessJson));
            assertTrue(type, Files.exists(docJson));
        }
    }

    /**
     * The response of a log export is committed before the rows are read, so a cut-off caused by the
     * CPU load leaves the client a 200 with a shortened file. The warning is the only trace of it.
     */
    @Test
    public void test_searchLogExport_warnsWhenCutShortByCpuLoad() throws Exception {
        final String warnings = exportSearchLogs(false);

        assertTrue(warnings.contains("search_log"), "the log line must name the export: " + warnings);
        assertTrue(warnings.contains("after 1 rows"), "the log line must carry the number of rows written: " + warnings);
        assertTrue(warnings.contains("adaptive.load.control"), "the log line must name the setting: " + warnings);
        assertFalse(warnings.contains("secret-query"), "the log line must not carry the exported data: " + warnings);
    }

    @Test
    public void test_searchLogExport_doesNotWarnWhenComplete() throws Exception {
        assertEquals("", exportSearchLogs(true));
    }

    /**
     * Exports three search logs through a Bhv that honors the cursor break, and returns the formatted
     * warnings logged meanwhile.
     */
    private String exportSearchLogs(final boolean loadWithinLimit) throws Exception {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getIndexBackupLogLoadTimeoutAsInteger() {
                return 100;
            }
        });
        ComponentUtil.register(new SystemHelper() {
            @Override
            public boolean calibrateCpuLoad(final long timeoutInMillis) {
                return loadWithinLimit;
            }
        }, "systemHelper");
        ComponentUtil.register(new SearchLogBhv() {
            @Override
            public void selectCursor(final org.dbflute.bhv.readable.CBCall<org.codelibs.fess.opensearch.log.cbean.SearchLogCB> cbLambda,
                    final org.dbflute.bhv.readable.EntityRowHandler<SearchLog> entityLambda) {
                for (int i = 0; i < 3; i++) {
                    final SearchLog log = new SearchLog();
                    log.setSearchWord("secret-query");
                    entityLambda.handle(log);
                    if (entityLambda.isBreakCursor()) {
                        break;
                    }
                }
            }
        }, SearchLogBhv.class.getCanonicalName());

        final CapturingAppender appender = new CapturingAppender();
        final org.apache.logging.log4j.core.Logger logger =
                (org.apache.logging.log4j.core.Logger) LogManager.getLogger(AdminBackupAction.class);
        appender.start();
        logger.addAppender(appender);
        final StringWriter writer = new StringWriter();
        try {
            AdminBackupAction.getSearchLogNdjsonWriteCall().accept(writer);
        } finally {
            logger.removeAppender(appender);
            appender.stop();
        }

        final long lines = writer.toString().lines().count();
        assertEquals(loadWithinLimit ? 3 : 1, lines);
        final StringBuilder buf = new StringBuilder();
        for (final LogEvent event : appender.warnings()) {
            buf.append(event.getMessage().getFormattedMessage());
        }
        return buf.toString();
    }

    private static void useSearchEngineType(final String type) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSearchEngineType() {
                return type;
            }
        });
    }

    private static void deleteRecursively(final Path dir) throws IOException {
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        }
    }

    private static class RoleUser implements FessUser {

        private static final long serialVersionUID = 1L;

        private final String name;

        private final String role;

        RoleUser(final String name, final String role) {
            this.name = name;
            this.role = role;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String[] getRoleNames() {
            return new String[] { role };
        }

        @Override
        public String[] getGroupNames() {
            return new String[0];
        }

        @Override
        public String[] getPermissions() {
            return new String[0];
        }
    }

    private static class CapturingAppender extends AbstractAppender {

        private final List<LogEvent> events = new ArrayList<>();

        CapturingAppender() {
            super("capturing", (Filter) null, (Layout<? extends Serializable>) null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(final LogEvent event) {
            events.add(event.toImmutable());
        }

        List<LogEvent> warnings() {
            final List<LogEvent> list = new ArrayList<>();
            for (final LogEvent event : events) {
                if (event.getLevel().isMoreSpecificThan(org.apache.logging.log4j.Level.WARN)) {
                    list.add(event);
                }
            }
            return list;
        }
    }
}
