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
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ScheduledFuture;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.api.v2.V2EnvelopeWriter;
import org.codelibs.fess.api.v2.V2ErrorCode;
import org.codelibs.fess.entity.ChatMessage.ChatSource;
import org.codelibs.fess.entity.FacetInfo;
import org.codelibs.fess.entity.GeoInfo;
import org.codelibs.fess.entity.HighlightInfo;
import org.codelibs.fess.entity.SearchRenderData;
import org.codelibs.fess.entity.SearchRequestParams;
import org.codelibs.fess.exception.ClientDisconnectedException;
import org.codelibs.fess.exception.InvalidQueryException;
import org.codelibs.fess.exception.ResultOffsetExceededException;
import org.codelibs.fess.exception.SearchEngineUnavailableException;
import org.codelibs.fess.helper.ChatApiHelper;
import org.codelibs.fess.llm.LlmChatRequest;
import org.codelibs.fess.llm.LlmClientManager;
import org.codelibs.fess.llm.LlmConcurrencyLimitException;
import org.codelibs.fess.llm.LlmException;
import org.codelibs.fess.llm.LlmStreamCallback;
import org.codelibs.fess.llm.LlmUsageCollector;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.log.exentity.ChatLog;
import org.codelibs.fess.summary.NoAnswerFilter;
import org.codelibs.fess.summary.SummaryCache;
import org.codelibs.fess.summary.SummaryPrompt;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.DocumentUtil;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.core.message.UserMessages;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Handles {@code POST /api/v2/search/summary} — the AI summary shown above the search results,
 * streamed as Server-Sent Events.
 *
 * <p>The handler runs the same search as {@code /api/v2/search} for the request (the role filter
 * included, no LLM query rewriting), numbers the top hits as sources and asks the LLM once, with a
 * core-owned prompt ({@link SummaryPrompt}), to answer from them. The endpoint is stateless: it
 * creates no chat session.</p>
 *
 * <p>Request body (JSON, at most 32 KB): {@code q} (required), {@code fields} ({@code {"label": str|[..]}},
 * allowlisted like the chat), {@code extra_queries} (allowlisted like the chat) and {@code lang}
 * (string or array).</p>
 *
 * <p>SSE events (snake_case JSON, {@code : keepalive} comments while waiting):</p>
 * <ul>
 *   <li>{@code event: sources} — {@code {sources: [{rank, doc_id, title, url, url_link, go_url, snippet}]}},
 *       sent first; {@code snippet} is plain text, not HTML</li>
 *   <li>{@code event: chunk} — {@code {content}}; the {@code NO_ANSWER} sentinel is never sent as a chunk</li>
 *   <li>{@code event: done} — {@code {cached}}, terminal: the summary is complete</li>
 *   <li>{@code event: no_answer} — {@code {}}, terminal: there is nothing to show; hide the card</li>
 *   <li>{@code event: error} — {@code {error_code}}, terminal: hide the card</li>
 * </ul>
 *
 * <p>Failures before the stream starts (method, feature gate, body, rate limit, search) are answered
 * with the v2 JSON envelope and the matching HTTP status. Once the first SSE header is written, every
 * outcome is one of the three terminal events.</p>
 */
public class SearchSummaryHandler {

    private static final Logger logger = LogManager.getLogger(SearchSummaryHandler.class);

    /** Max raw body bytes the handler will read. */
    private static final int MAX_BODY_BYTES = 32 * 1024;

    /** The prompt type of the AI summary. It is not the chat's {@code summary}, so the two are tuned apart. */
    private static final String PROMPT_TYPE = "searchsummary";

    /** Number of characters of the plain-text snippet of a source. */
    private static final int SNIPPET_MAX_CHARS = 200;

    private static final Pattern HTML_TAG_PATTERN = Pattern.compile("<[^>]+>");

    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private volatile SummaryCache cache;

    /** Epoch millis until which the LLM is skipped; 0 when the circuit breaker is closed. */
    private volatile long circuitOpenUntil;

    /** The error code the LLM answered with when the circuit breaker opened. */
    private volatile String circuitErrorCode = LlmException.ERROR_SERVICE_UNAVAILABLE;

    /**
     * Default constructor used by the DI container. The handler keeps no per-request state; it holds
     * the cache and the circuit breaker, which are shared by every request.
     */
    public SearchSummaryHandler() {
        // no-op
    }

