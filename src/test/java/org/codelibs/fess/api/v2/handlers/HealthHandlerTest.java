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
package org.codelibs.fess.api.v2.handlers;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;

import org.codelibs.fesen.opensearch.action.admin.cluster.health.ClusterHealthResponse;
import org.codelibs.fesen.opensearch.cluster.health.ClusterHealthStatus;
import org.codelibs.fess.entity.PingResponse;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

import jakarta.servlet.AsyncContext;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpUpgradeHandler;
import jakarta.servlet.http.Part;

/**
 * Unit tests for {@link HealthHandler}.
 *
 * <p>Verifies the wire contract for {@code GET /api/v2/health}: the method gate
 * rejects non-GET requests with a structured 405 + {@code Allow: GET}, and the
 * success envelope carries the engine status keys. The embedded search engine is
 * not always wired in the unit JVM, so the envelope-shape test tolerates either a
 * real 200 or the structured 503/500 error envelope the handler emits when
 * {@code ping()} is unavailable — same tolerance pattern as the other v2 handler
 * tests.</p>
 */
public class HealthHandlerTest extends UnitFessTestCase {

    @Test
    public void test_health_methodGate_rejectsPost() throws Exception {
        final HealthHandler handler = new HealthHandler();
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("/api/v2/health").withMethod("POST"), res);
        assertEquals(405, res.status);
        final String body = res.body();
        assertTrue(body.contains("\"status\":1"), body);
        assertTrue(body.contains("\"code\":\"method_not_allowed\""), body);
        assertTrue(body.contains("method not allowed"), body);
        assertEquals("Allow header must be set on 405", "GET", res.getHeader("Allow"));
    }

    @Test
    public void test_health_methodGate_rejectsDelete() throws Exception {
        final HealthHandler handler = new HealthHandler();
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("/api/v2/health").withMethod("DELETE"), res);
        assertEquals(405, res.status);
        final String body = res.body();
        assertTrue(body.contains("\"status\":1"), body);
        assertTrue(body.contains("\"code\":\"method_not_allowed\""), body);
        assertEquals("Allow header must be set on 405", "GET", res.getHeader("Allow"));
    }

    @Test
    public void test_health_envelopeShape() throws Exception {
        final HealthHandler handler = new HealthHandler();
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("/api/v2/health"), res);
        final String body = res.body();
        // The v2 envelope never carries a "version" key, on either the happy or failure path.
        assertFalse(body.contains("\"version\""), body);
        // cluster_name is intentionally not exposed by the anonymous health endpoint to avoid
        // leaking the OpenSearch cluster name; verify on every path (success / 503 / 500).
        assertFalse(body.contains("\"cluster_name\""), body);
        if (res.status == 200) {
            assertTrue(body.contains("\"status\":0"), body);
            assertTrue(body.contains("\"engine\""), body);
            assertTrue(body.contains("\"ping_status\""), body);
        } else {
            // No engine in this JVM. A red cluster and an unreachable engine are both reported
            // as 503 service_unavailable, and both keep the engine snapshot in the details, so
            // a monitoring client always has a status to show. This endpoint never answers 500.
            assertEquals(503, res.status, body);
            assertTrue(body.contains("\"code\":\"service_unavailable\""), body);
            assertTrue(body.contains("\"engine\""), body);
            assertTrue(body.contains("\"ping_status\""), body);
        }
    }

    /**
     * A monitor polls the endpoint for as long as the engine is away, so a refused connection is logged as
     * one line naming the cause, not as a stack trace per poll.
     */
    @Test
    public void test_health_refusedConnection_logsOneLineWithoutStackTrace() throws Exception {
        final HealthHandler handler = new HealthHandler() {
            @Override
            protected PingResponse ping() {
                throw new org.codelibs.curl.CurlException("Failed to access to http://localhost:9200/",
                        new java.net.ConnectException("Connection refused"));
            }
        };
        final LogCapturingAppender appender = LogCapturingAppender.attach(HealthHandler.class);
        try {
            final CapturingResponse res = new CapturingResponse();
            handler.handle(new StubRequest("/api/v2/health"), res);
            assertEquals(503, res.status, res.body());
            final java.util.List<org.apache.logging.log4j.core.LogEvent> warnings = appender.eventsAt(org.apache.logging.log4j.Level.WARN);
            assertEquals(1, warnings.size(), warnings.toString());
            assertTrue(
                    warnings.get(0).getMessage().getFormattedMessage().contains("(cause: java.net.ConnectException: Connection refused)"),
                    warnings.get(0).getMessage().getFormattedMessage());
            assertTrue(warnings.get(0).getThrown() == null, "no stack trace for a refused connection");
        } finally {
            appender.detach();
        }
    }

    /**
     * An unreachable engine is the outcome an operator most needs the endpoint to report, and
     * the one the exception path used to turn into an undocumented 500 with no engine details.
     */
    @Test
    public void test_health_unreachableEngine_isServiceUnavailableWithDetails() throws Exception {
        final HealthHandler handler = new HealthHandler() {
            @Override
            protected PingResponse ping() {
                throw new IllegalStateException("node is not available");
            }
        };
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("/api/v2/health"), res);
        final String body = res.body();
        assertEquals(503, res.status, body);
        assertTrue(body.contains("\"code\":\"service_unavailable\""), body);
        assertTrue(body.contains("\"status\":\"UNAVAILABLE\""), body);
        assertTrue(body.contains("\"ping_status\""), body);
        assertFalse(body.contains("\"cluster_name\""), body);
        // Same as /api/v2/search: a 503 for an unavailable engine tells the client when to retry.
        assertEquals("5", res.getHeader("Retry-After"));
    }

    private HealthHandler handlerOf(final ClusterHealthStatus status, final boolean writeBlocked) {
        return new HealthHandler() {
            @Override
            protected PingResponse ping() {
                return new PingResponse(new ClusterHealthResponse() {
                    @Override
                    public String getClusterName() {
                        return "test-cluster";
                    }

                    @Override
                    public ClusterHealthStatus getStatus() {
                        return status;
                    }

                    @Override
                    public boolean isTimedOut() {
                        return false;
                    }
                });
            }

            @Override
            protected boolean isWriteBlocked() {
                return writeBlocked;
            }
        };
    }

    /**
     * A full disk puts a read-only block on every index while the cluster health stays green: the endpoint
     * must not report that as healthy, and must not say why (it is anonymous).
     */
    @Test
    public void test_health_greenClusterWithWriteBlock_isYellowWithoutDetails() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        handlerOf(ClusterHealthStatus.GREEN, true).handle(new StubRequest("/api/v2/health"), res);
        final String body = res.body();
        assertEquals(200, res.status, body);
        assertTrue(body.contains("\"status\":\"YELLOW\""), body);
        assertTrue(body.contains("\"ping_status\":0"), body);
        assertFalse(body.toLowerCase().contains("block"), body);
        assertFalse(body.toLowerCase().contains("read"), body);
        assertFalse(body.contains("\"cluster_name\""), body);
    }

    @Test
    public void test_health_greenClusterWithoutWriteBlock_isGreen() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        handlerOf(ClusterHealthStatus.GREEN, false).handle(new StubRequest("/api/v2/health"), res);
        assertEquals(200, res.status, res.body());
        assertTrue(res.body().contains("\"status\":\"GREEN\""), res.body());
    }

    @Test
    public void test_health_yellowClusterStaysYellow() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        handlerOf(ClusterHealthStatus.YELLOW, true).handle(new StubRequest("/api/v2/health"), res);
        assertEquals(200, res.status, res.body());
        assertTrue(res.body().contains("\"status\":\"YELLOW\""), res.body());
    }

    @Test
    public void test_health_redClusterStaysUnavailable() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        handlerOf(ClusterHealthStatus.RED, true).handle(new StubRequest("/api/v2/health"), res);
        assertEquals(503, res.status, res.body());
        assertTrue(res.body().contains("\"status\":\"RED\""), res.body());
    }

    /** Minimal HttpServletResponse stub — local copy of SearchApiV2ManagerTest.CapturingResponse. */
    private static class CapturingResponse implements HttpServletResponse {
        final StringWriter sw = new StringWriter();
        final PrintWriter writer = new PrintWriter(sw);
        int status = 200;
        String contentType;
        final java.util.Map<String, String> headers = new java.util.HashMap<>();

        String body() {
            writer.flush();
            return sw.toString();
        }

        @Override
        public void setStatus(final int sc) {
            this.status = sc;
        }

        @Override
        public int getStatus() {
            return status;
        }

        @Override
        public void setContentType(final String type) {
            this.contentType = type;
        }

        @Override
        public String getContentType() {
            return contentType;
        }

        @Override
        public PrintWriter getWriter() throws IOException {
            return writer;
        }

        @Override
        public String getCharacterEncoding() {
            return "UTF-8";
        }

        @Override
        public void setCharacterEncoding(final String s) {
        }

        @Override
        public jakarta.servlet.ServletOutputStream getOutputStream() {
            throw new UnsupportedOperationException();
        }

        @Override
        public void setContentLength(final int len) {
        }

        @Override
        public void setContentLengthLong(final long len) {
        }

        @Override
        public void setBufferSize(final int size) {
        }

        @Override
        public int getBufferSize() {
            return 0;
        }

        @Override
        public void flushBuffer() {
        }

        @Override
        public void resetBuffer() {
        }

        @Override
        public boolean isCommitted() {
            return false;
        }

        @Override
        public void reset() {
        }

        @Override
        public void setLocale(final java.util.Locale loc) {
        }

        @Override
        public java.util.Locale getLocale() {
            return java.util.Locale.ROOT;
        }

        @Override
        public void addCookie(final jakarta.servlet.http.Cookie cookie) {
        }

        @Override
        public boolean containsHeader(final String name) {
            return false;
        }

        @Override
        public String encodeURL(final String url) {
            return url;
        }

        @Override
        public String encodeRedirectURL(final String url) {
            return url;
        }

        @Override
        public void sendError(final int sc, final String msg) {
        }

        @Override
        public void sendError(final int sc) {
        }

        @Override
        public void sendRedirect(final String location) {
        }

        @Override
        public void sendRedirect(final String location, final int sc) {
        }

        @Override
        public void sendRedirect(final String location, final boolean clearBuffer) {
        }

        @Override
        public void sendRedirect(final String location, final int sc, final boolean clearBuffer) {
        }

        @Override
        public void setDateHeader(final String name, final long date) {
        }

        @Override
        public void addDateHeader(final String name, final long date) {
        }

        @Override
        public void setHeader(final String name, final String value) {
            headers.put(name, value);
        }

        @Override
        public void addHeader(final String name, final String value) {
            headers.put(name, value);
        }

        @Override
        public void setIntHeader(final String name, final int value) {
        }

        @Override
        public void addIntHeader(final String name, final int value) {
        }

        @Override
        public String getHeader(final String name) {
            return headers.get(name);
        }

        @Override
        public java.util.Collection<String> getHeaders(final String name) {
            final String v = headers.get(name);
            return v == null ? java.util.Collections.emptyList() : java.util.Collections.singletonList(v);
        }

        @Override
        public java.util.Collection<String> getHeaderNames() {
            return headers.keySet();
        }
    }

    /** Minimal HttpServletRequest stub — local copy of SearchApiV2ManagerTest.StubRequest. */
    private static class StubRequest implements HttpServletRequest {
        private final String uri;
        private final Map<String, Object> attrs = new HashMap<>();
        private final Map<String, String[]> params;
        private String method = "GET";

        StubRequest(final String uri) {
            this(uri, Collections.emptyMap());
        }

        StubRequest(final String uri, final Map<String, String[]> params) {
            this.uri = uri;
            this.params = params == null ? Collections.emptyMap() : params;
        }

        StubRequest withMethod(final String m) {
            this.method = m;
            return this;
        }

        @Override
        public String getServletPath() {
            return uri;
        }

        @Override
        public String getMethod() {
            return method;
        }

        @Override
        public String getRequestURI() {
            return uri;
        }

        @Override
        public String getContextPath() {
            return "";
        }

        @Override
        public Object getAttribute(final String name) {
            return attrs.get(name);
        }

        @Override
        public void setAttribute(final String name, final Object value) {
            if (value == null) {
                attrs.remove(name);
            } else {
                attrs.put(name, value);
            }
        }

        @Override
        public void removeAttribute(final String name) {
            attrs.remove(name);
        }

        @Override
        public Enumeration<String> getAttributeNames() {
            return Collections.enumeration(attrs.keySet());
        }

        @Override
        public RequestDispatcher getRequestDispatcher(final String path) {
            return null;
        }

        @Override
        public String getAuthType() {
            throw new UnsupportedOperationException();
        }

        @Override
        public jakarta.servlet.http.Cookie[] getCookies() {
            throw new UnsupportedOperationException();
        }

        @Override
        public long getDateHeader(final String name) {
            throw new UnsupportedOperationException();
        }

        @Override
        public String getHeader(final String name) {
            return null;
        }

        @Override
        public Enumeration<String> getHeaders(final String name) {
            return Collections.emptyEnumeration();
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            return Collections.emptyEnumeration();
        }

        @Override
        public int getIntHeader(final String name) {
            return -1;
        }

        @Override
        public String getPathInfo() {
            return null;
        }

        @Override
        public String getPathTranslated() {
            return null;
        }

        @Override
        public String getQueryString() {
            return null;
        }

        @Override
        public String getRemoteUser() {
            return null;
        }

        @Override
        public boolean isUserInRole(final String role) {
            return false;
        }

        @Override
        public java.security.Principal getUserPrincipal() {
            return null;
        }

        @Override
        public String getRequestedSessionId() {
            return null;
        }

        @Override
        public StringBuffer getRequestURL() {
            return new StringBuffer(uri);
        }

        @Override
        public HttpSession getSession(final boolean create) {
            return null;
        }

        @Override
        public HttpSession getSession() {
            return null;
        }

        @Override
        public String changeSessionId() {
            return null;
        }

        @Override
        public boolean isRequestedSessionIdValid() {
            return false;
        }

        @Override
        public boolean isRequestedSessionIdFromCookie() {
            return false;
        }

        @Override
        public boolean isRequestedSessionIdFromURL() {
            return false;
        }

        @Override
        public boolean authenticate(final HttpServletResponse response) {
            return false;
        }

        @Override
        public void login(final String username, final String password) {
        }

        @Override
        public void logout() {
        }

        @Override
        public java.util.Collection<Part> getParts() {
            return Collections.emptyList();
        }

        @Override
        public Part getPart(final String name) {
            return null;
        }

        @Override
        public <T extends HttpUpgradeHandler> T upgrade(final Class<T> handlerClass) {
            return null;
        }

        @Override
        public String getCharacterEncoding() {
            return null;
        }

        @Override
        public void setCharacterEncoding(final String env) {
        }

        @Override
        public int getContentLength() {
            return 0;
        }

        @Override
        public long getContentLengthLong() {
            return 0;
        }

        @Override
        public String getContentType() {
            return null;
        }

        @Override
        public ServletInputStream getInputStream() {
            throw new UnsupportedOperationException();
        }

        @Override
        public String getParameter(final String name) {
            final String[] vals = params.get(name);
            return vals == null || vals.length == 0 ? null : vals[0];
        }

        @Override
        public Enumeration<String> getParameterNames() {
            return Collections.enumeration(params.keySet());
        }

        @Override
        public String[] getParameterValues(final String name) {
            return params.get(name);
        }

        @Override
        public Map<String, String[]> getParameterMap() {
            return Collections.unmodifiableMap(params);
        }

        @Override
        public String getProtocol() {
            return "HTTP/1.1";
        }

        @Override
        public String getScheme() {
            return "http";
        }

        @Override
        public String getServerName() {
            return "localhost";
        }

        @Override
        public int getServerPort() {
            return 8080;
        }

        @Override
        public java.io.BufferedReader getReader() {
            throw new UnsupportedOperationException();
        }

        @Override
        public String getRemoteAddr() {
            return "127.0.0.1";
        }

        @Override
        public String getRemoteHost() {
            return "localhost";
        }

        @Override
        public java.util.Locale getLocale() {
            return java.util.Locale.ROOT;
        }

        @Override
        public Enumeration<java.util.Locale> getLocales() {
            return Collections.enumeration(java.util.Collections.singleton(java.util.Locale.ROOT));
        }

        @Override
        public boolean isSecure() {
            return false;
        }

        @Override
        public int getRemotePort() {
            return 0;
        }

        @Override
        public String getLocalName() {
            return "localhost";
        }

        @Override
        public String getLocalAddr() {
            return "127.0.0.1";
        }

        @Override
        public int getLocalPort() {
            return 8080;
        }

        @Override
        public ServletContext getServletContext() {
            throw new UnsupportedOperationException();
        }

        @Override
        public AsyncContext startAsync() {
            throw new UnsupportedOperationException();
        }

        @Override
        public AsyncContext startAsync(final ServletRequest req, final ServletResponse resp) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isAsyncStarted() {
            return false;
        }

        @Override
        public boolean isAsyncSupported() {
            return false;
        }

        @Override
        public AsyncContext getAsyncContext() {
            throw new UnsupportedOperationException();
        }

        @Override
        public DispatcherType getDispatcherType() {
            return DispatcherType.REQUEST;
        }

        @Override
        public String getRequestId() {
            return "";
        }

        @Override
        public String getProtocolRequestId() {
            return "";
        }

        @Override
        public jakarta.servlet.ServletConnection getServletConnection() {
            return null;
        }
    }
}
