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
package org.codelibs.fess.tomcat.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.util.List;

import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tests {@link SessionCookieProcessor} behind a running Tomcat, so that the cookies are the ones a client receives.
 */
public class SessionCookieProcessorTest {

    private static Tomcat tomcat;

    private static int port;

    @BeforeAll
    public static void startServer() throws Exception {
        final File baseDir = Files.createTempDirectory("fess-cookie-test").toFile();
        baseDir.deleteOnExit();
        tomcat = new Tomcat();
        tomcat.setBaseDir(baseDir.getAbsolutePath());
        tomcat.setPort(0);
        final Context context = tomcat.addContext("", baseDir.getAbsolutePath());
        context.setCookieProcessor(new SessionCookieProcessor());
        Tomcat.addServlet(context, "session", new HttpServlet() {
            private static final long serialVersionUID = 1L;

            @Override
            protected void service(final HttpServletRequest request, final HttpServletResponse response) throws IOException {
                request.getSession();
                if (request.getParameter("login") != null) {
                    request.setAttribute(SessionCookieProcessor.LOGIN_ATTRIBUTE, Boolean.TRUE);
                    request.changeSessionId();
                }
                response.addCookie(new Cookie("other", "1"));
                response.getWriter().write("ok");
            }
        });
        context.addServletMappingDecoded("/", "session");
        tomcat.getConnector();
        tomcat.start();
        port = tomcat.getConnector().getLocalPort();
    }

    @AfterAll
    public static void stopServer() throws Exception {
        tomcat.stop();
        tomcat.destroy();
    }

    private static List<String> cookies(final String method, final String path, final String... headers) throws Exception {
        final HttpRequest.Builder builder =
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).method(method, HttpRequest.BodyPublishers.noBody());
        if (headers.length > 0) {
            builder.headers(headers);
        }
        final HttpResponse<String> response = HttpClient.newHttpClient().send(builder.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        final List<String> cookies = response.headers().allValues("Set-Cookie");
        // only the session cookie is ever held back
        assertTrue(cookies.stream().anyMatch(c -> c.startsWith("other=")), cookies.toString());
        return cookies;
    }

    private static boolean sessionCookie(final List<String> cookies) {
        return cookies.stream().anyMatch(c -> c.startsWith("JSESSIONID="));
    }

    @Test
    public void test_crossSiteWriteWithoutSession_getsNoSessionCookie() throws Exception {
        assertFalse(sessionCookie(cookies("POST", "/", "Sec-Fetch-Site", "cross-site")));
        assertFalse(sessionCookie(cookies("POST", "/", "Origin", "http://other.example")));
        assertFalse(sessionCookie(cookies("POST", "/", "Origin", "null")));
        assertFalse(sessionCookie(cookies("DELETE", "/", "Origin", "https://other.example:8443")));
    }

    @Test
    public void test_crossSiteWriteWithSessionIdInTheUrl_getsNoSessionCookie() throws Exception {
        // the browser holds back its cookie whatever the path says, so an ID in the URL is not the user's session
        assertFalse(sessionCookie(cookies("POST", "/;jsessionid=other", "Sec-Fetch-Site", "cross-site")));
    }

    @Test
    public void test_otherRequests_getTheSessionCookie() throws Exception {
        assertTrue(sessionCookie(cookies("GET", "/", "Sec-Fetch-Site", "cross-site")));
        assertTrue(sessionCookie(cookies("POST", "/", "Sec-Fetch-Site", "same-origin")));
        assertTrue(sessionCookie(cookies("POST", "/", "Sec-Fetch-Site", "same-site")));
        assertTrue(sessionCookie(cookies("POST", "/", "Sec-Fetch-Site", "none")));
        // a client that is not a browser sends neither header
        assertTrue(sessionCookie(cookies("POST", "/")));
        // a plain HTTP origin, where the browser sends no Sec-Fetch-Site
        assertTrue(sessionCookie(cookies("POST", "/", "Origin", "http://127.0.0.1:" + port)));
        // behind a proxy that does not pass the Host header on
        assertTrue(sessionCookie(
                cookies("POST", "/", "Origin", "https://search.example", "X-Forwarded-Host", "search.example:443, proxy.internal")));
    }

    @Test
    public void test_crossSiteWriteWithSessionCookie_getsTheSessionCookie() throws Exception {
        assertTrue(sessionCookie(cookies("POST", "/", "Sec-Fetch-Site", "cross-site", "Cookie", "JSESSIONID=gone")));
    }

    @Test
    public void test_crossSiteLogin_getsTheSessionCookie() throws Exception {
        final List<String> cookies = cookies("POST", "/?login=true", "Sec-Fetch-Site", "cross-site");
        assertTrue(sessionCookie(cookies), cookies.toString());
    }
}
