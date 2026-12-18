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
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.codelibs.fess.entity.SearchRequestParams.SearchRequestType;
import org.codelibs.fess.helper.PopularWordHelper;
import org.codelibs.fess.helper.VirtualHostHelper;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Assertions;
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
 * Unit tests for {@link PopularWordsHandler}.
 *
 * <p>Verifies the wire contract for {@code GET /api/v2/popular-words}: the method
 * gate rejects non-GET with a structured 405 + {@code Allow: GET} (and runs before
 * the feature-flag check), the feature-disabled path returns a deterministic 400,
 * and the success envelope carries the popular-word payload keys. The popular-word
 * engine is not always wired in the unit JVM, so the envelope-shape test tolerates
 * either a real 200 or the structured 500 error envelope — same tolerance pattern as
 * the other v2 handler tests.</p>
 */
public class PopularWordsHandlerTest extends UnitFessTestCase {

    @Test
    public void test_popularWords_methodGate_rejectsPost() throws Exception {
        final PopularWordsHandler handler = new PopularWordsHandler();
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("/api/v2/popular-words").withMethod("POST"), res);
        assertEquals(405, res.status);
        final String body = res.body();
        assertTrue(body.contains("\"status\":1"), body);
        assertTrue(body.contains("\"code\":\"method_not_allowed\""), body);
        assertTrue(body.contains("method not allowed"), body);
        assertEquals("Allow header must be set on 405", "GET", res.getHeader("Allow"));
    }

    @Test
    public void test_popularWords_featureDisabled_returnsUnsupported() throws Exception {
        final PopularWordsHandler handler = new PopularWordsHandler();
        final CapturingResponse res = new CapturingResponse();
        try {
            ComponentUtil.getFessConfig().setWebApiPopularWord(false);
            handler.handle(new StubRequest("/api/v2/popular-words"), res);
            assertEquals(400, res.status);
            final String body = res.body();
            assertTrue(body.contains("\"status\":1"), body);
            assertTrue(body.contains("\"code\":\"invalid_request\""), body);
            assertTrue(body.contains("unsupported operation"), body);
        } finally {
            ComponentUtil.getFessConfig().setWebApiPopularWord(true);
        }
    }

    @Test
    public void test_popularWords_envelopeShape() throws Exception {
        final PopularWordsHandler handler = new PopularWordsHandler();
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("/api/v2/popular-words"), res);
        final String body = res.body();
        assertFalse(body.contains("\"version\""), body);
        if (res.status == 200) {
            assertTrue(body.contains("\"status\":0"), body);
            assertTrue(body.contains("\"record_count\""), body);
            assertTrue(body.contains("\"popular_words\""), body);
        } else {
            // No popular-word engine in this JVM → handler emits a structured 500.
            assertTrue(res.status == 500, "unexpected status " + res.status + ": " + body);
            assertTrue(body.contains("\"code\":\"internal_error\""), body);
        }
    }

    @Test
    public void test_popularWords_withoutLabel_leavesTagsAndExcludesToTheConfiguration() throws Exception {
        final List<Object[]> calls = registerRecordingHelpers(null);
        final CapturingResponse res = new CapturingResponse();
        new PopularWordsHandler().handle(new StubRequest("/api/v2/popular-words"), res);
        assertEquals(200, res.status, res.body());
        assertEquals(1, calls.size());
        // null makes PopularWordHelper apply suggest.popular.word.tags and suggest.popular.word.excludes
        assertNull(calls.get(0)[0]);
        assertNull(calls.get(0)[1]);
    }

    @Test
    public void test_popularWords_withLabel_usesTheRequestedTags() throws Exception {
        final List<Object[]> calls = registerRecordingHelpers(null);
        final Map<String, String[]> params = new HashMap<>();
        params.put("label", new String[] { "sgblbl" });
        new PopularWordsHandler().handle(new StubRequest("/api/v2/popular-words", params), new CapturingResponse());
        assertEquals(1, calls.size());
        Assertions.assertArrayEquals(new String[] { "sgblbl" }, (String[]) calls.get(0)[0]);
        assertNull(calls.get(0)[1]);
    }

    @Test
    public void test_popularWords_virtualHostWithoutLabel_requiresTheVirtualHostTag() throws Exception {
        final List<Object[]> calls = registerRecordingHelpers("vhost1");
        new PopularWordsHandler().handle(new StubRequest("/api/v2/popular-words"), new CapturingResponse());
        assertEquals(1, calls.size());
        // no tag to choose from, and suggest.popular.word.tags stays out of a virtual host as before
        Assertions.assertArrayEquals(new String[0], (String[]) calls.get(0)[0]);
        assertNull(calls.get(0)[1]);
        assertEquals("vhost1", calls.get(0)[2]);
    }

    @Test
    public void test_popularWords_virtualHostWithLabel_requiresTheVirtualHostTagBesideTheLabel() throws Exception {
        final List<Object[]> calls = registerRecordingHelpers("vhost1");
        final Map<String, String[]> params = new HashMap<>();
        params.put("label", new String[] { "sgblbl" });
        new PopularWordsHandler().handle(new StubRequest("/api/v2/popular-words", params), new CapturingResponse());
        assertEquals(1, calls.size());
        Assertions.assertArrayEquals(new String[] { "sgblbl" }, (String[]) calls.get(0)[0]);
        assertEquals("vhost1", calls.get(0)[2]);
    }

    @Test
    public void test_popularWords_paramsAtTheLimits_areAccepted() throws Exception {
        final int maxLen = ComponentUtil.getFessConfig().getApiParamMaxLengthOrDefault();
        final int maxItems = ComponentUtil.getFessConfig().getApiParamMaxArraySizeOrDefault();
        final List<Object[]> calls = registerRecordingHelpers(null);
        final Map<String, String[]> params = new HashMap<>();
        params.put("seed", new String[] { "s".repeat(maxLen) });
        params.put("label", labelValues(maxItems, maxLen));
        params.put("field", labelValues(maxItems, maxLen));
        final CapturingResponse res = new CapturingResponse();
        new PopularWordsHandler().handle(new StubRequest("/api/v2/popular-words", params), res);
        assertEquals(200, res.status, res.body());
        assertEquals(1, calls.size());
    }

    @Test
    public void test_popularWords_overLongSeed_isInvalidRequest() throws Exception {
        final int maxLen = ComponentUtil.getFessConfig().getApiParamMaxLengthOrDefault();
        assertInvalidRequest("seed", new String[] { "s".repeat(maxLen + 1) });
    }

    @Test
    public void test_popularWords_tooManyLabels_isInvalidRequest() throws Exception {
        final int maxItems = ComponentUtil.getFessConfig().getApiParamMaxArraySizeOrDefault();
        assertInvalidRequest("label", labelValues(maxItems + 1, 5));
    }

    @Test
    public void test_popularWords_overLongLabel_isInvalidRequest() throws Exception {
        final int maxLen = ComponentUtil.getFessConfig().getApiParamMaxLengthOrDefault();
        assertInvalidRequest("label", new String[] { "l".repeat(maxLen + 1) });
    }

    @Test
    public void test_popularWords_tooManyFields_isInvalidRequest() throws Exception {
        final int maxItems = ComponentUtil.getFessConfig().getApiParamMaxArraySizeOrDefault();
        assertInvalidRequest("field", labelValues(maxItems + 1, 5));
    }

    @Test
    public void test_popularWords_overLongField_isInvalidRequest() throws Exception {
        final int maxLen = ComponentUtil.getFessConfig().getApiParamMaxLengthOrDefault();
        assertInvalidRequest("field", new String[] { "f".repeat(maxLen + 1) });
    }

    private static String[] labelValues(final int count, final int length) {
        final String[] values = new String[count];
        for (int i = 0; i < count; i++) {
            values[i] = String.format("%0" + length + "d", i);
        }
        return values;
    }

    private void assertInvalidRequest(final String name, final String[] values) throws Exception {
        final List<Object[]> calls = registerRecordingHelpers(null);
        final Map<String, String[]> params = new HashMap<>();
        params.put(name, values);
        final CapturingResponse res = new CapturingResponse();
        new PopularWordsHandler().handle(new StubRequest("/api/v2/popular-words", params), res);
        assertEquals(400, res.status, res.body());
        assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
        assertEquals(0, calls.size());
    }

    private static List<Object[]> registerRecordingHelpers(final String virtualHostKey) {
        final List<Object[]> calls = new ArrayList<>();
        ComponentUtil.register(new VirtualHostHelper() {
            @Override
            public String getVirtualHostKey() {
                return virtualHostKey;
            }
        }, "virtualHostHelper");
        ComponentUtil.register(new PopularWordHelper() {
            @Override
            public List<String> getWordList(final SearchRequestType searchRequestType, final String seed, final String[] tags,
                    final String[] roles, final String[] fields, final String[] excludes, final String requiredTag) {
                calls.add(new Object[] { tags, excludes, requiredTag });
                return List.of("zsgbpop1");
            }
        }, "popularWordHelper");
        return calls;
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
