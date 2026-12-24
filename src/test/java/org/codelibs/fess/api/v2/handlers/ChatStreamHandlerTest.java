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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.codelibs.fess.chat.ChatClient;
import org.codelibs.fess.chat.ChatClient.ChatResult;
import org.codelibs.fess.chat.ChatPhaseCallback;
import org.codelibs.fess.entity.ChatMessage;
import org.codelibs.fess.entity.ChatMessage.ChatSource;
import org.codelibs.fess.exception.ClientDisconnectedException;
import org.codelibs.fess.exception.FessSystemException;
import org.codelibs.fess.llm.ChatIntent;
import org.codelibs.fess.llm.LlmException;
import org.codelibs.fess.llm.LlmUsage;
import org.codelibs.fess.llm.LlmUsageCollector;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.log.exentity.ChatLog;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

import jakarta.servlet.AsyncContext;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.ReadListener;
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
 * Unit tests for {@link ChatStreamHandler}.
 *
 * <p>Pre-stream gate failures (method, feature-disabled, body-parse, rate-limit) return
 * a proper HTTP status with {@code Content-Type: application/json} and a v2 error
 * envelope — they do NOT set SSE headers. SSE framing is only committed after all
 * gates pass.</p>
 */
public class ChatStreamHandlerTest extends UnitFessTestCase {

    @Test
    public void test_rejectsGet_returnsJsonEnvelope() throws Exception {
        // GET must return HTTP 405 with application/json and a v2 error envelope —
        // NOT text/event-stream, so CDNs and SPAs that branch on HTTP status work correctly.
        final CapturingResponse res = new CapturingResponse();
        new ChatStreamHandler().handle(new StubRequest("GET", "/api/v2/chat/stream"), res);
        assertEquals(405, res.status);
        assertEquals("application/json", contentTypeMimeOnly(res));
        assertEquals("POST", res.getHeader("Allow"));
        assertTrue(res.body().contains("\"code\":\"method_not_allowed\""), res.body());
        // Must NOT be SSE framing
        assertFalse(res.body().contains("event: error"), res.body());
    }

