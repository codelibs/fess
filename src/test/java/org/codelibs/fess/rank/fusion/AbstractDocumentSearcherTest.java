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
package org.codelibs.fess.rank.fusion;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;

import org.apache.lucene.search.TotalHits;
import org.codelibs.fess.Constants;
import org.codelibs.fess.helper.QueryHelper;
import org.codelibs.fess.helper.ViewHelper;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.client.SearchEngineClient.SearchCondition;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalEntity;
import org.junit.jupiter.api.Test;
import org.codelibs.fesen.opensearch.action.search.SearchAction;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fesen.opensearch.action.search.SearchResponse;
import org.codelibs.fesen.opensearch.action.search.ShardSearchFailure;
import org.codelibs.fesen.opensearch.common.document.DocumentField;
import org.codelibs.fesen.opensearch.index.query.QueryBuilders;
import org.codelibs.fesen.opensearch.search.SearchHit;
import org.codelibs.fesen.opensearch.search.SearchHits;
import org.codelibs.fesen.opensearch.search.aggregations.Aggregations;
import org.codelibs.fesen.opensearch.search.aggregations.metrics.Cardinality;
import org.codelibs.fesen.opensearch.search.internal.InternalSearchResponse;

/**
 * Tests how a response that is not complete - because the query timeout elapsed, or because a
 * shard failed - is reported and logged.
 *
 * <p>The two are different conditions. The engine stops collecting when the query timeout
 * elapses but still counts every shard as successful, so a timeout shows up only in
 * {@code timed_out}. A shard that throws is subtracted from the successful count, and nothing
 * about it is a timeout.</p>
 */
public class AbstractDocumentSearcherTest extends UnitFessTestCase {

    private static final String SHARD_FAILURE_REASON = "Missing value for field [boost]";

    // -------------------------------------------------------------------------------------
    //                                                                          partial result
    //                                                                          --------------

    @Test
    public void test_processResponse_timedOutResponseIsPartial() {
        final SearchResult result = processResponse(response(true, 5, 5));
        assertTrue(result.isPartialResults(), "a search the engine stopped collecting must not be reported as complete");
        assertTrue(result.isTimedOut());
        assertFalse(result.isShardFailed(), "every shard answered");
    }

    @Test
    public void test_processResponse_shardFailureIsPartial() {
        final SearchResult result = processResponse(response(false, 5, 4));
        assertTrue(result.isPartialResults(), "a search that lost a shard must not be reported as complete");
        assertTrue(result.isShardFailed());
        assertFalse(result.isTimedOut(), "a shard failure is not a timeout");
    }

    @Test
    public void test_processResponse_timeoutAndShardFailureAreBothKept() {
        final SearchResult result = processResponse(response(true, 5, 4));
        assertTrue(result.isPartialResults());
        assertTrue(result.isTimedOut());
        assertTrue(result.isShardFailed());
    }

    @Test
    public void test_processResponse_completeResponseIsNotPartial() {
        final SearchResult result = processResponse(response(false, 5, 5));
        assertFalse(result.isPartialResults());
        assertFalse(result.isTimedOut());
        assertFalse(result.isShardFailed());
    }

    // -------------------------------------------------------------------------------------
    //                                                                                collapse
    //                                                                                --------

    @Test
    public void test_processResponse_hostCollapseCountsTheHostsAndNamesTheGroup() {
        ComponentUtil.getSystemProperties().setProperty(Constants.RESULT_COLLAPSED_PROPERTY, "host");
        try {
            final SearchResult result = processResponse(collapsedResponse("host", 3, 42));

            // the hits stand for the hosts: 42 hosts, not the 1000 documents of the hit total
            assertEquals(42L, result.getAllRecordCount());
            assertEquals("EQUAL_TO", result.getAllRecordCountRelation());
            final Map<String, Object> doc = result.getDocumentList().get(0);
            assertEquals(3L, doc.get("collapsed_docs_count"));
            assertEquals("example.com", doc.get("collapsed_docs_group"));
            assertEquals(2, ((Map<?, ?>[]) doc.get("collapsed_docs")).length);
        } finally {
            ComponentUtil.getSystemProperties().remove(Constants.RESULT_COLLAPSED_PROPERTY);
        }
    }

