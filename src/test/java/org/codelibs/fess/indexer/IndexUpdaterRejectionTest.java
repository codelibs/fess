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
package org.codelibs.fess.indexer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import org.codelibs.fesen.opensearch.OpenSearchException;
import org.codelibs.fesen.opensearch.action.DocWriteRequest.OpType;
import org.codelibs.fesen.opensearch.action.bulk.BulkItemResponse;
import org.codelibs.fesen.opensearch.action.bulk.BulkItemResponse.Failure;
import org.codelibs.fesen.opensearch.action.bulk.BulkResponse;
import org.codelibs.fesen.opensearch.action.index.IndexRequestBuilder;
import org.codelibs.fesen.opensearch.common.xcontent.json.JsonXContent;
import org.codelibs.fesen.opensearch.core.rest.RestStatus;
import org.codelibs.fesen.opensearch.core.xcontent.DeprecationHandler;
import org.codelibs.fesen.opensearch.core.xcontent.NamedXContentRegistry;
import org.codelibs.fesen.opensearch.core.xcontent.XContentParser;
import org.codelibs.fess.app.service.FailureUrlService;
import org.codelibs.fess.helper.CrawlingConfigHelper;
import org.codelibs.fess.helper.IndexingHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.opensearch.client.BulkRejectedException;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.config.allcommon.EsAbstractEntity.RequestOptionCall;
import org.codelibs.fess.opensearch.config.cbean.FailureUrlCB;
import org.codelibs.fess.opensearch.config.exbhv.FailureUrlBhv;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig;
import org.codelibs.fess.opensearch.config.exentity.FailureUrl;
import org.codelibs.fess.opensearch.config.exentity.WebConfig;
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
 * The failure URLs of documents that the search engine rejects while a web or file crawl is indexed.
 */
public class IndexUpdaterRejectionTest extends UnitFessTestCase {

    private static final String BLOCK_ERROR = "{\"type\":\"cluster_block_exception\",\"reason\":\"index [fess.update] blocked by: "
            + "[TOO_MANY_REQUESTS/12/disk usage exceeded flood-stage watermark, index has read-only-allow-delete block];\"}";

    private final List<FailureUrl> stored = new ArrayList<>();

    private IndexUpdater indexUpdater;

    // the components registered here would otherwise stay in the container for the later test classes
    @Override
    protected boolean isUseOneTimeContainer() {
        return true;
    }

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        resetCachedHelpers();
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        final IndexingHelper indexingHelper = new IndexingHelper() {
            @Override
            protected long deleteOldDocuments(final SearchEngineClient searchEngineClient, final DocList docList) {
                return 0;
            }
        };
        ComponentUtil.register(indexingHelper, "indexingHelper");
        ComponentUtil.register(new ThumbnailManager(), "thumbnailManager");
        ComponentUtil.register(new CrawlingConfigHelper() {
            @Override
            public CrawlingConfig getCrawlingConfig(final String configId) {
                final WebConfig webConfig = new WebConfig();
                webConfig.setId(configId.substring(1));
                return webConfig;
            }
        }, "crawlingConfigHelper");
        final SearchEngineClient searchEngineClient = new SearchEngineClient() {
            @Override
            public BulkResponse addAll(final String index, final List<Map<String, Object>> docList,
                    final BiConsumer<Map<String, Object>, IndexRequestBuilder> options) {
                return rejectAll(docList);
            }
        };
        final FailureUrlBhv bhv = new FailureUrlBhv() {
            @Override
            public OptionalEntity<FailureUrl> selectEntity(final CBCall<FailureUrlCB> cbLambda) {
                return OptionalEntity.empty();
            }

            @Override
            public void insertOrUpdate(final FailureUrl entity, final RequestOptionCall<IndexRequestBuilder> op) {
                stored.add(entity);
            }
        };
        ComponentUtil.register(new FailureUrlService() {
            @Override
            protected FailureUrlBhv getFailureUrlBhv() {
                return bhv;
            }
        }, FailureUrlService.class.getCanonicalName());
        indexUpdater = new IndexUpdater();
        indexUpdater.searchEngineClient = searchEngineClient;
        indexUpdater.indexingHelper = indexingHelper;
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

    private static BulkResponse rejectAll(final List<Map<String, Object>> docList) {
        final BulkItemResponse[] items = new BulkItemResponse[docList.size()];
        for (int i = 0; i < items.length; i++) {
            try (XContentParser parser = JsonXContent.jsonXContent.createParser(NamedXContentRegistry.EMPTY,
                    DeprecationHandler.THROW_UNSUPPORTED_OPERATION, BLOCK_ERROR)) {
                parser.nextToken();
                items[i] = new BulkItemResponse(i, OpType.INDEX,
                        new Failure("fess.update", "id" + i, OpenSearchException.fromXContent(parser), RestStatus.TOO_MANY_REQUESTS));
            } catch (final IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return new BulkResponse(items, 0L);
    }

    @Test
    public void test_sendDocuments_recordsEachRejectedDocument() {
        final DocList docList = new DocList();
        for (final String url : new String[] { "http://test.com/1", "http://test.com/2" }) {
            final Map<String, Object> doc = new HashMap<>();
            doc.put("config_id", "Wweb1");
            doc.put("url", url);
            docList.add(doc);
        }

        Assertions.assertThrows(BulkRejectedException.class, () -> indexUpdater.sendDocuments(docList));

        assertEquals(List.of("Wweb1 http://test.com/1", "Wweb1 http://test.com/2"),
                stored.stream().map(f -> f.getConfigId() + " " + f.getUrl()).toList());
        assertTrue(docList.isEmpty());
        // not the error name of a fetch failure, which can exclude the URL from the next crawl
        assertEquals(List.of(BulkRejectedException.class.getCanonicalName()),
                stored.stream().map(FailureUrl::getErrorName).distinct().toList());
    }
}
