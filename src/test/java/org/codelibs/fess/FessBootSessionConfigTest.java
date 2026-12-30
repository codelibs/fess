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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Stream;

import org.apache.catalina.Context;
import org.apache.catalina.LifecycleState;
import org.apache.catalina.startup.Tomcat;
import org.codelibs.fess.tomcat.TomcatConfigProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import jakarta.servlet.SessionTrackingMode;

public class FessBootSessionConfigTest {

    private File baseDir;

    private Tomcat tomcat;

    @BeforeEach
    public void setUp() throws Exception {
        baseDir = Files.createTempDirectory("fess-boot-session-config-test").toFile();
        final File webInf = new File(baseDir, "app/WEB-INF");
        webInf.mkdirs();
        // the session-config of Fess: web.xml with a cookie-config puts the cookie name back to null
        Files.writeString(new File(webInf, "web.xml").toPath(),
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + "<web-app xmlns=\"https://jakarta.ee/xml/ns/jakartaee\" version=\"6.1\">\n"
                        + "<session-config>\n" + "<cookie-config><http-only>true</http-only></cookie-config>\n"
                        + "<tracking-mode>COOKIE</tracking-mode>\n" + "</session-config>\n" + "</web-app>\n");
        tomcat = new Tomcat();
        tomcat.setBaseDir(baseDir.getAbsolutePath());
    }

