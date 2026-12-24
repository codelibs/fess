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
package org.codelibs.fess.helper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

import org.codelibs.fess.app.service.WebConfigService;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.config.exentity.WebConfig;
import org.codelibs.fess.opensearch.client.BulkRejectedException;
import org.codelibs.fess.opensearch.client.BulkRejectedException.RejectedDocument;
import org.codelibs.fess.opensearch.client.SearchEngineClientException;
import org.codelibs.fess.thumbnail.ThumbnailManager;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.DocList;
import org.dbflute.optional.OptionalEntity;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.apache.logging.log4j.Level;
import org.codelibs.fesen.opensearch.OpenSearchException;
import org.codelibs.fesen.opensearch.action.DocWriteRequest.OpType;
import org.codelibs.fesen.opensearch.action.DocWriteResponse.Result;
import org.codelibs.fesen.opensearch.action.bulk.BulkItemResponse;
import org.codelibs.fesen.opensearch.action.bulk.BulkItemResponse.Failure;
import org.codelibs.fesen.opensearch.action.index.IndexResponse;
import org.codelibs.fesen.opensearch.common.xcontent.json.JsonXContent;
import org.codelibs.fesen.opensearch.core.rest.RestStatus;
import org.codelibs.fesen.opensearch.core.index.shard.ShardId;
import org.codelibs.fesen.opensearch.core.xcontent.DeprecationHandler;
import org.codelibs.fesen.opensearch.core.xcontent.NamedXContentRegistry;
import org.codelibs.fesen.opensearch.core.xcontent.XContentParser;
import org.codelibs.fesen.opensearch.action.bulk.BulkResponse;
import org.codelibs.fesen.opensearch.action.index.IndexAction;
import org.codelibs.fesen.opensearch.action.index.IndexRequestBuilder;
import org.codelibs.fesen.opensearch.action.search.SearchAction;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilders;
import org.codelibs.fesen.opensearch.index.query.TermQueryBuilder;
import org.codelibs.fesen.opensearch.index.query.TermsQueryBuilder;

public class IndexingHelperTest extends UnitFessTestCase {
    private IndexingHelper indexingHelper;

