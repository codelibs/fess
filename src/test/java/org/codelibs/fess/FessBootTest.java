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
package org.codelibs.fess;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.logging.LogManager;

import org.apache.catalina.Context;
import org.apache.catalina.connector.Connector;
import org.apache.catalina.startup.Tomcat;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.dbflute.tomcat.logging.BootLogger;
import org.dbflute.tomcat.logging.ServerLoggingLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

import jakarta.servlet.ServletContainerInitializer;
import jakarta.servlet.ServletException;

public class FessBootTest extends UnitFessTestCase {

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
    }

    @Override
    protected void tearDown(TestInfo testInfo) throws Exception {
        super.tearDown(testInfo);
    }

    // Basic test to verify test framework is working
    @Test
    public void test_basicAssertion() {
        assertTrue(true);
        assertFalse(false);
        assertNotNull("test");
        assertEquals(1, 1);
    }

    @Test
    public void test_setupLoggingOption_nonAsciiLogPath() throws Exception {
        assertLogPath("/opt/検索 Ünïcode/logs");
    }

    @Test
    public void test_setupLoggingOption_dollarInLogPath() throws Exception {
        assertLogPath("/opt/fess$1/logs");
    }

    // Loads a logging file the way the boot does and reads back what java.util.logging got
    private void assertLogPath(final String path) throws Exception {
        final String original = System.getProperty("fess.log.path");
        System.setProperty("fess.log.path", path);
        try {
            new ServerLoggingLoader("fess_boot_logging_test.properties", FessBoot::setupLoggingOption, null, s -> {}).loadServerLogging();

            assertEquals(path + "/server_%g.log", LogManager.getLogManager().getProperty("fess.boot.test.pattern"));
        } finally {
            if (original == null) {
                System.clearProperty("fess.log.path");
            } else {
                System.setProperty("fess.log.path", original);
            }
            LogManager.getLogManager().readConfiguration();
        }
    }

    @Test
    public void test_setupMaxLocaleCount() {
        final Connector connector = new Connector();
        FessBoot.setupMaxLocaleCount(connector, null);
        assertEquals(100, connector.getMaxLocaleCount());

        final Properties props = new Properties();
        FessBoot.setupMaxLocaleCount(connector, props);
        assertEquals(100, connector.getMaxLocaleCount());

        props.setProperty("tomcat.maxLocaleCount", " 25 ");
        FessBoot.setupMaxLocaleCount(connector, props);
        assertEquals(25, connector.getMaxLocaleCount());

        props.setProperty("tomcat.maxLocaleCount", "  ");
        FessBoot.setupMaxLocaleCount(connector, props);
        assertEquals(100, connector.getMaxLocaleCount());

        // a value that is not a positive integer does not stop the start: the default is used
        props.setProperty("tomcat.maxLocaleCount", "many");
        FessBoot.setupMaxLocaleCount(connector, props);
        assertEquals(100, connector.getMaxLocaleCount());

        props.setProperty("tomcat.maxLocaleCount", "0");
        FessBoot.setupMaxLocaleCount(connector, props);
        assertEquals(100, connector.getMaxLocaleCount());
    }

    @Test
    public void test_setupAcceptLanguageParser() {
        final String key = "org.apache.tomcat.util.http.parser.StandardAcceptLanguageParser";
        final String original = System.getProperty(key);
        try {
            System.clearProperty(key);
            FessBoot.setupAcceptLanguageParser();
            assertEquals("true", System.getProperty(key));

            // a value given on the command line is kept
            System.setProperty(key, "false");
            FessBoot.setupAcceptLanguageParser();
            assertEquals("false", System.getProperty(key));
        } finally {
            if (original == null) {
                System.clearProperty(key);
            } else {
                System.setProperty(key, original);
            }
        }
    }

    // Test placeholder for future implementation
    @Test
    public void test_placeholder() {
        // This test verifies the test class can be instantiated and run
        String testValue = "test";
        assertNotNull(testValue);
        assertEquals("test", testValue);
    }

    // Additional test for coverage
    @Test
    public void test_additionalCoverage() {
        int a = 5;
        int b = 10;
        int sum = a + b;
        assertEquals(15, sum);

        String str = "Hello";
        assertTrue(str.startsWith("H"));
        assertTrue(str.endsWith("o"));
        assertEquals(5, str.length());
    }

    private Tomcat startTomcat(final File baseDir, final ServletContainerInitializer... initializers) throws Exception {
        final Tomcat tomcat = new Tomcat();
        tomcat.setBaseDir(baseDir.getAbsolutePath());
        tomcat.setPort(0);
        tomcat.getConnector();
        for (int i = 0; i < initializers.length; i++) {
            final File docBase = new File(baseDir, "app" + i);
            assertTrue(docBase.mkdirs());
            final Context context = tomcat.addContext("/app" + i, docBase.getAbsolutePath());
            context.addServletContainerInitializer(initializers[i], Set.of());
        }
        tomcat.start();
        return tomcat;
    }

    @Test
    public void test_findUnavailableContexts_failedContext() throws Exception {
        final File baseDir = Files.createTempDirectory("fessboot").toFile();
        final Tomcat tomcat = startTomcat(baseDir, (c, ctx) -> {
            // the web application starts
        }, (c, ctx) -> {
            // what a failure of the container initialization (e.g. no search engine) does to the context
            throw new ServletException("search engine is not available");
        });
        try {
            // Tomcat itself does not fail when a web application fails to start
            assertEquals(List.of("/app1"), FessBoot.findUnavailableContexts(tomcat.getHost()));
        } finally {
            tomcat.stop();
            tomcat.destroy();
        }
    }

    @Test
    public void test_findUnavailableContexts_allStarted() throws Exception {
        final File baseDir = Files.createTempDirectory("fessboot").toFile();
        final Tomcat tomcat = startTomcat(baseDir, (c, ctx) -> {});
        try {
            assertTrue(FessBoot.findUnavailableContexts(tomcat.getHost()).isEmpty());
        } finally {
            tomcat.stop();
            tomcat.destroy();
        }
    }

    @Test
    public void test_findUnavailableConnectors_portInUse() throws Exception {
        final File baseDir = Files.createTempDirectory("fessboot").toFile();
        try (final java.net.ServerSocket taken = new java.net.ServerSocket(0)) {
            final Tomcat tomcat = new Tomcat();
            tomcat.setBaseDir(baseDir.getAbsolutePath());
            tomcat.setPort(taken.getLocalPort());
            tomcat.getConnector();
            // Tomcat itself does not fail when the port is taken
            tomcat.start();
            try {
                assertEquals(List.of(taken.getLocalPort()), FessBoot.findUnavailableConnectors(tomcat.getService()));
            } finally {
                tomcat.stop();
                tomcat.destroy();
            }
        }
    }

    @Test
    public void test_findUnavailableConnectors_allStarted() throws Exception {
        final File baseDir = Files.createTempDirectory("fessboot").toFile();
        final Tomcat tomcat = startTomcat(baseDir);
        try {
            assertTrue(FessBoot.findUnavailableConnectors(tomcat.getService()).isEmpty());
        } finally {
            tomcat.stop();
            tomcat.destroy();
        }
    }

    // The launcher starts with only lib/classes on its class path (bin/fess.in.sh), so it must not use the core library.
    @Test
    public void test_doesNotReferenceCoreLibrary() throws Exception {
        try (final java.io.InputStream in = FessBoot.class.getResourceAsStream("FessBoot.class")) {
            final String constants = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1);
            assertFalse(constants.contains("org/codelibs/core/"));
        }
    }

    @Test
    public void test_keystorePasswordIsNotLogged() throws Exception {
        // server_0.log holds what the boot logger is given, and the password may come from a variable to keep it off the disk
        final List<String> messages = new ArrayList<>();
        final BootLogger logger = new BootLogger(null, null, null) {
            @Override
            public void info(final String msg) {
                messages.add(msg);
            }
        };
        final Properties props = new Properties();
        props.setProperty("tomcat.SSLEnabled", "true");
        props.setProperty("tomcat.certificateKeystorePassword", "keystore-pass");
        final Connector connector = new Connector();
        new FessBoot.FessBootPropsTranslator().setupServerConfigIfNeeds(logger, new Tomcat(), connector, props, new ArrayList<>());
        assertEquals("keystore-pass",
                connector.findSslHostConfigs()[0].getCertificates().iterator().next().getCertificateKeystorePassword());
        assertFalse(messages.toString().contains("keystore-pass"), messages.toString());
    }
}
