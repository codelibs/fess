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
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ScheduledFuture;

import org.apache.logging.log4j.Level;
import org.codelibs.fess.entity.SearchRenderData;
import org.codelibs.fess.entity.SearchRequestParams;
import org.codelibs.fess.exception.ClientDisconnectedException;
import org.codelibs.fess.exception.SearchEngineUnavailableException;
import org.codelibs.fess.helper.LabelTypeHelper;
import org.codelibs.fess.llm.LlmChatRequest;
import org.codelibs.fess.llm.LlmClient;
import org.codelibs.fess.llm.LlmClientManager;
import org.codelibs.fess.llm.LlmConcurrencyLimitException;
import org.codelibs.fess.llm.LlmException;
import org.codelibs.fess.llm.LlmMessage;
import org.codelibs.fess.llm.LlmStreamCallback;
import org.codelibs.fess.llm.LlmUsageCollector;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.log.exentity.ChatLog;
import org.codelibs.fess.summary.SummaryPrompt;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import jakarta.servlet.ServletInputStream;
import jakarta.servlet.ReadListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Unit tests for {@link SearchSummaryHandler}: the wire contract of {@code POST /api/v2/search/summary}.
 * The LLM is a fake {@link LlmClient}; no network and no search engine are involved.
 */
public class SearchSummaryHandlerTest extends UnitFessTestCase {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private static final String PATH = "/api/v2/search/summary";

    private boolean summaryEnabled = true;

    private int maxDocs = 5;

    private int maxChars = 1500;

    private int breakerSeconds = 60;

    private int rateLimit = 0;

    /** What the search answers. */
    private List<Map<String, Object>> hits = new ArrayList<>();

    private String redirectUrl;

    private RuntimeException searchFailure;

    private final List<SearchSummaryHandler.SummaryParams> searches = new ArrayList<>();

    private Set<String> roles = Set.of("Rguest");

    private RuntimeException rolesFailure;

    private long now = 1_000_000L;

    /** What the fake LLM does for one call. */
    private LlmScript script = (request, callback) -> {
        callback.onChunk("Burnable waste is collected on Monday [1].", false);
        callback.onChunk("", true);
    };

    private final List<LlmChatRequest> llmCalls = new ArrayList<>();

    private final List<String> loggedStatuses = new ArrayList<>();

    private final List<Integer> loggedSourceCounts = new ArrayList<>();

    private final List<Object> loggedErrors = new ArrayList<>();

    private boolean llmAvailable = true;

    /** rag.chat.enabled: off by default, the summary must work without it. */
    private boolean ragChatEnabled;

    @FunctionalInterface
    private interface LlmScript {
        void run(LlmChatRequest request, LlmStreamCallback callback);
    }

