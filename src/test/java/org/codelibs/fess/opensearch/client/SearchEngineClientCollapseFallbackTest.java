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
package org.codelibs.fess.opensearch.client;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.codelibs.fesen.client.action.HttpAction;
import org.codelibs.fesen.opensearch.OpenSearchStatusException;
import org.codelibs.fesen.opensearch.action.ActionRequest;
import org.codelibs.fesen.opensearch.action.ActionType;
import org.codelibs.fesen.opensearch.action.search.SearchAction;
import org.codelibs.fesen.opensearch.action.search.SearchRequest;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fesen.opensearch.action.search.SearchResponse;
import org.codelibs.fesen.opensearch.action.support.PlainActionFuture;
import org.codelibs.fesen.opensearch.common.action.ActionFuture;
import org.codelibs.fesen.opensearch.common.xcontent.json.JsonXContent;
import org.codelibs.fesen.opensearch.core.action.ActionResponse;
import org.codelibs.fesen.opensearch.core.xcontent.DeprecationHandler;
import org.codelibs.fesen.opensearch.core.xcontent.NamedXContentRegistry;
import org.codelibs.fesen.opensearch.core.xcontent.XContentParser;
import org.codelibs.fesen.opensearch.index.query.QueryBuilders;
import org.codelibs.fesen.opensearch.search.collapse.CollapseBuilder;
import org.codelibs.fess.exception.InvalidQueryException;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

/**
 * A chunked document has a content signature for each chunk, and the search engine cannot collapse
 * on a field with several values: such a search is sent again without collapsing.
 */
public class SearchEngineClientCollapseFallbackTest extends UnitFessTestCase {

    private static final String MINHASH_FIELD = "content_minhash_bits";

    private static final String MULTI_VALUED =
            "{\"type\":\"illegal_state_exception\",\"reason\":\"failed to collapse 9, the collapse field must be single valued\"}";

