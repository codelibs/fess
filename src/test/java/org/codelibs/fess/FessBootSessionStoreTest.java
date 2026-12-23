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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.util.Arrays;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import org.apache.catalina.Context;
import org.apache.catalina.Valve;
import org.apache.catalina.startup.Tomcat;
import org.codelibs.fess.tomcat.session.FessSessionManager;
import org.codelibs.fess.tomcat.session.FessSessionValve;
import org.codelibs.fess.tomcat.session.SessionCookieProcessor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class FessBootSessionStoreTest {

    private File baseDir;

    private Context context;

    private Tomcat tomcat;

    @BeforeEach
    public void setUp() throws Exception {
        baseDir = Files.createTempDirectory("fess-boot-session-test").toFile();
        tomcat = new Tomcat();
        tomcat.setBaseDir(baseDir.getAbsolutePath());
        context = tomcat.addContext("", baseDir.getAbsolutePath());
    }

    @AfterEach
    public void tearDown() throws Exception {
        tomcat.stop();
        tomcat.destroy();
        baseDir.delete();
    }

    private boolean hasSessionValve() {
        return Arrays.stream(context.getPipeline().getValves()).map(Valve::getClass).anyMatch(FessSessionValve.class::equals);
    }

    @Test
    public void test_opensearch_installsManagerAndValve() {
        FessBoot.setupSessionStore(context, "opensearch");
        assertInstanceOf(FessSessionManager.class, context.getManager());
        assertEquals(true, hasSessionValve());
    }

    @Test
    public void test_opensearch_installsTheFilterThatSavesBeforeTheResponseIsCommitted() {
        FessBoot.setupSessionStore(context, "opensearch");
        assertNotNull(context.findFilterDef("fessSessionFilter"));
        assertEquals("fessSessionFilter", context.findFilterMaps()[0].getFilterName());
        assertEquals("/*", context.findFilterMaps()[0].getURLPatterns()[0]);
    }

    @Test
    public void test_opensearch_isCaseInsensitiveAndTrimmed() {
        FessBoot.setupSessionStore(context, " OpenSearch ");
        assertInstanceOf(FessSessionManager.class, context.getManager());
    }

    @Test
    public void test_unset_changesNothing() {
        FessBoot.setupSessionStore(context, null);
        FessBoot.setupSessionStore(context, "");
        FessBoot.setupSessionStore(context, "memory");
        assertNull(context.getManager());
        assertFalse(hasSessionValve());
        assertNull(context.findFilterDef("fessSessionFilter"));
    }

    @Test
    public void test_unknownValue_isTreatedAsMemory() {
        FessBoot.setupSessionStore(context, "redis");
        assertNull(context.getManager());
        assertFalse(hasSessionValve());
        assertNotNull(context);
    }

    /** One request with the cookie of a session no node has in memory, answered with a new session. */
    private List<String> cookiesOfARequestWithASession(final Function<Map<String, Object>, Object> load) throws Exception {
        return cookiesOfARequestWithASession(load, manager -> {});
    }

    private List<String> cookiesOfARequestWithASession(final Function<Map<String, Object>, Object> load,
            final Consumer<FessSessionManager> setUp) throws Exception {
        context.setCookieProcessor(new SessionCookieProcessor());
        FessBoot.setupSessionStore(context, "opensearch");
        setUp.accept((FessSessionManager) context.getManager());
        Tomcat.addServlet(context, "session", new HttpServlet() {
            private static final long serialVersionUID = 1L;

            @Override
            protected void doGet(final HttpServletRequest request, final HttpServletResponse response) throws IOException {
                response.getWriter().write(request.getSession().getId());
            }
        });
        context.addServletMappingDecoded("/", "session");
        tomcat.setPort(0);
        tomcat.getConnector();
        tomcat.start();
        context.getServletContext().setAttribute(FessSessionManager.BRIDGE_ATTRIBUTE, Map.of(FessSessionManager.OP_LOAD, load));
        final HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + tomcat.getConnector().getLocalPort() + "/"))
                .header("Cookie", "JSESSIONID=stored")
                .build();
        final HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        return response.headers().allValues("Set-Cookie");
    }

    @Test
    public void test_opensearch_sessionThatCannotBeReadKeepsTheCookieOfTheClient() throws Exception {
        final List<String> cookies = cookiesOfARequestWithASession(args -> {
            throw new IllegalStateException("store down");
        });
        assertEquals(List.of(), cookies);
    }

    @Test
    public void test_opensearch_sessionThatKeepsFailingToBeReadIsReplaced() throws Exception {
        final List<String> cookies = cookiesOfARequestWithASession(args -> {
            throw new IllegalStateException("store down");
        }, manager -> {
            try {
                final Field limit = FessSessionManager.class.getDeclaredField("keepUnreadCookieMillis");
                limit.setAccessible(true);
                limit.setLong(manager, 0L);
            } catch (final ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        assertEquals(1, cookies.size(), cookies.toString());
    }

    @Test
    public void test_opensearch_sessionTheStoreDoesNotHaveIsReplaced() throws Exception {
        final List<String> cookies = cookiesOfARequestWithASession(args -> null);
        assertEquals(1, cookies.size(), cookies.toString());
    }
}
