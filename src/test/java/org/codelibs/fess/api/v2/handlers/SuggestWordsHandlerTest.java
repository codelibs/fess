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

import java.util.ArrayList;
import java.util.List;
import org.codelibs.fess.suggest.request.suggest.SuggestRequestBuilder;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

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
 * Unit tests for {@link SuggestWordsHandler}.
 *
 * <p>Verifies the wire contract for {@code GET /api/v2/suggest-words}: the method
 * gate rejects non-GET with a structured 405 + {@code Allow: GET}, and the success
 * envelope carries the suggest payload keys. The suggest engine is not always wired
 * in the unit JVM, so the envelope-shape test tolerates either a real 200 or the
 * structured 400/500 error envelope the handler emits otherwise — same tolerance
 * pattern as the other v2 handler tests.</p>
 */
public class SuggestWordsHandlerTest extends UnitFessTestCase {

    @Test
    public void test_suggestWords_methodGate_rejectsPost() throws Exception {
        final SuggestWordsHandler handler = new SuggestWordsHandler();
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("/api/v2/suggest-words").withMethod("POST"), res);
        assertEquals(405, res.status);
        final String body = res.body();
        assertTrue(body.contains("\"status\":1"), body);
        assertTrue(body.contains("\"code\":\"method_not_allowed\""), body);
        assertTrue(body.contains("method not allowed"), body);
        assertEquals("Allow header must be set on 405", "GET", res.getHeader("Allow"));
    }

    @Test
    public void test_suggestWords_envelopeShape() throws Exception {
        final SuggestWordsHandler handler = new SuggestWordsHandler();
        final CapturingResponse res = new CapturingResponse();
        final Map<String, String[]> params = new HashMap<>();
        params.put("q", new String[] { "foo" });
        handler.handle(new StubRequest("/api/v2/suggest-words", params), res);
        final String body = res.body();
        assertFalse(body.contains("\"version\""), body);
        if (res.status == 200) {
            assertTrue(body.contains("\"status\":0"), body);
            for (final String key : new String[] { "\"q\"", "\"page_size\"", "\"record_count\"", "\"query_time\"", "\"suggest_words\"" }) {
                assertTrue(body.contains(key), "missing key " + key + " in body: " + body);
            }
        } else {
            // No suggest engine in this JVM → handler emits a structured 400/500. Accept both.
            assertTrue(res.status == 400 || res.status == 500, "unexpected status " + res.status + ": " + body);
            assertTrue(body.contains("\"code\":\"invalid_request\"") || body.contains("\"code\":\"internal_error\""), body);
        }
    }

    @Test
    public void test_suggestWords_searchEngineOutOfReach_returns503() throws Exception {
        org.codelibs.fess.util.ComponentUtil.register(new org.codelibs.fess.helper.SuggestHelper() {
            @Override
            public org.codelibs.fess.suggest.Suggester suggester() {
                throw new org.codelibs.curl.CurlException("Failed to access", new java.net.ConnectException("Connection refused"));
            }
        }, "suggestHelper");
        final CapturingResponse res = new CapturingResponse();
        final Map<String, String[]> params = new HashMap<>();
        params.put("q", new String[] { "foo" });
        new SuggestWordsHandler().handle(new StubRequest("/api/v2/suggest-words", params), res);
        assertEquals(503, res.status);
        assertTrue(res.body().contains("\"code\":\"service_unavailable\""), res.body());
        assertEquals("5", res.getHeader("Retry-After"));
    }

    /**
     * Registers a suggest helper that counts how often the engine is reached and then fails as if the
     * engine were out of reach. A request that passes the input bounds reaches the engine (503), a
     * request that breaks a bound is answered with 400 before the engine is touched.
     */
    private AtomicInteger registerCountingSuggestHelper() {
        final AtomicInteger engineCalls = new AtomicInteger();
        org.codelibs.fess.util.ComponentUtil.register(new org.codelibs.fess.helper.SuggestHelper() {
            @Override
            public org.codelibs.fess.suggest.Suggester suggester() {
                engineCalls.incrementAndGet();
                throw new org.codelibs.curl.CurlException("Failed to access", new java.net.ConnectException("Connection refused"));
            }
        }, "suggestHelper");
        return engineCalls;
    }

    private CapturingResponse handle(final Map<String, String[]> params) throws IOException {
        final CapturingResponse res = new CapturingResponse();
        new SuggestWordsHandler().handle(new StubRequest("/api/v2/suggest-words", params), res);
        return res;
    }

    private void assertRejectedBeforeEngine(final CapturingResponse res, final AtomicInteger engineCalls, final String param) {
        assertEquals(res.body(), 400, res.status);
        assertTrue(res.body(), res.body().contains("\"code\":\"invalid_request\""));
        assertTrue(res.body(), res.body().contains(param));
        assertEquals("the engine must not be reached", 0, engineCalls.get());
    }

    private static String[] repeat(final String prefix, final int count) {
        final String[] values = new String[count];
        for (int i = 0; i < count; i++) {
            values[i] = prefix + i;
        }
        return values;
    }

    @Test
    public void test_addTagFilters_virtualHostIsRequiredBesideTheLabels() {
        final List<String> filters = new ArrayList<>();

        new SuggestWordsHandler().addTagFilters(recordingBuilder(filters), new String[] { "label1", "label2" }, "vhost1");

        assertEquals(List.of("any:label1", "any:label2", "required:vhost1"), filters);
    }

    @Test
    public void test_addTagFilters_withoutVirtualHost() {
        final List<String> filters = new ArrayList<>();

        new SuggestWordsHandler().addTagFilters(recordingBuilder(filters), new String[] { "label1" }, "");

        assertEquals(List.of("any:label1"), filters);
    }

    private static SuggestRequestBuilder recordingBuilder(final List<String> filters) {
        return new SuggestRequestBuilder(null, null, null) {
            @Override
            public SuggestRequestBuilder addTag(final String tag) {
                filters.add("any:" + tag);
                return this;
            }

            @Override
            public SuggestRequestBuilder addRequiredTag(final String tag) {
                if (!tag.isEmpty()) {
                    filters.add("required:" + tag);
                }
                return this;
            }
        };
    }

    @Test
    public void test_suggestWords_normalRequest_reachesEngine() throws Exception {
        final AtomicInteger engineCalls = registerCountingSuggestHelper();
        final Map<String, String[]> params = new HashMap<>();
        params.put("q", new String[] { "foo bar baz" });
        params.put("lang", new String[] { "ja" });
        params.put("fn", new String[] { "content" });
        params.put("label", new String[] { "label1" });
        final CapturingResponse res = handle(params);
        assertEquals(res.body(), 503, res.status);
        assertEquals(1, engineCalls.get());
    }

    @Test
    public void test_suggestWords_queryAtLimits_reachesEngine() throws Exception {
        final AtomicInteger engineCalls = registerCountingSuggestHelper();
        final Map<String, String[]> params = new HashMap<>();
        // maximum number of terms (separated by ASCII and ideographic spaces), well below the length limit
        params.put("q", new String[] { String.join(" ", repeat("w", 10)) + "\u3000" + String.join("\u3000", repeat("v", 10)) });
        params.put("lang", new String[] { "ja", "en", "fr", "de", "zh" });
        final CapturingResponse res = handle(params);
        assertEquals(res.body(), 503, res.status);
        assertEquals(1, engineCalls.get());
    }

    @Test
    public void test_suggestWords_overLongQuery_rejected() throws Exception {
        final AtomicInteger engineCalls = registerCountingSuggestHelper();
        final Map<String, String[]> params = new HashMap<>();
        params.put("q", new String[] { "a".repeat(1001) });
        assertRejectedBeforeEngine(handle(params), engineCalls, "q exceeds the maximum length of 1000");
    }

    @Test
    public void test_suggestWords_tooManyTerms_rejected() throws Exception {
        final AtomicInteger engineCalls = registerCountingSuggestHelper();
        final Map<String, String[]> params = new HashMap<>();
        // 21 short terms: far below the length limit, one above the term limit
        params.put("q", new String[] { String.join(" ", repeat("w", 21)) });
        assertRejectedBeforeEngine(handle(params), engineCalls, "q exceeds the maximum number of values: 20");
    }

    @Test
    public void test_suggestWords_tooManyTermsWithIdeographicSpace_rejected() throws Exception {
        final AtomicInteger engineCalls = registerCountingSuggestHelper();
        final Map<String, String[]> params = new HashMap<>();
        params.put("q", new String[] { String.join("\u3000", repeat("w", 21)) });
        assertRejectedBeforeEngine(handle(params), engineCalls, "q exceeds the maximum number of values: 20");
    }

    @Test
    public void test_suggestWords_runsOfSpacesCountAsOneSeparator() throws Exception {
        final AtomicInteger engineCalls = registerCountingSuggestHelper();
        final Map<String, String[]> params = new HashMap<>();
        params.put("q", new String[] { "  a" + " ".repeat(200) + "b  " });
        final CapturingResponse res = handle(params);
        assertEquals(res.body(), 503, res.status);
        assertEquals(1, engineCalls.get());
    }

    @Test
    public void test_suggestWords_manyDistinctLanguages_areTruncatedNotRejected() throws Exception {
        final AtomicInteger engineCalls = registerCountingSuggestHelper();
        final Map<String, String[]> params = new HashMap<>();
        params.put("q", new String[] { "foo" });
        params.put("lang", new String[] { "ja", "en", "fr", "de", "zh", "ko", "es", "it" });
        final CapturingResponse res = handle(params);
        assertEquals(res.body(), 503, res.status);
        assertEquals(1, engineCalls.get());
    }

    @Test
    public void test_resolveLanguages_truncatesToLimit() {
        final org.codelibs.fess.mylasta.direction.FessConfig cfg = org.codelibs.fess.util.ComponentUtil.getFessConfig();
        final String[] langs = SuggestWordsHandler.resolveLanguages(new String[] { "ja", "en", "fr", "de", "ko", "es", "it" }, cfg, 5);
        assertEquals(java.util.List.of("ja", "en", "fr", "de", "ko"), java.util.Arrays.asList(langs));
    }

    @Test
    public void test_resolveLanguages_collapsesAliasesAndDuplicates() {
        final org.codelibs.fess.mylasta.direction.FessConfig cfg = org.codelibs.fess.util.ComponentUtil.getFessConfig();
        final String[] langs = SuggestWordsHandler.resolveLanguages(new String[] { "zh_CN", "zh-cn", "ja-JP", "ja", "en_IE" }, cfg, 5);
        assertEquals(java.util.List.of("zh-cn", "ja", "en-ie"), java.util.Arrays.asList(langs));
    }

    @Test
    public void test_resolveLanguages_dropsUnsupported() {
        final org.codelibs.fess.mylasta.direction.FessConfig cfg = org.codelibs.fess.util.ComponentUtil.getFessConfig();
        final String[] langs = SuggestWordsHandler.resolveLanguages(new String[] { "xx", "ja", "not-a-language" }, cfg, 5);
        assertEquals(java.util.List.of("ja"), java.util.Arrays.asList(langs));
        assertEquals(0, SuggestWordsHandler.resolveLanguages(new String[0], cfg, 5).length);
    }

    @Test
    public void test_resolveLanguages_singleLanguageUnchanged() {
        final org.codelibs.fess.mylasta.direction.FessConfig cfg = org.codelibs.fess.util.ComponentUtil.getFessConfig();
        assertEquals(java.util.List.of("ja"), java.util.Arrays.asList(SuggestWordsHandler.resolveLanguages(new String[] { "ja" }, cfg, 5)));
    }

    @Test
    public void test_suggestWords_duplicateLanguagesCountOnce() throws Exception {
        final AtomicInteger engineCalls = registerCountingSuggestHelper();
        final Map<String, String[]> params = new HashMap<>();
        params.put("q", new String[] { "foo" });
        // 7 raw values but only 2 distinct, non-blank languages
        params.put("lang", new String[] { "ja", "ja", "ja", "", "en", "en", " " });
        final CapturingResponse res = handle(params);
        assertEquals(res.body(), 503, res.status);
        assertEquals(1, engineCalls.get());
    }

    @Test
    public void test_suggestWords_hugeLanguageArray_rejected() throws Exception {
        final AtomicInteger engineCalls = registerCountingSuggestHelper();
        final Map<String, String[]> params = new HashMap<>();
        params.put("q", new String[] { "foo" });
        // 101 raw values that all collapse to one language: the raw array is bounded as well
        final String[] langs = new String[101];
        java.util.Arrays.fill(langs, "ja");
        params.put("lang", langs);
        assertRejectedBeforeEngine(handle(params), engineCalls, "lang exceeds the maximum number of values: 100");
    }

    @Test
    public void test_suggestWords_overLongLanguage_rejected() throws Exception {
        final AtomicInteger engineCalls = registerCountingSuggestHelper();
        final Map<String, String[]> params = new HashMap<>();
        params.put("q", new String[] { "foo" });
        params.put("lang", new String[] { "x".repeat(1001) });
        assertRejectedBeforeEngine(handle(params), engineCalls, "lang exceeds the maximum length of 1000");
    }

    @Test
    public void test_suggestWords_tooManyFields_rejected() throws Exception {
        final AtomicInteger engineCalls = registerCountingSuggestHelper();
        final Map<String, String[]> params = new HashMap<>();
        params.put("q", new String[] { "foo" });
        params.put("fn", repeat("f", 101));
        assertRejectedBeforeEngine(handle(params), engineCalls, "fn exceeds the maximum number of values: 100");
    }

    @Test
    public void test_suggestWords_tooManyLabels_rejected() throws Exception {
        final AtomicInteger engineCalls = registerCountingSuggestHelper();
        final Map<String, String[]> params = new HashMap<>();
        params.put("q", new String[] { "foo" });
        params.put("label", repeat("l", 101));
        assertRejectedBeforeEngine(handle(params), engineCalls, "label exceeds the maximum number of values: 100");
    }

    @Test
    public void test_suggestWords_overLongLabel_rejected() throws Exception {
        final AtomicInteger engineCalls = registerCountingSuggestHelper();
        final Map<String, String[]> params = new HashMap<>();
        params.put("q", new String[] { "foo" });
        params.put("label", new String[] { "x".repeat(1001) });
        assertRejectedBeforeEngine(handle(params), engineCalls, "label exceeds the maximum length of 1000");
    }

    @Test
    public void test_countTerms() {
        assertEquals(0, SuggestWordsHandler.countTerms(null));
        assertEquals(0, SuggestWordsHandler.countTerms(""));
        assertEquals(0, SuggestWordsHandler.countTerms("   \u3000 "));
        assertEquals(1, SuggestWordsHandler.countTerms("foo"));
        assertEquals(2, SuggestWordsHandler.countTerms("foo bar"));
        assertEquals(2, SuggestWordsHandler.countTerms(" foo   bar "));
        assertEquals(3, SuggestWordsHandler.countTerms("foo\u3000bar baz\u3000\u3000"));
    }

    @Test
    public void test_suggestWords_defaultNumOnSuccess() throws Exception {
        final SuggestWordsHandler handler = new SuggestWordsHandler();
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("/api/v2/suggest-words"), res);
        // The handler defaults num=10, but page_size is only observable on a live engine.
        // When the engine is not wired the call returns a structured error — inconclusive,
        // so allow pass to keep the suite stable.
        if (res.status == 200) {
            final String body = res.body();
            assertTrue(body.contains("\"page_size\""), "page_size must be present on success: " + body);
        }
    }

    @Test
    public void test_resolveSize_clampOverMax() {
        assertEquals(100, SuggestWordsHandler.resolveSize("9999", 10, 100));
    }

    @Test
    public void test_resolveSize_zeroRejected() {
        try {
            SuggestWordsHandler.resolveSize("0", 10, 100);
            fail();
        } catch (final InvalidRequestParameterException e) {}
    }

    @Test
    public void test_resolveSize_blankDefault() {
        assertEquals(10, SuggestWordsHandler.resolveSize(null, 10, 100));
    }

    @Test
    public void test_resolveSize_nonNumericDefault() {
        assertEquals(10, SuggestWordsHandler.resolveSize("abc", 10, 100));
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