    @Test
    public void test_rejectsHead_returnsJsonEnvelope() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new ChatStreamHandler().handle(new StubRequest("HEAD", "/api/v2/chat/stream"), res);
        assertEquals(405, res.status);
        assertEquals("application/json", contentTypeMimeOnly(res));
        assertEquals("POST", res.getHeader("Allow"));
        assertTrue(res.body().contains("\"code\":\"method_not_allowed\""), res.body());
    }

    @Test
    public void test_rejectsOptions_returnsJsonEnvelope() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new ChatStreamHandler().handle(new StubRequest("OPTIONS", "/api/v2/chat/stream"), res);
        assertEquals(405, res.status);
        assertEquals("application/json", contentTypeMimeOnly(res));
        assertEquals("POST", res.getHeader("Allow"));
        assertTrue(res.body().contains("\"code\":\"method_not_allowed\""), res.body());
    }

    @Test
    public void test_chatDisabled_returnsJsonEnvelope() throws Exception {
        // Default fess_config.properties has rag.chat.enabled=false. Without the
        // feature enabled the handler returns HTTP 400 application/json — not SSE.
        final CapturingResponse res = new CapturingResponse();
        new ChatStreamHandler().handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{\"message\":\"hi\"}"), res);
        assertEquals(400, res.status);
        assertEquals("application/json", contentTypeMimeOnly(res));
        assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
        assertTrue(res.body().contains("chat is not enabled"), res.body());
        assertFalse(res.body().contains("event: error"), res.body());
    }

    @Test
    public void test_missingMessage_returnsJsonEnvelope() throws Exception {
        // Enable chat so the handler proceeds past the chat-disabled gate and
        // hits the missing-message branch we want to exercise here.
        enableRagChat();
        final CapturingResponse res = new CapturingResponse();
        new ChatStreamHandler().handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{}"), res);
        assertEquals(400, res.status);
        assertEquals("application/json", contentTypeMimeOnly(res));
        assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
        assertTrue(res.body().contains("message is required"), res.body());
        assertFalse(res.body().contains("event: error"), res.body());
    }

    @Test
    public void test_oversizedMessage_returnsJsonEnvelope() throws Exception {
        // Enable chat so the handler proceeds past the chat-disabled gate and
        // hits the message-too-long branch.
        enableRagChat();
        final String big = "x".repeat(4001);
        final CapturingResponse res = new CapturingResponse();
        new ChatStreamHandler().handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{\"message\":\"" + big + "\"}"), res);
        assertEquals(400, res.status);
        assertEquals("application/json", contentTypeMimeOnly(res));
        assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
        assertFalse(res.body().contains("event: error"), res.body());
    }

    // ── rag.chat.permissions gate ─────────────────────────────────────────────

    /** A handler whose permission decision is fixed and whose later steps must never run. */
    private static ChatStreamHandler deniedStreamHandler(final org.codelibs.fess.api.v2.V2ErrorCode error) {
        return new ChatStreamHandler() {
            @Override
            protected org.dbflute.optional.OptionalThing<org.codelibs.fess.api.v2.V2ErrorCode> getChatAccessError() {
                return org.dbflute.optional.OptionalThing.of(error);
            }

            @Override
            protected String getUserId(final HttpServletRequest req) {
                throw new AssertionError("a denied request must not resolve the chat user");
            }

            @Override
            protected String getRateLimitKey(final HttpServletRequest req) {
                throw new AssertionError("a denied request must not be throttled");
            }
        };
    }

    @Test
    public void test_permissionDenied_anonymous_returnsAuthRequiredJsonWithoutSse() throws Exception {
        enableRagChat();
        final CapturingResponse res = new CapturingResponse();
        deniedStreamHandler(org.codelibs.fess.api.v2.V2ErrorCode.AUTH_REQUIRED)
                .handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{not json"), res);
        assertEquals(401, res.status);
        assertEquals("application/json", contentTypeMimeOnly(res));
        assertTrue(res.body().contains("\"code\":\"auth_required\""), res.body());
        assertTrue(res.body().contains("\"reason\":\"chat_not_permitted\""), res.body());
    }

    @Test
    public void test_permissionDenied_signedIn_returnsForbiddenJsonWithoutSse() throws Exception {
        enableRagChat();
        final CapturingResponse res = new CapturingResponse();
        deniedStreamHandler(org.codelibs.fess.api.v2.V2ErrorCode.FORBIDDEN)
                .handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{\"message\":\"hi\"}"), res);
        assertEquals(403, res.status);
        assertEquals("application/json", contentTypeMimeOnly(res));
        assertTrue(res.body().contains("\"code\":\"forbidden\""), res.body());
    }

    /**
     * Overrides the default {@code rag.chat.enabled=false} via a {@link FessConfig.SimpleImpl}
     * subclass so we can reach the post-gate validation branches.
     */
    private static void enableRagChat() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isRagChatEnabled() {
                return true;
            }
        });
    }

    /** Enables RAG chat and sets how many chat requests one caller may have running at a time. */
    private static void enableRagChat(final int maxConcurrent) {
        ComponentUtil.setFessConfig(new org.codelibs.fess.mylasta.direction.FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isRagChatEnabled() {
                return true;
            }

            @Override
            public int getChatMaxConcurrentRequestsPerUser() {
                return maxConcurrent;
            }
        });
        ComponentUtil.register(new LoginRateLimiter(), "loginRateLimiter");
        ComponentUtil.register(new LoginRateLimiter(), LoginRateLimiter.class.getCanonicalName());
    }

    @Test
    public void test_sseHeadersNotSetOnPreStreamError() throws Exception {
        // When a gate check rejects the request (chat disabled here) the handler
        // must NOT set SSE headers — it returns application/json with the proper
        // HTTP status so clients can branch on status code and content type.
        final CapturingResponse res = new CapturingResponse();
        new ChatStreamHandler().handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{\"message\":\"hi\"}"), res);
        assertEquals("application/json", contentTypeMimeOnly(res));
        // SSE-specific headers must be absent for JSON error responses.
        assertNull(res.getHeader("X-Accel-Buffering"), "X-Accel-Buffering must not be set for pre-stream error responses");
    }

    @Test
    public void test_sendSseEvent_emitsCorrectWireFormat() {
        // sendSseEvent is protected and lives in the same package; exercise it directly
        // against a StringWriter so we lock down the v1-compatible wire format the static
        // theme JS parser depends on: "event: <name>\ndata: <json>\n\n".
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        new ChatStreamHandler().sendSseEvent(pw, "phase", new java.util.LinkedHashMap<>(Map.of("phase", "retrieval", "status", "start")));
        pw.flush();
        final String out = sw.toString();
        // The event line is fixed; the data line is JSON whose key order depends on map
        // iteration so we assert on its structural pieces rather than full equality.
        assertTrue(out.startsWith("event: phase\n"), out);
        assertTrue(out.endsWith("\n\n"), out);
        assertTrue(out.contains("data: {"), out);
        assertTrue(out.contains("\"phase\":\"retrieval\""), out);
        assertTrue(out.contains("\"status\":\"start\""), out);
    }

    @Test
    public void chatStream_rateLimited_returns429JsonEnvelope() throws Exception {
        // The per-user chat rate limit is a pre-stream gate check. On rejection the handler
        // returns HTTP 429 with application/json and a v2 envelope — NOT an SSE event.
        // Pre-saturate the CHAT bucket for the empty/guest user-code resolved by
        // ChatStreamHandler under the test harness, then assert the next request returns
        // the 429 JSON envelope.
        enableRagChat();
        // An authenticated caller is keyed by "u:<username>". Fix the rate-limit key via the
        // getRateLimitKey seam instead of stubbing SystemHelper/RateLimitHelper (smart-deploy
        // components whose ComponentUtil.register stubs are not reliably honored once the shared
        // test container has resolved the real ones across the full suite).
        final String key = "u:rate-limited-user";
        final LoginRateLimiter rl = new LoginRateLimiter();
        for (int i = 0; i < 30; i++) {
            rl.allow(LoginRateLimiter.Scope.CHAT, key, 30, 60);
        }
        ComponentUtil.register(rl, "loginRateLimiter");
        ComponentUtil.register(rl, LoginRateLimiter.class.getCanonicalName());
        try {
            final CapturingResponse res = new CapturingResponse();
            final ChatStreamHandler handler = new ChatStreamHandler() {
                @Override
                protected String getUserId(final jakarta.servlet.http.HttpServletRequest req) {
                    // Keep the userId seam pinned so the handler does not touch the real
                    // SystemHelper/UserInfoHelper DI path for chat-session binding.
                    return "rate-limited-user";
                }

                @Override
                protected String getRateLimitKey(final jakarta.servlet.http.HttpServletRequest req) {
                    return key;
                }
            };
            handler.handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{\"message\":\"hi\"}"), res);
            final String body = res.body();
            // The bucket for key is pre-saturated (30/30), so this request is the 31st and must
            // be rejected with the 429 JSON envelope — NOT an SSE event.
            assertEquals(429, res.status);
            assertEquals("application/json", contentTypeMimeOnly(res));
            assertTrue(body.contains("\"code\":\"rate_limited\""), body);
            assertTrue(body.contains("too many chat requests"), body);
            // Must NOT be SSE framing
            assertFalse(body.contains("event: error"), body);
        } finally {
            ComponentUtil.register(new LoginRateLimiter(), "loginRateLimiter");
            ComponentUtil.register(new LoginRateLimiter(), LoginRateLimiter.class.getCanonicalName());
        }
    }

    @Test
    public void chatStream_anonymousUser_rateLimitedByClientIp() throws Exception {
        // Regression for L-1: anonymous SSE callers used to bypass the throttle entirely because the
        // guard skipped a blank userId and keyed on the forgeable guest userCode. Now the handler
        // keys anonymous traffic by the client IP ("ip:<clientIp>"), so an anonymous caller from the
        // same IP that exceeds the limit IS rate-limited with the pre-stream 429 JSON envelope (NOT
        // an SSE event). Rotating/forging a userCode per request does not change the IP-based key.
        enableRagChat();
        final String clientIp = "203.0.113.7";
        final String key = "ip:" + clientIp;
        final LoginRateLimiter rl = new LoginRateLimiter();
        for (int i = 0; i < 30; i++) {
            rl.allow(LoginRateLimiter.Scope.CHAT, key, 30, 60);
        }
        ComponentUtil.register(rl, "loginRateLimiter");
        ComponentUtil.register(rl, LoginRateLimiter.class.getCanonicalName());
        try {
            final CapturingResponse res = new CapturingResponse();
            final ChatStreamHandler handler = new ChatStreamHandler() {
                @Override
                protected String getUserId(final jakarta.servlet.http.HttpServletRequest req) {
                    // A forged guest userCode — irrelevant to the IP-based throttle key below.
                    return "forged-guest";
                }

                @Override
                protected String getRateLimitKey(final jakarta.servlet.http.HttpServletRequest req) {
                    return key;
                }
            };
            handler.handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{\"message\":\"hi\"}"), res);
            final String body = res.body();
            // The IP bucket is pre-saturated (30/30), so this anonymous request must be the 429 JSON
            // envelope — NOT an SSE event.
            assertEquals(429, res.status);
            assertEquals("application/json", contentTypeMimeOnly(res));
            assertTrue(body.contains("\"code\":\"rate_limited\""), body);
            assertTrue(body.contains("too many chat requests"), body);
            assertFalse(body.contains("event: error"), body);
        } finally {
            ComponentUtil.register(new LoginRateLimiter(), "loginRateLimiter");
            ComponentUtil.register(new LoginRateLimiter(), LoginRateLimiter.class.getCanonicalName());
        }
    }

    // ── doc_id: chat about a single document ─────────────────────────────────────

    /** A stream handler with the user, rate-limit, SSE header, document-lookup and chat client seams pinned. */
    private static ChatStreamHandler docStreamHandler(final ChatClient client, final boolean documentExists, final List<String> lookedUp) {
        return new ChatStreamHandler() {
            @Override
            protected String getUserId(final HttpServletRequest req) {
                return "doc-user";
            }

            @Override
            protected String getRateLimitKey(final HttpServletRequest req) {
                return "u:doc-user";
            }

            @Override
            protected void setSseHeaders(final HttpServletResponse res) {
                res.setContentType("text/event-stream");
            }

            @Override
            protected boolean documentExists(final String docId) {
                lookedUp.add(docId);
                return documentExists;
            }

            @Override
            protected ChatClient getChatClient() {
                return client;
            }
        };
    }

    @Test
    public void test_docId_invalidReturns400BeforeStream() throws Exception {
        enableRagChat();
        final CapturingResponse res = new CapturingResponse();
        new ChatStreamHandler()
                .handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{\"message\":\"hi\",\"doc_id\":\"bad id!\"}"), res);
        assertEquals(400, res.status);
        assertEquals("application/json", contentTypeMimeOnly(res));
        assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
        assertTrue(res.body().contains("invalid doc_id"), res.body());
    }

    @Test
    public void test_docId_notFoundReturns404JsonEnvelopeWithoutSseHeaders() throws Exception {
        enableRagChat();
        ComponentUtil.register(new LoginRateLimiter(), "loginRateLimiter");
        ComponentUtil.register(new LoginRateLimiter(), LoginRateLimiter.class.getCanonicalName());
        final List<String> lookedUp = new ArrayList<>();
        final ChatClient client = new ChatClient() {
            @Override
            public ChatResult streamChatAboutDocument(final String sessionId, final String userMessage, final String userId,
                    final String docId, final ChatPhaseCallback callback) {
                throw new AssertionError("the chat client must not be called for a missing document");
            }
        };
        final CapturingResponse res = new CapturingResponse();
        docStreamHandler(client, false, lookedUp)
                .handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{\"message\":\"hi\",\"doc_id\":\"doc-1\"}"), res);
        assertEquals(404, res.status);
        assertEquals("application/json", contentTypeMimeOnly(res));
        assertTrue(res.body().contains("\"code\":\"not_found\""), res.body());
        assertTrue(res.body().contains("doc not found: doc-1"), res.body());
        assertFalse(res.body().contains("event:"), res.body());
        assertEquals(List.of("doc-1"), lookedUp);
    }

    @Test
    public void test_docId_dispatchesToDocumentChatAndStreamsEvents() throws Exception {
        enableRagChat();
        ComponentUtil.register(new LoginRateLimiter(), "loginRateLimiter");
        ComponentUtil.register(new LoginRateLimiter(), LoginRateLimiter.class.getCanonicalName());
        final List<String> calls = new ArrayList<>();
        final ChatClient client = new ChatClient() {
            @Override
            public ChatResult streamChatEnhanced(final String sessionId, final String userMessage, final String userId,
                    final Map<String, String[]> fields, final String[] extraQueries, final ChatPhaseCallback callback) {
                throw new AssertionError("search-based chat must not be used with doc_id");
            }

            @Override
            public ChatResult streamChatAboutDocument(final String sessionId, final String userMessage, final String userId,
                    final String docId, final ChatPhaseCallback callback) {
                calls.add(sessionId + "|" + userMessage + "|" + userId + "|" + docId);
                callback.onPhaseStart(ChatPhaseCallback.PHASE_FETCH, "Retrieving document content...");
                callback.onPhaseComplete(ChatPhaseCallback.PHASE_FETCH);
                callback.onPhaseStart(ChatPhaseCallback.PHASE_ANSWER, "Generating response...");
                callback.onChunk("the summary", true);
                callback.onPhaseComplete(ChatPhaseCallback.PHASE_ANSWER);
                final ChatSource source = new ChatSource();
                source.setIndex(1);
                source.setDocId(docId);
                source.setTitle("Doc Title");
                final ChatMessage assistant = new ChatMessage("assistant", "the summary");
                assistant.setSources(List.of(source));
                assistant.setHtmlContent("<p>the summary</p>");
                return new ChatResult("sess-9", assistant, java.util.Collections.emptyList());
            }
        };
        final List<String> lookedUp = new ArrayList<>();
        final CapturingResponse res = new CapturingResponse();
        docStreamHandler(client, true, lookedUp).handle(new StubRequest("POST", "/api/v2/chat/stream")
                .withJsonBody("{\"message\":\"summarize\",\"session_id\":\"s1\",\"doc_id\":\"doc-1\"}"), res);
        assertEquals(List.of("s1|summarize|doc-user|doc-1"), calls);
        final String body = res.body();
        assertEquals("text/event-stream", contentTypeMimeOnly(res));
        assertTrue(body.contains("event: phase\ndata: {"), body);
        assertTrue(body.contains("\"phase\":\"fetch\""), body);
        assertTrue(body.contains("\"phase\":\"answer\""), body);
        assertTrue(body.contains("event: chunk\ndata: {\"content\":\"the summary\"}"), body);
        assertTrue(body.contains("event: sources\ndata: {"), body);
        assertTrue(body.contains("\"doc_id\":\"doc-1\""), body);
        assertTrue(body.contains("event: done\ndata: {"), body);
        assertTrue(body.indexOf("event: sources") < body.indexOf("event: done"), body);
    }

    @Test
    public void test_withoutDocId_usesNormalStreamAndSkipsLookup() throws Exception {
        enableRagChat();
        ComponentUtil.register(new LoginRateLimiter(), "loginRateLimiter");
        ComponentUtil.register(new LoginRateLimiter(), LoginRateLimiter.class.getCanonicalName());
        final List<String> calls = new ArrayList<>();
        final ChatClient client = new ChatClient() {
            @Override
            public ChatResult streamChatEnhanced(final String sessionId, final String userMessage, final String userId,
                    final ChatPhaseCallback callback) {
                calls.add(userMessage);
                return new ChatResult("sess-1", new ChatMessage("assistant", "normal"), java.util.Collections.emptyList());
            }

            @Override
            public ChatResult streamChatAboutDocument(final String sessionId, final String userMessage, final String userId,
                    final String docId, final ChatPhaseCallback callback) {
                throw new AssertionError("document chat must not be used without doc_id");
            }
        };
        final List<String> lookedUp = new ArrayList<>();
        final CapturingResponse res = new CapturingResponse();
        docStreamHandler(client, false, lookedUp)
                .handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{\"message\":\"hi\"}"), res);
        assertEquals(List.of("hi"), calls);
        assertTrue(res.body().contains("event: done"), res.body());
        assertTrue(lookedUp.isEmpty(), "no document lookup without doc_id");
    }

    // ── chat log ───────────────────────────────────────────────────────────────

    @Test
    public void test_chatLog_recordsStreamSuccessWithUsage() throws Exception {
        enableRagChat();
        ComponentUtil.register(new LoginRateLimiter(), "loginRateLimiter");
        ComponentUtil.register(new LoginRateLimiter(), LoginRateLimiter.class.getCanonicalName());
        final ChatClient client = new ChatClient() {
            @Override
            public ChatResult streamChatEnhanced(final String sessionId, final String userMessage, final String userId,
                    final ChatPhaseCallback callback) {
                final LlmUsageCollector usage = LlmUsageCollector.current();
                usage.recordCall();
                usage.recordIntent(ChatIntent.FAQ);
                // a streaming LLM client may report its usage from another thread
                final Thread thread = new Thread(() -> usage.recordUsage(new LlmUsage(100, 20, null, "model-a")));
                thread.start();
                try {
                    thread.join();
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return new ChatResult("sess-1", new ChatMessage("assistant", "normal"), java.util.Collections.emptyList());
            }
        };
        final RecordingStreamHandler handler = new RecordingStreamHandler(client);
        handler.handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{\"message\":\"hi\"}"), new CapturingResponse());

        assertEquals(1, handler.recorded.size());
        final Object[] call = handler.recorded.get(0);
        final ChatLog chatLog = (ChatLog) call[0];
        assertEquals(ChatLog.STATUS_SUCCESS, call[1]);
        assertNull(call[2]);
        final LlmUsageCollector usage = (LlmUsageCollector) call[4];
        assertEquals(1, usage.getLlmCalls());
        assertEquals(Long.valueOf(120), usage.getTotalTokens());
        assertEquals("model-a", usage.getModel());
        assertEquals("faq", usage.getIntent());
        assertNotNull(call[5]);
        assertEquals(ChatLog.ACCESS_TYPE_STREAM, chatLog.getAccessType());
        assertEquals(ChatLog.CHAT_TYPE_CHAT, chatLog.getChatType());
        assertNull(LlmUsageCollector.current(), "the collector must be unbound after the request");
    }

    @Test
    public void test_chatLog_recordsStreamLlmError() throws Exception {
        enableRagChat();
        ComponentUtil.register(new LoginRateLimiter(), "loginRateLimiter");
        ComponentUtil.register(new LoginRateLimiter(), LoginRateLimiter.class.getCanonicalName());
        final LlmException failure = new LlmException("limited", LlmException.ERROR_RATE_LIMIT);
        final ChatClient client = new ChatClient() {
            @Override
            public ChatResult streamChatAboutDocument(final String sessionId, final String userMessage, final String userId,
                    final String docId, final ChatPhaseCallback callback) {
                throw failure;
            }
        };
        final RecordingStreamHandler handler = new RecordingStreamHandler(client);
        handler.handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{\"message\":\"hi\",\"doc_id\":\"doc-1\"}"),
                new CapturingResponse());

        assertEquals(1, handler.recorded.size());
        final Object[] call = handler.recorded.get(0);
        assertEquals(ChatLog.STATUS_ERROR, call[1]);
        assertSame(failure, call[2]);
        assertNull(call[5]);
        assertEquals(ChatLog.CHAT_TYPE_DOCUMENT, ((ChatLog) call[0]).getChatType());
        assertNull(LlmUsageCollector.current());
    }

    @Test
    public void test_chatLog_recordsCancelledOnClientDisconnect() throws Exception {
        enableRagChat();
        ComponentUtil.register(new LoginRateLimiter(), "loginRateLimiter");
        ComponentUtil.register(new LoginRateLimiter(), LoginRateLimiter.class.getCanonicalName());
        final ChatClient client = new ChatClient() {
            @Override
            public ChatResult streamChatEnhanced(final String sessionId, final String userMessage, final String userId,
                    final ChatPhaseCallback callback) {
                throw new ClientDisconnectedException();
            }
        };
        final RecordingStreamHandler handler = new RecordingStreamHandler(client);
        handler.handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{\"message\":\"hi\"}"), new CapturingResponse());

        assertEquals(1, handler.recorded.size());
        assertEquals(ChatLog.STATUS_CANCELLED, handler.recorded.get(0)[1]);
        assertNull(handler.recorded.get(0)[2]);
    }

    // ── concurrent chat requests per caller ─────────────────────────────────────

    private static ChatResult plainResult() {
        return new ChatResult("sess-1", new ChatMessage("assistant", "normal"), java.util.Collections.emptyList());
    }

    private static CapturingResponse postStream(final ChatStreamHandler handler) throws IOException {
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody("{\"message\":\"hi\"}"), res);
        return res;
    }

    @Test
    public void test_concurrentLimit_refusesARequestBeforeAnySseHeader() throws Exception {
        enableRagChat(1);
        final ChatStreamHandler[] handler = new ChatStreamHandler[1];
        final CapturingResponse[] nested = new CapturingResponse[1];
        final ChatClient client = new ChatClient() {
            private int calls;

            @Override
            public ChatResult streamChatEnhanced(final String sessionId, final String userMessage, final String userId,
                    final ChatPhaseCallback callback) {
                if (++calls == 1) {
                    try {
                        nested[0] = postStream(handler[0]);
                    } catch (final IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                }
                return plainResult();
            }
        };
        final List<HttpServletResponse> sseResponses = new ArrayList<>();
        handler[0] = new RecordingStreamHandler(client) {
            @Override
            protected void setSseHeaders(final HttpServletResponse res) {
                sseResponses.add(res);
                super.setSseHeaders(res);
            }
        };
        final CapturingResponse first = postStream(handler[0]);

        assertTrue(first.body().contains("event: done"), first.body());
        assertEquals(429, nested[0].status);
        assertEquals("5", nested[0].getHeader("Retry-After"));
        assertEquals("application/json", contentTypeMimeOnly(nested[0]));
        assertTrue(nested[0].body().contains("\"code\":\"rate_limited\""), nested[0].body());
        assertTrue(nested[0].body().contains("\"reason\":\"concurrent_limit\""), nested[0].body());
        assertEquals(List.of(first), sseResponses);
    }

    @Test
    public void test_concurrentLimit_slotIsFreeAfterSuccessLlmErrorAndClientDisconnect() throws Exception {
        enableRagChat(1);
        final ChatClient client = new ChatClient() {
            private int calls;

            @Override
            public ChatResult streamChatEnhanced(final String sessionId, final String userMessage, final String userId,
                    final ChatPhaseCallback callback) {
                calls++;
                if (calls == 2) {
                    throw new LlmException("failed", LlmException.ERROR_TIMEOUT);
                }
                if (calls == 4) {
                    throw new ClientDisconnectedException();
                }
                return plainResult();
            }
        };
        final RecordingStreamHandler handler = new RecordingStreamHandler(client);
        for (int i = 0; i < 5; i++) {
            assertEquals("text/event-stream", contentTypeMimeOnly(postStream(handler)));
        }
        assertEquals(5, handler.recorded.size());
        assertEquals(ChatLog.STATUS_CANCELLED, handler.recorded.get(3)[1]);
        assertEquals(ChatLog.STATUS_SUCCESS, handler.recorded.get(4)[1]);
    }

    @Test
    public void test_concurrentLimit_slotIsFreeAfterTheChatLogCannotBeCreated() throws Exception {
        enableRagChat(1);
        final ChatClient client = new ChatClient() {
            @Override
            public ChatResult streamChatEnhanced(final String sessionId, final String userMessage, final String userId,
                    final ChatPhaseCallback callback) {
                return plainResult();
            }
        };
        final RecordingStreamHandler handler = new RecordingStreamHandler(client) {
            private int calls;

            @Override
            protected ChatLog createChatLog(final String accessType, final boolean documentChat, final String sessionId,
                    final String llmName, final long requestedTime) {
                if (++calls == 1) {
                    throw new IllegalStateException("no chat log");
                }
                return super.createChatLog(accessType, documentChat, sessionId, llmName, requestedTime);
            }
        };
        try {
            postStream(handler);
            fail("the failure must not be swallowed");
        } catch (final IllegalStateException e) {
            assertEquals("no chat log", e.getMessage());
        }
        assertTrue(postStream(handler).body().contains("event: done"));
    }

    /** A stream handler that captures what it records in the chat log instead of storing it. */
    private static class RecordingStreamHandler extends ChatStreamHandler {
        final List<Object[]> recorded = new ArrayList<>();
        private final ChatClient client;

        RecordingStreamHandler(final ChatClient client) {
            this.client = client;
        }

        @Override
        protected String getUserId(final HttpServletRequest req) {
            return "log-user";
        }

        @Override
        protected String getRateLimitKey(final HttpServletRequest req) {
            return "u:log-user";
        }

        @Override
        protected void setSseHeaders(final HttpServletResponse res) {
            res.setContentType("text/event-stream");
        }

        @Override
        protected boolean documentExists(final String docId) {
            return true;
        }

        @Override
        protected ChatClient getChatClient() {
            return client;
        }

        @Override
        protected void recordChatLog(final ChatLog chatLog, final String status, final Throwable error, final long responseTime,
                final LlmUsageCollector usage, final ChatResult result) {
            recorded.add(new Object[] { chatLog, status, error, responseTime, usage, result });
        }
    }

    // ── SSE event snake_case key verification ─────────────────────────────────

    @Test
    public void test_sendSseEvent_doneEvent_snakeCase() {
        // done event must use snake_case: session_id, html_content
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        final java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("session_id", "sess-001");
        data.put("html_content", "<p>Answer</p>");
        new ChatStreamHandler().sendSseEvent(pw, "done", data);
        pw.flush();
        final String out = sw.toString();
        assertTrue(out.contains("\"session_id\":\"sess-001\""), "done event must use snake_case session_id: " + out);
        assertTrue(out.contains("\"html_content\":"), "done event must use snake_case html_content: " + out);
        assertFalse(out.contains("\"sessionId\""), "done event must NOT use camelCase sessionId: " + out);
        assertFalse(out.contains("\"htmlContent\""), "done event must NOT use camelCase htmlContent: " + out);
    }

    @Test
    public void test_sendSseEvent_fallbackEvent_snakeCase() {
        // fallback event must use snake_case: original_query, new_query
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        final java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("phase", "retrieval");
        data.put("reason", "no_results");
        data.put("original_query", "original q");
        data.put("new_query", "relaxed q");
        new ChatStreamHandler().sendSseEvent(pw, "fallback", data);
        pw.flush();
        final String out = sw.toString();
        assertTrue(out.startsWith("event: fallback\n"), "must be fallback event: " + out);
        assertTrue(out.contains("\"original_query\":"), "fallback event must use snake_case original_query: " + out);
        assertTrue(out.contains("\"new_query\":"), "fallback event must use snake_case new_query: " + out);
        assertFalse(out.contains("\"originalQuery\""), "fallback event must NOT use camelCase originalQuery: " + out);
        assertFalse(out.contains("\"newQuery\""), "fallback event must NOT use camelCase newQuery: " + out);
    }

    @Test
    public void test_sendSseEvent_retryEvent_snakeCase() {
        // retry event must use snake_case: max_attempts, sleep_ms
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        final java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("phase", "generation");
        data.put("operation", "llm_call");
        data.put("attempt", 1);
        data.put("max_attempts", 3);
        data.put("sleep_ms", 500L);
        new ChatStreamHandler().sendSseEvent(pw, "retry", data);
        pw.flush();
        final String out = sw.toString();
        assertTrue(out.startsWith("event: retry\n"), "must be retry event: " + out);
        assertTrue(out.contains("\"max_attempts\":"), "retry event must use snake_case max_attempts: " + out);
        assertTrue(out.contains("\"sleep_ms\":"), "retry event must use snake_case sleep_ms: " + out);
        assertFalse(out.contains("\"maxAttempts\""), "retry event must NOT use camelCase maxAttempts: " + out);
        assertFalse(out.contains("\"sleepMs\""), "retry event must NOT use camelCase sleepMs: " + out);
    }

    @Test
    public void test_sendSseEvent_waitingEvent_snakeCase() {
        // waiting event must use snake_case: elapsed_ms, timeout_ms
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        final java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("phase", "retrieval");
        data.put("reason", "queue_full");
        data.put("elapsed_ms", 1200L);
        data.put("timeout_ms", 30000L);
        new ChatStreamHandler().sendSseEvent(pw, "waiting", data);
        pw.flush();
        final String out = sw.toString();
        assertTrue(out.startsWith("event: waiting\n"), "must be waiting event: " + out);
        assertTrue(out.contains("\"elapsed_ms\":"), "waiting event must use snake_case elapsed_ms: " + out);
        assertTrue(out.contains("\"timeout_ms\":"), "waiting event must use snake_case timeout_ms: " + out);
        assertFalse(out.contains("\"elapsedMs\""), "waiting event must NOT use camelCase elapsedMs: " + out);
        assertFalse(out.contains("\"timeoutMs\""), "waiting event must NOT use camelCase timeoutMs: " + out);
    }

    @Test
    public void test_sendSseEvent_errorEvent_snakeCase() {
        // error event must use snake_case error_code — NOT camelCase errorCode
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        final java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("message", "llm_unavailable");
        data.put("error_code", "llm_unavailable");
        new ChatStreamHandler().sendSseEvent(pw, "error", data);
        pw.flush();
        final String out = sw.toString();
        assertTrue(out.startsWith("event: error\n"), "must be error event: " + out);
        assertTrue(out.contains("\"error_code\":"), "error event must use snake_case error_code: " + out);
        assertFalse(out.contains("\"errorCode\""), "error event must NOT use camelCase errorCode: " + out);
    }

    @Test
    public void test_phaseCallback_onError_producesSnakeCaseErrorCode() {
        // newPhaseCallback.onError must emit error_code (not errorCode) via sendSseEvent.
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        final boolean[] holder = { false };
        final org.codelibs.fess.chat.ChatPhaseCallback cb = new ChatStreamHandler().newPhaseCallback(pw, holder);
        cb.onError("generation", "llm_error");
        pw.flush();
        final String out = sw.toString();
        assertTrue(out.startsWith("event: error\n"), "callback onError must emit SSE error event: " + out);
        assertTrue(out.contains("\"error_code\":\"llm_error\""), "onError must use snake_case error_code: " + out);
        assertFalse(out.contains("\"errorCode\""), "onError must NOT emit camelCase errorCode: " + out);
        assertTrue(holder[0], "errorEmittedHolder must be set to true after onError");
    }

    @Test
    public void test_phaseCallback_onPhaseComplete_hitCountBecomesSnakeCase() {
        // onPhaseComplete with hitCount in payload → must be renamed to hit_count in SSE output
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        final org.codelibs.fess.chat.ChatPhaseCallback cb = new ChatStreamHandler().newPhaseCallback(pw);
        final java.util.Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("hitCount", 42);
        cb.onPhaseComplete("retrieval", payload);
        pw.flush();
        final String out = sw.toString();
        assertTrue(out.startsWith("event: phase\n"), "phase complete must emit phase SSE event: " + out);
        assertTrue(out.contains("\"hit_count\":42"), "hitCount must be renamed to hit_count: " + out);
        assertFalse(out.contains("\"hitCount\""), "hitCount camelCase must NOT appear in SSE output: " + out);
    }

    @Test
    public void test_phaseCallback_onRetry_usesSnakeCaseKeys() {
        // onRetry must emit max_attempts and sleep_ms (not camelCase)
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        final org.codelibs.fess.chat.ChatPhaseCallback cb = new ChatStreamHandler().newPhaseCallback(pw);
        cb.onRetry("generation", "llm_call", 1, 3, 500L, null);
        pw.flush();
        final String out = sw.toString();
        assertTrue(out.startsWith("event: retry\n"), "onRetry must emit retry SSE event: " + out);
        assertTrue(out.contains("\"max_attempts\":3"), "onRetry must use max_attempts: " + out);
        assertTrue(out.contains("\"sleep_ms\":500"), "onRetry must use sleep_ms: " + out);
        assertFalse(out.contains("\"maxAttempts\""), "onRetry must NOT use maxAttempts: " + out);
        assertFalse(out.contains("\"sleepMs\""), "onRetry must NOT use sleepMs: " + out);
    }

    @Test
    public void test_phaseCallback_onWaiting_usesSnakeCaseKeys() {
        // onWaiting must emit elapsed_ms and timeout_ms (not camelCase)
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        final org.codelibs.fess.chat.ChatPhaseCallback cb = new ChatStreamHandler().newPhaseCallback(pw);
        cb.onWaiting("retrieval", "queue_full", 1200L, 30000L);
        pw.flush();
        final String out = sw.toString();
        assertTrue(out.startsWith("event: waiting\n"), "onWaiting must emit waiting SSE event: " + out);
        assertTrue(out.contains("\"elapsed_ms\":1200"), "onWaiting must use elapsed_ms: " + out);
        assertTrue(out.contains("\"timeout_ms\":30000"), "onWaiting must use timeout_ms: " + out);
        assertFalse(out.contains("\"elapsedMs\""), "onWaiting must NOT use elapsedMs: " + out);
        assertFalse(out.contains("\"timeoutMs\""), "onWaiting must NOT use timeoutMs: " + out);
    }

    @Test
    public void test_phaseCallback_onFallback_usesSnakeCaseKeys() {
        // onFallback must emit original_query and new_query (not camelCase)
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        final org.codelibs.fess.chat.ChatPhaseCallback cb = new ChatStreamHandler().newPhaseCallback(pw);
        cb.onFallback("retrieval", "no_results", "original q", "relaxed q");
        pw.flush();
        final String out = sw.toString();
        assertTrue(out.startsWith("event: fallback\n"), "onFallback must emit fallback SSE event: " + out);
        assertTrue(out.contains("\"original_query\":\"original q\""), "onFallback must use original_query: " + out);
        assertTrue(out.contains("\"new_query\":\"relaxed q\""), "onFallback must use new_query: " + out);
        assertFalse(out.contains("\"originalQuery\""), "onFallback must NOT use originalQuery: " + out);
        assertFalse(out.contains("\"newQuery\""), "onFallback must NOT use newQuery: " + out);
    }

    // ── M-11: SSE keep-alive ping (defeats nginx proxy_read_timeout during long LLM phases) ───

    @Test
    public void test_keepalivePinger_emitsCommentLineOnInterval() throws Exception {
        // Use a small interval (50ms) so the scheduler fires several times during a short
        // wait. The pinger emits ": keepalive\n\n" (SSE comment) which EventSource clients
        // ignore but which keeps the TCP connection alive across idle-timeout proxies.
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        final Object lock = new Object();
        final ChatStreamHandler handler = new ChatStreamHandler();
        handler.init();
        final java.util.concurrent.ScheduledFuture<?> future = handler.startKeepalivePinger(pw, lock, 50L);
        try {
            // Wait long enough for at least 2 pings to fire (50ms * 3 = 150ms; allow extra slack).
            Thread.sleep(300L);
        } finally {
            handler.stopKeepalivePinger(future);
            handler.destroy();
        }
        final String out;
        synchronized (lock) {
            pw.flush();
            out = sw.toString();
        }
        // Must emit the SSE comment line.
        assertTrue(out.contains(": keepalive\n\n"), "keep-alive comment must appear: " + out);
        // And must emit MORE than once across the wait window.
        final int count = out.split(java.util.regex.Pattern.quote(": keepalive\n\n"), -1).length - 1;
        assertTrue(count >= 2, "expected >=2 keep-alive pings, got " + count + " in: " + out);
    }

    @Test
    public void test_keepalivePinger_disabledWhenIntervalZero() {
        // intervalMs <= 0 must NOT schedule any work — returns null so the handler can
        // skip shutdown logic and unit tests can verify the disable path.
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        final ChatStreamHandler handler = new ChatStreamHandler();
        handler.init();
        try {
            assertNull(handler.startKeepalivePinger(pw, new Object(), 0L), "intervalMs=0 must disable the pinger");
            assertNull(handler.startKeepalivePinger(pw, new Object(), -1L), "negative interval must disable the pinger");
        } finally {
            handler.destroy();
        }
    }

    @Test
    public void test_keepalivePinger_serializesWritesWithEvents() throws Exception {
        // Verify that a concurrent SSE event emission and a keep-alive ping cannot interleave
        // inside a frame. We synchronize event emission on the SAME writeLock the pinger uses;
        // after running both concurrently, every "event: " line must be immediately followed
        // by a "data: " line on the very next line, i.e. no ":keepalive" wedged between them.
        final StringWriter sw = new StringWriter();
        final PrintWriter pw = new PrintWriter(sw);
        final Object lock = new Object();
        final ChatStreamHandler handler = new ChatStreamHandler();
        handler.init();
        final java.util.concurrent.ScheduledFuture<?> future = handler.startKeepalivePinger(pw, lock, 5L);
        try {
            // Hammer the same lock from this thread emitting phase events.
            for (int i = 0; i < 200; i++) {
                final java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
                data.put("phase", "retrieval");
                data.put("status", "start");
                handler.emitSafely(pw, "phase", data, lock);
            }
        } finally {
            handler.stopKeepalivePinger(future);
            handler.destroy();
        }
        synchronized (lock) {
            pw.flush();
        }
        final String out = sw.toString();
        // Walk every "event:" occurrence and assert the next non-empty line starts with "data:".
        final String[] lines = out.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].startsWith("event: ")) {
                assertTrue(i + 1 < lines.length && lines[i + 1].startsWith("data: "),
                        "event line must be immediately followed by data line — keepalive must not interleave; " + "got at " + i + ": ["
                                + lines[i] + "] / [" + (i + 1 < lines.length ? lines[i + 1] : "<eof>") + "] full output:\n" + out);
            }
        }
    }

    @Test
    public void test_resolveKeepaliveIntervalMs_defaultsTo15s() {
        // When the config getter is unavailable (slim test harness) the helper must fall
        // back to the documented default of 15000ms — never throw, never return 0 (which
        // would silently disable the pinger in production).
        final ChatStreamHandler handler = new ChatStreamHandler();
        // SimpleImpl will resolve to the default via the generated default map (15000ms).
        // Use a stub that explicitly throws to exercise the catch branch.
        final FessConfig throwing = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getApiChatStreamKeepaliveIntervalMsAsInteger() {
                throw new RuntimeException("not configured");
            }
        };
        assertEquals(15000L, handler.resolveKeepaliveIntervalMs(throwing));
    }

    // ── MAJOR-3: shared keepalive pool tests ───────────────────────────────────

    @Test
    public void test_sharedKeepalivePool_singleInstanceAcrossRequests() throws Exception {
        // Multiple concurrent requests must share a single ScheduledExecutorService
        // instance, not create one per request. We verify this by comparing the pool
        // reference obtained via reflection before and after calling startKeepalivePinger
        // on the same handler instance.
        final ChatStreamHandler handler = new ChatStreamHandler();
        handler.init();
        try {
            final java.lang.reflect.Field poolField = ChatStreamHandler.class.getDeclaredField("sharedKeepalivePool");
            poolField.setAccessible(true);
            final java.util.concurrent.ScheduledExecutorService pool1 =
                    (java.util.concurrent.ScheduledExecutorService) poolField.get(handler);

            final StringWriter sw = new StringWriter();
            final PrintWriter pw = new PrintWriter(sw);
            final Object lock = new Object();

            // Simulate two concurrent requests — both must obtain futures from the same pool.
            final java.util.concurrent.ScheduledFuture<?> f1 = handler.startKeepalivePinger(pw, lock, 10000L);
            final java.util.concurrent.ScheduledFuture<?> f2 = handler.startKeepalivePinger(pw, lock, 10000L);

            // Pool reference must be identical between calls.
            final java.util.concurrent.ScheduledExecutorService pool2 =
                    (java.util.concurrent.ScheduledExecutorService) poolField.get(handler);
            assertTrue("sharedKeepalivePool must be the same instance across multiple startKeepalivePinger calls", pool1 == pool2);

            // Futures are distinct per-request tasks even though the pool is shared.
            assertNotNull(f1, "first future must not be null");
            assertNotNull(f2, "second future must not be null");
            assertTrue("each request must receive a distinct ScheduledFuture", f1 != f2);

            handler.stopKeepalivePinger(f1);
            handler.stopKeepalivePinger(f2);
        } finally {
            handler.destroy();
        }
    }

    @Test
    public void test_keepaliveFutureCancelledOnRequestEnd() throws Exception {
        // stopKeepalivePinger must cancel the future (cancel(false)) without affecting
        // the shared pool. After cancellation the future must report isDone() == true
        // while the pool itself remains alive (not isShutdown()).
        final ChatStreamHandler handler = new ChatStreamHandler();
        handler.init();
        try {
            final java.lang.reflect.Field poolField = ChatStreamHandler.class.getDeclaredField("sharedKeepalivePool");
            poolField.setAccessible(true);
            final java.util.concurrent.ScheduledExecutorService pool =
                    (java.util.concurrent.ScheduledExecutorService) poolField.get(handler);

            final StringWriter sw = new StringWriter();
            final PrintWriter pw = new PrintWriter(sw);
            // Use a very long interval so the task never actually fires during the test.
            final java.util.concurrent.ScheduledFuture<?> future = handler.startKeepalivePinger(pw, new Object(), 60000L);
            assertNotNull(future, "future must not be null");
            assertFalse(future.isDone(), "future must not be done before cancellation");

            handler.stopKeepalivePinger(future);

            // Future must be cancelled.
            assertTrue(future.isDone(), "future must be done after stopKeepalivePinger");
            assertTrue(future.isCancelled(), "future must be cancelled (not completed normally) after stopKeepalivePinger");

            // Shared pool must remain alive — only the request-level future is cancelled.
            assertFalse(pool.isShutdown(), "shared pool must NOT be shut down after stopKeepalivePinger");
        } finally {
            handler.destroy();
        }
    }

    @Test
    public void test_keepalivePoolThreadNaming() throws Exception {
        // Threads in the shared pool must follow the fess-sse-keepalive-N naming pattern
        // so they are identifiable in thread dumps and do not collide with other pools.
        final ChatStreamHandler handler = new ChatStreamHandler();
        handler.init();
        try {
            // Submit a task that captures the name of the executing thread, then await it.
            final java.lang.reflect.Field poolField = ChatStreamHandler.class.getDeclaredField("sharedKeepalivePool");
            poolField.setAccessible(true);
            final java.util.concurrent.ScheduledExecutorService pool =
                    (java.util.concurrent.ScheduledExecutorService) poolField.get(handler);

            final java.util.concurrent.CompletableFuture<String> threadNameFuture = new java.util.concurrent.CompletableFuture<>();
            pool.submit(() -> threadNameFuture.complete(Thread.currentThread().getName()));
            final String threadName = threadNameFuture.get(3, java.util.concurrent.TimeUnit.SECONDS);

            assertTrue(threadName.matches("fess-sse-keepalive-\\d+"),
                    "keepalive pool thread name must match fess-sse-keepalive-N pattern; got: " + threadName);
        } finally {
            handler.destroy();
        }
    }

    @Test
    public void test_oversizedBody_returnsJsonEnvelope() throws Exception {
        // V2JsonBody caps the body at MAX_BODY_BYTES (32KiB for the streaming handler).
        // Any larger payload must return HTTP 413 application/json — not an SSE event —
        // because body-parse is a pre-stream gate check.
        enableRagChat();
        final String bigBody = "{\"message\":\"" + "x".repeat(40 * 1024) + "\"}";
        final CapturingResponse res = new CapturingResponse();
        new ChatStreamHandler().handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody(bigBody), res);
        assertEquals(413, res.status);
        assertEquals("application/json", contentTypeMimeOnly(res));
        final String out = res.body();
        assertTrue(out.contains("\"code\":\"payload_too_large\""), out);
        // Must NOT be SSE framing
        assertFalse(out.contains("event: error"), out);
    }

    @Test
    public void test_handle_payloadTooLarge_returns413() throws Exception {
        // A body exceeding MAX_BODY_BYTES (32 KiB) must return HTTP 413 with the
        // payload_too_large error code — not 400 invalid_request — and NOT use SSE framing.
        // This is a pre-stream gate check: V2EnvelopeWriter writes the JSON error envelope.
        enableRagChat();
        final String bigBody = "{\"message\":\"" + "x".repeat(33 * 1024) + "\"}";
        final CapturingResponse res = new CapturingResponse();
        new ChatStreamHandler().handle(new StubRequest("POST", "/api/v2/chat/stream").withJsonBody(bigBody), res);
        assertEquals(413, res.status);
        assertEquals("application/json", contentTypeMimeOnly(res));
        assertTrue(res.body().contains("\"code\":\"payload_too_large\""), res.body());
        assertFalse(res.body().contains("event: error"), res.body());
    }

    @Test
    public void test_handle_unsupportedMediaType_returns415() throws Exception {
        // A POST with Content-Type text/plain must return HTTP 415 with the
        // unsupported_media_type error code — not 400 invalid_request — and NOT use SSE framing.
        enableRagChat();
        final StubRequest req = new StubRequest("POST", "/api/v2/chat/stream") {
            @Override
            public String getContentType() {
                return "text/plain";
            }
        };
        final CapturingResponse res = new CapturingResponse();
        new ChatStreamHandler().handle(req, res);
        assertEquals(415, res.status);
        assertEquals("application/json", contentTypeMimeOnly(res));
        assertTrue(res.body().contains("\"code\":\"unsupported_media_type\""), res.body());
        assertFalse(res.body().contains("event: error"), res.body());
    }

    // ── E-1: client-disconnect detection via PrintWriter.checkError() ─────────

    @Test
    public void test_emissionLoop_exitsOnClientDisconnect() {
        // Arrange: a PrintWriter whose checkError() returns true after 2 successful
        // writes (simulating a mid-stream client disconnect). Drive onChunk with
        // 10 tokens and assert the callback throws ClientDisconnectedException on
        // the 3rd call, before all 10 tokens are emitted.
        final java.util.concurrent.atomic.AtomicInteger writeCount = new java.util.concurrent.atomic.AtomicInteger(0);
        final java.io.StringWriter sw = new java.io.StringWriter();
        // Wrap a PrintWriter that reports checkError()=true after 2 emitSafely calls.
        final PrintWriter disconnectingWriter = new PrintWriter(sw) {
            @Override
            public boolean checkError() {
                // Return true once 2 chunk events have been written (simulates disconnect).
                return writeCount.get() >= 2;
            }

            @Override
            public void write(final String s) {
                super.write(s);
                // Count each "event: chunk" line to track chunks emitted.
                if (s.startsWith("event: chunk")) {
                    writeCount.incrementAndGet();
                }
            }
        };

        final boolean[] errorEmittedHolder = { false };
        final org.codelibs.fess.chat.ChatPhaseCallback cb =
                new ChatStreamHandler().newPhaseCallback(disconnectingWriter, errorEmittedHolder, new Object());

        // Act: emit 10 chunks — should throw ClientDisconnectedException on the 3rd.
        int emittedBeforeDisconnect = 0;
        boolean disconnectDetected = false;
        for (int i = 0; i < 10; i++) {
            try {
                cb.onChunk("token" + i, false);
                emittedBeforeDisconnect++;
            } catch (final ClientDisconnectedException cde) {
                disconnectDetected = true;
                break;
            }
        }

        // Assert: disconnect was detected and emission stopped before all 10 tokens.
        assertTrue(disconnectDetected, "ClientDisconnectedException must be thrown when checkError() returns true");
        assertTrue(emittedBeforeDisconnect < 10,
                "handler must stop emitting after disconnect; emitted " + emittedBeforeDisconnect + " of 10 tokens");
        // The error event must NOT have been emitted to the dead socket.
        assertFalse(errorEmittedHolder[0], "errorEmittedHolder must remain false on disconnect (no error SSE to dead socket)");
    }

    @Test
    public void test_phaseStart_exitsOnClientDisconnect() {
        // A phase can start a run of LLM calls without any chunk in between (the part
        // summaries of a long document), so a phase start must notice a closed client too.
        final java.io.StringWriter sw = new java.io.StringWriter();
        final PrintWriter disconnectedWriter = new PrintWriter(sw) {
            @Override
            public boolean checkError() {
                return true;
            }
        };
        final boolean[] errorEmittedHolder = { false };
        final org.codelibs.fess.chat.ChatPhaseCallback cb =
                new ChatStreamHandler().newPhaseCallback(disconnectedWriter, errorEmittedHolder, new Object());

        boolean disconnectDetected = false;
        try {
            cb.onPhaseStart("fetch", "Summarizing document part 2 of 5...");
        } catch (final ClientDisconnectedException cde) {
            disconnectDetected = true;
        }

        assertTrue(disconnectDetected, "ClientDisconnectedException must be thrown when checkError() returns true");
        assertFalse(sw.toString().contains("event: phase"), sw.toString());
    }

    @Test
    public void test_clientDisconnectedException_isNotErrorEmitted() {
        // ClientDisconnectedException must be caught by the outer handler without
        // triggering the generic error-SSE-event path, verifying the class exists
        // and is distinguishable from RuntimeException and LlmException by type.
        final ClientDisconnectedException ex = new ClientDisconnectedException();
        assertNotNull(ex);
        // Must be a FessSystemException, like the other exceptions of Fess (also caught by the outer broad catch).
        assertTrue(ex instanceof FessSystemException, "ClientDisconnectedException must be a FessSystemException");
        // Must NOT be the same class as LlmException — they are distinct types.
        assertFalse(ex.getClass().getName().contains("LlmException"), "ClientDisconnectedException must not be an LlmException subtype");
        // The exception suppresses stack-trace fill-in to avoid overhead on hot disconnect paths.
        assertEquals(0, ex.getStackTrace().length, "ClientDisconnectedException must suppress stack-trace fill-in");
    }

    private static String contentTypeMimeOnly(final CapturingResponse res) {
        final String ct = res.contentType;
        if (ct == null) {
            return null;
        }
        final int sep = ct.indexOf(';');
        return (sep < 0 ? ct : ct.substring(0, sep)).trim();
    }

    /** Minimal HttpServletResponse stub — captures status, content type, headers and body. */
    private static class CapturingResponse implements HttpServletResponse {
        final StringWriter sw = new StringWriter();
        final PrintWriter writer = new PrintWriter(sw);
        final Map<String, String> headers = new HashMap<>();
        int status = 200;
        String contentType;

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
            return headers.containsKey(name);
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
            headers.put(name, Integer.toString(value));
        }

        @Override
        public void addIntHeader(final String name, final int value) {
            headers.put(name, Integer.toString(value));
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

    /**
     * Minimal HttpServletRequest stub. Supports a JSON body (via {@link #withJsonBody}) — the
     * remote address defaults to "127.0.0.1" since this handler does not key off the IP.
     */
    private static class StubRequest implements HttpServletRequest {
        private final String method;
        private final String uri;
        private final Map<String, Object> attrs = new HashMap<>();
        private byte[] body;
        private String contentType;

        StubRequest(final String method, final String uri) {
            this.method = method;
            this.uri = uri;
        }

        StubRequest withJsonBody(final String json) {
            this.body = json == null ? new byte[0] : json.getBytes(StandardCharsets.UTF_8);
            this.contentType = "application/json";
            return this;
        }

        @Override
        public String getMethod() {
            return method;
        }

        @Override
        public String getServletPath() {
            return uri;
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
            return body == null ? 0 : body.length;
        }

        @Override
        public long getContentLengthLong() {
            return body == null ? 0L : body.length;
        }

        @Override
        public String getContentType() {
            return contentType;
        }

        @Override
        public ServletInputStream getInputStream() {
            final ByteArrayInputStream bais = new ByteArrayInputStream(body == null ? new byte[0] : body);
            return new ServletInputStream() {
                private boolean eof = false;

                @Override
                public int read() throws IOException {
                    final int v = bais.read();
                    if (v < 0) {
                        eof = true;
                    }
                    return v;
                }

                @Override
                public byte[] readAllBytes() throws IOException {
                    final byte[] all = bais.readAllBytes();
                    eof = true;
                    return all;
                }

                @Override
                public byte[] readNBytes(final int len) throws IOException {
                    final byte[] out = bais.readNBytes(len);
                    if (bais.available() == 0) {
                        eof = true;
                    }
                    return out;
                }

                @Override
                public boolean isFinished() {
                    return eof;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(final ReadListener listener) {
                    // no-op
                }
            };
        }

        @Override
        public String getParameter(final String name) {
            return null;
        }

        @Override
        public Enumeration<String> getParameterNames() {
            return Collections.emptyEnumeration();
        }

        @Override
        public String[] getParameterValues(final String name) {
            return null;
        }

        @Override
        public Map<String, String[]> getParameterMap() {
            return Collections.emptyMap();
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
