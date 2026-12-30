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
package org.codelibs.fess.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import org.codelibs.fess.mylasta.direction.FessConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import jakarta.servlet.ServletContext;
import jakarta.servlet.SessionCookieConfig;
import jakarta.servlet.SessionTrackingMode;

public class FessPrepareFilterTest {

    private final FessPrepareFilter filter = new FessPrepareFilter();

    @TempDir
    Path tempDir;

    @Test
    public void test_duplicatedPlugins_namesThePluginAndBothJars() throws Exception {
        Files.writeString(tempDir.resolve("fess-script-ognl-15.8.0.jar"), "x");
        Files.writeString(tempDir.resolve("fess-script-ognl-15.9.0.jar"), "x");
        Files.writeString(tempDir.resolve("fess-ds-git-15.9.0.jar"), "x");

        final List<String> messages = FessPrepareFilter.duplicatedPlugins(tempDir);
        assertEquals(1, messages.size(), messages.toString());
        final String message = messages.get(0);
        assertTrue(message.contains("fess-script-ognl"), message);
        assertTrue(message.contains("fess-script-ognl-15.8.0.jar"), message);
        assertTrue(message.contains("fess-script-ognl-15.9.0.jar"), message);
        assertTrue(!message.contains("fess-ds-git"), message);
    }

    @Test
    public void test_duplicatedPlugins_isEmptyWhenEachPluginIsInstalledOnce() throws Exception {
        Files.writeString(tempDir.resolve("fess-webapp-mcp-15.9.0.jar"), "x");
        Files.writeString(tempDir.resolve("fess-webapp-mcp-client-15.9.0.jar"), "x");
        assertEquals(List.of(), FessPrepareFilter.duplicatedPlugins(tempDir));
    }

    @Test
    public void test_duplicatedPlugins_ignoresJarsThatAreNotPlugins() throws Exception {
        Files.writeString(tempDir.resolve("some-library-1.0.jar"), "x");
        Files.writeString(tempDir.resolve("some-library-2.0.jar"), "x");
        assertEquals(List.of(), FessPrepareFilter.duplicatedPlugins(tempDir));
    }

    @Test
    public void test_duplicatedPlugins_isEmptyWhenTheDirectoryIsAbsent() {
        assertEquals(List.of(), FessPrepareFilter.duplicatedPlugins(tempDir.resolve("none")));
    }

    private static void writeJar(final Path file) throws Exception {
        try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(Files.newOutputStream(file))) {
            out.putNextEntry(new java.util.zip.ZipEntry("META-INF/MANIFEST.MF"));
            out.write("Manifest-Version: 1.0\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.closeEntry();
        }
    }

    @Test
    public void test_unreadablePlugins_namesEachJarThatIsNotAZip() throws Exception {
        Files.write(tempDir.resolve("fess-ds-zero-15.10.0.jar"), new byte[0]);
        Files.writeString(tempDir.resolve("fess-ds-text-15.10.0.jar"), "this is text");
        writeJar(tempDir.resolve("fess-ds-good-15.10.0.jar"));
        final Path truncated = tempDir.resolve("fess-ds-trunc-15.10.0.jar");
        writeJar(truncated);
        final byte[] bytes = Files.readAllBytes(truncated);
        Files.write(truncated, java.util.Arrays.copyOf(bytes, bytes.length / 2));

        final List<String> messages = FessPrepareFilter.unreadablePlugins(tempDir);
        assertEquals(3, messages.size(), messages.toString());
        assertTrue(messages.get(0).contains("fess-ds-text-15.10.0.jar"), messages.toString());
        assertTrue(messages.get(0).contains("fess-setup remove plugin fess-ds-text"), messages.get(0));
        assertTrue(messages.get(1).contains("fess-ds-trunc-15.10.0.jar"), messages.toString());
        assertTrue(messages.get(2).contains("fess-ds-zero-15.10.0.jar"), messages.toString());
        assertTrue(messages.stream().noneMatch(m -> m.contains("fess-ds-good")), messages.toString());
    }