    /**
     * Processes one {@code POST /api/v2/search/summary} request.
     *
     * @param req the incoming HTTP request
     * @param res the HTTP response to write to
     * @throws IOException if writing the envelope or reading the body fails
     */
    public void handle(final HttpServletRequest req, final HttpServletResponse res) throws IOException {
        if (!"POST".equalsIgnoreCase(req.getMethod())) {
            res.setHeader("Allow", "POST");
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.METHOD_NOT_ALLOWED, "method not allowed");
            return;
        }
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        if (!fessConfig.isRagSummaryEnabled()) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.INVALID_REQUEST, "ai summary is not enabled");
            return;
        }
        if (!isLlmAvailable()) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.SERVICE_UNAVAILABLE, "ai summary is not available");
            return;
        }

        final Map<String, Object> raw;
        try {
            raw = ComponentUtil.getV2JsonBody().read(req, MAX_BODY_BYTES);
        } catch (final V2JsonBody.PayloadTooLargeException e) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.PAYLOAD_TOO_LARGE, e.getMessage());
            return;
        } catch (final V2JsonBody.UnsupportedMediaTypeException e) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.UNSUPPORTED_MEDIA_TYPE, e.getMessage());
            return;
        } catch (final V2JsonBody.MalformedJsonException e) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.INVALID_REQUEST, e.getMessage());
            return;
        }

        final SummaryParams params;
        try {
            params = parseParams(raw, fessConfig);
        } catch (final InvalidRequestParameterException e) {
            ComponentUtil.getV2EnvelopeWriter().writeInvalidRequest(res, e, V2EnvelopeWriter.messageLocale(req));
            return;
        } catch (final ChatRequestBody.InvalidRequestException e) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.INVALID_REQUEST, e.getMessage());
            return;
        }

        final int limit = fessConfig.getApiSummaryRateLimitPerUserPerMinuteAsInteger();
        if (limit > 0) {
            final LoginRateLimiter limiter;
            try {
                limiter = ComponentUtil.getLoginRateLimiter();
            } catch (final RuntimeException e) {
                ComponentUtil.getV2EnvelopeWriter().writeInternalError(res, e, logger, "/api/v2/search/summary");
                return;
            }
            if (!limiter.allow(LoginRateLimiter.Scope.SUMMARY, getRateLimitKey(req), limit, 60)) {
                res.setHeader("Retry-After", "60");
                ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.RATE_LIMITED, "too many summary requests");
                return;
            }
        }

        // The search runs before the stream starts, so that a refused query is answered like /api/v2/search does.
        final String llmName = fessConfig.getSystemProperty("rag.llm.name", "ollama");
        // Like the chat, the search is logged under the LLM name instead of json. That keeps it out of the search
        // history of the user (which lists json searches), but it is still a search-log entry of its own: the page
        // that shows the summary writes two, and the analytics count both unless they are filtered by access type.
        req.setAttribute(Constants.SEARCH_LOG_ACCESS_TYPE, llmName);
        final SearchRenderData data;
        try {
            data = search(params);
        } catch (final InvalidRequestParameterException e) {
            ComponentUtil.getV2EnvelopeWriter().writeInvalidRequest(res, e, V2EnvelopeWriter.messageLocale(req));
            return;
        } catch (final InvalidQueryException e) {
            ComponentUtil.getV2EnvelopeWriter()
                    .writeUserMessageError(res, V2ErrorCode.INVALID_REQUEST, V2EnvelopeWriter.messageLocale(req), e.getMessageCode());
            return;
        } catch (final ResultOffsetExceededException e) {
            ComponentUtil.getV2EnvelopeWriter()
                    .writeUserMessageError(res, V2ErrorCode.INVALID_REQUEST, V2EnvelopeWriter.messageLocale(req),
                            messages -> messages.addErrorsResultSizeExceeded(UserMessages.GLOBAL_PROPERTY_KEY));
            return;
        } catch (final SearchEngineUnavailableException e) {
            ComponentUtil.getV2EnvelopeWriter().writeSearchEngineUnavailable(res);
            return;
        } catch (final RuntimeException e) {
            ComponentUtil.getV2EnvelopeWriter().writeInternalError(res, e, logger, "/api/v2/search/summary");
            return;
        }

        final List<Map<String, Object>> docs = data.getRedirectUrl() != null || data.getDocumentItems() == null ? List.of()
                : data.getDocumentItems().stream().limit(Math.max(1, fessConfig.getRagSummaryContextMaxDocumentsAsInteger())).toList();
        final int maxChars = Math.max(1, fessConfig.getRagSummaryContextMaxCharsAsInteger());
        final List<ChatSource> sources = new ArrayList<>(docs.size());
        final List<SummaryPrompt.Source> promptSources = new ArrayList<>(docs.size());
        for (int i = 0; i < docs.size(); i++) {
            final Map<String, Object> doc = docs.get(i);
            final String text = toPlainText(doc, maxChars);
            final ChatSource source = new ChatSource(i + 1, doc);
            if (StringUtil.isBlank(source.getUrlLink())) {
                source.setUrlLink(ComponentUtil.getViewHelper().getUrlLink(doc));
            }
            source.setSnippet(cut(text, SNIPPET_MAX_CHARS));
            source.setGoUrl(buildGoUrl(req.getContextPath(), source.getDocId(), data.getQueryId(), data.getRequestedTime(), i));
            sources.add(source);
            promptSources.add(new SummaryPrompt.Source(source.getTitle(), source.getUrl(), text));
        }

        // --- All gates passed: from here on every outcome is an SSE event. ---
        setSseHeaders(res);
        final SseStream stream = new SseStream(res.getWriter());
        final ScheduledFuture<?> pinger = startKeepalivePinger(stream.writer, stream.lock);
        try {
            answer(stream, params, sources, promptSources, llmName, data.getQueryId());
        } catch (final RuntimeException e) {
            // The response is committed: whatever failed, the client still gets the terminal event it waits for.
            logger.warn("[RAG] /api/v2/search/summary failed. error={}", e.getMessage(), e);
            if (!stream.terminated) {
                stream.send("error", Map.of("error_code", LlmException.ERROR_UNKNOWN));
            }
        } finally {
            if (pinger != null) {
                pinger.cancel(false);
            }
        }
    }

    private void answer(final SseStream stream, final SummaryParams params, final List<ChatSource> sources,
            final List<SummaryPrompt.Source> promptSources, final String llmName, final String queryId) {
        if (sources.isEmpty()) {
            stream.send("no_answer", Map.of());
            return;
        }
        stream.send("sources", Map.of("sources", ComponentUtil.getChatApiHelper().toSourceMaps(sources)));
        final SummaryCache.Key key = SummaryCache.key(params.query, params.extraQueries, params.languages, getVirtualHostKey(), getRoles(),
                sources.stream().map(ChatSource::getDocId).toList());
        final String cached = getCache().get(key);
        if (cached != null) {
            if (SummaryPrompt.NO_ANSWER.equals(cached)) {
                stream.send("no_answer", Map.of());
            } else {
                stream.send("chunk", Map.of("content", cached));
                stream.send("done", Map.of("cached", true));
            }
            return;
        }
        if (isCircuitOpen()) {
            stream.send("error", Map.of("error_code", circuitErrorCode));
            return;
        }
        final LlmChatRequest request = new LlmChatRequest().addSystemMessage(SummaryPrompt.SYSTEM_PROMPT)
                .addUserMessage(SummaryPrompt.buildUserMessage(params.query, promptSources))
                .setStream(true);
        final NoAnswerFilter filter = new NoAnswerFilter();
        final StringBuilder answer = new StringBuilder();
        final boolean[] disconnected = { false };
        final boolean[] answered = { false };
        final LlmStreamCallback callback = (chunk, done) -> {
            if (StringUtil.isNotEmpty(chunk)) {
                answered[0] = true;
            }
            // PrintWriter#checkError flips once the client closed the connection: stop generating tokens for nobody.
            if (stream.writer.checkError()) {
                disconnected[0] = true;
                throw new ClientDisconnectedException();
            }
            sendAnswerText(stream, answer, filter.push(chunk));
        };
        final long startTime = System.currentTimeMillis();
        String status = ChatLog.STATUS_ERROR;
        Throwable failure = null;
        final LlmUsageCollector usage = LlmUsageCollector.start();
        try {
            try {
                streamChat(request, callback);
            } catch (final RuntimeException e) {
                if (disconnected[0]) {
                    status = ChatLog.STATUS_CANCELLED;
                    logger.debug("[RAG] /api/v2/search/summary aborted: client disconnected mid-stream");
                    return;
                }
                failure = e;
                final String code =
                        e instanceof final LlmException le ? Objects.requireNonNullElse(le.getErrorCode(), LlmException.ERROR_UNKNOWN)
                                : LlmException.ERROR_UNKNOWN;
                logger.warn("[RAG] /api/v2/search/summary LLM error. errorCode={}", code);
                // A wait for a free permit of this server that timed out says nothing about the state of the LLM.
                if (!(e instanceof LlmConcurrencyLimitException) && opensCircuit(code, answered[0])) {
                    openCircuit(code);
                }
                stream.send("error", Map.of("error_code", code));
                return;
            }
            status = ChatLog.STATUS_SUCCESS;
            sendAnswerText(stream, answer, filter.finish());
            final String text = answer.toString();
            if (filter.isNoAnswer()) {
                getCache().put(key, SummaryPrompt.NO_ANSWER);
                stream.send("no_answer", Map.of());
            } else if (text.isBlank() || text.contains(SummaryPrompt.NO_ANSWER)) {
                // Nothing to show, or the sentinel came after some text: either way the card is not shown, and not cached.
                stream.send("no_answer", Map.of());
            } else {
                getCache().put(key, text);
                stream.send("done", Map.of("cached", false));
            }
        } finally {
            usage.close();
            recordChatLog(llmName, startTime, sources.size(), queryId, status, failure, System.currentTimeMillis() - startTime, usage);
        }
    }

    private void sendAnswerText(final SseStream stream, final StringBuilder answer, final String text) {
        if (!text.isEmpty()) {
            answer.append(text);
            stream.send("chunk", Map.of("content", text));
        }
    }

    private boolean isCircuitOpen() {
        return circuitOpenUntil > currentTimeMillis();
    }

    /**
     * Returns whether a failure is one that the next request would meet as well, so that the LLM is left alone for a
     * while: it is rate limited or unavailable, refuses the credentials, does not have the model, or did not take or
     * answer the request at all (refused or timed out connection). A connection that broke or timed out after text arrived is not:
     * the LLM was answering.
     *
     * @param code the error code of the LLM
     * @param answered whether any text of this answer arrived
     * @return whether the circuit breaker opens
     */
    private static boolean opensCircuit(final String code, final boolean answered) {
        return switch (code) {
        case LlmException.ERROR_RATE_LIMIT, LlmException.ERROR_SERVICE_UNAVAILABLE, LlmException.ERROR_AUTH, LlmException.ERROR_MODEL_NOT_FOUND -> true;
        case LlmException.ERROR_CONNECTION, LlmException.ERROR_TIMEOUT -> !answered;
        default -> false;
        };
    }

    private void openCircuit(final String errorCode) {
        final int seconds = ComponentUtil.getFessConfig().getRagSummaryCircuitBreakerSecondsAsInteger();
        if (seconds > 0) {
            circuitErrorCode = errorCode;
            circuitOpenUntil = currentTimeMillis() + seconds * 1000L;
        }
    }

    /**
     * Parses and validates the request body.
     *
     * @param raw the parsed JSON body
     * @param fessConfig the active configuration
     * @return the parameters of the search
     * @throws IOException if the body is not valid
     */
    protected SummaryParams parseParams(final Map<String, Object> raw, final FessConfig fessConfig) throws IOException {
        final Object q = raw.get("q");
        final String query = q instanceof final String s ? s.trim() : null;
        if (StringUtil.isBlank(query)) {
            throw new ChatRequestBody.InvalidRequestException("q is required");
        }
        final int maxLen = fessConfig.getApiParamMaxLengthOrDefault();
        final int maxItems = fessConfig.getApiParamMaxArraySizeOrDefault();
        V2ParamValidator.checkMaxLength(query, maxLen, "q");
        final Map<String, List<String>> warnings = new HashMap<>();
        final ChatApiHelper helper = ComponentUtil.getChatApiHelper();
        final Map<String, String[]> fields = helper.parseFieldFilters(raw, warnings);
        final String[] extraQueries = helper.parseExtraQueries(raw, warnings);
        final String[] languages = toStringArray(raw.get("lang"));
        V2ParamValidator.checkArray(languages, maxItems, maxLen, "lang");
        return new SummaryParams(query, fields, extraQueries, languages);
    }

    private static String[] toStringArray(final Object value) {
        if (value instanceof final String s) {
            return StringUtil.isBlank(s) ? new String[0] : new String[] { s.trim() };
        }
        if (value instanceof final Collection<?> c) {
            return c.stream()
                    .filter(v -> v instanceof String s && StringUtil.isNotBlank(s))
                    .map(v -> ((String) v).trim())
                    .toArray(String[]::new);
        }
        return new String[0];
    }

    /**
     * The validated parameters of a summary request.
     *
     * @param query the question, which is also the search query
     * @param fields the label filter
     * @param extraQueries the extra queries
     * @param languages the languages the search is limited to
     */
    protected record SummaryParams(String query, Map<String, String[]> fields, String[] extraQueries, String[] languages) {
    }

    /**
     * Runs the search of {@code /api/v2/search} for the parameters. Exposed as a seam so unit tests
     * need no search engine.
     *
     * @param params the parameters of the summary request
     * @return the search result
     */
    protected SearchRenderData search(final SummaryParams params) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final SummarySearchRequestParams searchParams = new SummarySearchRequestParams(params, fessConfig);
        searchParams.enableRedirect();
        final SearchRenderData data = new SearchRenderData();
        ComponentUtil.getSearchHelper().search(searchParams, data, OptionalThing.empty());
        return data;
    }

    /**
     * The request parameters of the search: the parameters of {@code /api/v2/search} for the question,
     * its filters and the languages of the body, with every other parameter at its default (first page of
     * the default size, default sort, no facets, no collapse group). The type is {@code JSON}, so the role
     * filter is the one of {@code /api/v2/search}; the chat-only {@code rag.chat.labels} filter does not apply.
     * Only the highlight differs, since the sources need plain passages instead of the highlighted description.
     */
    protected static class SummarySearchRequestParams extends SearchRequestParams {
        private final SummaryParams params;
        private final FessConfig fessConfig;

        /**
         * Creates the request parameters.
         *
         * @param params the parameters of the summary request
         * @param fessConfig the active configuration
         */
        protected SummarySearchRequestParams(final SummaryParams params, final FessConfig fessConfig) {
            this.params = params;
            this.fessConfig = fessConfig;
        }

        @Override
        public String getQuery() {
            return params.query();
        }

        @Override
        public Map<String, String[]> getFields() {
            return params.fields();
        }

        @Override
        public Map<String, String[]> getConditions() {
            return Collections.emptyMap();
        }

        @Override
        public String[] getLanguages() {
            return params.languages();
        }

        @Override
        public GeoInfo getGeoInfo() {
            return null;
        }

        @Override
        public FacetInfo getFacetInfo() {
            return null;
        }

        @Override
        public HighlightInfo getHighlightInfo() {
            final int fragments = 3;
            return new HighlightInfo().fragmentSize(Math.max(1, fessConfig.getRagSummaryContextMaxCharsAsInteger() / fragments))
                    .numOfFragments(fragments)
                    .preTags(StringUtil.EMPTY)
                    .postTags(StringUtil.EMPTY);
        }

        @Override
        public String getSort() {
            return null;
        }

        @Override
        public int getStartPosition() {
            return fessConfig.getPagingSearchPageStartAsInteger();
        }

        @Override
        public int getPageSize() {
            return fessConfig.getPagingSearchPageSizeAsInteger();
        }

        @Override
        public int getOffset() {
            return 0;
        }

        @Override
        public String[] getExtraQueries() {
            return params.extraQueries();
        }

        @Override
        public Object getAttribute(final String name) {
            return null;
        }

        @Override
        public Locale getLocale() {
            return Locale.ROOT;
        }

        @Override
        public SearchRequestType getType() {
            return SearchRequestType.JSON;
        }

        @Override
        public String getCollapseGroup() {
            return null;
        }
    }

    /**
     * Gets the text of a hit that is given to the LLM: the highlighted passages of the content, else
     * the digest, as plain text.
     */
    private String toPlainText(final Map<String, Object> doc, final int maxChars) {
        for (final String field : ComponentUtil.getFessConfig().getQueryHighlightContentDescriptionFieldsAsArray()) {
            final String value = DocumentUtil.getValue(doc, field, String.class);
            if (StringUtil.isNotBlank(value)) {
                final String text = WHITESPACE_PATTERN.matcher(HTML_TAG_PATTERN.matcher(value).replaceAll(" ")).replaceAll(" ").trim();
                if (!text.isEmpty()) {
                    return cut(text, maxChars);
                }
            }
        }
        return StringUtil.EMPTY;
    }

    private static String cut(final String text, final int maxChars) {
        if (text.length() <= maxChars) {
            return text;
        }
        // Never end on the first half of a surrogate pair.
        final int end = Character.isHighSurrogate(text.charAt(maxChars - 1)) ? maxChars - 1 : maxChars;
        return text.substring(0, end);
    }

    private static String buildGoUrl(final String contextPath, final String docId, final String queryId, final long requestedTime,
            final int order) {
        if (docId == null || queryId == null) {
            return null;
        }
        return contextPath + "/go/?rt=" + requestedTime + "&docId=" + URLEncoder.encode(docId, StandardCharsets.UTF_8) + "&queryId="
                + URLEncoder.encode(queryId, StandardCharsets.UTF_8) + "&order=" + order;
    }

    /**
     * The response stream of one request. Events are written under a lock that the keep-alive pinger
     * shares ({@code event: <name>\ndata: <json>\n\n}), and the stream remembers whether the terminal
     * event was sent.
     */
    private static final class SseStream {
        private static final Set<String> TERMINAL_EVENTS = Set.of("done", "no_answer", "error");

        final PrintWriter writer;
        final Object lock = new Object();
        volatile boolean terminated;

        SseStream(final PrintWriter writer) {
            this.writer = writer;
        }

        void send(final String event, final Map<String, Object> data) {
            try {
                synchronized (lock) {
                    writer.write("event: " + event + "\n");
                    writer.write("data: " + MAPPER.writeValueAsString(data) + "\n\n");
                    writer.flush();
                }
                if (TERMINAL_EVENTS.contains(event)) {
                    terminated = true;
                }
            } catch (final JacksonException e) {
                logger.warn("[RAG] failed to serialize SSE data. event={}", event, e);
            }
        }
    }

    /**
     * Gets the cache of summaries, created from the configuration on first use.
     *
     * @return the cache
     */
    protected SummaryCache getCache() {
        SummaryCache c = cache;
        if (c == null) {
            synchronized (this) {
                c = cache;
                if (c == null) {
                    final FessConfig fessConfig = ComponentUtil.getFessConfig();
                    c = new SummaryCache(fessConfig.getRagSummaryCacheMaxEntriesAsInteger(),
                            fessConfig.getRagSummaryCacheTtlSecondsAsInteger());
                    cache = c;
                }
            }
        }
        return c;
    }

    /**
     * Gets the current time. A seam so tests move the clock of the circuit breaker.
     *
     * @return epoch milliseconds
     */
    protected long currentTimeMillis() {
        return System.currentTimeMillis();
    }

    /**
     * Gets the LLM client manager. A seam so tests supply a manager with a fake client.
     *
     * @return the LLM client manager
     */
    protected LlmClientManager getLlmClientManager() {
        return ComponentUtil.getComponent(LlmClientManager.class);
    }

    private boolean isLlmAvailable() {
        try {
            return getLlmClientManager().availableForSummary();
        } catch (final RuntimeException e) {
            logger.debug("LLM client manager lookup failed; the AI summary is unavailable", e);
            return false;
        }
    }

    /**
     * Asks the LLM, through the concurrency limit and the usage recording of the RAG calls, with the
     * parameters of the {@code searchsummary} prompt type of the LLM plugin (low temperature, no thinking where the
     * provider supports it) bounded by {@code rag.summary.max.tokens}. A seam so tests can fail the call without a manager.
     *
     * @param request the chat request
     * @param callback the callback that receives the streamed text
     */
    protected void streamChat(final LlmChatRequest request, final LlmStreamCallback callback) {
        getLlmClientManager().streamChatWithUsage(request, PROMPT_TYPE, ComponentUtil.getFessConfig().getRagSummaryMaxTokensAsInteger(),
                callback);
    }

    /**
     * Gets the roles of the caller, which are part of the cache key. A seam so tests decide them
     * without resolving a login.
     *
     * @return the encoded roles of the caller
     */
    protected Set<String> getRoles() {
        return ComponentUtil.getRoleQueryHelper().build(SearchRequestParams.SearchRequestType.JSON);
    }

    /**
     * Gets the virtual host key of the request, which is part of the cache key.
     *
     * @return the virtual host key (may be null)
     */
    protected String getVirtualHostKey() {
        return ComponentUtil.getVirtualHostHelper().getVirtualHostKey();
    }

    /**
     * Resolves the rate-limit key: the authenticated user, else the proxy-aware client IP. Exposed as a
     * seam so unit tests can pin the key (same rationale as {@code ChatStreamHandler#getRateLimitKey}).
     *
     * @param req the incoming HTTP request
     * @return the rate-limit key (never null/blank)
     */
    protected String getRateLimitKey(final HttpServletRequest req) {
        final String username = ComponentUtil.getSystemHelper().getUsername();
        return ComponentUtil.getChatApiHelper()
                .resolveChatRateLimitKey(username, () -> ComponentUtil.getRateLimitHelper().getClientIp(req));
    }

    /**
     * Sets the SSE headers, the same as the chat stream.
     *
     * @param res the HTTP response to set headers on
     */
    protected void setSseHeaders(final HttpServletResponse res) {
        ComponentUtil.getSseResponseHelper().applySseHeaders(res);
    }

    /**
     * Starts the keep-alive pinger of the chat stream for this response. The pinger writes
     * {@code : keepalive} comments so that a proxy does not close the connection while the LLM is
     * working. Returns null when it cannot be started.
     *
     * @param writer the response writer
     * @param writeLock the monitor that serializes writes to {@code writer}
     * @return the future of the ping task, or null
     */
    protected ScheduledFuture<?> startKeepalivePinger(final PrintWriter writer, final Object writeLock) {
        try {
            final ChatStreamHandler chat = ComponentUtil.getComponent(ChatStreamHandler.class);
            return chat.startKeepalivePinger(writer, writeLock, resolveKeepaliveIntervalMs(ComponentUtil.getFessConfig()));
        } catch (final RuntimeException e) {
            logger.debug("keep-alive pinger unavailable; streaming without it", e);
            return null;
        }
    }

    /**
     * Resolves the keep-alive interval of the summary stream ({@code api.summary.stream.keepalive.interval.ms}).
     * The summary has its own setting, apart from the chat's.
     *
     * @param fessConfig the active configuration
     * @return the interval in milliseconds; {@code 0} disables the pinger
     */
    protected long resolveKeepaliveIntervalMs(final FessConfig fessConfig) {
        try {
            final Integer v = fessConfig.getApiSummaryStreamKeepaliveIntervalMsAsInteger();
            return v == null ? 15000L : Math.max(0L, v.longValue());
        } catch (final RuntimeException e) {
            // A malformed value: fall back to the default.
            return 15000L;
        }
    }

    /**
     * Records the usage of an LLM call in the chat log (the question and the answer are never
     * recorded). Exposed as a seam so unit tests can capture what is recorded without a search engine.
     *
     * @param llmName the name of the configured LLM
     * @param startTime the time the LLM was called, in epoch milliseconds
     * @param sourceCount the number of sources of the summary
     * @param queryId the ID of the search the sources came from
     * @param status the outcome of the call
     * @param error the failure of the call (null unless it failed)
     * @param responseTime the time the call took, in milliseconds
     * @param usage the LLM usage collected for the call
     */
    protected void recordChatLog(final String llmName, final long startTime, final int sourceCount, final String queryId,
            final String status, final Throwable error, final long responseTime, final LlmUsageCollector usage) {
        final ChatApiHelper helper = ComponentUtil.getChatApiHelper();
        final ChatLog chatLog = helper.createChatLog(ChatLog.ACCESS_TYPE_STREAM, false, null, llmName, startTime);
        chatLog.setChatType(ChatLog.CHAT_TYPE_SUMMARY);
        chatLog.setSourceCount(sourceCount);
        chatLog.setSearchQueryId(queryId);
        helper.storeChatLog(chatLog, status, error, responseTime, usage, null);
    }
}