    private long documentSizeByQuery = 0L;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        indexingHelper = new IndexingHelper() {
            @Override
            protected long getDocumentSizeByQuery(final SearchEngineClient searchEngineClient, final QueryBuilder queryBuilder,
                    final FessConfig fessConfig) {
                return documentSizeByQuery;
            }

            @Override
            protected int refreshIndex(final SearchEngineClient searchEngineClient, final String index) {
                return 200;
            }
        };
        indexingHelper.setMaxRetryCount(5);
        indexingHelper.setDefaultRowSize(100);
        indexingHelper.setRequestInterval(500);
        ComponentUtil.register(indexingHelper, "indexingHelper");
        ComponentUtil.register(new ThumbnailManager(), "thumbnailManager");
        final CrawlingConfigHelper crawlingConfigHelper = new CrawlingConfigHelper();
        crawlingConfigHelper.init();
        ComponentUtil.register(crawlingConfigHelper, "crawlingConfigHelper");
        ComponentUtil.register(new WebConfigService() {
            @Override
            public OptionalEntity<WebConfig> getWebConfig(final String id) {
                final WebConfig webConfig = new WebConfig();
                webConfig.setId(id);
                return OptionalEntity.of(webConfig);
            }
        }, WebConfigService.class.getCanonicalName());
    }

    @Test
    public void test_sendDocuments() {
        documentSizeByQuery = 0L;
        final AtomicReference<String> sentIndex = new AtomicReference<>();
        final List<Map<String, Object>> sentDocList = new ArrayList<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public BulkResponse addAll(final String index, final List<Map<String, Object>> docList,
                    final BiConsumer<Map<String, Object>, IndexRequestBuilder> options) {
                sentIndex.set(index);
                docList.forEach(x -> options.accept(x, new IndexRequestBuilder(this, IndexAction.INSTANCE)));
                sentDocList.addAll(docList);
                return new BulkResponse(new BulkItemResponse[0], documentSizeByQuery);
            }

            @Override
            public List<Map<String, Object>> getDocumentList(final String index, final SearchCondition<SearchRequestBuilder> condition) {
                return Collections.emptyList();
            }
        };
        ComponentUtil.register(client, "searchEngineClient");
        final DocList docList = new DocList();
        indexingHelper.sendDocuments(client, docList);
        assertEquals(0, docList.size());
        assertEquals(0, sentDocList.size());
        assertNull(sentIndex.get());

        sentIndex.set(null);
        sentDocList.clear();
        docList.add(new HashMap<>(Map.of(//
                "_id", "001", //
                "config_id", "W01", //
                "url", "http://test.com/001"//
        )));
        docList.add(new HashMap<>(Map.of(//
                "_id", "002", //
                "thumbnail", "http://test.com/002", //
                "url", "http://test.com/002"//
        )));
        indexingHelper.sendDocuments(client, docList);
        assertEquals(0, docList.size());
        assertEquals(2, sentDocList.size());
        assertEquals("fess.update", sentIndex.get());
    }

    private BulkItemResponse failedItem(final int position, final String id, final String errorJson, final RestStatus status)
            throws Exception {
        try (XContentParser parser = JsonXContent.jsonXContent.createParser(NamedXContentRegistry.EMPTY,
                DeprecationHandler.THROW_UNSUPPORTED_OPERATION, errorJson)) {
            parser.nextToken();
            final OpenSearchException cause = OpenSearchException.fromXContent(parser);
            return new BulkItemResponse(position, OpType.INDEX, new Failure("fess.update", id, cause, status));
        }
    }

    private SearchEngineClient clientReturning(final BulkResponse response) {
        return new SearchEngineClient() {
            @Override
            public BulkResponse addAll(final String index, final List<Map<String, Object>> docList,
                    final BiConsumer<Map<String, Object>, IndexRequestBuilder> options) {
                return response;
            }

            @Override
            public List<Map<String, Object>> getDocumentList(final String index, final SearchCondition<SearchRequestBuilder> condition) {
                return Collections.emptyList();
            }
        };
    }

    @Test
    public void test_sendDocuments_warnsAboutRejectedDocuments() throws Exception {
        documentSizeByQuery = 0L;
        final String mappingError = "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse field [content] of type [text] "
                + "in document with id '002'. Preview of field's value: 'SECRET-BODY-TEXT'\","
                + "\"caused_by\":{\"type\":\"illegal_state_exception\",\"reason\":\"Can't get text on a START_OBJECT at 1:20\"}}";
        final IndexResponse.Builder indexed = new IndexResponse.Builder();
        indexed.setShardId(new ShardId("fess.update", "uuid", 0));
        indexed.setId("001");
        indexed.setVersion(1L);
        indexed.setResult(Result.CREATED);
        final BulkItemResponse[] items = new BulkItemResponse[] { new BulkItemResponse(0, OpType.INDEX, indexed.build()),
                failedItem(1, "002", mappingError, RestStatus.BAD_REQUEST) };
        final SearchEngineClient client = clientReturning(new BulkResponse(items, 0L));
        ComponentUtil.register(client, "searchEngineClient");
        final DocList docList = new DocList();
        docList.add(new HashMap<>(Map.of("_id", "001", "config_id", "W01", "url", "http://test.com/001")));
        docList.add(new HashMap<>(Map.of("_id", "002", "config_id", "W01", "url", "http://test.com/002", "content", "SECRET-BODY-TEXT")));

        final LogCapturingAppender appender = LogCapturingAppender.attach(IndexingHelper.class);
        try {
            // the rejected document keeps failing the batch, as before
            Assertions.assertThrows(SearchEngineClientException.class, () -> indexingHelper.sendDocuments(client, docList));

            final List<String> warnings = appender.messagesAt(Level.WARN);
            assertEquals(1, warnings.size(), warnings.toString());
            final String warning = warnings.get(0);
            assertTrue(warning.contains("url=http://test.com/002"), warning);
            assertTrue(warning.contains("id=002"), warning);
            assertTrue(warning.contains("mapper_parsing_exception"), warning);
            assertTrue(warning.contains("failed to parse field [content]"), warning);
            assertTrue(warning.contains("(caused by: illegal_state_exception)"), warning);
            assertFalse(warning.contains("SECRET-BODY-TEXT"), warning);
            assertTrue(appender.messagesAt(Level.ERROR).isEmpty());
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_sendDocuments_namesTheRejectedDocumentsInTheException() throws Exception {
        documentSizeByQuery = 0L;
        final String mappingError = "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse\"}";
        final IndexResponse.Builder indexed = new IndexResponse.Builder();
        indexed.setShardId(new ShardId("fess.update", "uuid", 0));
        indexed.setId("001");
        indexed.setVersion(1L);
        indexed.setResult(Result.CREATED);
        final BulkItemResponse[] items = new BulkItemResponse[] { failedItem(0, "002", mappingError, RestStatus.BAD_REQUEST),
                new BulkItemResponse(1, OpType.INDEX, indexed.build()), failedItem(2, "003", mappingError, RestStatus.BAD_REQUEST) };
        final SearchEngineClient client = clientReturning(new BulkResponse(items, 0L));
        ComponentUtil.register(client, "searchEngineClient");
        final DocList docList = new DocList();
        docList.add(new HashMap<>(Map.of("_id", "002", "config_id", "D01", "url", "smb://user:SECRETPW@test.com/002")));
        docList.add(new HashMap<>(Map.of("_id", "001", "config_id", "D02", "url", "http://test.com/001")));
        docList.add(new HashMap<>(Map.of("_id", "003", "config_id", "D01", "url", "http://test.com/003")));

        final SearchEngineClientException e =
                Assertions.assertThrows(SearchEngineClientException.class, () -> indexingHelper.sendDocuments(client, docList));

        assertTrue(e.getMessage().startsWith("Rejected documents: smb://test.com/002, http://test.com/003\n"), e.getMessage());
        assertFalse(e.getMessage().contains("SECRETPW"), e.getMessage());
        final List<RejectedDocument> rejected = ((BulkRejectedException) e).getRejectedDocuments();
        assertEquals(List.of("smb://user:SECRETPW@test.com/002", "http://test.com/003"),
                rejected.stream().map(RejectedDocument::url).toList());
        assertEquals(List.of("D01", "D01"), rejected.stream().map(RejectedDocument::configId).toList());
        assertTrue(rejected.get(0).reason().startsWith("status=BAD_REQUEST, type=mapper_parsing_exception, reason=failed to parse"),
                rejected.get(0).reason());
        assertFalse(((BulkRejectedException) e).isRecorded());
        assertFalse(((BulkRejectedException) e).isEngineFailure());
    }

    @Test
    public void test_sendDocuments_limitsTheRejectedDocumentsInTheException() throws Exception {
        documentSizeByQuery = 0L;
        final String mappingError = "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse\"}";
        final BulkItemResponse[] items = new BulkItemResponse[12];
        final DocList docList = new DocList();
        for (int i = 0; i < items.length; i++) {
            items[i] = failedItem(i, "id" + i, mappingError, RestStatus.BAD_REQUEST);
            docList.add(new HashMap<>(Map.of("_id", "id" + i, "config_id", "D01", "url", "http://test.com/" + i)));
        }
        final SearchEngineClient client = clientReturning(new BulkResponse(items, 0L));
        ComponentUtil.register(client, "searchEngineClient");

        final SearchEngineClientException e =
                Assertions.assertThrows(SearchEngineClientException.class, () -> indexingHelper.sendDocuments(client, docList));

        assertTrue(e.getMessage().startsWith("Rejected documents: http://test.com/0, http://test.com/1, "), e.getMessage());
        assertTrue(e.getMessage().contains("http://test.com/9 and 2 more\n"), e.getMessage());
        assertEquals(12, ((BulkRejectedException) e).getRejectedDocuments().size());
    }

    @Test
    public void test_sendDocuments_keepsFieldValuesOutOfTheLogAndTheException() throws Exception {
        documentSizeByQuery = 0L;
        final String numberError =
                "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse field [content_length] of type [long] "
                        + "in document with id '002'. Preview of field's value: 'SECRET-LENGTH'\","
                        + "\"caused_by\":{\"type\":\"illegal_argument_exception\",\"reason\":\"For input string: \\\"SECRET-LENGTH\\\"\"}}";
        final BulkItemResponse[] items = new BulkItemResponse[] { failedItem(0, "002", numberError, RestStatus.BAD_REQUEST) };
        final SearchEngineClient client = clientReturning(new BulkResponse(items, 0L));
        ComponentUtil.register(client, "searchEngineClient");
        final DocList docList = new DocList();
        docList.add(
                new HashMap<>(Map.of("_id", "002", "config_id", "W01", "url", "http://test.com/002", "content_length", "SECRET-LENGTH")));

        final LogCapturingAppender appender = LogCapturingAppender.attach(IndexingHelper.class);
        try {
            final SearchEngineClientException e =
                    Assertions.assertThrows(SearchEngineClientException.class, () -> indexingHelper.sendDocuments(client, docList));
            assertFalse(e.getMessage().contains("SECRET-LENGTH"), e.getMessage());
            assertTrue(e.getMessage().contains("failed to parse field [content_length]"), e.getMessage());
            assertTrue(e.getMessage().contains("id [002]"), e.getMessage());
            final List<String> warnings = appender.messagesAt(Level.WARN);
            assertEquals(1, warnings.size(), warnings.toString());
            assertFalse(warnings.get(0).contains("SECRET-LENGTH"), warnings.get(0));
            assertTrue(warnings.get(0).contains("failed to parse field [content_length]"), warnings.get(0));
        } finally {
            appender.detach();
        }
    }

    /**
     * Sends a document that is rejected with the given error, which is a response of OpenSearch 3.10.1, and checks
     * the warning, the message of the exception and the reason that is stored as a failure URL.
     */
    private void assertRejection(final String errorJson, final RestStatus status, final String value, final String description)
            throws Exception {
        documentSizeByQuery = 0L;
        final BulkItemResponse[] items = new BulkItemResponse[] { failedItem(0, "002", errorJson, status) };
        final SearchEngineClient client = clientReturning(new BulkResponse(items, 0L));
        ComponentUtil.register(client, "searchEngineClient");
        final DocList docList = new DocList();
        docList.add(new HashMap<>(Map.of("_id", "002", "config_id", "D01", "url", "http://test.com/002")));

        final LogCapturingAppender appender = LogCapturingAppender.attach(IndexingHelper.class);
        try {
            final BulkRejectedException e =
                    Assertions.assertThrows(BulkRejectedException.class, () -> indexingHelper.sendDocuments(client, docList));
            final List<String> warnings = appender.messagesAt(Level.WARN);
            assertEquals(1, warnings.size(), warnings.toString());
            final String reason = e.getRejectedDocuments().get(0).reason();
            assertFalse(warnings.get(0).contains(value), warnings.get(0));
            assertFalse(e.getMessage().contains(value), e.getMessage());
            assertFalse(reason.contains(value), reason);
            assertEquals("Failed to index a document: url=http://test.com/002, id=002, " + description, warnings.get(0));
            assertEquals(
                    "Rejected documents: http://test.com/002\nfailure in bulk execution:\n[0]: index [fess.update], id [002], message ["
                            + description + "]",
                    e.getMessage());
            assertEquals(description, reason);
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_sendDocuments_describesRejectionDate() throws Exception {
        assertRejection(
                "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse field [date] of type [date] in document with id 'date-url'. Preview of field's value: 'ftp://app:MARKERSECRET@files.example.com/a'\",\"caused_by\":{\"type\":\"illegal_argument_exception\",\"reason\":\"failed to parse date field [ftp://app:MARKERSECRET@files.example.com/a] with format [date_optional_time]\",\"caused_by\":{\"type\":\"date_time_parse_exception\",\"reason\":\"Text 'ftp://app:MARKERSECRET@files.example.com/a' could not be parsed at index 0\"}}}",
                RestStatus.BAD_REQUEST, "MARKERSECRET",
                "status=BAD_REQUEST, type=mapper_parsing_exception, reason=failed to parse field [date] of type [date] in document with id 'date-url'. (caused by: date_time_parse_exception)");
    }

    @Test
    public void test_sendDocuments_describesRejectionDateWithSeveralFormats() throws Exception {
        assertRejection(
                "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse field [date_def] of type [date] in document with id 'date-default'. Preview of field's value: 'ftp://app:MARKERSECRET@files.example.com/a'\",\"caused_by\":{\"type\":\"illegal_argument_exception\",\"reason\":\"failed to parse date field [ftp://app:MARKERSECRET@files.example.com/a] with format [strict_date_optional_time||epoch_millis]\",\"caused_by\":{\"type\":\"date_time_parse_exception\",\"reason\":\"Failed to parse with all enclosed parsers\"}}}",
                RestStatus.BAD_REQUEST, "MARKERSECRET",
                "status=BAD_REQUEST, type=mapper_parsing_exception, reason=failed to parse field [date_def] of type [date] in document with id 'date-default'. (caused by: date_time_parse_exception)");
    }

    @Test
    public void test_sendDocuments_describesRejectionNumberOutOfRange() throws Exception {
        assertRejection(
                "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse field [int] of type [integer] in document with id 'int-range-str'. Preview of field's value: '99999999999'\",\"caused_by\":{\"type\":\"illegal_argument_exception\",\"reason\":\"Value [99999999999] is out of range for an integer\"}}",
                RestStatus.BAD_REQUEST, "99999999999",
                "status=BAD_REQUEST, type=mapper_parsing_exception, reason=failed to parse field [int] of type [integer] in document with id 'int-range-str'. (caused by: illegal_argument_exception)");
    }

    @Test
    public void test_sendDocuments_describesRejectionNumberOutOfRangeOfTheParser() throws Exception {
        assertRejection(
                "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse field [int] of type [integer] in document with id 'int-range'. Preview of field's value: '99999999999'\",\"caused_by\":{\"type\":\"input_coercion_exception\",\"reason\":\"Numeric value (99999999999) out of range of `int` (-2147483648 - 2147483647)\\n at [Source: REDACTED (`StreamReadFeature.INCLUDE_SOURCE_IN_LOCATION` disabled); byte offset: #19]\",\"caused_by\":{\"type\":\"input_coercion_exception\",\"reason\":\"Numeric value (99999999999) out of range of `int` (-2147483648 - 2147483647)\\n at [Source: REDACTED (`StreamReadFeature.INCLUDE_SOURCE_IN_LOCATION` disabled); byte offset: #19]\"}}}",
                RestStatus.BAD_REQUEST, "99999999999",
                "status=BAD_REQUEST, type=mapper_parsing_exception, reason=failed to parse field [int] of type [integer] in document with id 'int-range'. (caused by: input_coercion_exception)");
    }

    @Test
    public void test_sendDocuments_describesRejectionValueThatLooksLikeThePreview() throws Exception {
        assertRejection(
                "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse field [long] of type [long] in document with id 'long-quote'. Preview of field's value: 'x']] Preview of field's value: MARKERSECRET'\",\"caused_by\":{\"type\":\"illegal_argument_exception\",\"reason\":\"For input string: \\\"x']] Preview of field's value: MARKERSECRET\\\"\"}}",
                RestStatus.BAD_REQUEST, "MARKERSECRET",
                "status=BAD_REQUEST, type=mapper_parsing_exception, reason=failed to parse field [long] of type [long] in document with id 'long-quote'. (caused by: illegal_argument_exception)");
    }

    @Test
    public void test_sendDocuments_describesRejectionIp() throws Exception {
        assertRejection(
                "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse field [ip] of type [ip] in document with id 'ip'. Preview of field's value: 'MARKERSECRET'\",\"caused_by\":{\"type\":\"illegal_argument_exception\",\"reason\":\"'MARKERSECRET' is not an IP string literal.\"}}",
                RestStatus.BAD_REQUEST, "MARKERSECRET",
                "status=BAD_REQUEST, type=mapper_parsing_exception, reason=failed to parse field [ip] of type [ip] in document with id 'ip'. (caused by: illegal_argument_exception)");
    }

    @Test
    public void test_sendDocuments_describesRejectionBoolean() throws Exception {
        assertRejection(
                "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse field [bool] of type [boolean] in document with id 'bool'. Preview of field's value: 'MARKERSECRET'\",\"caused_by\":{\"type\":\"illegal_argument_exception\",\"reason\":\"Failed to parse value [MARKERSECRET] as only [true] or [false] are allowed.\"}}",
                RestStatus.BAD_REQUEST, "MARKERSECRET",
                "status=BAD_REQUEST, type=mapper_parsing_exception, reason=failed to parse field [bool] of type [boolean] in document with id 'bool'. (caused by: illegal_argument_exception)");
    }

    @Test
    public void test_sendDocuments_describesRejectionGeoPoint() throws Exception {
        assertRejection(
                "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse field [geo] of type [geo_point]\",\"caused_by\":{\"type\":\"parse_exception\",\"reason\":\"unsupported symbol [M] in geohash [MARKERSECRET]\",\"caused_by\":{\"type\":\"illegal_argument_exception\",\"reason\":\"unsupported symbol [M] in geohash [MARKERSECRET]\"}}}",
                RestStatus.BAD_REQUEST, "MARKERSECRET",
                "status=BAD_REQUEST, type=mapper_parsing_exception, reason=failed to parse field [geo] of type [geo_point] (caused by: illegal_argument_exception)");
    }

    @Test
    public void test_sendDocuments_describesRejectionDateRange() throws Exception {
        assertRejection(
                "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse field [drange] of type [date_range] in document with id 'drange'. Preview of field's value: 'MARKERSECRET'\",\"caused_by\":{\"type\":\"parse_exception\",\"reason\":\"failed to parse date field [MARKERSECRET] with format [strict_date_optional_time||epoch_millis]: [failed to parse date field [MARKERSECRET] with format [strict_date_optional_time||epoch_millis]]\",\"caused_by\":{\"type\":\"illegal_argument_exception\",\"reason\":\"failed to parse date field [MARKERSECRET] with format [strict_date_optional_time||epoch_millis]\",\"caused_by\":{\"type\":\"date_time_parse_exception\",\"reason\":\"Failed to parse with all enclosed parsers\"}}}}",
                RestStatus.BAD_REQUEST, "MARKERSECRET",
                "status=BAD_REQUEST, type=mapper_parsing_exception, reason=failed to parse field [drange] of type [date_range] in document with id 'drange'. (caused by: date_time_parse_exception)");
    }

    @Test
    public void test_sendDocuments_describesRejectionCompletion() throws Exception {
        assertRejection(
                "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse\",\"caused_by\":{\"type\":\"illegal_argument_exception\",\"reason\":\"weight must be an integer, but was [MARKERSECRET]\"}}",
                RestStatus.BAD_REQUEST, "MARKERSECRET",
                "status=BAD_REQUEST, type=mapper_parsing_exception, reason=failed to parse (caused by: illegal_argument_exception)");
    }

    @Test
    public void test_sendDocuments_describesRejectionVectorDimension() throws Exception {
        assertRejection(
                "{\"type\":\"mapper_parsing_exception\",\"reason\":\"failed to parse field [vec] of type [knn_vector] in document with id 'vec-dim'. Preview of field's value: 'null'\",\"caused_by\":{\"type\":\"illegal_argument_exception\",\"reason\":\"Vector dimension mismatch. Expected: 3, Given: 2\"}}",
                RestStatus.BAD_REQUEST, "Preview of",
                "status=BAD_REQUEST, type=mapper_parsing_exception, reason=failed to parse field [vec] of type [knn_vector] in document with id 'vec-dim'. (caused by: illegal_argument_exception)");
    }

    @Test
    public void test_sendDocuments_describesRejectionImmenseTerm() throws Exception {
        assertRejection(
                "{\"type\":\"illegal_argument_exception\",\"reason\":\"Document contains at least one immense term in field=\\\"kw\\\" (whose UTF8 encoding is longer than the max length 32766), all of which were skipped.  Please correct the analyzer to not produce such terms.  The prefix of the first immense term is: '[77, 65, 82, 75, 69, 82, 83, 69, 67, 82, 69, 84, 77, 65, 82, 75, 69, 82, 83, 69, 67, 82, 69, 84, 77, 65, 82, 75, 69, 82]...', original message: bytes can be at most 32766 in length; got 48000\",\"caused_by\":{\"type\":\"max_bytes_length_exceeded_exception\",\"reason\":\"bytes can be at most 32766 in length; got 48000\"}}",
                RestStatus.BAD_REQUEST, "77, 65, 82",
                "status=BAD_REQUEST, type=illegal_argument_exception, reason=Document contains at least one immense term in field=\"kw\" (whose UTF8 encoding is longer than the max length 32766), all of which were skipped.  Please correct the analyzer to not produce such terms. (caused by: max_bytes_length_exceeded_exception)");
    }

    @Test
    public void test_sendDocuments_describesRejectionIngestDateProcessor() throws Exception {
        assertRejection(
                "{\"type\":\"illegal_argument_exception\",\"reason\":\"unable to parse date [MARKERSECRET%zz]\",\"caused_by\":{\"type\":\"illegal_argument_exception\",\"reason\":\"failed to parse date field [MARKERSECRET%zz] with format [iso8601]\",\"caused_by\":{\"type\":\"date_time_parse_exception\",\"reason\":\"Text 'MARKERSECRET%zz' could not be parsed at index 0\"}}}",
                RestStatus.BAD_REQUEST, "MARKERSECRET",
                "status=BAD_REQUEST, type=illegal_argument_exception, reason=<omitted> (caused by: date_time_parse_exception)");
    }

    @Test
    public void test_sendDocuments_describesRejectionIngestFailProcessor() throws Exception {
        assertRejection("{\"type\":\"fail_processor_exception\",\"reason\":\"rejected MARKERSECRET%zz\"}", RestStatus.INTERNAL_SERVER_ERROR,
                "MARKERSECRET", "status=INTERNAL_SERVER_ERROR, type=fail_processor_exception, reason=<omitted>");
    }

    @Test
    public void test_sendDocuments_describesRejectionStrictMapping() throws Exception {
        assertRejection(
                "{\"type\":\"strict_dynamic_mapping_exception\",\"reason\":\"mapping set to strict, dynamic introduction of [extra] within [strict] is not allowed\"}",
                RestStatus.BAD_REQUEST, "MARKERSECRET",
                "status=BAD_REQUEST, type=strict_dynamic_mapping_exception, reason=mapping set to strict, dynamic introduction of [extra] within [strict] is not allowed");
    }

    @Test
    public void test_sendDocuments_describesRejectionWriteBlock() throws Exception {
        assertRejection(
                "{\"type\":\"cluster_block_exception\",\"reason\":\"index [fess.update] blocked by: [FORBIDDEN/8/index write (api)];\"}",
                RestStatus.FORBIDDEN, "SECRET",
                "status=FORBIDDEN, type=cluster_block_exception, reason=index [fess.update] blocked by: [FORBIDDEN/8/index write (api)];");
    }

    @Test
    public void test_sendDocuments_appliesTagsBeforeAddAll() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isUserTagEnabled() {
                return true;
            }

            @Override
            public boolean isThumbnailCrawlerEnabled() {
                return false;
            }

            @Override
            public String getIndexDocumentUpdateIndex() {
                return "fess.update";
            }

            @Override
            public String getIndexFieldConfigId() {
                return "config_id";
            }

            @Override
            public String getIndexFieldUrl() {
                return "url";
            }

            @Override
            public String getIndexFieldId() {
                return "_id";
            }

            @Override
            public String getIndexFieldDocId() {
                return "doc_id";
            }
        });
        final List<Map<String, Object>> applied = new ArrayList<>();
        ComponentUtil.register(new TagTypeHelper() {
            @Override
            public void applyTags(final List<Map<String, Object>> docList) {
                applied.addAll(docList);
                docList.forEach(d -> d.put("tag", new String[] { "t1" }));
            }
        }, "tagTypeHelper");
        final List<Object> tagsAtAddAll = new ArrayList<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public BulkResponse addAll(final String index, final List<Map<String, Object>> docList,
                    final BiConsumer<Map<String, Object>, IndexRequestBuilder> options) {
                docList.forEach(d -> tagsAtAddAll.add(d.get("tag")));
                return new BulkResponse(new BulkItemResponse[0], 0L);
            }

            @Override
            public List<Map<String, Object>> getDocumentList(final String index, final SearchCondition<SearchRequestBuilder> condition) {
                return Collections.emptyList();
            }
        };
        ComponentUtil.register(client, "searchEngineClient");
        final DocList docList = new DocList();
        docList.add(new HashMap<>(Map.of("_id", "001", "url", "http://test.com/001")));
        indexingHelper.sendDocuments(client, docList);
        assertEquals(1, applied.size());
        assertEquals(1, tagsAtAddAll.size());
        assertNotNull(tagsAtAddAll.get(0));
    }

    @Test
    public void test_deleteOldDocuments_logDropsUrlUserInfo() {
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public List<Map<String, Object>> getDocumentList(final String index, final SearchCondition<SearchRequestBuilder> condition) {
                return new ArrayList<>();
            }
        };
        ComponentUtil.register(client, "searchEngineClient");
        documentSizeByQuery = 0L;
        final DocList docList = new DocList();
        docList.add(new HashMap<>(Map.of(//
                "_id", "001", //
                "config_id", "W01", //
                "doc_id", "1", //
                "url", "http://crawluser:s3cretpw@test.com/001"//
        )));

        final LogCapturingAppender appender = LogCapturingAppender.attach(IndexingHelper.class);
        try {
            assertEquals(0, indexingHelper.deleteOldDocuments(client, docList));
            final String messages = appender.messagesAt(Level.DEBUG).toString();
            assertTrue(messages.contains("http://test.com/001"), messages);
            assertFalse(messages.contains("s3cretpw"), messages);
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_deleteOldDocuments() {
        documentSizeByQuery = 0L;
        final List<String> deletedDocIdList = new ArrayList<>();
        final List<Map<String, Object>> oldDocList = new ArrayList<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public List<Map<String, Object>> getDocumentList(final String index, final SearchCondition<SearchRequestBuilder> condition) {
                return oldDocList;
            }

            @Override
            public long deleteByQuery(final String index, final QueryBuilder queryBuilder) {
                if (queryBuilder instanceof final TermsQueryBuilder termsQueryBuilder) {
                    termsQueryBuilder.values().stream().forEach(o -> deletedDocIdList.add(o.toString()));
                }
                return deletedDocIdList.size();
            }
        };
        ComponentUtil.register(client, "searchEngineClient");
        final DocList docList = new DocList();
        assertEquals(0, indexingHelper.deleteOldDocuments(client, docList));
        assertEquals(0, docList.size());
        assertEquals(0, deletedDocIdList.size());

        docList.clear();
        deletedDocIdList.clear();
        docList.add(new HashMap<>(Map.of(//
                "config_id", "W01", //
                "doc_id", "1", //
                "url", "http://test.com/001"//
        )));
        documentSizeByQuery = oldDocList.size();
        assertEquals(0, indexingHelper.deleteOldDocuments(client, docList));
        assertEquals(1, docList.size());
        assertEquals(0, deletedDocIdList.size());

        docList.clear();
        deletedDocIdList.clear();
        docList.add(new HashMap<>(Map.of(//
                "_id", "001", //
                "doc_id", "1", //
                "url", "http://test.com/001"//
        )));
        documentSizeByQuery = oldDocList.size();
        assertEquals(0, indexingHelper.deleteOldDocuments(client, docList));
        assertEquals(1, docList.size());
        assertEquals(0, deletedDocIdList.size());

        docList.clear();
        deletedDocIdList.clear();
        docList.add(new HashMap<>(Map.of(//
                "_id", "001", //
                "config_id", "W01", //
                "doc_id", "1", //
                "url", "http://test.com/001"//
        )));
        documentSizeByQuery = oldDocList.size();
        assertEquals(0, indexingHelper.deleteOldDocuments(client, docList));
        assertEquals(1, docList.size());
        assertEquals(0, deletedDocIdList.size());

        deletedDocIdList.clear();
        oldDocList.add(new HashMap<>(Map.of(//
                "_id", "001", // same id
                "config_id", "W01", //
                "doc_id", "1", //
                "url", "http://test.com/001"//
        )));
        documentSizeByQuery = oldDocList.size();
        assertEquals(0, indexingHelper.deleteOldDocuments(client, docList));
        assertEquals(1, docList.size());
        assertEquals(0, deletedDocIdList.size());

        deletedDocIdList.clear();
        oldDocList.clear();
        oldDocList.add(new HashMap<>(Map.of(//
                "_id", "001_OLD", // same id
                "config_id", "W01", //
                "doc_id", "1", //
                "url", "http://test.com/001"//
        )));
        documentSizeByQuery = oldDocList.size();
        assertEquals(1, indexingHelper.deleteOldDocuments(client, docList));
        assertEquals(1, docList.size());
        assertEquals(1, deletedDocIdList.size());
        assertEquals("1", deletedDocIdList.get(0));
    }

    @Test
    public void test_updateDocument() {
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public boolean update(final String index, final String id, final String field, final Object value) {
                resultMap.put("index", index);
                resultMap.put("id", id);
                resultMap.put("field", field);
                resultMap.put("value", value.toString());
                return true;
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final String id = "001";
        final String field = "content";
        final String value = "test";

        assertTrue(indexingHelper.updateDocument(client, id, field, value));
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals(id, resultMap.get("id"));
        assertEquals(field, resultMap.get("field"));
        assertEquals(value, resultMap.get("value"));
    }

    @Test
    public void test_deleteDocument() {
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public boolean delete(final String index, final String id) {
                resultMap.put("index", index);
                resultMap.put("id", id);
                return true;
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final String id = "001";

        assertTrue(indexingHelper.deleteDocument(client, id));
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals(id, resultMap.get("id"));
    }

    @Test
    public void test_deleteDocumentByUrl() {
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public long deleteByQuery(final String index, final QueryBuilder queryBuilder) {
                if (queryBuilder instanceof final TermQueryBuilder termQueryBuilder) {
                    resultMap.put("index", index);
                    resultMap.put("url", termQueryBuilder.value().toString());
                    return 1;
                }
                return 0;
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final String url = "http://test.com/";

        assertEquals(1, indexingHelper.deleteDocumentByUrl(client, url));
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals(url, resultMap.get("url"));
    }

    @Test
    public void test_deleteDocumentsByDocId() {
        final Map<String, Object> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public long deleteByQuery(final String index, final QueryBuilder queryBuilder) {
                if (queryBuilder instanceof final TermsQueryBuilder termsQueryBuilder) {
                    resultMap.put("index", index);
                    resultMap.put("ids", termsQueryBuilder.values().stream().map(Object::toString).collect(Collectors.toList()));
                    return 1;
                }
                return 0;
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final List<String> docList = new ArrayList<>();

        indexingHelper.deleteDocumentsByDocId(client, docList);
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals(0, ((List<String>) resultMap.get("ids")).size());

        docList.add("001");
        indexingHelper.deleteDocumentsByDocId(client, docList);
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals(1, ((List<String>) resultMap.get("ids")).size());
        assertEquals("001", ((List<String>) resultMap.get("ids")).get(0));
    }

    @Test
    public void test_deleteDocumentByQuery() {
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public long deleteByQuery(final String index, final QueryBuilder queryBuilder) {
                if (queryBuilder instanceof final TermQueryBuilder termQueryBuilder) {
                    resultMap.put("index", index);
                    resultMap.put("url", termQueryBuilder.value().toString());
                    return 1;
                }
                return 0;
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final String url = "http://test.com/";

        assertEquals(1, indexingHelper.deleteDocumentByQuery(client, QueryBuilders.termQuery("fess.update", url)));
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals(url, resultMap.get("url"));
    }

    @Test
    public void test_getDocument() {
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {

            @Override
            public OptionalEntity<Map<String, Object>> getDocument(final String index,
                    final SearchCondition<SearchRequestBuilder> condition) {
                final SearchRequestBuilder builder = new SearchRequestBuilder(this, SearchAction.INSTANCE);
                condition.build(builder);
                resultMap.put("index", index);
                resultMap.put("query", builder.toString());
                return OptionalEntity.of(Map.of("_id", "001", "title", "test1", "content", "test2"));
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final Map<String, Object> document = indexingHelper.getDocument(client, "001", new String[] { "title", "content" });
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals("{\"query\":{\"ids\":{\"values\":[\"001\"],\"boost\":1.0}},\"_source\":{\"includes\":[\"title\",\"content\"]}}",
                resultMap.get("query"));
        assertEquals(3, document.size());
    }

    @Test
    public void test_getDocumentListByPrefixId() {
        documentSizeByQuery = 1L;
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public List<Map<String, Object>> getDocumentList(final String index, final SearchCondition<SearchRequestBuilder> condition) {
                final SearchRequestBuilder builder = new SearchRequestBuilder(this, SearchAction.INSTANCE);
                condition.build(builder);
                resultMap.put("index", index);
                resultMap.put("query", builder.toString());
                final List<Map<String, Object>> docList = new ArrayList<>();
                docList.add(Map.of("_id", "001", "title", "test1", "content", "test2"));
                return docList;
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final List<Map<String, Object>> documents =
                indexingHelper.getDocumentListByPrefixId(client, "001", new String[] { "title", "content" });
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals(
                "{\"size\":1,\"query\":{\"prefix\":{\"_id\":{\"value\":\"001\",\"boost\":1.0}}},\"_source\":{\"includes\":[\"title\",\"content\"]}}",
                resultMap.get("query"));
        assertEquals(1, documents.size());
    }

    @Test
    public void test_deleteChildDocument() {
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public long deleteByQuery(final String index, final QueryBuilder queryBuilder) {
                if (queryBuilder instanceof final TermQueryBuilder termQueryBuilder) {
                    resultMap.put("index", index);
                    resultMap.put("id", termQueryBuilder.value().toString());
                    resultMap.put("field", termQueryBuilder.fieldName());
                    return 1;
                }
                return 0;
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final String id = "001";

        assertEquals(1, indexingHelper.deleteChildDocument(client, id));
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals(id, resultMap.get("id"));
        assertEquals("parent_id", resultMap.get("field"));
    }

    @Test
    public void test_getChildDocumentList() {
        documentSizeByQuery = 1L;
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public List<Map<String, Object>> getDocumentList(final String index, final SearchCondition<SearchRequestBuilder> condition) {
                final SearchRequestBuilder builder = new SearchRequestBuilder(this, SearchAction.INSTANCE);
                condition.build(builder);
                resultMap.put("index", index);
                resultMap.put("query", builder.toString());
                final List<Map<String, Object>> docList = new ArrayList<>();
                docList.add(Map.of("_id", "001", "title", "test1", "content", "test2"));
                return docList;
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final List<Map<String, Object>> documents = indexingHelper.getChildDocumentList(client, "001", new String[] { "title", "content" });
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals(
                "{\"size\":1,\"query\":{\"term\":{\"parent_id\":{\"value\":\"001\",\"boost\":1.0}}},\"_source\":{\"includes\":[\"title\",\"content\"]}}",
                resultMap.get("query"));
        assertEquals(1, documents.size());
    }

    @Test
    public void test_getDocumentListByQuery() {
        documentSizeByQuery = 1L;
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public List<Map<String, Object>> getDocumentList(final String index, final SearchCondition<SearchRequestBuilder> condition) {
                final SearchRequestBuilder builder = new SearchRequestBuilder(this, SearchAction.INSTANCE);
                condition.build(builder);
                resultMap.put("index", index);
                resultMap.put("query", builder.toString());
                final List<Map<String, Object>> docList = new ArrayList<>();
                docList.add(Map.of("_id", "001", "title", "test1", "content", "test2"));
                return docList;
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final List<Map<String, Object>> documents =
                indexingHelper.getDocumentListByQuery(client, QueryBuilders.idsQuery().addIds("001"), new String[] { "title", "content" });
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals(
                "{\"size\":1,\"query\":{\"ids\":{\"values\":[\"001\"],\"boost\":1.0}},\"_source\":{\"includes\":[\"title\",\"content\"]}}",
                resultMap.get("query"));
        assertEquals(1, documents.size());
    }

    @Test
    public void test_deleteBySessionId() {
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public long deleteByQuery(final String index, final QueryBuilder queryBuilder) {
                if (queryBuilder instanceof final TermQueryBuilder termQueryBuilder) {
                    resultMap.put("index", index);
                    resultMap.put("field", termQueryBuilder.fieldName());
                    resultMap.put("value", termQueryBuilder.value().toString());
                    return 1;
                }
                return 0;
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final String sessionId = "session1";

        assertEquals(1, indexingHelper.deleteBySessionId(sessionId));
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals("segment", resultMap.get("field"));
        assertEquals(sessionId, resultMap.get("value"));
    }

    @Test
    public void test_deleteByConfigId() {
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public long deleteByQuery(final String index, final QueryBuilder queryBuilder) {
                if (queryBuilder instanceof final TermQueryBuilder termQueryBuilder) {
                    resultMap.put("index", index);
                    resultMap.put("field", termQueryBuilder.fieldName());
                    resultMap.put("value", termQueryBuilder.value().toString());
                    return 1;
                }
                return 0;
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final String configId = "W01";

        assertEquals(1, indexingHelper.deleteByConfigId(configId));
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals("config_id", resultMap.get("field"));
        assertEquals(configId, resultMap.get("value"));
    }

    @Test
    public void test_deleteByVirtualHost() {
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public long deleteByQuery(final String index, final QueryBuilder queryBuilder) {
                if (queryBuilder instanceof final TermQueryBuilder termQueryBuilder) {
                    resultMap.put("index", index);
                    resultMap.put("field", termQueryBuilder.fieldName());
                    resultMap.put("value", termQueryBuilder.value().toString());
                    return 1;
                }
                return 0;
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final String virtualHost = "aaa";

        assertEquals(1, indexingHelper.deleteByVirtualHost(virtualHost));
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals("virtual_host", resultMap.get("field"));
        assertEquals(virtualHost, resultMap.get("value"));
    }

    @Test
    public void test_calculateDocumentSize() {
        assertEquals(0, indexingHelper.calculateDocumentSize(Collections.emptyMap()));
        assertEquals(118, indexingHelper.calculateDocumentSize(Map.of("id", "test")));
        assertEquals(249, indexingHelper.calculateDocumentSize(Map.of("id", "test", "url", "http://test.com/")));
    }

    @Test
    public void test_setMaxRetryCount() {
        indexingHelper.setMaxRetryCount(10);
        assertEquals(10, indexingHelper.maxRetryCount);

        indexingHelper.setMaxRetryCount(0);
        assertEquals(0, indexingHelper.maxRetryCount);
    }

    @Test
    public void test_setDefaultRowSize() {
        indexingHelper.setDefaultRowSize(50);
        assertEquals(50, indexingHelper.defaultRowSize);

        indexingHelper.setDefaultRowSize(1000);
        assertEquals(1000, indexingHelper.defaultRowSize);
    }

    @Test
    public void test_setRequestInterval() {
        indexingHelper.setRequestInterval(1000L);
        assertEquals(1000L, indexingHelper.requestInterval);

        indexingHelper.setRequestInterval(0L);
        assertEquals(0L, indexingHelper.requestInterval);
    }

    @Test
    public void test_deleteBySessionId_withClient() {
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public long deleteByQuery(final String index, final QueryBuilder queryBuilder) {
                if (queryBuilder instanceof final TermQueryBuilder termQueryBuilder) {
                    resultMap.put("index", index);
                    resultMap.put("field", termQueryBuilder.fieldName());
                    resultMap.put("value", termQueryBuilder.value().toString());
                    return 1;
                }
                return 0;
            }
        };

        final String sessionId = "session1";
        final String index = "test.index";

        assertEquals(1, indexingHelper.deleteBySessionId(client, index, sessionId));
        assertEquals(index, resultMap.get("index"));
        assertEquals("segment", resultMap.get("field"));
        assertEquals(sessionId, resultMap.get("value"));
    }

    @Test
    public void test_deleteByConfigId_withClient() {
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public long deleteByQuery(final String index, final QueryBuilder queryBuilder) {
                if (queryBuilder instanceof final TermQueryBuilder termQueryBuilder) {
                    resultMap.put("index", index);
                    resultMap.put("field", termQueryBuilder.fieldName());
                    resultMap.put("value", termQueryBuilder.value().toString());
                    return 1;
                }
                return 0;
            }
        };

        final String configId = "W01";
        final String index = "test.index";

        assertEquals(1, indexingHelper.deleteByConfigId(client, index, configId));
        assertEquals(index, resultMap.get("index"));
        assertEquals("config_id", resultMap.get("field"));
        assertEquals(configId, resultMap.get("value"));
    }

    @Test
    public void test_deleteByVirtualHost_withClient() {
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public long deleteByQuery(final String index, final QueryBuilder queryBuilder) {
                if (queryBuilder instanceof final TermQueryBuilder termQueryBuilder) {
                    resultMap.put("index", index);
                    resultMap.put("field", termQueryBuilder.fieldName());
                    resultMap.put("value", termQueryBuilder.value().toString());
                    return 1;
                }
                return 0;
            }
        };

        final String virtualHost = "aaa";
        final String index = "test.index";

        assertEquals(1, indexingHelper.deleteByVirtualHost(client, index, virtualHost));
        assertEquals(index, resultMap.get("index"));
        assertEquals("virtual_host", resultMap.get("field"));
        assertEquals(virtualHost, resultMap.get("value"));
    }

    @Test
    public void test_getDocument_notFound() {
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public OptionalEntity<Map<String, Object>> getDocument(final String index,
                    final SearchCondition<SearchRequestBuilder> condition) {
                return OptionalEntity.empty();
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final Map<String, Object> document = indexingHelper.getDocument(client, "999", new String[] { "title" });
        assertNull(document);
    }

    @Test
    public void test_getDocumentListByQuery_withNullFields() {
        documentSizeByQuery = 1L;
        final Map<String, String> resultMap = new HashMap<>();
        final SearchEngineClient client = new SearchEngineClient() {
            @Override
            public List<Map<String, Object>> getDocumentList(final String index, final SearchCondition<SearchRequestBuilder> condition) {
                final SearchRequestBuilder builder = new SearchRequestBuilder(this, SearchAction.INSTANCE);
                condition.build(builder);
                resultMap.put("index", index);
                resultMap.put("query", builder.toString());
                final List<Map<String, Object>> docList = new ArrayList<>();
                docList.add(Map.of("_id", "001", "title", "test1", "content", "test2"));
                return docList;
            }
        };
        ComponentUtil.register(client, "searchEngineClient");

        final List<Map<String, Object>> documents = indexingHelper.getDocumentListByQuery(client, QueryBuilders.matchAllQuery(), null);
        assertEquals("fess.update", resultMap.get("index"));
        assertEquals("{\"size\":1,\"query\":{\"match_all\":{\"boost\":1.0}}}", resultMap.get("query"));
        assertEquals(1, documents.size());
    }

    @Test
    public void test_calculateDocumentSize_withNullValue() {
        final Map<String, Object> docMap = new HashMap<>();
        docMap.put("id", "test");
        docMap.put("nullField", null);

        long size = indexingHelper.calculateDocumentSize(docMap);
        assertTrue(size > 0);
    }

    @Test
    public void test_sendDocuments_rejectionByTheEngine() throws Exception {
        documentSizeByQuery = 0L;
        final BulkItemResponse[] items = new BulkItemResponse[] { failedItem(0, "001",
                "{\"type\":\"unavailable_shards_exception\",\"reason\":\"not active\"}", RestStatus.SERVICE_UNAVAILABLE) };
        final SearchEngineClient client = clientReturning(new BulkResponse(items, 0L));
        ComponentUtil.register(client, "searchEngineClient");
        final DocList docList = new DocList();
        docList.add(new HashMap<>(Map.of("_id", "001", "config_id", "W01", "url", "http://test.com/001")));

        final BulkRejectedException e =
                Assertions.assertThrows(BulkRejectedException.class, () -> indexingHelper.sendDocuments(client, docList));

        assertTrue(e.isEngineFailure());
    }
}