    @Test
    public void test_unreadablePlugins_ignoresFilesThatAreNotJars() throws Exception {
        Files.writeString(tempDir.resolve("readme.txt"), "x");
        writeJar(tempDir.resolve("fess-ds-good-15.10.0.jar"));
        assertEquals(List.of(), FessPrepareFilter.unreadablePlugins(tempDir));
    }

    @Test
    public void test_unreadablePlugins_isEmptyWhenTheDirectoryIsAbsent() {
        assertEquals(List.of(), FessPrepareFilter.unreadablePlugins(tempDir.resolve("none")));
    }

    @Test
    public void test_legacyCookieSecure() {
        assertEquals(Boolean.TRUE, configureLegacy("true", null).secure.get());
        assertEquals(Boolean.TRUE, configureLegacy("TRUE", null).secure.get());
    }

    @Test
    public void test_legacyCookieSecure_notSet() {
        // the cookie is left as tomcat_config.properties made it
        for (final String value : new String[] { null, "", "false" }) {
            assertNull(configureLegacy(value, null).secure.get(), String.valueOf(value));
        }
    }

    @Test
    public void test_legacyTrackingModes() {
        assertEquals(Set.of(SessionTrackingMode.URL), configureLegacy(null, "url").trackingModes.get());
        assertEquals(Set.of(SessionTrackingMode.COOKIE, SessionTrackingMode.URL), configureLegacy(null, "cookie, url").trackingModes.get());
    }

    @Test
    public void test_legacyTrackingModes_notSet() {
        // "cookie" is what fess_config.properties shipped: applying it would override tomcat_config.properties
        for (final String value : new String[] { null, "", " ", "cookie", " Cookie " }) {
            assertNull(configureLegacy(null, value).trackingModes.get(), String.valueOf(value));
        }
    }

    @Test
    public void test_legacyCookieSecure_appliedWhenTheTrackingModesAreInvalid() {
        final SessionContext context = new SessionContext();
        // the value is still refused, which the filter reports
        assertThrows(IllegalArgumentException.class,
                () -> filter.configureSessionCookie(context.servletContext(), legacySessionConfig("true", "cookies")));
        assertEquals(Boolean.TRUE, context.secure.get());
    }

    private SessionContext configureLegacy(final String secure, final String trackingModes) {
        final SessionContext context = new SessionContext();
        filter.configureSessionCookie(context.servletContext(), legacySessionConfig(secure, trackingModes));
        return context;
    }

    /** A configuration with the values that an installation set in fess_config.properties before 15.11. */
    private static FessConfig legacySessionConfig(final String secure, final String trackingModes) {
        return new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getOrDefault(final String propertyKey, final String defaultValue) {
                final String value = switch (propertyKey) {
                case "session.cookie.secure" -> secure;
                case "session.tracking.modes" -> trackingModes;
                default -> null;
                };
                return value != null ? value : defaultValue;
            }
        };
    }

    /** Records what is changed on a servlet context. */
    private class SessionContext {
        private final AtomicReference<Boolean> secure = new AtomicReference<>();

        private final AtomicReference<Object> trackingModes = new AtomicReference<>();

        private ServletContext servletContext() {
            final SessionCookieConfig sessionCookieConfig = (SessionCookieConfig) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[] { SessionCookieConfig.class }, (proxy, method, args) -> {
                        if ("setSecure".equals(method.getName())) {
                            secure.set((Boolean) args[0]);
                            return null;
                        }
                        return defaultReturn(method);
                    });
            return (ServletContext) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { ServletContext.class },
                    (proxy, method, args) -> {
                        if ("getSessionCookieConfig".equals(method.getName())) {
                            return sessionCookieConfig;
                        }
                        if ("setSessionTrackingModes".equals(method.getName())) {
                            trackingModes.set(args[0]);
                        }
                        return defaultReturn(method);
                    });
        }
    }

    private Object defaultReturn(final Method method) {
        final Class<?> returnType = method.getReturnType();
        if (boolean.class.equals(returnType)) {
            return Boolean.FALSE;
        }
        if (returnType.isPrimitive() && !void.class.equals(returnType)) {
            return Integer.valueOf(0);
        }
        return null;
    }
}
