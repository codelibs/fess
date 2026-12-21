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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.codelibs.core.io.InputStreamUtil;
import org.codelibs.core.io.ResourceUtil;
import org.codelibs.curl.Curl;
import org.codelibs.curl.CurlRequest;
import org.codelibs.fess.Constants;
import org.codelibs.fess.exception.FessSystemException;
import org.codelibs.fess.exception.PluginException;
import org.codelibs.fess.helper.PluginHelper.Artifact;
import org.codelibs.fess.helper.PluginHelper.ArtifactType;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.lastaflute.di.exception.IORuntimeException;

import com.sun.net.httpserver.HttpServer;

public class PluginHelperTest extends UnitFessTestCase {
    private PluginHelper pluginHelper;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        pluginHelper = new PluginHelper() {
            @Override
            protected String[] getRepositories() {
                return new String[] { "plugin/repo1/", "plugin/repo2/" };
            }

            @Override
            protected String getRepositoryContent(String url) {
                if (url.endsWith("/")) {
                    url = url + "index.html";
                }
                if (url.contains("plugin/repo1")) {
                    try (InputStream is = ResourceUtil.getResourceAsStream(url)) {
                        return new String(InputStreamUtil.getBytes(is), Constants.UTF_8);
                    } catch (IOException e) {
                        throw new IORuntimeException(e);
                    }
                } else if (url.contains("plugin/repo2")) {
                    try (InputStream is = ResourceUtil.getResourceAsStream(url)) {
                        return new String(InputStreamUtil.getBytes(is), Constants.UTF_8);
                    } catch (IOException e) {
                        throw new IORuntimeException(e);
                    }
                } else if (url.contains("plugin/repo3")) {
                    try (InputStream is = ResourceUtil.getResourceAsStream(url)) {
                        return new String(InputStreamUtil.getBytes(is), Constants.UTF_8);
                    } catch (IOException e) {
                        throw new IORuntimeException(e);
                    }
                } else if (url.contains("plugin/repo.yaml")) {
                    try (InputStream is = ResourceUtil.getResourceAsStream(url)) {
                        return new String(InputStreamUtil.getBytes(is), Constants.UTF_8);
                    } catch (IOException e) {
                        throw new IORuntimeException(e);
                    }
                }
                throw new FessSystemException("unknown");
            }

            @Override
            protected boolean isTargetPluginVersion(final String version) {
                return true;
            }
        };
    }

    @Test
    public void test_processRepository1() {
        List<Artifact> list = pluginHelper.processRepository(ArtifactType.DATA_STORE, "plugin/repo1/");
        assertEquals(7, list.size());
        assertEquals("fess-ds-atlassian", list.get(0).getName());
        assertEquals("12.2.0", list.get(0).getVersion());
        assertEquals("plugin/repo1/fess-ds-atlassian/12.2.0/fess-ds-atlassian-12.2.0.jar", list.get(0).getUrl());
    }

    @Test
    public void test_processRepository2() {
        List<Artifact> list = pluginHelper.processRepository(ArtifactType.DATA_STORE, "plugin/repo2/");
        assertEquals(1, list.size());
        assertEquals("fess-ds-atlassian", list.get(0).getName());
        assertEquals("12.2.0-20180814.210714-10", list.get(0).getVersion());
        assertEquals("plugin/repo2/fess-ds-atlassian/12.2.0-SNAPSHOT/fess-ds-atlassian-12.2.0-20180814.210714-10.jar",
                list.get(0).getUrl());
    }

    @Test
    public void test_processRepository3() {
        List<Artifact> list = pluginHelper.processRepository(ArtifactType.CRAWLER, "plugin/repo3/");
        // The listing names nine fess-crawler-* artifacts. Seven are the crawler libraries, which
        // isExcludedName hides; what is left is the 14 versions of the Playwright crawler, which is
        // a plugin, and the two of fess-crawler-smbj.
        assertEquals(16, list.size());
        assertEquals("fess-crawler-playwright", list.get(0).getName());
        assertEquals("14.5.0", list.get(0).getVersion());
        assertEquals("plugin/repo3/fess-crawler-playwright/14.5.0/fess-crawler-playwright-14.5.0.jar", list.get(0).getUrl());
        assertEquals("fess-crawler-playwright", list.get(13).getName());
        assertEquals("14.14.0", list.get(13).getVersion());
        assertEquals("fess-crawler-smbj", list.get(14).getName());
        assertEquals("14.14.0", list.get(14).getVersion());
        assertEquals("plugin/repo3/fess-crawler-smbj/14.14.0/fess-crawler-smbj-14.14.0.jar", list.get(14).getUrl());
        assertEquals("fess-crawler-smbj", list.get(15).getName());
        assertEquals("14.15.0", list.get(15).getVersion());
        assertEquals("plugin/repo3/fess-crawler-smbj/14.15.0/fess-crawler-smbj-14.15.0.jar", list.get(15).getUrl());
    }

    @Test
    public void test_getArtifactFromFileName1() {
        Artifact artifact = pluginHelper.getArtifactFromFileName(ArtifactType.DATA_STORE, "fess-ds-atlassian-13.2.0.jar");
        assertEquals("fess-ds-atlassian", artifact.getName());
        assertEquals("13.2.0", artifact.getVersion());
    }

    @Test
    public void test_getArtifactFromFileName2() {
        Artifact artifact = pluginHelper.getArtifactFromFileName(ArtifactType.DATA_STORE, "fess-ds-atlassian-13.2.1-20190708.212247-1.jar");
        assertEquals("fess-ds-atlassian", artifact.getName());
        assertEquals("13.2.1-20190708.212247-1", artifact.getVersion());
    }

    @Test
    public void test_getArtifactFromFileName3() {
        Artifact artifact = pluginHelper.getArtifactFromFileName(ArtifactType.UNKNOWN, "mysql-connector-java-8.0.17.jar");
        assertEquals("mysql-connector-java", artifact.getName());
        assertEquals("8.0.17", artifact.getVersion());
    }

    @Test
    public void test_loadYaml() {
        List<Artifact> artifacts = pluginHelper.loadArtifactsFromRepository("plugin/repo.yaml");
        assertEquals(2, artifacts.size());
    }

    @Test
    public void test_getAvailableArtifacts() {
        Artifact[] artifacts = pluginHelper.getAvailableArtifacts(ArtifactType.DATA_STORE);
        assertNotNull(artifacts);
        assertTrue(artifacts.length > 0);
    }

    @Test
    public void test_getAvailableArtifacts_exception() {
        PluginHelper errorHelper = new PluginHelper() {
            @Override
            protected String[] getRepositories() {
                return new String[] { "invalid-repo" };
            }

            @Override
            protected String getRepositoryContent(String url) {
                throw new RuntimeException("Repository error");
            }
        };

        try {
            errorHelper.getAvailableArtifacts(ArtifactType.DATA_STORE);
            fail("Expected PluginException");
        } catch (PluginException e) {
            assertTrue(e.getMessage().contains("Failed to access"));
        }
    }

    @Test
    public void test_getInstalledArtifacts_unknown() {
        Artifact[] artifacts = pluginHelper.getInstalledArtifacts(ArtifactType.UNKNOWN);
        assertNotNull(artifacts);
    }

    @Test
    public void test_getInstalledArtifacts_dataStore() {
        Artifact[] artifacts = pluginHelper.getInstalledArtifacts(ArtifactType.DATA_STORE);
        assertNotNull(artifacts);
    }

    @Test
    public void test_getArtifact_found() {
        Artifact result = pluginHelper.getArtifact("fess-ds-atlassian", "12.2.0");
        assertNotNull(result);
        assertEquals("fess-ds-atlassian", result.getName());
        assertEquals("12.2.0", result.getVersion());
    }

    @Test
    public void test_getArtifact_notFound() {
        Artifact result = pluginHelper.getArtifact("non-existent", "1.0.0");
        assertNull(result);
    }

    @Test
    public void test_getArtifact_nullInputs() {
        assertNull(pluginHelper.getArtifact(null, "1.0.0"));
        assertNull(pluginHelper.getArtifact("test", null));
        assertNull(pluginHelper.getArtifact("", "1.0.0"));
        assertNull(pluginHelper.getArtifact("test", ""));
    }

    @Test
    public void test_isExcludedName_crawler() {
        assertTrue(pluginHelper.isExcludedName(ArtifactType.CRAWLER, "fess-crawler"));
        assertTrue(pluginHelper.isExcludedName(ArtifactType.CRAWLER, "fess-crawler-db"));
        assertTrue(pluginHelper.isExcludedName(ArtifactType.CRAWLER, "fess-crawler-db-h2"));
        assertTrue(pluginHelper.isExcludedName(ArtifactType.CRAWLER, "fess-crawler-db-mysql"));
        assertTrue(pluginHelper.isExcludedName(ArtifactType.CRAWLER, "fess-crawler-es"));
        assertTrue(pluginHelper.isExcludedName(ArtifactType.CRAWLER, "fess-crawler-opensearch"));
        assertTrue(pluginHelper.isExcludedName(ArtifactType.CRAWLER, "fess-crawler-lasta"));
        assertTrue(pluginHelper.isExcludedName(ArtifactType.CRAWLER, "fess-crawler-parent"));
        assertTrue(pluginHelper.isExcludedName(ArtifactType.CRAWLER, "fess-crawler-webdriver"));

        // The Playwright crawler ships as a plugin, so it has to stay offerable.
        assertFalse(pluginHelper.isExcludedName(ArtifactType.CRAWLER, "fess-crawler-playwright"));
        assertFalse(pluginHelper.isExcludedName(ArtifactType.CRAWLER, "fess-crawler-smbj"));
        assertFalse(pluginHelper.isExcludedName(ArtifactType.DATA_STORE, "fess-crawler"));
    }

    @Test
    public void test_isExcludedName_nonCrawler() {
        assertFalse(pluginHelper.isExcludedName(ArtifactType.DATA_STORE, "fess-crawler"));
        assertFalse(pluginHelper.isExcludedName(ArtifactType.INGEST, "fess-crawler"));
    }

    @Test
    public void test_loadArtifactsFromRepository_emptyResult() {
        PluginHelper testHelper = new PluginHelper() {
            @Override
            protected String getRepositoryContent(String url) {
                return "[]";
            }
        };

        List<Artifact> result = testHelper.loadArtifactsFromRepository("test.yaml");
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    public void test_loadArtifactsFromRepository_nullResult() {
        PluginHelper testHelper = new PluginHelper() {
            @Override
            protected String getRepositoryContent(String url) {
                return "null";
            }
        };

        List<Artifact> result = testHelper.loadArtifactsFromRepository("test.yaml");
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    public void test_loadArtifactsFromRepository_invalidYaml() {
        PluginHelper testHelper = new PluginHelper() {
            @Override
            protected String getRepositoryContent(String url) {
                return "invalid yaml content [[[";
            }
        };

        try {
            testHelper.loadArtifactsFromRepository("test.yaml");
            fail("Expected PluginException");
        } catch (PluginException e) {
            assertTrue(e.getMessage().contains("Failed to access"));
        }
    }

    @Test
    public void test_processRepository_noMatches() {
        PluginHelper testHelper = new PluginHelper() {
            @Override
            protected String getRepositoryContent(String url) {
                return "<html><body>No plugin matches here</body></html>";
            }
        };

        List<Artifact> result = testHelper.processRepository(ArtifactType.DATA_STORE, "test-repo/");
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    public void test_processRepository_metadataError() {
        PluginHelper testHelper = new PluginHelper() {
            @Override
            protected String getRepositoryContent(String url) {
                if (url.contains("maven-metadata.xml")) {
                    throw new RuntimeException("Metadata error");
                }
                return "<html><body><a href=\"fess-ds-test/\">fess-ds-test</a></body></html>";
            }
        };

        List<Artifact> result = testHelper.processRepository(ArtifactType.DATA_STORE, "test-repo/");
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    public void test_getSnapshotActualVersion_valid() {
        String snapshotXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + "<metadata>\n" + "  <snapshot>\n"
                + "    <timestamp>20180814.210714</timestamp>\n" + "    <buildNumber>10</buildNumber>\n" + "  </snapshot>\n"
                + "</metadata>";

        PluginHelper testHelper = new PluginHelper() {
            @Override
            protected String getRepositoryContent(String url) {
                return snapshotXml;
            }
        };

        try {
            javax.xml.parsers.DocumentBuilderFactory factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            javax.xml.parsers.DocumentBuilder builder = factory.newDocumentBuilder();
            String result = testHelper.getSnapshotActualVersion(builder, "test-url/", "1.0.0-SNAPSHOT");
            assertEquals("20180814.210714-10", result);
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_getSnapshotActualVersion_noSnapshot() {
        String noSnapshotXml =
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + "<metadata>\n" + "  <version>1.0.0</version>\n" + "</metadata>";

        PluginHelper testHelper = new PluginHelper() {
            @Override
            protected String getRepositoryContent(String url) {
                return noSnapshotXml;
            }
        };

        try {
            javax.xml.parsers.DocumentBuilderFactory factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            javax.xml.parsers.DocumentBuilder builder = factory.newDocumentBuilder();
            String result = testHelper.getSnapshotActualVersion(builder, "test-url/", "1.0.0-SNAPSHOT");
            assertNull(result);
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_getSnapshotActualVersion_partialData() {
        String partialXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + "<metadata>\n" + "  <snapshot>\n"
                + "    <timestamp>20180814.210714</timestamp>\n" + "  </snapshot>\n" + "</metadata>";

        PluginHelper testHelper = new PluginHelper() {
            @Override
            protected String getRepositoryContent(String url) {
                return partialXml;
            }
        };

        try {
            javax.xml.parsers.DocumentBuilderFactory factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            javax.xml.parsers.DocumentBuilder builder = factory.newDocumentBuilder();
            String result = testHelper.getSnapshotActualVersion(builder, "test-url/", "1.0.0-SNAPSHOT");
            assertNull(result);
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_installArtifact_default() {
        PluginHelper testHelper = new PluginHelper() {
            @Override
            protected void install(Artifact artifact) {
                // Mock install method
            }
        };

        Artifact artifact = new Artifact("fess-ds-test", "1.0.0", "http://test.com/test.jar");

        try {
            testHelper.installArtifact(artifact);
            // If we get here, the method executed without throwing
            assertTrue(true);
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_install_blankUrl() {
        PluginHelper testHelper = new PluginHelper();
        Artifact artifact = new Artifact("test", "1.0.0", "");

        try {
            testHelper.install(artifact);
            fail("Expected PluginException");
        } catch (PluginException e) {
            assertTrue(e.getMessage().contains("url is blank"));
        }
    }

    @Test
    public void test_install_nullUrl() {
        PluginHelper testHelper = new PluginHelper();
        Artifact artifact = new Artifact("test", "1.0.0", null);

        try {
            testHelper.install(artifact);
            fail("Expected PluginException");
        } catch (PluginException e) {
            assertTrue(e.getMessage().contains("url is blank"));
        }
    }

    @Test
    public void test_install_outsidePluginDir() throws Exception {
        final PluginHelper testHelper = new PluginHelper();
        final Path source = Files.createTempFile("plugin-helper-test-", ".jar");
        final Path pluginDir = org.codelibs.fess.util.ResourceUtil.getPluginPath().toAbsolutePath().normalize();
        final Path webInfDir = pluginDir.getParent();
        final boolean webInfExisted = Files.exists(webInfDir);
        final Artifact[] artifacts = { new Artifact("../x", "15.11.0", source.toString()),
                new Artifact("test", "../1.0.0", source.toString()), new Artifact("sub/test", "1.0.0", source.toString()) };
        try {
            Files.writeString(source, "jar");
            Files.createDirectories(pluginDir);
            for (final Artifact artifact : artifacts) {
                try {
                    testHelper.installUploadedFile(artifact);
                    fail("Expected PluginException: " + artifact.getFileName());
                } catch (PluginException e) {
                    assertTrue(e.getMessage(), e.getMessage().contains("is not a plugin file name"));
                }
                assertFalse(artifact.getFileName(), Files.exists(pluginDir.resolve(artifact.getFileName()).normalize()));
            }
        } finally {
            Files.deleteIfExists(source);
            Files.deleteIfExists(webInfDir.resolve("x-15.11.0.jar"));
            cleanUpPluginDir(pluginDir, webInfExisted);
        }
    }

    @Test
    public void test_install_insidePluginDir() throws Exception {
        final PluginHelper testHelper = new PluginHelper();
        final Path source = Files.createTempFile("plugin-helper-test-", ".jar");
        final Path pluginDir = org.codelibs.fess.util.ResourceUtil.getPluginPath().toAbsolutePath().normalize();
        final boolean webInfExisted = Files.exists(pluginDir.getParent());
        final Artifact artifact = new Artifact("fess-ds-installtest", "1.0.0", source.toString());
        try {
            Files.writeString(source, "jar");
            Files.createDirectories(pluginDir);
            testHelper.installUploadedFile(artifact);
            assertEquals("jar", Files.readString(pluginDir.resolve(artifact.getFileName())));
        } finally {
            Files.deleteIfExists(source);
            Files.deleteIfExists(pluginDir.resolve(artifact.getFileName()));
            cleanUpPluginDir(pluginDir, webInfExisted);
        }
    }

    private static void cleanUpPluginDir(final Path pluginDir, final boolean webInfExisted) throws IOException {
        if (!webInfExisted) {
            Files.deleteIfExists(pluginDir);
            Files.deleteIfExists(pluginDir.getParent());
        }
    }

    @Test
    public void test_install_acceptsHttpAndHttps() throws Exception {
        final List<String> requested = new ArrayList<>();
        final PluginHelper testHelper = new PluginHelper() {
            @Override
            protected CurlRequest createCurlRequest(final String url) {
                requested.add(url);
                throw new IllegalStateException("download stopped: " + url);
            }
        };
        for (final String url : new String[] { "http://example.invalid/a.jar", "https://example.invalid/a.jar",
                "HTTP://example.invalid/a.jar", "HtTpS://example.invalid/a.jar" }) {
            try {
                testHelper.install(new Artifact("test", "1.0.0", url));
                fail("Expected PluginException: " + url);
            } catch (PluginException e) {
                // the scheme was accepted and the download was attempted
                assertTrue(url + ": " + e.getMessage(), e.getMessage().contains("Failed to install the artifact"));
                assertTrue(url, e.getCause().getMessage().contains("download stopped"));
            }
        }
        assertEquals(4, requested.size());
    }

    @Test
    public void test_install_downloadsOverHttp() throws Exception {
        final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        final byte[] body = jarBytes("jar-over-http");
        server.createContext("/fess-ds-schemetest-1.0.0.jar", exchange -> {
            exchange.sendResponseHeaders(200, body.length);
            try (final OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        final PluginHelper testHelper = new PluginHelper() {
            @Override
            protected CurlRequest createCurlRequest(final String url) {
                return Curl.get(url);
            }
        };
        final Path pluginDir = org.codelibs.fess.util.ResourceUtil.getPluginPath().toAbsolutePath().normalize();
        final boolean webInfExisted = Files.exists(pluginDir.getParent());
        final Artifact artifact = new Artifact("fess-ds-schemetest", "1.0.0",
                "http://127.0.0.1:" + server.getAddress().getPort() + "/fess-ds-schemetest-1.0.0.jar");
        try {
            Files.createDirectories(pluginDir);
            testHelper.install(artifact);
            assertTrue(Arrays.equals(body, Files.readAllBytes(pluginDir.resolve(artifact.getFileName()))));
        } finally {
            server.stop(0);
            Files.deleteIfExists(pluginDir.resolve(artifact.getFileName()));
            cleanUpPluginDir(pluginDir, webInfExisted);
        }
    }

    @Test
    public void test_install_truncatedDownloadKeepsInstalledJar() throws Exception {
        final byte[] body = jarBytes("a jar that is cut off before its end");
        final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/fess-ds-cuttest-1.0.0.jar", exchange -> {
            // the whole length is announced, and the connection is closed after half of it
            exchange.sendResponseHeaders(200, body.length);
            final OutputStream os = exchange.getResponseBody();
            os.write(body, 0, body.length / 2);
            os.flush();
            exchange.close();
        });
        server.start();
        final PluginHelper testHelper = new PluginHelper() {
            @Override
            protected CurlRequest createCurlRequest(final String url) {
                return Curl.get(url);
            }
        };
        final Path pluginDir = org.codelibs.fess.util.ResourceUtil.getPluginPath().toAbsolutePath().normalize();
        final boolean webInfExisted = Files.exists(pluginDir.getParent());
        final Artifact artifact = new Artifact("fess-ds-cuttest", "1.0.0",
                "http://127.0.0.1:" + server.getAddress().getPort() + "/fess-ds-cuttest-1.0.0.jar");
        final Path jarPath = pluginDir.resolve(artifact.getFileName());
        try {
            Files.createDirectories(pluginDir);
            Files.writeString(jarPath, "installed");
            try {
                testHelper.install(artifact);
                fail("Expected PluginException");
            } catch (PluginException e) {
                assertTrue(e.getMessage(), e.getMessage().contains("Failed to install the artifact"));
            }
            assertEquals("installed", Files.readString(jarPath));
            assertFalse(Files.exists(pluginDir.resolve("." + artifact.getFileName() + ".download")));
        } finally {
            server.stop(0);
            Files.deleteIfExists(jarPath);
            cleanUpPluginDir(pluginDir, webInfExisted);
        }
    }

    @Test
    public void test_install_writesOverJarThatCannotBeReplaced() throws Exception {
        final byte[] body = jarBytes("the new jar");
        final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/fess-ds-locktest-1.0.0.jar", exchange -> {
            exchange.sendResponseHeaders(200, body.length);
            try (final OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        final PluginHelper testHelper = new PluginHelper() {
            @Override
            protected CurlRequest createCurlRequest(final String url) {
                return Curl.get(url);
            }

            @Override
            protected void moveJar(final Path source, final Path target) throws IOException {
                // as on Windows while the class loader has the target open
                throw new AccessDeniedException(target.toString());
            }
        };
        final Path pluginDir = org.codelibs.fess.util.ResourceUtil.getPluginPath().toAbsolutePath().normalize();
        final boolean webInfExisted = Files.exists(pluginDir.getParent());
        final Artifact artifact = new Artifact("fess-ds-locktest", "1.0.0",
                "http://127.0.0.1:" + server.getAddress().getPort() + "/fess-ds-locktest-1.0.0.jar");
        final Path jarPath = pluginDir.resolve(artifact.getFileName());
        try {
            Files.createDirectories(pluginDir);
            Files.writeString(jarPath, "installed");
            testHelper.install(artifact);
            assertTrue(Arrays.equals(body, Files.readAllBytes(jarPath)));
            assertFalse(Files.exists(pluginDir.resolve("." + artifact.getFileName() + ".download")));
        } finally {
            server.stop(0);
            Files.deleteIfExists(jarPath);
            cleanUpPluginDir(pluginDir, webInfExisted);
        }
    }

    private static byte[] jarBytes(final String content) throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (final ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("content.txt"));
            zip.write(content.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    @Test
    public void test_install_refusesOtherSchemes() throws Exception {
        final PluginHelper testHelper = new PluginHelper() {
            @Override
            protected CurlRequest createCurlRequest(final String url) {
                throw new AssertionError("must not download: " + url);
            }
        };
        final Path source = Files.createTempFile("plugin-helper-test-", ".jar");
        final Path pluginDir = org.codelibs.fess.util.ResourceUtil.getPluginPath().toAbsolutePath().normalize();
        final boolean webInfExisted = Files.exists(pluginDir.getParent());
        final Artifact probe = new Artifact("fess-ds-schemetest", "1.0.0", "x");
        try {
            Files.writeString(source, "jar");
            Files.createDirectories(pluginDir);
            for (final String url : new String[] { source.toUri().toString(), "FILE:" + source.toUri().getPath(), source.toString(),
                    "relative/plugin.jar", "ftp://example.invalid/a.jar", "jar:" + source.toUri() + "!/a.jar",
                    "httpx://example.invalid/a.jar", "http-evil://example.invalid/a.jar", "://example.invalid/a.jar",
                    "//example.invalid/a.jar" }) {
                try {
                    testHelper.install(new Artifact("fess-ds-schemetest", "1.0.0", url));
                    fail("Expected PluginException: " + url);
                } catch (PluginException e) {
                    assertTrue(url + ": " + e.getMessage(), e.getMessage().contains("http or https"));
                }
                assertFalse(url, Files.exists(pluginDir.resolve(probe.getFileName())));
            }
        } finally {
            Files.deleteIfExists(source);
            Files.deleteIfExists(pluginDir.resolve(probe.getFileName()));
            cleanUpPluginDir(pluginDir, webInfExisted);
        }
    }

    @Test
    public void test_install_httpOutsidePluginDir() {
        final PluginHelper testHelper = new PluginHelper() {
            @Override
            protected CurlRequest createCurlRequest(final String url) {
                throw new AssertionError("must not download: " + url);
            }
        };
        try {
            testHelper.install(new Artifact("../x", "15.11.0", "http://example.invalid/a.jar"));
            fail("Expected PluginException");
        } catch (PluginException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("is not a plugin file name"));
        }
    }

    @Test
    public void test_installUploadedFile_copiesLocalFile() throws Exception {
        final PluginHelper testHelper = new PluginHelper();
        final Path source = Files.createTempFile("tmp-adminplugin-", ".jar");
        final Path pluginDir = org.codelibs.fess.util.ResourceUtil.getPluginPath().toAbsolutePath().normalize();
        final boolean webInfExisted = Files.exists(pluginDir.getParent());
        // the same artifact the admin upload action builds: the file name of the upload and the temporary file path
        final Artifact artifact =
                testHelper.getArtifactFromFileName(ArtifactType.UNKNOWN, "fess-ds-uploadtest-1.0.0.jar", source.toString());
        try {
            Files.writeString(source, "uploaded-jar");
            Files.createDirectories(pluginDir);
            testHelper.installUploadedFile(artifact);
            assertEquals("uploaded-jar", Files.readString(pluginDir.resolve("fess-ds-uploadtest-1.0.0.jar")));
        } finally {
            Files.deleteIfExists(source);
            Files.deleteIfExists(pluginDir.resolve("fess-ds-uploadtest-1.0.0.jar"));
            cleanUpPluginDir(pluginDir, webInfExisted);
        }
    }

    @Test
    public void test_deleteInstalledArtifact_nonExistent() {
        PluginHelper testHelper = new PluginHelper();
        Artifact artifact = new Artifact("non-existent", "1.0.0");

        try {
            testHelper.deleteInstalledArtifact(artifact);
            fail("Expected PluginException");
        } catch (PluginException e) {
            assertTrue(e.getMessage().contains("does not exist"));
        }
    }

    @Test
    public void test_deleteInstalledArtifact_outsidePluginDir() {
        PluginHelper testHelper = new PluginHelper();
        final Artifact[] artifacts = { new Artifact("../lib/test", "1.0.0"), new Artifact("test", "../1.0.0"),
                new Artifact("sub/test", "1.0.0"), new Artifact("/tmp/test", "1.0.0") };

        for (final Artifact artifact : artifacts) {
            try {
                testHelper.deleteInstalledArtifact(artifact);
                fail("Expected PluginException: " + artifact.getFileName());
            } catch (PluginException e) {
                assertTrue(e.getMessage(), e.getMessage().contains("is not a plugin file name"));
            }
        }
    }

    @Test
    public void test_getArtifactFromFileName_withUrl() {
        Artifact artifact =
                pluginHelper.getArtifactFromFileName(ArtifactType.DATA_STORE, "test-plugin-1.0.0.jar", "http://test.com/test.jar");
        assertEquals("test-plugin", artifact.getName());
        assertEquals("1.0.0", artifact.getVersion());
        assertEquals("http://test.com/test.jar", artifact.getUrl());
    }

    @Test
    public void test_getArtifactFromFileName_complexName() {
        Artifact artifact = pluginHelper.getArtifactFromFileName(ArtifactType.DATA_STORE, "fess-ds-web-crawler-1.2.3-beta.jar");
        assertEquals("fess-ds-web-crawler", artifact.getName());
        assertEquals("1.2.3-beta", artifact.getVersion());
    }

    @Test
    public void test_getArtifactFromFileName_singleVersion() {
        Artifact artifact = pluginHelper.getArtifactFromFileName(ArtifactType.DATA_STORE, "plugin-1.jar");
        assertEquals("plugin", artifact.getName());
        assertEquals("1", artifact.getVersion());
    }

    @Test
    public void test_getArtifactFromFileName_noVersion() {
        Artifact artifact = pluginHelper.getArtifactFromFileName(ArtifactType.DATA_STORE, "plugin.jar");
        assertEquals("plugin", artifact.getName());
        assertEquals("", artifact.getVersion());
    }

    // Test inner classes
    @Test
    public void test_Artifact_constructor() {
        Artifact artifact = new Artifact("test", "1.0.0", "http://test.com/test.jar");
        assertEquals("test", artifact.getName());
        assertEquals("1.0.0", artifact.getVersion());
        assertEquals("http://test.com/test.jar", artifact.getUrl());
        assertEquals("test-1.0.0.jar", artifact.getFileName());
        assertEquals(ArtifactType.UNKNOWN, artifact.getType());
    }

    @Test
    public void test_Artifact_constructorWithoutUrl() {
        Artifact artifact = new Artifact("test", "1.0.0");
        assertEquals("test", artifact.getName());
        assertEquals("1.0.0", artifact.getVersion());
        assertNull(artifact.getUrl());
        assertEquals("test-1.0.0.jar", artifact.getFileName());
    }

    @Test
    public void test_Artifact_toString() {
        Artifact artifact = new Artifact("test", "1.0.0");
        assertEquals("test:1.0.0", artifact.toString());
    }

    @Test
    public void test_Artifact_getType() {
        Artifact dsArtifact = new Artifact("fess-ds-test", "1.0.0");
        assertEquals(ArtifactType.DATA_STORE, dsArtifact.getType());

        // JSP themes are no longer a plugin type: a jar left over from an older release is a plain jar.
        Artifact themeArtifact = new Artifact("fess-theme-simple", "15.8.0");
        assertEquals(ArtifactType.UNKNOWN, themeArtifact.getType());

        Artifact ingestArtifact = new Artifact("fess-ingest-test", "1.0.0");
        assertEquals(ArtifactType.INGEST, ingestArtifact.getType());

        Artifact scriptArtifact = new Artifact("fess-script-test", "1.0.0");
        assertEquals(ArtifactType.SCRIPT, scriptArtifact.getType());

        Artifact webappArtifact = new Artifact("fess-webapp-test", "1.0.0");
        assertEquals(ArtifactType.WEBAPP, webappArtifact.getType());

        Artifact thumbnailArtifact = new Artifact("fess-thumbnail-test", "1.0.0");
        assertEquals(ArtifactType.THUMBNAIL, thumbnailArtifact.getType());

        Artifact crawlerArtifact = new Artifact("fess-crawler-test", "1.0.0");
        assertEquals(ArtifactType.CRAWLER, crawlerArtifact.getType());

        Artifact unknownArtifact = new Artifact("unknown-test", "1.0.0");
        assertEquals(ArtifactType.UNKNOWN, unknownArtifact.getType());
    }

    @Test
    public void test_ArtifactType_getId() {
        assertEquals("fess-ds", ArtifactType.DATA_STORE.getId());
        assertEquals("fess-ingest", ArtifactType.INGEST.getId());
        assertEquals("fess-script", ArtifactType.SCRIPT.getId());
        assertEquals("fess-webapp", ArtifactType.WEBAPP.getId());
        assertEquals("fess-thumbnail", ArtifactType.THUMBNAIL.getId());
        assertEquals("fess-crawler", ArtifactType.CRAWLER.getId());
        assertEquals("jar", ArtifactType.UNKNOWN.getId());
    }

    @Test
    public void test_ArtifactType_getType() {
        assertEquals(ArtifactType.DATA_STORE, ArtifactType.getType("fess-ds-test"));
        assertEquals(ArtifactType.UNKNOWN, ArtifactType.getType("fess-theme-test"));
        assertEquals(ArtifactType.INGEST, ArtifactType.getType("fess-ingest-test"));
        assertEquals(ArtifactType.SCRIPT, ArtifactType.getType("fess-script-test"));
        assertEquals(ArtifactType.WEBAPP, ArtifactType.getType("fess-webapp-test"));
        assertEquals(ArtifactType.THUMBNAIL, ArtifactType.getType("fess-thumbnail-test"));
        assertEquals(ArtifactType.CRAWLER, ArtifactType.getType("fess-crawler-test"));
        assertEquals(ArtifactType.LLM, ArtifactType.getType("fess-llm-test"));
        assertEquals(ArtifactType.STORAGE, ArtifactType.getType("fess-storage-gcs"));
        assertEquals(ArtifactType.SSO, ArtifactType.getType("fess-sso-saml"));
        assertEquals(ArtifactType.UNKNOWN, ArtifactType.getType("unknown-test"));
    }

    @Test
    public void test_processRepository_withVersionFiltering() {
        PluginHelper testHelper = new PluginHelper() {
            @Override
            protected String getRepositoryContent(String url) {
                if (url.contains("maven-metadata.xml")) {
                    return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + "<metadata>\n" + "  <versioning>\n" + "    <versions>\n"
                            + "      <version>1.0.0</version>\n" + "      <version>2.0.0</version>\n" + "    </versions>\n"
                            + "  </versioning>\n" + "</metadata>";
                }
                return "<html><body><a href=\"fess-ds-test/\">fess-ds-test</a></body></html>";
            }

            @Override
            protected boolean isTargetPluginVersion(String version) {
                return "1.0.0".equals(version);
            }
        };

        List<Artifact> result = testHelper.processRepository(ArtifactType.DATA_STORE, "test-repo/");
        assertEquals(1, result.size());
        assertEquals("1.0.0", result.get(0).getVersion());
    }

}