    @Test
    public void test_processResponse_hostCollapseKeepsTheDocumentCountWithoutTheGroupCount() {
        ComponentUtil.getSystemProperties().setProperty(Constants.RESULT_COLLAPSED_PROPERTY, "host");
        try {
            // e.g. an engine that answers a fused search without the aggregation
            final SearchResult result = processResponse(collapsedResponse("host", 3, -1));
            assertEquals(1000L, result.getAllRecordCount());
        } finally {
            ComponentUtil.getSystemProperties().remove(Constants.RESULT_COLLAPSED_PROPERTY);
        }
    }

    @Test
    public void test_processResponse_aGroupOfOneHasNoCollapsedDocs() {
        ComponentUtil.getSystemProperties().setProperty(Constants.RESULT_COLLAPSED_PROPERTY, "host");
        try {
            final Map<String, Object> doc = processResponse(collapsedResponse("host", 1, 5)).getDocumentList().get(0);
            assertFalse(doc.containsKey("collapsed_docs_count"));
            assertFalse(doc.containsKey("collapsed_docs_group"));
            assertFalse(doc.containsKey("collapsed_docs"));
        } finally {
            ComponentUtil.getSystemProperties().remove(Constants.RESULT_COLLAPSED_PROPERTY);
        }
    }

    @Test
    public void test_processResponse_notCollapsedLeavesTheHitAlone() {
        final Map<String, Object> doc = processResponse(collapsedResponse("host", 3, 42)).getDocumentList().get(0);
        assertFalse(doc.containsKey("collapsed_docs_count"));
        assertEquals(1000L, processResponse(collapsedResponse("host", 3, 42)).getAllRecordCount());
    }

    // -------------------------------------------------------------------------------------
    //                                                                                 logging
    //                                                                                 -------