    private static final String OTHER_REASON = "{\"type\":\"illegal_state_exception\",\"reason\":\"something else went wrong\"}";

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.register(new SystemHelper(), "systemHelper");
    }

    @Test
    public void test_search_allShardsFailed_isSentAgainWithoutCollapse() throws Exception {
        final SearchResponse complete = response("");
        final List<String> requests = new ArrayList<>();
        final SearchEngineClient client = clientAnswering(requests, allShardsFailed(MULTI_VALUED), complete);
        final LogCapturingAppender capture = LogCapturingAppender.attach(SearchEngineClient.class);
        try {
            assertSame(complete, search(client, MINHASH_FIELD));
            assertEquals(2, requests.size());
            assertTrue(requests.get(0), requests.get(0).contains("\"collapse\""));
            assertFalse(requests.get(1), requests.get(1).contains("\"collapse\""));
            // nothing else of the request changes, which keeps the fused request of the search engine whole
            assertTrue(requests.get(1), requests.get(1).contains("match_all"));
            assertTrue(requests.get(1), requests.get(1).contains("phase_results_processors"));
            final List<LogEvent> warnings = capture.eventsOnThisThreadAt(Level.WARN);
            assertEquals(1, warnings.size());
            final String message = warnings.get(0).getMessage().getFormattedMessage();
            assertTrue(message, message.contains("without collapsing"));
            assertTrue(message, message.contains("chunked documents"));
            assertTrue(message, message.contains("field=" + MINHASH_FIELD));
        } finally {
            capture.detach();
        }
    }

    @Test
    public void test_search_someShardsFailed_isSentAgainWithoutCollapse() throws Exception {
        final SearchResponse partial = response(MULTI_VALUED);
        final SearchResponse complete = response("");
        final List<String> requests = new ArrayList<>();
        final SearchEngineClient client = clientAnswering(requests, partial, complete);
        final LogCapturingAppender capture = LogCapturingAppender.attach(SearchEngineClient.class);
        try {
            assertSame(complete, search(client, MINHASH_FIELD));
            assertEquals(2, requests.size());
            assertFalse(requests.get(1), requests.get(1).contains("\"collapse\""));
            assertEquals(1, capture.eventsOnThisThreadAt(Level.WARN).size());
        } finally {
            capture.detach();
        }
    }

    /** With allow_partial_search_results=false the reason is only in the error body, not in a cause. */
    @Test
    public void test_search_partialShardsFailureWithoutCause_isSentAgainWithoutCollapse() throws Exception {
        final String body = "{\"error\":{\"root_cause\":[" + MULTI_VALUED + "],\"type\":\"search_phase_execution_exception\","
                + "\"reason\":\"Partial shards failure\",\"phase\":\"query\",\"grouped\":true},\"status\":500}";
        final OpenSearchStatusException failure = ErrorBody.parse(body);
        // the HTTP client attaches the body as a suppressed exception
        failure.addSuppressed(new IOException(body));
        final SearchResponse complete = response("");
        final List<String> requests = new ArrayList<>();
        final SearchEngineClient client = clientAnswering(requests, failure, complete);

        assertSame(complete, search(client, MINHASH_FIELD));
        assertEquals(2, requests.size());
    }

    @Test
    public void test_search_collapseSkip_isLoggedOnce() throws Exception {
        final SearchResponse complete = response("");
        final List<String> requests = new ArrayList<>();
        final SearchEngineClient client =
                clientAnswering(requests, allShardsFailed(MULTI_VALUED), complete, response(MULTI_VALUED), complete);
        final LogCapturingAppender capture = LogCapturingAppender.attach(SearchEngineClient.class);
        try {
            assertSame(complete, search(client, MINHASH_FIELD));
            assertSame(complete, search(client, MINHASH_FIELD));
            assertEquals(4, requests.size());
            assertEquals(1, capture.eventsOnThisThreadAt(Level.WARN).size());
        } finally {
            capture.detach();
        }
    }

    @Test
    public void test_search_collapseOnAnotherField_isLeftAsItIs() throws Exception {
        final OpenSearchStatusException failure = allShardsFailed(MULTI_VALUED);
        final List<String> requests = new ArrayList<>();
        try {
            search(clientAnswering(requests, failure), "host");
            fail("an engine failure must not be answered as a result");
        } catch (final InvalidQueryException e) {
            assertSame(failure, e.getCause());
        }
        assertEquals(1, requests.size());

        final SearchResponse partial = response(MULTI_VALUED);
        requests.clear();
        assertSame(partial, search(clientAnswering(requests, partial), "host"));
        assertEquals(1, requests.size());
    }

    @Test
    public void test_search_otherFailures_areLeftAsTheyAre() throws Exception {
        final OpenSearchStatusException failure = allShardsFailed(OTHER_REASON);
        final List<String> requests = new ArrayList<>();
        final LogCapturingAppender capture = LogCapturingAppender.attach(SearchEngineClient.class);
        try {
            try {
                search(clientAnswering(requests, failure), MINHASH_FIELD);
                fail("an engine failure must not be answered as a result");
            } catch (final InvalidQueryException e) {
                assertSame(failure, e.getCause());
            }
            assertEquals(1, requests.size());

            final SearchResponse partial = response(OTHER_REASON);
            requests.clear();
            assertSame(partial, search(clientAnswering(requests, partial), MINHASH_FIELD));
            assertEquals(1, requests.size());
            assertTrue(capture.eventsOnThisThreadAt(Level.WARN).isEmpty());
        } finally {
            capture.detach();
        }
    }

    @Test
    public void test_search_failureWithoutCollapsing_isReportedAsBefore() throws Exception {
        final OpenSearchStatusException second = allShardsFailed(OTHER_REASON);
        final List<String> requests = new ArrayList<>();
        try {
            search(clientAnswering(requests, allShardsFailed(MULTI_VALUED), second), MINHASH_FIELD);
            fail("an engine failure must not be answered as a result");
        } catch (final InvalidQueryException e) {
            assertSame(second, e.getCause());
        }
        assertEquals(2, requests.size());
    }

    private SearchResponse search(final SearchEngineClient client, final String collapseField) {
        return client.search("fess.search", builder -> {
            builder.setQuery(QueryBuilders.matchAllQuery());
            builder.setCollapse(new CollapseBuilder(collapseField));
            builder.request().source().searchPipelineSource(Map.of("phase_results_processors", List.of()));
            return true;
        }, (builder, execTime, response) -> response.get());
    }

    /** A client that answers its searches with the given responses and failures in turn, and records what was sent. */
    private SearchEngineClient clientAnswering(final List<String> requests, final Object... answers) {
        return new SearchEngineClient() {
            {
                this.client = this;
            }

            @Override
            public SearchRequestBuilder prepareSearch(final String... indices) {
                return new SearchRequestBuilder(this, SearchAction.INSTANCE);
            }

            @SuppressWarnings("unchecked")
            @Override
            public <Request extends ActionRequest, Response extends ActionResponse> ActionFuture<Response> execute(
                    final ActionType<Response> action, final Request request) {
                final Object answer = answers[requests.size()];
                requests.add(((SearchRequest) request).source().toString());
                final PlainActionFuture<Response> future = PlainActionFuture.newFuture();
                if (answer instanceof final RuntimeException failure) {
                    future.onFailure(failure);
                } else {
                    future.onResponse((Response) answer);
                }
                return future;
            }
        };
    }

    /** The exception that the HTTP client makes of a search that the engine answers with an error. */
    private OpenSearchStatusException allShardsFailed(final String reason) throws IOException {
        return ErrorBody.parse("{\"error\":{\"root_cause\":[" + reason + "],\"type\":\"search_phase_execution_exception\","
                + "\"reason\":\"all shards failed\",\"phase\":\"query\",\"grouped\":true,\"failed_shards\":[{\"shard\":0,"
                + "\"index\":\"fess.1\",\"node\":\"node1\",\"reason\":" + reason + "}],\"caused_by\":" + reason + "},\"status\":500}");
    }

    /** A response of the engine, in which one of two shards failed for the given reason unless it is empty. */
    private SearchResponse response(final String failureReason) throws IOException {
        final String shards = failureReason.isEmpty() ? "{\"total\":2,\"successful\":2,\"skipped\":0,\"failed\":0}"
                : "{\"total\":2,\"successful\":1,\"skipped\":0,\"failed\":1,\"failures\":[{\"shard\":1,\"index\":\"fess.1\","
                        + "\"node\":\"node1\",\"reason\":" + failureReason + "}]}";
        try (XContentParser parser = JsonXContent.jsonXContent.createParser(NamedXContentRegistry.EMPTY,
                DeprecationHandler.IGNORE_DEPRECATIONS, "{\"took\":1,\"timed_out\":false,\"_shards\":" + shards
                        + ",\"hits\":{\"total\":{\"value\":0,\"relation\":\"eq\"},\"max_score\":null,\"hits\":[]}}")) {
            return SearchResponse.fromXContent(parser);
        }
    }

    /** Reaches the error body parser of the HTTP client. */
    private static final class ErrorBody extends HttpAction {
        private ErrorBody() {
            super(null);
        }

        static OpenSearchStatusException parse(final String body) throws IOException {
            try (XContentParser parser =
                    JsonXContent.jsonXContent.createParser(NamedXContentRegistry.EMPTY, DeprecationHandler.IGNORE_DEPRECATIONS, body)) {
                return errorFromXContent(parser);
            }
        }
    }
}
