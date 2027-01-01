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
package org.codelibs.fess.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.RollingFileAppender;
import org.apache.logging.log4j.jul.LevelTranslator;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Checks the shipped {@code log4j2.xml} files: the levels and the masking that keep credentials and request bodies out
 * of the application log and the
 * logs of the crawler, suggest, thumbnail and chunk processes however verbose the log level is set, and the line format
 * of the chat and LLM log.
 */
public class ShippedLog4j2ConfigTest {

    private static final String[] CHILD_PROCESSES = { "crawler", "suggest", "thumbnail", "chunk" };

    private static String levelOf(final String loggerName) throws Exception {
        final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        try (InputStream in = ShippedLog4j2ConfigTest.class.getResourceAsStream("/log4j2.xml")) {
            assertNotNull(in, "log4j2.xml is on the class path");
            final NodeList loggers = factory.newDocumentBuilder().parse(in).getElementsByTagName("Logger");
            for (int i = 0; i < loggers.getLength(); i++) {
                final Element logger = (Element) loggers.item(i);
                if (loggerName.equals(logger.getAttribute("name"))) {
                    return logger.getAttribute("level");
                }
            }
        }
        return null;
    }

    @Test
    public void test_requestLoggingFilterStaysAtWarn() throws Exception {
        // At debug LastaFlute's request log writes every header (Authorization included), the cookies,
        // the request parameters (the password typed into the login form) and the session attributes;
        // at info it writes the same dump for a request that ended as a client error. The org.lastaflute
        // logger follows ${log.level}, so the filter needs a level of its own, and it must not be below
        // warn: the default log level is warn, and a lower level would make the dump appear there.
        assertEquals("warn", levelOf("org.lastaflute.web.servlet.filter.RequestLoggingFilter"));
    }

    @Test
    public void test_curlBodyDumpStaysOffAtDebugInChildProcesses() throws Exception {
        // curl4j, the transport of the search engine client, writes every request and response body with
        // java.util.logging at FINE: the documents stored and read, such as a crawl queue entry or a failure URL
        // with the user:password@ of the URL. A child process routes java.util.logging to Log4j, where FINE is DEBUG,
        // and a job run at debug sets every logger the configuration does not pin to debug.
        assertEquals(Level.DEBUG, LevelTranslator.toLevel(java.util.logging.Level.FINE));
        for (final String process : CHILD_PROCESSES) {
            runAtDebug(childConfig(process), (context, logDir) -> {
                assertTrue(context.getLogger("org.codelibs.fess.Test").isDebugEnabled(), process + " runs at debug");
                assertFalse(context.getLogger("org.codelibs.curl.CurlRequest").isDebugEnabled(), process);
                assertTrue(context.getLogger("org.codelibs.curl.CurlRequest").isWarnEnabled(), process);
            });
        }
    }

    @Test
    public void test_googleHttpClientBodyDumpStaysOffAtDebugInChildProcesses() throws Exception {
        // google-http-client, used for Google APIs such as Drive and Cloud Storage, writes request and response
        // bodies with java.util.logging at CONFIG
        final Level config = LevelTranslator.toLevel(java.util.logging.Level.CONFIG);
        for (final String process : CHILD_PROCESSES) {
            runAtDebug(childConfig(process), (context, logDir) -> {
                final org.apache.logging.log4j.core.Logger logger = context.getLogger("com.google.api.client.http.HttpTransport");
                assertFalse(logger.isEnabled(config), process);
                assertTrue(logger.isWarnEnabled(), process);
            });
        }
    }

    @Test
    public void test_httpClientWireLogStaysOffAtDebug() throws Exception {
        // the wire logger of HttpClient writes the request and response bodies: the login form that the form
        // authentication posts, the pages that are crawled, what is sent to an LLM
        for (final File config : allConfigs()) {
            runAtDebug(config, (context, logDir) -> {
                for (final String name : new String[] { "org.apache.hc.client5.http.wire", "org.apache.http.wire" }) {
                    assertFalse(context.getLogger(name).isDebugEnabled(), config + " " + name);
                }
                for (final String name : new String[] { "org.apache.hc.client5.http.headers", "org.apache.http.headers" }) {
                    assertTrue(context.getLogger(name).isDebugEnabled(), config + " " + name);
                }
            });
        }
    }

    @Test
    public void test_httpClientCredentialsAreMaskedAtDebug() throws Exception {
        for (final File config : allConfigs()) {
            runAtDebug(config, (context, logDir) -> {
                for (final String name : new String[] { "org.apache.hc.client5.http.headers", "org.apache.http.headers" }) {
                    context.getLogger(name).debug("http-outgoing-0 >> Authorization: Basic secret1");
                    context.getLogger(name).debug("http-outgoing-0 >> x-api-key: secret2");
                    context.getLogger(name).debug("http-outgoing-0 >> Cookie: sessid=secret3");
                }
                context.getLogger("org.apache.hc.client5.http.protocol.ResponseProcessCookies")
                        .debug("Cookie accepted [sessid=\"secret4\", domain:localhost, path:/, expiry:null]");
                context.getLogger("org.apache.http.client.protocol.ResponseProcessCookies")
                        .debug("Cookie accepted [sessid=\"secret5\", version:0, domain:localhost, path:/, expiry:null]");
                context.getLogger("org.apache.hc.client5.http.protocol.RequestAddCookies")
                        .debug("Cookie [name: sessid; value: secret6; domain: localhost; path: /; expiry: null] match [localhost]");
                context.getLogger("org.apache.http.client.protocol.RequestAddCookies")
                        .debug("Cookie [version: 0][name: sessid][value: secret7][domain: localhost][path: /] match [localhost]");

                context.stop();
                final String log = Files.readString(logDir.resolve("fess.log"));
                assertTrue(log.contains("Authorization: Basic ****"), config + "\n" + log);
                assertTrue(log.contains("x-api-key: ****"), config + "\n" + log);
                assertFalse(log.contains("secret"), config + "\n" + log);
            });
        }
    }