    @Test
    public void test_sendRequest_logsATimeoutAsATimeout() {
        final List<String> warnings = sendRequestAndCaptureWarnings(response(true, 5, 5));
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).startsWith("[SEARCH TIMEOUT] {\"exec_time\":52,"), warnings.get(0));
    }

    @Test
    public void test_sendRequest_logsAShardFailureAsAShardFailure() {
        final List<String> warnings = sendRequestAndCaptureWarnings(response(false, 5, 4));
        assertEquals(1, warnings.size(), warnings.toString());
        // a shard failure used to be logged as [SEARCH TIMEOUT], which sent operators looking at
        // the query timeout for a search that had taken a few milliseconds
        assertTrue(warnings.get(0).startsWith("[SEARCH SHARD FAILURE] {\"exec_time\":52,"), warnings.get(0));
        assertTrue(warnings.get(0).contains(SHARD_FAILURE_REASON),
                "the failure reason is the only record of the cause: " + warnings.get(0));
    }

    @Test
    public void test_sendRequest_logsBothWhenATimeoutAndAShardFailureCoincide() {
        final List<String> warnings = sendRequestAndCaptureWarnings(response(true, 5, 4));
        assertEquals(2, warnings.size(), warnings.toString());
        assertTrue(warnings.stream().anyMatch(w -> w.startsWith("[SEARCH TIMEOUT] ")), warnings.toString());
        assertTrue(warnings.stream().anyMatch(w -> w.startsWith("[SEARCH SHARD FAILURE] ")), warnings.toString());
    }

    @Test
    public void test_sendRequest_logsTheRequestOnOneLine() {
        // JSON leaves these three as they are, and the query is part of the logged request
        final SearchResponse response = response(true, 5, 5);
        ComponentUtil.register(new SearchEngineClient() {
            @Override
            public <T> T search(final String index, final SearchCondition<SearchRequestBuilder> condition,
                    final SearchEngineClient.SearchResult<T, SearchRequestBuilder, SearchResponse> searchResult) {
                final SearchRequestBuilder builder = new SearchRequestBuilder(this, SearchAction.INSTANCE);
                builder.setQuery(QueryBuilders.queryStringQuery("first\u0085second\u2028third\u2029fourth"));
                return searchResult.build(builder, 52L, OptionalEntity.of(response));
            }
        }, "searchEngineClient");
        final LogCapturingAppender appender = LogCapturingAppender.attach(AbstractDocumentSearcher.class);
        try {
            new DefaultSearcher().sendRequest(null, requestBuilder -> true);
            final List<String> warnings = appender.warnings();
            assertEquals(1, warnings.size(), warnings.toString());
            assertTrue(warnings.get(0).contains("first\\u0085second\\u2028third\\u2029fourth"), warnings.get(0));
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_sendRequest_logsNothingForACompleteResponse() {
        final List<String> warnings = sendRequestAndCaptureWarnings(response(false, 5, 5));
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    // -------------------------------------------------------------------------------------
    //                                                                            test helpers
    //                                                                            ------------

    private SearchResult processResponse(final SearchResponse response) {
        ComponentUtil.register(new QueryHelper(), "queryHelper");
        ComponentUtil.register(new ViewHelper() {
            @Override
            public String getContentTitle(final Map<String, Object> document) {
                return "";
            }

            @Override
            public String getContentDescription(final Map<String, Object> document) {
                return "";
            }

            @Override
            public String getUrlLink(final Map<String, Object> document) {
                return "";
            }

            @Override
            public String getSitePath(final Map<String, Object> document) {
                return "";
            }
        }, "viewHelper");
        return new DefaultSearcher().processResponse(OptionalEntity.of(response));
    }

    private List<String> sendRequestAndCaptureWarnings(final SearchResponse response) {
        ComponentUtil.register(new SearchEngineClient() {
            @Override
            public <T> T search(final String index, final SearchCondition<SearchRequestBuilder> condition,
                    final SearchEngineClient.SearchResult<T, SearchRequestBuilder, SearchResponse> searchResult) {
                return searchResult.build(new SearchRequestBuilder(this, SearchAction.INSTANCE), 52L, OptionalEntity.of(response));
            }
        }, "searchEngineClient");
        final LogCapturingAppender appender = LogCapturingAppender.attach(AbstractDocumentSearcher.class);
        try {
            new DefaultSearcher().sendRequest(null, requestBuilder -> true);
            return appender.warnings();
        } finally {
            appender.detach();
        }
    }

    /**
     * A response of a search collapsed by host: one hit for example.com that stands for {@code groupSize}
     * documents, 1000 documents in all and, unless {@code groupCount} is negative, a count of the hosts.
     */
    private static SearchResponse collapsedResponse(final String collapseField, final int groupSize, final long groupCount) {
        final SearchHit inner1 = new SearchHit(1, "i1", Map.of(), Map.of());
        final SearchHit inner2 = new SearchHit(2, "i2", Map.of(), Map.of());
        final SearchHit hit =
                new SearchHit(0, "d0", Map.of(), Map.of(collapseField, new DocumentField(collapseField, List.of("example.com"))));
        hit.setInnerHits(Map.of("collapsed_docs",
                new SearchHits(new SearchHit[] { inner1, inner2 }, new TotalHits(groupSize, TotalHits.Relation.EQUAL_TO), 1f)));
        final SearchHits hits = new SearchHits(new SearchHit[] { hit }, new TotalHits(1000, TotalHits.Relation.EQUAL_TO), 1f);
        final Cardinality cardinality = (Cardinality) Proxy.newProxyInstance(Cardinality.class.getClassLoader(),
                new Class<?>[] { Cardinality.class }, (proxy, method, args) -> switch (method.getName()) {
                case "getName" -> Constants.COLLAPSE_GROUP_COUNT_AGGREGATION;
                case "getValue" -> groupCount;
                default -> throw new UnsupportedOperationException(method.getName());
                });
        final Aggregations aggregations = groupCount < 0 ? null : new Aggregations(List.of(cardinality));
        return new SearchResponse(new InternalSearchResponse(hits, null, null, null, false, null, 1), null, 1, 1, 0, 13L,
                ShardSearchFailure.EMPTY_ARRAY, SearchResponse.Clusters.EMPTY) {
            @Override
            public Aggregations getAggregations() {
                return aggregations;
            }
        };
    }

    private static SearchResponse response(final boolean timedOut, final int totalShards, final int successfulShards) {
        final ShardSearchFailure[] failures = totalShards == successfulShards ? ShardSearchFailure.EMPTY_ARRAY
                : new ShardSearchFailure[] { new ShardSearchFailure(new IllegalStateException(SHARD_FAILURE_REASON)) };
        return new SearchResponse(new InternalSearchResponse(SearchHits.empty(true), null, null, null, timedOut, null, 1), null,
                totalShards, successfulShards, 0, 13L, failures, SearchResponse.Clusters.EMPTY);
    }
}
