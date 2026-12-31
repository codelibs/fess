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
package org.codelibs.fess.helper;

import org.codelibs.fess.exception.FessSystemException;
import org.codelibs.fess.exception.JobProcessingException;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.codelibs.fesen.opensearch.action.admin.cluster.health.ClusterHealthAction;
import org.codelibs.fesen.opensearch.action.admin.cluster.health.ClusterHealthRequestBuilder;
import org.codelibs.fesen.opensearch.action.admin.cluster.health.ClusterHealthResponse;
import org.codelibs.fesen.opensearch.action.admin.indices.delete.DeleteIndexAction;
import org.codelibs.fesen.opensearch.action.admin.indices.delete.DeleteIndexRequest;
import org.codelibs.fesen.opensearch.action.admin.indices.delete.DeleteIndexRequestBuilder;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fesen.opensearch.action.search.SearchResponse;
import org.codelibs.fesen.opensearch.action.support.PlainActionFuture;
import org.codelibs.fesen.opensearch.core.action.ActionListener;
import org.codelibs.fesen.opensearch.core.common.bytes.BytesArray;
import org.codelibs.fesen.opensearch.core.index.Index;
import org.codelibs.fesen.opensearch.core.index.shard.ShardId;
import org.codelibs.fesen.opensearch.search.SearchHit;
import org.codelibs.fesen.opensearch.search.SearchShardTarget;
import org.codelibs.fesen.opensearch.transport.client.AdminClient;
import org.codelibs.fesen.opensearch.transport.client.ClusterAdminClient;
import org.codelibs.fesen.opensearch.transport.client.IndicesAdminClient;
import org.codelibs.fesen.opensearch.transport.client.OpenSearchClient;
import org.codelibs.fess.Constants;
import org.codelibs.fess.app.web.admin.systeminfo.AdminSysteminfoAction;
import org.codelibs.fess.helper.MaintenanceHelper.OperationResult;
import org.codelibs.fess.helper.MaintenanceHelper.OperationStatus;
import org.codelibs.fess.helper.MaintenanceHelper.Outcome;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.script.ScriptEngineFactory;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.BooleanFunction;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class MaintenanceHelperTest extends UnitFessTestCase {

    /**
     * The diagnostic tests write secrets into the shared system properties, so they need their own
     * container to keep those values from leaking into other test classes.
     *
     * @return true to create the container for each test
     */
    @Override
    protected boolean isUseOneTimeContainer() {
        return true;
    }

    // ===================================================================================
    //                                                                          Diagnostic
    //                                                                          ==========

    private static Properties readEntry(final byte[] zip, final String name) throws Exception {
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.getName().equals(name)) {
                    final Properties prop = new Properties();
                    prop.load(zis);
                    return prop;
                }
            }
        }
        throw new AssertionError("no entry: " + name);
    }

    @Test
    public void test_writeFessBasicConfig_readsTheDefaultAlias() throws Exception {
        assertBasicConfigAlias("fess_config", "fess_basic_config");
    }

    /** With another configuration index name, the alias is created as basic_&lt;name&gt;. */
    @Test
    public void test_writeFessBasicConfig_readsTheConfiguredAlias() throws Exception {
        assertBasicConfigAlias("site1_config", "basic_site1_config");
    }

    private void assertBasicConfigAlias(final String configIndex, final String alias) throws Exception {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getIndexConfigIndex() {
                return configIndex;
            }
        });
        final List<String> walked = new ArrayList<>();
        ComponentUtil.register(new SearchEngineClient() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> long scrollSearch(final String index, final SearchCondition<SearchRequestBuilder> condition,
                    final EntityCreator<T, SearchResponse, SearchHit> creator, final BooleanFunction<T> cursor) {
                walked.add(index);
                final SearchHit hit = new SearchHit(0, "w1", null, null);
                hit.shard(new SearchShardTarget("node", new ShardId(new Index(configIndex + ".web_config", "_na_"), 0), null, null));
                hit.sourceRef(new BytesArray("{\"name\":\"site\"}"));
                cursor.apply((T) hit);
                return 1;
            }
        }, "searchEngineClient");

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            new MaintenanceHelper().writeFessBasicConfig(zos, "diag");
        }

        assertEquals(List.of(alias), walked);
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            assertEquals("diag/fess_basic_config.bulk", zis.getNextEntry().getName());
            assertEquals("{\"index\":{\"_index\":\"" + alias + "\",\"_id\":\"w1\"}}\n{\"name\":\"site\"}\n",
                    new String(zis.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @Test
    public void test_writeSystemProperties_masksSecretsAndKeepsKeys() throws Exception {
        ComponentUtil.getSystemProperties().setProperty("storage.secretkey", "s3-secret-value");
        ComponentUtil.getSystemProperties().setProperty("slack.webhook.urls", "https://hooks.example.com/services/T0/B0/token-value");
        ComponentUtil.getSystemProperties().setProperty("storage.bucket", "fess-bucket");

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            new MaintenanceHelper().writeSystemProperties(zos, "diag");
        }

        final Properties prop = readEntry(out.toByteArray(), "diag/system.properties");
        assertEquals("XXXXXXXX", prop.getProperty("storage.secretkey"));
        assertEquals("XXXXXXXX", prop.getProperty("slack.webhook.urls"));
        assertEquals("fess-bucket", prop.getProperty("storage.bucket"));
    }

    @Test
    public void test_writeSystemProperties_masksTheSystemPropertyTextPerLine() throws Exception {
        final String key = "system.properties";
        ComponentUtil.getSystemProperties().setProperty(key, "foo.token=tk1\nfoo.mode=fast");

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            new MaintenanceHelper().writeSystemProperties(zos, "diag");
        } finally {
            ComponentUtil.getSystemProperties().remove(key);
        }

        assertEquals("foo.token=XXXXXXXX\nfoo.mode=fast", readEntry(out.toByteArray(), "diag/system.properties").getProperty(key));
    }

    @Test
    public void test_writeSystemProperties_removesUrlUserInfoFromAnOrdinaryValue() throws Exception {
        final String key = "content_chunker.embedding.opensearch.api.url";
        ComponentUtil.getSystemProperties().setProperty(key, "http://" + "embed-user:embed-pass" + "@search.example.com:9200/path");

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            new MaintenanceHelper().writeSystemProperties(zos, "diag");
        } finally {
            ComponentUtil.getSystemProperties().remove(key);
        }

        final Properties prop = readEntry(out.toByteArray(), "diag/system.properties");
        final String value = prop.getProperty(key);
        assertFalse(value.contains("embed-pass"), value);
        assertTrue(value.contains("search.example.com:9200/path"), value);
    }

    @Test
    public void test_writeFessConfig_masksTheCipherKeyAndKeepsKeys() throws Exception {
        final FessConfig config = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Set<String> keySet() {
                return Set.of("app.cipher.key", "search_engine.password", "index.backup.log.load.timeout");
            }

            @Override
            public String get(final String propertyKey) {
                return switch (propertyKey) {
                case "app.cipher.key" -> "my-cipher-key";
                case "search_engine.password" -> "hunter2";
                default -> "60000";
                };
            }
        };
        final MaintenanceHelper helper = new MaintenanceHelper() {
            @Override
            protected FessConfig fessConfig() {
                return config;
            }
        };

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            helper.writeFessConfig(zos, "diag");
        }

        final Properties prop = readEntry(out.toByteArray(), "diag/fess_config.properties");
        assertEquals("XXXXXXXX", prop.getProperty("app.cipher.key"));
        assertEquals("XXXXXXXX", prop.getProperty("search_engine.password"));
        assertEquals("60000", prop.getProperty("index.backup.log.load.timeout"));
    }

    @Test
    public void test_toDiagnosticSource_masksTheValueOfARequestHeader() {
        final String source = "{\"name\":\"Authorization\",\"value\":\"Bearer abc123\",\"webConfigId\":\"w1\"}";

        final String written = MaintenanceHelper.toDiagnosticSource("fess_config.request_header", source);

        assertFalse(written, written.contains("abc123"));
        final Map<String, Object> doc = toMap(written);
        assertEquals("Authorization", doc.get("name"));
        assertEquals("XXXXXXXX", doc.get("value"));
        assertEquals("w1", doc.get("webConfigId"));
    }

    @Test
    public void test_toDiagnosticSource_masksThePasswordOfAnAuthentication() {
        final String cipher = org.codelibs.fess.util.ParameterUtil.encryptCredential("plain-pass-2");
        for (final String index : new String[] { "fess_config.web_authentication", "fess_config.file_authentication" }) {
            for (final String password : new String[] { "plain-pass-1", cipher }) {
                final String source = "{\"username\":\"u\",\"password\":\"" + password + "\",\"hostname\":\"h\"}";
                final String written = MaintenanceHelper.toDiagnosticSource(index, source);
                assertFalse(written, written.contains("plain-pass"));
                assertFalse(written, written.contains(Constants.CIPHER_PREFIX));
                final Map<String, Object> doc = toMap(written);
                assertEquals("XXXXXXXX", doc.get("password"));
                assertEquals("u", doc.get("username"));
                assertEquals("h", doc.get("hostname"));
            }
        }
    }

    @Test
    public void test_toDiagnosticSource_leavesAnAuthenticationWithoutPasswordUnchanged() {
        for (final String source : new String[] { "{\"username\":\"u\"}", "{\"username\":\"u\",\"password\":\"\"}",
                "{\"username\":\"u\",\"password\":null}" }) {
            assertSame(source, MaintenanceHelper.toDiagnosticSource("fess_config.web_authentication", source));
        }
    }

    @Test
    public void test_toDiagnosticSource_leavesOtherDocumentsUntouched() {
        final String badWord = "{\"suggestWord\":\"abc\",\"value\":\"x\",\"password\":\"y\"}";
        assertSame(badWord, MaintenanceHelper.toDiagnosticSource("fess_config.bad_word", badWord));
        assertSame(badWord, MaintenanceHelper.toDiagnosticSource(null, badWord));
        assertNull(MaintenanceHelper.toDiagnosticSource("fess_config.request_header", null));
    }

    @Test
    public void test_toDiagnosticSource_masksTheValuesOfParameterLines() {
        final String source = "{\"name\":\"ds\",\"handlerParameter\":\"token=secret-1\\r\\nurl=jdbc:db://h/d?password=secret-2\\n\\n"
                + "secret-3\",\"handlerScript\":\"url=data.url\\nvar p = \\\"secret-4\\\";\"}";

        final String written = MaintenanceHelper.toDiagnosticSource("fess_config.data_config", source);

        assertFalse(written, written.contains("secret-"));
        final Map<String, Object> doc = toMap(written);
        assertEquals("ds", doc.get("name"));
        assertEquals("token=XXXXXXXX\r\nurl=XXXXXXXX\n\nXXXXXXXX", doc.get("handlerParameter"));
        assertEquals("url=XXXXXXXX\nXXXXXXXX", doc.get("handlerScript"));
        for (final String index : new String[] { "fess_config.web_config", "fess_config.file_config" }) {
            assertEquals("client.proxyPassword=XXXXXXXX",
                    toMap(MaintenanceHelper.toDiagnosticSource(index, "{\"configParameter\":\"client.proxyPassword=secret-5\"}"))
                            .get("configParameter"));
        }
        for (final String index : new String[] { "fess_config.web_authentication", "fess_config.file_authentication" }) {
            assertEquals("login_parameters=XXXXXXXX",
                    toMap(MaintenanceHelper.toDiagnosticSource(index, "{\"parameters\":\"login_parameters=u=a&p=secret-6\"}"))
                            .get("parameters"));
        }
    }

    /** A value pasted over several lines: a line of base64 that ends with = is not a name with a value. */
    @Test
    public void test_toDiagnosticSource_masksTheLinesOfAPastedKey() {
        final String source = "{\"handlerParameter\":\"private_key=-----BEGIN KEY-----\\nMIIEsecret+a/b=\\nc2VjcmV0=\\nc2VjcmV0cw==\\n"
                + "-----END KEY-----\"}";

        assertEquals("private_key=XXXXXXXX\nXXXXXXXX\nXXXXXXXX\nXXXXXXXX\nXXXXXXXX",
                toMap(MaintenanceHelper.toDiagnosticSource("fess_config.data_config", source)).get("handlerParameter"));
    }

    @Test
    public void test_toDiagnosticSource_removesCredentialsFromUrlsAndPaths() {
        final String userInfo = "user:secret-pw" + "@";
        for (final String[] urls : new String[][] { //
                { "http://" + userInfo + "a.example.com/", "http://a.example.com/" },
                { "https?://" + userInfo + "a.example.com/.*", "https?://a.example.com/.*" },
                { "(http|https)://" + userInfo + "a.example.com/.*", "(http|https)://a.example.com/.*" },
                { "https?:\\\\/\\\\/" + userInfo + "a.example.com/.*", "https?:\\/\\/a.example.com/.*" },
                { "http://b.example.com/?token=secret-1&passwd=secret-2&client_secret=secret-3&sig=secret;4",
                        "http://b.example.com/?token=XXXXXXXX&passwd=XXXXXXXX&client_secret=XXXXXXXX&sig=XXXXXXXX" },
                { "http://b.example.com/a;session=secret-5", "http://b.example.com/a;session=XXXXXXXX" },
                { "http://b.example.com/a?X-Amz-Signature=secret-6#auth=secret-7",
                        "http://b.example.com/a?X-Amz-Signature=XXXXXXXX#auth=XXXXXXXX" },
                { ".*[?&]password=secret-8", ".*[?&]password=XXXXXXXX" },
                { "http://b.example.com/?password=my secret-9 word&a=1", "http://b.example.com/?password=XXXXXXXX&a=XXXXXXXX" } }) {
            final String written = MaintenanceHelper.toDiagnosticSource("fess_config.web_config", "{\"includedUrls\":\"" + urls[0] + "\"}");
            assertEquals(urls[1], toMap(written).get("includedUrls"));
        }
        final Map<String, Object> file =
                toMap(MaintenanceHelper.toDiagnosticSource("fess_config.file_config", "{\"paths\":\"smb://" + userInfo + "host/share/\"}"));
        assertEquals("smb://host/share/", file.get("paths"));
        final String plain =
                "{\"urls\":\"http://a.example.com/\",\"excludedUrls\":\"https?://a.example.com/(?:a|b).*\",\"configParameter\":\"\"}";
        assertSame(plain, MaintenanceHelper.toDiagnosticSource("fess_config.web_config", plain));
    }

    @Test
    public void test_toDiagnosticSource_removesCredentialsFromPathMappingsAndLabels() {
        // tells a script from a URL in a path mapping
        ComponentUtil.register(new ScriptEngineFactory(), "scriptEngineFactory");
        assertEquals("groovy:XXXXXXXX", toMap(MaintenanceHelper.toDiagnosticSource("fess_config.path_mapping",
                "{\"replacement\":\"groovy:url + \\\"?t=\\\" + \\\"secret-0\\\"\"}")).get("replacement"));
        final String userInfo = "user:secret-pw" + "@";
        final Map<String, Object> mapping = toMap(MaintenanceHelper.toDiagnosticSource("fess_config.path_mapping",
                "{\"regex\":\"http://" + userInfo + "a.example.com/\",\"replacement\":\"http://b.example.com/?token=secret-1\"}"));
        assertEquals("http://a.example.com/", mapping.get("regex"));
        assertEquals("http://b.example.com/?token=XXXXXXXX", mapping.get("replacement"));
        final Map<String, Object> label = toMap(MaintenanceHelper.toDiagnosticSource("fess_config.label_type",
                "{\"name\":\"l\",\"includedPaths\":\"smb://" + userInfo + "host/.*\",\"excludedPaths\":\"http://c/?key=secret-2\"}"));
        assertEquals("l", label.get("name"));
        assertEquals("smb://host/.*", label.get("includedPaths"));
        assertEquals("http://c/?key=XXXXXXXX", label.get("excludedPaths"));
    }

    @Test
    public void test_toDiagnosticSource_masksTheScriptOfAScheduledJob() {
        final Map<String, Object> doc = toMap(MaintenanceHelper.toDiagnosticSource("fess_config.scheduled_job",
                "{\"name\":\"job\",\"scriptData\":\"return login(\\\"secret\\\");\"}"));
        assertEquals("job", doc.get("name"));
        assertEquals("XXXXXXXX", doc.get("scriptData"));
    }

    private static Map<String, Object> toMap(final String json) {
        return new tools.jackson.databind.ObjectMapper().readValue(json, new tools.jackson.core.type.TypeReference<Map<String, Object>>() {
        });
    }

    @Test
    public void test_isAccessTokenIndex() {
        assertTrue(MaintenanceHelper.isAccessTokenIndex("fess_config.access_token"));
        assertTrue(MaintenanceHelper.isAccessTokenIndex("custom_config.access_token"));
        assertFalse(MaintenanceHelper.isAccessTokenIndex("fess_config.web_config"));
        assertFalse(MaintenanceHelper.isAccessTokenIndex("fess_config.role_type"));
        assertFalse(MaintenanceHelper.isAccessTokenIndex(null));
    }

    // ===================================================================================
    //                                                                     isLogFilename
    //                                                                     ==============

    @Test
    public void test_isLogFilename_logExtension() {
        final MaintenanceHelper helper = new MaintenanceHelper();
        assertTrue(helper.isLogFilename("fess.log"));
        assertTrue(helper.isLogFilename("crawler.log"));
        assertTrue(helper.isLogFilename("audit.log"));
    }

    @Test
    public void test_isLogFilename_logGzExtension() {
        final MaintenanceHelper helper = new MaintenanceHelper();
        assertTrue(helper.isLogFilename("fess.log.gz"));
        assertTrue(helper.isLogFilename("crawler.log.gz"));
    }

    @Test
    public void test_isLogFilename_invalidExtension() {
        final MaintenanceHelper helper = new MaintenanceHelper();
        assertFalse(helper.isLogFilename("fess.txt"));
        assertFalse(helper.isLogFilename("fess.xml"));
        assertFalse(helper.isLogFilename("fess.log.bak"));
    }

    // ===================================================================================
    //                                                                      getCatEndpoint
    //                                                                      ==============

    @Test
    public void test_getCatEndpoint_asksTheClusterManagerEndpointForMaster() {
        final MaintenanceHelper helper = new MaintenanceHelper();
        assertEquals("cluster_manager", helper.getCatEndpoint("master"));
        assertEquals("health", helper.getCatEndpoint("health"));
        assertEquals("nodes", helper.getCatEndpoint("nodes"));
    }

    // ===================================================================================
    //                                                                          Operations
    //                                                                          ==========

    private static class StubCoordinatorHelper extends CoordinatorHelper {

        boolean acquirable = true;

        final List<String> requested = new ArrayList<>();

        final List<String> released = new ArrayList<>();

        final Map<String, OperationInfo> operations = new HashMap<>();

        final List<String> runningJobNames = new ArrayList<>();

        /** The names taken and released as leases, apart from those taken and released as plain locks. */
        final List<String> leased = new ArrayList<>();

        final List<String> releasedLeases = new ArrayList<>();

        @Override
        public List<String> getRunningJobNames() {
            return runningJobNames;
        }

        @Override
        public boolean tryStartOperation(final String operationName) {
            requested.add(operationName);
            return acquirable;
        }

        @Override
        public void completeOperation(final String operationName) {
            released.add(operationName);
        }

        @Override
        public boolean isOperationRunning(final String operationName) {
            return operations.containsKey(operationName);
        }

        @Override
        public boolean isOperationRunningOrThrow(final String operationName) {
            return operations.containsKey(operationName);
        }

        @Override
        public boolean tryStartLease(final String leaseName) {
            leased.add(leaseName);
            requested.add(leaseName);
            return acquirable;
        }

        @Override
        public void completeLease(final String leaseName) {
            releasedLeases.add(leaseName);
            released.add(leaseName);
        }

        @Override
        public Optional<OperationInfo> getOperationInfo(final String operationName) {
            return Optional.ofNullable(operations.get(operationName));
        }

        void addOperation(final String name, final String hostname, final long createdTime) {
            final OperationInfo info = new OperationInfo();
            info.name = name;
            info.hostname = hostname;
            info.createdTime = createdTime;
            operations.put(name, info);
        }
    }

    private static MaintenanceHelper helperWith(final CoordinatorHelper coordinatorHelper, final SearchEngineClient client) {
        return new MaintenanceHelper() {
            @Override
            protected CoordinatorHelper coordinator() {
                return coordinatorHelper;
            }

            @Override
            protected SearchEngineClient searchEngineClient() {
                return client;
            }
        };
    }

    @Test
    public void test_startReindex_alreadyRunning() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        coordinator.acquirable = false;
        coordinator.addOperation("reindex", "host1", 1000L);
        final MaintenanceHelper helper = helperWith(coordinator, new SearchEngineClient() {
            @Override
            public boolean createIndex(final String index, final String indexName, final String numberOfShards,
                    final String autoExpandReplicas, final boolean uploadConfig) {
                throw new AssertionError("no index must be created");
            }
        });

        final OperationResult result = helper.startReindex(true, false, "5", "0-1");

        assertEquals(Outcome.ALREADY_RUNNING, result.outcome());
        assertEquals("host1", result.hostname());
        assertEquals(List.of("reindex"), coordinator.requested);
        assertEquals(List.of("reindex"), coordinator.leased);
        assertTrue(coordinator.released.isEmpty());
    }

    @Test
    public void test_startReindex_jobStartingWhileTheLockIsTakenIsNotMissed() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper() {
            @Override
            public List<String> getRunningJobNames() {
                return requested.isEmpty() ? List.of() : List.of("Default Crawler");
            }
        };

        final OperationResult result = helperThatMustNotTouchIndices(coordinator).startReindex(true, false, "5", "0-1");

        assertEquals(Outcome.JOBS_RUNNING, result.outcome());
        assertEquals("Default Crawler", result.jobNames());
        assertEquals(List.of("reindex"), coordinator.released);
    }

    @Test
    public void test_startReindex_secondJobLookupFails_releasesLock() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper() {
            @Override
            public List<String> getRunningJobNames() {
                if (!requested.isEmpty()) {
                    throw new IllegalStateException("lookup failed");
                }
                return List.of();
            }
        };

        assertThrows(IllegalStateException.class, () -> helperThatMustNotTouchIndices(coordinator).startReindex(true, false, "5", "0-1"));

        assertEquals(List.of("reindex"), coordinator.released);
    }

    @Test
    public void test_checkNotReindexing() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        final MaintenanceHelper helper = helperWith(coordinator, failingClient());
        helper.checkNotReindexing();
        assertFalse(helper.isReindexing());

        coordinator.addOperation("reindex", "host1", 1000L);

        assertTrue(helper.isReindexing());
        assertThrows(JobProcessingException.class, helper::checkNotReindexing);
    }

    @Test
    public void test_startReindex_createIndexFails_releasesLock() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        final MaintenanceHelper helper = helperWith(coordinator, new SearchEngineClient() {
            @Override
            public boolean createIndex(final String index, final String indexName, final String numberOfShards,
                    final String autoExpandReplicas, final boolean uploadConfig) {
                return false;
            }
        });

        final OperationResult result = helper.startReindex(true, false, "5", "0-1");

        assertEquals(Outcome.FAILED, result.outcome());
        assertEquals(ComponentUtil.getFessConfig().getIndexDocumentUpdateIndex(), result.fromIndex());
        assertTrue(result.toIndex().startsWith("fess."), result.toIndex());
        assertEquals(List.of("reindex"), coordinator.released);
    }

    @Test
    public void test_startReindex_createIndexThrows_releasesLock() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        final MaintenanceHelper helper = helperWith(coordinator, new SearchEngineClient() {
            @Override
            public boolean createIndex(final String index, final String indexName, final String numberOfShards,
                    final String autoExpandReplicas, final boolean uploadConfig) {
                throw new IllegalStateException("config sync failed");
            }
        });

        assertThrows(IllegalStateException.class, () -> helper.startReindex(true, false, "5", "0-1"));

        assertEquals(List.of("reindex"), coordinator.released);
    }

    @Test
    public void test_alreadyRunning_forOtherOperations() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        coordinator.acquirable = false;
        final MaintenanceHelper helper = helperWith(coordinator, null);

        final List<OperationResult> results =
                List.of(helper.reloadDocIndex(), helper.clearCrawlerIndex(), helper.rebuildConfigIndices(false, Set.of("fess_config")));

        for (final OperationResult result : results) {
            assertEquals(Outcome.ALREADY_RUNNING, result.outcome());
            assertEquals("unknown", result.hostname());
        }
        assertEquals(List.of("reload_doc_index", "clear_crawler_index", "reindex_config"), coordinator.requested);
        assertTrue(coordinator.released.isEmpty());
    }

    @Test
    public void test_getOperationStatuses() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        coordinator.addOperation("clear_crawler_index", "host1", 1000L);

        final List<OperationStatus> statuses = helperWith(coordinator, null).getOperationStatuses();

        assertEquals(List.of("reindex", "reload_doc_index", "clear_crawler_index", "reindex_config"),
                statuses.stream().map(OperationStatus::name).toList());
        for (final OperationStatus status : statuses) {
            if ("clear_crawler_index".equals(status.name())) {
                assertTrue(status.running());
                assertEquals("host1", status.hostname());
                assertEquals(Long.valueOf(1000L), status.createdTime());
            } else {
                assertFalse(status.running());
                assertNull(status.hostname());
                assertNull(status.createdTime());
            }
        }
    }

    @Test
    public void test_startReindex_copyLeavesTheClientThreadPoolFree() throws Exception {
        assertLockHeldUntilTheCopyEnds(true);
    }

    @Test
    public void test_startReindex_withoutReplacingTheAliases_holdsTheLockUntilTheCopyEnds() throws Exception {
        assertLockHeldUntilTheCopyEnds(false);
    }

    private void assertLockHeldUntilTheCopyEnds(final boolean replaceAliases) throws Exception {
        // stands for the pool of the client, which runs the listeners and which searches share
        final ExecutorService clientPool = Executors.newSingleThreadExecutor();
        final CountDownLatch copying = new CountDownLatch(1);
        final CountDownLatch finishCopy = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(1);
        final StubCoordinatorHelper coordinator = releaseCountingCoordinator(done);
        final List<String> calls = Collections.synchronizedList(new ArrayList<>());
        final AtomicBoolean daemon = new AtomicBoolean();
        final SearchEngineClient client = new SearchEngineClient() {
            private final AdminClient admin = healthAnsweringAdminClient(clientPool, calls, null);

            @Override
            public boolean createIndex(final String index, final String indexName, final String numberOfShards,
                    final String autoExpandReplicas, final boolean uploadConfig) {
                return true;
            }

            @Override
            public AdminClient admin() {
                return admin;
            }

            @Override
            public void addMapping(final String index, final String docType, final String indexName) {
                calls.add("mapping");
            }

            @Override
            public boolean copyDocIndex(final String fromIndex, final String toIndex, final boolean waitForCompletion) {
                calls.add("copy:waitForCompletion=" + waitForCompletion);
                daemon.set(Thread.currentThread().isDaemon());
                copying.countDown();
                try {
                    return finishCopy.await(10, TimeUnit.SECONDS);
                } catch (final InterruptedException e) {
                    throw new IllegalStateException(e);
                }
            }

            @Override
            public boolean updateAlias(final String newIndex) {
                calls.add("alias");
                return true;
            }
        };
        try {
            assertEquals(Outcome.STARTED, helperWith(coordinator, client).startReindex(replaceAliases, false, "5", "0-1").outcome());

            assertTrue(copying.await(10, TimeUnit.SECONDS));
            // a request of the client, such as a search, is answered while the documents are copied
            clientPool.submit(() -> {}).get(2, TimeUnit.SECONDS);
            assertTrue(daemon.get());
            assertTrue(coordinator.released.isEmpty());

            finishCopy.countDown();
            assertTrue(done.await(10, TimeUnit.SECONDS));
            final List<String> expected = new ArrayList<>(List.of("health", "mapping", "copy:waitForCompletion=true"));
            if (replaceAliases) {
                expected.add("alias");
            }
            assertEquals(expected, calls);
            assertEquals(List.of("reindex"), coordinator.released);
        } finally {
            finishCopy.countDown();
            clientPool.shutdownNow();
        }
    }

    @Test
    public void test_startReindex_failingProcessing_releasesLockOnce() throws Exception {
        for (final String failingStep : List.of("health", "mapping", "copy", "alias")) {
            final ExecutorService clientPool = Executors.newSingleThreadExecutor();
            final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
            final List<String> calls = Collections.synchronizedList(new ArrayList<>());
            final List<Thread> threads = new ArrayList<>();
            final SearchEngineClient client = new SearchEngineClient() {
                private final AdminClient admin = healthAnsweringAdminClient(clientPool, calls,
                        "health".equals(failingStep) ? new IllegalStateException("health failed") : null);

                @Override
                public boolean createIndex(final String index, final String indexName, final String numberOfShards,
                        final String autoExpandReplicas, final boolean uploadConfig) {
                    return true;
                }

                @Override
                public AdminClient admin() {
                    return admin;
                }

                @Override
                public void addMapping(final String index, final String docType, final String indexName) {
                    step("mapping");
                }

                @Override
                public boolean copyDocIndex(final String fromIndex, final String toIndex, final boolean waitForCompletion) {
                    step("copy");
                    return true;
                }

                @Override
                public boolean updateAlias(final String newIndex) {
                    step("alias");
                    return true;
                }

                private void step(final String name) {
                    calls.add(name);
                    if (name.equals(failingStep)) {
                        throw new IllegalStateException(name + " failed");
                    }
                }
            };
            final MaintenanceHelper helper = new MaintenanceHelper() {
                @Override
                protected CoordinatorHelper coordinator() {
                    return coordinator;
                }

                @Override
                protected SearchEngineClient searchEngineClient() {
                    return client;
                }

                @Override
                protected Thread newReindexThread(final Runnable reindex) {
                    final Thread thread = super.newReindexThread(reindex);
                    threads.add(thread);
                    return thread;
                }
            };
            try {
                assertEquals(failingStep, Outcome.STARTED, helper.startReindex(true, false, "5", "0-1").outcome());

                // every release of the thread has happened once it ends
                threads.get(0).join(10_000L);
                assertFalse(failingStep, threads.get(0).isAlive());
                assertEquals(failingStep, failingStep, calls.get(calls.size() - 1));
                // a second release could remove the lock of a reindex accepted in between on this instance
                assertEquals(failingStep, List.of("reindex"), coordinator.released);
            } finally {
                clientPool.shutdownNow();
            }
        }
    }

    @Test
    public void test_startReindex_threadFailsToStart_releasesLockOnce() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public boolean createIndex(final String index, final String indexName, final String numberOfShards,
                    final String autoExpandReplicas, final boolean uploadConfig) {
                return true;
            }
        };
        final MaintenanceHelper helper = new MaintenanceHelper() {
            @Override
            protected CoordinatorHelper coordinator() {
                return coordinator;
            }

            @Override
            protected SearchEngineClient searchEngineClient() {
                return client;
            }

            @Override
            protected Thread newReindexThread(final Runnable reindex) {
                return new Thread(reindex) {
                    @Override
                    public void start() {
                        throw new OutOfMemoryError("unable to create native thread");
                    }
                };
            }
        };

        assertThrows(OutOfMemoryError.class, () -> helper.startReindex(true, false, "5", "0-1"));
        assertEquals(List.of("reindex"), coordinator.released);
    }

    private StubCoordinatorHelper releaseCountingCoordinator(final CountDownLatch done) {
        return new StubCoordinatorHelper() {
            @Override
            public void completeLease(final String leaseName) {
                super.completeLease(leaseName);
                done.countDown();
            }
        };
    }

    /**
     * An admin client which answers, or fails, a cluster health request on a thread of the given pool, whether
     * it is waited for or listened to.
     */
    private static AdminClient healthAnsweringAdminClient(final ExecutorService clientPool, final List<String> calls,
            final RuntimeException failure) {
        final OpenSearchClient openSearchClient = stub(OpenSearchClient.class, (method, args) -> {
            final PlainActionFuture<ClusterHealthResponse> future = PlainActionFuture.newFuture();
            @SuppressWarnings("unchecked")
            final ActionListener<ClusterHealthResponse> listener =
                    args.length > 2 ? (ActionListener<ClusterHealthResponse>) args[2] : future;
            clientPool.execute(() -> {
                calls.add("health");
                if (failure == null) {
                    listener.onResponse(null);
                } else {
                    listener.onFailure(failure);
                }
            });
            return args.length > 2 ? null : future;
        });
        final ClusterAdminClient cluster = stub(ClusterAdminClient.class, (method,
                args) -> new ClusterHealthRequestBuilder(openSearchClient, ClusterHealthAction.INSTANCE).setIndices((String[]) args[0]));
        return stub(AdminClient.class, (method, args) -> cluster);
    }

    private static SearchEngineClient failingClient() {
        return new SearchEngineClient() {
            @Override
            public void flushConfigFiles(final Runnable callback) {
                throw new IllegalStateException("flush failed");
            }

            @Override
            public AdminClient admin() {
                throw new IllegalStateException("no connection");
            }
        };
    }

    /** A reload closes the index that a reindex copies from, which fails the copy. */
    @Test
    public void test_startReindex_isNotStartedWhileTheDocumentIndexIsReloaded() {
        // the reload appears only once the reindex lock is held: a check made before it would miss the reload
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper() {
            @Override
            public boolean isOperationRunningOrThrow(final String operationName) {
                return !requested.isEmpty() && super.isOperationRunningOrThrow(operationName);
            }
        };
        coordinator.addOperation("reload_doc_index", "host2", 1000L);

        final OperationResult result = helperThatMustNotTouchIndices(coordinator).startReindex(true, false, "5", "0-1");

        assertEquals(Outcome.ALREADY_RUNNING, result.outcome());
        assertEquals("host2", result.hostname());
        assertEquals(List.of("reindex"), coordinator.releasedLeases);
    }

    @Test
    public void test_reloadDocIndex_isNotStartedWhileDocumentsAreReindexed() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper() {
            @Override
            public boolean isOperationRunningOrThrow(final String operationName) {
                return !requested.isEmpty() && super.isOperationRunningOrThrow(operationName);
            }
        };
        coordinator.addOperation("reindex", "host1", 1000L);

        final OperationResult result = helperThatMustNotTouchIndices(coordinator).reloadDocIndex();

        assertEquals(Outcome.ALREADY_RUNNING, result.outcome());
        assertEquals("host1", result.hostname());
        assertEquals(List.of("reload_doc_index"), coordinator.released);
    }

    @Test
    public void test_startReindex_isNotStartedIfTheReloadLockCannotBeRead() {
        final StubCoordinatorHelper coordinator = unreadableCoordinator();
        final MaintenanceHelper helper = helperThatMustNotTouchIndices(coordinator);

        assertThrows(FessSystemException.class, () -> helper.startReindex(true, false, "5", "0-1"));

        assertEquals(List.of("reindex"), coordinator.releasedLeases);
    }

    @Test
    public void test_reloadDocIndex_isNotStartedIfTheReindexLockCannotBeRead() {
        final StubCoordinatorHelper coordinator = unreadableCoordinator();
        final MaintenanceHelper helper = helperThatMustNotTouchIndices(coordinator);

        assertThrows(FessSystemException.class, helper::reloadDocIndex);

        assertEquals(List.of("reload_doc_index"), coordinator.released);
    }

    private static StubCoordinatorHelper unreadableCoordinator() {
        return new StubCoordinatorHelper() {
            @Override
            public boolean isOperationRunningOrThrow(final String operationName) {
                throw new FessSystemException("Failed to read the lock of " + operationName);
            }
        };
    }

    @Test
    public void test_reloadDocIndex_throws_releasesLock() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        final MaintenanceHelper helper = helperWith(coordinator, failingClient());

        assertThrows(IllegalStateException.class, helper::reloadDocIndex);

        assertEquals(List.of("reload_doc_index"), coordinator.released);
    }

    /** The crawler creates its indices on the first run, and one missing index fails the whole delete request. */
    @Test
    public void test_clearCrawlerIndex_ignoresIndicesNotCreatedYet() {
        final List<DeleteIndexRequest> requests = new ArrayList<>();
        final OpenSearchClient capturingClient = stub(OpenSearchClient.class, (method, args) -> {
            requests.add((DeleteIndexRequest) args[1]);
            return null;
        });
        final IndicesAdminClient indices = stub(IndicesAdminClient.class,
                (method, args) -> new DeleteIndexRequestBuilder(capturingClient, DeleteIndexAction.INSTANCE, (String[]) args[0]));
        final AdminClient admin = stub(AdminClient.class, (method, args) -> indices);
        final MaintenanceHelper helper = helperWith(new StubCoordinatorHelper(), new SearchEngineClient() {
            @Override
            public AdminClient admin() {
                return admin;
            }
        });

        helper.clearCrawlerIndex();

        assertEquals(1, requests.size());
        assertEquals(3, requests.get(0).indices().length);
        assertTrue(requests.get(0).indicesOptions().ignoreUnavailable());
    }

    /** A stand-in for a client interface of which a test uses only one method. */
    private static <T> T stub(final Class<T> type, final BiFunction<Method, Object[], Object> answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (proxy, method, args) -> answer.apply(method, args)));
    }

    @Test
    public void test_clearCrawlerIndex_throws_releasesLock() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        final MaintenanceHelper helper = helperWith(coordinator, failingClient());

        assertThrows(IllegalStateException.class, helper::clearCrawlerIndex);

        assertEquals(List.of("clear_crawler_index"), coordinator.released);
    }

    @Test
    public void test_rebuildConfigIndices_throws_releasesLock() throws Exception {
        final CountDownLatch done = new CountDownLatch(1);
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper() {
            @Override
            public void completeLease(final String leaseName) {
                super.completeLease(leaseName);
                if ("reindex_config".equals(leaseName)) {
                    done.countDown();
                }
            }
        };
        final MaintenanceHelper helper = helperWith(coordinator, new SearchEngineClient() {
            @Override
            public boolean reindexConfigIndices(final boolean loadBulkData, final Set<String> targetPrefixes) {
                throw new IllegalStateException("rebuild failed");
            }
        });

        assertEquals(Outcome.STARTED, helper.rebuildConfigIndices(false, Set.of("fess_config")).outcome());

        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertEquals(List.of("reindex_config", "config_read_only"), coordinator.leased);
        assertEquals(List.of("config_read_only", "reindex_config"), coordinator.releasedLeases);
    }

    @Test
    public void test_rebuildConfigIndices_holdsReadOnlyLeaseUntilTheLogIndices() throws Exception {
        assertEquals(List.of("[fess_config, fess_user] released=[]", "[fess_log] released=[config_read_only]"),
                rebuildAndRecord(Set.of("fess_config", "fess_user", "fess_log")));
    }

    @Test
    public void test_rebuildConfigIndices_logIndicesOnlyKeepsSettingsWritable() throws Exception {
        assertEquals(List.of("[fess_log] released=[]"), rebuildAndRecord(Set.of("fess_log")));
    }

    private List<String> rebuildAndRecord(final Set<String> targetPrefixes) throws Exception {
        final CountDownLatch done = new CountDownLatch(1);
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper() {
            @Override
            public void completeLease(final String leaseName) {
                super.completeLease(leaseName);
                if ("reindex_config".equals(leaseName)) {
                    done.countDown();
                }
            }
        };
        final List<String> calls = new ArrayList<>();
        final MaintenanceHelper helper = helperWith(coordinator, new SearchEngineClient() {
            @Override
            public boolean reindexConfigIndices(final boolean loadBulkData, final Set<String> prefixes) {
                calls.add(new TreeSet<>(prefixes) + " released=" + coordinator.released);
                return true;
            }
        });

        assertEquals(Outcome.STARTED, helper.rebuildConfigIndices(false, targetPrefixes).outcome());

        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertEquals(targetPrefixes.equals(Set.of("fess_log")), !coordinator.requested.contains("config_read_only"));
        assertTrue(coordinator.leased.contains("reindex_config"));
        return calls;
    }

    @Test
    public void test_rebuildConfigIndices_threadFailsToStart_releasesBothLocks() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        final MaintenanceHelper helper = new MaintenanceHelper() {
            @Override
            protected CoordinatorHelper coordinator() {
                return coordinator;
            }

            @Override
            protected List<String> getRunningJobNames() {
                return List.of();
            }

            @Override
            protected Thread newRebuildThread(final Runnable rebuild) {
                return new Thread(rebuild) {
                    @Override
                    public void start() {
                        throw new OutOfMemoryError("unable to create native thread");
                    }
                };
            }
        };

        assertThrows(OutOfMemoryError.class, () -> helper.rebuildConfigIndices(false, Set.of("fess_config")));
        assertEquals(List.of("config_read_only", "reindex_config"), coordinator.releasedLeases);

        coordinator.releasedLeases.clear();
        assertThrows(OutOfMemoryError.class, () -> helper.rebuildConfigIndices(false, Set.of("fess_log")));
        assertEquals(List.of("reindex_config"), coordinator.releasedLeases);
    }

    @Test
    public void test_rebuildConfigIndices_isNotStartedWhileJobsAreRunning() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        final List<List<String>> lockedAtLookup = new ArrayList<>();
        final MaintenanceHelper helper = new MaintenanceHelper() {
            @Override
            protected CoordinatorHelper coordinator() {
                return coordinator;
            }

            @Override
            protected List<String> getRunningJobNames() {
                lockedAtLookup.add(new ArrayList<>(coordinator.requested));
                return List.of("Default Crawler", "Suggest Indexer");
            }

            @Override
            protected Thread newRebuildThread(final Runnable rebuild) {
                throw new AssertionError("nothing must be rebuilt");
            }
        };

        for (final Set<String> targetPrefixes : List.of(Set.of("fess_config"), Set.of("fess_user"), Set.of("fess_log"),
                Set.of("fess_config", "fess_log"))) {
            coordinator.requested.clear();
            coordinator.released.clear();
            lockedAtLookup.clear();

            final OperationResult result = helper.rebuildConfigIndices(false, targetPrefixes);

            assertEquals(Outcome.JOBS_RUNNING, result.outcome());
            assertEquals("Default Crawler, Suggest Indexer", result.jobNames());
            // refused without a lock: the lease would stop changes and job starts
            assertEquals(List.of(List.of()), lockedAtLookup);
            assertEquals(List.of(), coordinator.released);
        }
    }

    @Test
    public void test_rebuildConfigIndices_isNotStartedByAJobThatStartedBeforeTheLease() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        final List<List<String>> lockedAtLookup = new ArrayList<>();
        final MaintenanceHelper helper = new MaintenanceHelper() {
            @Override
            protected CoordinatorHelper coordinator() {
                return coordinator;
            }

            @Override
            protected List<String> getRunningJobNames() {
                lockedAtLookup.add(new ArrayList<>(coordinator.requested));
                return lockedAtLookup.size() == 1 ? List.of() : List.of("Default Crawler");
            }

            @Override
            protected Thread newRebuildThread(final Runnable rebuild) {
                throw new AssertionError("nothing must be rebuilt");
            }
        };

        assertEquals(Outcome.JOBS_RUNNING, helper.rebuildConfigIndices(false, Set.of("fess_config")).outcome());
        // no node starts a job once the lease is taken, so the jobs are looked up again under it
        assertEquals(List.of(List.of(), List.of("reindex_config", "config_read_only")), lockedAtLookup);
        assertEquals(List.of("config_read_only", "reindex_config"), coordinator.releasedLeases);
    }

    @Test
    public void test_rebuildConfigIndices_jobsCannotBeLookedUp_releasesTheLocks() {
        // the jobs are looked up before the lease is taken and again under it
        for (final int failingLookup : new int[] { 1, 2 }) {
            final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
            final AtomicInteger lookups = new AtomicInteger();
            final MaintenanceHelper helper = new MaintenanceHelper() {
                @Override
                protected CoordinatorHelper coordinator() {
                    return coordinator;
                }

                @Override
                protected List<String> getRunningJobNames() {
                    if (lookups.incrementAndGet() == failingLookup) {
                        throw new IllegalStateException("no search engine");
                    }
                    return List.of();
                }

                @Override
                protected Thread newRebuildThread(final Runnable rebuild) {
                    throw new AssertionError("nothing must be rebuilt");
                }
            };

            assertThrows(IllegalStateException.class, () -> helper.rebuildConfigIndices(false, Set.of("fess_config")));
            assertEquals(failingLookup == 1 ? List.of() : List.of("config_read_only", "reindex_config"), coordinator.releasedLeases);
        }
    }

    @Test
    public void test_rebuildConfigIndices_readOnlyHeldElsewhere_releasesOnlyTheRebuildLease() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper() {
            @Override
            public boolean tryStartLease(final String leaseName) {
                return super.tryStartLease(leaseName) && !"config_read_only".equals(leaseName);
            }
        };

        final OperationResult result = helperThatMustNotTouchIndices(coordinator).rebuildConfigIndices(false, Set.of("fess_config"));

        assertEquals(Outcome.ALREADY_RUNNING, result.outcome());
        assertEquals(List.of("reindex_config"), coordinator.released);
        assertEquals(List.of("reindex_config"), coordinator.releasedLeases);
    }

    @Test
    public void test_rebuildConfigIndices_readOnlyCannotBeTaken_releasesOnlyTheRebuildLease() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper() {
            @Override
            public boolean tryStartLease(final String leaseName) {
                if ("config_read_only".equals(leaseName)) {
                    throw new IllegalStateException("no lease");
                }
                return super.tryStartLease(leaseName);
            }
        };

        assertThrows(IllegalStateException.class,
                () -> helperThatMustNotTouchIndices(coordinator).rebuildConfigIndices(false, Set.of("fess_config")));

        assertEquals(List.of("reindex_config"), coordinator.released);
        assertEquals(List.of("reindex_config"), coordinator.releasedLeases);
    }

    @Test
    public void test_rebuildConfigIndices_logIndicesOnlyIsStartedWhenNoJobRuns() throws Exception {
        final CountDownLatch done = new CountDownLatch(1);
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper() {
            @Override
            public void completeLease(final String leaseName) {
                super.completeLease(leaseName);
                if ("reindex_config".equals(leaseName)) {
                    done.countDown();
                }
            }
        };
        final MaintenanceHelper helper = new MaintenanceHelper() {
            @Override
            protected CoordinatorHelper coordinator() {
                return coordinator;
            }

            @Override
            protected SearchEngineClient searchEngineClient() {
                return new SearchEngineClient() {
                    @Override
                    public boolean reindexConfigIndices(final boolean loadBulkData, final Set<String> targetPrefixes) {
                        return true;
                    }
                };
            }

        };

        assertEquals(Outcome.STARTED, helper.rebuildConfigIndices(false, Set.of("fess_log")).outcome());
        assertTrue(done.await(10, TimeUnit.SECONDS));
    }

    @Test
    public void test_otherOperations_areNotStartedWhileJobsAreRunning() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        coordinator.runningJobNames.addAll(List.of("Suggest Indexer", "Default Crawler"));
        final MaintenanceHelper helper = helperThatMustNotTouchIndices(coordinator);

        for (final Supplier<OperationResult> operation : otherOperations(helper)) {
            final OperationResult result = operation.get();

            assertEquals(Outcome.JOBS_RUNNING, result.outcome());
            assertEquals("Default Crawler, Suggest Indexer", result.jobNames());
            assertEquals(List.of(), coordinator.requested);
            assertEquals(List.of(), coordinator.released);
        }
    }

    @Test
    public void test_otherOperations_jobsCannotBeLookedUp_areNotStarted() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper() {
            @Override
            public List<String> getRunningJobNames() {
                throw new IllegalStateException("no search engine");
            }
        };
        final MaintenanceHelper helper = helperThatMustNotTouchIndices(coordinator);

        for (final Supplier<OperationResult> operation : otherOperations(helper)) {
            assertThrows(IllegalStateException.class, operation::get);
            assertEquals(List.of(), coordinator.requested);
        }
    }

    private static List<Supplier<OperationResult>> otherOperations(final MaintenanceHelper helper) {
        return List.of(() -> helper.startReindex(true, false, "5", "0-1"), () -> helper.startReindex(false, true, "5", "0-1"),
                helper::reloadDocIndex, helper::clearCrawlerIndex);
    }

    private static MaintenanceHelper helperThatMustNotTouchIndices(final CoordinatorHelper coordinatorHelper) {
        return new MaintenanceHelper() {
            @Override
            protected CoordinatorHelper coordinator() {
                return coordinatorHelper;
            }

            @Override
            protected SearchEngineClient searchEngineClient() {
                throw new AssertionError("the indices must be left as they are");
            }
        };
    }

    @Test
    public void test_getRunningJobNames_namesEachJobOfAnyInstanceOnce() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        // two instances run the crawler
        coordinator.runningJobNames.addAll(List.of("Thumbnail Generator", "Default Crawler", "Default Crawler"));

        assertEquals(List.of("Default Crawler", "Thumbnail Generator"),
                helperWith(coordinator, new SearchEngineClient()).getRunningJobNames());
    }

    @Test
    public void test_isReadOnly_followsTheReadOnlyLease() {
        final StubCoordinatorHelper coordinator = new StubCoordinatorHelper();
        final MaintenanceHelper helper = helperWith(coordinator, new SearchEngineClient());
        coordinator.addOperation("reindex_config", "host1", 1000L);
        assertFalse(helper.isReadOnly());

        coordinator.addOperation("config_read_only", "host1", 1000L);
        assertTrue(helper.isReadOnly());
    }

    @Test
    public void test_maskIfSensitive_masksTheWholeValueOnALineOfChildJvmOptions() {
        assertEquals("-Djavax.net.ssl.keyStorePassword=" + AdminSysteminfoAction.MASKED_VALUE + "\n-Dfile.encoding=UTF-8", MaintenanceHelper
                .maskIfSensitive("jvm.thumbnail.options", "-Djavax.net.ssl.keyStorePassword=my pass phrase\n-Dfile.encoding=UTF-8"));
    }

    @Test
    public void test_maskIfSensitive_masksSecretOptionsInsideAValue() {
        assertEquals("-Xmx512m\n-Dfess.config.app.cipher.key=" + AdminSysteminfoAction.MASKED_VALUE + "\n-Dfile.encoding=UTF-8",
                MaintenanceHelper.maskIfSensitive("jvm.crawler.options",
                        "-Xmx512m\n-Dfess.config.app.cipher.key=abc123\n-Dfile.encoding=UTF-8"));
    }

    @Test
    public void test_maskIfSensitive_masksCredentialQueryParametersInsideAValue() {
        assertEquals("https://host/v1?key=" + AdminSysteminfoAction.MASKED_VALUE + "&alt=json",
                MaintenanceHelper.maskIfSensitive("rag.llm.api.url", "https://user:pass@host/v1?key=abc123&alt=json"));
        assertEquals("-Dendpoint=https://host/?token=" + AdminSysteminfoAction.MASKED_VALUE + "\n-Dfile.encoding=UTF-8",
                MaintenanceHelper.maskIfSensitive("jvm.crawler.options", "-Dendpoint=https://host/?token=abc123\n-Dfile.encoding=UTF-8"));
    }
}