    @Test
    public void test_llmLogKeepsOneMessageOnOneLine() throws Exception {
        // a chat or LLM message holds text from a user or a provider, whose line breaks must not start new log lines
        runAtDebug(new File("src/main/resources/log4j2.xml"), (context, logDir) -> {
            final String[] names = { "org.codelibs.fess.chat.ChatClient", "org.codelibs.fess.llm.AbstractLlmClient",
                    "org.codelibs.fess.app.web.chat.ChatAction" };
            for (final String name : names) {
                context.getLogger(name).warn("userMessage={}", "first\r\nsecond\nthird\rfourth");
            }
            context.getLogger(names[0]).warn("failed", new IllegalStateException("cause"));

            context.stop();
            final List<String> lines = Files.readAllLines(logDir.resolve("fess-llm.log"));
            final String log = String.join("\n", lines);
            for (int i = 0; i < names.length; i++) {
                assertTrue(lines.get(i).endsWith(" userMessage=first\\r\\nsecond\\nthird\\rfourth"), log);
            }
            // the stack trace still follows its message on lines of its own
            assertTrue(lines.get(names.length).endsWith(" failed"), log);
            assertEquals("java.lang.IllegalStateException: cause", lines.get(names.length + 1), log);
            assertTrue(lines.get(names.length + 2).startsWith("\tat "), log);
        });
    }

    @Test
    public void test_oldRotatedUrlLogsAreDeletedUnderAnyLogName() throws Exception {
        // the crawler writes fess-urls.log under that name whatever the log name (APP_NAME) is, and has no retention of
        // its own: the web application log deletes its rotated files
        runAtDebug(new File("src/main/resources/log4j2.xml"), "intra", (context, logDir) -> {
            final FileTime old = FileTime.from(Instant.now().minus(Duration.ofDays(91)));
            final Path oldAppLog = Files.createFile(logDir.resolve("intra_20000101-1.log.gz"));
            final Path oldUrlLog = Files.createFile(logDir.resolve("fess-urls_20000101-1.log.gz"));
            final Path oldOtherLog = Files.createFile(logDir.resolve("other_20000101-1.log.gz"));
            final Path newUrlLog = Files.createFile(logDir.resolve("fess-urls_20000102-1.log.gz"));
            for (final Path path : List.of(oldAppLog, oldUrlLog, oldOtherLog)) {
                Files.setLastModifiedTime(path, old);
            }
            context.getLogger("org.codelibs.fess.Any").warn("message");

            final RollingFileAppender appender = context.getConfiguration().getAppender("AppFile");
            appender.getManager().rollover();
            // waits for the deletion, which runs after the rollover
            context.stop(30, TimeUnit.SECONDS);

            assertFalse(Files.exists(oldAppLog), "old application log");
            assertFalse(Files.exists(oldUrlLog), "old URL log");
            assertTrue(Files.exists(oldOtherLog), "a file of another program");
            assertTrue(Files.exists(newUrlLog), "URL log within the retention period");
        });
    }

    private static File childConfig(final String process) {
        return new File("src/main/webapp/WEB-INF/env/" + process + "/resources/log4j2.xml");
    }

    private static List<File> allConfigs() {
        final List<File> configs = new ArrayList<>();
        configs.add(new File("src/main/resources/log4j2.xml"));
        for (final String process : CHILD_PROCESSES) {
            configs.add(childConfig(process));
        }
        return configs;
    }

    private interface ContextCheck {
        void accept(LoggerContext context, Path logDir) throws Exception;
    }

    private static void runAtDebug(final File config, final ContextCheck check) throws Exception {
        runAtDebug(config, "fess", check);
    }

    private static void runAtDebug(final File config, final String logName, final ContextCheck check) throws Exception {
        assertTrue(config.isFile(), config.getPath());
        final Path logDir = Files.createTempDirectory("log4j2-config");
        final String oldLogLevel = System.getProperty("fess.log.level");
        final String oldLogPath = System.getProperty("fess.log.path");
        final String oldLogName = System.getProperty("fess.log.name");
        System.setProperty("fess.log.level", "debug");
        System.setProperty("fess.log.path", logDir.toString());
        System.setProperty("fess.log.name", logName);
        try {
            final LoggerContext context = new LoggerContext(config.getPath(), null, config.toURI());
            try {
                context.start();
                check.accept(context, logDir);
            } finally {
                context.stop();
            }
        } finally {
            restoreProperty("fess.log.level", oldLogLevel);
            restoreProperty("fess.log.path", oldLogPath);
            restoreProperty("fess.log.name", oldLogName);
            try (var files = Files.walk(logDir)) {
                files.sorted((a, b) -> b.compareTo(a)).forEach(f -> f.toFile().delete());
            }
        }
    }

    private static void restoreProperty(final String key, final String value) {
        if (value == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, value);
        }
    }
}
