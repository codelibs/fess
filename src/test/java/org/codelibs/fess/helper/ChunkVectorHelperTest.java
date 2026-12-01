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

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

import org.codelibs.fess.Constants;
import org.codelibs.fess.embedding.EmbeddingException;
import org.codelibs.fess.embedding.RetryableEmbeddingException;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.client.SearchEngineClientException;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.codelibs.fesen.opensearch.action.search.SearchAction;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fesen.opensearch.cluster.metadata.MappingMetadata;
import org.codelibs.fesen.opensearch.index.query.IdsQueryBuilder;
import org.codelibs.fesen.opensearch.index.seqno.SequenceNumbers;
import org.codelibs.fesen.opensearch.search.builder.SearchSourceBuilder;

public class ChunkVectorHelperTest extends UnitFessTestCase {

    private CapturingSearchEngineClient searchEngineClient;
    private TestableChunkVectorHelper helper;

    @Override
    protected boolean isUseOneTimeContainer() {
        // Several tests in this class (including the max_documents_per_run unlimited-default tests
        // below) write real system properties via ComponentUtil.getFessConfig().setSystemProperty();
        // systemProperties is a JVM-lifetime singleton, so reusing a cached container across test
        // methods would leak configuration between tests order-dependently.
        return true;
    }

    @Override
    public void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        searchEngineClient = new CapturingSearchEngineClient();
        ComponentUtil.register(searchEngineClient, "searchEngineClient");
        final LanguageHelper languageHelper = new LanguageHelper();
        languageHelper.langFields = new String[] { "title", "content" };
        languageHelper.supportedLanguages = new String[] { "ja", "en" };
        ComponentUtil.register(languageHelper, "languageHelper");
        helper = new TestableChunkVectorHelper();
    }

    @Override
    public void tearDown(final TestInfo testInfo) throws Exception {
        // The max-chunks cap tests set this real system property (getMaxChunksPerDocument() reads it
        // through the shared DynamicProperties, not a test-double seam); clear it so it never leaks
        // into another test in this class run.
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        if (fessConfig != null) {
            fessConfig.setSystemProperty(ChunkVectorHelper.MAX_CHUNKS_PER_DOCUMENT_PROPERTY, null);
            fessConfig.setSystemProperty("content_chunker.job.retry_failed", null);
        }
        super.tearDown(testInfo);
    }

    // ===================================================================================
    //                                                      checkDimensionConsistency (Fix 1: write side)
    //                                                      ================================================

    @Test
    public void test_checkDimensionConsistency_disabled_returnsTrue() {
        helper.setTestEnabled(false);
        helper.testLiveDimension = 384; // even a live mismatch must not matter while disabled
        helper.setTestDimension("768");
        assertTrue(helper.checkDimensionConsistency(), "disabled content chunking must never block a job run");
    }

    @Test
    public void test_checkDimensionConsistency_dimensionUnset_returnsTrue() {
        helper.setTestEnabled(true);
        helper.setTestDimension(null);
        helper.testLiveDimension = 384;
        assertTrue(helper.checkDimensionConsistency(), "an unset configured dimension must fail open, not block the run");
    }

    @Test
    public void test_checkDimensionConsistency_invalidConfiguredDimension_returnsTrue() {
        helper.setTestEnabled(true);
        helper.setTestDimension("not-a-number");
        helper.testLiveDimension = 384;
        assertTrue(helper.checkDimensionConsistency(), "an unparsable configured dimension must fail open, not block the run");
    }

    @Test
    public void test_checkDimensionConsistency_mappingNotYetCreated_returnsTrue() {
        helper.setTestEnabled(true);
        helper.setTestDimension("768");
        helper.testLiveDimension = null; // no content_chunk_vector mapping exists yet
        assertTrue(helper.checkDimensionConsistency(), "no live mapping to compare against must fail open");
    }

    @Test
    public void test_checkDimensionConsistency_readbackFails_returnsTrue() {
        helper.setTestEnabled(true);
        helper.setTestDimension("768");
        helper.testReadLiveMappingDimensionFailure = new RuntimeException("cluster unreachable");
        assertTrue(helper.checkDimensionConsistency(), "a failed mapping readback must fail open, not block the run");
    }

    @Test
    public void test_checkDimensionConsistency_dimensionsMatch_returnsTrue() {
        helper.setTestEnabled(true);
        helper.setTestDimension("768");
        helper.testLiveDimension = 768;
        assertTrue(helper.checkDimensionConsistency(), "matching dimensions must let the job proceed");
    }

    @Test
    public void test_checkDimensionConsistency_dimensionsMismatch_returnsFalse() {
        helper.setTestEnabled(true);
        helper.setTestDimension("768");
        helper.testLiveDimension = 384;
        assertFalse(helper.checkDimensionConsistency(),
                "a confirmed mismatch between the configured and live-mapping dimension must block the run");
    }

    @Test
    public void test_extractDimension_navigatesRealMappingMetadataStructure() {
        // A real MappingMetadata (built via OpenSearch's own String/Map constructor, not a mock)
        // so this pins the JSON-navigation logic against the actual shape getSourceAsMap() returns,
        // not just an assumed one.
        final Map<String, Object> vectorSubField = new HashMap<>();
        vectorSubField.put("type", "knn_vector");
        vectorSubField.put("dimension", 768);
        final Map<String, Object> vectorFieldProperties = new HashMap<>();
        vectorFieldProperties.put(ChunkVectorHelper.VECTOR_SUBFIELD, vectorSubField);
        final Map<String, Object> vectorField = new HashMap<>();
        vectorField.put("type", "nested");
        vectorField.put("properties", vectorFieldProperties);
        final Map<String, Object> properties = new HashMap<>();
        properties.put(Constants.CONTENT_CHUNK_VECTOR_FIELD, vectorField);
        properties.put("content", Map.of("type", "text"));
        final Map<String, Object> source = new HashMap<>();
        source.put("properties", properties);

        final MappingMetadata metadata = new MappingMetadata("_doc", source);

        assertEquals(Integer.valueOf(768), helper.extractDimension(metadata));
    }

    @Test
    public void test_extractDimension_noContentChunkVectorField_returnsNull() {
        final Map<String, Object> properties = new HashMap<>();
        properties.put("content", Map.of("type", "text"));
        final Map<String, Object> source = new HashMap<>();
        source.put("properties", properties);

        final MappingMetadata metadata = new MappingMetadata("_doc", source);

        assertNull(helper.extractDimension(metadata), "a mapping without content_chunk_vector must yield null, not throw");
    }

    @Test
    public void test_extractDimension_nullMetadata_returnsNull() {
        assertNull(helper.extractDimension(null));
    }

    @Test
    public void test_processDocument_documentNotFound_returnsFalse() {
        searchEngineClient.documentToReturn = null;
        assertFalse(helper.processDocument("missing-id"), "should return false when the document is not found");
        assertEquals(0, searchEngineClient.storeCallCount);
    }

    // ===================================================================================
    //                                        terminal "skipped" status for un-chunkable / over-cap docs
    //                                        ================================================
    // A document with blank content, that produces zero chunks, or that produces more chunks than
    // content_chunker.max_chunks_per_document must be marked content_chunk_status="skipped" (a DISTINCT
    // terminal status, never "done") with its content LEFT INTACT -- not left silently pending forever
    // (which, once such docs fill the per-run cap, starves genuinely-pending documents).

    @Test
    public void test_processDocument_blankContent_marksSkipped() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "   ");
        searchEngineClient.documentToReturn = doc;

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "a blank-content document must be durably marked skipped, not left perpetually pending");
        assertEquals("exactly one (skip status) write must happen", 1, searchEngineClient.storeCallCount);
        final Map<String, Object> stored = searchEngineClient.lastStoredDoc;
        assertNotNull(stored, "the skip status must be persisted");
        assertEquals(Constants.SKIPPED, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals("blank content must be left intact for keyword search, never replaced", "   ", stored.get("content"));
        assertFalse(stored.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD), "a skipped document must not persist any vectors");
        assertTrue(helper.embedCalls.isEmpty(), "embedding must never be attempted for blank content");
    }

    @Test
    public void test_processDocument_chunkCountOverCap_marksSkippedWithContentPreserved() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        fessConfig.setSystemProperty(ChunkVectorHelper.MAX_CHUNKS_PER_DOCUMENT_PROPERTY, "3");
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original full content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("c1", "c2", "c3", "c4"); // 4 chunks > cap of 3

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "a document producing more chunks than the cap must be marked skipped");
        assertEquals("only the skip write -- no embed, no done write", 1, searchEngineClient.storeCallCount);
        final Map<String, Object> stored = searchEngineClient.lastStoredDoc;
        assertEquals(Constants.SKIPPED, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals("the ORIGINAL content must be preserved for keyword search, NOT replaced by the chunk array", "original full content",
                stored.get("content"));
        assertFalse(stored.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD), "an over-cap document must not persist any vectors");
        assertTrue(helper.embedCalls.isEmpty(), "an over-cap document must be skipped BEFORE any embedding call");
    }

    @Test
    public void test_extractChunks_overCapDocument_stopsProducingChunksAtCapPlusOne() {
        // A 10x oversized document is going to be marked "skipped" regardless, so its full chunk
        // list must never be materialized: with the shipped defaults (bulk_size=20,
        // concurrency=2, max_chunks_per_document=1000) a whole batch of such documents retains
        // hundreds of megabytes of substrings in the chunk-indexer child JVM. Asking the chunker
        // for cap+1 chunks is enough to detect "over cap".
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        fessConfig.setSystemProperty(ChunkVectorHelper.MAX_CHUNKS_PER_DOCUMENT_PROPERTY, "100");
        final CountingSplitHelper counting = new CountingSplitHelper();
        counting.availableChunks = 1000; // 10x the cap
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "oversized content");
        searchEngineClient.documentToReturn = doc;

        final boolean result = counting.processDocument("doc-1");

        assertTrue(result, "an over-cap document must still be durably marked skipped");
        assertEquals(Constants.SKIPPED, searchEngineClient.lastStoredDoc.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals("the split must be bounded at cap+1", 101, counting.lastSplitLimit);
        assertEquals("chunk PRODUCTION must stop at cap+1 -- the full 1000-chunk list must never be materialized", 101,
                counting.producedChunks);
    }

    @Test
    public void test_extractChunks_underCapDocument_boundNeverTruncatesRealWork() {
        // The bound must be cap+1, never cap: a document at exactly the cap must still be
        // processed in full rather than mistaken for an over-cap one.
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        fessConfig.setSystemProperty(ChunkVectorHelper.MAX_CHUNKS_PER_DOCUMENT_PROPERTY, "5");
        final CountingSplitHelper counting = new CountingSplitHelper();
        counting.availableChunks = 5; // exactly the cap
        counting.testVectors = List.of(new float[] { 1f }, new float[] { 2f }, new float[] { 3f }, new float[] { 4f }, new float[] { 5f });
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "at-cap content");
        searchEngineClient.documentToReturn = doc;

        assertTrue(counting.processDocument("doc-1"));
        assertEquals(Constants.DONE, searchEngineClient.lastStoredDoc.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals("all five chunks must have been produced and stored", 5,
                ((List<?>) searchEngineClient.lastStoredDoc.get("content")).size());
        assertEquals(6, counting.lastSplitLimit);
    }

    @Test
    public void test_processDocument_chunkCountExactlyAtCap_proceedsNormally() {
        // Boundary: > cap skips, but == cap must be processed normally (embedded + stored as done).
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        fessConfig.setSystemProperty(ChunkVectorHelper.MAX_CHUNKS_PER_DOCUMENT_PROPERTY, "3");
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("c1", "c2", "c3"); // exactly the cap of 3
        helper.testVectors = List.of(new float[] { 1f }, new float[] { 2f }, new float[] { 3f });

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "a document at exactly the cap must be processed normally, not skipped");
        assertEquals(1, searchEngineClient.storeCallCount);
        final Map<String, Object> stored = searchEngineClient.lastStoredDoc;
        assertEquals(Constants.DONE, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals("the done path replaces content with the chunk array", List.of("c1", "c2", "c3"), stored.get("content"));
        assertTrue(stored.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD), "the done path must persist vectors");
        assertEquals("the batch of exactly the cap must have been embedded", List.of(List.of("c1", "c2", "c3")), helper.embedCalls);
    }

    @Test
    public void test_processBatch_blankContentDoc_marksSkippedOthersUnaffected() {
        final Map<String, Object> docA = baseDoc();
        docA.put("content", "   ");
        final Map<String, Object> docB = baseDoc();
        docB.put("content", "content-B");
        helper.testDocumentsById.put("doc-A", docA);
        helper.testDocumentsById.put("doc-B", docB);
        helper.testChunksByContent.put("content-B", List.of("b1"));
        helper.testVectorsByChunk.put("b1", new float[] { 2f });

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A", "doc-B"));

        assertTrue(results.get("doc-A"), "the blank-content document must be durably marked skipped");
        assertTrue(results.get("doc-B"), "the healthy document must be processed normally, unaffected by its skipped sibling");
        assertEquals(2, searchEngineClient.storedDocs.size(), "both the skip write and the done write must be persisted");

        final Map<String, Object> storedA = findStoredDocByContent("   ");
        assertEquals(Constants.SKIPPED, storedA.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertFalse(storedA.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD), "the skipped document must not persist vectors");

        final Map<String, Object> storedB = findStoredDocByContent(List.of("b1"));
        assertEquals(Constants.DONE, storedB.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals("only the healthy document's chunks may be embedded", List.of(List.of("b1")), helper.embedCalls);
    }

    @Test
    public void test_storeSafely_restoresLanguageFields() {
        // the document was read from _source, which does not hold content_ja and title_ja
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final Map<String, Object> doc = baseDoc();
        doc.put("lang", "ja");
        doc.put("title", "タイトル");
        doc.put("content", List.of("チャンク1", "チャンク2"));

        assertTrue(helper.storeSafely(searchEngineClient, fessConfig, doc, "doc-1"));

        assertEquals("タイトル", searchEngineClient.lastStoredDoc.get("title_ja"));
        assertEquals(List.of("チャンク1", "チャンク2"), searchEngineClient.lastStoredDoc.get("content_ja"));
    }

    @Test
    public void test_storeSafely_noLanguage_addsNoLanguageField() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "text");

        assertTrue(helper.storeSafely(searchEngineClient, fessConfig, doc, "doc-1"));

        assertFalse(
                searchEngineClient.lastStoredDoc.keySet()
                        .stream()
                        .anyMatch(k -> k.startsWith("content_") && !k.startsWith("content_chunk")),
                searchEngineClient.lastStoredDoc.toString());
    }

    @Test
    public void test_markSkipped_versionConflict_returnsFalseWithoutThrowing() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "   ");
        // A concurrent recrawl wins the CAS race: storeSafely detects the version conflict and returns
        // false WITHOUT throwing. markSkipped must simply propagate that false -- skipping is not a
        // failure, so the document just stays pending for the next run.
        searchEngineClient.throwOnStore = new SearchEngineClientException("Failed to store: " + doc,
                new VersionConflictEngineException("[_doc]: version conflict, required seqNo [5], primary term [1], current [7]"));

        final boolean result = helper.markSkipped(searchEngineClient, fessConfig, doc, "doc-1");

        assertFalse(result, "a lost CAS race on the skip write must return false, not throw");
        assertEquals("the skip write must have been attempted exactly once", 1, searchEngineClient.storeCallCount);
        assertNull(searchEngineClient.lastStoredDoc, "a conflicting skip write must not persist anything");
    }

    @Test
    public void test_markSkipped_nonConflictStoreError_returnsFalseWithoutThrowingOrRetrying() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "   ");
        // A genuine (non-conflict) store error -- storeSafely rethrows it. markSkipped must swallow it
        // and return false (never let it escape, never route into the failure marking): a store
        // error on a skip write just leaves the document pending, to be re-evaluated next run.
        searchEngineClient.throwOnStore = new SearchEngineClientException("Failed to store: " + doc,
                new RuntimeException("cluster_block_exception: index read-only-allow-delete"));
        searchEngineClient.throwOnStoreAlways = true;

        final boolean result = helper.markSkipped(searchEngineClient, fessConfig, doc, "doc-1");

        assertFalse(result, "a non-conflict store error on the skip write must be swallowed and return false, not throw");
        assertEquals("the skip write must have been attempted exactly once -- skipping never retries", 1,
                searchEngineClient.storeCallCount);
        assertNull(searchEngineClient.lastStoredDoc, "nothing may be persisted when the skip write failed");
    }

    @Test
    public void test_getMaxChunksPerDocument_defaultConfiguredAndClamped() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        assertEquals("the default cap is 1000 when unset", ChunkVectorHelper.DEFAULT_MAX_CHUNKS_PER_DOCUMENT,
                helper.getMaxChunksPerDocument());

        fessConfig.setSystemProperty(ChunkVectorHelper.MAX_CHUNKS_PER_DOCUMENT_PROPERTY, "50");
        assertEquals("a configured cap is honored", 50, helper.getMaxChunksPerDocument());

        fessConfig.setSystemProperty(ChunkVectorHelper.MAX_CHUNKS_PER_DOCUMENT_PROPERTY, "not-a-number");
        assertEquals("a non-numeric cap falls back to the default", ChunkVectorHelper.DEFAULT_MAX_CHUNKS_PER_DOCUMENT,
                helper.getMaxChunksPerDocument());

        fessConfig.setSystemProperty(ChunkVectorHelper.MAX_CHUNKS_PER_DOCUMENT_PROPERTY, "0");
        assertEquals("a zero cap clamps up to at least 1", 1, helper.getMaxChunksPerDocument());

        fessConfig.setSystemProperty(ChunkVectorHelper.MAX_CHUNKS_PER_DOCUMENT_PROPERTY, "-5");
        assertEquals("a negative cap clamps up to at least 1", 1, helper.getMaxChunksPerDocument());
    }

    @Test
    public void test_processDocument_success_writesContentVectorAndStatus() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a", "chunk-b");
        helper.testVectors = List.of(new float[] { 1f, 2f }, new float[] { 3f, 4f });

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "should return true on successful CAS write");
        assertEquals(1, searchEngineClient.storeCallCount);
        final Map<String, Object> stored = searchEngineClient.lastStoredDoc;
        assertEquals(List.of("chunk-a", "chunk-b"), stored.get("content"));
        assertEquals(Constants.DONE, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        @SuppressWarnings("unchecked")
        final List<Map<String, Object>> vectorList = (List<Map<String, Object>>) stored.get(Constants.CONTENT_CHUNK_VECTOR_FIELD);
        assertEquals(2, vectorList.size());
        // assertEquals(Object, Object) compares float[] by reference identity, not
        // contents, so use JUnit 5's delta-based float[] comparison directly.
        final float[] v0 = (float[]) vectorList.get(0).get(ChunkVectorHelper.VECTOR_SUBFIELD);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[] { 1f, 2f }, v0, 0.0f);
    }

    @Test
    public void test_processDocument_listContent_reconstructedAsPlainStringForRechunking() {
        // Simulates a document whose `content` field is already a chunk array (e.g. re-fetched
        // by a future re-embed maintenance job after a prior run stored it as a List<String>).
        // stringifyContent() must join the elements directly rather than falling through to
        // Object#toString(), which would produce Java's bracket-comma-space collection format
        // (e.g. "[chunk-a, chunk-b]") as nonsensical re-chunking input.
        final Map<String, Object> doc = baseDoc();
        doc.put("content", List.of("chunk-a", "chunk-b"));
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("re-chunk-a", "re-chunk-b");
        helper.testVectors = List.of(new float[] { 1f }, new float[] { 2f });

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "should successfully re-chunk a document whose content is already an array");
        assertEquals("list elements must be joined without brackets/commas", "chunk-achunk-b", helper.lastSplitInput);
    }

    @Test
    public void test_processDocument_chunkedStatusListContent_embedsStoredArrayDirectly() {
        // Upgrade-path parity with processBatch(List, boolean): a single-document call on a
        // status="chunked" document (left by a prior chunk-only run) must embed the stored
        // content-array elements DIRECTLY -- never join them back into one string and re-chunk,
        // which could shift chunk boundaries away from what a batch run would produce.
        final Map<String, Object> doc = baseDoc();
        doc.put("content", List.of("stored chunk A", "stored chunk B"));
        doc.put(Constants.CONTENT_CHUNK_STATUS_FIELD, Constants.CHUNKED);
        searchEngineClient.documentToReturn = doc;
        helper.testVectorsByChunk.put("stored chunk A", new float[] { 1f });
        helper.testVectorsByChunk.put("stored chunk B", new float[] { 2f });

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "the upgrade of a chunked document should store successfully");
        assertNull(helper.lastSplitInput, "a status=chunked document must never be re-chunked via the stringified join");
        assertEquals("the stored array elements themselves must be embedded, in order",
                List.of(List.of("stored chunk A", "stored chunk B")), helper.embedCalls);
        final Map<String, Object> stored = searchEngineClient.lastStoredDoc;
        assertEquals("the stored chunk array must be preserved as-is", List.of("stored chunk A", "stored chunk B"), stored.get("content"));
        assertEquals(Constants.DONE, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertVectorMarkers(stored, 1f, 2f);
    }

    @Test
    public void test_processDocument_versionConflict_returnsFalseWithoutRethrowing() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });
        // Cause class name genuinely ends with "VersionConflictEngineException" -- the same
        // shape SearchEngineClient#store() produces for a real optimistic-concurrency
        // conflict (it wraps the thrown OpenSearchException, e.g. the real
        // org.codelibs.fesen.opensearch.index.engine.VersionConflictEngineException, as the cause).
        // Every attempt conflicts, so the document is retried the bounded number of times and then left pending.
        searchEngineClient.throwOnStoreAlways = true;
        searchEngineClient.throwOnStore = new SearchEngineClientException("Failed to store: " + doc,
                new VersionConflictEngineException("[content_ids]: version conflict, required seqNo [5], primary term [1], current [7]"));

        final boolean result = helper.processDocument("doc-1");

        assertFalse(result, "a version conflict must be treated as a skip, not propagated");
        assertEquals("the first write and each bounded retry", 1 + ChunkVectorHelper.MAX_CONFLICT_RETRIES,
                searchEngineClient.storeCallCount);
        assertNull(searchEngineClient.lastStoredDoc, "a version conflict must never be recorded as a persisted failure");
    }

    @Test
    public void test_processDocument_versionConflictViaMessageOnCause_returnsFalseWithoutRethrowing() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });
        // The cause is a GENERIC exception class (not named *VersionConflictEngineException) whose
        // MESSAGE contains "version_conflict_engine_exception" -- the shape OpenSearch's HTTP
        // client layer (fesen-httpclient) actually produces when it reconstructs a version
        // conflict from a server response as a generic OpenSearchException carrying the reason
        // string, rather than a real VersionConflictEngineException instance. This exercises the
        // message-substring branch of isVersionConflict on the CAUSE, not the outer
        // SearchEngineClientException frame (whose own message is never message-checked, since it
        // embeds arbitrary crawled document content -- see isVersionConflict's Javadoc).
        searchEngineClient.throwOnStoreAlways = true;
        searchEngineClient.throwOnStore = new SearchEngineClientException("Failed to store: " + doc,
                new RuntimeException(
                        "OpenSearch exception [type=version_conflict_engine_exception, reason=[content_ids]: version conflict, "
                                + "required seqNo [5], primary term [1]]"));

        final boolean result = helper.processDocument("doc-1");

        assertFalse(result, "a version conflict detected via the cause's message must be treated as a skip, not propagated");
        assertEquals("the first write and each bounded retry", 1 + ChunkVectorHelper.MAX_CONFLICT_RETRIES,
                searchEngineClient.storeCallCount);
        assertNull(searchEngineClient.lastStoredDoc, "a version conflict must never be recorded as a persisted failure");
    }

    @Test
    public void test_processDocument_conflictLikeSubstringInOuterMessageOnly_notMisclassifiedAsConflict() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });
        // The OUTER SearchEngineClientException's own message happens to embed the literal
        // substring "version_conflict_engine_exception" -- simulating SearchEngineClient#store()'s
        // real "Failed to store: " + doc message-building, where the document's own (crawled)
        // content could coincidentally contain this substring. The CAUSE is a genuine, unrelated,
        // non-conflict error whose class name and message do NOT match. isVersionConflict() must
        // not be fooled by the outer frame's message -- only the cause chain (getCause() onward)
        // is message-checked -- so this must flow into the failure path, not be swallowed.
        searchEngineClient.throwOnStore = new SearchEngineClientException(
                "Failed to store: {content=... version_conflict_engine_exception ...}", new RuntimeException("mapper_parsing_exception"));

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "a substring coincidence in the outer wrapper message must not cause a misclassification");
        assertEquals("must attempt both the failed success write and the successful failure write", 2, searchEngineClient.storeCallCount);
        final Map<String, Object> stored = searchEngineClient.lastStoredDoc;
        assertNotNull(stored, "the genuine failure must be recorded, not silently swallowed as a benign conflict");
        assertEquals(Constants.FAIL, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    @Test
    public void test_processDocument_bareConflictWordInCauseReason_notMisclassifiedAsConflict() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });
        // A GENUINE non-conflict store error (mapper_parsing_exception) whose server reason string
        // echoes crawled document content that merely MENTIONS the bare word
        // "version_conflict_engine_exception" -- but NOT the structured
        // "type=version_conflict_engine_exception" token OpenSearch actually emits for a real
        // conflict. isVersionConflict() matches only the structured token, so this must flow into the
        // failure path rather than be swallowed as a benign conflict (which would livelock the
        // document, retried forever). The class-name-suffix branch alone cannot save this: over the
        // HTTP client a real conflict is a generic OpenSearchStatusException, so the message check is
        // the load-bearing one and must be the narrower structured-token form.
        searchEngineClient.throwOnStore = new SearchEngineClientException("Failed to store: " + doc,
                new RuntimeException("OpenSearch exception [type=mapper_parsing_exception, reason=failed to parse field [content]; "
                        + "the crawled text happened to contain the word version_conflict_engine_exception here]"));

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "a bare conflict-word mention in an unrelated error's reason must not be misclassified as a conflict");
        assertEquals("must attempt both the failed success write and the successful failure write", 2, searchEngineClient.storeCallCount);
        final Map<String, Object> stored = searchEngineClient.lastStoredDoc;
        assertNotNull(stored, "the genuine failure must be recorded, not silently swallowed as a benign conflict");
        assertEquals(Constants.FAIL, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    @Test
    public void test_processDocument_fetchFailure_returnsFalseWithoutPropagating() {
        // Simulates SearchEngineClient#getDocument's underlying search() throwing on a
        // transient read failure (e.g. InvalidQueryException from a cluster/timeout issue) --
        // a different exception shape than the CAS-write failures covered by the other tests,
        // occurring before any document map is even available. processDocument() must still
        // resolve to a plain boolean rather than letting this escape uncaught.
        searchEngineClient.throwOnGetDocument = new RuntimeException("cluster timeout");

        final boolean result = helper.processDocument("doc-1");

        assertFalse(result, "a fetch failure must resolve to false, not throw");
        assertEquals("no store attempt is possible without a fetched document", 0, searchEngineClient.storeCallCount);
    }

    @Test
    public void test_processDocument_nonConflictStoreFailure_flowsToFailurePathNotSwallowed() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });
        // A generic OpenSearch write failure (mapping error / read-only index / timeout /
        // circuit breaker) -- NOT a version conflict: neither the class name nor the message
        // matches. Single-use: the first store() attempt (the success-path write) fails, but
        // the second attempt (handleFailure()'s failure-status write) succeeds, mirroring a
        // transient systemic error.
        searchEngineClient.throwOnStore = new SearchEngineClientException("Failed to store: " + doc,
                new RuntimeException("mapper_parsing_exception: failed to parse field [content_chunk_vector]"));

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "the failure-status write should still succeed and return true");
        assertEquals("must attempt: 1) the success write (fails), 2) the failure write (succeeds)", 2, searchEngineClient.storeCallCount);
        final Map<String, Object> stored = searchEngineClient.lastStoredDoc;
        assertNotNull(stored, "a non-conflict failure must not be silently swallowed as a benign skip");
        // a non-conflict store failure must be marked failed, exactly like a chunk/embed failure
        assertEquals(Constants.FAIL, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        // Invariant: a document whose content_chunk_status never reached "done" must never have
        // its content field permanently changed from the original -- the failed success-path
        // write must not have leaked its half-applied chunk/vector mutations into the document
        // that handleFailure() ultimately persists.
        assertEquals("original content must survive a recovered non-conflict store failure unchanged", "original content",
                stored.get("content"));
        assertFalse(stored.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD),
                "a premature content_chunk_vector must not be persisted when content_chunk_status never reached done");
    }

    @Test
    public void test_processDocument_nonConflictStoreFailure_persistentlyFails_returnsFalseWithoutPropagating() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });
        // Every store() attempt fails with a genuine (non-conflict) OpenSearch error -- including
        // handleFailure()'s own failure-status write. processDocument() must still return a
        // plain boolean rather than letting the second failure escape uncaught.
        searchEngineClient.throwOnStore = new SearchEngineClientException("Failed to store: " + doc,
                new RuntimeException("cluster_block_exception: index read-only-allow-delete"));
        searchEngineClient.throwOnStoreAlways = true;

        final boolean result = helper.processDocument("doc-1");

        assertFalse(result, "a persistent non-conflict failure must resolve to false, not throw");
        assertEquals("both the success write and the failure write must have been attempted", 2, searchEngineClient.storeCallCount);
        assertNull(searchEngineClient.lastStoredDoc, "neither write succeeded, so nothing should have been persisted");
    }

    @Test
    public void test_processDocument_embeddingFailure_marksFailedImmediately() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        helper.testEmbedFailure = new RuntimeException("embedding API down");

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "storeSafely succeeding on the failure-path write should still return true");
        final Map<String, Object> stored = searchEngineClient.lastStoredDoc;
        assertEquals(Constants.FAIL, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertFalse(stored.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD), "a failed document must not persist vectors");
    }

    // ===================================================================================
    //                                        mid-run provider outage leaves documents pending (MED-4)
    //                                        ================================================

    @Test
    public void test_processDocument_embeddingFailureWhileProviderUnavailable_leavesDocumentPendingWithoutCountingRetry() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        // Identical failing-embed setup to
        // test_processDocument_embeddingFailure_marksFailedImmediately above, EXCEPT
        // the embedding provider has died mid-run (available() == false, after ChunkVectorJob's
        // pre-flight gate had already passed). This is a transient outage, not a poison document:
        // marking it failed would durably stamp the whole corpus content_chunk_status=fail. The
        // document must instead stay pending -- no CAS write at all -- so it is retried unchanged
        // once the provider recovers.
        helper.testEmbedFailure = new RuntimeException("connection refused");
        helper.testEmbeddingAvailable = false;

        final boolean result = helper.processDocument("doc-1");

        assertFalse(result, "an outage failure must resolve to a pending skip, not a durably-recorded terminal state");
        assertEquals("no failure state may be written during a provider outage -- the document must stay pending", 0,
                searchEngineClient.storeCallCount);
        assertNull(searchEngineClient.lastStoredDoc, "the document must stay pending: no status write");
    }

    @Test
    public void test_processBatch_embeddingOutage_leavesAllDocumentsPendingWithoutCountingRetry() {
        final Map<String, Object> docA = baseDoc();
        docA.put("content", "content-A");
        final Map<String, Object> docB = baseDoc();
        docB.put("content", "content-B");
        helper.testDocumentsById.put("doc-A", docA);
        helper.testDocumentsById.put("doc-B", docB);
        helper.testChunksByContent.put("content-A", List.of("a1"));
        helper.testChunksByContent.put("content-B", List.of("b1"));
        // The provider dies mid-run: the batched embed call throws, each per-document fallback embed
        // call throws too, and available() reports the outage. The real job path (processBatch) must
        // therefore mark no document failed -- every document stays pending.
        helper.testEmbedFailure = new RuntimeException("connection refused");
        helper.testEmbeddingAvailable = false;

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A", "doc-B"));

        assertFalse(results.get("doc-A"), "doc-A must stay pending during a provider outage");
        assertFalse(results.get("doc-B"), "doc-B must stay pending during a provider outage");
        assertEquals("no store may be attempted for any document during a provider outage", 0, searchEngineClient.storeCallCount);
    }

    // ===================================================================================
    //                                        retryable provider failures must not stamp "fail"
    //                                        ================================================
    // The availability probe and the embedding call hit DIFFERENT endpoints: OpenSearch ML
    // Commons' GET /_plugins/_ml/models/{id} keeps reporting model_state=DEPLOYED while _predict
    // returns 500 under a tripped memory circuit breaker. The client's retry budget is exhausted
    // in seconds, so every document in the run fails with available()==true and -- before this
    // fix -- was stamped content_chunk_status="fail", which the pending query then excludes
    // permanently. The FAIL write must therefore be gated on the EXCEPTION SHAPE, not only on the
    // availability flag.

    @Test
    public void test_processDocument_retryExhaustedHttp500WhileProbeStillReportsAvailable_leavesDocumentPending() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        // available() is TRUE -- the model-state probe still says DEPLOYED. Only the _predict call
        // is failing, and it failed with the exact shape OpenSearchEmbeddingClient produces once
        // executeWithRetry() exhausts its attempts on a retryable status.
        helper.testEmbeddingAvailable = true;
        helper.testEmbedFailure = new EmbeddingException("Failed to call OpenSearch ML predict API",
                new IOException("OpenSearch ML predict API retryable error: 500 Internal Server Error",
                        new RetryableHttpException("retryable http error: 500 Internal Server Error")));

        final boolean result = helper.processDocument("doc-1");

        assertFalse(result, "a retryable provider failure must resolve to a pending skip, not a durably-recorded terminal state");
        assertEquals("a retryable provider failure must write NO status -- the document must stay pending", 0,
                searchEngineClient.storeCallCount);
        assertNull(searchEngineClient.lastStoredDoc, "nothing may be persisted for a retryable provider failure");
    }

    @Test
    public void test_processDocument_transportTimeoutWhileProbeStillReportsAvailable_leavesDocumentPending() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        helper.testEmbeddingAvailable = true;
        helper.testEmbedFailure =
                new EmbeddingException("Failed to call OpenSearch ML predict API", new SocketTimeoutException("Read timed out"));

        final boolean result = helper.processDocument("doc-1");

        assertFalse(result, "a transport timeout is transient, not a per-document defect");
        assertEquals("a transport timeout must write no status", 0, searchEngineClient.storeCallCount);
    }

    @Test
    public void test_processBatch_retryExhaustedHttp500WhileProbeStillReportsAvailable_leavesAllDocumentsPending() {
        final Map<String, Object> docA = baseDoc();
        docA.put("content", "content-A");
        final Map<String, Object> docB = baseDoc();
        docB.put("content", "content-B");
        helper.testDocumentsById.put("doc-A", docA);
        helper.testDocumentsById.put("doc-B", docB);
        helper.testChunksByContent.put("content-A", List.of("a1"));
        helper.testChunksByContent.put("content-B", List.of("b1"));
        helper.testEmbeddingAvailable = true;
        helper.testEmbedFailure = new EmbeddingException("Failed to call OpenSearch ML predict API",
                new IOException("OpenSearch ML predict API retryable error: 503 Service Unavailable",
                        new RetryableHttpException("retryable http error: 503 Service Unavailable")));

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A", "doc-B"));

        assertFalse(results.get("doc-A"), "doc-A must stay pending through a retryable provider storm");
        assertFalse(results.get("doc-B"), "doc-B must stay pending through a retryable provider storm");
        assertEquals("a retryable provider storm must not stamp any document failed", 0, searchEngineClient.storeCallCount);
    }

    @Test
    public void test_processDocument_retryableEmbeddingExceptionWhileProviderReportsAvailable_leavesDocumentPending() {
        // The client raises RetryableEmbeddingException for a provider that did not answer within its own
        // retries (a connection closed without a response) or that rejected the call because it is not
        // serving yet. The availability cache says nothing different - it can lag a whole check interval -
        // so the type of the failure is what keeps the document from being stamped failed.
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        helper.testEmbeddingAvailable = true;
        helper.testEmbedFailure = new RetryableEmbeddingException("Failed to call OpenSearch ML predict API",
                new IOException("The target server failed to respond"));

        final boolean result = helper.processDocument("doc-1");

        assertFalse(result, "a provider failure is not a per-document defect");
        assertEquals("a provider failure must write no status", 0, searchEngineClient.storeCallCount);
    }

    @Test
    public void test_processBatch_retryableEmbeddingExceptionWhileProviderReportsAvailable_leavesAllDocumentsPending() {
        final Map<String, Object> docA = baseDoc();
        docA.put("content", "content-A");
        final Map<String, Object> docB = baseDoc();
        docB.put("content", "content-B");
        helper.testDocumentsById.put("doc-A", docA);
        helper.testDocumentsById.put("doc-B", docB);
        helper.testChunksByContent.put("content-A", List.of("a1"));
        helper.testChunksByContent.put("content-B", List.of("b1"));
        helper.testEmbeddingAvailable = true;
        helper.testEmbedFailure = new RetryableEmbeddingException("OpenSearch ML predict API error: 400 Bad Request");

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A", "doc-B"));

        assertFalse(results.get("doc-A"), "doc-A must stay pending while the provider is not serving");
        assertFalse(results.get("doc-B"), "doc-B must stay pending while the provider is not serving");
        assertEquals("no document may be stamped failed while the provider is not serving", 0, searchEngineClient.storeCallCount);
    }

    @Test
    public void test_processDocument_dimensionMismatchWhileProviderAvailable_stillMarksFailed() {
        // Control for the gate above: a genuine per-document defect (the provider returned a
        // wrong-length vector) must STILL be marked terminally failed -- the fix must not turn
        // every failure into an infinite retry.
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        helper.testEmbeddingAvailable = true;
        helper.testEmbedFailure = new EmbeddingException("OpenSearch ML predict vector dimension mismatch: expected=768, actual=384");

        assertTrue(helper.processDocument("doc-1"), "the failure-path write must have been performed");
        assertEquals(Constants.FAIL, searchEngineClient.lastStoredDoc.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    @Test
    public void test_processDocument_nonRetryableHttp400WhileProviderAvailable_stillMarksFailed() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        helper.testEmbeddingAvailable = true;
        helper.testEmbedFailure = new EmbeddingException("OpenSearch ML predict API error: 400 Bad Request");

        assertTrue(helper.processDocument("doc-1"), "the failure-path write must have been performed");
        assertEquals(Constants.FAIL, searchEngineClient.lastStoredDoc.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    @Test
    public void test_processDocument_responseParseFailureWhileProviderAvailable_stillMarksFailed() {
        // Discrimination boundary: OpenSearchEmbeddingClient wraps a JSON parse failure of the
        // predict response body in an IOException too, but that is a genuine per-document/response
        // defect -- a blanket "any IOException in the chain is retryable" rule would wrongly turn
        // it into a permanent retry loop.
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("chunk-a");
        helper.testEmbeddingAvailable = true;
        helper.testEmbedFailure =
                new EmbeddingException("Failed to parse OpenSearch ML predict response", new IOException("Unexpected end-of-input"));

        assertTrue(helper.processDocument("doc-1"), "the failure-path write must have been performed");
        assertEquals(Constants.FAIL, searchEngineClient.lastStoredDoc.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    @Test
    public void test_processBatch_chunkOnlyMode_retryableShapedFailureStillMarksFailed() {
        // In chunk-only mode no embedding provider is involved at all, so a retryable-LOOKING
        // exception from the store path can never be a provider outage: the leniency must stay
        // gated on embeddingActive.
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "content-A");
        helper.testDocumentsById.put("doc-A", doc);
        helper.testChunksByContent.put("content-A", List.of("a1"));
        searchEngineClient.throwOnStore = new SearchEngineClientException("Failed to store: {}", new IOException("Connection reset"));

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A"), false);

        assertTrue(results.get("doc-A"), "the chunk-only failure write must have been performed");
        assertEquals("the chunk-only store attempt plus the fail write", 2, searchEngineClient.storeCallCount);
        assertEquals(Constants.FAIL, searchEngineClient.lastStoredDoc.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    // ===================================================================================
    //                                        per-vector dimension validation on ingest (Minor A)
    //                                        ================================================

    @Test
    public void test_processDocument_vectorLengthMismatch_recordsFailureNotStoredAsDone() {
        // The provider returns a vector whose LENGTH does not match the configured embedding
        // dimension (a model/config mismatch). Without the ingest-side length guard this vector would
        // be stored and then rejected by OpenSearch's knn_vector dimension check with
        // only a cryptic mapping error. The guard must instead fail
        // the document loudly BEFORE the (doomed) success store, routing it through the normal
        // failure handling -- so exactly one (failure-path) store happens, no vector is
        // persisted, and the content is left unchanged.
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.setTestDimension("3"); // configured dimension = 3
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f, 2f }); // length 2 != 3

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "the failure-status write should still succeed and return true");
        assertEquals("only the failure-path write should have been attempted (no doomed success store)", 1,
                searchEngineClient.storeCallCount);
        final Map<String, Object> stored = searchEngineClient.lastStoredDoc;
        assertNotNull(stored, "a wrong-length vector must be recorded as a failure, not silently stored");
        assertEquals(Constants.FAIL, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertFalse(stored.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD), "a wrong-length vector must never be persisted");
        assertEquals("original content must survive unchanged", "original content", stored.get("content"));
    }

    @Test
    public void test_processDocument_vectorLengthMatches_storesSuccessfully() {
        // Control case: when the returned vector length equals the configured dimension, the guard is
        // a no-op and the document is stored as done -- proving the guard does not reject valid vectors.
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.setTestDimension("2");
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f, 2f }); // length 2 == 2

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "a correct-length vector must store successfully");
        assertEquals(1, searchEngineClient.storeCallCount);
        assertEquals(Constants.DONE, searchEngineClient.lastStoredDoc.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    @Test
    public void test_processBatch_vectorLengthMismatch_recordsFailureNotStoredAsDone() {
        // Same wrong-length scenario on the batch path: the batched embed returns a length-2 vector
        // for a configured dimension of 3. The count check passes (1 chunk, 1 vector), so the length
        // guard in storeChunkedDocument is what must catch it -- routing the document through
        // recordFailure without persisting the vector, and without re-embedding the whole batch.
        final Map<String, Object> docA = baseDoc();
        docA.put("content", "content-A");
        helper.testDocumentsById.put("doc-A", docA);
        helper.setTestDimension("3"); // configured dimension = 3
        helper.testChunksByContent.put("content-A", List.of("a1"));
        helper.testVectorsByChunk.put("a1", new float[] { 1f, 2f }); // length 2 != 3

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A"));

        assertTrue(results.get("doc-A"), "the failure-status write should still succeed and return true");
        assertEquals(1, searchEngineClient.storedDocs.size(), "only the failure write should have been persisted");
        final Map<String, Object> stored = searchEngineClient.storedDocs.get(0);
        assertEquals(Constants.FAIL, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertFalse(stored.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD),
                "a wrong-length vector must never be persisted on the batch path either");
    }

    // ===================================================================================
    //                                                              CAS (seq_no/primary_term) wiring
    //                                                              ================================
    // These use CasSearchEngineClient (which simulates real OpenSearch CAS semantics by inspecting
    // whether the search requested seqNoAndPrimaryTerm) rather than the canned CapturingSearchEngineClient,
    // so they exercise the REAL fetchDocument -> store CAS path and fail against the unfixed code.

    @Test
    public void test_fetchDocument_requestsSeqNoAndPrimaryTerm_returningRealValuesNotSentinel() {
        // Directly proves the one-line fix: without builder.seqNoAndPrimaryTerm(true), the search returns
        // the -2/0 "unassigned" sentinels and store() silently performs an unconditional overwrite. The
        // fake asserts the flag was requested AND that the real seq_no/primary_term flow back into the doc.
        final Map<String, Object> source = new HashMap<>();
        source.put("content", "original content");
        final CasSearchEngineClient cas = new CasSearchEngineClient(7L, 3L, source);
        ComponentUtil.register(cas, "searchEngineClient");
        final FessConfig fessConfig = ComponentUtil.getFessConfig();

        final Map<String, Object> doc = new ChunkVectorHelper().fetchDocument(cas, fessConfig, "doc-1");

        assertTrue(cas.lastFetchRequestedSeqNoAndPrimaryTerm, "fetchDocument must request seqNoAndPrimaryTerm(true)");
        assertEquals("the real _seq_no (not the -2 sentinel) must flow back", 7L, doc.get(fessConfig.getIndexFieldSeqNo()));
        assertEquals("the real _primary_term (not the 0 sentinel) must flow back", 3L, doc.get(fessConfig.getIndexFieldPrimaryTerm()));
    }

    @Test
    public void test_processDocument_realCas_cleanRunStoresWithCurrentSeqNoAndSucceeds() {
        final Map<String, Object> source = new HashMap<>();
        source.put("content", "original content");
        final CasSearchEngineClient cas = new CasSearchEngineClient(7L, 3L, source);
        ComponentUtil.register(cas, "searchEngineClient");
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "a CAS write with the current seq_no/primary_term must succeed");
        assertTrue(cas.lastFetchRequestedSeqNoAndPrimaryTerm, "the real fetchDocument path must have requested seq_no/primary_term");
        assertEquals("exactly one store, no failure-path retry", 1, cas.storeCallCount);
        assertNotNull(cas.lastStoredDoc);
        assertEquals(Constants.DONE, cas.lastStoredDoc.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    @Test
    public void test_processDocument_realConcurrentWrite_lostCasRaceDetectedAsVersionConflict() {
        // The crown-jewel regression guard: a concurrent write hits the same document WHILE we are
        // embedding (onEmbed advances the tracked _seq_no from 7 to 8), so our store carrying the fetched
        // _seq_no=7 must lose a REAL CAS race and surface a genuine version-conflict-shaped exception --
        // handled as a benign conflict via isVersionConflict, not recorded as a failure, and retried on the
        // version that won. Against the unfixed fetchDocument this fails: the sentinel seq_no makes store()
        // an unconditional overwrite that "succeeds" at once, so the conflict is never detected (exactly
        // one store, carrying the stale document).
        final Map<String, Object> source = new HashMap<>();
        source.put("content", "original content");
        final CasSearchEngineClient cas = new CasSearchEngineClient(7L, 3L, source);
        ComponentUtil.register(cas, "searchEngineClient");
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });
        helper.onEmbed = () -> cas.currentSeqNo++;

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "a real lost CAS race must be retried on the version that won it");
        assertEquals("the conflicting store, then its retry -- no failure-path write", 2, cas.storeCallCount);
        assertNotNull(cas.lastStoredDoc, "the retry must persist");
        assertEquals(Constants.DONE, cas.lastStoredDoc.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    // ===================================================================================
    //                                                       Retry after a lost CAS race
    //                                                       ===========================
    // These use ConcurrentWriterClient, which lets a test play the other writer (a thumbnail update,
    // a recrawl, another run) between the indexer's read of a document and its write.

    @Test
    public void test_processDocument_lostCasRace_retriesOnTheCurrentVersionWithoutEmbeddingAgain() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-1", "original content");
        // The thumbnail generator updates the document in place right after the indexer read it.
        client.afterFetch = (id, n) -> {
            if (n == 1) {
                client.writerTouches(id, Map.of("thumbnail", "thumb-1"));
            }
        };
        ComponentUtil.register(client, "searchEngineClient");
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });

        final boolean result = helper.processDocument("doc-1");

        assertTrue(result, "a write that lost the race to an unrelated update must be retried and stored");
        assertEquals("one lost write and one retry", 2, client.storeCount);
        assertEquals("the retry re-reads the document", 2, (int) client.fetchCounts.get("doc-1"));
        assertEquals("the retry must not embed again", 1, helper.embedCalls.size());
        assertEquals("the retry writes against the version it just read, not the stale one", List.of(5L, 6L),
                client.seqNoPreconditions.get("doc-1"));
        final Map<String, Object> stored = client.sources.get("doc-1");
        assertEquals(Constants.DONE, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals(List.of("chunk-a"), stored.get("content"));
        assertNotNull(stored.get(Constants.CONTENT_CHUNK_VECTOR_FIELD), "vectors must be stored");
        assertEquals("what the other writer changed must survive the retry", "thumb-1", stored.get("thumbnail"));
        assertEquals("no write may skip the compare-and-set", 0, client.unconditionalStores);
    }

    @Test
    public void test_processDocument_lostCasRaceKeepsRepeating_leavesPendingWithoutMarkingFailed() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-1", "original content");
        // A writer that is active for good: every read is followed by another update.
        client.afterFetch = (id, n) -> client.writerTouches(id, Map.of("thumbnail", "thumb-" + n));
        ComponentUtil.register(client, "searchEngineClient");
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });

        final boolean result = helper.processDocument("doc-1");

        assertFalse(result, "a document that keeps changing must be left for the next run");
        assertEquals("the first write and each bounded retry", 1 + ChunkVectorHelper.MAX_CONFLICT_RETRIES, client.storeCount);
        assertEquals(1 + ChunkVectorHelper.MAX_CONFLICT_RETRIES, (int) client.fetchCounts.get("doc-1"));
        assertEquals("giving up is not a failure of the document: nothing may be embedded again", 1, helper.embedCalls.size());
        assertNull(client.sources.get("doc-1").get(Constants.CONTENT_CHUNK_STATUS_FIELD),
                "the document must stay pending: no status, in particular not \"fail\"");
        assertEquals("original content", client.sources.get("doc-1").get("content"));
    }

    @Test
    public void test_processDocument_contentChangedDuringProcessing_isNotWrittenOver() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-1", "original content");
        // A recrawl replaces the content after the indexer read it: the vectors describe the old text.
        client.afterFetch = (id, n) -> {
            if (n == 1) {
                client.writerTouches(id, Map.of("content", "recrawled content"));
            }
        };
        ComponentUtil.register(client, "searchEngineClient");
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });

        final boolean result = helper.processDocument("doc-1");

        assertFalse(result, "vectors built from content the document no longer has must not be stored");
        assertEquals("no second write", 1, client.storeCount);
        assertEquals("recrawled content", client.sources.get("doc-1").get("content"));
        assertNull(client.sources.get("doc-1").get(Constants.CONTENT_CHUNK_VECTOR_FIELD));
        assertNull(client.sources.get("doc-1").get(Constants.CONTENT_CHUNK_STATUS_FIELD), "left pending, not marked failed");
    }

    @Test
    public void test_processDocument_statusChangedDuringProcessing_isNotWrittenOver() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-1", "original content");
        // Another run (another node) finished the same document first.
        client.afterFetch = (id, n) -> {
            if (n == 1) {
                client.writerTouches(id, Map.of(Constants.CONTENT_CHUNK_STATUS_FIELD, Constants.DONE));
            }
        };
        ComponentUtil.register(client, "searchEngineClient");
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });

        final boolean result = helper.processDocument("doc-1");

        assertFalse(result);
        assertEquals("no second write over the other run's result", 1, client.storeCount);
        assertEquals(Constants.DONE, client.sources.get("doc-1").get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    @Test
    public void test_processDocument_deletedDuringProcessing_isSkipped() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-1", "original content");
        client.afterFetch = (id, n) -> {
            if (n == 1) {
                client.writerDeletes(id);
            }
        };
        ComponentUtil.register(client, "searchEngineClient");
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });

        assertFalse(helper.processDocument("doc-1"), "a deleted document has nothing to write the vectors to");
        assertEquals("no second write", 1, client.storeCount);
        assertFalse(client.sources.containsKey("doc-1"), "the write must not bring a deleted document back");
    }

    @Test
    public void test_processDocument_rereadFails_leavesPendingWithoutMarkingFailed() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-1", "original content");
        client.afterFetch = (id, n) -> {
            if (n == 1) {
                client.writerTouches(id, Map.of("thumbnail", "thumb-1"));
            }
        };
        client.failFetch = (id, n) -> n >= 2;
        ComponentUtil.register(client, "searchEngineClient");
        helper.testChunks = List.of("chunk-a");
        helper.testVectors = List.of(new float[] { 1f });

        assertFalse(helper.processDocument("doc-1"));
        assertEquals("a failed read says nothing about the document, so nothing is written", 1, client.storeCount);
        assertNull(client.sources.get("doc-1").get(Constants.CONTENT_CHUNK_STATUS_FIELD), "left pending, not marked failed");
    }

    @Test
    public void test_processBatch_lostCasRaceOnOneDocument_retriesOnlyThatDocument() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-A", "content-A");
        client.add("doc-B", "content-B");
        client.afterFetch = (id, n) -> {
            if ("doc-A".equals(id) && n == 1) {
                client.writerTouches(id, Map.of("thumbnail", "thumb-A"));
            }
        };
        ComponentUtil.register(client, "searchEngineClient");
        helper.testChunksByContent.put("content-A", List.of("a1"));
        helper.testChunksByContent.put("content-B", List.of("b1"));
        helper.testVectorsByChunk.put("a1", new float[] { 1f });
        helper.testVectorsByChunk.put("b1", new float[] { 2f });

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A", "doc-B"));

        assertTrue(results.get("doc-A"), "the document that lost the race must be stored by its retry");
        assertTrue(results.get("doc-B"), "its sibling is not affected");
        assertEquals("one embedding call for the whole batch and none for the retry", 1, helper.embedCalls.size());
        assertEquals(2, (int) client.fetchCounts.get("doc-A"));
        assertEquals("the sibling is read once", 1, (int) client.fetchCounts.get("doc-B"));
        assertEquals(List.of(5L, 6L), client.seqNoPreconditions.get("doc-A"));
        assertEquals(List.of(5L), client.seqNoPreconditions.get("doc-B"));
        assertEquals("thumb-A", client.sources.get("doc-A").get("thumbnail"));
        assertEquals(Constants.DONE, client.sources.get("doc-A").get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals(Constants.DONE, client.sources.get("doc-B").get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    @Test
    public void test_processBatch_chunkOnly_lostCasRace_retriesOnTheCurrentVersion() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-1", "original content");
        client.afterFetch = (id, n) -> {
            if (n == 1) {
                client.writerTouches(id, Map.of("thumbnail", "thumb-1"));
            }
        };
        ComponentUtil.register(client, "searchEngineClient");
        helper.testChunks = List.of("chunk-a", "chunk-b");

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-1"), false);

        assertTrue(results.get("doc-1"));
        assertEquals(2, client.storeCount);
        assertEquals("chunk-only mode never embeds", 0, helper.embedCalls.size());
        final Map<String, Object> stored = client.sources.get("doc-1");
        assertEquals(Constants.CHUNKED, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals(List.of("chunk-a", "chunk-b"), stored.get("content"));
        assertFalse(stored.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD), "chunk-only mode writes no vector field");
        assertEquals("thumb-1", stored.get("thumbnail"));
    }

    @Test
    public void test_executeChunkVectorProcessing_reportsDocumentsThatLostAWriteRace() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-A", "content-A");
        client.add("doc-B", "content-B");
        client.add("doc-C", "content-C");
        client.afterFetch = (id, n) -> {
            if (n == 1 && !"doc-C".equals(id)) {
                client.writerTouches(id, Map.of("thumbnail", "thumb"));
            }
            // doc-B is recrawled with other content: it cannot be written and stays pending.
            if (n == 1 && "doc-B".equals(id)) {
                client.writerTouches(id, Map.of("content", "recrawled content-B"));
            }
        };
        ComponentUtil.register(client, "searchEngineClient");
        final RunHelper runHelper = new RunHelper();
        runHelper.ids = List.of("doc-A", "doc-B", "doc-C");
        runHelper.testVectorsByChunk.put("chunk", new float[] { 1f });
        runHelper.testChunksByContent.put("content-A", List.of("chunk"));
        runHelper.testChunksByContent.put("content-B", List.of("chunk"));
        runHelper.testChunksByContent.put("content-C", List.of("chunk"));

        final String result = runHelper.executeChunkVectorProcessing();

        assertEquals("Processed 3 documents. Succeeded: 2, Failed/Skipped: 1. Failed: 0, skipped: 0, left pending: 1."
                + " Concurrent updates: 2 document(s) were changed by another process before they could be written;"
                + " 1 stored after a retry, 1 left pending for the next run.", result);
    }

    @Test
    public void test_executeChunkVectorProcessing_withoutConcurrentUpdates_summaryIsUnchanged() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-A", "content-A");
        ComponentUtil.register(client, "searchEngineClient");
        final RunHelper runHelper = new RunHelper();
        runHelper.ids = List.of("doc-A");
        runHelper.testChunksByContent.put("content-A", List.of("chunk"));
        runHelper.testVectorsByChunk.put("chunk", new float[] { 1f });

        assertEquals("Processed 1 documents. Succeeded: 1, Failed/Skipped: 0.", runHelper.executeChunkVectorProcessing());
    }

    @Test
    public void test_executeChunkVectorProcessing_concurrentUpdateCountsStartOverEachRun() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-A", "content-A");
        client.afterFetch = (id, n) -> {
            if (n == 1) {
                client.writerTouches(id, Map.of("thumbnail", "thumb"));
            }
        };
        ComponentUtil.register(client, "searchEngineClient");
        final RunHelper runHelper = new RunHelper();
        runHelper.ids = List.of("doc-A");
        runHelper.testChunksByContent.put("content-A", List.of("chunk"));
        runHelper.testVectorsByChunk.put("chunk", new float[] { 1f });
        assertTrue(runHelper.executeChunkVectorProcessing().contains("Concurrent updates: 1 document(s)"));

        // A second run on the same helper, nothing written concurrently this time.
        client.afterFetch = (id, n) -> {};
        client.sources.get("doc-A").remove(Constants.CONTENT_CHUNK_STATUS_FIELD);
        client.sources.get("doc-A").remove(Constants.CONTENT_CHUNK_VECTOR_FIELD);
        client.sources.get("doc-A").put("content", "content-A");

        assertEquals("Processed 1 documents. Succeeded: 1, Failed/Skipped: 0.", runHelper.executeChunkVectorProcessing());
    }

    @Test
    public void test_executeChunkVectorProcessing_reportsFailedSkippedAndPendingDocumentsSeparately() {
        // One document of each outcome in a single run: stored, marked failed (a chunk the provider
        // rejects), marked skipped (nothing to embed) and left pending (it could not be read).
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-A", "content-A");
        client.add("doc-B", "content-B");
        client.add("doc-C", "   ");
        client.add("doc-D", "content-D");
        client.failFetch = (id, n) -> "doc-D".equals(id);
        ComponentUtil.register(client, "searchEngineClient");
        final RunHelper runHelper = new RunHelper();
        runHelper.ids = List.of("doc-A", "doc-B", "doc-C", "doc-D");
        runHelper.testChunksByContent.put("content-A", List.of("chunk"));
        runHelper.testChunksByContent.put("content-B", List.of("poison"));
        runHelper.poisonChunks.add("poison");
        runHelper.testVectorsByChunk.put("chunk", new float[] { 1f });

        final String result = runHelper.executeChunkVectorProcessing();

        assertEquals("Processed 4 documents. Succeeded: 1, Failed/Skipped: 3. Failed: 1, skipped: 1, left pending: 1.", result);
        assertEquals(Constants.DONE, client.sources.get("doc-A").get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals(Constants.FAIL, client.sources.get("doc-B").get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals(Constants.SKIPPED, client.sources.get("doc-C").get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertNull(client.sources.get("doc-D").get(Constants.CONTENT_CHUNK_STATUS_FIELD), "an unread document must stay pending");
    }

    @Test
    public void test_executeChunkVectorProcessing_everyDocumentFailed_isNotReportedAsSucceeded() {
        // What a run reports when every document is rejected (an unset dimension, a provider that
        // refuses the model): it must not read like a healthy run.
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-A", "content-A");
        client.add("doc-B", "content-B");
        ComponentUtil.register(client, "searchEngineClient");
        final RunHelper runHelper = new RunHelper();
        runHelper.ids = List.of("doc-A", "doc-B");
        runHelper.testChunksByContent.put("content-A", List.of("chunk"));
        runHelper.testChunksByContent.put("content-B", List.of("chunk"));
        runHelper.testEmbedFailure = new EmbeddingException("content_chunker.embedding.dimension is not configured");

        final String result = runHelper.executeChunkVectorProcessing();

        assertEquals("Processed 2 documents. Succeeded: 0, Failed/Skipped: 2. Failed: 2, skipped: 0, left pending: 0.", result);
    }

    @Test
    public void test_executeChunkVectorProcessing_everyDocumentSkipped_isNotReportedAsSucceeded() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-A", "");
        client.add("doc-B", "  ");
        ComponentUtil.register(client, "searchEngineClient");
        final RunHelper runHelper = new RunHelper();
        runHelper.ids = List.of("doc-A", "doc-B");

        final String result = runHelper.executeChunkVectorProcessing();

        assertEquals("Processed 2 documents. Succeeded: 0, Failed/Skipped: 2. Failed: 0, skipped: 2, left pending: 0.", result);
    }

    @Test
    public void test_executeChunkVectorProcessing_documentsMarkedFailed_logAWarning() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-A", "content-A");
        ComponentUtil.register(client, "searchEngineClient");
        final RunHelper runHelper = new RunHelper();
        runHelper.ids = List.of("doc-A");
        runHelper.testChunksByContent.put("content-A", List.of("chunk"));
        runHelper.testEmbedFailure = new EmbeddingException("OpenSearch ML predict API error: 400 Bad Request");
        final LogCapturingAppender capture = LogCapturingAppender.attach(ChunkVectorHelper.class);
        try {
            runHelper.executeChunkVectorProcessing();

            assertTrue(
                    capture.warnings().stream().anyMatch(m -> m.contains("1 document(s) were marked failed") && m.contains("retry_failed")),
                    "a run that marked documents failed must say so at WARN and name the way back: " + capture.warnings());
        } finally {
            capture.detach();
        }
    }

    @Test
    public void test_executeChunkVectorProcessing_withoutFailedDocuments_logsNoFailureWarning() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-A", "content-A");
        client.add("doc-B", "   ");
        ComponentUtil.register(client, "searchEngineClient");
        final RunHelper runHelper = new RunHelper();
        runHelper.ids = List.of("doc-A", "doc-B");
        runHelper.testChunksByContent.put("content-A", List.of("chunk"));
        runHelper.testVectorsByChunk.put("chunk", new float[] { 1f });
        final LogCapturingAppender capture = LogCapturingAppender.attach(ChunkVectorHelper.class);
        try {
            runHelper.executeChunkVectorProcessing();

            assertTrue(capture.warnings().stream().noneMatch(m -> m.contains("marked failed")),
                    "a skipped document is not a failure: " + capture.warnings());
        } finally {
            capture.detach();
        }
    }

    @Test
    public void test_executeChunkVectorProcessing_outcomeCountsStartOverEachRun() {
        final ConcurrentWriterClient client = new ConcurrentWriterClient();
        client.add("doc-A", "content-A");
        client.add("doc-B", "   ");
        ComponentUtil.register(client, "searchEngineClient");
        final RunHelper runHelper = new RunHelper();
        runHelper.ids = List.of("doc-A");
        runHelper.testChunksByContent.put("content-A", List.of("chunk"));
        runHelper.testEmbedFailure = new EmbeddingException("OpenSearch ML predict API error: 400 Bad Request");
        assertTrue(runHelper.executeChunkVectorProcessing().contains("Failed: 1, skipped: 0"));

        runHelper.ids = List.of("doc-B");
        assertEquals("Processed 1 documents. Succeeded: 0, Failed/Skipped: 1. Failed: 0, skipped: 1, left pending: 0.",
                runHelper.executeChunkVectorProcessing());
    }

    @Test
    public void test_processBatch_multipleDocuments_slicesFlattenedVectorsBackCorrectly() {
        // Documents with DIFFERENT chunk counts (3 vs 1): an off-by-one slicing bug in
        // processBatch's start/end bookkeeping would show up here as a wrong vector count or a
        // vector belonging to the wrong document.
        final Map<String, Object> docA = baseDoc();
        docA.put("content", "content-A");
        final Map<String, Object> docB = baseDoc();
        docB.put("content", "content-B");
        helper.testDocumentsById.put("doc-A", docA);
        helper.testDocumentsById.put("doc-B", docB);
        helper.testChunksByContent.put("content-A", List.of("a1", "a2", "a3"));
        helper.testChunksByContent.put("content-B", List.of("b1"));
        helper.testVectorsByChunk.put("a1", new float[] { 1f });
        helper.testVectorsByChunk.put("a2", new float[] { 2f });
        helper.testVectorsByChunk.put("a3", new float[] { 3f });
        helper.testVectorsByChunk.put("b1", new float[] { 100f });

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A", "doc-B"));

        assertTrue(results.get("doc-A"), "doc-A should have been stored successfully");
        assertTrue(results.get("doc-B"), "doc-B should have been stored successfully");
        assertEquals(2, searchEngineClient.storedDocs.size(), "both documents must be stored independently");

        final Map<String, Object> storedA = findStoredDocByContent(List.of("a1", "a2", "a3"));
        final Map<String, Object> storedB = findStoredDocByContent(List.of("b1"));
        @SuppressWarnings("unchecked")
        final List<Map<String, Object>> vectorsA = (List<Map<String, Object>>) storedA.get(Constants.CONTENT_CHUNK_VECTOR_FIELD);
        @SuppressWarnings("unchecked")
        final List<Map<String, Object>> vectorsB = (List<Map<String, Object>>) storedB.get(Constants.CONTENT_CHUNK_VECTOR_FIELD);
        assertEquals(3, vectorsA.size(), "doc-A has 3 chunks and must get exactly 3 sliced vectors");
        assertEquals(1, vectorsB.size(), "doc-B has 1 chunk and must get exactly 1 sliced vector");
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[] { 1f },
                (float[]) vectorsA.get(0).get(ChunkVectorHelper.VECTOR_SUBFIELD), 0.0f);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[] { 2f },
                (float[]) vectorsA.get(1).get(ChunkVectorHelper.VECTOR_SUBFIELD), 0.0f);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[] { 3f },
                (float[]) vectorsA.get(2).get(ChunkVectorHelper.VECTOR_SUBFIELD), 0.0f);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[] { 100f },
                (float[]) vectorsB.get(0).get(ChunkVectorHelper.VECTOR_SUBFIELD), 0.0f);
        assertEquals(Constants.DONE, storedA.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals(Constants.DONE, storedB.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    @Test
    public void test_processBatch_batchEmbedFails_retriesEachDocumentIndividually_allStillFail() {
        // When the batched embed call fails AND every per-document retry also fails, each document is
        // still marked failed on its own. The key new-behavior assertion is embedCalls: the batched call
        // is followed by one per-document fallback call each (it is NOT failed as a single unit).
        final Map<String, Object> docA = baseDoc();
        docA.put("content", "content-A");
        final Map<String, Object> docB = baseDoc();
        docB.put("content", "content-B");
        helper.testDocumentsById.put("doc-A", docA);
        helper.testDocumentsById.put("doc-B", docB);
        helper.testChunksByContent.put("content-A", List.of("a1"));
        helper.testChunksByContent.put("content-B", List.of("b1"));
        helper.testEmbedFailure = new RuntimeException("embedding API down");

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A", "doc-B"));

        assertTrue(results.get("doc-A"), "the failure-status write should still succeed and return true");
        assertTrue(results.get("doc-B"), "the failure-status write should still succeed and return true");
        assertEquals("the batched call must be followed by one per-document fallback call each",
                List.of(List.of("a1", "b1"), List.of("a1"), List.of("b1")), helper.embedCalls);
        assertEquals(2, searchEngineClient.storedDocs.size(), "each document's failure must be recorded independently");
        for (final Map<String, Object> stored : searchEngineClient.storedDocs) {
            assertEquals("a still-failing document must be marked failed on its own", Constants.FAIL,
                    stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
            assertFalse(stored.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD),
                    "no vector should be persisted when neither the batch nor the individual retry embedded successfully");
        }
    }

    @Test
    public void test_processBatch_batchEmbedFails_fallsBackToPerDocumentEmbedding_bothSucceed() {
        // The discriminating test for Fix 2: the batched call (2 chunks) trips a provider size limit and
        // throws, but each document embeds fine on its own. Both documents must end up status=done with
        // their vectors. Against the old processBatch (which failed the whole batch
        // as a unit) both documents would instead be marked failed with no vectors -- so this test is red
        // without the fix.
        final Map<String, Object> docA = baseDoc();
        docA.put("content", "content-A");
        final Map<String, Object> docB = baseDoc();
        docB.put("content", "content-B");
        helper.testDocumentsById.put("doc-A", docA);
        helper.testDocumentsById.put("doc-B", docB);
        helper.testChunksByContent.put("content-A", List.of("a1"));
        helper.testChunksByContent.put("content-B", List.of("b1"));
        helper.testVectorsByChunk.put("a1", new float[] { 1f });
        helper.testVectorsByChunk.put("b1", new float[] { 2f });
        helper.embedFailIfSizeAtLeast = 2; // the combined [a1, b1] call fails; each single-chunk call succeeds

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A", "doc-B"));

        assertTrue(results.get("doc-A"), "a healthy document must succeed via the per-document fallback");
        assertTrue(results.get("doc-B"), "a healthy document must succeed via the per-document fallback");
        assertEquals("the batched call must be followed by one per-document fallback call each",
                List.of(List.of("a1", "b1"), List.of("a1"), List.of("b1")), helper.embedCalls);
        assertEquals(2, searchEngineClient.storedDocs.size(), "both documents must be stored");
        final Map<String, Object> storedA = findStoredDocByContent(List.of("a1"));
        final Map<String, Object> storedB = findStoredDocByContent(List.of("b1"));
        assertEquals(Constants.DONE, storedA.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals(Constants.DONE, storedB.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    @Test
    public void test_processBatch_batchEmbedFails_onlyGenuinelyFailingDocMarkedFailed() {
        // One poisoned document (docB) fails both in the batch (dragging the combined call down) and on its
        // own retry, while its healthy sibling (docA) succeeds via the fallback. Only docB may be
        // marked failed; docA must be fully processed. Old behavior would have failed BOTH.
        final Map<String, Object> docA = baseDoc();
        docA.put("content", "content-A");
        final Map<String, Object> docB = baseDoc();
        docB.put("content", "content-B");
        helper.testDocumentsById.put("doc-A", docA);
        helper.testDocumentsById.put("doc-B", docB);
        helper.testChunksByContent.put("content-A", List.of("a1"));
        helper.testChunksByContent.put("content-B", List.of("b1"));
        helper.testVectorsByChunk.put("a1", new float[] { 1f });
        helper.poisonChunks.add("b1"); // b1 fails the batch and its own retry; a1 is fine on its own

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A", "doc-B"));

        assertTrue(results.get("doc-A"), "the healthy document must not be dragged down by its poisoned sibling");
        assertTrue(results.get("doc-B"), "docB's failure-status write still succeeds and returns true");
        assertEquals(2, searchEngineClient.storedDocs.size(), "docA's success and docB's failure are both persisted");

        final Map<String, Object> storedA = findStoredDocByContent(List.of("a1"));
        assertEquals(Constants.DONE, storedA.get(Constants.CONTENT_CHUNK_STATUS_FIELD));

        final Map<String, Object> storedB = findStoredDocByContent("content-B");
        assertEquals("only the genuinely failing document is marked failed", Constants.FAIL,
                storedB.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertFalse(storedB.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD), "a failed document must not persist vectors");
    }

    @Test
    public void test_processBatch_notFoundDocumentSkipped_doesNotCorruptSlicingForOthers() {
        final Map<String, Object> docA = baseDoc();
        docA.put("content", "content-A");
        final Map<String, Object> docC = baseDoc();
        docC.put("content", "content-C");
        helper.testDocumentsById.put("doc-A", docA);
        helper.testDocumentsById.put("missing-doc", null);
        helper.testDocumentsById.put("doc-C", docC);
        helper.testChunksByContent.put("content-A", List.of("a1", "a2"));
        helper.testChunksByContent.put("content-C", List.of("c1"));
        helper.testVectorsByChunk.put("a1", new float[] { 1f });
        helper.testVectorsByChunk.put("a2", new float[] { 2f });
        helper.testVectorsByChunk.put("c1", new float[] { 9f });

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A", "missing-doc", "doc-C"));

        assertTrue(results.get("doc-A"));
        assertFalse(results.get("missing-doc"), "a not-found document must be skipped, not stored");
        assertTrue(results.get("doc-C"));
        assertEquals(2, searchEngineClient.storedDocs.size(), "only the two found documents should have been stored");

        final Map<String, Object> storedA = findStoredDocByContent(List.of("a1", "a2"));
        final Map<String, Object> storedC = findStoredDocByContent(List.of("c1"));
        @SuppressWarnings("unchecked")
        final List<Map<String, Object>> vectorsA = (List<Map<String, Object>>) storedA.get(Constants.CONTENT_CHUNK_VECTOR_FIELD);
        @SuppressWarnings("unchecked")
        final List<Map<String, Object>> vectorsC = (List<Map<String, Object>>) storedC.get(Constants.CONTENT_CHUNK_VECTOR_FIELD);
        assertEquals(2, vectorsA.size(), "doc-A's slice must not be shifted by the skipped document in between");
        assertEquals(1, vectorsC.size());
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[] { 1f },
                (float[]) vectorsA.get(0).get(ChunkVectorHelper.VECTOR_SUBFIELD), 0.0f);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[] { 2f },
                (float[]) vectorsA.get(1).get(ChunkVectorHelper.VECTOR_SUBFIELD), 0.0f);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[] { 9f },
                (float[]) vectorsC.get(0).get(ChunkVectorHelper.VECTOR_SUBFIELD), 0.0f);
    }

    @Test
    public void test_processBatch_allDocumentsSkipped_returnsWithoutCallingEmbed() {
        final Map<String, Object> docBlank = baseDoc();
        docBlank.put("content", "   ");
        helper.testDocumentsById.put("blank-doc", docBlank);
        helper.testDocumentsById.put("missing-doc", null);
        helper.testEmbedFailure = new RuntimeException("must not be called");

        final Map<String, Boolean> results = helper.processBatch(List.of("blank-doc", "missing-doc"));

        // The blank document is now durably marked skipped (its own status write); the not-found
        // document is still simply skipped. Embedding is still never attempted -- the batch has no
        // entries -- so testEmbedFailure never fires.
        assertTrue(results.get("blank-doc"), "a blank-content document is now durably marked skipped");
        assertFalse(results.get("missing-doc"), "a not-found document is skipped, not stored");
        assertEquals("only the blank doc's skip status write may happen; embedding must never be attempted", 1,
                searchEngineClient.storeCallCount);
        assertTrue(helper.embedCalls.isEmpty(), "embedding must never be attempted when no document produced chunks");
        assertEquals(Constants.SKIPPED, searchEngineClient.lastStoredDoc.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    @Test
    public void test_processBatch_varyingChunkCounts_eachDocumentGetsExactlyItsOwnVectors() {
        // Three documents with DIFFERENT chunk counts (1, 5, 2) in one batch. Each chunk's vector
        // encodes a recognizable per-source-chunk marker (100s=doc-A, 200s=doc-B, 300s=doc-C), so a
        // boundary/offset reassembly bug shows up as a WRONG VECTOR VALUE assertion failure -- a
        // document silently receiving a neighbor's vector -- not merely a wrong vector COUNT, which a
        // less careful test could pass by accident even with a shifted assignment.
        final Map<String, Object> docA = baseDoc();
        docA.put("content", "content-A");
        final Map<String, Object> docB = baseDoc();
        docB.put("content", "content-B");
        final Map<String, Object> docC = baseDoc();
        docC.put("content", "content-C");
        helper.testDocumentsById.put("doc-A", docA);
        helper.testDocumentsById.put("doc-B", docB);
        helper.testDocumentsById.put("doc-C", docC);
        helper.testChunksByContent.put("content-A", List.of("a1"));
        helper.testChunksByContent.put("content-B", List.of("b1", "b2", "b3", "b4", "b5"));
        helper.testChunksByContent.put("content-C", List.of("c1", "c2"));
        helper.testVectorsByChunk.put("a1", new float[] { 100f });
        helper.testVectorsByChunk.put("b1", new float[] { 201f });
        helper.testVectorsByChunk.put("b2", new float[] { 202f });
        helper.testVectorsByChunk.put("b3", new float[] { 203f });
        helper.testVectorsByChunk.put("b4", new float[] { 204f });
        helper.testVectorsByChunk.put("b5", new float[] { 205f });
        helper.testVectorsByChunk.put("c1", new float[] { 301f });
        helper.testVectorsByChunk.put("c2", new float[] { 302f });

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A", "doc-B", "doc-C"));

        assertTrue(results.get("doc-A"));
        assertTrue(results.get("doc-B"));
        assertTrue(results.get("doc-C"));
        assertEquals(3, searchEngineClient.storedDocs.size());
        assertVectorMarkers(findStoredDocByContent(List.of("a1")), 100f);
        assertVectorMarkers(findStoredDocByContent(List.of("b1", "b2", "b3", "b4", "b5")), 201f, 202f, 203f, 204f, 205f);
        assertVectorMarkers(findStoredDocByContent(List.of("c1", "c2")), 301f, 302f);
    }

    @Test
    public void test_processBatch_adjacentBoundary_offByOneWouldMisassignNeighborVector() {
        // Deliberately constructed adjacent-boundary case: doc-Q sits between doc-P (2 chunks) and
        // doc-R (2 chunks) in the flattened request, contributing exactly ONE chunk. This is the
        // classic off-by-one shape: a start/end offset scheme that computes doc-Q's window as
        // [start, start] instead of [start, start+1) (or vice versa, [start-1, start) ) would hand
        // doc-Q either doc-P's LAST vector (11) or doc-R's FIRST vector (30) instead of its own (20)
        // -- and would simultaneously leave doc-P or doc-R one vector short or with an extra one.
        // Asserting doc-Q's exact single value (not just its count) directly catches either direction
        // of that classic boundary bug, and asserting doc-P's/doc-R's own untouched values catches the
        // corresponding neighbor-side corruption.
        final Map<String, Object> docP = baseDoc();
        docP.put("content", "content-P");
        final Map<String, Object> docQ = baseDoc();
        docQ.put("content", "content-Q");
        final Map<String, Object> docR = baseDoc();
        docR.put("content", "content-R");
        helper.testDocumentsById.put("doc-P", docP);
        helper.testDocumentsById.put("doc-Q", docQ);
        helper.testDocumentsById.put("doc-R", docR);
        helper.testChunksByContent.put("content-P", List.of("p1", "p2"));
        helper.testChunksByContent.put("content-Q", List.of("q1"));
        helper.testChunksByContent.put("content-R", List.of("r1", "r2"));
        helper.testVectorsByChunk.put("p1", new float[] { 10f });
        helper.testVectorsByChunk.put("p2", new float[] { 11f });
        helper.testVectorsByChunk.put("q1", new float[] { 20f });
        helper.testVectorsByChunk.put("r1", new float[] { 30f });
        helper.testVectorsByChunk.put("r2", new float[] { 31f });

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-P", "doc-Q", "doc-R"));

        assertTrue(results.get("doc-P"));
        assertTrue(results.get("doc-Q"));
        assertTrue(results.get("doc-R"));
        assertVectorMarkers(findStoredDocByContent(List.of("p1", "p2")), 10f, 11f);
        assertVectorMarkers(findStoredDocByContent(List.of("q1")), 20f);
        assertVectorMarkers(findStoredDocByContent(List.of("r1", "r2")), 30f, 31f);
    }

    @Test
    public void test_processBatch_globalEmbeddingCountMismatch_throwsAndFallsBackToPerDocumentEmbedding() {
        // The combined embed call does NOT throw, but returns a vector list whose SIZE does not
        // match the combined chunk count -- the vectors.size() != allChunks.size() hard-fail check
        // (distinct from an embedChunks() exception, exercised by the retriesEachDocumentIndividually
        // test above) must still catch this and route into the same per-document fallback. Each
        // individual fallback call ALSO returns the same wrong-sized list, so the per-document count
        // check fires again there too -- proving the count guard is not bypassed on the fallback path.
        final Map<String, Object> docA = baseDoc();
        docA.put("content", "content-A");
        final Map<String, Object> docB = baseDoc();
        docB.put("content", "content-B");
        helper.testDocumentsById.put("doc-A", docA);
        helper.testDocumentsById.put("doc-B", docB);
        helper.testChunksByContent.put("content-A", List.of("a1"));
        helper.testChunksByContent.put("content-B", List.of("b1"));
        // No testVectorsByChunk entries -> embedChunks() always returns this fixed 3-element list,
        // regardless of how many chunks it was actually given (2 for the combined call, 1 for each
        // individual fallback call) -- simulating a provider that returns the wrong COUNT without
        // throwing, at both the combined AND per-document-retry stages.
        helper.testVectors = List.of(new float[] { 9f }, new float[] { 8f }, new float[] { 7f });

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-A", "doc-B"));

        assertTrue(results.get("doc-A"), "the failure-status write should still succeed and return true");
        assertTrue(results.get("doc-B"), "the failure-status write should still succeed and return true");
        assertEquals("the batched call must be followed by one per-document fallback call each",
                List.of(List.of("a1", "b1"), List.of("a1"), List.of("b1")), helper.embedCalls);
        assertEquals(2, searchEngineClient.storedDocs.size(), "each document's failure must be recorded independently");
        for (final Map<String, Object> stored : searchEngineClient.storedDocs) {
            assertEquals("a still-mismatched document must be marked failed", Constants.FAIL,
                    stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
            assertFalse(stored.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD),
                    "no vector should be persisted when the embedding count never matched");
        }
    }

    // ===================================================================================
    //                                        chunk-only write mode (Phase C)
    //                                        ================================================
    // When embedding is configured off (content_chunker.embedding.name=none, or no client
    // registered), processBatch(ids, false) must chunk the content and write it back as an array
    // with content_chunk_status="chunked" -- NO vector key, NO embedding call.

    @Test
    public void test_processBatch_chunkOnly_writesChunkArrayAndChunkedStatusWithoutVectors() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("c1", "c2");
        helper.testEmbedFailure = new RuntimeException("embedding must never be attempted in chunk-only mode");

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-1"), false);

        assertTrue(results.get("doc-1"), "the chunk-only write must succeed");
        assertEquals("exactly one (chunk-only) write must happen", 1, searchEngineClient.storeCallCount);
        final Map<String, Object> stored = searchEngineClient.lastStoredDoc;
        assertEquals("the content must be replaced by the chunk array", List.of("c1", "c2"), stored.get("content"));
        assertEquals(Constants.CHUNKED, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertFalse(stored.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD),
                "chunk-only mode must not write ANY vector key -- no vector mapping exists, and a write would dynamic-map junk");
        assertTrue(helper.embedCalls.isEmpty(), "chunk-only mode must never call the embedding client");
    }

    @Test
    public void test_processBatch_chunkOnly_blankContent_stillMarksSkipped() {
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "   ");
        searchEngineClient.documentToReturn = doc;

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-1"), false);

        assertTrue(results.get("doc-1"), "an unchunkable document must be marked skipped in chunk-only mode too");
        assertEquals(1, searchEngineClient.storeCallCount);
        assertEquals(Constants.SKIPPED, searchEngineClient.lastStoredDoc.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals("blank content must be left intact", "   ", searchEngineClient.lastStoredDoc.get("content"));
        assertTrue(helper.embedCalls.isEmpty(), "no embedding call in chunk-only mode");
    }

    @Test
    public void test_processBatch_chunkOnly_nonConflictStoreFailure_marksFailedDespiteEmbeddingUnavailable() {
        // In chunk-only mode a store failure is a genuine per-document failure: the mid-run
        // provider-outage leniency (handleFailure leaving the doc pending when available()==false)
        // must NOT apply, because no embedding provider is involved at all -- available() is false
        // by definition in this mode, and treating that as an outage would make chunk-only failures
        // permanently silent. The failure write must happen immediately.
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "original content");
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("c1");
        helper.testEmbeddingAvailable = false; // embedding provider "unavailable" -- irrelevant in chunk-only mode
        searchEngineClient.throwOnStore = new SearchEngineClientException("Failed to store: " + doc,
                new RuntimeException("mapper_parsing_exception: failed to parse field [content]"));

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-1"), false);

        assertTrue(results.get("doc-1"), "the failure-status write should still succeed and return true");
        assertEquals("the failed chunk-only write must be followed by the failure write", 2, searchEngineClient.storeCallCount);
        final Map<String, Object> stored = searchEngineClient.lastStoredDoc;
        assertEquals("a chunk-only failure must be marked failed IMMEDIATELY -- the provider-outage leniency cannot apply", Constants.FAIL,
                stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals("the failure write must carry the ORIGINAL content, not the chunk array", "original content", stored.get("content"));
        assertFalse(stored.containsKey(Constants.CONTENT_CHUNK_VECTOR_FIELD));
    }

    // ===================================================================================
    //                                        upgrade path: chunked -> done (Phase C)
    //                                        ================================================

    @Test
    public void test_processBatch_upgradeChunkedDoc_embedsStoredArrayDirectlyWithoutRechunking() {
        // A document a prior chunk-only run left status="chunked": its content array elements ARE
        // the chunks. An embedding-active run must embed them directly -- the chunker must never
        // run (re-chunking could shift boundaries out of sync with nothing gained) and the array
        // must never be joined back into one string.
        final Map<String, Object> doc = baseDoc();
        doc.put("content", List.of("c1", "c2"));
        doc.put(Constants.CONTENT_CHUNK_STATUS_FIELD, Constants.CHUNKED);
        searchEngineClient.documentToReturn = doc;
        helper.testVectorsByChunk.put("c1", new float[] { 1f });
        helper.testVectorsByChunk.put("c2", new float[] { 2f });

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-1"), true);

        assertTrue(results.get("doc-1"), "the upgrade write must succeed");
        assertNull(helper.lastSplitInput, "the chunker must NEVER run for a chunked document -- its array elements are the chunks");
        assertEquals("the stored array elements must be embedded directly, in order", List.of(List.of("c1", "c2")), helper.embedCalls);
        assertEquals(1, searchEngineClient.storeCallCount);
        final Map<String, Object> stored = searchEngineClient.lastStoredDoc;
        assertEquals(Constants.DONE, stored.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
        assertEquals("the chunk array must be preserved unchanged", List.of("c1", "c2"), stored.get("content"));
        assertVectorMarkers(stored, 1f, 2f);
    }

    @Test
    public void test_processBatch_chunkedDocWithNonArrayContent_fallsBackToRechunking() {
        // Defensive: a status="chunked" document whose content is (unexpectedly) a plain string has
        // no stored chunk array to embed -- it must fall back to the normal re-chunk pipeline
        // rather than failing or embedding garbage.
        final Map<String, Object> doc = baseDoc();
        doc.put("content", "plain string content");
        doc.put(Constants.CONTENT_CHUNK_STATUS_FIELD, Constants.CHUNKED);
        searchEngineClient.documentToReturn = doc;
        helper.testChunks = List.of("rechunked");
        helper.testVectorsByChunk.put("rechunked", new float[] { 9f });

        final Map<String, Boolean> results = helper.processBatch(List.of("doc-1"), true);

        assertTrue(results.get("doc-1"));
        assertEquals("the malformed chunked document must be re-chunked from its string content", "plain string content",
                helper.lastSplitInput);
        assertEquals(Constants.DONE, searchEngineClient.lastStoredDoc.get(Constants.CONTENT_CHUNK_STATUS_FIELD));
    }

    // ===================================================================================
    //                                        pending query per run mode (Phase C)
    //                                        ================================================

    @Test
    public void test_buildPendingQuery_chunkOnly_statusAbsentOnly() {
        final String json = helper.buildPendingQuery(false).toString();
        assertTrue(json.contains("must_not"), "status-absent condition must be a must_not clause: " + json);
        assertTrue(json.contains("exists"), "should use an exists query on content_chunk_status: " + json);
        assertTrue(json.contains("content_chunk_status"), "should reference content_chunk_status: " + json);
        assertFalse(json.contains("\"chunked\""),
                "chunk-only runs must NOT pick chunked documents back up -- chunked is their terminal state: " + json);
        assertFalse(json.contains("content_chunk_retry_count"), "the retry-count clause was removed with the retry counter: " + json);
    }

    @Test
    public void test_buildPendingQuery_embeddingActive_alsoMatchesChunkedUpgradeDocs() {
        final String json = helper.buildPendingQuery(true).toString();
        assertTrue(json.contains("must_not"), "the status-absent branch must be retained: " + json);
        assertTrue(json.contains("exists"), json);
        assertTrue(json.contains("should"), "the two branches must be OR-ed via should clauses: " + json);
        assertTrue(json.contains("\"chunked\""),
                "embedding runs must also pick up documents a chunk-only run left status=chunked (the upgrade path): " + json);
        assertTrue(json.contains("minimum_should_match"), "at least one should branch must be required to match: " + json);
    }

    // ===================================================================================
    //                                        opt-in reprocessing of "fail" documents
    //                                        ================================================
    // content_chunk_status="fail" is otherwise terminal for the job: the pending query excludes it
    // and there is no attempt counter. An operator who fixed the root cause needs an in-product
    // way to retry those documents without a full recrawl.

    @Test
    public void test_buildPendingQuery_retryFailedUnset_neverMatchesFailedDocuments() {
        assertFalse(helper.buildPendingQuery(true).toString().contains("\"fail\""),
                "failed documents must NOT be reprocessed by default: " + helper.buildPendingQuery(true));
        assertFalse(helper.buildPendingQuery(false).toString().contains("\"fail\""),
                "failed documents must NOT be reprocessed by default: " + helper.buildPendingQuery(false));
    }

    @Test
    public void test_buildPendingQuery_retryFailedEnabled_embeddingRun_alsoMatchesFailedDocuments() {
        ComponentUtil.getFessConfig().setSystemProperty("content_chunker.job.retry_failed", "true");
        final String json = helper.buildPendingQuery(true).toString();
        assertTrue(json.contains("must_not"), "the status-absent branch must be retained: " + json);
        assertTrue(json.contains("\"chunked\""), "the upgrade branch must be retained: " + json);
        assertTrue(json.contains("\"fail\""), "an opt-in retry_failed run must also pick up failed documents: " + json);
        assertTrue(json.contains("minimum_should_match"), json);
    }

    @Test
    public void test_buildPendingQuery_retryFailedEnabled_chunkOnlyRun_alsoMatchesFailedDocuments() {
        ComponentUtil.getFessConfig().setSystemProperty("content_chunker.job.retry_failed", "true");
        final String json = helper.buildPendingQuery(false).toString();
        assertTrue(json.contains("must_not"), "the status-absent branch must be retained: " + json);
        assertTrue(json.contains("\"fail\""), "an opt-in retry_failed run must also pick up failed documents: " + json);
        assertFalse(json.contains("\"chunked\""), "a chunk-only run must still NOT reprocess chunked documents: " + json);
    }

    @Test
    public void test_buildPendingQuery_retryFailedExplicitlyFalse_neverMatchesFailedDocuments() {
        ComponentUtil.getFessConfig().setSystemProperty("content_chunker.job.retry_failed", "false");
        assertFalse(helper.buildPendingQuery(true).toString().contains("\"fail\""), "retry_failed=false must behave like unset");
    }

    // ===================================================================================
    //                                        vector-mapping-presence guard (Phase C)
    //                                        ================================================
    // An index created while embedding was off (chunk-only, or a pre-feature version) never had
    // the content_chunk_vector knn_vector mapping spliced. Writing vectors into it would
    // dynamic-map them as useless non-knn junk, so checkVectorMappingReady() must fail closed on
    // a CONFIRMED miss -- and fail open whenever presence cannot be determined.

    @Test
    public void test_checkVectorMappingReady_disabled_returnsTrue() {
        helper.setTestEnabled(false);
        helper.testLiveMappings = Map.of("fess.20260101", mappingWithoutVectorField());
        assertTrue(helper.checkVectorMappingReady(), "disabled content chunking must never block a run");
    }

    @Test
    public void test_checkVectorMappingReady_readbackFails_failsOpen() {
        helper.setTestEnabled(true);
        helper.testReadLiveMappingsFailure = new RuntimeException("cluster unreachable");
        assertTrue(helper.checkVectorMappingReady(), "a failed mapping readback must fail open, not block the run");
    }

    @Test
    public void test_checkVectorMappingReady_noIndexYet_failsOpen() {
        helper.setTestEnabled(true);
        helper.testLiveMappings = Map.of(); // no index behind the update alias yet
        assertTrue(helper.checkVectorMappingReady(),
                "with no index yet, creation will splice the mapping (embedding active) -- must not block the run");
    }

    @Test
    public void test_checkVectorMappingReady_properKnnMappingPresent_returnsTrue() {
        helper.setTestEnabled(true);
        helper.testLiveMappings = Map.of("fess.20260101", mappingWithKnnVector(768));
        assertTrue(helper.checkVectorMappingReady(), "a proper nested knn_vector mapping with a dimension must pass");
    }

    @Test
    public void test_checkVectorMappingReady_vectorFieldAbsent_returnsFalse() {
        // The chunk-only / pre-feature index shape: real properties, no content_chunk_vector at
        // all. This is a CONFIRMED miss -- the run must be blocked before the first vector write
        // dynamic-maps the field as non-knn junk.
        helper.setTestEnabled(true);
        helper.testLiveMappings = Map.of("fess.20260101", mappingWithoutVectorField());
        assertFalse(helper.checkVectorMappingReady(),
                "a confirmed absent content_chunk_vector mapping must block the run (vectors would be dynamic-mapped as non-knn junk)");
    }

    @Test
    public void test_checkVectorMappingReady_vectorFieldPresentButNonKnn_returnsFalse() {
        // The field exists but as already-dynamic-mapped junk (an object field whose vector
        // sub-field has no knn dimension) -- also a confirmed unusable mapping.
        final Map<String, Object> vectorSubField = new HashMap<>();
        vectorSubField.put("type", "float"); // dynamic-mapped, NOT knn_vector, no dimension
        final Map<String, Object> vectorFieldProperties = new HashMap<>();
        vectorFieldProperties.put(ChunkVectorHelper.VECTOR_SUBFIELD, vectorSubField);
        final Map<String, Object> vectorField = new HashMap<>();
        vectorField.put("properties", vectorFieldProperties);
        final Map<String, Object> properties = new HashMap<>();
        properties.put(Constants.CONTENT_CHUNK_VECTOR_FIELD, vectorField);
        properties.put("content", Map.of("type", "text"));
        final Map<String, Object> source = new HashMap<>();
        source.put("properties", properties);

        helper.setTestEnabled(true);
        helper.testLiveMappings = Map.of("fess.20260101", new MappingMetadata("_doc", source));

        assertFalse(helper.checkVectorMappingReady(), "a non-knn (dynamic-mapped junk) content_chunk_vector mapping must block the run");
    }

    private MappingMetadata mappingWithKnnVector(final int dimension) {
        final Map<String, Object> vectorSubField = new HashMap<>();
        vectorSubField.put("type", "knn_vector");
        vectorSubField.put("dimension", dimension);
        final Map<String, Object> vectorFieldProperties = new HashMap<>();
        vectorFieldProperties.put(ChunkVectorHelper.VECTOR_SUBFIELD, vectorSubField);
        final Map<String, Object> vectorField = new HashMap<>();
        vectorField.put("type", "nested");
        vectorField.put("properties", vectorFieldProperties);
        final Map<String, Object> properties = new HashMap<>();
        properties.put(Constants.CONTENT_CHUNK_VECTOR_FIELD, vectorField);
        properties.put("content", Map.of("type", "text"));
        final Map<String, Object> source = new HashMap<>();
        source.put("properties", properties);
        return new MappingMetadata("_doc", source);
    }

    private MappingMetadata mappingWithoutVectorField() {
        final Map<String, Object> properties = new HashMap<>();
        properties.put("content", Map.of("type", "text"));
        final Map<String, Object> source = new HashMap<>();
        source.put("properties", properties);
        return new MappingMetadata("_doc", source);
    }

    // ===================================================================================
    //                                        executeChunkVectorProcessing: run-mode gates (Phase C)
    //                                        ================================================
    // Formerly ChunkVectorJobTest's execute() tests -- the job is now a thin shell delegating to
    // this helper entry, so the whole run loop (gates, scroll, partition, bounded concurrency) is
    // asserted here once.

    @Test
    public void test_executeChunkVectorProcessing_contentChunkerDisabled_isCompleteNoOp() {
        final RunLoopHelper run = new RunLoopHelper();
        run.contentChunkerEnabled = false;
        run.idsToReturn = List.of("doc-1", "doc-2");

        final String result = run.executeChunkVectorProcessing();

        assertFalse(run.checkDimensionConsistencyCalled, "a disabled content chunker must return before even the dimension check");
        assertFalse(run.scrollPendingIdsCalled, "a disabled content chunker must never scroll for pending documents");
        assertTrue(run.processedIds.isEmpty(), "no document may be touched when chunking is disabled: " + run.processedIds);
        assertTrue(result.toLowerCase(java.util.Locale.ROOT).contains("disabled"),
                "the skip result message must indicate chunking is disabled: " + result);
    }

    @Test
    public void test_executeChunkVectorProcessing_transientOutage_skipsRunEntirely() {
        // Embedding is CONFIGURED (a client is registered) but its liveness ping fails -- a
        // transient outage. The run must be skipped outright: no scroll, no writes -- and it must
        // NEVER degrade into chunk-only mode, which would rewrite the corpus without vectors.
        final RunLoopHelper run = new RunLoopHelper();
        run.embeddingConfigured = true;
        run.embeddingAvailable = false;
        run.idsToReturn = List.of("doc-1", "doc-2");

        final String result = run.executeChunkVectorProcessing();

        assertFalse(run.scrollPendingIdsCalled, "a transient provider outage must skip the run entirely -- nothing may be scrolled");
        assertTrue(run.processedIds.isEmpty(), "no document may be touched (no status written) during a provider outage");
        assertNull(run.batchEmbeddingActive, "a transient outage must NEVER flip the run into chunk-only processing");
        assertTrue(result.toLowerCase(java.util.Locale.ROOT).contains("not available"),
                "the skip result message must indicate the embedding provider is not available: " + result);
        // The same message is emitted on EVERY run of a permanently misconfigured install (chunking
        // enabled, model id never set), where it is not a transient outage at all. It must name
        // both remediations so an operator is not left rereading an outage message forever.
        assertTrue(result.contains("content_chunker.embedding.opensearch.model.id"),
                "the skip summary must name the model-id remediation: " + result);
        assertTrue(result.contains("content_chunker.embedding.name"),
                "the skip summary must name the chunk-only (embedding.name=none) route: " + result);
    }

    @Test
    public void test_executeChunkVectorProcessing_embeddingNotConfigured_runsChunkOnly() {
        // content_chunker.embedding.name=none (or no client registered): the run proceeds in
        // chunk-only mode -- the availability gate and the two embedding-only guards
        // (dimension consistency, vector-mapping presence) are all irrelevant and must be skipped.
        final RunLoopHelper run = new RunLoopHelper();
        run.embeddingConfigured = false;
        run.embeddingAvailable = false; // irrelevant: must not even be consulted
        run.idsToReturn = List.of("doc-1", "doc-2");

        final String result = run.executeChunkVectorProcessing();

        assertFalse(run.embeddingAvailabilityChecked, "the availability gate is embedding-only and must not run in chunk-only mode");
        assertFalse(run.checkDimensionConsistencyCalled, "the dimension guard is embedding-only and must not run in chunk-only mode");
        assertFalse(run.checkVectorMappingReadyCalled, "the mapping guard is embedding-only and must not run in chunk-only mode");
        assertTrue(run.scrollPendingIdsCalled, "chunk-only mode must still scroll and process pending documents");
        assertEquals("the scroll must use the chunk-only pending query (no chunked upgrade clause)", Boolean.FALSE,
                run.scrolledEmbeddingActive);
        assertEquals("every batch must be processed in chunk-only mode", Boolean.FALSE, run.batchEmbeddingActive);
        assertEquals(2, run.processedIds.size());
        assertTrue(result.contains("Processed 2"), "should report both documents processed: " + result);
    }

    @Test
    public void test_executeChunkVectorProcessing_embeddingActive_runsAllGatesAndUpgradeQuery() {
        final RunLoopHelper run = new RunLoopHelper();
        run.idsToReturn = List.of("doc-1", "doc-2");

        final String result = run.executeChunkVectorProcessing();

        assertTrue(run.embeddingAvailabilityChecked, "an embedding run must pass the availability gate");
        assertTrue(run.checkDimensionConsistencyCalled, "an embedding run must run the dimension-consistency check");
        assertTrue(run.checkVectorMappingReadyCalled, "an embedding run must run the vector-mapping-presence check");
        assertEquals("the scroll must use the widened pending query including chunked upgrade docs", Boolean.TRUE,
                run.scrolledEmbeddingActive);
        assertEquals(Boolean.TRUE, run.batchEmbeddingActive);
        assertEquals(2, run.processedIds.size());
        assertTrue(result.contains("Processed 2"), result);
        assertTrue(result.contains("Succeeded: 2"), result);
    }

    @Test
    public void test_executeChunkVectorProcessing_dimensionMismatch_skipsRunWithoutScrolling() {
        final RunLoopHelper run = new RunLoopHelper();
        run.dimensionOk = false;
        run.idsToReturn = List.of("doc-1", "doc-2");

        final String result = run.executeChunkVectorProcessing();

        assertFalse(run.scrollPendingIdsCalled, "a confirmed dimension mismatch must skip scrolling entirely");
        assertTrue(run.processedIds.isEmpty(), "no document may be touched when the run is skipped: " + run.processedIds);
        assertTrue(result.toLowerCase(java.util.Locale.ROOT).contains("dimension mismatch"),
                "the skip result message must mention the dimension mismatch: " + result);
    }

    @Test
    public void test_executeChunkVectorProcessing_vectorMappingAbsent_skipsRunWithoutScrolling() {
        // The live index confirmedly lacks the content_chunk_vector knn mapping (created while
        // embedding was off). The embedding run must be skipped -- writing would dynamic-map junk.
        final RunLoopHelper run = new RunLoopHelper();
        run.vectorMappingReady = false;
        run.idsToReturn = List.of("doc-1", "doc-2");

        final String result = run.executeChunkVectorProcessing();

        assertFalse(run.scrollPendingIdsCalled, "an absent vector mapping must skip the embedding run entirely");
        assertTrue(run.processedIds.isEmpty(), "no document may be touched when the run is skipped: " + run.processedIds);
        assertTrue(result.contains("content_chunk_vector"), "the skip result message must name the missing mapping: " + result);
    }

    @Test
    public void test_executeChunkVectorProcessing_aggregatesBatchResultsIntoCounters() {
        final RunLoopHelper run = new RunLoopHelper();
        run.idsToReturn = List.of("doc-1", "doc-2", "doc-3", "doc-4");
        run.batchResult = false;

        final String result = run.executeChunkVectorProcessing();

        assertEquals(4, run.processedIds.size());
        assertTrue(result.contains("Processed 4"), "should report four processed documents: " + result);
        assertTrue(result.contains("Succeeded: 0"), "batchResult=false should count all as failed: " + result);
        assertTrue(result.contains("Failed/Skipped: 4"), result);
    }

    @Test
    public void test_executeChunkVectorProcessing_noPendingDocuments_returnsZeroSummary() {
        final RunLoopHelper run = new RunLoopHelper();
        run.idsToReturn = List.of();

        final String result = run.executeChunkVectorProcessing();

        assertTrue(result.contains("Processed 0"), "should report zero processed documents: " + result);
    }

    @Test
    public void test_executeChunkVectorProcessing_boundsConcurrencyUnderRealContention() {
        final int concurrency = 3;
        final int taskCount = 15;
        final ConcurrencyTrackingHelper run = new ConcurrencyTrackingHelper();
        run.concurrency = concurrency;
        final List<String> ids = new ArrayList<>();
        for (int i = 0; i < taskCount; i++) {
            ids.add("doc-" + i);
        }
        run.idsToReturn = ids;

        final String result = run.executeChunkVectorProcessing();

        assertTrue(run.maxObserved.get() <= concurrency, "observed concurrency " + run.maxObserved.get()
                + " must never exceed the configured cap " + concurrency + " -- the pool must be genuinely bounded");
        assertTrue(run.maxObserved.get() > 1,
                "expected genuine overlap under contention (maxObserved=" + run.maxObserved.get()
                        + "); a test that never observes concurrency > 1 cannot distinguish a bounded pool of size " + concurrency
                        + " from an accidentally-serial implementation");
        assertTrue(result.contains("Processed " + taskCount), "should report all " + taskCount + " processed: " + result);
    }

    @Test
    public void test_executeChunkVectorProcessing_isolatesExceptionInOneBatchFromOthers() {
        final FaultInjectingHelper run = new FaultInjectingHelper();
        run.idsToReturn = List.of("doc-1", "doc-2", "doc-3");
        run.failingIds.add("doc-2");

        final String result = run.executeChunkVectorProcessing();

        assertEquals("all three ids should have been attempted despite one throwing: " + run.processedIds, 3, run.processedIds.size());
        assertTrue(result.contains("Processed 3"), "should report three attempted documents: " + result);
        assertTrue(result.contains("Succeeded: 2"), "the two non-throwing documents should still succeed: " + result);
        assertTrue(result.contains("Failed/Skipped: 1"),
                "the thrown exception must be isolated and counted as failed, not crash the whole run: " + result);
    }

    @Test
    public void test_executeChunkVectorProcessing_scrollFailure_propagatesAsRunFailure() {
        // A pending-document scroll failure is a genuine run failure, not an intentional skip: it
        // must propagate out of executeChunkVectorProcessing() so ChunkVectorIndexer.index() maps
        // it to EXIT_FAIL and the parent ChunkVectorJob raises JobProcessingException. Swallowing
        // it into a returned summary string would make a failed run look healthy to the scheduler.
        final RunLoopHelper run = new RunLoopHelper() {
            @Override
            protected List<String> scrollPendingIds(final boolean embeddingActive) {
                scrollPendingIdsCalled = true;
                throw new RuntimeException("simulated scroll failure");
            }
        };
        try {
            run.executeChunkVectorProcessing();
            fail("a scroll failure must propagate, not be swallowed into a summary string");
        } catch (final RuntimeException e) {
            assertEquals("simulated scroll failure", e.getMessage());
        }
        assertTrue(run.scrollPendingIdsCalled, "the run must have reached (and failed in) the scroll phase");
        assertTrue(run.processedIds.isEmpty(), "no batch may be processed after a scroll failure");
    }

    // ===================================================================================
    //                                        scrollPendingIds / partitionIds / defaults (Phase C)
    //                                        ================================================

    @Test
    public void test_scrollPendingIds_queriesUpdateIndexNotSearchIndex() {
        searchEngineClient.scrollSourcesToReturn = List.of(Map.of("id", "doc-1"), Map.of("id", "doc-2"));

        final ScrollTestFessConfig fessConfig = new ScrollTestFessConfig();
        fessConfig.updateIndex = "fess.update";
        fessConfig.searchIndex = "fess.search";
        ComponentUtil.setFessConfig(fessConfig);
        try {
            final List<String> ids = helper.scrollPendingIds(true);

            assertEquals(
                    "must scroll the update-index alias, matching PurgeDocJob/UpdateLabelJob -- not the search-index alias, "
                            + "which can diverge from the update alias during a blue-green crawl/reindex swap",
                    "fess.update", searchEngineClient.capturedScrollIndex);
            assertEquals(List.of("doc-1", "doc-2"), ids);
        } finally {
            ComponentUtil.setFessConfig(null);
        }
    }

    @Test
    public void test_scrollPendingIds_capsAtMaxDocumentsPerRun() {
        final List<Map<String, Object>> sources = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            sources.add(Map.of("id", "doc-" + i));
        }
        searchEngineClient.scrollSourcesToReturn = sources;

        final ScrollTestFessConfig fessConfig = new ScrollTestFessConfig();
        fessConfig.updateIndex = "fess.update";
        ComponentUtil.setFessConfig(fessConfig);
        try {
            // Cap the per-run collection at 3: a large-corpus scroll must stop accumulating once the
            // cap is reached rather than materializing every matching ID (the OOM guard).
            final ChunkVectorHelper capped = new ChunkVectorHelper() {
                @Override
                protected int getJobMaxDocumentsPerRun() {
                    return 3;
                }
            };

            final List<String> ids = capped.scrollPendingIds(false);

            assertEquals(3, ids.size(), "scroll collection must stop once the per-run document cap is reached, bounding memory");
            assertEquals(List.of("doc-0", "doc-1", "doc-2"), ids);
            assertTrue(searchEngineClient.cursorAppliedCount <= 3,
                    "the scroll cursor must not keep being invoked after the cap is reached (it was invoked "
                            + searchEngineClient.cursorAppliedCount
                            + " times) -- the scroll must actually stop, not drain the whole result set");
        } finally {
            ComponentUtil.setFessConfig(null);
        }
    }

    @Test
    public void test_getJobMaxDocumentsPerRun_defaultsToUnlimited() {
        final ChunkVectorHelper helper = new ChunkVectorHelper();
        assertEquals(-1, helper.getJobMaxDocumentsPerRun());
    }

    @Test
    public void test_isUnlimitedMaxDocuments() {
        final ChunkVectorHelper helper = new ChunkVectorHelper();

        ComponentUtil.getFessConfig().setSystemProperty("content_chunker.job.max_documents_per_run", "-1");
        assertTrue(helper.isUnlimitedMaxDocuments(helper.getJobMaxDocumentsPerRun()));

        ComponentUtil.getFessConfig().setSystemProperty("content_chunker.job.max_documents_per_run", "0");
        assertTrue(helper.isUnlimitedMaxDocuments(helper.getJobMaxDocumentsPerRun()));

        ComponentUtil.getFessConfig().setSystemProperty("content_chunker.job.max_documents_per_run", "5000");
        assertFalse(helper.isUnlimitedMaxDocuments(helper.getJobMaxDocumentsPerRun()));
    }

    @Test
    public void test_jobLoopDefaults_matchNamingSummary() {
        assertEquals(2, helper.getConcurrency());
        assertEquals(20, helper.getJobBulkSize());
        assertEquals(-1, helper.getJobMaxDocumentsPerRun(), "the per-run document cap now defaults to unlimited (-1)");
    }

    @Test
    public void test_partitionIds_groupsIntoBulkSizedBatchesWithFinalPartialGroup() {
        final List<String> ids = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            ids.add("doc-" + i);
        }

        final List<List<String>> batches = helper.partitionIds(ids, 3);

        assertEquals(3, batches.size(), "7 ids at bulk size 3 should yield 3 batches (3+3+1)");
        assertEquals(List.of("doc-0", "doc-1", "doc-2"), batches.get(0));
        assertEquals(List.of("doc-3", "doc-4", "doc-5"), batches.get(1));
        assertEquals("the final partial group must contain the remainder", List.of("doc-6"), batches.get(2));
    }

    @Test
    public void test_partitionIds_exactMultipleOfBulkSize_noPartialGroup() {
        final List<String> ids = List.of("doc-0", "doc-1", "doc-2", "doc-3");

        final List<List<String>> batches = helper.partitionIds(ids, 2);

        assertEquals(2, batches.size());
        assertEquals(List.of("doc-0", "doc-1"), batches.get(0));
        assertEquals(List.of("doc-2", "doc-3"), batches.get(1));
    }

    // ===================================================================================
    //                                                    external contract literal pins
    //                                                    ===============================
    // These raw strings are external contracts: they are baked into stored documents
    // (content_chunk_status values), live index mappings (field/sub-field names), and operator
    // configuration (system-property keys). Renaming a constant would keep every in-code usage
    // compiling while silently orphaning existing data/config -- so the VALUES are pinned here
    // and a change must redden a test, not just refactor cleanly.

    @Test
    public void test_externalContractLiterals_statusValuesAndFieldNames() {
        assertEquals("done", Constants.DONE);
        assertEquals("fail", Constants.FAIL);
        assertEquals("skipped", Constants.SKIPPED);
        assertEquals("chunked", Constants.CHUNKED);
        assertEquals("content_chunk_vector", Constants.CONTENT_CHUNK_VECTOR_FIELD);
        assertEquals("content_chunk_status", Constants.CONTENT_CHUNK_STATUS_FIELD);
        assertEquals("vector", ChunkVectorHelper.VECTOR_SUBFIELD);
    }

    @Test
    public void test_externalContractLiterals_configPropertyKeys() {
        assertEquals("content_chunker.max_chunks_per_document", ChunkVectorHelper.MAX_CHUNKS_PER_DOCUMENT_PROPERTY);
        assertEquals("content_chunker.job.concurrency", ChunkVectorHelper.JOB_CONCURRENCY_PROPERTY);
        assertEquals("content_chunker.job.bulk_size", ChunkVectorHelper.JOB_BULK_SIZE_PROPERTY);
        assertEquals("content_chunker.job.max_documents_per_run", ChunkVectorHelper.JOB_MAX_DOCUMENTS_PER_RUN_PROPERTY);
        assertEquals("content_chunker.job.retry_failed", ChunkVectorHelper.JOB_RETRY_FAILED_PROPERTY);
        // Duplicated from OpenSearchEmbeddingClient's private prefix+suffix purely to name it in the
        // operator-facing "provider not available" remediation; pinned so the two cannot drift apart.
        assertEquals("content_chunker.embedding.opensearch.model.id", ChunkVectorHelper.OPENSEARCH_MODEL_ID_PROPERTY);
    }

    // ===================================================================================
    //                                        retryable-failure classification
    //                                        ================================================

    @Test
    public void test_isRetryableEmbeddingFailure_classifiesTransportAndRetryableHttpShapes() {
        assertTrue(
                helper.isRetryableEmbeddingFailure(new EmbeddingException("Failed to call OpenSearch ML predict API",
                        new IOException("OpenSearch ML predict API retryable error: 500 Internal Server Error",
                                new RetryableHttpException("retryable http error: 500 Internal Server Error")))),
                "a retry-exhausted retryable HTTP status must be classified retryable");
        assertTrue(helper.isRetryableEmbeddingFailure(new SocketTimeoutException("Read timed out")), "a read timeout is retryable");
        assertTrue(helper.isRetryableEmbeddingFailure(new java.net.ConnectException("Connection refused")),
                "a connection refusal is retryable");
        assertTrue(helper.isRetryableEmbeddingFailure(new java.net.UnknownHostException("opensearch")), "a DNS failure is retryable");
    }

    @Test
    public void test_isRetryableEmbeddingFailure_classifiesRetryableEmbeddingException() {
        assertTrue(helper.isRetryableEmbeddingFailure(new RetryableEmbeddingException("Failed to call OpenSearch ML predict API",
                new IOException("The target server failed to respond"))), "the client's own retryable failure must be retryable");
        assertTrue(helper.isRetryableEmbeddingFailure(new RuntimeException("wrapper", new RetryableEmbeddingException("provider down"))),
                "it must be recognised anywhere in the cause chain");
    }

    @Test
    public void test_isRetryableEmbeddingFailure_doesNotClassifyPerDocumentDefectsAsRetryable() {
        assertFalse(helper.isRetryableEmbeddingFailure(null), "an unknown cause must not be treated as retryable");
        assertFalse(helper.isRetryableEmbeddingFailure(new EmbeddingException("OpenSearch ML predict API error: 400 Bad Request")),
                "a non-retryable HTTP status is a per-document defect");
        assertFalse(
                helper.isRetryableEmbeddingFailure(new EmbeddingException("Failed to parse OpenSearch ML predict response",
                        new IOException("Unexpected end-of-input"))),
                "a response parse failure is a defect, not a retryable transport condition");
        assertFalse(helper.isRetryableEmbeddingFailure(new EmbeddingException("Embedding count mismatch: chunks=3, vectors=2")),
                "a count mismatch is a per-document defect");
    }

    @Test
    public void test_isRetryableEmbeddingFailure_cyclicCauseChainTerminates() {
        // A two-frame cycle (a -> b -> a) is not caught by a plain "cause == self" guard, so the
        // walk must additionally be depth-bounded or the job thread spins forever.
        final Exception a = new Exception("a");
        final Exception b = new Exception("b");
        a.initCause(b);
        b.initCause(a);
        assertFalse(helper.isRetryableEmbeddingFailure(a), "a cyclic cause chain must terminate, not spin");
    }

    /**
     * Asserts that a stored document's {@code content_chunk_vector} list has exactly
     * {@code expectedMarkers.length} single-float vectors, equal in order to {@code expectedMarkers}.
     * Comparing exact marker VALUES (not just list size) is what makes a boundary/offset reassembly
     * bug show up as a wrong-value failure here, rather than passing vacuously on count alone.
     */
    private void assertVectorMarkers(final Map<String, Object> stored, final float... expectedMarkers) {
        @SuppressWarnings("unchecked")
        final List<Map<String, Object>> vectorList = (List<Map<String, Object>>) stored.get(Constants.CONTENT_CHUNK_VECTOR_FIELD);
        assertEquals(expectedMarkers.length, vectorList.size(), "unexpected vector count for stored doc content=" + stored.get("content"));
        for (int i = 0; i < expectedMarkers.length; i++) {
            org.junit.jupiter.api.Assertions.assertArrayEquals(new float[] { expectedMarkers[i] },
                    (float[]) vectorList.get(i).get(ChunkVectorHelper.VECTOR_SUBFIELD), 0.0f,
                    "vector at index " + i + " for stored doc content=" + stored.get("content"));
        }
    }

    private Map<String, Object> findStoredDocByContent(final Object expectedContent) {
        return searchEngineClient.storedDocs.stream()
                .filter(d -> expectedContent.equals(d.get("content")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no stored doc found with content=" + expectedContent));
    }

    private Map<String, Object> baseDoc() {
        final Map<String, Object> doc = new HashMap<>();
        doc.put("_seq_no", 5L);
        doc.put("_primary_term", 1L);
        return doc;
    }

    private static final class CapturingSearchEngineClient extends SearchEngineClient {
        Map<String, Object> documentToReturn;
        Map<String, Object> lastStoredDoc;
        /** Every stored doc, in call order -- {@link #processBatch} tests need more than just the last. */
        final List<Map<String, Object>> storedDocs = new ArrayList<>();
        int storeCallCount = 0;
        RuntimeException throwOnStore;
        /** If true, {@link #throwOnStore} fires on every call; otherwise it fires once and is cleared. */
        boolean throwOnStoreAlways = false;
        RuntimeException throwOnGetDocument;
        /** Captures the index {@link ChunkVectorHelper#scrollPendingIds(boolean)} scrolls, and feeds
         * back {@link #scrollSourcesToReturn} (mirrors {@code PurgeDocJobTest}'s fake pattern). */
        String capturedScrollIndex;
        List<Map<String, Object>> scrollSourcesToReturn = List.of();
        int cursorAppliedCount = 0;

        @Override
        public long scrollSearch(final String index,
                final SearchCondition<org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder> condition,
                final org.codelibs.fess.util.BooleanFunction<Map<String, Object>> cursor) {
            capturedScrollIndex = index;
            for (final Map<String, Object> source : scrollSourcesToReturn) {
                cursorAppliedCount++;
                if (!cursor.apply(source)) {
                    break;
                }
            }
            return scrollSourcesToReturn.size();
        }

        @Override
        public OptionalEntity<Map<String, Object>> getDocument(final String index,
                final org.codelibs.fess.opensearch.client.SearchEngineClient.SearchCondition<org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder> condition) {
            if (throwOnGetDocument != null) {
                throw throwOnGetDocument;
            }
            return documentToReturn == null ? OptionalEntity.empty() : OptionalEntity.of(new HashMap<>(documentToReturn));
        }

        @Override
        public boolean store(final String index, final Object obj) {
            storeCallCount++;
            if (throwOnStore != null) {
                final RuntimeException toThrow = throwOnStore;
                if (!throwOnStoreAlways) {
                    throwOnStore = null;
                }
                throw toThrow;
            }
            @SuppressWarnings("unchecked")
            final Map<String, Object> map = (Map<String, Object>) obj;
            lastStoredDoc = map;
            storedDocs.add(map);
            return true;
        }
    }

    /**
     * A fake that reproduces real OpenSearch optimistic-concurrency (CAS) semantics closely enough to
     * exercise {@link ChunkVectorHelper}'s fetch -> store -> conflict-detection path end to end without
     * a live cluster. Unlike {@link CapturingSearchEngineClient} (which returns a canned document and
     * never inspects the search request), this fake:
     * <ul>
     * <li>runs the caller's {@code SearchCondition} against a REAL {@link SearchRequestBuilder}, so it
     * can tell whether {@link ChunkVectorHelper#fetchDocument} requested {@code seqNoAndPrimaryTerm(true)}.
     * When it was NOT requested it returns the "unassigned" sentinels
     * ({@link SequenceNumbers#UNASSIGNED_SEQ_NO}=-2, {@link SequenceNumbers#UNASSIGNED_PRIMARY_TERM}=0),
     * exactly as a real search does -- which is precisely what silently disabled CAS in the unfixed
     * code.</li>
     * <li>enforces CAS on {@link #store}: a write whose {@code _seq_no}/{@code _primary_term} match the
     * currently-tracked values succeeds and advances {@code _seq_no} (as a real successful index would);
     * a write carrying the sentinels is treated as an unconditional overwrite (real "no CAS" semantics,
     * so the unfixed code's store succeeds and the conflict is never seen); a write carrying stale
     * (mismatched, non-sentinel) values is rejected with a version-conflict-shaped exception.</li>
     * </ul>
     * This makes the CAS tests fail against the unfixed {@code fetchDocument} rather than passing on a
     * synthesized exception the way the {@link CapturingSearchEngineClient}-based tests do.
     */
    private static final class CasSearchEngineClient extends SearchEngineClient {
        long currentSeqNo;
        long currentPrimaryTerm;
        final Map<String, Object> source;
        Map<String, Object> lastStoredDoc;
        int storeCallCount = 0;
        boolean lastFetchRequestedSeqNoAndPrimaryTerm = false;

        CasSearchEngineClient(final long seqNo, final long primaryTerm, final Map<String, Object> source) {
            this.currentSeqNo = seqNo;
            this.currentPrimaryTerm = primaryTerm;
            this.source = source;
        }

        @Override
        public OptionalEntity<Map<String, Object>> getDocument(final String index,
                final org.codelibs.fess.opensearch.client.SearchEngineClient.SearchCondition<SearchRequestBuilder> condition) {
            final SearchRequestBuilder builder = new SearchRequestBuilder(this, SearchAction.INSTANCE);
            condition.build(builder);
            final SearchSourceBuilder sourceBuilder = builder.request().source();
            lastFetchRequestedSeqNoAndPrimaryTerm = sourceBuilder != null && Boolean.TRUE.equals(sourceBuilder.seqNoAndPrimaryTerm());
            final FessConfig fessConfig = ComponentUtil.getFessConfig();
            final Map<String, Object> doc = new HashMap<>(source);
            if (lastFetchRequestedSeqNoAndPrimaryTerm) {
                doc.put(fessConfig.getIndexFieldSeqNo(), currentSeqNo);
                doc.put(fessConfig.getIndexFieldPrimaryTerm(), currentPrimaryTerm);
            } else {
                doc.put(fessConfig.getIndexFieldSeqNo(), SequenceNumbers.UNASSIGNED_SEQ_NO);
                doc.put(fessConfig.getIndexFieldPrimaryTerm(), SequenceNumbers.UNASSIGNED_PRIMARY_TERM);
            }
            return OptionalEntity.of(doc);
        }

        @Override
        public boolean store(final String index, final Object obj) {
            storeCallCount++;
            @SuppressWarnings("unchecked")
            final Map<String, Object> map = (Map<String, Object>) obj;
            final FessConfig fessConfig = ComponentUtil.getFessConfig();
            final Number seqNo = (Number) map.get(fessConfig.getIndexFieldSeqNo());
            final Number primaryTerm = (Number) map.get(fessConfig.getIndexFieldPrimaryTerm());
            final boolean noCas = seqNo == null || primaryTerm == null || (seqNo.longValue() == SequenceNumbers.UNASSIGNED_SEQ_NO
                    && primaryTerm.longValue() == SequenceNumbers.UNASSIGNED_PRIMARY_TERM);
            if (!noCas && (seqNo.longValue() != currentSeqNo || primaryTerm.longValue() != currentPrimaryTerm)) {
                throw new SearchEngineClientException("Failed to store: " + obj,
                        new VersionConflictEngineException("[_doc]: version conflict, required seqNo [" + seqNo + "], primary term ["
                                + primaryTerm + "], current [" + currentSeqNo + "]"));
            }
            currentSeqNo++;
            lastStoredDoc = map;
            return true;
        }
    }

    /**
     * A fake that keeps several documents and lets a test play the other writer. It reproduces what
     * {@link ChunkVectorHelper}'s read-modify-write relies on:
     * <ul>
     * <li>a read returns the document's {@code _source} with its current {@code _seq_no}/{@code _primary_term}
     * (the "unassigned" sentinels when the search did not ask for them);</li>
     * <li>{@link #store} behaves like {@link SearchEngineClient#store}: it strips the id and the sequence
     * numbers from the map it is handed, makes the write conditional on them when they were present
     * (an absent pair is an unconditional write, which {@link #unconditionalStores} counts), rejects a stale
     * pair with a version-conflict-shaped exception, and advances the document's {@code _seq_no} on success.</li>
     * </ul>
     * {@link #afterFetch} runs after a read has been served, which is where the other writer strikes: a
     * write from that read then carries a stale {@code _seq_no}.
     */
    private static final class ConcurrentWriterClient extends SearchEngineClient {
        final Map<String, Map<String, Object>> sources = new HashMap<>();
        final Map<String, Long> seqNos = new HashMap<>();
        final Map<String, Integer> fetchCounts = new HashMap<>();
        /** Per document, the {@code _seq_no} each store was conditional on, in call order. */
        final Map<String, List<Long>> seqNoPreconditions = new HashMap<>();
        int storeCount = 0;
        int unconditionalStores = 0;
        /** Called with the document id and its 1-based read number after each read has been served. */
        BiConsumer<String, Integer> afterFetch = (id, n) -> {};
        /** Makes a read throw when it returns true for the document id and its 1-based read number. */
        BiPredicate<String, Integer> failFetch = (id, n) -> false;

        void add(final String id, final String content) {
            final Map<String, Object> source = new HashMap<>();
            source.put("content", content);
            sources.put(id, source);
            seqNos.put(id, 5L);
        }

        /** Another writer changes fields of the document in place: {@code _seq_no} advances. */
        void writerTouches(final String id, final Map<String, Object> changes) {
            sources.get(id).putAll(changes);
            seqNos.merge(id, 1L, Long::sum);
        }

        /** Another writer deletes the document. */
        void writerDeletes(final String id) {
            sources.remove(id);
            seqNos.remove(id);
        }

        @Override
        public OptionalEntity<Map<String, Object>> getDocument(final String index,
                final org.codelibs.fess.opensearch.client.SearchEngineClient.SearchCondition<SearchRequestBuilder> condition) {
            final SearchRequestBuilder builder = new SearchRequestBuilder(this, SearchAction.INSTANCE);
            condition.build(builder);
            final SearchSourceBuilder sourceBuilder = builder.request().source();
            final String id = ((IdsQueryBuilder) sourceBuilder.query()).ids().iterator().next();
            final int fetchNumber = fetchCounts.merge(id, 1, Integer::sum);
            if (failFetch.test(id, fetchNumber)) {
                throw new RuntimeException("simulated read failure");
            }
            if (!sources.containsKey(id)) {
                return OptionalEntity.empty();
            }
            final FessConfig fessConfig = ComponentUtil.getFessConfig();
            final Map<String, Object> doc = new HashMap<>(sources.get(id));
            doc.put(fessConfig.getIndexFieldId(), id);
            if (Boolean.TRUE.equals(sourceBuilder.seqNoAndPrimaryTerm())) {
                doc.put(fessConfig.getIndexFieldSeqNo(), seqNos.get(id));
                doc.put(fessConfig.getIndexFieldPrimaryTerm(), 1L);
            } else {
                doc.put(fessConfig.getIndexFieldSeqNo(), SequenceNumbers.UNASSIGNED_SEQ_NO);
                doc.put(fessConfig.getIndexFieldPrimaryTerm(), SequenceNumbers.UNASSIGNED_PRIMARY_TERM);
            }
            afterFetch.accept(id, fetchNumber);
            return OptionalEntity.of(doc);
        }

        @Override
        public boolean store(final String index, final Object obj) {
            storeCount++;
            final FessConfig fessConfig = ComponentUtil.getFessConfig();
            @SuppressWarnings("unchecked")
            final Map<String, Object> source = (Map<String, Object>) obj;
            final String id = (String) source.remove(fessConfig.getIndexFieldId());
            final Number seqNo = (Number) source.remove(fessConfig.getIndexFieldSeqNo());
            source.remove(fessConfig.getIndexFieldPrimaryTerm());
            final boolean unassigned = seqNo == null || seqNo.longValue() == SequenceNumbers.UNASSIGNED_SEQ_NO;
            seqNoPreconditions.computeIfAbsent(id, k -> new ArrayList<>()).add(unassigned ? null : seqNo.longValue());
            if (unassigned) {
                unconditionalStores++;
            } else if (!sources.containsKey(id) || seqNo.longValue() != seqNos.get(id)) {
                throw new SearchEngineClientException("Failed to store: " + obj, new VersionConflictEngineException(
                        "[_doc]: version conflict, required seqNo [" + seqNo + "], current [" + seqNos.get(id) + "]"));
            }
            sources.put(id, source);
            seqNos.merge(id, 1L, Long::sum);
            return true;
        }
    }

    /**
     * A helper that runs the whole {@link ChunkVectorHelper#executeChunkVectorProcessing()} loop over
     * the real {@link ChunkVectorHelper#processBatch}, with only the run-mode gates and the pending
     * scroll replaced.
     */
    private static final class RunHelper extends TestableChunkVectorHelper {
        List<String> ids = List.of();

        RunHelper() {
            setTestEnabled(true);
        }

        @Override
        protected boolean isEmbeddingConfigured() {
            return true;
        }

        @Override
        public boolean checkDimensionConsistency() {
            return true;
        }

        @Override
        public boolean checkVectorMappingReady() {
            return true;
        }

        @Override
        protected List<String> scrollPendingIds(final boolean embeddingActive) {
            return ids;
        }

        @Override
        protected int getConcurrency() {
            return 1;
        }
    }

    /**
     * Test double whose simple (and thus fully-qualified) class name ends with
     * {@code "VersionConflictEngineException"}, matching the class-name-suffix branch of
     * {@link ChunkVectorHelper#isVersionConflict(Throwable)} without depending on the real
     * {@code org.codelibs.fesen.opensearch.index.engine.VersionConflictEngineException}, which is
     * inconvenient to construct directly in a unit test.
     */
    private static final class VersionConflictEngineException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        VersionConflictEngineException(final String message) {
            super(message);
        }
    }

    /**
     * Test double whose simple class name matches the one
     * {@code OpenSearchEmbeddingClient} throws (and then wraps into the retry-exhausted
     * {@link IOException}) for a retryable HTTP status. The real type is package-private in
     * {@code org.codelibs.fess.embedding.opensearch}, so -- exactly as with
     * {@link VersionConflictEngineException} above -- the classification is name-based and the
     * test double reproduces the name rather than the type.
     */
    private static final class RetryableHttpException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        RetryableHttpException(final String message) {
            super(message);
        }
    }

    private static class TestableChunkVectorHelper extends ChunkVectorHelper {
        private boolean testEnabled = false;
        private String testDimension = null;
        /**
         * Seam for {@link #isEmbeddingClientAvailable()}. Defaults to {@code true} so every existing
         * failure-path test keeps its mark-failed behavior; a test sets it false to
         * simulate a mid-run provider outage (handleFailure must then leave the document pending).
         */
        boolean testEmbeddingAvailable = true;
        List<String> testChunks = List.of();
        List<float[]> testVectors = List.of();
        RuntimeException testEmbedFailure;
        String lastSplitInput;

        /** Every {@link #embedChunks} invocation's input, in call order -- lets a test assert the
         * batched call happened first and was then followed by one per-document fallback call each. */
        final List<List<String>> embedCalls = new ArrayList<>();
        /** Makes {@link #embedChunks} throw when given at least this many chunks -- simulates a
         * provider request-size limit that fails the whole combined batch but not a single document. */
        int embedFailIfSizeAtLeast = Integer.MAX_VALUE;
        /** Makes {@link #embedChunks} throw whenever the input contains one of these chunks --
         * simulates a single genuinely-bad document that fails both in the batch and on its own retry. */
        final Set<String> poisonChunks = new HashSet<>();
        /** Invoked at the start of every {@link #embedChunks} call -- lets a test simulate a concurrent
         * recrawl writing the document (advancing its _seq_no) between the fetch and the store. */
        Runnable onEmbed;

        /**
         * Per-ID documents for {@link #processBatch} tests, looked up ahead of the real
         * {@link SearchEngineClient}-backed fetch -- a value of {@code null} for a present key
         * simulates a not-found document, distinct from a key that is simply absent (which falls
         * back to the {@link CapturingSearchEngineClient}-backed single-document tests' fetch path).
         */
        final Map<String, Map<String, Object>> testDocumentsById = new HashMap<>();
        /** Per-exact-content chunk lists for {@link #processBatch} tests; falls back to {@link #testChunks} otherwise. */
        final Map<String, List<String>> testChunksByContent = new HashMap<>();
        /** Per-exact-chunk-text vectors for {@link #processBatch} tests; falls back to {@link #testVectors} when empty. */
        final Map<String, float[]> testVectorsByChunk = new HashMap<>();

        void setTestEnabled(final boolean enabled) {
            this.testEnabled = enabled;
        }

        void setTestDimension(final String dimension) {
            this.testDimension = dimension;
        }

        @Override
        public boolean isContentChunkerEnabled() {
            return testEnabled;
        }

        @Override
        protected boolean isEmbeddingClientAvailable() {
            return testEmbeddingAvailable;
        }

        @Override
        protected String getEmbeddingDimensionConfig() {
            return testDimension;
        }

        /** Seam value for {@link #readLiveMappingDimension}; null simulates no mapping created yet. */
        Integer testLiveDimension;
        /** When set, makes {@link #readLiveMappingDimension} throw instead of returning {@link #testLiveDimension}. */
        RuntimeException testReadLiveMappingDimensionFailure;
        /** Seam value for {@link #readLiveMappings} (the {@code checkVectorMappingReady} readback);
         * null or empty simulates no index behind the update alias yet. */
        Map<String, MappingMetadata> testLiveMappings;
        /** When set, makes {@link #readLiveMappings} throw instead of returning {@link #testLiveMappings}. */
        RuntimeException testReadLiveMappingsFailure;

        @Override
        protected Integer readLiveMappingDimension() {
            if (testReadLiveMappingDimensionFailure != null) {
                throw testReadLiveMappingDimensionFailure;
            }
            return testLiveDimension;
        }

        @Override
        protected Map<String, MappingMetadata> readLiveMappings() {
            if (testReadLiveMappingsFailure != null) {
                throw testReadLiveMappingsFailure;
            }
            return testLiveMappings;
        }

        @Override
        protected Map<String, Object> fetchDocument(final SearchEngineClient searchEngineClient, final FessConfig fessConfig,
                final String id) {
            if (testDocumentsById.containsKey(id)) {
                final Map<String, Object> doc = testDocumentsById.get(id);
                return doc == null ? null : new HashMap<>(doc);
            }
            return super.fetchDocument(searchEngineClient, fessConfig, id);
        }

        @Override
        protected List<String> splitContent(final String content) {
            lastSplitInput = content;
            if (testChunksByContent.containsKey(content)) {
                return testChunksByContent.get(content);
            }
            return testChunks;
        }

        /** Records the production bound {@link ChunkVectorHelper#extractChunks} asks for, and honours it. */
        int lastSplitLimit = -1;

        @Override
        protected List<String> splitContent(final String content, final int limit) {
            lastSplitLimit = limit;
            final List<String> chunks = splitContent(content);
            return chunks.size() <= limit ? chunks : List.copyOf(chunks.subList(0, limit));
        }

        @Override
        protected List<float[]> embedChunks(final List<String> chunks) {
            embedCalls.add(new ArrayList<>(chunks));
            if (onEmbed != null) {
                onEmbed.run();
            }
            if (testEmbedFailure != null) {
                throw testEmbedFailure;
            }
            if (chunks.size() >= embedFailIfSizeAtLeast) {
                throw new RuntimeException("simulated batch-size embedding failure: " + chunks.size() + " chunks");
            }
            for (final String chunk : chunks) {
                if (poisonChunks.contains(chunk)) {
                    throw new RuntimeException("simulated per-chunk embedding failure: " + chunk);
                }
            }
            if (!testVectorsByChunk.isEmpty()) {
                final List<float[]> vectors = new ArrayList<>(chunks.size());
                for (final String chunk : chunks) {
                    vectors.add(testVectorsByChunk.get(chunk));
                }
                return vectors;
            }
            return testVectors;
        }

        @Override
        protected FessConfig getFessConfigForContentField() {
            return super.getFessConfigForContentField();
        }
    }

    /**
     * A {@link TestableChunkVectorHelper} whose split seam PRODUCES its chunks one at a time and
     * counts every chunk it creates, so "split everything then discard the excess" is
     * distinguishable from "stop producing at the bound".
     */
    private static final class CountingSplitHelper extends TestableChunkVectorHelper {
        /** How many chunks this document would split into if nothing bounded the production. */
        int availableChunks;
        /** How many chunks were actually created. */
        int producedChunks;

        @Override
        protected List<String> splitContent(final String content) {
            return produce(availableChunks);
        }

        @Override
        protected List<String> splitContent(final String content, final int limit) {
            lastSplitLimit = limit;
            return produce(Math.min(availableChunks, Math.max(0, limit)));
        }

        private List<String> produce(final int count) {
            final List<String> chunks = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                producedChunks++;
                chunks.add("chunk-" + i);
            }
            return chunks;
        }
    }

    /**
     * A {@link ChunkVectorHelper} whose run-mode inputs (chunker enabled, embedding configured,
     * embedding available, dimension consistency, vector-mapping presence) and run internals
     * (scroll, batch processing) are all controlled/observed via plain fields, so
     * {@link ChunkVectorHelper#executeChunkVectorProcessing()}'s gate ordering and mode
     * resolution can be asserted independently of the real config, cluster, and providers.
     */
    private static class RunLoopHelper extends ChunkVectorHelper {
        boolean contentChunkerEnabled = true;
        boolean embeddingConfigured = true;
        boolean embeddingAvailable = true;
        boolean dimensionOk = true;
        boolean vectorMappingReady = true;
        List<String> idsToReturn = List.of();
        boolean batchResult = true;
        boolean scrollPendingIdsCalled = false;
        Boolean scrolledEmbeddingActive;
        boolean checkDimensionConsistencyCalled = false;
        boolean checkVectorMappingReadyCalled = false;
        boolean embeddingAvailabilityChecked = false;
        volatile Boolean batchEmbeddingActive;
        final List<String> processedIds = new java.util.concurrent.CopyOnWriteArrayList<>();

        @Override
        public boolean isContentChunkerEnabled() {
            return contentChunkerEnabled;
        }

        @Override
        protected boolean isEmbeddingConfigured() {
            return embeddingConfigured;
        }

        @Override
        protected boolean isEmbeddingClientAvailable() {
            embeddingAvailabilityChecked = true;
            return embeddingAvailable;
        }

        @Override
        public boolean checkDimensionConsistency() {
            checkDimensionConsistencyCalled = true;
            return dimensionOk;
        }

        @Override
        public boolean checkVectorMappingReady() {
            checkVectorMappingReadyCalled = true;
            return vectorMappingReady;
        }

        @Override
        protected List<String> scrollPendingIds(final boolean embeddingActive) {
            scrollPendingIdsCalled = true;
            scrolledEmbeddingActive = embeddingActive;
            return idsToReturn;
        }

        @Override
        public Map<String, Boolean> processBatch(final List<String> ids, final boolean embeddingActive) {
            batchEmbeddingActive = embeddingActive;
            final Map<String, Boolean> results = new HashMap<>();
            for (final String id : ids) {
                processedIds.add(id);
                results.put(id, batchResult);
            }
            return results;
        }

        @Override
        protected int getConcurrency() {
            return 2;
        }
    }

    /**
     * Tracks the actual number of concurrently in-flight {@code processBatch} calls via a real
     * {@code Thread.sleep}, so the concurrency bound can be verified under genuine thread
     * contention rather than inferred from fast, effectively-sequential calls. Forces
     * {@code getJobBulkSize()} to 1 so each document becomes its own batch/task.
     */
    private static final class ConcurrencyTrackingHelper extends RunLoopHelper {
        int concurrency = 2;
        final java.util.concurrent.atomic.AtomicInteger current = new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.atomic.AtomicInteger maxObserved = new java.util.concurrent.atomic.AtomicInteger();

        @Override
        protected int getConcurrency() {
            return concurrency;
        }

        @Override
        protected int getJobBulkSize() {
            return 1;
        }

        @Override
        public Map<String, Boolean> processBatch(final List<String> ids, final boolean embeddingActive) {
            final int inFlight = current.incrementAndGet();
            maxObserved.updateAndGet(prev -> Math.max(prev, inFlight));
            try {
                Thread.sleep(50L);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                current.decrementAndGet();
            }
            final Map<String, Boolean> results = new HashMap<>();
            for (final String id : ids) {
                results.put(id, true);
            }
            return results;
        }
    }

    /**
     * Deterministically throws from {@code processBatch} for a configured subset of IDs. Forces
     * {@code getJobBulkSize()} to 1 so a synthetic whole-batch failure for one document's batch
     * is isolated from the other (single-document) batches.
     */
    private static final class FaultInjectingHelper extends RunLoopHelper {
        final Set<String> failingIds = new HashSet<>();

        @Override
        protected int getJobBulkSize() {
            return 1;
        }

        @Override
        public Map<String, Boolean> processBatch(final List<String> ids, final boolean embeddingActive) {
            final Map<String, Boolean> results = new HashMap<>();
            for (final String id : ids) {
                processedIds.add(id);
                if (failingIds.contains(id)) {
                    throw new RuntimeException("synthetic failure for " + id);
                }
                results.put(id, true);
            }
            return results;
        }
    }

    /**
     * Minimal {@link FessConfig} for the {@code scrollPendingIds} tests: distinct update/search
     * index names so scrolling the wrong alias is detectable, plus the ID field name.
     */
    private static final class ScrollTestFessConfig extends FessConfig.SimpleImpl {
        private static final long serialVersionUID = 1L;
        String updateIndex;
        String searchIndex;

        @Override
        public String getIndexDocumentUpdateIndex() {
            return updateIndex;
        }

        @Override
        public String getIndexDocumentSearchIndex() {
            return searchIndex;
        }

        @Override
        public String getIndexFieldId() {
            return "id";
        }
    }
}
