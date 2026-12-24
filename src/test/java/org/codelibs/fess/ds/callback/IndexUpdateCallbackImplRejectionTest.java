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
package org.codelibs.fess.ds.callback;

import org.codelibs.fess.opensearch.client.IndexingFailureException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

import org.codelibs.fesen.opensearch.OpenSearchException;
import org.codelibs.fesen.opensearch.action.DocWriteRequest.OpType;
import org.codelibs.fesen.opensearch.action.DocWriteResponse.Result;
import org.codelibs.fesen.opensearch.action.bulk.BulkItemResponse;
import org.codelibs.fesen.opensearch.action.bulk.BulkItemResponse.Failure;
import org.codelibs.fesen.opensearch.action.bulk.BulkResponse;
import org.codelibs.fesen.opensearch.action.index.IndexRequestBuilder;
import org.codelibs.fesen.opensearch.action.index.IndexResponse;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fesen.opensearch.common.xcontent.json.JsonXContent;
import org.codelibs.fesen.opensearch.core.index.shard.ShardId;
import org.codelibs.fesen.opensearch.core.rest.RestStatus;
import org.codelibs.fesen.opensearch.core.xcontent.DeprecationHandler;
import org.codelibs.fesen.opensearch.core.xcontent.NamedXContentRegistry;
import org.codelibs.fesen.opensearch.core.xcontent.XContentParser;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.codelibs.fess.app.service.FailureUrlService;
import org.codelibs.fess.entity.DataStoreParams;
import org.codelibs.fess.exception.DataStoreCrawlingException;
import org.codelibs.fess.exception.DataStoreException;
import org.codelibs.fess.helper.CrawlingConfigHelper;
import org.codelibs.fess.helper.CrawlingInfoHelper;
import org.codelibs.fess.helper.IndexingHelper;
import org.codelibs.fess.helper.LabelTypeHelper;
import org.codelibs.fess.helper.LanguageHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.BulkRejectedException;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.client.SearchEngineClientException;
import org.codelibs.fess.opensearch.config.allcommon.EsAbstractEntity.RequestOptionCall;
import org.codelibs.fess.opensearch.config.cbean.FailureUrlCB;
import org.codelibs.fess.opensearch.config.exbhv.FailureUrlBhv;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig;
import org.codelibs.fess.opensearch.config.exentity.DataConfig;
import org.codelibs.fess.opensearch.config.exentity.FailureUrl;
import org.codelibs.fess.thumbnail.ThumbnailManager;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.DocList;
import org.dbflute.bhv.readable.CBCall;
import org.dbflute.optional.OptionalEntity;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

/**
 * The failure URLs of documents that the search engine rejects while a data store crawls.
 */
public class IndexUpdateCallbackImplRejectionTest extends UnitFessTestCase {

    private static final String MAPPING_ERROR = "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse field [size] "
            + "of type [long]. Preview of field's value: 'SECRET-FIELD-VALUE'\",\"caused_by\":{\"type\":\"illegal_argument_exception\","
            + "\"reason\":\"Value [SECRET-FIELD-VALUE] is out of range for a long\"}}";

    private final List<FailureUrl> stored = new ArrayList<>();

    private int storableRecords = Integer.MAX_VALUE;

    private FailureUrlService failureUrlService;

