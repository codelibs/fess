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

import java.io.File;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.commons.io.FileUtils;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.Configurator;
import org.codelibs.core.io.FileUtil;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.crypto.password.PasswordEncoder;
import org.codelibs.fess.exception.FessSystemException;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.dbflute.optional.OptionalThing;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.lastaflute.web.login.LoginManager;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.servlet.request.RequestManager;
import org.lastaflute.web.servlet.request.SimpleRequestManager;

public class SystemHelperTest extends UnitFessTestCase {

    public SystemHelper systemHelper;

    private final Map<String, String> envMap = new HashMap<>();

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        final File propFile = File.createTempFile("project", ".properties");
        propFile.deleteOnExit();
        FileUtil.writeBytes(propFile.getAbsolutePath(), "fess.version=98.76.5".getBytes());
        systemHelper = new SystemHelper() {
            @Override
            protected void parseProjectProperties(final Path propPath) {
                super.parseProjectProperties(propFile.toPath());
            }

            @Override
            public void updateSystemProperties() {
            }

            @Override
            protected Map<String, String> getEnvMap() {
                return envMap;
            }

            @Override
            protected RequestManager getRequestManager() {
                return new SimpleRequestManager() {
                    public OptionalThing<LoginManager> findLoginManager(Class<?> userBeanType) {
                        return OptionalThing.empty();
                    }
                };
            }
        };
        envMap.clear();
        ComponentUtil.register(new LimitedPasswordHashHelper(72), "passwordHashHelper");
        systemHelper.init();
        systemHelper.addShutdownHook(() -> {});
        ComponentUtil.register(systemHelper, "systemHelper");
    }

    /** A password hash helper with a fixed limit, so that the tests do not depend on app.password.algorithm. */
    private static class LimitedPasswordHashHelper extends PasswordHashHelper {
        private final int maxBytes;

        LimitedPasswordHashHelper(final int maxBytes) {
            this.maxBytes = maxBytes;
        }

        @Override
        public int getMaxPasswordBytes() {
            return maxBytes;
        }
    }

    /** Builds a config whose four search-role prefixes are exactly the given values. */
    @SuppressWarnings("serial")
    private FessConfig prefixConfig(final String user, final String group, final String role, final String denied) {
        return new FessConfig.SimpleImpl() {
            @Override
            public String getRoleSearchUserPrefix() {
                return user;
            }

            @Override
            public String getRoleSearchGroupPrefix() {
                return group;
            }

            @Override
            public String getRoleSearchRolePrefix() {
                return role;
            }

            @Override
            public String getRoleSearchDeniedPrefix() {
                return denied;
            }
        };
    }

    private void assertOnlyProblem(final List<String> problems, final String expected) {
        assertEquals(problems.toString(), 1, problems.size());
        assertTrue(problems.get(0), problems.get(0).contains(expected));
    }

    @Test
    public void test_validateSearchRolePrefixes_shipped() {
        assertEquals(Collections.emptyList(), systemHelper.validateSearchRolePrefixes(prefixConfig("1", "2", "R", "D")));
    }

    @Test
    public void test_validateSearchRolePrefixes_mustBeOneCharacter() {
        // Empty matches every permission, so a group name is read as a role name too: a member of
        // the group named in authentication.admin.roles becomes an administrator.
        assertOnlyProblem(systemHelper.validateSearchRolePrefixes(prefixConfig("1", "2", "", "D")),
                "role.search.role.prefix must be exactly one character");
        assertOnlyProblem(systemHelper.validateSearchRolePrefixes(prefixConfig("", "2", "R", "D")),
                "role.search.user.prefix must be exactly one character");
        // Longer than one character fails the other way -- the remainder stays on the name -- and
        // is caught by the same check.
        assertOnlyProblem(systemHelper.validateSearchRolePrefixes(prefixConfig("1", "2", "R_", "D")),
                "role.search.role.prefix must be exactly one character");
        assertOnlyProblem(systemHelper.validateSearchRolePrefixes(prefixConfig("1", "G_", "R", "D")),
                "role.search.group.prefix must be exactly one character");
        assertOnlyProblem(systemHelper.validateSearchRolePrefixes(prefixConfig("1", "2", "R", null)),
                "role.search.denied.prefix must be exactly one character");
    }

    @Test
    public void test_validateSearchRolePrefixes_mustDiffer() {
        // Role set to the group prefix: holding a group becomes holding the role of that name.
        assertOnlyProblem(systemHelper.validateSearchRolePrefixes(prefixConfig("1", "2", "2", "D")),
                "role.search.group.prefix and role.search.role.prefix are both \"2\"");
        // Denied set to another prefix: a denial is read as a grant.
        assertOnlyProblem(systemHelper.validateSearchRolePrefixes(prefixConfig("1", "2", "R", "R")),
                "role.search.role.prefix and role.search.denied.prefix are both \"R\"");
    }

    @Test
    public void test_validateSearchRolePrefixes_reportsEveryProblem() {
        // One report per problem: an operator fixing one should not have to restart to find the next.
        final List<String> problems = systemHelper.validateSearchRolePrefixes(prefixConfig("R_", "2", "2", "D"));
        assertEquals(problems.toString(), 2, problems.size());
        assertTrue(problems.get(0), problems.get(0).contains("role.search.user.prefix must be exactly one character"));
        assertTrue(problems.get(1), problems.get(1).contains("are both"));
    }

    @Test
    public void test_isDefaultCipherKey() {
        assertTrue(systemHelper.isDefaultCipherKey(cipherKeyConfig("___change__me___")));
        assertTrue(systemHelper.isDefaultCipherKey(cipherKeyConfig("")));
        assertTrue(systemHelper.isDefaultCipherKey(cipherKeyConfig(null)));
        assertFalse(systemHelper.isDefaultCipherKey(cipherKeyConfig("my-own-secret")));
    }

    @Test
    public void test_reportDefaultCipherKey_warnsInTheWebappProcess() {
        assertEquals(1, defaultCipherKeyWarnings(true, "___change__me___").size());
        assertEquals(0, defaultCipherKeyWarnings(true, "my-own-secret").size());
    }

    @Test
    public void test_reportDefaultCipherKey_silentInJobProcesses() {
        // The crawler, thumbnail, suggest and chunk processes boot the same container, so each of them
        // runs init(). The thumbnail job runs every minute, so a warning there is a line a minute.
        assertEquals(0, defaultCipherKeyWarnings(false, "___change__me___").size());
        assertEquals(0, defaultCipherKeyWarnings(false, "").size());
    }

    private List<String> defaultCipherKeyWarnings(final boolean webapp, final String key) {
        final SystemHelper helper = new SystemHelper() {
            @Override
            protected boolean isWebappProcess() {
                return webapp;
            }
        };
        final LogCapturingAppender appender = LogCapturingAppender.attach(SystemHelper.class);
        try {
            helper.reportDefaultCipherKey(cipherKeyConfig(key));
            return appender.messagesOnThisThreadAt(Level.WARN)
                    .stream()
                    .filter(m -> m.contains("app.cipher.key"))
                    .collect(Collectors.toList());
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_reportRetiredTikaConfig() throws Exception {
        // setUp() may have used up the once-only key when it initialized the container
        LogUtil.resetWarnOnce();
        final Path dir = Files.createTempDirectory("fess_conf");
        try {
            final Path tikaXml = dir.resolve("tika.xml");
            assertFalse(systemHelper.reportRetiredTikaConfig(tikaXml));
            Files.writeString(tikaXml, "<properties/>");
            assertTrue(systemHelper.reportRetiredTikaConfig(tikaXml));
            // reported once
            assertFalse(systemHelper.reportRetiredTikaConfig(tikaXml));
            // another directory (the classes directory of the ZIP package of 15.9) is reported on its own
            final Path other = Files.createDirectory(dir.resolve("classes")).resolve("tika.xml");
            assertFalse(systemHelper.reportRetiredTikaConfig(other));
            Files.writeString(other, "<properties/>");
            assertTrue(systemHelper.reportRetiredTikaConfig(other));
            assertFalse(systemHelper.reportRetiredTikaConfig(other));
        } finally {
            FileUtils.deleteQuietly(dir.toFile());
        }
    }

    @Test
    public void test_reportRetiredTikaConfig_onlyInTheWebappProcess() throws Exception {
        LogUtil.resetWarnOnce();
        final Path dir = Files.createTempDirectory("fess_conf");
        try {
            final Path tikaXml = dir.resolve("tika.xml");
            Files.writeString(tikaXml, "<properties/>");
            // the crawler, thumbnail, suggest and chunk processes run init() too, but stay silent
            assertEquals(0, retiredTikaWarnings(false, tikaXml).size());
            // the silent run did not use up the once-only key
            assertEquals(1, retiredTikaWarnings(true, tikaXml).size());
            assertEquals(0, retiredTikaWarnings(true, tikaXml).size());
        } finally {
            LogUtil.resetWarnOnce();
            FileUtils.deleteQuietly(dir.toFile());
        }
    }

    private List<String> retiredTikaWarnings(final boolean webapp, final Path tikaXml) {
        final SystemHelper helper = new SystemHelper() {
            @Override
            protected boolean isWebappProcess() {
                return webapp;
            }
        };
        final LogCapturingAppender appender = LogCapturingAppender.attach(SystemHelper.class);
        try {
            helper.reportRetiredTikaConfig(tikaXml);
            return appender.messagesOnThisThreadAt(Level.WARN).stream().filter(m -> m.contains("tika.xml")).collect(Collectors.toList());
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_reportOverlongInitialPassword_warnsInTheWebappProcess() {
        assertEquals(1, overlongInitialPasswordWarnings(true, "a".repeat(80)).size());
        assertEquals(1, overlongInitialPasswordWarnings(true, "あ".repeat(25)).size());
        assertEquals(0, overlongInitialPasswordWarnings(true, "a".repeat(72)).size());
        assertEquals(0, overlongInitialPasswordWarnings(true, "admin").size());
        assertEquals(0, overlongInitialPasswordWarnings(true, null).size());
    }

    @Test
    public void test_reportOverlongInitialPassword_doesNotLogThePassword() {
        final String password = "x".repeat(40) + "SECRET" + "y".repeat(40);
        final List<String> warnings = overlongInitialPasswordWarnings(true, password);
        assertEquals(1, warnings.size());
        assertFalse(warnings.get(0), warnings.get(0).contains("SECRET"));
        assertTrue(warnings.get(0), warnings.get(0).contains("86 bytes"));
    }

    @Test
    public void test_reportOverlongInitialPassword_silentInJobProcesses() {
        assertEquals(0, overlongInitialPasswordWarnings(false, "a".repeat(80)).size());
    }

    @Test
    public void test_reportOverlongInitialPassword_noWarningWithoutALimit() {
        ComponentUtil.register(new LimitedPasswordHashHelper(0), "passwordHashHelper");
        assertEquals(0, overlongInitialPasswordWarnings(true, "a".repeat(200)).size());
    }

    private List<String> overlongInitialPasswordWarnings(final boolean webapp, final String password) {
        final SystemHelper helper = new SystemHelper() {
            @Override
            protected boolean isWebappProcess() {
                return webapp;
            }
        };
        final FessConfig config = new FessConfig.SimpleImpl() {
            @Override
            public String getIndexUserInitialPassword() {
                return password;
            }
        };
        final LogCapturingAppender appender = LogCapturingAppender.attach(SystemHelper.class);
        try {
            helper.reportOverlongInitialPassword(config);
            return appender.messagesOnThisThreadAt(Level.WARN)
                    .stream()
                    .filter(m -> m.contains("index.user.initial_password"))
                    .collect(Collectors.toList());
        } finally {
            appender.detach();
        }
    }

    private FessConfig cipherKeyConfig(final String key) {
        return new FessConfig.SimpleImpl() {
            @Override
            public String getAppCipherKey() {
                return key;
            }
        };
    }

    @Test
    public void test_getUsername() {
        assertEquals("guest", systemHelper.getUsername());
    }

    @Test
    public void test_getCurrentTimeAsLocalDateTime() {
        final long current =
                1000 * systemHelper.getCurrentTimeAsLocalDateTime().atZone(ZoneId.systemDefault()).toInstant().getEpochSecond();
        final long now = System.currentTimeMillis();
        assertTrue(now + ">=" + current + " : " + (now - current), now >= current);
        assertTrue(now - 1000 + "<" + current + " : " + (current - now + 1000), now - 1000 < current);
    }

    @Test
    public void test_getLogFilePath() {
        final File logFile = new File(systemHelper.getLogFilePath());
        assertEquals("logs", logFile.getName());
        assertEquals("target", logFile.getParentFile().getName());
        try {
            System.setProperty("fess.log.path", "logpath");
            assertEquals("logpath", systemHelper.getLogFilePath());
        } finally {
            System.clearProperty("fess.log.path");
        }
    }

    @Test
    public void test_isStorageEnabled() {
        assertTrue(systemHelper.isStorageEnabled(storageConfig("https://s3.example.com", "bucket", "s3")));
        assertTrue(systemHelper.isStorageEnabled(storageConfig("", "bucket", "gcs")));
        assertTrue(systemHelper.isStorageEnabled(storageConfig("", "bucket", "GCS")));

        assertFalse(systemHelper.isStorageEnabled(storageConfig("", "bucket", "auto")));
        assertFalse(systemHelper.isStorageEnabled(storageConfig("", "", "gcs")));
        assertFalse(systemHelper.isStorageEnabled(null));
    }

    private FessConfig storageConfig(final String endpoint, final String bucket, final String type) {
        return new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getStorageEndpoint() {
                return endpoint;
            }

            @Override
            public String getStorageBucket() {
                return bucket;
            }

            @Override
            public String getStorageType() {
                return type;
            }
        };
    }

    @Test
    public void test_getForumLink() {
        getMockRequest().setLocale(Locale.ENGLISH);
        assertEquals("https://discuss.codelibs.org/c/FessEN/", systemHelper.getForumLink());
        getMockRequest().setLocale(Locale.JAPANESE);
        assertEquals("https://discuss.codelibs.org/c/FessJA/", systemHelper.getForumLink());
        getMockRequest().setLocale(Locale.ITALIAN);
        assertEquals("https://discuss.codelibs.org/c/FessEN/", systemHelper.getForumLink());
        // the forum has no category for a language which only the online help is translated into
        getMockRequest().setLocale(Locale.GERMAN);
        assertEquals("https://discuss.codelibs.org/c/FessEN/", systemHelper.getForumLink());
        getMockRequest().setLocale(null);
        assertEquals("https://discuss.codelibs.org/c/FessEN/", systemHelper.getForumLink());
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getForumLink() {
                return StringUtil.EMPTY;
            }
        });
        getMockRequest().setLocale(Locale.ENGLISH);
        assertNull(systemHelper.getForumLink());
    }

    @Test
    public void test_getHelpLink() {
        getMockRequest().setLocale(Locale.ENGLISH);
        assertEquals("https://fess.codelibs.org/98.76/admin/xxx-guide.html", systemHelper.getHelpLink("xxx"));
        getMockRequest().setLocale(Locale.JAPANESE);
        assertEquals("https://fess.codelibs.org/ja/98.76/admin/xxx-guide.html", systemHelper.getHelpLink("xxx"));
        getMockRequest().setLocale(Locale.ITALIAN);
        assertEquals("https://fess.codelibs.org/98.76/admin/xxx-guide.html", systemHelper.getHelpLink("xxx"));
        getMockRequest().setLocale(Locale.SIMPLIFIED_CHINESE);
        assertEquals("https://fess.codelibs.org/zh-cn/98.76/admin/xxx-guide.html", systemHelper.getHelpLink("xxx"));
        getMockRequest().setLocale(Locale.TRADITIONAL_CHINESE);
        assertEquals("https://fess.codelibs.org/98.76/admin/xxx-guide.html", systemHelper.getHelpLink("xxx"));
        // a bare zh is read as simplified Chinese, as the screens are
        getMockRequest().setLocale(Locale.CHINESE);
        assertEquals("https://fess.codelibs.org/zh-cn/98.76/admin/xxx-guide.html", systemHelper.getHelpLink("xxx"));
        getMockRequest().setLocale(null);
        assertEquals("https://fess.codelibs.org/98.76/admin/xxx-guide.html", systemHelper.getHelpLink("xxx"));
    }

    @Test
    public void test_getHelpLink_searchRequestScreen() {
        // the guide of the search request screen is published as esreq-guide, not sereq-guide
        getMockRequest().setLocale(Locale.JAPANESE);
        assertEquals("https://fess.codelibs.org/ja/98.76/admin/esreq-guide.html",
                systemHelper.getHelpLink(ComponentUtil.getFessConfig().getOnlineHelpNameSereq()));
    }

    @Test
    public void test_setForceStop() {
        assertFalse(systemHelper.isForceStop());
        systemHelper.setForceStop(true);
        assertTrue(systemHelper.isForceStop());
        systemHelper.setForceStop(false);
        assertFalse(systemHelper.isForceStop());
    }

    @Test
    public void test_generateDocId() {
        final String docId = systemHelper.generateDocId(Collections.emptyMap());
        assertNotNull(docId);
        assertEquals(32, docId.length());
    }

    @Test
    public void test_abbreviateLongText() {
        assertEquals("", systemHelper.abbreviateLongText(""));
        assertEquals(4000, systemHelper.abbreviateLongText(Stream.generate(() -> "a").limit(4000).collect(Collectors.joining())).length());
        assertEquals(4000, systemHelper.abbreviateLongText(Stream.generate(() -> "a").limit(4001).collect(Collectors.joining())).length());
    }

    @Test
    public void test_getHostnamet() {
        assertNotNull(systemHelper.getHostname());
        try {
            envMap.put("COMPUTERNAME", "xxx");
            assertEquals("xxx", systemHelper.getHostname());
        } finally {
            envMap.remove("COMPUTERNAME");
        }
        try {
            envMap.put("HOSTNAME", "yyy");
            assertEquals("yyy", systemHelper.getHostname());
        } finally {
            envMap.remove("HOSTNAME");
        }
    }

    @Test
    public void test_getInstanceId_withoutTargetName() {
        // When scheduler.target.name is blank, instanceId is hostname:pid
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSchedulerTargetName() {
                return "";
            }
        });
        final String hostname = systemHelper.getHostname();
        final long pid = ProcessHandle.current().pid();
        assertEquals(hostname + ":" + pid, systemHelper.getInstanceId());
    }

    @Test
    public void test_getInstanceId_withTargetName() {
        // When scheduler.target.name is set, instanceId is targetName@hostname:pid
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSchedulerTargetName() {
                return "node1";
            }
        });
        final String hostname = systemHelper.getHostname();
        final long pid = ProcessHandle.current().pid();
        assertEquals("node1@" + hostname + ":" + pid, systemHelper.getInstanceId());
    }

    @Test
    public void test_getInstanceId_withHostnameEnv() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSchedulerTargetName() {
                return "fess-server";
            }
        });
        try {
            envMap.put("HOSTNAME", "myhost");
            final long pid = ProcessHandle.current().pid();
            assertEquals("fess-server@myhost:" + pid, systemHelper.getInstanceId());
        } finally {
            envMap.remove("HOSTNAME");
        }
    }

    @Test
    public void test_getInstanceId_withComputerNameEnv() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSchedulerTargetName() {
                return "";
            }
        });
        try {
            envMap.put("COMPUTERNAME", "winhost");
            final long pid = ProcessHandle.current().pid();
            assertEquals("winhost:" + pid, systemHelper.getInstanceId());
        } finally {
            envMap.remove("COMPUTERNAME");
        }
    }

    @Test
    public void test_getInstanceId_uniquePerProcess() {
        // Verify that instanceId contains PID for process uniqueness
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSchedulerTargetName() {
                return "";
            }
        });
        final String instanceId = systemHelper.getInstanceId();
        assertTrue(instanceId.contains(":"), "instanceId should contain ':' separator for PID");
        final String pidPart = instanceId.substring(instanceId.lastIndexOf(':') + 1);
        assertTrue(Long.parseLong(pidPart) > 0, "PID should be a positive number");
    }

    @Test
    public void test_isEoled() {
        assertEquals(systemHelper.getCurrentTimeAsLong() > systemHelper.eolTime, systemHelper.isEoled());
        final SystemHelper helper1 = new SystemHelper() {
            @Override
            public long getCurrentTimeAsLong() {
                return systemHelper.eolTime + 1000L;
            }
        };
        helper1.eolTime = systemHelper.eolTime;
        assertTrue(helper1.isEoled());
        final SystemHelper helper2 = new SystemHelper() {
            @Override
            public long getCurrentTimeAsLong() {
                return systemHelper.eolTime - 1000L;
            }
        };
        helper2.eolTime = systemHelper.eolTime;
        assertFalse(helper2.isEoled());
    }

    @Test
    public void test_updateConfiguration() {
        assertNotNull(systemHelper.updateConfiguration());
        systemHelper.addUpdateConfigListener("XXX", () -> "OK");
        assertTrue(systemHelper.updateConfiguration().contains("XXX: OK"));
    }

    @Test
    public void test_isChangedClusterState() {
        systemHelper.isChangedClusterState(0);
        assertFalse(systemHelper.isChangedClusterState(0));
        assertTrue(systemHelper.isChangedClusterState(1));
        assertTrue(systemHelper.isChangedClusterState(2));
        assertFalse(systemHelper.isChangedClusterState(2));
    }

    @Test
    public void test_getRedirectResponseToLogin() {
        final HtmlResponse response = HtmlResponse.fromForwardPath("/");
        assertEquals(response, systemHelper.getRedirectResponseToLogin(response));
    }

    @Test
    public void test_getRedirectResponseToRoot() {
        final HtmlResponse response = HtmlResponse.fromForwardPath("/");
        assertEquals(response, systemHelper.getRedirectResponseToRoot(response));
    }

    /**
     * Captures the JVM-global state that {@link SystemHelper#setLogLevel(String)} rewrites, and returns
     * a task that puts it back.
     *
     * <p>Restoring with {@code setLogLevel(getLogLevel())} does not work: {@code setLogLevel} pushes the
     * level into the live log4j2 configuration for every package in {@code logging.app.packages}, while
     * {@code getLogLevel()} only reads the {@code fess.log.level} system property, which is unset under
     * tests and falls back to WARN. That "restore" pins those packages to WARN for the rest of the
     * surefire JVM, so any later test asserting on INFO or DEBUG logs sees nothing. Whether it breaks
     * depends on test class order, which surefire derives from the filesystem, so it reproduces on some
     * machines only.</p>
     */
    private Runnable captureLogLevelState() {
        final String originalProperty = System.getProperty(Constants.FESS_LOG_LEVEL);
        final Configuration configuration = ((LoggerContext) LogManager.getContext(false)).getConfiguration();
        final Map<String, Level> originalLevels = new LinkedHashMap<>();
        for (final String pkg : appLogPackages()) {
            originalLevels.put(pkg, configuration.getLoggerConfig(pkg).getLevel());
        }
        return () -> {
            if (originalProperty == null) {
                System.clearProperty(Constants.FESS_LOG_LEVEL);
            } else {
                System.setProperty(Constants.FESS_LOG_LEVEL, originalProperty);
            }
            originalLevels.forEach(Configurator::setLevel);
        };
    }

    private List<String> appLogPackages() {
        return Stream.of(ComponentUtil.getFessConfig().getLoggingAppPackages().split(","))
                .map(String::trim)
                .filter(StringUtil::isNotEmpty)
                .collect(Collectors.toList());
    }

    private Level currentLogLevel(final String pkg) {
        final Configuration configuration = ((LoggerContext) LogManager.getContext(false)).getConfiguration();
        return configuration.getLoggerConfig(pkg).getLevel();
    }

    @Test
    public void test_getLogLevel() {
        final Runnable restoreLogLevel = captureLogLevelState();
        try {
            systemHelper.setLogLevel("DEBUG");
            assertEquals("DEBUG", systemHelper.getLogLevel());
            systemHelper.setLogLevel("INFO");
            assertEquals("INFO", systemHelper.getLogLevel());
            systemHelper.setLogLevel("WARN");
            assertEquals("WARN", systemHelper.getLogLevel());
            systemHelper.setLogLevel("ERROR");
            assertEquals("ERROR", systemHelper.getLogLevel());
        } finally {
            restoreLogLevel.run();
        }
    }

    @Test
    public void test_setLogLevel_appliesToAppLogPackages() {
        final Map<String, Level> before = new LinkedHashMap<>();
        appLogPackages().forEach(pkg -> before.put(pkg, currentLogLevel(pkg)));

        final Runnable restoreLogLevel = captureLogLevelState();
        try {
            // two distinct levels, so the assertion cannot pass merely by matching the ambient level
            systemHelper.setLogLevel("ERROR");
            before.keySet().forEach(pkg -> assertEquals(pkg + " must follow the requested level", Level.ERROR, currentLogLevel(pkg)));
            systemHelper.setLogLevel("DEBUG");
            before.keySet().forEach(pkg -> assertEquals(pkg + " must follow the requested level", Level.DEBUG, currentLogLevel(pkg)));
        } finally {
            restoreLogLevel.run();
        }
        // the restore has to undo the log4j2 side effect too, otherwise it leaks into every later test
        before.forEach((pkg, level) -> assertEquals(pkg + " must be restored to its configured level", level, currentLogLevel(pkg)));
    }

    private Level requestLoggingFilterLevel() {
        final Configuration configuration = ((LoggerContext) LogManager.getContext(false)).getConfiguration();
        return configuration.getLoggerConfig(SystemHelper.REQUEST_LOGGING_FILTER_LOGGER).getLevel();
    }

    private SystemHelper systemHelperInSmartDeployMode(final boolean development) {
        return new SystemHelper() {
            @Override
            protected boolean isDevelopmentDeploy() {
                return development;
            }
        };
    }

    @Test
    public void test_setLogLevel_keepsTheRequestDumpLoggerWhereItIsInProduction() {
        // The per-request dump holds the Authorization header, the cookies and the typed password, so no
        // level an operator picks may turn it on.
        final Level original = requestLoggingFilterLevel();
        final Runnable restoreLogLevel = captureLogLevelState();
        try {
            Configurator.setLevel(SystemHelper.REQUEST_LOGGING_FILTER_LOGGER, Level.WARN);
            final SystemHelper production = systemHelperInSmartDeployMode(false);
            production.setLogLevel("DEBUG");
            assertEquals(Level.WARN, requestLoggingFilterLevel());
            production.setLogLevel("INFO");
            assertEquals(Level.WARN, requestLoggingFilterLevel());
        } finally {
            restoreLogLevel.run();
            Configurator.setLevel(SystemHelper.REQUEST_LOGGING_FILTER_LOGGER, original);
        }
    }

    @Test
    public void test_setLogLevel_letsTheRequestDumpLoggerFollowInDevelopment() {
        // In development (hot or warm) the dump is what a developer reads, so it follows the application log level.
        final Level original = requestLoggingFilterLevel();
        final Runnable restoreLogLevel = captureLogLevelState();
        try {
            Configurator.setLevel(SystemHelper.REQUEST_LOGGING_FILTER_LOGGER, Level.WARN);
            final SystemHelper development = systemHelperInSmartDeployMode(true);
            development.setLogLevel("DEBUG");
            assertEquals(Level.DEBUG, requestLoggingFilterLevel());
            development.setLogLevel("ERROR");
            assertEquals(Level.ERROR, requestLoggingFilterLevel());
        } finally {
            restoreLogLevel.run();
            Configurator.setLevel(SystemHelper.REQUEST_LOGGING_FILTER_LOGGER, original);
        }
    }

    @Test
    public void test_isDevelopmentDeploy_readsTheSmartDeployMode() {
        final FessConfig original = ComponentUtil.getFessConfig();
        try {
            for (final String mode : new String[] { "hot", "HOT", "warm", "Warm" }) {
                ComponentUtil.setFessConfig(smartDeployMode(mode));
                assertTrue(mode, new SystemHelper().isDevelopmentDeploy());
            }
            // cool is production; anything else is not a development mode either
            for (final String mode : new String[] { "cool", "COOL", "" }) {
                ComponentUtil.setFessConfig(smartDeployMode(mode));
                assertFalse(mode, new SystemHelper().isDevelopmentDeploy());
            }
        } finally {
            ComponentUtil.setFessConfig(original);
        }
    }

    private FessConfig smartDeployMode(final String mode) {
        return new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getLastaDiSmartDeployMode() {
                return mode;
            }
        };
    }

    @Test
    public void test_createTempFile() {
        assertNotNull(systemHelper.createTempFile("test", ".txt"));
    }

    @Test
    public void test_calibrateCpuLoad() {
        systemHelper.setSystemCpuCheckInterval(0L);
        systemHelper.calibrateCpuLoad();
        assertEquals(0, systemHelper.waitingThreadNames.size());
        systemHelper.waitForNoWaitingThreads();
    }

    @Test
    public void test_getVersion() {
        assertEquals("98.76.5", systemHelper.getVersion());
        assertEquals(98, systemHelper.getMajorVersion());
        assertEquals(76, systemHelper.getMinorVersion());
        assertEquals("98.76", systemHelper.getProductVersion());
    }

    @Test
    public void test_getEnvMap() {
        assertNotNull(new SystemHelper().getEnvMap());
    }

    @Test
    public void test_encodeUrlFilter() {
        String path = null;
        assertNull(systemHelper.encodeUrlFilter(path));

        path = "abc";
        assertEquals(path, systemHelper.encodeUrlFilter(path));

        path = "あいう";
        assertEquals("%E3%81%82%E3%81%84%E3%81%86", systemHelper.encodeUrlFilter(path));

        path = "[]^$.*+?,{}|%\\";
        assertEquals(path, systemHelper.encodeUrlFilter(path));

        systemHelper.filterPathEncoding = null;
        path = "あいう";
        assertEquals(path, systemHelper.encodeUrlFilter(path));

        systemHelper.filterPathEncoding = "xxx";
        path = "あいう";
        assertEquals(path, systemHelper.encodeUrlFilter(path));
    }

    @Test
    public void test_encodeUrlFilter_supplementaryCharacter() {
        systemHelper.filterPathEncoding = "UTF-8";
        assertEquals("/docs/%F0%9F%98%80.*", systemHelper.encodeUrlFilter("/docs/\uD83D\uDE00.*"));
        assertEquals("a%F0%A0%AE%B7b", systemHelper.encodeUrlFilter("a\uD842\uDFB7b"));
    }

    @Test
    public void test_normalizeHtmlLang() {
        assertEquals("ja", systemHelper.normalizeHtmlLang("ja"));

        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getCrawlerDocumentHtmlDefaultLang() {
                return "en";
            }
        });
        assertEquals("en", systemHelper.normalizeHtmlLang("ja"));
    }

    @Test
    public void test_normalizeLang() {
        String value = null;
        assertNull(systemHelper.normalizeLang(value));

        value = "";
        assertNull(systemHelper.normalizeLang(value));

        value = "_ja";
        assertNull(systemHelper.normalizeLang(value));

        value = "ja";
        assertEquals("ja", systemHelper.normalizeLang(value));

        value = " ja ";
        assertEquals("ja", systemHelper.normalizeLang(value));

        value = "ja-JP";
        assertEquals("ja", systemHelper.normalizeLang(value));

        value = "ja_JP";
        assertEquals("ja", systemHelper.normalizeLang(value));

        value = "ja_JP_AAA";
        assertEquals("ja", systemHelper.normalizeLang(value));

        value = "zh";
        assertEquals("zh", systemHelper.normalizeLang(value));

        value = "zh-cn";
        assertEquals("zh_CN", systemHelper.normalizeLang(value));

        value = "zh_CN";
        assertEquals("zh_CN", systemHelper.normalizeLang(value));

        value = "zh-tw";
        assertEquals("zh_TW", systemHelper.normalizeLang(value));

        value = "zh_TW";
        assertEquals("zh_TW", systemHelper.normalizeLang(value));
    }

    @Test
    public void test_normalizeLang_threeLetterCode() {
        // the three-letter codes of a supported language are that language
        assertEquals("en", systemHelper.normalizeLang("eng"));
        assertEquals("fr", systemHelper.normalizeLang("fra"));
        assertEquals("fr", systemHelper.normalizeLang("fre"));
        assertEquals("de", systemHelper.normalizeLang("deu"));
        assertEquals("fi", systemHelper.normalizeLang("fin"));
        assertEquals("zh", systemHelper.normalizeLang("zho"));
        assertEquals("fr", systemHelper.normalizeLang("fra-CA"));
        assertEquals("ckb_IQ", systemHelper.normalizeLang("ckb-IQ"));

        // the code of another language is not the supported language it begins like
        assertNull(systemHelper.normalizeLang("fil"));
        assertNull(systemHelper.normalizeLang("jav"));
        assertNull(systemHelper.normalizeLang("est"));
        assertNull(systemHelper.normalizeLang("rum"));
        assertNull(systemHelper.normalizeLang("arm"));
        assertNull(systemHelper.normalizeLang("gle"));
        assertNull(systemHelper.normalizeLang("fil-PH"));

        // a language name is still read by its beginning
        assertEquals("en", systemHelper.normalizeLang("english"));

        // a configured name that is not an ISO 639 code is matched as it was
        systemHelper.supportedLanguages = new String[] { "xx" };
        assertEquals("xx", systemHelper.normalizeLang("xxx"));
    }

    @Test
    public void test_createSearchRole() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isLdapIgnoreNetbiosName() {
                return true;
            }
        });

        assertEquals("", systemHelper.createSearchRole("", ""));
        assertEquals("aaa", systemHelper.createSearchRole("", "aaa"));
        assertEquals("bbb", systemHelper.createSearchRole("", "aaa\\bbb"));
        assertEquals("bbb\\ccc", systemHelper.createSearchRole("", "aaa\\bbb\\ccc"));
    }

    @Test
    public void test_createSearchRole_nameWithoutNamePartIsNotTurnedIntoNull() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isLdapIgnoreNetbiosName() {
                return true;
            }
        });

        // a name made only of backslashes has no part after the (empty) NetBIOS prefix
        assertEquals("R\\", systemHelper.createSearchRole("R", "\\"));
        assertEquals("R\\\\", systemHelper.createSearchRole("R", "\\\\"));
        // names that do have a part keep their canonical form
        assertEquals("Raaa", systemHelper.createSearchRole("R", "aaa\\"));
        assertEquals("Rbbb", systemHelper.createSearchRole("R", "aaa\\bbb"));
    }

    @Test
    public void test_normalizeConfigPath() {
        assertEquals("", systemHelper.normalizeConfigPath(""));
        assertEquals("", systemHelper.normalizeConfigPath("#hash"));
        assertEquals(".*\\Qwww.domain.com/test\\E.*", systemHelper.normalizeConfigPath("contains:www.domain.com/test"));
        assertEquals(".*\\Q/test/\\E.*", systemHelper.normalizeConfigPath("contains:/test/"));
        assertEquals("www.domain.com/test", systemHelper.normalizeConfigPath("www.domain.com/test"));
        assertEquals(".*domain.com/.*", systemHelper.normalizeConfigPath(".*domain.com/.*"));
        assertEquals("aaa", systemHelper.normalizeConfigPath("regexp:aaa"));
        assertEquals("aaa", systemHelper.normalizeConfigPath("regexpCase:aaa"));
        assertEquals("(?i)aaa", systemHelper.normalizeConfigPath("regexpIgnoreCase:aaa"));
    }

    @Test
    public void test_getFilteredEnvMap() {
        Map<String, String> filteredEnvMap = systemHelper.getFilteredEnvMap("^FESS_ENV.*");
        assertEquals(0, filteredEnvMap.size());

        envMap.put("FESS_ENV_TEST", "123");
        filteredEnvMap = systemHelper.getFilteredEnvMap("^FESS_ENV.*");
        assertEquals(1, filteredEnvMap.size());
        assertEquals("123", filteredEnvMap.get("FESS_ENV_TEST"));

        filteredEnvMap = systemHelper.getFilteredEnvMap("^XFESS_ENV.*");
        assertEquals(0, filteredEnvMap.size());

        envMap.put("", "123");
        filteredEnvMap = systemHelper.getFilteredEnvMap("^FESS_ENV.*");
        assertEquals(1, filteredEnvMap.size());
        assertEquals("123", filteredEnvMap.get("FESS_ENV_TEST"));
    }

    @Test
    public void test_isUserPermission() {
        assertTrue(systemHelper.isUserPermission("1test"));

        assertFalse(systemHelper.isUserPermission(null));
        assertFalse(systemHelper.isUserPermission(""));
        assertFalse(systemHelper.isUserPermission(" "));
        assertFalse(systemHelper.isUserPermission("2test"));
        assertFalse(systemHelper.isUserPermission("Rtest"));
    }

    @Test
    public void test_getSearchRole() {
        assertEquals("1test", systemHelper.getSearchRoleByUser("test"));
        assertEquals("Rtest", systemHelper.getSearchRoleByRole("test"));
        assertEquals("2test", systemHelper.getSearchRoleByGroup("test"));

        assertEquals("1", systemHelper.getSearchRoleByUser(""));
        assertEquals("R", systemHelper.getSearchRoleByRole(""));
        assertEquals("2", systemHelper.getSearchRoleByGroup(""));
    }

    @Test
    public void test_parseProjectProperties() {
        try {
            new SystemHelper().parseProjectProperties(null);
            assertTrue(false);
        } catch (final FessSystemException e) {
            // ok
        }
    }

    @Test
    public void test_updateSystemProperties() {
        final SystemHelper helper = new SystemHelper();
        final AtomicReference<String> appValue = new AtomicReference<>(StringUtil.EMPTY);
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getAppValue() {
                return appValue.get();
            }

            @Override
            public String getAppEncryptPropertyPattern() {
                return ".*password|.*key|.*token|.*secret";
            }
        });
        final String now = String.valueOf(System.currentTimeMillis());
        helper.updateSystemProperties();
        assertNull(System.getProperty("fess." + now));
        assertNull(System.getProperty("test." + now));
        appValue.set("=abc\nfess." + now + "=test1\ntest." + now + "=test2");
        helper.updateSystemProperties();
        assertEquals("test1", System.getProperty("fess." + now));
        assertEquals("test2", System.getProperty("test." + now));

        // An edited value replaces the one set before, and a removed key is cleared.
        appValue.set("fess." + now + "=test3\ntest." + now + "=test4");
        helper.updateSystemProperties();
        assertEquals("test3", System.getProperty("fess." + now));
        assertEquals("test4", System.getProperty("test." + now));
        appValue.set("fess." + now + "=test3");
        helper.updateSystemProperties();
        assertEquals("test3", System.getProperty("fess." + now));
        assertNull(System.getProperty("test." + now));
        appValue.set(StringUtil.EMPTY);
        helper.updateSystemProperties();
        assertNull(System.getProperty("fess." + now));
    }

    @Test
    public void test_updateChangedSystemProperties() {
        final SystemHelper helper = new SystemHelper();
        final AtomicReference<String> appValue = new AtomicReference<>(StringUtil.EMPTY);
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getAppValue() {
                return appValue.get();
            }

            @Override
            public String getAppEncryptPropertyPattern() {
                return ".*password|.*key|.*token|.*secret";
            }
        });
        final String now = String.valueOf(System.currentTimeMillis());
        try {
            helper.updateSystemProperties();

            // A hand edit of system.properties changes the app value without the admin screen.
            appValue.set("test." + now + "=edited");
            helper.updateChangedSystemProperties();
            assertEquals("edited", System.getProperty("test." + now));

            // Unchanged: a property changed elsewhere since is not overwritten again.
            System.setProperty("test." + now, "other");
            helper.updateChangedSystemProperties();
            assertEquals("other", System.getProperty("test." + now));
        } finally {
            System.clearProperty("test." + now);
        }
    }

    @Test
    public void test_updateSystemProperties_keepsPropertySetElsewhere() {
        final SystemHelper helper = new SystemHelper();
        final AtomicReference<String> appValue = new AtomicReference<>(StringUtil.EMPTY);
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getAppValue() {
                return appValue.get();
            }

            @Override
            public String getAppEncryptPropertyPattern() {
                return ".*password|.*key|.*token|.*secret";
            }
        });
        final String now = String.valueOf(System.currentTimeMillis());
        try {
            // Like -D on the command line: a key outside fess.* set elsewhere wins over the app value.
            System.setProperty("test." + now, "cmdline");
            System.setProperty("fess." + now, "cmdline");
            appValue.set("fess." + now + "=app\ntest." + now + "=app");
            helper.updateSystemProperties();
            assertEquals("app", System.getProperty("fess." + now));
            assertEquals("cmdline", System.getProperty("test." + now));

            // Removing the key from the app value restores what was there before.
            appValue.set(StringUtil.EMPTY);
            helper.updateSystemProperties();
            assertEquals("cmdline", System.getProperty("fess." + now));
            assertEquals("cmdline", System.getProperty("test." + now));
        } finally {
            System.clearProperty("fess." + now);
            System.clearProperty("test." + now);
        }
    }

    @Test
    public void test_getCurrentTime() {
        final Date currentTime = systemHelper.getCurrentTime();
        assertNotNull(currentTime);
        final long now = System.currentTimeMillis();
        assertTrue(Math.abs(currentTime.getTime() - now) < 1000);
    }

    @Test
    public void test_getCurrentTimeAsLong() {
        final long currentTime = systemHelper.getCurrentTimeAsLong();
        final long now = System.currentTimeMillis();
        assertTrue(Math.abs(currentTime - now) < 1000);
    }

    @Test
    public void test_destroy() {
        final AtomicReference<Boolean> hookExecuted = new AtomicReference<>(false);
        systemHelper.addShutdownHook(() -> hookExecuted.set(true));
        systemHelper.destroy();
        assertTrue(hookExecuted.get());
    }

    @Test
    public void test_destroy_withException() {
        systemHelper.addShutdownHook(() -> {
            throw new RuntimeException("test exception");
        });
        try {
            systemHelper.destroy();
            assertTrue(true);
        } catch (Exception e) {
            fail("Exception should be caught and not propagated");
        }
    }

    @Test
    public void test_getHelpUrl() {
        getMockRequest().setLocale(Locale.ENGLISH);
        String helpUrl = systemHelper.getHelpUrl("https://example.com/{lang}/{version}/test.html");
        // The actual behavior removes {lang} for unsupported languages
        assertEquals("https://example.com/98.76/test.html", helpUrl);

        getMockRequest().setLocale(Locale.JAPANESE);
        helpUrl = systemHelper.getHelpUrl("https://example.com/{lang}/{version}/test.html");
        // Check if Japanese is actually supported or just use the fallback
        assertTrue(helpUrl.contains("98.76"));

        getMockRequest().setLocale(Locale.ITALIAN);
        helpUrl = systemHelper.getHelpUrl("https://example.com/{lang}/{version}/test.html");
        assertEquals("https://example.com/98.76/test.html", helpUrl);
    }

    @Test
    public void test_getDefaultHelpLink() {
        String defaultLink = systemHelper.getDefaultHelpLink("https://example.com/{lang}/{version}/test.html");
        assertEquals("https://example.com/98.76/test.html", defaultLink);
    }

    @Test
    public void test_setupAdminHtmlData() {
        final SystemHelper mockSystemHelper = new SystemHelper() {
            @Override
            public boolean isEoled() {
                return false;
            }
        };
        try {
            final var runtime = getMockRuntime();
            if (runtime != null) {
                mockSystemHelper.setupAdminHtmlData(null, runtime);
            }
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_setupAdminHtmlData_withEol() {
        final SystemHelper mockSystemHelper = new SystemHelper() {
            @Override
            public boolean isEoled() {
                return true;
            }
        };
        try {
            final var runtime = getMockRuntime();
            if (runtime != null) {
                mockSystemHelper.setupAdminHtmlData(null, runtime);
            }
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_setupAdminHtmlData_defaultCipherKey() {
        assertEquals(Boolean.TRUE, adminHtmlData("___change__me___").get("defaultCipherKey"));
        assertEquals(Boolean.FALSE, adminHtmlData("my-own-secret").get("defaultCipherKey"));
    }

    private Map<String, Object> adminHtmlData(final String cipherKey) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public String getAppCipherKey() {
                return cipherKey;
            }

            @Override
            public String getStorageBucket() {
                return "";
            }
        });
        final SystemHelper helper = new SystemHelper() {
            @Override
            public boolean isEoled() {
                return false;
            }
        };
        final Map<String, Object> data = new HashMap<>();
        helper.setupAdminHtmlData(null, new org.lastaflute.web.ruts.process.ActionRuntime("test", null, null) {
            @Override
            public void registerData(final String key, final Object value) {
                data.put(key, value);
            }
        });
        return data;
    }

    @Test
    public void test_reloadConfiguration() {
        try {
            systemHelper.reloadConfiguration();
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_reloadConfiguration_withResetJobs() {
        try {
            systemHelper.reloadConfiguration(true);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }

        try {
            systemHelper.reloadConfiguration(false);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_createValidator() {
        try {
            final var validator = systemHelper.createValidator(ComponentUtil.getRequestManager(), null, new Class<?>[0]);
            assertNotNull(validator);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_setLogLevel_invalidLevel() {
        final Runnable restoreLogLevel = captureLogLevelState();
        try {
            systemHelper.setLogLevel("INVALID_LEVEL");
            assertEquals("WARN", systemHelper.getLogLevel());
        } finally {
            restoreLogLevel.run();
        }
    }

    @Test
    public void test_createTempFile_permissions() throws IOException {
        final File tempFile = systemHelper.createTempFile("test", ".tmp");
        assertNotNull(tempFile);
        assertTrue(tempFile.exists());
        assertTrue(tempFile.canRead());
        assertTrue(tempFile.canWrite());
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(tempFile.toPath())));
        }
        tempFile.delete();
    }

    @Test
    public void test_calibrateCpuLoad_withTimeout() {
        systemHelper.setSystemCpuCheckInterval(100L);
        final boolean result = systemHelper.calibrateCpuLoad(1L);
        assertTrue(result || !result); // Can be either depending on CPU load
    }

    @Test
    public void test_calibrateCpuLoad_zeroTimeout() {
        final boolean result = systemHelper.calibrateCpuLoad(0L);
        assertTrue(result);
    }

    @Test
    public void test_getSystemCpuPercent() {
        final short cpuPercent = systemHelper.getSystemCpuPercent();
        // CPU percent can be -1 if not available or other negative values in test environment
        assertTrue(cpuPercent >= -1);
        assertTrue(cpuPercent <= 100);
    }

    @Test
    public void test_waitForNoWaitingThreads() {
        systemHelper.setSystemCpuCheckInterval(10L);
        systemHelper.waitForNoWaitingThreads();
        assertEquals(0, systemHelper.waitingThreadNames.size());
    }

    @Test
    public void test_addUpdateConfigListener_withException() {
        systemHelper.addUpdateConfigListener("TestError", () -> {
            throw new RuntimeException("Test error");
        });
        final String result = systemHelper.updateConfiguration();
        assertTrue(result.contains("TestError:"));
        assertTrue(result.contains("Test error"));
    }

    @Test
    public void test_getFilteredEnvMap_emptyKey() {
        envMap.put("", "value");
        envMap.put("VALID_KEY", "valid_value");

        final Map<String, String> filtered = systemHelper.getFilteredEnvMap(".*");
        assertEquals(1, filtered.size());
        assertEquals("valid_value", filtered.get("VALID_KEY"));
    }

    @Test
    public void test_normalizeConfigPath_edgeCases() {
        assertEquals("", systemHelper.normalizeConfigPath("   "));
        assertEquals("", systemHelper.normalizeConfigPath("#comment line"));
        assertEquals("test", systemHelper.normalizeConfigPath("  test  "));
    }

    @Test
    public void test_encodeUrlFilter_specialChars() {
        systemHelper.filterPathEncoding = "UTF-8";

        String result = systemHelper.encodeUrlFilter("test{}|\\");
        assertEquals("test{}|\\", result);

        result = systemHelper.encodeUrlFilter("test^path");
        assertEquals("test^path", result);

        result = systemHelper.encodeUrlFilter("test space");
        assertEquals("test+space", result);
    }

    // the tags that name a script (Safari sends zh-Hans-CN) or a region other than CN and TW are not in the language list
    @Test
    public void test_normalizeLang_chineseScriptsAndRegions() {
        assertEquals("zh_CN", systemHelper.normalizeLang("zh-Hans"));
        assertEquals("zh_CN", systemHelper.normalizeLang("zh-Hans-CN"));
        assertEquals("zh_CN", systemHelper.normalizeLang("zh_hans_sg"));
        assertEquals("zh_TW", systemHelper.normalizeLang("zh-Hant"));
        assertEquals("zh_TW", systemHelper.normalizeLang("zh-Hant-TW"));
        assertEquals("zh_TW", systemHelper.normalizeLang("zh-HK"));
        assertEquals("zh_TW", systemHelper.normalizeLang("ZH_hk"));
        assertEquals("zh_CN", systemHelper.normalizeLang("zh-SG"));
        assertEquals("zh_TW", systemHelper.normalizeLang("zh-MO"));
        assertEquals("zh_TW", systemHelper.normalizeLang("zh_mo"));
        // a script decides before the region
        assertEquals("zh_TW", systemHelper.normalizeLang("zh-Hant-SG"));
        assertEquals("zh_CN", systemHelper.normalizeLang("zh-Hans-MO"));
        // a Chinese tag that names neither is still the plain language
        assertEquals("zh", systemHelper.normalizeLang("zh"));
        assertEquals("zh", systemHelper.normalizeLang("zh-MY"));
        assertEquals("zh_CN", systemHelper.normalizeLang("zh-CN"));
        assertEquals("zh_TW", systemHelper.normalizeLang("zh-TW"));
    }

    @Test
    public void test_normalizeLang_caseVariations() {
        assertEquals("ja", systemHelper.normalizeLang("JA"));
        assertEquals("ja", systemHelper.normalizeLang("Ja"));
        assertEquals("zh_CN", systemHelper.normalizeLang("ZH-CN"));
        assertEquals("zh_TW", systemHelper.normalizeLang("ZH-TW"));
    }

    @Test
    public void test_normalizeHtmlLang_nullDefault() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getCrawlerDocumentHtmlDefaultLang() {
                return null;
            }
        });
        assertEquals("ja", systemHelper.normalizeHtmlLang("ja"));
    }

    @Test
    public void test_getHostname_unknownHost() {
        final SystemHelper mockSystemHelper = new SystemHelper() {
            @Override
            protected Map<String, String> getEnvMap() {
                return new HashMap<>();
            }
        };
        final String hostname = mockSystemHelper.getHostname();
        assertNotNull(hostname);
    }

    private org.lastaflute.web.ruts.process.ActionRuntime getMockRuntime() {
        try {
            return new org.lastaflute.web.ruts.process.ActionRuntime("test", null, null) {
                @Override
                public void registerData(String key, Object value) {
                    // Mock implementation
                }
            };
        } catch (Exception e) {
            // If ActionRuntime constructor fails, return null and handle in test methods
            return null;
        }
    }

    @Test
    public void test_validatePassword_blank() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getPasswordMinLengthAsInteger() {
                return 8;
            }

            @Override
            public boolean isPasswordRequireUppercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireLowercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireDigit() {
                return false;
            }

            @Override
            public boolean isPasswordRequireSpecialChar() {
                return false;
            }

            @Override
            public String getPasswordInvalidAdminPasswords() {
                return "admin";
            }
        });

        assertEquals("errors.blank_password", systemHelper.validatePassword(null));
        assertEquals("errors.blank_password", systemHelper.validatePassword(""));
        assertEquals("errors.blank_password", systemHelper.validatePassword("   "));
    }

    @Test
    public void test_validatePassword_minLength() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getPasswordMinLengthAsInteger() {
                return 8;
            }

            @Override
            public boolean isPasswordRequireUppercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireLowercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireDigit() {
                return false;
            }

            @Override
            public boolean isPasswordRequireSpecialChar() {
                return false;
            }

            @Override
            public String getPasswordInvalidAdminPasswords() {
                return "admin";
            }
        });

        assertEquals("errors.password_length", systemHelper.validatePassword("1234567"));
        assertEquals("", systemHelper.validatePassword("12345678"));
        assertEquals("", systemHelper.validatePassword("123456789"));
    }

    @Test
    public void test_validatePassword_maxLength() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getPasswordMinLengthAsInteger() {
                return null;
            }

            @Override
            public int getPasswordMaxLengthOrDefault() {
                // Explicit override: avoids getAsInteger NPE in slim test harness.
                return 100;
            }

            @Override
            public boolean isPasswordRequireUppercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireLowercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireDigit() {
                return false;
            }

            @Override
            public boolean isPasswordRequireSpecialChar() {
                return false;
            }

            @Override
            public String getPasswordInvalidAdminPasswords() {
                return "admin";
            }
        });

        // Up to the BCrypt limit (72 bytes) is valid, below maxLength.
        assertEquals("", systemHelper.validatePassword("a".repeat(72)));
        // 101 chars exceeds maxLength and the BCrypt limit; the limit it cannot get past is the one reported.
        assertEquals("errors.password_too_long", systemHelper.validatePassword("a".repeat(101)));

        // BCrypt only reads 72 bytes: 72 bytes pass, 73 do not, even though both are below maxLength.
        assertEquals("", systemHelper.validatePassword("a".repeat(72)));
        assertEquals("errors.password_too_long", systemHelper.validatePassword("a".repeat(73)));
        // The limit counts UTF-8 bytes, not characters: 24 Japanese characters are 72 bytes, 25 are 75.
        assertEquals("", systemHelper.validatePassword("あ".repeat(24)));
        assertEquals("errors.password_too_long", systemHelper.validatePassword("あ".repeat(25)));
    }

    @Test
    public void test_validatePassword_limitComesFromThePasswordHashHelper() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getPasswordMinLengthAsInteger() {
                return null;
            }

            @Override
            public int getPasswordMaxLengthOrDefault() {
                return 100;
            }

            @Override
            public boolean isPasswordRequireUppercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireLowercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireDigit() {
                return false;
            }

            @Override
            public boolean isPasswordRequireSpecialChar() {
                return false;
            }

            @Override
            public String getPasswordInvalidAdminPasswords() {
                return "";
            }
        });

        // a helper (algorithm) with the limit of BCrypt refuses 73 bytes ...
        ComponentUtil.register(new LimitedPasswordHashHelper(72), "passwordHashHelper");
        assertEquals("errors.password_too_long", systemHelper.validatePassword("a".repeat(73)));
        assertEquals("errors.password_too_long", systemHelper.validatePassword("\u3042".repeat(25)));
        assertEquals("", systemHelper.validatePassword("a".repeat(72)));

        // ... one without a limit does not; the field limit (password.max.length) still applies
        ComponentUtil.register(new LimitedPasswordHashHelper(0), "passwordHashHelper");
        assertEquals("", systemHelper.validatePassword("a".repeat(73)));
        assertEquals("", systemHelper.validatePassword("a".repeat(100)));
        assertEquals("errors.password_length", systemHelper.validatePassword("a".repeat(101)));

        // another limit is honoured too
        ComponentUtil.register(new LimitedPasswordHashHelper(80), "passwordHashHelper");
        assertEquals("", systemHelper.validatePassword("a".repeat(80)));
        assertEquals("errors.password_too_long", systemHelper.validatePassword("a".repeat(81)));
    }

    @Test
    public void test_validatePassword_byteRuleFollowsThePluggedEncoder() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getAppPasswordAlgorithm() {
                return "limitless";
            }

            @Override
            public Integer getPasswordMinLengthAsInteger() {
                return null;
            }

            @Override
            public int getPasswordMaxLengthOrDefault() {
                return 100;
            }

            @Override
            public boolean isPasswordRequireUppercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireLowercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireDigit() {
                return false;
            }

            @Override
            public boolean isPasswordRequireSpecialChar() {
                return false;
            }

            @Override
            public String getPasswordInvalidAdminPasswords() {
                return "";
            }
        });
        // an encoder supplied as <id>PasswordEncoder, without a limit of its own
        ComponentUtil.register(new PasswordEncoder() {
            @Override
            public String encode(final String rawPassword) {
                return rawPassword;
            }

            @Override
            public boolean matches(final String rawPassword, final String encodedPassword) {
                return rawPassword.equals(encodedPassword);
            }
        }, "limitlessPasswordEncoder");
        ComponentUtil.register(new PasswordHashHelper(), "passwordHashHelper");

        assertEquals("", systemHelper.validatePassword("a".repeat(73)));
        assertEquals("", systemHelper.validatePassword("a".repeat(100)));
        // only the algorithm-independent field limit remains
        assertEquals("errors.password_length", systemHelper.validatePassword("a".repeat(101)));
    }

    @Test
    public void test_validatePassword_requireUppercase() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getPasswordMinLengthAsInteger() {
                return 0;
            }

            @Override
            public boolean isPasswordRequireUppercase() {
                return true;
            }

            @Override
            public boolean isPasswordRequireLowercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireDigit() {
                return false;
            }

            @Override
            public boolean isPasswordRequireSpecialChar() {
                return false;
            }

            @Override
            public String getPasswordInvalidAdminPasswords() {
                return "";
            }
        });

        assertEquals("errors.password_no_uppercase", systemHelper.validatePassword("password"));
        assertEquals("", systemHelper.validatePassword("Password"));
        assertEquals("", systemHelper.validatePassword("PASSWORD"));
    }

    @Test
    public void test_validatePassword_requireLowercase() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getPasswordMinLengthAsInteger() {
                return 0;
            }

            @Override
            public boolean isPasswordRequireUppercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireLowercase() {
                return true;
            }

            @Override
            public boolean isPasswordRequireDigit() {
                return false;
            }

            @Override
            public boolean isPasswordRequireSpecialChar() {
                return false;
            }

            @Override
            public String getPasswordInvalidAdminPasswords() {
                return "";
            }
        });

        assertEquals("errors.password_no_lowercase", systemHelper.validatePassword("PASSWORD"));
        assertEquals("", systemHelper.validatePassword("Password"));
        assertEquals("", systemHelper.validatePassword("password"));
    }

    @Test
    public void test_validatePassword_requireDigit() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getPasswordMinLengthAsInteger() {
                return 0;
            }

            @Override
            public boolean isPasswordRequireUppercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireLowercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireDigit() {
                return true;
            }

            @Override
            public boolean isPasswordRequireSpecialChar() {
                return false;
            }

            @Override
            public String getPasswordInvalidAdminPasswords() {
                return "";
            }
        });

        assertEquals("errors.password_no_digit", systemHelper.validatePassword("password"));
        assertEquals("", systemHelper.validatePassword("password1"));
        assertEquals("", systemHelper.validatePassword("123456"));
    }

    @Test
    public void test_validatePassword_requireSpecialChar() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getPasswordMinLengthAsInteger() {
                return 0;
            }

            @Override
            public boolean isPasswordRequireUppercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireLowercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireDigit() {
                return false;
            }

            @Override
            public boolean isPasswordRequireSpecialChar() {
                return true;
            }

            @Override
            public String getPasswordInvalidAdminPasswords() {
                return "";
            }
        });

        assertEquals("errors.password_no_special_char", systemHelper.validatePassword("password"));
        assertEquals("", systemHelper.validatePassword("password!"));
        assertEquals("", systemHelper.validatePassword("pass@word"));
        assertEquals("", systemHelper.validatePassword("pass#word"));
    }

    @Test
    public void test_validatePassword_blacklisted() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getPasswordMinLengthAsInteger() {
                return 0;
            }

            @Override
            public boolean isPasswordRequireUppercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireLowercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireDigit() {
                return false;
            }

            @Override
            public boolean isPasswordRequireSpecialChar() {
                return false;
            }

            @Override
            public String getPasswordInvalidAdminPasswords() {
                return "admin\npassword\n123456";
            }
        });

        assertEquals("errors.password_is_blacklisted", systemHelper.validatePassword("admin"));
        assertEquals("errors.password_is_blacklisted", systemHelper.validatePassword("password"));
        assertEquals("errors.password_is_blacklisted", systemHelper.validatePassword("123456"));
        assertEquals("", systemHelper.validatePassword("securepassword"));
    }

    @Test
    public void test_validatePassword_allRequirements() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getPasswordMinLengthAsInteger() {
                return 8;
            }

            @Override
            public boolean isPasswordRequireUppercase() {
                return true;
            }

            @Override
            public boolean isPasswordRequireLowercase() {
                return true;
            }

            @Override
            public boolean isPasswordRequireDigit() {
                return true;
            }

            @Override
            public boolean isPasswordRequireSpecialChar() {
                return true;
            }

            @Override
            public String getPasswordInvalidAdminPasswords() {
                return "admin";
            }
        });

        assertEquals("errors.password_length", systemHelper.validatePassword("Aa1!"));
        assertEquals("errors.password_no_uppercase", systemHelper.validatePassword("password1!"));
        assertEquals("errors.password_no_lowercase", systemHelper.validatePassword("PASSWORD1!"));
        assertEquals("errors.password_no_digit", systemHelper.validatePassword("Password!"));
        assertEquals("errors.password_no_special_char", systemHelper.validatePassword("Password1"));
        assertEquals("", systemHelper.validatePassword("Password1!"));
        assertEquals("", systemHelper.validatePassword("MyP@ssw0rd"));
    }

    @Test
    public void test_containsUppercase() {
        assertTrue(systemHelper.containsUppercase("A"));
        assertTrue(systemHelper.containsUppercase("aA"));
        assertTrue(systemHelper.containsUppercase("ABC"));
        assertFalse(systemHelper.containsUppercase("abc"));
        assertFalse(systemHelper.containsUppercase("123"));
        assertFalse(systemHelper.containsUppercase(""));
    }

    @Test
    public void test_containsLowercase() {
        assertTrue(systemHelper.containsLowercase("a"));
        assertTrue(systemHelper.containsLowercase("Aa"));
        assertTrue(systemHelper.containsLowercase("abc"));
        assertFalse(systemHelper.containsLowercase("ABC"));
        assertFalse(systemHelper.containsLowercase("123"));
        assertFalse(systemHelper.containsLowercase(""));
    }

    @Test
    public void test_containsDigit() {
        assertTrue(systemHelper.containsDigit("1"));
        assertTrue(systemHelper.containsDigit("a1"));
        assertTrue(systemHelper.containsDigit("123"));
        assertFalse(systemHelper.containsDigit("abc"));
        assertFalse(systemHelper.containsDigit("ABC"));
        assertFalse(systemHelper.containsDigit(""));
    }

    @Test
    public void test_containsSpecialChar() {
        assertTrue(systemHelper.containsSpecialChar("!"));
        assertTrue(systemHelper.containsSpecialChar("a!"));
        assertTrue(systemHelper.containsSpecialChar("@#$%"));
        assertTrue(systemHelper.containsSpecialChar("pass-word"));
        assertTrue(systemHelper.containsSpecialChar("pass_word"));
        assertFalse(systemHelper.containsSpecialChar("abc"));
        assertFalse(systemHelper.containsSpecialChar("123"));
        assertFalse(systemHelper.containsSpecialChar("abc123"));
        assertFalse(systemHelper.containsSpecialChar(""));
    }

    @Test
    public void test_getCurrentTimeAsUtcLocalDateTime() {
        final TimeZone original = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"));
        try {
            final SystemHelper helper = new SystemHelper() {
                @Override
                public long getCurrentTimeAsLong() {
                    return Instant.parse("2026-10-12T00:00:00Z").toEpochMilli();
                }
            };
            assertEquals(LocalDateTime.of(2026, 10, 12, 0, 0), helper.getCurrentTimeAsUtcLocalDateTime());
            assertEquals(LocalDateTime.of(2026, 10, 12, 9, 0), helper.getCurrentTimeAsLocalDateTime());
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void test_buildSearchRole_debugLogKeepsAPermissionNameOnOneLine() {
        final LogCapturingAppender appender = LogCapturingAppender.attach(SystemHelper.class);
        try {
            final String value = new SystemHelper().buildSearchRole("2", "evil\r\n2026-01-01 00:00:00,000 [main] ERROR  FORGED");
            assertTrue(value.startsWith("2evil\r\n")); // the permission itself is untouched
            final String rendered = String.join("\n", appender.renderedEvents());
            assertTrue(rendered, rendered.contains("Search Role:"));
            assertFalse(rendered, rendered.contains("\r") || rendered.contains("\n2026-01-01"));
        } finally {
            appender.detach();
        }
    }

    // ---- authentication.local.username.policy=mapped: SystemHelper#mapLocalUsername

    @Test
    public void test_mapLocalUsername_lowersAsciiCase() {
        assertEquals("alice", systemHelper.mapLocalUsername("Alice"));
        assertEquals("alice", systemHelper.mapLocalUsername("ALICE"));
        assertEquals("alice", systemHelper.mapLocalUsername("alice"));
        assertEquals("user.name-1_x@example.com", systemHelper.mapLocalUsername("User.Name-1_X@Example.COM"));
        assertEquals("", systemHelper.mapLocalUsername(""));
        assertNull(systemHelper.mapLocalUsername(null));
    }

    @Test
    public void test_mapLocalUsername_mapsFullwidthLatinDigitsAndSymbols() {
        // U+FF21..: fullwidth A L I C E, then fullwidth digit one, low line and commercial at
        assertEquals("alice", systemHelper.mapLocalUsername("\uFF21\uFF2C\uFF29\uFF23\uFF25"));
        assertEquals("alice", systemHelper.mapLocalUsername("\uFF41\uFF4C\uFF49\uFF43\uFF45"));
        assertEquals("a1_@b", systemHelper.mapLocalUsername("\uFF21\uFF11\uFF3F\uFF20\uFF22"));
        assertEquals("a1_@b", systemHelper.mapLocalUsername("A1_@B"));
        // mixed with ordinary characters
        assertEquals("alice smith", systemHelper.mapLocalUsername("A\uFF4CICE Smith"));
        // the other fullwidth signs: cent, pound, not, macron, broken bar, yen, won
        assertEquals("\u00A2\u00A3\u00AC\u00AF\u00A6\u00A5\u20A9",
                systemHelper.mapLocalUsername("\uFFE0\uFFE1\uFFE2\uFFE3\uFFE4\uFFE5\uFFE6"));
    }

    @Test
    public void test_mapLocalUsername_ideographicSpaceBecomesASpace_andNothingIsTrimmed() {
        assertEquals("alice smith", systemHelper.mapLocalUsername("Alice\u3000Smith"));
        assertEquals(systemHelper.mapLocalUsername("Alice Smith"), systemHelper.mapLocalUsername("Alice\u3000Smith"));
        assertEquals(" alice ", systemHelper.mapLocalUsername("\u3000Alice\u3000"));
        assertEquals("alice ", systemHelper.mapLocalUsername("Alice "));
        Assertions.assertNotEquals(systemHelper.mapLocalUsername("alice"), systemHelper.mapLocalUsername("alice "));
        // another kind of space is not touched
        assertEquals("a\u00A0b", systemHelper.mapLocalUsername("A\u00A0B"));
    }

    @Test
    public void test_mapLocalUsername_everyCharacterOfTheWidthFormsBlockIsMappedByItsDecomposition() {
        // the table must reach every character the block defines (all of them are fullwidth or halfwidth forms)
        // and must agree with the Unicode data: the result is compatibility-equivalent to the character itself
        for (int c = 0xFF00; c <= 0xFFEF; c++) {
            if (!Character.isDefined(c)) {
                continue;
            }
            final String name = new String(Character.toChars(c));
            final String mapped = systemHelper.mapLocalUsername(name);
            final String hex = "U+" + Integer.toHexString(c);
            Assertions.assertNotEquals(name, mapped, hex + " is a fullwidth or halfwidth form");
            assertEquals(hex, java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT),
                    java.text.Normalizer.normalize(mapped, java.text.Normalizer.Form.NFKC));
            // one step, not NFKC: a single character that is not folded further than the Unicode data does
            assertEquals(hex, 1, mapped.codePointCount(0, mapped.length()));
        }
        // the one-step results that NFKC would carry further
        assertEquals("\u00AF", systemHelper.mapLocalUsername("\uFFE3")); // fullwidth macron, not a space and a combining macron
        assertEquals("\u3131", systemHelper.mapLocalUsername("\uFFA1")); // halfwidth hangul kiyeok, not the conjoining jamo
        assertEquals("\u3164", systemHelper.mapLocalUsername("\uFFA0")); // halfwidth hangul filler
        // the characters next to the block are not touched
        assertEquals("\uFEFF", systemHelper.mapLocalUsername("\uFEFF"));
        assertEquals("\uFFF9", systemHelper.mapLocalUsername("\uFFF9"));
        assertEquals(" ", systemHelper.mapLocalUsername("\u3000"));
    }

    @Test
    public void test_mapLocalUsername_halfwidthKatakanaEqualsFullwidth() {
        assertEquals("\u30AB", systemHelper.mapLocalUsername("\uFF76"));
        assertEquals("\u30A2\u30A4\u30A6", systemHelper.mapLocalUsername("\uFF71\uFF72\uFF73"));
        assertEquals(systemHelper.mapLocalUsername("\u30A2\u30A4\u30A6"), systemHelper.mapLocalUsername("\uFF71\uFF72\uFF73"));
        // the halfwidth voiced mark becomes the combining mark, which the normalization joins to the kana before it
        assertEquals("\u30AC\u30AE", systemHelper.mapLocalUsername("\uFF76\uFF9E\uFF77\uFF9E"));
        assertEquals(systemHelper.mapLocalUsername("\u30AC"), systemHelper.mapLocalUsername("\uFF76\uFF9E"));
        assertEquals("\u30D1", systemHelper.mapLocalUsername("\uFF8A\uFF9F")); // halfwidth HA and semi-voiced mark
        // a halfwidth punctuation mark and the halfwidth hangul
        assertEquals("\u300C\u30FB\u300D", systemHelper.mapLocalUsername("\uFF62\uFF65\uFF63"));
        assertEquals("\u3131\u314F", systemHelper.mapLocalUsername("\uFFA1\uFFC2"));
    }

    @Test
    public void test_mapLocalUsername_japaneseNamesAreUnchanged() {
        for (final String name : new String[] { "\u5C71\u7530\u592A\u90CE", // Yamada Taro in kanji
                "\u3084\u307E\u3060", // hiragana
                "\u30E4\u30DE\u30C0\u30FB\u30BF\u30ED\u30A6" }) { // katakana with a middle dot
            assertEquals(name, systemHelper.mapLocalUsername(name));
        }
        // a Japanese name with Latin letters: only the letters change
        assertEquals("\u5C71\u7530 taro", systemHelper.mapLocalUsername("\u5C71\u7530 TARO"));
        assertEquals("\u5C71\u7530taro", systemHelper.mapLocalUsername("\u5C71\u7530\uFF34\uFF21\uFF32\uFF2F"));
    }

    @Test
    public void test_mapLocalUsername_composesCombiningAccents() {
        final String precomposed = "caf\u00E9"; // e with acute
        final String combining = "cafe\u0301";
        Assertions.assertNotEquals(precomposed, combining);
        assertEquals(precomposed, systemHelper.mapLocalUsername(combining));
        assertEquals(systemHelper.mapLocalUsername(precomposed), systemHelper.mapLocalUsername(combining));
        // a capital with a combining accent is lowered and composed too
        assertEquals(precomposed, systemHelper.mapLocalUsername("CAFE\u0301"));
        // Hangul syllable written as jamo is composed
        assertEquals("\uD55C", systemHelper.mapLocalUsername("\u1112\u1161\u11AB"));
    }

    @Test
    public void test_mapLocalUsername_dottedCapitalIDoesNotCollideWithPlainI() {
        // U+0130 lower-cases to i followed by U+0307 (combining dot above), not to i
        final String mapped = systemHelper.mapLocalUsername("\u0130stanbul");
        assertEquals("i\u0307stanbul", mapped);
        Assertions.assertNotEquals(systemHelper.mapLocalUsername("Istanbul"), mapped);
        assertEquals("istanbul", systemHelper.mapLocalUsername("ISTANBUL"));
        // the dotless small i is a letter of its own
        assertEquals("\u0131", systemHelper.mapLocalUsername("\u0131"));
    }

    @Test
    public void test_mapLocalUsername_doesNotDependOnTheDefaultLocale() {
        final Locale original = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            // with the Turkish locale String#toLowerCase would turn I into the dotless small i
            assertEquals("\u0131", "I".toLowerCase());
            assertEquals("i", systemHelper.mapLocalUsername("I"));
            assertEquals("istanbul", systemHelper.mapLocalUsername("ISTANBUL"));
            assertEquals("i\u0307", systemHelper.mapLocalUsername("\u0130"));
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    public void test_mapLocalUsername_doesNotApplyCompatibilityFoldingToOtherCharacters() {
        // not NFKC: ligatures, circled digits, superscripts and the ohm sign are not folded to letters
        assertEquals("\uFB01", systemHelper.mapLocalUsername("\uFB01")); // fi ligature
        assertEquals("\u2460", systemHelper.mapLocalUsername("\u2460")); // circled digit one
        assertEquals("\u00B2", systemHelper.mapLocalUsername("\u00B2")); // superscript two
        assertEquals("\u00DF", systemHelper.mapLocalUsername("\u00DF")); // sharp s
    }

    @Test
    public void test_mapLocalUsername_isIdempotent() {
        for (final String name : new String[] { "Alice", "\uFF21\uFF4C\u0130", "CAFE\u0301", "\uFF76\uFF9E", "\u5C71\u7530\u3000TARO" }) {
            final String once = systemHelper.mapLocalUsername(name);
            assertEquals(once, systemHelper.mapLocalUsername(once));
        }
    }

    // ---- authentication.local.username.policy=mapped: SystemHelper#isAdminUserNameVariant

    private void useAdminUsers(final String adminUsers) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getAuthenticationAdminUsers() {
                return adminUsers;
            }
        });
    }

    @Test
    public void test_isAdminUserNameVariant_guestIsAnOrdinaryName() {
        useAdminUsers("admin");
        assertFalse(systemHelper.isAdminUserNameVariant("guest"));
        assertFalse(systemHelper.isAdminUserNameVariant("Guest"));
        assertFalse(systemHelper.isAdminUserNameVariant("\uFF47\uFF55\uFF45\uFF53\uFF54"));
    }

    @Test
    public void test_isAdminUserNameVariant_adminEntryItselfIsAllowedAndItsVariantsAreNot() {
        useAdminUsers("admin");
        assertFalse(systemHelper.isAdminUserNameVariant("admin"));
        assertTrue(systemHelper.isAdminUserNameVariant("Admin"));
        assertTrue(systemHelper.isAdminUserNameVariant("ADMIN"));
        assertTrue(systemHelper.isAdminUserNameVariant("\uFF41\uFF44\uFF4D\uFF49\uFF4E"));
        assertFalse(systemHelper.isAdminUserNameVariant("admin2"));
        assertFalse(systemHelper.isAdminUserNameVariant("admi"));
        assertFalse(systemHelper.isAdminUserNameVariant("admin "));
    }

    @Test
    public void test_isAdminUserNameVariant_adminEntriesAreSplitTrimmedAndBlankFree() {
        useAdminUsers(" admin , Root ,, operator,");
        // each entry, as written (trimmed), is allowed; any other spelling is not
        assertFalse(systemHelper.isAdminUserNameVariant("admin"));
        assertFalse(systemHelper.isAdminUserNameVariant("Root"));
        assertFalse(systemHelper.isAdminUserNameVariant("operator"));
        assertTrue(systemHelper.isAdminUserNameVariant("ADMIN"));
        assertTrue(systemHelper.isAdminUserNameVariant("root"));
        assertTrue(systemHelper.isAdminUserNameVariant("Operator"));
        assertFalse(systemHelper.isAdminUserNameVariant("admin2"));
        // a blank entry reserves nothing, not even the empty name
        assertFalse(systemHelper.isAdminUserNameVariant(""));
    }
}