    @Override
    protected void setUp(final org.junit.jupiter.api.TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isRagSummaryEnabled() {
                return summaryEnabled;
            }

            @Override
            public Integer getRagSummaryContextMaxDocumentsAsInteger() {
                return maxDocs;
            }

            @Override
            public Integer getRagSummaryContextMaxCharsAsInteger() {
                return maxChars;
            }

            @Override
            public Integer getRagSummaryCircuitBreakerSecondsAsInteger() {
                return breakerSeconds;
            }

            @Override
            public Integer getApiSummaryRateLimitPerUserPerMinuteAsInteger() {
                return rateLimit;
            }

            @Override
            public Integer getRagSummaryCacheMaxEntriesAsInteger() {
                return 100;
            }

            @Override
            public Integer getRagSummaryCacheTtlSecondsAsInteger() {
                return 3600;
            }

            @Override
            public Integer getRagSummaryMaxTokensAsInteger() {
                return 2048;
            }

            // The rest is read by the handler, the search parameters and the chat request helper.
            @Override
            public int getApiParamMaxLengthOrDefault() {
                return 1000;
            }

            @Override
            public int getApiParamMaxArraySizeOrDefault() {
                return 10;
            }

            @Override
            public String[] getQueryHighlightContentDescriptionFieldsAsArray() {
                return new String[] { "hl_content", "digest" };
            }

            @Override
            public Integer getPagingSearchPageSizeAsInteger() {
                return 20;
            }

            @Override
            public Integer getPagingSearchPageStartAsInteger() {
                return 0;
            }

            @Override
            public String getQueryHighlightType() {
                return "fvh";
            }

            @Override
            public Integer getQueryHighlightFragmentSizeAsInteger() {
                return 60;
            }

            @Override
            public Integer getQueryHighlightNumberOfFragmentsAsInteger() {
                return 2;
            }

            @Override
            public Integer getQueryHighlightFragmentOffsetAsInteger() {
                return 0;
            }
        });
    }

    // --- the handler under test ---

    private SearchSummaryHandler handler() {
        return new SearchSummaryHandler() {
            @Override
            protected SearchRenderData search(final SummaryParams params) {
                searches.add(params);
                if (searchFailure != null) {
                    throw searchFailure;
                }
                final SearchRenderData data = new SearchRenderData();
                data.setDocumentItems(new ArrayList<>(hits));
                data.setQueryId("qid-1");
                data.setRequestedTime(42L);
                data.setRedirectUrl(redirectUrl);
                return data;
            }

            @Override
            protected LlmClientManager getLlmClientManager() {
                return manager;
            }

            @Override
            protected Set<String> getRoles() {
                if (rolesFailure != null) {
                    throw rolesFailure;
                }
                return roles;
            }

            @Override
            protected String getVirtualHostKey() {
                return "";
            }

            @Override
            protected String getRateLimitKey(final HttpServletRequest req) {
                return "u:test";
            }

            @Override
            protected void setSseHeaders(final HttpServletResponse res) {
                res.setContentType("text/event-stream");
            }

            @Override
            protected ScheduledFuture<?> startKeepalivePinger(final PrintWriter writer, final Object writeLock) {
                return null;
            }

            @Override
            protected long currentTimeMillis() {
                return now;
            }

            @Override
            protected void recordChatLog(final String llmName, final long startTime, final int sourceCount, final String queryId,
                    final String status, final Throwable error, final long responseTime, final LlmUsageCollector usage) {
                loggedStatuses.add(status);
                loggedSourceCounts.add(sourceCount);
                loggedErrors.add(error);
            }
        };
    }

    /** A real manager over a fake client: availability and routing are the manager's, only the model is fake. */
    private final List<String> promptTypes = new ArrayList<>();

    private final LlmClientManager manager = newManager();

    private LlmClientManager newManager() {
        final LlmClientManager m = new LlmClientManager() {
            @Override
            protected String getLlmType() {
                return "fake";
            }

            @Override
            protected boolean isRagChatEnabled() {
                return ragChatEnabled;
            }

            @Override
            public void streamChatWithUsage(final LlmChatRequest request, final String promptType, final int maxTokensCap,
                    final LlmStreamCallback callback) {
                promptTypes.add(promptType);
                super.streamChatWithUsage(request, promptType, maxTokensCap, callback);
            }
        };
        m.register(newFakeClient());
        return m;
    }

    private LlmClient newFakeClient() {
        return (LlmClient) Proxy.newProxyInstance(LlmClient.class.getClassLoader(), new Class<?>[] { LlmClient.class },
                (proxy, method, args) -> {
                    switch (method.getName()) {
                    case "getName":
                        return "fake";
                    case "isAvailable":
                        return llmAvailable;
                    case "streamChat":
                        llmCalls.add((LlmChatRequest) args[0]);
                        script.run((LlmChatRequest) args[0], (LlmStreamCallback) args[1]);
                        return null;
                    case "hashCode":
                        return System.identityHashCode(proxy);
                    case "equals":
                        return proxy == args[0];
                    case "toString":
                        return "fakeLlmClient";
                    default:
                        throw new UnsupportedOperationException(method.getName());
                    }
                });
    }

    private static Map<String, Object> hit(final int n) {
        final Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("doc_id", "doc" + n);
        doc.put("title", "Title " + n);
        doc.put("url", "https://example.com/" + n);
        doc.put("url_link", "https://example.com/" + n);
        doc.put("hl_content", "<b>passage</b>  of\n page " + n);
        doc.put("digest", "digest " + n);
        return doc;
    }

    private void hits(final int count) {
        hits = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            hits.add(hit(i));
        }
    }

    private SearchSummaryHandler sharedHandler;

    /** Posts to one handler for the whole test: its cache and circuit breaker persist across requests. */
    private Resp post(final String json) throws IOException {
        if (sharedHandler == null) {
            sharedHandler = handler();
        }
        return post(sharedHandler, json);
    }

    private static Resp post(final SearchSummaryHandler handler, final String json) throws IOException {
        final Resp res = new Resp();
        handler.handle(request("POST", json), res.proxy());
        return res;
    }

    // --- gates ---

    @Test
    public void test_rejectsGet_with405() throws Exception {
        final Resp res = new Resp();
        handler().handle(request("GET", null), res.proxy());
        assertEquals(405, res.status);
        assertEquals("POST", res.headers.get("Allow"));
        assertTrue(res.body().contains("\"code\":\"method_not_allowed\""), res.body());
    }

    @Test
    public void test_disabled_isAnInvalidRequestEnvelope() throws Exception {
        summaryEnabled = false;
        final Resp res = post("{\"q\":\"waste\"}");
        assertEquals(400, res.status);
        assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
        assertTrue(res.body().contains("ai summary is not enabled"), res.body());
        assertTrue(searches.isEmpty(), "nothing is searched when the feature is off");
    }

    @Test
    public void test_noLlm_isAServiceUnavailableEnvelope() throws Exception {
        llmAvailable = false;
        final Resp res = post("{\"q\":\"waste\"}");
        assertEquals(503, res.status);
        assertTrue(res.body().contains("\"code\":\"service_unavailable\""), res.body());
        assertTrue(searches.isEmpty());
    }

    @Test
    public void test_missingQuery_isAnInvalidRequestEnvelope() throws Exception {
        for (final String body : new String[] { "{}", "{\"q\":\"  \"}", "{\"q\":5}" }) {
            final Resp res = post(body);
            assertEquals(400, res.status, body);
            assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
            assertTrue(res.body().contains("q is required"), res.body());
        }
        assertTrue(searches.isEmpty());
    }

    @Test
    public void test_tooLongQuery_isAnInvalidRequestEnvelope() throws Exception {
        final Resp res = post("{\"q\":\"" + "x".repeat(2000) + "\"}");
        assertEquals(400, res.status);
        assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
        assertTrue(searches.isEmpty());
    }

    @Test
    public void test_notJson_isRejectedBeforeAnySearch() throws Exception {
        final Resp res = new Resp();
        handler().handle(request("POST", "q=waste", "application/x-www-form-urlencoded"), res.proxy());
        assertEquals(415, res.status);
        assertTrue(searches.isEmpty());
    }

    @Test
    public void test_rateLimit_answers429WithItsOwnBucket() throws Exception {
        final LoginRateLimiter limiter = new LoginRateLimiter();
        ComponentUtil.register(limiter, "loginRateLimiter");
        ComponentUtil.register(limiter, LoginRateLimiter.class.getCanonicalName());
        rateLimit = 1;
        hits(1);
        // The chat bucket of the same key is full, which must not count against the summary.
        assertTrue(limiter.allow(LoginRateLimiter.Scope.CHAT, "u:test", 1, 60));
        assertEquals(200, post("{\"q\":\"waste\"}").status);
        final Resp limited = post("{\"q\":\"waste\"}");
        assertEquals(429, limited.status);
        assertEquals("60", limited.headers.get("Retry-After"));
        assertTrue(limited.body().contains("\"code\":\"rate_limited\""), limited.body());
        assertEquals(1, searches.size(), "a rate-limited request is not searched");
    }

    @Test
    public void test_searchEngineUnavailable_isAnEnvelopeNotAStream() throws Exception {
        searchFailure = new SearchEngineUnavailableException("down", null);
        final Resp res = post("{\"q\":\"waste\"}");
        assertEquals(503, res.status);
        assertFalse(res.body().contains("event:"), res.body());
        assertTrue(llmCalls.isEmpty());
    }

    // --- the search ---

    @Test
    public void test_searchParams_areTheSearchOfApiV2Search() throws Exception {
        hits(1);
        post("{\"q\":\" fee table \",\"fields\":{},\"extra_queries\":[],\"lang\":[\"ja\",\"en\"]}");
        assertEquals(1, searches.size());
        final SearchSummaryHandler.SummaryParams params = searches.get(0);
        assertEquals("fee table", params.query());
        assertEquals(List.of("ja", "en"), List.of(params.languages()));

        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final SearchRequestParams search = new SearchSummaryHandler.SummarySearchRequestParams(params, fessConfig);
        assertEquals("fee table", search.getQuery());
        assertEquals(SearchRequestParams.SearchRequestType.JSON, search.getType()); // the role filter of /api/v2/search
        assertTrue(search.getFilterQueries().isEmpty(), "the chat-only rag.chat.labels filter must not apply");
        assertEquals(fessConfig.getPagingSearchPageSizeAsInteger().intValue(), search.getPageSize());
        assertEquals(fessConfig.getPagingSearchPageStartAsInteger().intValue(), search.getStartPosition());
        assertEquals(0, search.getOffset());
        assertNull(search.getSort(), "default sort");
        assertNull(search.getFacetInfo());
        assertNull(search.getCollapseGroup());
        assertTrue(search.getConditions().isEmpty());
        assertEquals("", search.getHighlightInfo().getPreTags()[0]);
        assertEquals("", search.getHighlightInfo().getPostTags()[0]);
    }

    @Test
    public void test_langAsString() throws Exception {
        hits(1);
        post("{\"q\":\"x\",\"lang\":\"ja\"}");
        assertEquals(List.of("ja"), List.of(searches.get(0).languages()));
    }

    // --- the stream ---

    @Test
    public void test_resolveKeepaliveIntervalMs_readsTheSummarysOwnKey() {
        final FessConfig config = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getApiSummaryStreamKeepaliveIntervalMsAsInteger() {
                return 2000;
            }

            @Override
            public Integer getApiChatStreamKeepaliveIntervalMsAsInteger() {
                return 9000;
            }
        };
        assertTrue(new SearchSummaryHandler().resolveKeepaliveIntervalMs(config) == 2000L);
    }

    @Test
    public void test_stream_sendsSourcesThenChunksThenDone() throws Exception {
        hits(7);
        final Resp res = post("{\"q\":\"When is burnable waste collected?\"}");
        assertEquals(200, res.status);
        assertEquals("text/event-stream", res.contentType);
        final List<Event> events = res.events();
        checkEquals(List.of("sources", "chunk", "done"), names(events), res.body());

        // sources: the top maxDocs hits, ranked from 1, with plain text snippets
        final JsonNode sources = events.get(0).data.get("sources");
        assertEquals(5, sources.size());
        final JsonNode first = sources.get(0);
        assertEquals(1, first.get("rank").asInt());
        assertEquals("doc1", first.get("doc_id").asString());
        assertEquals("Title 1", first.get("title").asString());
        assertEquals("https://example.com/1", first.get("url").asString());
        assertEquals("https://example.com/1", first.get("url_link").asString());
        assertEquals("passage of page 1", first.get("snippet").asString());
        assertEquals("/go/?rt=42&docId=doc1&queryId=qid-1&order=0", first.get("go_url").asString());
        assertEquals("/go/?rt=42&docId=doc5&queryId=qid-1&order=4", sources.get(4).get("go_url").asString());

        assertEquals("Burnable waste is collected on Monday [1].", events.get(1).data.get("content").asString());
        assertEquals(Map.of("cached", false), toMap(events.get(2).data));
        assertEquals(1, llmCalls.size(), "one LLM call");
        // not the chat's "summary": the two features are tuned apart
        assertEquals(List.of("searchsummary"), promptTypes);
    }

    @Test
    public void test_prompt_isTheCoreOwnedPromptWithTheNumberedSourcesAndTheQuestion() throws Exception {
        hits(7);
        post("{\"q\":\"When is burnable waste collected?\"}");
        final LlmChatRequest request = llmCalls.get(0);
        assertTrue(request.isStream());
        assertEquals(2, request.getMessages().size());
        assertEquals(LlmMessage.ROLE_SYSTEM, request.getMessages().get(0).getRole());
        assertTrue(request.getMessages().get(0).getContent().contains("exactly NO_ANSWER"));
        final String user = request.getMessages().get(1).getContent();
        assertEquals(LlmMessage.ROLE_USER, request.getMessages().get(1).getRole());
        assertTrue(user.contains("[1] Title: Title 1\nURL: https://example.com/1\nContent: passage of page 1"), user);
        assertTrue(user.contains("[5] Title: Title 5"), user);
        assertFalse(user.contains("[6]"), "only the top rag.summary.context.max.documents hits: " + user);
        assertTrue(user.contains("When is burnable waste collected?\n--- QUESTION END ---"), user);
        assertTrue(user.endsWith(SummaryPrompt.REMINDER), "the reminder closes the message: " + user);
    }

    @Test
    public void test_prompt_cutsEachSourceToMaxChars_andFallsBackToTheDigest() throws Exception {
        maxChars = 8;
        hits(2);
        hits.get(0).put("hl_content", "abcdefghijklmnop");
        hits.get(1).remove("hl_content");
        post("{\"q\":\"x\"}");
        final String user = llmCalls.get(0).getMessages().get(1).getContent();
        assertTrue(user.contains("Content: abcdefgh\n"), user);
        assertTrue(user.contains("Content: digest 2\n") || user.contains("Content: digest 2"), user);
        assertFalse(user.contains("abcdefghi"), user);
    }

    @Test
    public void test_noAnswer_isNeverForwardedAsAChunk() throws Exception {
        hits(3);
        script = (request, callback) -> {
            callback.onChunk("NO_", false);
            callback.onChunk("ANSWER", false);
            callback.onChunk("", true);
        };
        final Resp res = post("{\"q\":\"weather tomorrow\"}");
        checkEquals(List.of("sources", "no_answer"), names(res.events()), res.body());
        assertFalse(res.body().contains("NO_ANSWER"), res.body());
        assertEquals("{}", res.events().get(1).dataText);
    }

    @Test
    public void test_noAnswer_isCached_andReplayedWithoutTheLlm() throws Exception {
        hits(3);
        script = (request, callback) -> callback.onChunk("NO_ANSWER", true);
        post("{\"q\":\"weather tomorrow\"}");
        final Resp again = post("{\"q\":\"weather   tomorrow\"}");
        checkEquals(List.of("sources", "no_answer"), names(again.events()), again.body());
        assertEquals(1, llmCalls.size(), "the second request is answered from the cache");
    }

    @Test
    public void test_cachedSummary_isReplayedAsSourcesChunkDone() throws Exception {
        hits(3);
        post("{\"q\":\"waste\"}");
        final Resp again = post("{\"q\":\"waste\"}");
        final List<Event> events = again.events();
        checkEquals(List.of("sources", "chunk", "done"), names(events), again.body());
        assertEquals("Burnable waste is collected on Monday [1].", events.get(1).data.get("content").asString());
        assertEquals(Map.of("cached", true), toMap(events.get(2).data));
        assertEquals(1, llmCalls.size());
    }

    @Test
    public void test_cache_doesNotCrossRoles() throws Exception {
        hits(3);
        final SearchSummaryHandler handler = handler();
        roles = Set.of("Rguest");
        post(handler, "{\"q\":\"salary\"}");
        roles = Set.of("Rguest", "Rstaff");
        final Resp staff = post(handler, "{\"q\":\"salary\"}");
        assertEquals(2, llmCalls.size(), "another role set must not be served the cached summary");
        assertEquals(Map.of("cached", false), toMap(staff.events().get(2).data));
        roles = Set.of("Rguest");
        final Resp guest = post(handler, "{\"q\":\"salary\"}");
        assertEquals(2, llmCalls.size(), "the original role set still hits its own entry");
        assertEquals(Map.of("cached", true), toMap(guest.events().get(2).data));
    }

    @Test
    public void test_cache_isSharedAcrossLabelFiltersWithTheSameHits() throws Exception {
        ComponentUtil.register(new LabelTypeHelper() {
            @Override
            public List<Map<String, String>> getLabelTypeItemList(
                    final org.codelibs.fess.entity.SearchRequestParams.SearchRequestType searchRequestType, final Locale requestLocale) {
                return List.of(Map.of("value", "a"), Map.of("value", "b"));
            }
        }, "labelTypeHelper");
        hits(3);
        post("{\"q\":\"waste\",\"fields\":{\"label\":[\"a\"]}}");
        final Resp again = post("{\"q\":\"waste\",\"fields\":{\"label\":[\"b\"]}}");
        assertEquals("a", searches.get(0).fields().get("label")[0]);
        assertEquals("b", searches.get(1).fields().get("label")[0]);
        assertEquals(1, llmCalls.size(), "the same hits are the same summary, whatever filter found them");
        assertEquals(Map.of("cached", true), toMap(again.events().get(2).data));
    }

    @Test
    public void test_cache_isKeyedByTheHits() throws Exception {
        hits(3);
        final SearchSummaryHandler handler = handler();
        post(handler, "{\"q\":\"waste\"}");
        hits.remove(0);
        post(handler, "{\"q\":\"waste\"}");
        assertEquals(2, llmCalls.size(), "other top hits make another summary");
    }

    @Test
    public void test_noHits_isNoAnswerWithoutTheLlm() throws Exception {
        hits = new ArrayList<>();
        final Resp res = post("{\"q\":\"zzz\"}");
        assertEquals(200, res.status);
        checkEquals(List.of("no_answer"), names(res.events()), res.body());
        assertTrue(llmCalls.isEmpty());
        assertTrue(loggedStatuses.isEmpty(), "no LLM call, nothing to log");
    }

    @Test
    public void test_redirect_isNoAnswerWithoutTheLlm() throws Exception {
        hits(3);
        redirectUrl = "https://duckduckgo.com/?q=x";
        final Resp res = post("{\"q\":\"!g x\"}");
        checkEquals(List.of("no_answer"), names(res.events()), res.body());
        assertTrue(llmCalls.isEmpty());
    }

    @Test
    public void test_emptyAnswer_isNoAnswer_andNotCached() throws Exception {
        hits(3);
        script = (request, callback) -> callback.onChunk("", true);
        assertEquals(List.of("sources", "no_answer"), names(post("{\"q\":\"x\"}").events()));
        post("{\"q\":\"x\"}");
        assertEquals(2, llmCalls.size(), "an empty answer is not cached");
    }

    // --- failures ---

    @Test
    public void test_llmError_isAnErrorEvent_andNotCached() throws Exception {
        hits(3);
        script = (request, callback) -> {
            throw new LlmException("broken answer", LlmException.ERROR_INVALID_RESPONSE);
        };
        final Resp res = post("{\"q\":\"x\"}");
        checkEquals(List.of("sources", "error"), names(res.events()), res.body());
        assertEquals("invalid_response", res.events().get(1).data.get("error_code").asString());
        post("{\"q\":\"x\"}");
        assertEquals(2, llmCalls.size(), "an error is neither cached nor does a broken answer open the circuit breaker");
    }

    @Test
    public void test_errorAfterSomeText_endsWithAnErrorEvent_andIsNotCached() throws Exception {
        hits(3);
        script = (request, callback) -> {
            callback.onChunk("Burnable waste is", false);
            throw new LlmException("reset", LlmException.ERROR_CONNECTION);
        };
        final Resp res = post("{\"q\":\"x\"}");
        checkEquals(List.of("sources", "chunk", "error"), names(res.events()), res.body());
        assertEquals("connection_error", res.events().get(2).data.get("error_code").asString());
        script = (request, callback) -> callback.onChunk("ok [1]", true);
        assertEquals(List.of("sources", "chunk", "done"), names(post("{\"q\":\"x\"}").events()));
    }

    @Test
    public void test_unexpectedFailure_isAnUnknownErrorEvent() throws Exception {
        hits(3);
        script = (request, callback) -> {
            throw new IllegalStateException("boom");
        };
        final Resp res = post("{\"q\":\"x\"}");
        checkEquals(List.of("sources", "error"), names(res.events()), res.body());
        assertEquals("unknown", res.events().get(1).data.get("error_code").asString());
    }

    @Test
    public void test_circuitBreaker_skipsTheLlmAfterRateLimit_untilItCloses() throws Exception {
        hits(3);
        final SearchSummaryHandler handler = handler();
        script = (request, callback) -> {
            throw new LlmException("429", LlmException.ERROR_RATE_LIMIT);
        };
        final Resp first = post(handler, "{\"q\":\"a\"}");
        assertEquals("rate_limit", first.events().get(1).data.get("error_code").asString());
        assertEquals(1, llmCalls.size());

        // Open: another question is answered with the same error at once, without the LLM.
        now += 59_000L;
        final Resp skipped = post(handler, "{\"q\":\"b\"}");
        checkEquals(List.of("sources", "error"), names(skipped.events()), skipped.body());
        assertEquals("rate_limit", skipped.events().get(1).data.get("error_code").asString());
        assertEquals(1, llmCalls.size(), "the LLM is skipped while the breaker is open");

        // Closed after rag.summary.circuit.breaker.seconds.
        now += 1_000L;
        script = (request, callback) -> callback.onChunk("fine [1]", true);
        assertEquals(List.of("sources", "chunk", "done"), names(post(handler, "{\"q\":\"b\"}").events()));
        assertEquals(2, llmCalls.size());
    }

    @Test
    public void test_circuitBreaker_opensForFailuresTheNextRequestWouldMeet() throws Exception {
        for (final String code : new String[] { LlmException.ERROR_SERVICE_UNAVAILABLE, LlmException.ERROR_AUTH,
                LlmException.ERROR_CONNECTION, LlmException.ERROR_TIMEOUT, LlmException.ERROR_MODEL_NOT_FOUND }) {
            llmCalls.clear();
            hits(3);
            final SearchSummaryHandler handler = handler();
            script = (request, callback) -> {
                throw new LlmException("x", code);
            };
            post(handler, "{\"q\":\"a\"}");
            final Resp skipped = post(handler, "{\"q\":\"b\"}");
            assertEquals(1, llmCalls.size(), code);
            assertEquals(code, skipped.events().get(1).data.get("error_code").asString());
        }
    }

    @Test
    public void test_circuitBreaker_staysClosedForFailuresOfOneRequest() throws Exception {
        for (final String code : new String[] { LlmException.ERROR_CONTEXT_LENGTH_EXCEEDED, LlmException.ERROR_INVALID_RESPONSE,
                LlmException.ERROR_UNKNOWN }) {
            llmCalls.clear();
            hits(3);
            final SearchSummaryHandler handler = handler();
            script = (request, callback) -> {
                throw new LlmException("x", code);
            };
            post(handler, "{\"q\":\"a\"}");
            post(handler, "{\"q\":\"b\"}");
            assertEquals(2, llmCalls.size(), code);
        }
    }

    @Test
    public void test_circuitBreaker_staysClosedWhenTheConnectionBreaksMidAnswer() throws Exception {
        hits(3);
        final SearchSummaryHandler handler = handler();
        script = (request, callback) -> {
            callback.onChunk("Burnable waste is", false);
            throw new LlmException("reset", LlmException.ERROR_CONNECTION);
        };
        post(handler, "{\"q\":\"a\"}");
        post(handler, "{\"q\":\"b\"}");
        assertEquals(2, llmCalls.size());
    }

    @Test
    public void test_circuitBreaker_doesNotBlockCachedSummaries() throws Exception {
        hits(3);
        final SearchSummaryHandler handler = handler();
        post(handler, "{\"q\":\"cached\"}");
        script = (request, callback) -> {
            throw new LlmException("429", LlmException.ERROR_RATE_LIMIT);
        };
        post(handler, "{\"q\":\"other\"}");
        final Resp cached = post(handler, "{\"q\":\"cached\"}");
        checkEquals(List.of("sources", "chunk", "done"), names(cached.events()), cached.body());
    }

    @Test
    public void test_circuitBreaker_staysClosedWhenTheLocalWaitForAPermitTimesOut() throws Exception {
        hits(3);
        final SearchSummaryHandler handler = handler();
        script = (request, callback) -> {
            throw new LlmConcurrencyLimitException();
        };
        final Resp first = post(handler, "{\"q\":\"a\"}");
        checkEquals(List.of("sources", "error"), names(first.events()), first.body());
        assertEquals("rate_limit", first.events().get(1).data.get("error_code").asString());
        assertEquals(1, llmCalls.size());

        // The LLM itself did not refuse anything: the next question is still sent to it.
        script = (request, callback) -> callback.onChunk("fine [1]", true);
        assertEquals(List.of("sources", "chunk", "done"), names(post(handler, "{\"q\":\"b\"}").events()));
        assertEquals(2, llmCalls.size());
    }

    @Test
    public void test_circuitBreaker_canBeSwitchedOff() throws Exception {
        breakerSeconds = 0;
        hits(3);
        final SearchSummaryHandler handler = handler();
        script = (request, callback) -> {
            throw new LlmException("429", LlmException.ERROR_RATE_LIMIT);
        };
        post(handler, "{\"q\":\"a\"}");
        post(handler, "{\"q\":\"b\"}");
        assertEquals(2, llmCalls.size());
    }

    // --- independence from the chat ---

    @Test
    public void test_summaryStreams_whenTheChatIsDisabled() throws Exception {
        hits(3);
        ragChatEnabled = false;
        assertFalse(manager.available(), "the chat is off for this manager");
        final Resp res = post("{\"q\":\"x\"}");
        assertEquals(200, res.status);
        checkEquals(List.of("sources", "chunk", "done"), names(res.events()), res.body());
        assertEquals(1, llmCalls.size());
    }

    @Test
    public void test_summaryStreams_whenTheChatIsEnabledToo() throws Exception {
        hits(3);
        ragChatEnabled = true;
        checkEquals(List.of("sources", "chunk", "done"), names(post("{\"q\":\"x\"}").events()), "chat on, summary on");
    }

    @Test
    public void test_chatEnabledButSummaryDisabled_isRefused() throws Exception {
        hits(3);
        ragChatEnabled = true;
        summaryEnabled = false;
        final Resp res = post("{\"q\":\"x\"}");
        assertEquals(400, res.status);
        assertTrue(llmCalls.isEmpty());
    }

    // --- terminal event ---

    @Test
    public void test_failureAfterTheHeaders_stillEndsWithAnErrorEvent() throws Exception {
        hits(3);
        rolesFailure = new IllegalStateException("roles are gone");
        final Resp res = post("{\"q\":\"x\"}");
        final List<Event> events = res.events();
        checkEquals(List.of("sources", "error"), names(events), res.body());
        assertEquals(Map.of("error_code", "unknown"), toMap(events.get(1).data));
        assertTrue(llmCalls.isEmpty());
    }

    @Test
    public void test_sentinelInMarkup_isNoAnswer() throws Exception {
        hits(3);
        for (final String wrapped : new String[] { "`NO_ANSWER`", "**NO_ANSWER**", "\"NO_ANSWER\"", " 'NO_ANSWER'.", "> NO_ANSWER" }) {
            script = (request, callback) -> {
                callback.onChunk(wrapped.substring(0, 3), false);
                callback.onChunk(wrapped.substring(3), false);
                callback.onChunk("", true);
            };
            final Resp res = post(handler(), "{\"q\":\"" + wrapped.hashCode() + "\"}");
            checkEquals(List.of("sources", "no_answer"), names(res.events()), wrapped + " -> " + res.body());
        }
    }

    @Test
    public void test_sentinelAfterSomeText_isNoAnswerAndNotCached() throws Exception {
        hits(3);
        script = (request, callback) -> {
            callback.onChunk("I could not find it. NO_ANSWER", false);
            callback.onChunk("", true);
        };
        final Resp first = post("{\"q\":\"x\"}");
        final List<Event> events = first.events();
        assertEquals("no_answer", events.get(events.size() - 1).name);
        post("{\"q\":\"x\"}");
        assertEquals(2, llmCalls.size());
    }

    // --- usage log ---

    @Test
    public void test_usageLog_recordsEachLlmCall() throws Exception {
        hits(4);
        post("{\"q\":\"x\"}");
        script = (request, callback) -> {
            throw new LlmException("429", LlmException.ERROR_RATE_LIMIT);
        };
        post("{\"q\":\"y\"}");
        assertEquals(List.of(ChatLog.STATUS_SUCCESS, ChatLog.STATUS_ERROR), loggedStatuses);
        assertEquals(List.of(4, 4), loggedSourceCounts);
        assertNull(loggedErrors.get(0));
        assertTrue(loggedErrors.get(1) instanceof LlmException);
    }

    @Test
    public void test_clientDisconnect_stopsTheLlm_andIsLoggedAsCancelled() throws Exception {
        hits(3);
        final List<String> delivered = new ArrayList<>();
        final List<RuntimeException> thrown = new ArrayList<>();
        script = (request, callback) -> {
            callback.onChunk("first ", false);
            delivered.add("first");
            try {
                callback.onChunk("second", false); // the writer reports an error by now
            } catch (final RuntimeException e) {
                thrown.add(e);
                throw e;
            }
            delivered.add("second");
        };
        final Resp res = new Resp() {
            @Override
            PrintWriter writer() {
                // A writer that fails after the first events, as a closed socket does.
                return new PrintWriter(new StringWriter() {
                    private int writes;

                    @Override
                    public void write(final String s) {
                        if (++writes > 6) {
                            throw new RuntimeException("closed");
                        }
                        super.write(s);
                    }
                }) {
                    @Override
                    public boolean checkError() {
                        return delivered.size() >= 1;
                    }
                };
            }
        };
        final LogCapturingAppender managerLog = LogCapturingAppender.attach(LlmClientManager.class);
        try {
            handler().handle(request("POST", "{\"q\":\"x\"}"), res.proxy());
            assertEquals(List.of(), managerLog.eventsOnThisThreadAt(Level.WARN));
        } finally {
            managerLog.detach();
        }
        checkEquals(List.of("first"), delivered, "generation stops once the client is gone");
        assertEquals(List.of(ChatLog.STATUS_CANCELLED), loggedStatuses);
        assertEquals(1, thrown.size());
        assertTrue(thrown.get(0) instanceof ClientDisconnectedException);
    }

    // --- helpers ---

    /** assertEquals with a trailing message, which the unit base class only has for strings. */
    private static void checkEquals(final Object expected, final Object actual, final String message) {
        org.junit.jupiter.api.Assertions.assertEquals(expected, actual, message);
    }

    private static List<String> names(final List<Event> events) {
        return events.stream().map(e -> e.name).toList();
    }

    private static Map<String, Object> toMap(final JsonNode node) {
        final Map<String, Object> map = new HashMap<>();
        node.properties()
                .forEach(e -> map.put(e.getKey(), e.getValue().isBoolean() ? (Object) e.getValue().asBoolean() : e.getValue().asString()));
        return map;
    }

    private static final class Event {
        final String name;
        final String dataText;
        final JsonNode data;

        Event(final String name, final String dataText) throws IOException {
            this.name = name;
            this.dataText = dataText;
            this.data = MAPPER.readTree(dataText);
        }
    }

    private static HttpServletRequest request(final String method, final String json) {
        return request(method, json, "application/json");
    }

    private static HttpServletRequest request(final String method, final String body, final String contentType) {
        final Map<String, Object> attrs = new HashMap<>();
        final byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        final ByteArrayInputStream in = new ByteArrayInputStream(bytes);
        final ServletInputStream stream = new ServletInputStream() {
            @Override
            public int read() {
                return in.read();
            }

            @Override
            public int read(final byte[] b, final int off, final int len) {
                return in.read(b, off, len);
            }

            @Override
            public boolean isFinished() {
                return in.available() == 0;
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setReadListener(final ReadListener listener) {
            }
        };
        final InvocationHandler h = (proxy, m, args) -> {
            switch (m.getName()) {
            case "getMethod":
                return method;
            case "getContentType":
                return body == null ? null : contentType;
            case "getInputStream":
                return stream;
            case "getContextPath":
                return "";
            case "getServletPath", "getRequestURI":
                return PATH;
            case "setAttribute":
                attrs.put((String) args[0], args[1]);
                return null;
            case "getAttribute":
                return attrs.get(args[0]);
            case "getParameterNames":
                return java.util.Collections.emptyEnumeration();
            case "getParameterMap":
                return Map.of();
            case "getLocale":
                return java.util.Locale.ROOT;
            case "hashCode":
                return System.identityHashCode(proxy);
            case "equals":
                return proxy == args[0];
            default:
                return defaultValue(m.getReturnType());
            }
        };
        return (HttpServletRequest) Proxy.newProxyInstance(HttpServletRequest.class.getClassLoader(),
                new Class<?>[] { HttpServletRequest.class }, h);
    }

    private static Object defaultValue(final Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        return null;
    }

    /** The response of one request: status, headers, content type and the written body. */
    private static class Resp {
        int status = 200;
        String contentType;
        final Map<String, String> headers = new HashMap<>();
        private final StringWriter sw = new StringWriter();
        private PrintWriter writer;

        PrintWriter writer() {
            return new PrintWriter(sw);
        }

        HttpServletResponse proxy() {
            final InvocationHandler h = (proxy, m, args) -> {
                switch (m.getName()) {
                case "setStatus":
                    status = (Integer) args[0];
                    return null;
                case "setContentType":
                    contentType = ((String) args[0]).split(";")[0].trim();
                    return null;
                case "setHeader", "addHeader":
                    headers.put((String) args[0], (String) args[1]);
                    return null;
                case "getHeader":
                    return headers.get(args[0]);
                case "getWriter":
                    if (writer == null) {
                        writer = writer();
                    }
                    return writer;
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                default:
                    return defaultValue(m.getReturnType());
                }
            };
            return (HttpServletResponse) Proxy.newProxyInstance(HttpServletResponse.class.getClassLoader(),
                    new Class<?>[] { HttpServletResponse.class }, h);
        }

        String body() {
            if (writer != null) {
                writer.flush();
            }
            return sw.toString();
        }

        List<Event> events() throws IOException {
            final List<Event> events = new ArrayList<>();
            for (final String block : body().split("\n\n")) {
                if (block.isBlank() || block.startsWith(":")) {
                    continue;
                }
                final String[] lines = block.split("\n", 2);
                org.junit.jupiter.api.Assertions.assertTrue(lines[0].startsWith("event: ") && lines[1].startsWith("data: "),
                        "not an SSE event: " + block);
                events.add(new Event(lines[0].substring("event: ".length()), lines[1].substring("data: ".length())));
            }
            return events;
        }
    }
}