    @AfterEach
    public void tearDown() throws Exception {
        tomcat.stop();
        tomcat.destroy();
        System.clearProperty("fess.tomcat.sessionTimeout");
        System.clearProperty("fess.tomcat.sessionCookieName");
        System.clearProperty("fess.tomcat.sessionCookieSecure");
        System.clearProperty("fess.tomcat.sessionTrackingModes");
        try (Stream<java.nio.file.Path> paths = Files.walk(baseDir.toPath())) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        }
    }

    /** Starts a web application as Fess does: addWebapp applies Tomcat's default settings before web.xml is read. */
    private Context start(final Properties props) throws IOException, org.apache.catalina.LifecycleException {
        final Context context = tomcat.addWebapp("", new File(baseDir, "app").getAbsolutePath());
        FessBoot.addSessionConfig(context, () -> new TomcatConfigProperties(props));
        tomcat.start();
        return context;
    }

    private static Properties props(final String timeout, final String cookieName) {
        final Properties props = new Properties();
        if (timeout != null) {
            props.setProperty("tomcat.sessionTimeout", timeout);
        }
        if (cookieName != null) {
            props.setProperty("tomcat.sessionCookieName", cookieName);
        }
        return props;
    }

    @Test
    public void test_configured() throws Exception {
        final Context context = start(props(" 7 ", " FESS_A "));
        assertEquals(7, context.getSessionTimeout());
        assertEquals("FESS_A", context.getServletContext().getSessionCookieConfig().getName());
    }

    @Test
    public void test_withoutSettings() throws Exception {
        final Context context = start(null);
        assertEquals(30, context.getSessionTimeout());
        assertNull(context.getServletContext().getSessionCookieConfig().getName());
    }

    @Test
    public void test_blankSettings() throws Exception {
        final Context context = start(props(" ", " "));
        assertEquals(30, context.getSessionTimeout());
        assertNull(context.getServletContext().getSessionCookieConfig().getName());
    }

    @Test
    public void test_systemPropertyWinsOverTheFile() throws Exception {
        System.setProperty("fess.tomcat.sessionTimeout", "8");
        System.setProperty("fess.tomcat.sessionCookieName", "FESS_B");
        final Context context = start(props("7", "FESS_A"));
        assertEquals(8, context.getSessionTimeout());
        assertEquals("FESS_B", context.getServletContext().getSessionCookieConfig().getName());
    }

    @Test
    public void test_systemPropertyWithoutAFile() throws Exception {
        System.setProperty("fess.tomcat.sessionTimeout", "8");
        assertEquals(8, start(null).getSessionTimeout());
    }

    @Test
    public void test_longestTimeout() throws Exception {
        // Tomcat keeps a session's timeout in seconds, in an int
        assertEquals(35791394, start(props("35791394", null)).getSessionTimeout());
    }

    @Test
    public void test_invalidTimeoutKeepsTheDefault() throws Exception {
        final Context context = start(props(null, null));
        for (final String value : new String[] { "0", "-1", "30m", "1.5", "35791395", "2147483647", "99999999999" }) {
            FessBoot.setupSessionConfig(context, props(value, null));
            assertEquals(30, context.getSessionTimeout(), value);
        }
    }

    @Test
    public void test_invalidCookieNameKeepsTheDefault() throws Exception {
        // a name a cookie cannot have would fail every new session
        for (final String name : new String[] { "my session", "a=b", "a;b", "a,b", "a\"b", "a/b", "\u30bb\u30c3\u30b7\u30e7\u30f3" }) {
            final Properties props = props(null, name);
            final Context context = tomcat.addContext("/" + Integer.toHexString(name.hashCode()), baseDir.getAbsolutePath());
            FessBoot.setupSessionConfig(context, props);
            assertNull(context.getServletContext().getSessionCookieConfig().getName(), name);
        }
    }

    private static Properties property(final String key, final String value) {
        final Properties props = new Properties();
        props.setProperty(key, value);
        return props;
    }

    @Test
    public void test_cookieSecure() throws Exception {
        final Context context = start(property("tomcat.sessionCookieSecure", " TRUE "));
        assertTrue(context.getServletContext().getSessionCookieConfig().isSecure());
    }

    @Test
    public void test_cookieSecureFromSystemProperty() throws Exception {
        System.setProperty("fess.tomcat.sessionCookieSecure", "true");
        assertTrue(start(null).getServletContext().getSessionCookieConfig().isSecure());
    }

    @Test
    public void test_cookieNotSecureByDefault() throws Exception {
        for (final String value : new String[] { "", "false", "yes" }) {
            final Context context = tomcat.addContext("/s" + value, baseDir.getAbsolutePath());
            FessBoot.setupSessionConfig(context, property("tomcat.sessionCookieSecure", value));
            assertFalse(context.getServletContext().getSessionCookieConfig().isSecure(), value);
        }
    }

    @Test
    public void test_trackingModes() throws Exception {
        // applied after web.xml, which says COOKIE
        final Context context = start(property("tomcat.sessionTrackingModes", "cookie, url"));
        assertEquals(Set.of(SessionTrackingMode.COOKIE, SessionTrackingMode.URL),
                context.getServletContext().getEffectiveSessionTrackingModes());
    }

    @Test
    public void test_invalidTrackingModesKeepTheDefault() throws Exception {
        // a typo, and SSL tracking without an SSL connector
        for (final String value : new String[] { "cookies", "ssl", "ssl,cookie", "," }) {
            System.setProperty("fess.tomcat.sessionTrackingModes", value);
            final Context context =
                    tomcat.addWebapp("/t" + Integer.toHexString(value.hashCode()), new File(baseDir, "app").getAbsolutePath());
            FessBoot.addSessionConfig(context, () -> new TomcatConfigProperties(null));
        }
        tomcat.start();
        for (final org.apache.catalina.Container child : tomcat.getHost().findChildren()) {
            final Context context = (Context) child;
            assertEquals(Set.of(SessionTrackingMode.COOKIE), context.getServletContext().getEffectiveSessionTrackingModes(),
                    context.getPath());
            assertEquals(LifecycleState.STARTED, context.getState(), context.getPath());
        }
    }

    @Test
    public void test_loadedConfigurationTakesTheOverrides() {
        System.setProperty("fess.tomcat.sessionTimeout", "5");
        // no configuration file, as when tomcat.config.path is not given
        final Properties loaded = new FessBoot(0, "") {
            Properties load() {
                loadServerConfigIfNeeds();
                return configProps;
            }
        }.load();
        assertEquals("5", loaded.getProperty("tomcat.sessionTimeout"));
    }
}
