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

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;

public class EncodingFilterTest extends UnitFessTestCase {

    /** A request that reports a fixed character encoding and records the one it is given. */
    private static class EncodedRequest extends HttpServletRequestWrapper {
        private String encoding;

        EncodedRequest(final HttpServletRequest request, final String encoding) {
            super(request);
            this.encoding = encoding;
        }

        @Override
        public String getCharacterEncoding() {
            return encoding;
        }

        @Override
        public void setCharacterEncoding(final String enc) {
            encoding = enc;
        }
    }

    @Override
    protected String prepareMockServletPath() {
        return "/api/v2/search";
    }

    private EncodingFilter createFilter() {
        final EncodingFilter filter = new EncodingFilter();
        filter.encoding = "UTF-8";
        return filter;
    }

    private String encodingSeenByChain(final String requestEncoding) throws Exception {
        final EncodedRequest request = new EncodedRequest(getMockRequest(), requestEncoding);
        final AtomicReference<String> seen = new AtomicReference<>();
        createFilter().doFilter(request, getMockResponse(), (req, res) -> seen.set(req.getCharacterEncoding()));
        return seen.get();
    }

    /** A request that reports a fixed servlet path. */
    private static class PathRequest extends HttpServletRequestWrapper {
        private final String servletPath;

        PathRequest(final HttpServletRequest request, final String servletPath) {
            super(request);
            this.servletPath = servletPath;
        }

        @Override
        public String getServletPath() {
            return servletPath;
        }
    }

    /** A response that records the redirect location and the error status instead of sending them. */
    private static class RecordingResponse extends HttpServletResponseWrapper {
        String location;

        int errorStatus;

        RecordingResponse(final HttpServletResponse response) {
            super(response);
        }

        @Override
        public void sendRedirect(final String location) {
            this.location = location;
        }

        @Override
        public void sendError(final int sc) {
            errorStatus = sc;
        }

        @Override
        public void sendError(final int sc, final String msg) {
            errorStatus = sc;
        }
    }