    /** Builds the response of the search engine for the documents that are sent. */
    private Function<List<Map<String, Object>>, BulkResponse> responder;

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        resetCachedHelpers();
        ComponentUtil.register(new SystemHelper() {
            @Override
            public boolean calibrateCpuLoad() {
                // the load of the machine that runs the test must not hold up the callback
                return true;
            }
        }, "systemHelper");
        ComponentUtil.register(new CrawlingInfoHelper(), "crawlingInfoHelper");
        ComponentUtil.register(new LabelTypeHelper() {
            @Override
            public Set<String> getMatchedLabelValueSet(final String path) {
                return Collections.emptySet();
            }
        }, "labelTypeHelper");
        ComponentUtil.register(new LanguageHelper() {
            @Override
            public void updateDocument(final Map<String, Object> doc) {
                // nothing
            }
        }, "languageHelper");
        ComponentUtil.register(new IndexingHelper() {
            @Override
            protected long deleteOldDocuments(final SearchEngineClient searchEngineClient, final DocList docList) {
                return 0;
            }
        }, "indexingHelper");
        ComponentUtil.register(new ThumbnailManager(), "thumbnailManager");
        ComponentUtil.register(new CrawlingConfigHelper() {
            @Override
            public CrawlingConfig getCrawlingConfig(final String configId) {
                return dataConfig(configId);
            }
        }, "crawlingConfigHelper");
        ComponentUtil.register(new SearchEngineClient() {
            @Override
            public BulkResponse addAll(final String index, final List<Map<String, Object>> docList,
                    final BiConsumer<Map<String, Object>, IndexRequestBuilder> options) {
                return responder.apply(docList);
            }

            @Override
            public List<Map<String, Object>> getDocumentList(final String index, final SearchCondition<SearchRequestBuilder> condition) {
                return Collections.emptyList();
            }

            @Override
            public long deleteByQuery(final String index, final QueryBuilder queryBuilder) {
                return 0;
            }
        }, "searchEngineClient");
        final FailureUrlBhv bhv = new FailureUrlBhv() {
            @Override
            public OptionalEntity<FailureUrl> selectEntity(final CBCall<FailureUrlCB> cbLambda) {
                return OptionalEntity.empty();
            }

            @Override
            public void insertOrUpdate(final FailureUrl entity, final RequestOptionCall<IndexRequestBuilder> op) {
                if (stored.size() >= storableRecords) {
                    throw new IllegalStateException("cannot store");
                }
                stored.add(entity);
            }
        };
        failureUrlService = new FailureUrlService() {
            @Override
            protected FailureUrlBhv getFailureUrlBhv() {
                return bhv;
            }
        };
        ComponentUtil.register(failureUrlService, FailureUrlService.class.getCanonicalName());
        responder = docList -> rejecting(docList, "/rejected/");
    }

    @Override
    protected void tearDown(final TestInfo testInfo) throws Exception {
        resetCachedHelpers();
        super.tearDown(testInfo);
    }

    /** ComponentUtil keeps these helpers in static fields, which would outlive the test that registered them. */
    private static void resetCachedHelpers() throws ReflectiveOperationException {
        for (final String name : new String[] { "indexingHelper", "crawlingConfigHelper" }) {
            final Field field = ComponentUtil.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(null, null);
        }
    }

    private static DataConfig dataConfig(final String configId) {
        final DataConfig dataConfig = new DataConfig();
        dataConfig.setId(configId.substring(1));
        return dataConfig;
    }

    /** A bulk response that rejects the documents whose URL has the given part and indexes the others. */
    private static BulkResponse rejecting(final List<Map<String, Object>> docList, final String part) {
        final BulkItemResponse[] items = new BulkItemResponse[docList.size()];
        for (int i = 0; i < items.length; i++) {
            if (docList.get(i).get("url").toString().contains(part)) {
                try (XContentParser parser = JsonXContent.jsonXContent.createParser(NamedXContentRegistry.EMPTY,
                        DeprecationHandler.THROW_UNSUPPORTED_OPERATION, MAPPING_ERROR)) {
                    parser.nextToken();
                    items[i] = new BulkItemResponse(i, OpType.INDEX,
                            new Failure("fess.update", "id" + i, OpenSearchException.fromXContent(parser), RestStatus.BAD_REQUEST));
                } catch (final IOException e) {
                    throw new UncheckedIOException(e);
                }
            } else {
                final IndexResponse.Builder indexed = new IndexResponse.Builder();
                indexed.setShardId(new ShardId("fess.update", "uuid", 0));
                indexed.setId("id" + i);
                indexed.setVersion(1L);
                indexed.setResult(Result.CREATED);
                items[i] = new BulkItemResponse(i, OpType.INDEX, indexed.build());
            }
        }
        return new BulkResponse(items, 0L);
    }

    private static IndexUpdateCallbackImpl callback(final int cacheSize) {
        final IndexUpdateCallbackImpl callback = new IndexUpdateCallbackImpl() {
            @Override
            protected void addClickCountField(final Map<String, Object> doc, final String url, final String clickCountField) {
                // no search log
            }

            @Override
            protected void addFavoriteCountField(final Map<String, Object> doc, final String url, final String favoriteCountField) {
                // no search log
            }
        };
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        callback.maxDocumentRequestSize = Long.parseLong(fessConfig.getIndexerDataMaxDocumentRequestSize());
        callback.maxDocumentCacheSize = cacheSize;
        return callback;
    }

    private static void store(final IndexUpdateCallback callback, final String configId, final String url) {
        final Map<String, Object> dataMap = new HashMap<>();
        dataMap.put("config_id", configId);
        dataMap.put("url", url);
        callback.store(new DataStoreParams(), dataMap);
    }

    private List<String> records() {
        return stored.stream().map(f -> f.getConfigId() + " " + f.getUrl()).toList();
    }

    /** What a data store does with the exception: it records it for the document it was working on. */
    private FailureUrl storeAsDataStore(final String configId, final String url, final Throwable e) {
        return failureUrlService.store(dataConfig(configId), e.getClass().getCanonicalName(), url, e);
    }

    @Test
    public void test_store_recordsTheRejectedDocumentOfAnotherDataConfig() {
        final IndexUpdateCallbackImpl callback = callback(2);
        store(callback, "D1", "http://test.com/rejected/1");

        final BulkRejectedException e =
                Assertions.assertThrows(BulkRejectedException.class, () -> store(callback, "D2", "http://test.com/2"));
        assertNull(storeAsDataStore("D2", "other.csv:2", e));

        assertEquals(List.of("D1 http://test.com/rejected/1"), records());
        final FailureUrl failureUrl = stored.get(0);
        assertEquals(SearchEngineClientException.class.getCanonicalName(), failureUrl.getErrorName());
        assertTrue(failureUrl.getErrorLog().contains("status=BAD_REQUEST, type=mapper_parsing_exception"), failureUrl.getErrorLog());
        assertFalse(failureUrl.getErrorLog().contains("SECRET-FIELD-VALUE"), failureUrl.getErrorLog());
    }

    @Test
    public void test_store_recordsTheRejectedDocumentThatFilledTheBatchOnce() {
        final IndexUpdateCallbackImpl callback = callback(2);
        store(callback, "D1", "http://test.com/1");

        final BulkRejectedException e =
                Assertions.assertThrows(BulkRejectedException.class, () -> store(callback, "D2", "http://test.com/rejected/2"));
        assertNull(storeAsDataStore("D2", "http://test.com/rejected/2", e));

        assertEquals(List.of("D2 http://test.com/rejected/2"), records());
    }

    @Test
    public void test_commit_recordsEveryRejectedDocument() {
        final IndexUpdateCallbackImpl callback = callback(100);
        for (int i = 0; i < 12; i++) {
            store(callback, i % 2 == 0 ? "D1" : "D2", "http://test.com/rejected/" + i);
        }
        store(callback, "D1", "http://test.com/ok");

        final BulkRejectedException e = Assertions.assertThrows(BulkRejectedException.class, callback::commit);
        // the crawl thread records the failed commit under its data config, a data store may have wrapped it
        assertNull(storeAsDataStore("D1", "D1:name", e));
        assertNull(storeAsDataStore("D1", "D1:name", new DataStoreException(e)));
        assertNull(storeAsDataStore("D1", "D1:name", new DataStoreCrawlingException("http://test.com/ok", "failed", e, true)));

        assertEquals(12, stored.size());
        assertEquals("D2 http://test.com/rejected/11", records().get(11));
        assertEquals("D1 http://test.com/rejected/10", records().get(10));
    }

    @Test
    public void test_commit_leavesTheFailureToTheCallerIfADocumentCannotBeRecorded() {
        final IndexUpdateCallbackImpl callback = callback(100);
        store(callback, "D1", "http://test.com/rejected/1");
        store(callback, "D1", "http://test.com/rejected/2");
        storableRecords = 1;

        final BulkRejectedException e = Assertions.assertThrows(BulkRejectedException.class, callback::commit);
        storableRecords = Integer.MAX_VALUE;

        assertNotNull(storeAsDataStore("D1", "D1:name", e));
        assertEquals(List.of("D1 http://test.com/rejected/1", "D1 D1:name"), records());
    }

    @Test
    public void test_commit_leavesTheFailureToTheCallerIfTheDocumentsAreUnknown() {
        final IndexUpdateCallbackImpl callback = callback(100);
        store(callback, "D1", "http://test.com/rejected/1");
        responder = docList -> rejecting(List.of(docList.get(0), docList.get(0)), "/rejected/");

        final BulkRejectedException e = Assertions.assertThrows(BulkRejectedException.class, callback::commit);

        assertEquals(0, stored.size());
        assertNotNull(storeAsDataStore("D1", "D1:name", e));
    }

    @Test
    public void test_commit_keepsAFailedRequestAndStoresNoFailureUrl() {
        final IndexUpdateCallbackImpl callback = callback(100);
        store(callback, "D1", "http://test.com/1");
        final SearchEngineClientException failure = new SearchEngineClientException("timeout");
        responder = docList -> {
            throw failure;
        };

        final IndexingFailureException e = Assertions.assertThrows(IndexingFailureException.class, callback::commit);

        assertSame(failure, e.getCause());
        // neither for the data store, which may wrap it, nor for the crawl thread
        assertNull(storeAsDataStore("D1", "D1:name", e));
        assertNull(storeAsDataStore("D1", "D1:name", new DataStoreException(e)));
        assertEquals(0, stored.size());
        assertSame(failure, callback.getFailure("D1"));
        assertNull(callback.getFailure("D2"));
        assertSame(failure, callback.getFailure());
    }

    @Test
    public void test_store_keepsAFailedRequestForEveryDataConfigOfTheBatch() {
        final IndexUpdateCallbackImpl callback = callback(2);
        store(callback, "D1", "http://test.com/1");
        responder = docList -> {
            throw new SearchEngineClientException("500");
        };

        Assertions.assertThrows(IndexingFailureException.class, () -> store(callback, "D2", "http://test.com/2"));

        assertNotNull(callback.getFailure("D1"));
        assertNotNull(callback.getFailure("D2"));
    }

    @Test
    public void test_commit_rejectionForTheDocumentItselfIsNotAFailedRequest() {
        final IndexUpdateCallbackImpl callback = callback(100);
        store(callback, "D1", "http://test.com/rejected/1");

        Assertions.assertThrows(BulkRejectedException.class, callback::commit);

        assertNull(callback.getFailure());
    }

    @Test
    public void test_commit_rejectionByTheEngineIsAFailedRequest() {
        final IndexUpdateCallbackImpl callback = callback(100);
        store(callback, "D1", "http://test.com/1");
        store(callback, "D2", "http://test.com/2");
        responder = docList -> new BulkResponse(new BulkItemResponse[] {
                new BulkItemResponse(0, OpType.INDEX,
                        new Failure("fess.update", "id0", new IllegalStateException("unavailable"), RestStatus.SERVICE_UNAVAILABLE)),
                rejecting(docList, "/nothing/").getItems()[1] }, 0L);

        Assertions.assertThrows(BulkRejectedException.class, callback::commit);

        assertNotNull(callback.getFailure("D1"));
        assertNull(callback.getFailure("D2"));
    }
}
