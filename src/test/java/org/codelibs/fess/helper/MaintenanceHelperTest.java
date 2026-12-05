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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Properties;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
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
}