    private EncodingFilter createRedirectFilter() {
        final EncodingFilter filter = createFilter();
        filter.encodingMap.put("/sjis/", "Shift_JIS");
        filter.encodingMap.put("/eucjp/", "EUC-JP");
        filter.servletContext = (ServletContext) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ServletContext.class }, (proxy, method, args) -> "getContextPath".equals(method.getName()) ? "" : null);
        return filter;
    }

    private RecordingResponse filterWithServletPath(final String servletPath, final AtomicReference<Boolean> chained) throws Exception {
        final RecordingResponse response = new RecordingResponse(getMockResponse());
        createRedirectFilter().doFilter(new PathRequest(getMockRequest(), servletPath), response, (req, res) -> chained.set(true));
        return response;
    }

    @Test
    public void test_encodingPrefix_redirectsToTheRest() throws Exception {
        final AtomicReference<Boolean> chained = new AtomicReference<>(false);
        final RecordingResponse response = filterWithServletPath("/sjis/search/", chained);
        assertEquals("/search/", response.location);
        assertEquals(0, response.errorStatus);
        assertFalse(chained.get());
    }

    @Test
    public void test_encodingPrefix_controlOrBackslashInRest_isBadRequest() throws Exception {
        for (final String servletPath : new String[] { "/sjis/\t/other.example", "/sjis/\n/x", "/sjis/\r/x", "/eucjp/\\/x", "/sjis/a\tb",
                "/sjis/\u007f/x", "/sjis/ /x" }) {
            final AtomicReference<Boolean> chained = new AtomicReference<>(false);
            final RecordingResponse response = filterWithServletPath(servletPath, chained);
            assertEquals(servletPath, HttpServletResponse.SC_BAD_REQUEST, response.errorStatus);
            assertNull(response.location, servletPath);
            assertFalse(servletPath, chained.get());
        }
    }

    @Test
    public void test_encodingPrefix_protocolRelativeRest_isBadRequest() throws Exception {
        for (final String servletPath : new String[] { "/sjis//other.example", "/eucjp//other.example" }) {
            final AtomicReference<Boolean> chained = new AtomicReference<>(false);
            final RecordingResponse response = filterWithServletPath(servletPath, chained);
            assertEquals(servletPath, HttpServletResponse.SC_BAD_REQUEST, response.errorStatus);
            assertNull(response.location, servletPath);
            assertFalse(servletPath, chained.get());
        }
    }

    @Test
    public void test_unmatchedPath_continuesTheChain() throws Exception {
        final AtomicReference<Boolean> chained = new AtomicReference<>(false);
        final RecordingResponse response = filterWithServletPath("/search", chained);
        assertNull(response.location);
        assertEquals(0, response.errorStatus);
        assertTrue(chained.get());
    }

    @Test
    public void test_unknownRequestEncoding_fallsBackToDefault() throws Exception {
        for (final String unknown : new String[] { "nope", "x", "", " ", "utf 8", "UTF-8;" }) {
            assertEquals("[" + unknown + "]", "UTF-8", encodingSeenByChain(unknown));
        }
    }

    @Test
    public void test_unknownRequestEncoding_usesConfiguredDefault() throws Exception {
        final EncodingFilter filter = createFilter();
        filter.encoding = "Shift_JIS";
        final EncodedRequest request = new EncodedRequest(getMockRequest(), "nope");
        final AtomicReference<String> seen = new AtomicReference<>();
        filter.doFilter(request, getMockResponse(), (req, res) -> seen.set(req.getCharacterEncoding()));
        assertEquals("Shift_JIS", seen.get());
    }

    @Test
    public void test_knownRequestEncoding_isKept() throws Exception {
        for (final String known : new String[] { "UTF-8", "utf-8", "Shift_JIS", "EUC-JP", "ISO-8859-1" }) {
            assertEquals(known, encodingSeenByChain(known));
        }
    }

    @Test
    public void test_missingRequestEncoding_isLeftToLastaFlute() throws Exception {
        // LastaPrepareFilter applies the default when none is given.
        assertNull(encodingSeenByChain(null));
    }

    @Test
    public void test_normal() throws IOException {
        final EncodingFilter filter = new EncodingFilter();
        Map<String, String[]> paramMap;

        paramMap = filter.parseQueryString("a=1", "UTF-8");
        assertEquals(1, paramMap.size());
        assertEquals("1", paramMap.get("a")[0]);

        paramMap = filter.parseQueryString("a=1&b=2", "UTF-8");
        assertEquals(2, paramMap.size());
        assertEquals("1", paramMap.get("a")[0]);
        assertEquals("2", paramMap.get("b")[0]);

        paramMap = filter.parseQueryString("a=111&b=222&c=333", "UTF-8");
        assertEquals(3, paramMap.size());
        assertEquals("111", paramMap.get("a")[0]);
        assertEquals("222", paramMap.get("b")[0]);
        assertEquals("333", paramMap.get("c")[0]);

        paramMap = filter.parseQueryString("a=1&b=2&c=3&a=2", "UTF-8");
        assertEquals(3, paramMap.size());
        assertEquals("1", paramMap.get("a")[0]);
        assertEquals("2", paramMap.get("a")[1]);
        assertEquals("2", paramMap.get("b")[0]);
        assertEquals("3", paramMap.get("c")[0]);

    }

    @Test
    public void test_missing() throws IOException {
        final EncodingFilter filter = new EncodingFilter();
        Map<String, String[]> paramMap;

        paramMap = filter.parseQueryString("a=", "UTF-8");
        assertEquals(1, paramMap.size());
        assertEquals("", paramMap.get("a")[0]);

        paramMap = filter.parseQueryString("a", "UTF-8");
        assertEquals(1, paramMap.size());
        assertEquals("", paramMap.get("a")[0]);

        paramMap = filter.parseQueryString("=1", "UTF-8");
        assertEquals(1, paramMap.size());
        assertEquals("1", paramMap.get("")[0]);

        paramMap = filter.parseQueryString("=", "UTF-8");
        assertEquals(1, paramMap.size());
        assertEquals("", paramMap.get("")[0]);

    }

    @Test
    public void test_decode() throws IOException {
        final EncodingFilter filter = new EncodingFilter();
        Map<String, String[]> paramMap;

        paramMap = filter.parseQueryString("a=%E3%83%86%E3%82%B9%E3%83%88", "UTF-8");
        assertEquals(1, paramMap.size());
        assertEquals("テスト", paramMap.get("a")[0]);

        paramMap = filter.parseQueryString("a=%A5%C6%A5%B9%A5%C8", "EUC-JP");
        assertEquals(1, paramMap.size());
        assertEquals("テスト", paramMap.get("a")[0]);

        paramMap = filter.parseQueryString("a=%83e%83X%83g", "Shift_JIS");
        assertEquals(1, paramMap.size());
        assertEquals("テスト", paramMap.get("a")[0]);

    }

}
