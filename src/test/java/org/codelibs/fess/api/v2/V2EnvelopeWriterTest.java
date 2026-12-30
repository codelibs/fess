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
package org.codelibs.fess.api.v2;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.Map;

import org.codelibs.fess.exception.EnvelopeException;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

import jakarta.servlet.http.HttpServletResponse;

public class V2EnvelopeWriterTest extends UnitFessTestCase {

    @Test
    public void test_writeSuccess_minimalEnvelope() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("k", "v");
        new V2EnvelopeWriter().writeSuccess(res, payload);
        final String body = res.body();
        assertTrue(body.contains("\"status\":0"), body);
        assertFalse(body.contains("\"version\""), body);
        assertTrue(body.contains("\"k\":\"v\""), body);
        assertEquals("application/json; charset=UTF-8", res.contentType);
    }

    @Test
    public void test_writeError_setsStatusAndCode() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new V2EnvelopeWriter().writeError(res, V2ErrorCode.AUTH_REQUIRED, "login required");
        final String body = res.body();
        assertEquals(401, res.status);
        assertTrue(body.contains("\"status\":1"), body);
        assertTrue(body.contains("\"code\":\"auth_required\""), body);
        assertTrue(body.contains("\"message\":\"login required\""), body);
    }

    @Test
    public void test_writeError_notFoundSetsHttpStatus404() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new V2EnvelopeWriter().writeError(res, V2ErrorCode.NOT_FOUND, "no");
        assertEquals(404, res.status);
        assertTrue(res.body().contains("\"code\":\"not_found\""));
    }

    @Test
    public void test_writeError_forbiddenSetsHttpStatus403() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new V2EnvelopeWriter().writeError(res, V2ErrorCode.FORBIDDEN, "no permission");
        assertEquals(403, res.status);
        assertTrue(res.body().contains("\"code\":\"forbidden\""));
    }

    @Test
    public void test_writeInvalidRequest_usesTheCallersLanguage_whenTheRefusalHasAMessageCode() throws Exception {
        final org.codelibs.fess.api.v2.handlers.InvalidRequestParameterException cause =
                new org.codelibs.fess.api.v2.handlers.InvalidRequestParameterException(
                        messages -> messages.addErrorsInvalidStartPosition(org.lastaflute.core.message.UserMessages.GLOBAL_PROPERTY_KEY),
                        "start must be non-negative, got: -1");
        final CapturingResponse ja = new CapturingResponse();
        new V2EnvelopeWriter().writeInvalidRequest(ja, cause, java.util.Locale.JAPANESE);
        assertEquals(400, ja.status);
        assertTrue(ja.body(), ja.body().contains("開始位置は 0 以上で指定してください。"));
        assertFalse(ja.body(), ja.body().contains("got:"));

        final CapturingResponse en = new CapturingResponse();
        new V2EnvelopeWriter().writeInvalidRequest(en, cause, java.util.Locale.ENGLISH);
        assertTrue(en.body(), en.body().contains("The start position must be 0 or greater."));
    }

    @Test
    public void test_messageLocale_isEnglish_whenTheRequestHasNoAcceptLanguage() {
        // Without Accept-Language the container answers its own default locale, here Japanese.
        final org.dbflute.utflute.mocklet.MockletHttpServletRequest request = getMockRequest();
        request.setLocale(java.util.Locale.JAPANESE);
        assertEquals(java.util.Locale.ENGLISH, V2EnvelopeWriter.messageLocale(request));

        request.addHeader("Accept-Language", " ");
        assertEquals(java.util.Locale.ENGLISH, V2EnvelopeWriter.messageLocale(request));
    }

    @Test
    public void test_messageLocale_isTheLocaleOfTheRequest_whenTheRequestNamesOne() {
        final org.dbflute.utflute.mocklet.MockletHttpServletRequest request = getMockRequest();
        request.addHeader("Accept-Language", "ja");
        request.setLocale(java.util.Locale.JAPANESE);
        assertEquals(java.util.Locale.JAPANESE, V2EnvelopeWriter.messageLocale(request));
    }

    @Test
    public void test_writeInvalidRequest_writesEnglish_whenTheRequestHasNoAcceptLanguage() throws Exception {
        final org.codelibs.fess.api.v2.handlers.InvalidRequestParameterException cause =
                new org.codelibs.fess.api.v2.handlers.InvalidRequestParameterException(
                        messages -> messages.addErrorsInvalidStartPosition(org.lastaflute.core.message.UserMessages.GLOBAL_PROPERTY_KEY),
                        "start must be non-negative, got: -1");
        final org.dbflute.utflute.mocklet.MockletHttpServletRequest request = getMockRequest();
        request.setLocale(java.util.Locale.JAPANESE);
        final CapturingResponse res = new CapturingResponse();
        new V2EnvelopeWriter().writeInvalidRequest(res, cause, V2EnvelopeWriter.messageLocale(request));
        assertTrue(res.body(), res.body().contains("The start position must be 0 or greater."));
    }

    @Test
    public void test_writeInvalidRequest_readsAChineseScriptOrHongKongLocaleAsSimplifiedOrTraditional() throws Exception {
        final org.codelibs.fess.api.v2.handlers.InvalidRequestParameterException cause =
                new org.codelibs.fess.api.v2.handlers.InvalidRequestParameterException(
                        messages -> messages.addErrorsInvalidStartPosition(org.lastaflute.core.message.UserMessages.GLOBAL_PROPERTY_KEY),
                        "start must be non-negative, got: -1");
        for (final String tag : new String[] { "zh-Hans", "zh-Hans-CN", "zh-Hans-HK", "zh-CN" }) {
            final CapturingResponse res = new CapturingResponse();
            new V2EnvelopeWriter().writeInvalidRequest(res, cause, java.util.Locale.forLanguageTag(tag));
            assertTrue(tag + " " + res.body(), res.body().contains("起始位置必须大于或等于 0。"));
        }
        for (final String tag : new String[] { "zh-Hant", "zh-HK", "zh-MO", "zh-Hant-HK", "zh-TW" }) {
            final CapturingResponse res = new CapturingResponse();
            new V2EnvelopeWriter().writeInvalidRequest(res, cause, java.util.Locale.forLanguageTag(tag));
            assertTrue(tag + " " + res.body(), res.body().contains("起始位置必須大於或等於 0。"));
        }
        // Tomcat's default Accept-Language parser hands zh-Hans over as the variant (zh__HANS)
        final CapturingResponse hans = new CapturingResponse();
        new V2EnvelopeWriter().writeInvalidRequest(hans, cause, java.util.Locale.of("zh", "", "HANS"));
        assertTrue(hans.body(), hans.body().contains("起始位置必须大于或等于 0。"));
        final CapturingResponse hant = new CapturingResponse();
        new V2EnvelopeWriter().writeInvalidRequest(hant, cause, java.util.Locale.of("zh", "", "HANT"));
        assertTrue(hant.body(), hant.body().contains("起始位置必須大於或等於 0。"));
        // a bare zh and a region that writes simplified (Singapore) are answered from the zh_CN bundle, as the bundled theme chooses its zh-CN bundle
        for (final String tag : new String[] { "zh", "zh-SG" }) {
            final CapturingResponse zh = new CapturingResponse();
            new V2EnvelopeWriter().writeInvalidRequest(zh, cause, java.util.Locale.forLanguageTag(tag));
            assertTrue(tag + " " + zh.body(), zh.body().contains("起始位置必须大于或等于 0。"));
        }
    }

    @Test
    public void test_writeInvalidRequest_readsEveryPortugueseLocaleAsBrazilian() throws Exception {
        final org.codelibs.fess.api.v2.handlers.InvalidRequestParameterException cause =
                new org.codelibs.fess.api.v2.handlers.InvalidRequestParameterException(
                        messages -> messages.addErrorsInvalidStartPosition(org.lastaflute.core.message.UserMessages.GLOBAL_PROPERTY_KEY),
                        "start must be non-negative, got: -1");
        // the only Portuguese bundle is pt_BR, as the bundled theme shows its pt-BR bundle to a bare pt and to pt-PT
        for (final String tag : new String[] { "pt", "pt-PT", "pt-BR", "pt-AO" }) {
            final CapturingResponse res = new CapturingResponse();
            new V2EnvelopeWriter().writeInvalidRequest(res, cause, java.util.Locale.forLanguageTag(tag));
            assertTrue(tag + " " + res.body(), res.body().contains("A posição inicial deve ser 0 ou maior."));
        }
    }

    @Test
    public void test_writeInvalidRequest_namesTheParameterAndTheLimit_inTheCallersLanguage() throws Exception {
        final org.codelibs.fess.api.v2.handlers.InvalidRequestParameterException cause =
                org.junit.jupiter.api.Assertions.assertThrows(org.codelibs.fess.api.v2.handlers.InvalidRequestParameterException.class,
                        () -> org.codelibs.fess.api.v2.handlers.V2ParamValidator.checkMaxLength("abcdef", 3, "q"));
        // the English text of the exception, and of the default bundle, is what API clients have always read
        assertEquals("q exceeds the maximum length of 3", cause.getMessage());
        final CapturingResponse en = new CapturingResponse();
        new V2EnvelopeWriter().writeInvalidRequest(en, cause, java.util.Locale.ENGLISH);
        assertTrue(en.body(), en.body().contains("q exceeds the maximum length of 3"));
        final CapturingResponse ja = new CapturingResponse();
        new V2EnvelopeWriter().writeInvalidRequest(ja, cause, java.util.Locale.JAPANESE);
        assertTrue(ja.body(), ja.body().contains("q は最大長 3 を超えています。"));
    }

    @Test
    public void test_writeInvalidRequest_writesTheMessage_whenTheRefusalHasNoMessageCode() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new V2EnvelopeWriter().writeInvalidRequest(res,
                new org.codelibs.fess.api.v2.handlers.InvalidRequestParameterException("q exceeds the maximum length of 1000"),
                java.util.Locale.JAPANESE);
        assertEquals(400, res.status);
        assertTrue(res.body(), res.body().contains("q exceeds the maximum length of 1000"));
    }

    @Test
    public void test_writeError_sets_characterEncoding_to_UTF_8() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new V2EnvelopeWriter().writeError(res, V2ErrorCode.INVALID_REQUEST, "bad");
        assertEquals("UTF-8", res.characterEncoding);
    }

    @Test
    public void test_writeError_isNoop_when_response_already_committed() throws Exception {
        final CapturingResponse res = new CapturingResponse() {
            @Override
            public boolean isCommitted() {
                return true;
            }
        };
        new V2EnvelopeWriter().writeError(res, V2ErrorCode.INTERNAL_ERROR, "should not appear");
        // If response is committed, nothing should be written to the body
        assertEquals("", res.body());
        // Status should not be changed from initial 200
        assertEquals(200, res.status);
    }

    @Test
    public void test_writeError_mapsStatusSystemError_for_5xx_codes() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new V2EnvelopeWriter().writeError(res, V2ErrorCode.INTERNAL_ERROR, "err");
        assertTrue(res.body().contains("\"status\":9"), res.body());
    }

    @Test
    public void test_writeError_mapsStatusUserError_for_4xx_codes() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new V2EnvelopeWriter().writeError(res, V2ErrorCode.NOT_FOUND, "not found");
        assertTrue(res.body().contains("\"status\":1"), res.body());

        final CapturingResponse res2 = new CapturingResponse();
        new V2EnvelopeWriter().writeError(res2, V2ErrorCode.INVALID_REQUEST, "bad request");
        assertTrue(res2.body().contains("\"status\":1"), res2.body());
    }

    @Test
    public void test_writeSuccess_throwsOnReservedKey_status() {
        final CapturingResponse res = new CapturingResponse();
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", 99); // reserved — must be rejected
        assertThrows(EnvelopeException.class, () -> new V2EnvelopeWriter().writeSuccess(res, payload),
                "payload containing 'status' should throw EnvelopeException");
    }

    @Test
    public void test_writeSuccess_versionKeyInPayloadIsAllowed() throws Exception {
        // "version" is no longer a reserved key; payloads may include it.
        final CapturingResponse res = new CapturingResponse();
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("version", "custom");
        new V2EnvelopeWriter().writeSuccess(res, payload);
        assertTrue(res.body().contains("\"version\":\"custom\""), res.body());
    }

    @Test
    public void test_writeSuccess_nullPayloadIsAllowed() throws Exception {
        // null payload is documented as "treated as empty"; must not throw.
        final CapturingResponse res = new CapturingResponse();
        new V2EnvelopeWriter().writeSuccess(res, null);
        final String body = res.body();
        assertTrue(body.contains("\"status\":0"), body);
        assertFalse(body.contains("\"version\""), body);
    }

    @Test
    public void test_writeError_resetsBuffer_to_discard_streaming_partial_body() throws Exception {
        // C-8: a streaming handler may have set Content-Type to application/x-ndjson
        // (or text/event-stream) and written a partial frame before failing pre-flush.
        // writeError must call resetBuffer() so the wire response contains ONLY the
        // JSON error envelope — no NDJSON prefix bytes, clean Content-Type.
        final CapturingResponse res = new CapturingResponse();
        // Streaming handler simulation: set NDJSON content-type and write a partial line.
        res.setContentType("application/x-ndjson; charset=UTF-8");
        res.getWriter().write("{\"partial\":1}\n");
        res.getWriter().write("{\"partial\":2}\n");
        // Failure pre-flush → writeError takes over.
        new V2EnvelopeWriter().writeError(res, V2ErrorCode.INTERNAL_ERROR, "boom");
        // resetBuffer must have been invoked.
        assertTrue(res.resetBufferCalled, "writeError must call resetBuffer() to clear streaming partial body");
        // Content-Type must end up as application/json (not the NDJSON one set earlier).
        assertEquals("application/json; charset=UTF-8", res.contentType);
        final String body = res.body();
        // Body must contain ONLY the JSON envelope, never the NDJSON partials.
        assertFalse(body.contains("\"partial\""), "buffered NDJSON partials must not leak: " + body);
        assertTrue(body.contains("\"code\":\"internal_error\""), body);
        assertTrue(body.contains("\"status\":9"), body);
    }

    @Test
    public void test_writeErrorWithDetails_embedsDetailsUnderError() throws Exception {
        // C-9 support: writeErrorWithDetails carries structured details under error.details.
        final CapturingResponse res = new CapturingResponse();
        final Map<String, Object> engine = new LinkedHashMap<>();
        engine.put("cluster_name", "fess");
        engine.put("status", "red");
        new V2EnvelopeWriter().writeErrorWithDetails(res, V2ErrorCode.SERVICE_UNAVAILABLE, "cluster red", Map.of("engine", engine));
        final String body = res.body();
        assertEquals(503, res.status);
        assertTrue(body.contains("\"code\":\"service_unavailable\""), body);
        assertTrue(body.contains("\"status\":9"), body);
        assertTrue(body.contains("\"details\""), body);
        assertTrue(body.contains("\"engine\""), body);
        assertTrue(body.contains("\"cluster_name\":\"fess\""), body);
        assertTrue(body.contains("\"status\":\"red\""), body);
    }

    // ── B-6: writeSuccess committed/resetBuffer symmetry ─────────────────────────

    @Test
    public void test_writeSuccess_returnsEarlyWhenResponseCommitted() throws Exception {
        // B-6: writeSuccess must be a no-op when the response is already committed,
        // mirroring the early-return contract of writeError/writeErrorWithDetails.
        final CapturingResponse res = new CapturingResponse() {
            @Override
            public boolean isCommitted() {
                return true;
            }
        };
        final java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("k", "v");
        new V2EnvelopeWriter().writeSuccess(res, payload);
        // Nothing must be written to the body — the response is committed.
        assertEquals("", res.body());
        // HTTP status must remain at the default 200 (not changed).
        assertEquals(200, res.status);
    }

    @Test
    public void test_writeSuccess_resetsBufferBeforeWrite() throws Exception {
        // B-6: writeSuccess must call resetBuffer() before writing so that any partial
        // content buffered by an earlier call (or a streaming handler that called
        // writeSuccess twice) is discarded — matching the buffer-reset contract of
        // writeErrorWithDetails.
        final CapturingResponse res = new CapturingResponse();
        // Simulate a partial body already in the buffer.
        res.getWriter().write("{\"partial\":\"stale\"}");
        final java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("result", "ok");
        new V2EnvelopeWriter().writeSuccess(res, payload);
        // resetBuffer() must have been called, discarding the stale partial body.
        assertTrue(res.resetBufferCalled, "writeSuccess must call resetBuffer() before writing");
        final String body = res.body();
        // The stale partial content must not appear in the final response.
        assertFalse(body.contains("stale"), "writeSuccess must discard stale buffered content: " + body);
        // The success envelope must be present.
        assertTrue(body.contains("\"status\":0"), "writeSuccess must write the status=0 envelope: " + body);
        assertTrue(body.contains("\"result\":\"ok\""), "writeSuccess must include the payload: " + body);
    }

    @Test
    public void test_writeError_setsCacheControlNoStore() throws Exception {
        // F4: an SSE handler may have already set Cache-Control: no-cache in its prelude
        // before erroring out. writeError must overwrite it to no-store because the
        // response now carries a failure and must not be cached or revalidated.
        final CapturingResponse res = new CapturingResponse();
        // Simulate the SSE prelude header that was set before the handler errored.
        res.setHeader("Cache-Control", "no-cache");
        new V2EnvelopeWriter().writeError(res, V2ErrorCode.INTERNAL_ERROR, "boom");
        assertEquals("writeError must override Cache-Control to no-store so SSE prelude no-cache does not leak", "no-store",
                res.headers.get("Cache-Control"));
    }

    @Test
    public void test_writeErrorWithDetails_setsCacheControlNoStore() throws Exception {
        // F4: the details-bearing path must apply the same Cache-Control override.
        final CapturingResponse res = new CapturingResponse();
        res.setHeader("Cache-Control", "no-cache");
        new V2EnvelopeWriter().writeErrorWithDetails(res, V2ErrorCode.SERVICE_UNAVAILABLE, "red", java.util.Map.of("engine", "red"));
        assertEquals("writeErrorWithDetails must also override Cache-Control to no-store", "no-store", res.headers.get("Cache-Control"));
    }

    @Test
    public void test_writeSuccess_doesNotForceCacheControlNoStore() throws Exception {
        // F4: success responses must NOT have Cache-Control forced to no-store — caching
        // policy on success is endpoint-specific (e.g. /labels can be cached). Confirm the
        // success path leaves any caller-set Cache-Control alone after resetBuffer().
        final CapturingResponse res = new CapturingResponse();
        // Mirror the resetBuffer contract: writeSuccess calls resetBuffer (which per spec
        // does not clear headers), so a header set before write must survive. But the key
        // assertion here is that writeSuccess itself does not set Cache-Control.
        final java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("k", "v");
        new V2EnvelopeWriter().writeSuccess(res, payload);
        assertFalse(res.headers.containsKey("Cache-Control"),
                "writeSuccess must not set Cache-Control on its own; caching is endpoint-specific");
    }

    @Test
    public void test_writeInternalError_does_not_leak_throwable_message() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        // Create a logger that does nothing (we just need to not throw)
        final org.apache.logging.log4j.Logger noopLogger = org.apache.logging.log4j.LogManager.getLogger("test-noop");
        final Exception secret = new RuntimeException("secret connection string: jdbc:postgresql://10.0.0.1:5432/prod");
        new V2EnvelopeWriter().writeInternalError(res, secret, noopLogger, "/test");
        final String body = res.body();
        // Must contain the safe message, not the secret
        assertTrue(body.contains("internal error"), "expected 'internal error' in body: " + body);
        assertFalse(body.contains("secret connection string"), "should not leak exception message: " + body);
        assertFalse(body.contains("10.0.0.1"), "should not leak host details: " + body);
    }

    @Test
    public void test_writeInternalError_classifiesInvalidAccessTokenAs401() throws Exception {
        // Handlers funnel every unexpected failure here. A credential the caller presented and we
        // would not accept is theirs, not ours, and used to leave here as a 500 with a stack trace.
        final CapturingResponse res = new CapturingResponse();
        final org.apache.logging.log4j.Logger noopLogger = org.apache.logging.log4j.LogManager.getLogger("test-noop");
        final Exception cause = new org.codelibs.fess.exception.InvalidAccessTokenException("invalid_token", "s3cr3tCredentialDetail");
        new V2EnvelopeWriter().writeInternalError(res, cause, noopLogger, "/api/v2/search");
        final String body = res.body();
        assertEquals(401, res.status);
        assertTrue(body.contains("\"code\":\"auth_required\""), body);
        assertFalse(body.contains("internal error"), body);
        assertFalse(body.contains("s3cr3tCredentialDetail"), body);
    }

    @Test
    public void test_writeInternalError_answersASearchEngineThatIsOutOfReachWith503() throws Exception {
        // Handlers funnel every unexpected failure here. A search engine that cannot be reached or
        // that is out of capacity used to leave as a 500 with a stack trace per request.
        final org.apache.logging.log4j.Logger noopLogger = org.apache.logging.log4j.LogManager.getLogger("test-noop");
        final Throwable[] causes = {
                // the failure of a request through the engine client when the connection is refused
                new org.codelibs.curl.CurlException("Failed to access to http://10.0.0.1:9200/",
                        new org.codelibs.curl.CurlException("Failed to access", new java.net.ConnectException("Connection refused"))),
                new org.codelibs.curl.CurlException("Failed to access", new java.net.UnknownHostException("search-host")),
                new org.codelibs.curl.CurlException("Failed to access", new java.net.NoRouteToHostException("No route to host")),
                // the engine restarts behind a port that stays open: the connection is accepted, then reset or closed
                new org.codelibs.curl.CurlException("Failed to access to http://10.0.0.1:9200/fess_user.user/_search",
                        new org.codelibs.curl.CurlException("Failed to access the response.",
                                new java.net.SocketException("Connection reset"))),
                new org.codelibs.curl.CurlException("Failed to access", new java.net.SocketException("Unexpected end of file from server")),
                // the client has marked every node unavailable
                new org.codelibs.fesen.client.node.NodeUnavailableException("All nodes are unavailable: [10.0.0.1:9200]"),
                // the engine answered that it has no capacity
                new org.codelibs.fesen.opensearch.OpenSearchStatusException("no_shard_available",
                        org.codelibs.fesen.opensearch.core.rest.RestStatus.SERVICE_UNAVAILABLE, null),
                new org.codelibs.fesen.opensearch.OpenSearchStatusException("rejected",
                        org.codelibs.fesen.opensearch.core.rest.RestStatus.TOO_MANY_REQUESTS, null),
                new org.codelibs.fess.exception.SearchEngineUnavailableException("The search engine is out of capacity.",
                        new RuntimeException("circuit_breaking_exception")),
                // below the wrappers of the data access layer
                new IllegalStateException("Failed to select",
                        new RuntimeException(new org.codelibs.curl.CurlException("Failed to access", new java.net.ConnectException()))) };
        for (final Throwable cause : causes) {
            final CapturingResponse res = new CapturingResponse();
            new V2EnvelopeWriter().writeInternalError(res, cause, noopLogger, "/api/v2/tags GET");
            final String body = res.body();
            assertEquals(body, 503, res.status);
            assertEquals("5", res.headers.get("Retry-After"));
            assertTrue(body.contains("\"code\":\"service_unavailable\""), body);
            assertTrue(body.contains("\"status\":9"), body);
            assertFalse(body.contains("internal error"), body);
            assertFalse(body.contains("10.0.0.1"), "the engine address stays out of the response: " + body);
            assertFalse(body.contains("circuit_breaking_exception"), body);
        }
    }

    @Test
    public void test_writeInternalError_answersAConnectionResetWhileTheRequestIsWrittenWith503() throws Exception {
        // HttpURLConnection writes the request through a PrintStream, which swallows the SocketException of a
        // reset connection; after one retry it throws a plain IOException with no cause.
        final String loggerName = "test-v2-write-reset";
        final org.apache.logging.log4j.Logger logger = org.apache.logging.log4j.LogManager.getLogger(loggerName);
        final Throwable cause = new org.codelibs.curl.CurlException("Failed to access to http://10.0.0.1:9200/fess_user.user/_search",
                new org.codelibs.curl.CurlException("Failed to access the response.", new java.io.IOException("Error writing to server")));
        final CapturingResponse res = new CapturingResponse();
        final LogCapturingAppender appender = LogCapturingAppender.attach(loggerName);
        try {
            new V2EnvelopeWriter().writeInternalError(res, cause, logger, "/api/v2/auth/login POST");
            // the one WARN line names the innermost cause, which the outer CurlException does not show
            final java.util.List<String> warns = appender.messagesAt(org.apache.logging.log4j.Level.WARN);
            assertEquals(1, warns.size(), warns.toString());
            assertTrue(warns.get(0).startsWith("v2 search engine unavailable: /api/v2/auth/login POST: "), warns.get(0));
            assertTrue(warns.get(0).endsWith(" (cause: java.io.IOException: Error writing to server)"), warns.get(0));
        } finally {
            appender.detach();
        }
        final String body = res.body();
        assertEquals(body, 503, res.status);
        assertEquals("5", res.headers.get("Retry-After"));
        assertTrue(body.contains("\"code\":\"service_unavailable\""), body);
        assertFalse(body.contains("10.0.0.1"), "the engine address stays out of the response: " + body);
    }

    @Test
    public void test_writeInternalError_answersAConnectTimeoutToTheSearchEngineWith503() throws Exception {
        // search_engine.http.connection_timeout ends a connection attempt to an engine whose address no
        // longer answers with a SocketTimeoutException, which is not a SocketException.
        final org.apache.logging.log4j.Logger noopLogger = org.apache.logging.log4j.LogManager.getLogger("test-noop");
        for (final String message : new String[] { "Connect timed out", "connect timed out" }) {
            final Throwable cause = new org.codelibs.curl.CurlException("Failed to process a request.", new org.codelibs.curl.CurlException(
                    "Failed to access to http://10.0.0.1:9200/fess.search/_search", new java.net.SocketTimeoutException(message)));
            final CapturingResponse res = new CapturingResponse();
            new V2EnvelopeWriter().writeInternalError(res, cause, noopLogger, "/api/v2/cache");
            assertEquals(res.body(), 503, res.status);
            assertEquals("5", res.headers.get("Retry-After"));
            assertTrue(res.body().contains("\"code\":\"service_unavailable\""), res.body());
        }
    }

    @Test
    public void test_writeInternalError_keepsOtherFailuresAs500() throws Exception {
        final org.apache.logging.log4j.Logger noopLogger = org.apache.logging.log4j.LogManager.getLogger("test-noop");
        final Throwable[] causes = {
                // a refused connection of another client says nothing about the search engine
                new java.net.ConnectException("Connection refused"),
                new RuntimeException("llm", new java.net.ConnectException("Connection refused")),
                new RuntimeException("llm", new java.net.SocketException("Connection reset")),
                // a read timeout is not a reset connection: a slow engine stays a 500
                new org.codelibs.curl.CurlException("Failed to access", new java.net.SocketTimeoutException("Read timed out")),
                // a connect timeout of another client says nothing about the search engine
                new RuntimeException("llm", new java.net.SocketTimeoutException("Connect timed out")),
                // a TLS handshake that the peer ends without a socket failure
                new org.codelibs.curl.CurlException("Failed to access",
                        new javax.net.ssl.SSLHandshakeException("Remote host terminated the handshake",
                                new java.io.EOFException("SSL peer shut down incorrectly"))),
                // only the write failure of HttpURLConnection counts among the plain IOExceptions of the engine client
                new org.codelibs.curl.CurlException("Failed to access the response.", new java.io.IOException("Premature EOF")),
                new org.codelibs.curl.CurlException("Failed to access the response.", new java.io.EOFException("Error writing to server")),
                new java.io.IOException("Error writing to server"),
                // the engine answered, and the answer is about the request
                new org.codelibs.fesen.opensearch.OpenSearchStatusException("bad",
                        org.codelibs.fesen.opensearch.core.rest.RestStatus.BAD_REQUEST, null),
                new org.codelibs.fesen.opensearch.OpenSearchStatusException("x",
                        org.codelibs.fesen.opensearch.core.rest.RestStatus.INTERNAL_SERVER_ERROR, null),
                new org.codelibs.curl.CurlException("Failed to read"), new IllegalStateException("boom") };
        for (final Throwable cause : causes) {
            final CapturingResponse res = new CapturingResponse();
            new V2EnvelopeWriter().writeInternalError(res, cause, noopLogger, "/api/v2/tags GET");
            assertEquals(res.body(), 500, res.status);
            assertFalse(res.headers.containsKey("Retry-After"), res.body());
            assertTrue(res.body().contains("\"code\":\"internal_error\""), res.body());
        }
    }

    @Test
    public void test_writeInternalError_searchEngineUnavailable_isNoopWhenCommitted() throws Exception {
        final CapturingResponse res = new CapturingResponse() {
            @Override
            public boolean isCommitted() {
                return true;
            }
        };
        final org.apache.logging.log4j.Logger noopLogger = org.apache.logging.log4j.LogManager.getLogger("test-noop");
        new V2EnvelopeWriter().writeInternalError(res,
                new org.codelibs.fesen.client.node.NodeUnavailableException("All nodes are unavailable"), noopLogger,
                "/api/v2/documents/export");
        assertEquals("", res.body());
        assertEquals(200, res.status);
        assertFalse(res.headers.containsKey("Retry-After"));
    }

    /** Minimal HttpServletResponse stub that captures setContentType/setStatus/getWriter output. */
    private static class CapturingResponse implements HttpServletResponse {
        StringWriter sw = new StringWriter();
        PrintWriter writer = new PrintWriter(sw);
        int status = 200;
        String contentType;
        String characterEncoding;
        boolean resetBufferCalled;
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

        // Unused methods — implement to satisfy interface. Throw UnsupportedOperationException
        // for anything the test does not exercise, return sane defaults otherwise.
        @Override
        public String getCharacterEncoding() {
            return characterEncoding != null ? characterEncoding : "UTF-8";
        }

        @Override
        public void setCharacterEncoding(final String s) {
            this.characterEncoding = s;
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
            // C-8: must discard any buffered partial body (e.g. an NDJSON streaming
            // handler's pre-flush bytes) so writeError emits ONLY the JSON envelope.
            resetBufferCalled = true;
            // Drop whatever the buffer contained by swapping in a fresh writer pair.
            sw = new StringWriter();
            writer = new PrintWriter(sw);
            // The Content-Type set by the streaming handler must also be cleared so the
            // envelope writer's subsequent setContentType becomes the final value.
            contentType = null;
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
            return new java.util.ArrayList<>(headers.keySet());
        }
    }
}
