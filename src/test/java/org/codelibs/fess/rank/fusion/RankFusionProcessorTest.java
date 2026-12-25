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

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.ConnectException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.lucene.search.TotalHits.Relation;
import org.codelibs.curl.CurlException;
import org.codelibs.fess.embedding.EmbeddingClientManager;
import org.codelibs.fess.embedding.EmbeddingException;
import org.codelibs.fess.entity.FacetInfo;
import org.codelibs.fess.entity.GeoInfo;
import org.codelibs.fess.entity.HighlightInfo;
import org.codelibs.fess.entity.SearchRequestParams;
import org.codelibs.fess.exception.InvalidAccessTokenException;
import org.codelibs.fess.exception.InvalidQueryException;
import org.codelibs.fess.exception.ResultOffsetExceededException;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient.SearchCondition;
import org.codelibs.fess.query.StructuredQuerySplitter;
import org.codelibs.fess.query.StubProcessorSplitter;
import org.codelibs.fess.rank.fusion.SearchResult.SearchResultBuilder;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.QueryResponseList;
import org.dbflute.optional.OptionalEntity;
import org.dbflute.optional.OptionalThing;
import org.dbflute.utflute.mocklet.MockletHttpServletRequestImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.lastaflute.core.message.UserMessages;
import org.lastaflute.di.core.ExternalContext;
import org.lastaflute.di.core.factory.SingletonLaContainerFactory;
import org.lastaflute.web.util.LaRequestUtil;
import org.codelibs.fesen.opensearch.OpenSearchStatusException;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fesen.opensearch.action.search.SearchResponse;
import org.codelibs.fesen.opensearch.core.rest.RestStatus;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilders;

public class RankFusionProcessorTest extends UnitFessTestCase {

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        RankFusionModes.use("legacy");
    }

    private static final String ID_FIELD = "_id";

    @Test
    public void test_warnsWhenLegacySemanticIsAllowedButChunkIsNot() {
        final RankFusionProcessor processor = new RankFusionProcessor();

        assertTrue(processor.isLegacySemanticAllowlist(new String[] { "default", "semantic" }));
        assertFalse(processor.isLegacySemanticAllowlist(new String[] { "default", "semantic", "semantic_chunk" }));
        assertFalse(processor.isLegacySemanticAllowlist(new String[] { "default" }));
        assertFalse(processor.isLegacySemanticAllowlist(new String[0]));
    }

    @Test
    public void test_availableSearchers_followRankFusionSearchersChangedAfterInit() throws Exception {
        final String before = System.getProperty("rank.fusion.searchers");
        try (RankFusionProcessor rankFusionProcessor = new RankFusionProcessor()) {
            rankFusionProcessor.setSearcher(new TestMainSearcher(10));
            rankFusionProcessor.register(new TestSubSearcher(0, 0, 0) {
                @Override
                public String getName() {
                    return "sub";
                }
            });
            System.clearProperty("rank.fusion.searchers");
            rankFusionProcessor.init();
            assertEquals(2, rankFusionProcessor.getAvailableSearchers().length);

            // Set at runtime through the admin screen's System Property field, without update().
            System.setProperty("rank.fusion.searchers", "sub");
            final RankFusionSearcher[] searchers = rankFusionProcessor.getAvailableSearchers();
            assertEquals(1, searchers.length);
            assertEquals("sub", searchers[0].getName());

            System.clearProperty("rank.fusion.searchers");
            assertEquals(2, rankFusionProcessor.getAvailableSearchers().length);
        } finally {
            if (before == null) {
                System.clearProperty("rank.fusion.searchers");
            } else {
                System.setProperty("rank.fusion.searchers", before);
            }
        }
    }

    @Test
    public void test_default_1000docs_10size() throws Exception {
        String query = "*";
        int allRecordCount = 1000;
        int pageSize = 10;
        try (RankFusionProcessor rankFusionProcessor = new RankFusionProcessor()) {
            rankFusionProcessor.setSearcher(new TestMainSearcher(allRecordCount));
            rankFusionProcessor.init();

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(0, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(pageSize, list.size());
                assertEquals(allRecordCount, list.getAllRecordCount());
                assertEquals(100, list.getAllPageCount());
                assertEquals(10, list.getCurrentEndRecordNumber());
                assertEquals(1, list.getCurrentPageNumber());
                assertEquals(1, list.getCurrentStartRecordNumber());
                assertEquals(0, list.getOffset());
                assertEquals(10, list.getPageSize());
                assertEquals(0, list.getStart());
                assertEquals("0", list.get(0).get(ID_FIELD));
                assertEquals("9", list.get(9).get(ID_FIELD));
            } else {
                fail();
            }

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(10, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(pageSize, list.size());
                assertEquals(allRecordCount, list.getAllRecordCount());
                assertEquals(100, list.getAllPageCount());
                assertEquals(20, list.getCurrentEndRecordNumber());
                assertEquals(2, list.getCurrentPageNumber());
                assertEquals(11, list.getCurrentStartRecordNumber());
                assertEquals(0, list.getOffset());
                assertEquals(10, list.getPageSize());
                assertEquals(10, list.getStart());
                assertEquals("10", list.get(0).get(ID_FIELD));
                assertEquals("19", list.get(9).get(ID_FIELD));
            } else {
                fail();
            }

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(990, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(pageSize, list.size());
                assertEquals(allRecordCount, list.getAllRecordCount());
                assertEquals(100, list.getAllPageCount());
                assertEquals(1000, list.getCurrentEndRecordNumber());
                assertEquals(100, list.getCurrentPageNumber());
                assertEquals(991, list.getCurrentStartRecordNumber());
                assertEquals(0, list.getOffset());
                assertEquals(10, list.getPageSize());
                assertEquals(990, list.getStart());
                assertEquals("990", list.get(0).get(ID_FIELD));
                assertEquals("999", list.get(9).get(ID_FIELD));
            } else {
                fail();
            }
        }
    }

    @Test
    public void test_1searcher10_45_45_1000docs_100size() throws Exception {
        // Rewritten for the offset that tiles. The head is the fused top 100: documents 0..9, 10..54
        // and the vector-promoted 100..144. All of them are in the keyword window, so the offset is
        // 0, and the rest of the window (55..99, then 145..199) follows the head in keyword order,
        // then the keyword documents past the window. The old version counted the promoted
        // documents in the offset (1045 in all) and kept the keyword order's 55..99 behind it.
        String query = "*";
        int allRecordCount = 1000;
        int pageSize = 100;
        try (RankFusionProcessor rankFusionProcessor = new RankFusionProcessor()) {
            rankFusionProcessor.setSearcher(new TestMainSearcher(allRecordCount));
            rankFusionProcessor.register(new TestSubSearcher(10, 45, 45));
            rankFusionProcessor.init();

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(0, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(pageSize, list.size());
                assertEquals(allRecordCount, list.getAllRecordCount());
                assertEquals(10, list.getAllPageCount());
                assertEquals(100, list.getCurrentEndRecordNumber());
                assertEquals(1, list.getCurrentPageNumber());
                assertEquals(1, list.getCurrentStartRecordNumber());
                assertEquals(0, list.getOffset());
                assertEquals(100, list.getPageSize());
                assertEquals(0, list.getStart());
                assertEquals("0", list.get(0).get(ID_FIELD));
                assertEquals("9", list.get(1).get(ID_FIELD));
                assertEquals("1", list.get(2).get(ID_FIELD));
                assertEquals("8", list.get(3).get(ID_FIELD));
                assertEquals("2", list.get(4).get(ID_FIELD));
                assertEquals("7", list.get(5).get(ID_FIELD));
                assertEquals("3", list.get(6).get(ID_FIELD));
                assertEquals("6", list.get(7).get(ID_FIELD));
                assertEquals("4", list.get(8).get(ID_FIELD));
                assertEquals("5", list.get(9).get(ID_FIELD));
            } else {
                fail();
            }

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(100, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(pageSize, list.size());
                assertEquals(allRecordCount, list.getAllRecordCount());
                assertEquals(10, list.getAllPageCount());
                assertEquals(200, list.getCurrentEndRecordNumber());
                assertEquals(2, list.getCurrentPageNumber());
                assertEquals(101, list.getCurrentStartRecordNumber());
                assertEquals(0, list.getOffset());
                assertEquals(100, list.getStart());
                assertEquals("55", list.get(0).get(ID_FIELD));
                assertEquals("99", list.get(44).get(ID_FIELD));
                assertEquals("145", list.get(45).get(ID_FIELD));
                assertEquals("199", list.get(99).get(ID_FIELD));
            } else {
                fail();
            }

            // the keyword documents past the window follow it, from the main searcher alone
            if (rankFusionProcessor.search(query, new TestSearchRequestParams(200, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals("200", list.get(0).get(ID_FIELD));
                assertEquals("299", list.get(99).get(ID_FIELD));
            } else {
                fail();
            }

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(900, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(pageSize, list.size());
                assertEquals(allRecordCount, list.getAllRecordCount());
                assertEquals(10, list.getAllPageCount());
                assertEquals(1000, list.getCurrentEndRecordNumber());
                assertEquals("900", list.get(0).get(ID_FIELD));
                assertEquals("999", list.get(99).get(ID_FIELD));
            } else {
                fail();
            }

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(1000, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(0, list.size());
                assertEquals(allRecordCount, list.getAllRecordCount());
            } else {
                fail();
            }
        }
    }

    /** What the vector branch finds, best first: keyword hits it promotes from inside the window, ones in the head, and three it alone finds. */
    private static final List<String> VECTOR_IDS =
            List.of("150", "x1", "160", "2", "x2", "170", "180", "190", "7", "151", "x3", "161", "171", "181", "191");

    /** The list the pages must add up to, worked out from the definition, and what it is made of. */
    private record Expected(List<String> head, int offset, List<String> list) {
    }

    /**
     * The head is the first (windowSize / 2) documents by the reciprocal rank fusion of the keyword
     * window and the vector list, ties in the keyword searcher's order. The offset is the number of
     * them outside the keyword window. The rest of the window follows the head in keyword order,
     * then the keyword documents past the window.
     */
    private static Expected expectedList(final RankFusionProcessor processor, final int keywordCount, final List<String> vectorIds) {
        final int rankConstant = ComponentUtil.getFessConfig().getRankFusionRankConstantAsInteger();
        final int half = processor.windowSize / 2;
        final int windowCount = Math.min(processor.windowSize, keywordCount);
        final Map<String, Float> scores = new LinkedHashMap<>();
        for (int rank = 0; rank < windowCount; rank++) {
            scores.put(Integer.toString(rank), 1.0f / (rankConstant + rank));
        }
        final List<String> vector = vectorIds.subList(0, Math.min(vectorIds.size(), half));
        for (int rank = 0; rank < vector.size(); rank++) {
            final float rrf = 1.0f / (rankConstant + rank);
            final Float current = scores.get(vector.get(rank));
            scores.put(vector.get(rank), current == null ? rrf : current + rrf);
        }
        final List<String> fused = new ArrayList<>(scores.keySet());
        fused.sort((a, b) -> Float.compare(scores.get(b), scores.get(a)));
        final List<String> head = new ArrayList<>(fused.subList(0, Math.min(half, fused.size())));
        int offset = 0;
        for (final String id : head) {
            if (!id.matches("\\d+") || Integer.parseInt(id) >= windowCount) {
                offset++;
            }
        }
        final List<String> list = new ArrayList<>(head);
        for (int rank = 0; rank < windowCount; rank++) {
            if (!head.contains(Integer.toString(rank))) {
                list.add(Integer.toString(rank));
            }
        }
        for (int rank = windowCount; rank < keywordCount; rank++) {
            list.add(Integer.toString(rank));
        }
        return new Expected(head, offset, list);
    }

    private static List<String> idsOf(final List<Map<String, Object>> page) {
        final List<String> ids = new ArrayList<>();
        page.forEach(doc -> ids.add((String) doc.get(ID_FIELD)));
        return ids;
    }

    private static QueryResponseList searchPage(final RankFusionProcessor processor, final int start, final int num, final int offset) {
        return (QueryResponseList) processor.search("q", new TestSearchRequestParams(start, num, offset), OptionalThing.empty());
    }

    /**
     * Walks every start position for page sizes 10, 20 and 30, sending back the offset of the
     * response before as a client does, and checks each page against the expected list; then
     * checks that consecutive pages cover the list once.
     */
    private void assertTilesExactly(final RankFusionProcessor processor, final TestMainSearcher main, final ListSubSearcher vector,
            final Expected expected) {
        for (final int num : new int[] { 10, 20, 30 }) {
            int echoed = 0;
            final Set<Integer> pageCounts = new HashSet<>();
            for (int start = 0; start <= expected.list().size() + num; start++) {
                main.requests.clear();
                final int vectorSearches = vector.searchCount.get();
                final QueryResponseList list = searchPage(processor, start, num, echoed);
                final String at = "start=" + start + ", num=" + num;
                org.junit.jupiter.api.Assertions.assertEquals(
                        expected.list().subList(Math.min(start, expected.list().size()), Math.min(start + num, expected.list().size())),
                        idsOf(list), at);
                org.junit.jupiter.api.Assertions.assertEquals((long) expected.list().size(), list.getAllRecordCount(), "count " + at);
                assertEquals(Relation.EQUAL_TO.toString(), list.getAllRecordCountRelation());
                assertEquals(expected.offset(), list.getOffset(), "the offset changes between pages: " + at);

                // no page needs more than one keyword search, and a page past the window does not fuse
                assertEquals(1, main.requests.size(), at);
                if (start < processor.windowSize + echoed) {
                    assertEquals(0, main.requests.get(0)[0]);
                    assertEquals(processor.windowSize + num, main.requests.get(0)[1]);
                    assertEquals(vectorSearches + 1, vector.searchCount.get(), at);
                    echoed = list.getOffset();
                } else {
                    assertEquals(vectorSearches, vector.searchCount.get(), "a deep page does not run the vector searcher: " + at);
                    assertEquals(start - echoed, main.requests.get(0)[0], at);
                }
                if (start < expected.list().size() && start % num == 0) {
                    pageCounts.add(list.getAllPageCount());
                }
            }
            assertEquals(1, pageCounts.size(), "page count differs between pages, num=" + num + ": " + pageCounts);

            final List<String> walked = new ArrayList<>();
            for (int start = 0; start < expected.list().size(); start += num) {
                walked.addAll(idsOf(searchPage(processor, start, num, echoed)));
            }
            org.junit.jupiter.api.Assertions.assertEquals(expected.list(), walked, "a walk over the pages, num=" + num);
        }
    }

    @Test
    public void test_pagesWithTheReportedOffset_tileTheResultWithoutGapsOrDuplicates() throws Exception {
        // 386 keyword hits. The vector branch promotes keyword hits from inside the window, boosts
        // two from the top, and finds three the keyword search does not match.
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            final TestMainSearcher main = new TestMainSearcher(386);
            final ListSubSearcher vector = new ListSubSearcher(VECTOR_IDS);
            processor.setSearcher(main);
            processor.register(vector);
            processor.init();

            final Expected expected = expectedList(processor, 386, VECTOR_IDS);
            assertEquals(3, expected.offset());
            assertEquals(386 + 3, expected.list().size());
            assertEquals(expected.list().size(), new HashSet<>(expected.list()).size(), "no document is repeated");
            // the head keeps the window's top: 0 and the three vector-only documents; 190 is promoted into it
            assertTrue(expected.head().containsAll(List.of("0", "x1", "x2", "x3", "190")));
            assertTilesExactly(processor, main, vector, expected);
        }
    }

    @Test
    public void test_theHeadIsTheFusedTop_aDocumentTheVectorBranchRanksFirstIsNotPushedDown() throws Exception {
        // 150 is the keyword search's 151st hit and the vector search's best. Its fused score
        // 1 / (20 + 150) + 1 / 20 is the highest, so it is the first row of the first page, and
        // every document of the fused top 100 is in the first 100 positions.
        final List<String> vectorIds = List.of("150", "x1", "160", "170", "180", "x2", "190", "x3");
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            final TestMainSearcher main = new TestMainSearcher(386);
            processor.setSearcher(main);
            processor.register(new ListSubSearcher(vectorIds));
            processor.init();

            final Expected expected = expectedList(processor, 386, vectorIds);
            assertEquals("150", expected.head().get(0));
            final List<String> firstPage = idsOf(searchPage(processor, 0, 10, 0));
            assertEquals("150", firstPage.get(0));
            final List<String> firstHundred = new ArrayList<>();
            for (int start = 0; start < 100; start += 10) {
                firstHundred.addAll(idsOf(searchPage(processor, start, 10, 0)));
            }
            org.junit.jupiter.api.Assertions.assertEquals(expected.head(), firstHundred);
            assertEquals(100, (int) firstHundred.stream().filter(new HashSet<>(expected.head())::contains).count(),
                    "every document of the fused top stays in the head");
        }
    }

    @Test
    public void test_pagesWithoutTheOffset_leaveAGapOfOffsetDocumentsAtTheEndOfTheWindow() throws Exception {
        // A client that does not send the offset back gets the pages past the window as if the
        // offset were 0: the page at position 200 starts at keyword position 200, and the three
        // keyword positions 197..199 that the list reaches at 200..202 are not shown. The record
        // count is the keyword total.
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            processor.setSearcher(new TestMainSearcher(386));
            processor.register(new ListSubSearcher(VECTOR_IDS));
            processor.init();

            final Expected expected = expectedList(processor, 386, VECTOR_IDS);
            final QueryResponseList fused = searchPage(processor, 0, 10, 0);
            assertEquals(3, fused.getOffset());
            assertEquals(386 + 3, fused.getAllRecordCount());
            final QueryResponseList deep = searchPage(processor, 200, 10, 0);
            assertEquals(0, deep.getOffset());
            assertEquals(386, deep.getAllRecordCount());
            assertEquals(List.of("200", "201", "202", "203", "204", "205", "206", "207", "208", "209"), idsOf(deep));
            // with it, the page is the list's own, and the rows past the window are in hand
            final QueryResponseList withOffset = searchPage(processor, 200, 10, 3);
            org.junit.jupiter.api.Assertions.assertEquals(expected.list().subList(200, 210), idsOf(withOffset));
            assertEquals(3, withOffset.getOffset());
            assertFalse(idsOf(withOffset).equals(idsOf(deep)), "the two pages differ by the offset");
            // an offset larger than the head is clamped to its size
            assertEquals(100, searchPage(processor, 300, 10, 5000).getOffset());
        }
    }

    @Test
    public void test_aHeadDocumentThatMatchesBelowTheKeywordWindow_isShownTwice() throws Exception {
        // Pins the residual. Document 300 matches the keyword query but ranks below its window of
        // 200, so it is counted among the documents outside the window and is shown in the head and
        // again at its keyword position. Each such document adds one row, and the record count
        // includes it, so the pages still tile.
        final List<String> vectorIds = new ArrayList<>(VECTOR_IDS);
        vectorIds.add(0, "300");
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            final TestMainSearcher main = new TestMainSearcher(386);
            final ListSubSearcher vector = new ListSubSearcher(vectorIds);
            processor.setSearcher(main);
            processor.register(vector);
            processor.init();

            final Expected expected = expectedList(processor, 386, vectorIds);
            assertEquals(4, expected.offset());
            assertEquals(386 + 4, expected.list().size());
            assertEquals(2, expected.list().stream().filter("300"::equals).count());
            assertTilesExactly(processor, main, vector, expected);
        }
    }

    @Test
    public void test_whenTheVectorBranchFindsNothing_theOffsetIsZeroAndTheListIsTheKeywordOrder() throws Exception {
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            final TestMainSearcher main = new TestMainSearcher(386);
            final ListSubSearcher vector = new ListSubSearcher(List.of());
            processor.setSearcher(main);
            processor.register(vector);
            processor.init();

            final Expected expected = expectedList(processor, 386, List.of());
            assertEquals(0, expected.offset());
            for (int i = 0; i < 386; i++) {
                assertEquals(Integer.toString(i), expected.list().get(i));
            }
            assertTilesExactly(processor, main, vector, expected);
        }
    }

    @Test
    public void test_withOnlyTheMainSearcher_theOffsetIsZeroOnEveryPage() throws Exception {
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            processor.setSearcher(new TestMainSearcher(386));
            processor.init();
            for (final int start : new int[] { 0, 90, 100, 250, 380 }) {
                final QueryResponseList list = searchPage(processor, start, 20, 0);
                assertEquals(0, list.getOffset());
                assertEquals(386, list.getAllRecordCount());
            }
        }
    }

    @Test
    public void test_whenFewerDocumentsThanTheHeadMatch_thereIsNothingPastTheFusedList() throws Exception {
        // 50 keyword hits and 3 only the vector branch finds: the fused list is shorter than the
        // head and holds every keyword hit, so the pages end with it, the offset is 3, and a deep
        // page that sends the offset back is empty.
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            final TestMainSearcher main = new TestMainSearcher(50);
            final List<String> vectorIds = List.of("v1", "20", "v2", "v3");
            final ListSubSearcher vector = new ListSubSearcher(vectorIds);
            processor.setSearcher(main);
            processor.register(vector);
            processor.init();

            final Expected expected = expectedList(processor, 50, vectorIds);
            assertEquals(53, expected.list().size());
            assertEquals(3, expected.offset());
            assertTilesExactly(processor, main, vector, expected);
            assertEquals(0, searchPage(processor, 250, 10, 3).size());
            assertEquals(53, searchPage(processor, 250, 10, 3).getAllRecordCount());
        }
    }

    @Test
    public void test_1searcher0_0docs_100size() throws Exception {
        String query = "*";
        int allRecordCount = 0;
        int pageSize = 100;
        int offset = 0;
        try (RankFusionProcessor rankFusionProcessor = new RankFusionProcessor()) {
            rankFusionProcessor.setSearcher(new TestMainSearcher(allRecordCount));
            rankFusionProcessor.register(new TestSubSearcher(0, 0, 0));
            rankFusionProcessor.init();

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(0, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(0, list.size());
                assertEquals(0, list.getAllRecordCount());
                assertEquals(1, list.getAllPageCount());
                assertEquals(0, list.getCurrentEndRecordNumber());
                assertEquals(1, list.getCurrentPageNumber());
                assertEquals(0, list.getCurrentStartRecordNumber());
                assertEquals(offset, list.getOffset());
                assertEquals(100, list.getPageSize());
                assertEquals(0, list.getStart());
            } else {
                fail();
            }
        }
    }

    @Test
    public void test_1searcher0_10docs_100size() throws Exception {
        String query = "*";
        int allRecordCount = 10;
        int pageSize = 100;
        int offset = 0;
        try (RankFusionProcessor rankFusionProcessor = new RankFusionProcessor()) {
            rankFusionProcessor.setSearcher(new TestMainSearcher(allRecordCount));
            rankFusionProcessor.register(new TestSubSearcher(0, 0, 0));
            rankFusionProcessor.init();

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(0, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(10, list.size());
                assertEquals(10, list.getAllRecordCount());
                assertEquals(1, list.getAllPageCount());
                assertEquals(10, list.getCurrentEndRecordNumber());
                assertEquals(1, list.getCurrentPageNumber());
                assertEquals(1, list.getCurrentStartRecordNumber());
                assertEquals(offset, list.getOffset());
                assertEquals(100, list.getPageSize());
                assertEquals(0, list.getStart());
            } else {
                fail();
            }
        }
    }

    @Test
    public void test_1searcher0_1000docs_100size() throws Exception {
        String query = "*";
        int allRecordCount = 1000;
        int pageSize = 100;
        int offset = 0;
        try (RankFusionProcessor rankFusionProcessor = new RankFusionProcessor()) {
            rankFusionProcessor.setSearcher(new TestMainSearcher(allRecordCount));
            rankFusionProcessor.register(new TestSubSearcher(0, 0, 0));
            rankFusionProcessor.init();

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(0, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(pageSize, list.size());
                assertEquals(1000, list.getAllRecordCount());
                assertEquals(10, list.getAllPageCount());
                assertEquals(100, list.getCurrentEndRecordNumber());
                assertEquals(1, list.getCurrentPageNumber());
                assertEquals(1, list.getCurrentStartRecordNumber());
                assertEquals(offset, list.getOffset());
                assertEquals(100, list.getPageSize());
                assertEquals(0, list.getStart());
            } else {
                fail();
            }
        }
    }

    @Test
    public void test_1searcher10_0docs_100size() throws Exception {
        String query = "*";
        int allRecordCount = 0;
        int pageSize = 100;
        int offset = 10;
        try (RankFusionProcessor rankFusionProcessor = new RankFusionProcessor()) {
            rankFusionProcessor.setSearcher(new TestMainSearcher(allRecordCount));
            rankFusionProcessor.register(new TestSubSearcher(10, 0, 0));
            rankFusionProcessor.init();

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(0, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(10, list.size());
                assertEquals(10, list.getAllRecordCount());
                assertEquals(1, list.getAllPageCount());
                assertEquals(10, list.getCurrentEndRecordNumber());
                assertEquals(1, list.getCurrentPageNumber());
                assertEquals(1, list.getCurrentStartRecordNumber());
                assertEquals(offset, list.getOffset());
                assertEquals(100, list.getPageSize());
                assertEquals(0, list.getStart());
            } else {
                fail();
            }
        }
    }

    @Test
    public void test_1searcher10_10docs_100size() throws Exception {
        String query = "*";
        int allRecordCount = 10;
        int pageSize = 100;
        int offset = 0;
        try (RankFusionProcessor rankFusionProcessor = new RankFusionProcessor()) {
            rankFusionProcessor.setSearcher(new TestMainSearcher(allRecordCount));
            rankFusionProcessor.register(new TestSubSearcher(10, 0, 0));
            rankFusionProcessor.init();

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(0, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(10, list.size());
                assertEquals(10, list.getAllRecordCount());
                assertEquals(1, list.getAllPageCount());
                assertEquals(10, list.getCurrentEndRecordNumber());
                assertEquals(1, list.getCurrentPageNumber());
                assertEquals(1, list.getCurrentStartRecordNumber());
                assertEquals(offset, list.getOffset());
                assertEquals(100, list.getPageSize());
                assertEquals(0, list.getStart());
            } else {
                fail();
            }
        }
    }

    @Test
    public void test_1searcher10_1000docs_100size() throws Exception {
        String query = "*";
        int allRecordCount = 1000;
        int pageSize = 100;
        int offset = 0;
        try (RankFusionProcessor rankFusionProcessor = new RankFusionProcessor()) {
            rankFusionProcessor.setSearcher(new TestMainSearcher(allRecordCount));
            rankFusionProcessor.register(new TestSubSearcher(10, 0, 0));
            rankFusionProcessor.init();

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(0, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(pageSize, list.size());
                assertEquals(1000, list.getAllRecordCount());
                assertEquals(10, list.getAllPageCount());
                assertEquals(100, list.getCurrentEndRecordNumber());
                assertEquals(1, list.getCurrentPageNumber());
                assertEquals(1, list.getCurrentStartRecordNumber());
                assertEquals(offset, list.getOffset());
                assertEquals(100, list.getPageSize());
                assertEquals(0, list.getStart());
            } else {
                fail();
            }
        }
    }

    @Test
    public void test_1searcher1000_0docs_100size() throws Exception {
        String query = "*";
        int allRecordCount = 0;
        int pageSize = 100;
        int offset = 100;
        try (RankFusionProcessor rankFusionProcessor = new RankFusionProcessor()) {
            rankFusionProcessor.setSearcher(new TestMainSearcher(allRecordCount));
            rankFusionProcessor.register(new TestSubSearcher(0, 0, 1000));
            rankFusionProcessor.init();

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(0, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(pageSize, list.size());
                assertEquals(100, list.getAllRecordCount());
                assertEquals(1, list.getAllPageCount());
                assertEquals(100, list.getCurrentEndRecordNumber());
                assertEquals(1, list.getCurrentPageNumber());
                assertEquals(1, list.getCurrentStartRecordNumber());
                assertEquals(offset, list.getOffset());
                assertEquals(100, list.getPageSize());
                assertEquals(0, list.getStart());
            } else {
                fail();
            }
        }
    }

    @Test
    public void test_1searcher1000_10docs_100size() throws Exception {
        String query = "*";
        int allRecordCount = 10;
        int pageSize = 100;
        int offset = 90;
        try (RankFusionProcessor rankFusionProcessor = new RankFusionProcessor()) {
            rankFusionProcessor.setSearcher(new TestMainSearcher(allRecordCount));
            rankFusionProcessor.register(new TestSubSearcher(0, 0, 1000));
            rankFusionProcessor.init();

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(0, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(pageSize, list.size());
                assertEquals(100, list.getAllRecordCount());
                assertEquals(1, list.getAllPageCount());
                assertEquals(100, list.getCurrentEndRecordNumber());
                assertEquals(1, list.getCurrentPageNumber());
                assertEquals(1, list.getCurrentStartRecordNumber());
                assertEquals(offset, list.getOffset());
                assertEquals(100, list.getPageSize());
                assertEquals(0, list.getStart());
            } else {
                fail();
            }
        }
    }

    @Test
    public void test_1searcher1000_1000docs_100size() throws Exception {
        String query = "*";
        int allRecordCount = 1000;
        int pageSize = 100;
        int offset = 50;
        try (RankFusionProcessor rankFusionProcessor = new RankFusionProcessor()) {
            rankFusionProcessor.setSearcher(new TestMainSearcher(allRecordCount));
            rankFusionProcessor.register(new TestSubSearcher(0, 0, 1000));
            rankFusionProcessor.init();

            if (rankFusionProcessor.search(query, new TestSearchRequestParams(0, pageSize, 0),
                    OptionalThing.empty()) instanceof QueryResponseList list) {
                assertEquals(pageSize, list.size());
                assertEquals(1050, list.getAllRecordCount());
                assertEquals(11, list.getAllPageCount());
                assertEquals(100, list.getCurrentEndRecordNumber());
                assertEquals(1, list.getCurrentPageNumber());
                assertEquals(1, list.getCurrentStartRecordNumber());
                assertEquals(offset, list.getOffset());
                assertEquals(100, list.getPageSize());
                assertEquals(0, list.getStart());
            } else {
                fail();
            }
        }
    }

    @Test
    public void test_mainSearcher_propagatesInvalidAccessToken() throws Exception {
        // RoleQueryHelper raises this while the query is being built. The generic catch used to
        // swallow it and return an empty list, which reports a refused request as a successful
        // search of nothing and logs a stack trace for a caller-supplied credential every time.
        try (RankFusionProcessor rankFusionProcessor = new RankFusionProcessor()) {
            rankFusionProcessor.setSearcher(new RankFusionSearcher() {
                @Override
                protected SearchResult search(final String query, final SearchRequestParams params,
                        final OptionalThing<FessUserBean> userBean) {
                    throw new org.codelibs.fess.exception.InvalidAccessTokenException("invalid_token",
                            "The access token is not registered.");
                }
            });
            rankFusionProcessor.init();
            try {
                rankFusionProcessor.search("*", new TestSearchRequestParams(0, 10, 0), OptionalThing.empty());
                fail();
            } catch (final org.codelibs.fess.exception.InvalidAccessTokenException e) {
                // expected
            }
        }
    }

    @Test
    public void test_mainSearcherFailure_isADegradedAnswer() throws Exception {
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            processor.setSearcher(new FailingMainSearcher(searchEngineDown()));
            processor.init();
            assertDegraded(processor.search("q", new TestSearchRequestParams(0, 10, 0), OptionalThing.empty()));
        }
    }

    @Test
    public void test_mainSearcherFailure_isADegradedAnswerWithAnotherSearcher() throws Exception {
        // The shape a search takes when it is not fused in the search engine - a sort, an advanced
        // search - and the one the engine-side fusion falls back to. It used to answer 0 hits with
        // partial=false, a complete-looking result, where the single-searcher shape above did not.
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            processor.setSearcher(new FailingMainSearcher(searchEngineDown()));
            processor.register(new TestSubSearcher(0, 0, 0));
            processor.init();
            assertDegraded(processor.search("q", new TestSearchRequestParams(0, 10, 0), OptionalThing.empty()));
        }
    }

    @Test
    public void test_mainSearcherFailure_isADegradedAnswerWhenTheSearchIsSorted() throws Exception {
        givenEngineFusion("");
        final FailingFusingMainSearcher main = new FailingFusingMainSearcher(searchEngineDown());
        try (RankFusionProcessor processor = newEngineFusionProcessor(main, new EmptyBranchSearcher())) {
            assertDegraded(processor.search("q", sortedParams(0), OptionalThing.empty()));
        }
        assertEquals(0, main.fusedCount.get(), "a sorted search is not fused in the search engine");
    }

    @Test
    public void test_mainSearcherFailure_isADegradedAnswerWhenTheFusedSearchFailsToo() throws Exception {
        // The engine-side fused request fails, Fess falls back to fusing by itself, and the main
        // searcher fails again there.
        givenEngineFusion("");
        final FailingFusingMainSearcher main = new FailingFusingMainSearcher(searchEngineDown());
        try (RankFusionProcessor processor = newEngineFusionProcessor(main, new EmptyBranchSearcher())) {
            assertDegraded(processor.search("q", fusionParams(0), OptionalThing.empty()));
        }
        assertEquals(0, main.fusedCount.get(), "the fused request must have failed");
    }

    @Test
    public void test_mainSearcherFailure_logsTheQueryOnOneLine() throws Exception {
        RankFusionModes.use("keyword");
        final LogCapturingAppender appender = LogCapturingAppender.attach(RankFusionProcessor.class);
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            processor.setSearcher(new FailingMainSearcher(searchEngineDown()));
            processor.init();
            processor.search("first\nsecond", new TestSearchRequestParams(0, 10, 0), OptionalThing.empty());
            assertEquals(java.util.List.of("Main searcher failed to execute search for query: first?second"),
                    appender.messagesAt(org.apache.logging.log4j.Level.WARN));
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_mainSearcherFailure_logsTheQueryOnOneLineWhenTheFusedSearchFails() throws Exception {
        givenEngineFusion("");
        final LogCapturingAppender appender = LogCapturingAppender.attach(RankFusionProcessor.class);
        try (RankFusionProcessor processor =
                newEngineFusionProcessor(new FailingFusingMainSearcher(searchEngineDown()), new EmptyBranchSearcher())) {
            processor.search("first\nsecond", fusionParams(0), OptionalThing.empty());
            final java.util.List<String> warnings = appender.messagesAt(org.apache.logging.log4j.Level.WARN);
            assertTrue(
                    warnings.stream()
                            .anyMatch(m -> m.equals("A fused search failed; falling back to rank fusion in Fess. query=first?second")),
                    warnings.toString());
            assertTrue(warnings.stream().noneMatch(m -> m.contains("\n")), warnings.toString());
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_mainSearcherRefusal_isStillRethrownWithAnotherSearcher() throws Exception {
        // These say the request was refused, not that the searcher broke, and are not degraded.
        final RuntimeException[] refusals = { engineError("bad request"), new ResultOffsetExceededException("too deep"),
                new InvalidAccessTokenException("invalid_token", "The access token is not registered.") };
        for (final RuntimeException refusal : refusals) {
            try (RankFusionProcessor processor = new RankFusionProcessor()) {
                processor.setSearcher(new FailingMainSearcher(refusal));
                processor.register(new TestSubSearcher(0, 0, 0));
                processor.init();
                try {
                    processor.search("q", new TestSearchRequestParams(0, 10, 0), OptionalThing.empty());
                    fail(refusal.getClass().getSimpleName());
                } catch (final RuntimeException e) {
                    assertSame(refusal, e);
                }
            }
        }
    }

    /** The failure of the search engine client when the search engine cannot be reached. */
    private static RuntimeException searchEngineDown() {
        return new CurlException("Failed to access the content.", new ConnectException("Connection refused"));
    }

    /** An answer that says the search could not be run: no hits, no exact total, and not complete. */
    private void assertDegraded(final List<Map<String, Object>> documentItems) {
        if (documentItems instanceof final QueryResponseList list) {
            assertEquals(0, list.size());
            assertEquals(0, list.getAllRecordCount());
            assertEquals(Relation.GREATER_THAN_OR_EQUAL_TO.toString(), list.getAllRecordCountRelation());
            assertTrue(list.isPartialResults(), "a search that did not run is not a complete result");
            assertFalse(list.isTimedOut());
        } else {
            fail();
        }
    }

    @Test
    public void test_engineFusion_buildsTheSubQueryOnceWhenFused() throws Exception {
        givenEngineFusion("");
        final FusingMainSearcher main = new FusingMainSearcher();
        final CountingSubSearcher sub = new CountingSubSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(main, sub)) {
            processor.search("q", fusionParams(0), OptionalThing.empty());
        }
        assertEquals(1, main.fusedCount.get());
        assertEquals(1, sub.buildCount.get());
        assertEquals(0, sub.searchCount.get());
    }

    @Test
    public void test_engineFusion_refusesAPagePastThePaginationDepth() throws Exception {
        givenEngineFusion("");
        final FusingMainSearcher main = new FusingMainSearcher();
        final CountingSubSearcher sub = new CountingSubSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(main, sub)) {
            // a second page of 10 starts past the depth of 10: it is refused the way a page past
            // index.max_result_window is, not answered with keyword-only results
            assertThrows(InvalidQueryException.class, () -> processor.search("q", fusionParams(10), OptionalThing.empty()));
        }
        assertEquals(0, main.fusedCount.get());
        assertEquals(0, sub.searchCount.get(), "a page past the depth must not be answered by Fess-side fusion");
    }

    @Test
    public void test_engineFusion_buildsTheBranchWithoutAWindowOfItsOwn() throws Exception {
        givenEngineFusion("", 1000, 10000);
        final CountingSubSearcher sub = new CountingSubSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(new FusingMainSearcher(), sub)) {
            processor.search("q", fusionParams(990), OptionalThing.empty());
        }
        // the engine pages the fused list; sized to nothing, the semantic branch asks each shard
        // for content_chunker.search.knn.k neighbours instead of the pagination depth
        assertEquals(1, sub.buildCount.get());
        assertEquals(0, sub.builtWith.getStartPosition());
        assertEquals(0, sub.builtWith.getPageSize());
    }

    @Test
    public void test_engineFusion_stopsThePagerAtThePaginationDepth() throws Exception {
        givenEngineFusion("", 1000, 10000);
        // the fused list of one shard, and of five shards whose union is larger: the pager stops
        // at the depth either way
        for (final int total : new int[] { 1500, 5000 }) {
            try (RankFusionProcessor processor = newEngineFusionProcessor(new FusingMainSearcher(total), new CountingSubSearcher())) {
                final QueryResponseList first = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
                // the count is reported as the engine counted it
                assertEquals(total, (int) first.getAllRecordCount());
                assertEquals(Relation.GREATER_THAN_OR_EQUAL_TO.toString(), first.getAllRecordCountRelation());
                assertEquals(100, first.getAllPageCount());
                assertTrue(first.isExistNextPage());

                final QueryResponseList last = (QueryResponseList) processor.search("q", fusionParams(990), OptionalThing.empty());
                assertEquals(10, last.size());
                assertEquals(100, last.getAllPageCount());
                assertEquals(100, last.getCurrentPageNumber());
                assertFalse(last.isExistNextPage(), "no page is offered past the depth");
                assertEquals("100", last.getPageNumberList().get(last.getPageNumberList().size() - 1));
                assertEquals(1000, last.getCurrentEndRecordNumber());

                assertThrows(InvalidQueryException.class, () -> processor.search("q", fusionParams(1000), OptionalThing.empty()));
            }
        }
    }

    @Test
    public void test_engineFusion_countBelowTheDepthIsExact() throws Exception {
        givenEngineFusion("", 1000, 10000);
        try (RankFusionProcessor processor = newEngineFusionProcessor(new FusingMainSearcher(300), new CountingSubSearcher())) {
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
            assertEquals(300, list.getAllRecordCount());
            assertEquals(Relation.EQUAL_TO.toString(), list.getAllRecordCountRelation());
            assertEquals(30, list.getAllPageCount());
        }
    }

    @Test
    public void test_engineFusion_countAtTheDepthIsALowerBound() throws Exception {
        givenEngineFusion("", 1000, 10000);
        try (RankFusionProcessor processor = newEngineFusionProcessor(new FusingMainSearcher(1000), new CountingSubSearcher())) {
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
            // once a branch matches the depth, the engine can count fewer hits than match and
            // still call the count exact
            assertEquals(1000, list.getAllRecordCount());
            assertEquals(Relation.GREATER_THAN_OR_EQUAL_TO.toString(), list.getAllRecordCountRelation());
            assertEquals(100, list.getAllPageCount());
        }
    }

    @Test
    public void test_engineFusion_pagerNeverPassesTheResultWindow() throws Exception {
        givenEngineFusion("", 20000, 10000);
        try (RankFusionProcessor processor = newEngineFusionProcessor(new FusingMainSearcher(50000), new CountingSubSearcher())) {
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
            assertEquals(1000, list.getAllPageCount());
            assertThrows(InvalidQueryException.class, () -> processor.search("q", fusionParams(10000), OptionalThing.empty()));
        }
    }

    @Test
    public void test_searchesThatAreNotFusedInTheEngineKeepTheirPager() throws Exception {
        // engine-side fusion off: Fess fuses, and pages as far as the index lets it
        givenEngineFusion("", 1000, 10000, false);
        try (RankFusionProcessor processor = newEngineFusionProcessor(new TestMainSearcher(5000), new TestSubSearcher(0, 0, 0))) {
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(990), OptionalThing.empty());
            assertEquals(500, list.getAllPageCount());
            assertTrue(list.isExistNextPage());
            assertEquals(Relation.EQUAL_TO.toString(), list.getAllRecordCountRelation());
            final QueryResponseList past = (QueryResponseList) processor.search("q", fusionParams(1000), OptionalThing.empty());
            assertEquals(10, past.size(), "a page past the depth is answered as before");
        }
        // on, but the search cannot be fused in the engine
        givenEngineFusion("", 1000, 10000);
        try (RankFusionProcessor processor = newEngineFusionProcessor(new FusingMainSearcher(5000), new CountingSubSearcher())) {
            final QueryResponseList list = (QueryResponseList) processor.search("q", sortedParams(990), OptionalThing.empty());
            assertEquals(500, list.getAllPageCount());
            assertTrue(list.isExistNextPage());
        }
        // a single searcher: no fusion at all
        final RankFusionProcessor single = new RankFusionProcessor();
        single.setSearcher(new TestMainSearcher(5000));
        single.init();
        try (single) {
            final QueryResponseList list = (QueryResponseList) single.search("q", fusionParams(990), OptionalThing.empty());
            assertEquals(500, list.getAllPageCount());
            assertEquals(Relation.EQUAL_TO.toString(), list.getAllRecordCountRelation());
        }
    }

    @Test
    public void test_engineFusion_doesNotBuildTheSubQueryWithUnusableWeights() throws Exception {
        givenEngineFusion("fusing_main:0.5,counting_sub:0.4");
        final FusingMainSearcher main = new FusingMainSearcher();
        final CountingSubSearcher sub = new CountingSubSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(main, sub)) {
            processor.search("q", fusionParams(0), OptionalThing.empty());
        }
        assertEquals(0, main.fusedCount.get());
        assertEquals(0, sub.buildCount.get(), "weights that can never be used must be refused before a branch is built");
        assertEquals(1, sub.searchCount.get());
    }

    @Test
    public void test_engineFusion_aSearchThatIsNotFusedDoesNotWarn() throws Exception {
        givenEngineFusion("");
        final LogCapturingAppender appender = LogCapturingAppender.attach(RankFusionProcessor.class);
        try (RankFusionProcessor processor = newEngineFusionProcessor(new FusingMainSearcher(), new CountingSubSearcher())) {
            processor.search("q", sortedParams(0), OptionalThing.empty());
            // a sorted search is a property of this search, not of the main searcher
            assertTrue(appender.warnings().isEmpty(), appender.warnings().toString());
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_engineFusion_warnsOnEverySearchWhenTheMainSearcherCannotFuse() throws Exception {
        givenEngineFusion("");
        final CountingSubSearcher sub = new CountingSubSearcher();
        final LogCapturingAppender appender = LogCapturingAppender.attach(RankFusionProcessor.class);
        try (RankFusionProcessor processor = newEngineFusionProcessor(new TestMainSearcher(100), sub)) {
            processor.search("q", fusionParams(0), OptionalThing.empty());
            processor.search("q", fusionParams(0), OptionalThing.empty());
            // reported for every search, so it is not lost after the first one since startup
            assertEquals(2, appender.warnings().size(), appender.warnings().toString());
        } finally {
            appender.detach();
        }
        assertEquals(0, sub.buildCount.get());
    }

    // -------------------------------------------------------------------------------------
    //                                        the query is embedded once, however the search ends
    //                                        ----------------------------------------------------

    @Test
    public void test_engineFusion_embedsTheQueryOnceWhenFused() throws Exception {
        givenEngineFusion("fusing_main:0.5,semantic_chunk:0.5");
        final RefusingMainSearcher main = new RefusingMainSearcher();
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(main, semantic)) {
            processor.search("q", fusionParams(0), OptionalThing.empty());
        }
        assertEquals(1, main.fusedCount.get());
        assertEquals(0, semantic.searchCount.get());
        assertEquals(1, semantic.embedCount.get());
    }

    @Test
    public void test_engineFusion_embedsTheQueryOnceWhenFusedByFess() throws Exception {
        givenEngineFusion("", 10, 10000, false);
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(new RefusingMainSearcher(), semantic)) {
            processor.search("q", fusionParams(0), OptionalThing.empty());
        }
        assertEquals(1, semantic.searchCount.get());
        assertEquals(1, semantic.embedCount.get());
    }

    @Test
    public void test_engineFusion_embedsTheQueryOnceWhenTheWeightsAreRefusedBeforeABranchIsBuilt() throws Exception {
        givenEngineFusion("fusing_main:0.5,semantic_chunk:0.6");
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(new RefusingMainSearcher(), semantic)) {
            processor.search("q", fusionParams(0), OptionalThing.empty());
        }
        assertEquals(0, semantic.buildCount.get());
        assertEquals(1, semantic.searchCount.get());
        assertEquals(1, semantic.embedCount.get());
    }

    @Test
    public void test_engineFusion_embedsTheQueryOnceWhenTheCombinationTechniqueIsUnknown() throws Exception {
        givenEngineFusion("fusing_main:0.5,semantic_chunk:0.5");
        combinationTechnique = "median";
        assertFallsBackToFessWithOneEmbedding(new RefusingMainSearcher(), fusionParams(0));
    }

    @Test
    public void test_engineFusion_embedsTheQueryOnceWhenZScoreIsCombinedWithAMeanTheEngineRejects() throws Exception {
        givenEngineFusion("");
        combinationTechnique = "geometric_mean";
        normalizationTechnique = "z_score";
        assertFallsBackToFessWithOneEmbedding(new RefusingMainSearcher(), fusionParams(0));
    }

    @Test
    public void test_engineFusion_embedsTheQueryOnceWhenTheWeightsNameOnlySomeOfTheBranches() throws Exception {
        // sums to 1.0 and names this searcher, so it passes the check made before a branch is built,
        // and then does not match the two branches that take part
        givenEngineFusion("fusing_main:1.0");
        assertFallsBackToFessWithOneEmbedding(new RefusingMainSearcher(), fusionParams(0));
    }

    @Test
    public void test_engineFusion_embedsTheQueryOnceWhenTheEngineRejectsALaterPage() throws Exception {
        givenEngineFusion("fusing_main:0.5,semantic_chunk:0.5", 1000, 10000);
        final RefusingMainSearcher main = new RefusingMainSearcher();
        main.refusal = engineError("a page past the last fused hit");
        assertFallsBackToFessWithOneEmbedding(main, fusionParams(50));
    }

    @Test
    public void test_engineFusion_embedsTheQueryOnceWhenTheSearchEngineDoesNotKnowTheHybridQuery() throws Exception {
        givenEngineFusion("fusing_main:0.5,semantic_chunk:0.5");
        final RefusingMainSearcher main = new RefusingMainSearcher();
        main.refusal = engineError("unknown query [hybrid]");
        assertFallsBackToFessWithOneEmbedding(main, fusionParams(0));
    }

    @Test
    public void test_engineFusion_embedsTheQueryOnceWhenAPageAtTheDepthIsRetried() throws Exception {
        givenEngineFusion("fusing_main:0.5,semantic_chunk:0.5", 1000, 10000);
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(new RefusingMainSearcher(), semantic)) {
            // the page starts at the depth: refused once the branch is built, and SearchHelper
            // runs the search a second time with the query escaped
            assertThrows(InvalidQueryException.class, () -> processor.search("q", fusionParams(1000), OptionalThing.empty()));
            assertThrows(InvalidQueryException.class, () -> processor.search("q", fusionParams(1000), OptionalThing.empty()));
        }
        assertEquals(2, semantic.buildCount.get());
        assertEquals(1, semantic.embedCount.get());
    }

    @Test
    public void test_engineFusion_embedsTheQueryOfEachRequestOnce() throws Exception {
        givenEngineFusion("fusing_main:0.5,semantic_chunk:0.5");
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(new RefusingMainSearcher(), semantic)) {
            processor.search("q", fusionParams(0), OptionalThing.empty());
            final ExternalContext externalContext = SingletonLaContainerFactory.getExternalContext();
            final Object current = externalContext.getRequest();
            externalContext.setRequest(new MockletHttpServletRequestImpl(getMockRequest().getServletContext(), "/search"));
            try {
                processor.search("q", fusionParams(0), OptionalThing.empty());
            } finally {
                externalContext.setRequest(current);
            }
        }
        assertEquals(2, semantic.embedCount.get(), "the embedding of one request is not another request's");
    }

    // -------------------------------------------------------------------------------------
    //                                  a semantic branch that could not run is reported partial
    //                                  ---------------------------------------------------------

    @Test
    public void test_fessFusion_aFailedEmbeddingMakesTheResultsPartial() throws Exception {
        givenEngineFusion("", 10, 10000, false);
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher();
        semantic.embedFailure = new EmbeddingException("provider answered 500");
        try (RankFusionProcessor processor = newEngineFusionProcessor(new TestMainSearcher(100), semantic)) {
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
            assertEquals(10, list.size(), "the keyword results are still answered");
            assertEquals(100, list.getAllRecordCount());
            assertTrue(list.isPartialResults(), "the results lack the semantic branch, so they are not complete");
            assertFalse(list.isTimedOut());
            assertFalse(list.isShardFailed());
        }
    }

    @Test
    public void test_fessFusion_aProviderThatIsDownMakesTheResultsPartial() throws Exception {
        // once the availability check of the provider notices an outage, the branch no longer tries
        // to embed, and the results must not turn complete again
        givenEngineFusion("", 10, 10000, false);
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher();
        semantic.providerDown = true;
        try (RankFusionProcessor processor = newEngineFusionProcessor(new TestMainSearcher(100), semantic)) {
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
            assertEquals(10, list.size());
            assertTrue(list.isPartialResults());
        }
        assertEquals(0, semantic.embedCount.get());
    }

    @Test
    public void test_fessFusion_aRejectedVectorRequestMakesTheResultsPartial() throws Exception {
        // Unlike another searcher's rejection (test_capacityRejection_ofAnotherSearcher_isRethrown),
        // the semantic branch keeps the keyword results when the search engine has no capacity
        // for its own request, and says that they lack the semantic ones.
        givenEngineFusion("", 10, 10000, false);
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher() {
            @Override
            protected OptionalEntity<SearchResponse> sendRequest(final SearchRequestParams params,
                    final SearchCondition<SearchRequestBuilder> condition) {
                throw capacityRejection();
            }
        };
        try (RankFusionProcessor processor = newEngineFusionProcessor(new TestMainSearcher(100), semantic)) {
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
            assertEquals(10, list.size(), "the keyword results are still answered");
            assertTrue(list.isPartialResults());
            assertFalse(list.isTimedOut());
        }
        assertEquals(1, semantic.searchCount.get());
    }

    @Test
    public void test_fessFusion_aSemanticBranchThatRanIsComplete() throws Exception {
        givenEngineFusion("", 10, 10000, false);
        try (RankFusionProcessor processor = newEngineFusionProcessor(new TestMainSearcher(100), new EmbeddingSemanticSearcher())) {
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
            assertFalse(list.isPartialResults(), "a semantic branch that ran and found nothing leaves the results complete");
        }
    }

    @Test
    public void test_engineFusion_aFailedEmbeddingMakesTheResultsPartial() throws Exception {
        givenEngineFusion("");
        final FusingMainSearcher main = new FusingMainSearcher();
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher();
        semantic.embedFailure = new EmbeddingException("connection refused");
        try (RankFusionProcessor processor = newEngineFusionProcessor(main, semantic)) {
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
            assertEquals(10, list.size(), "the keyword results are still answered");
            assertTrue(list.isPartialResults(), "the results lack the semantic branch, so they are not complete");
            assertFalse(list.isTimedOut());
        }
        assertEquals(0, main.fusedCount.get(), "with no branch left there is nothing to fuse");
        assertEquals(0, semantic.searchCount.get(), "the failed branch is not run again by Fess");
    }

    @Test
    public void test_engineFusion_aProviderThatIsDownMakesTheResultsPartial() throws Exception {
        givenEngineFusion("");
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher();
        semantic.providerDown = true;
        try (RankFusionProcessor processor = newEngineFusionProcessor(new FusingMainSearcher(), semantic)) {
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
            assertEquals(10, list.size());
            assertTrue(list.isPartialResults());
        }
    }

    @Test
    public void test_engineFusion_aFailedBranchBesideAWorkingOneMakesTheFusedResultsPartial() throws Exception {
        givenEngineFusion("");
        final FusingMainSearcher main = new FusingMainSearcher();
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher();
        semantic.embedFailure = new EmbeddingException("provider answered 500");
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            processor.setSearcher(main);
            processor.register(new CountingSubSearcher());
            processor.register(semantic);
            processor.init();
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
            assertTrue(list.isPartialResults());
            assertFalse(list.isTimedOut());
        }
        assertEquals(1, main.fusedCount.get(), "the branch that was built is still fused");
    }

    @Test
    public void test_engineFusion_aBranchThatDeclinesLeavesTheResultsComplete() throws Exception {
        givenEngineFusion("");
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher() {
            @Override
            protected boolean isSearchEnabled() {
                return false;
            }
        };
        try (RankFusionProcessor processor = newEngineFusionProcessor(new FusingMainSearcher(), semantic)) {
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
            assertFalse(list.isPartialResults(), "a branch that does not apply is not missing");
        }
    }

    @Test
    public void test_engineFusion_anEmbeddingThatDoesNotAnswerIsCutByTheTimeout() throws Exception {
        givenEngineFusion("");
        rankFusionTimeout = 200;
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher();
        semantic.embedDelayMillis = 5000;
        try (RankFusionProcessor processor = newEngineFusionProcessor(new FusingMainSearcher(), semantic)) {
            final long start = System.currentTimeMillis();
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
            final long elapsed = System.currentTimeMillis() - start;
            assertTrue(elapsed < 3000, "the search waited " + elapsed + "ms for an embedding that does not answer");
            assertEquals(10, list.size());
            assertTrue(list.isPartialResults());
            assertTrue(list.isTimedOut(), "a branch left out for the timeout is reported as a timeout");
        }
    }

    @Test
    public void test_engineFusion_theBranchIsBuiltWithTheRequestOfTheSearch() throws Exception {
        // the branch builds its permission filter and keeps its embedding from the request, so a
        // pool thread must see the request of the search
        givenEngineFusion("");
        final Object request = SingletonLaContainerFactory.getExternalContext().getRequest();
        assertNotNull(request);
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(new FusingMainSearcher(), semantic)) {
            processor.search("q", fusionParams(0), OptionalThing.empty());
        }
        assertEquals(1, semantic.buildCount.get());
        assertSame(request, semantic.requestSeenOnBuild);
    }

    @Test
    public void test_capacityRejection_ofTheMainSearcher_isRethrown() throws Exception {
        // The search engine is out of capacity, not the searcher broken: answering a degraded 200
        // would hide it from a caller that can retry.
        final RuntimeException rejection = capacityRejection();
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            processor.setSearcher(searcherThrowing(rejection));
            processor.init();
            assertRejectionReachesTheCaller(processor, rejection, new TestSearchRequestParams(0, 10, 0));
        }
    }

    @Test
    public void test_capacityRejection_ofTheMainSearcher_isRethrownWithAnotherSearcher() throws Exception {
        final RuntimeException rejection = capacityRejection();
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            processor.setSearcher(searcherThrowing(rejection));
            processor.register(new TestSubSearcher(0, 0, 0));
            processor.init();
            assertRejectionReachesTheCaller(processor, rejection, new TestSearchRequestParams(0, 10, 0));
        }
    }

    @Test
    public void test_capacityRejection_ofAnotherSearcher_isRethrown() throws Exception {
        final RuntimeException rejection = capacityRejection();
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            processor.setSearcher(new TestMainSearcher(10));
            processor.register(searcherThrowing(rejection));
            processor.init();
            assertRejectionReachesTheCaller(processor, rejection, new TestSearchRequestParams(0, 10, 0));
        }
    }

    @Test
    public void test_capacityRejection_ofTheFusedSearch_isRethrownNotRetriedByFess() throws Exception {
        // Falling back to fusing in Fess would send the search engine the same work again.
        givenEngineFusion("");
        final RuntimeException rejection = capacityRejection();
        final RefusingMainSearcher main = new RefusingMainSearcher();
        main.refusal = rejection;
        final CountingSubSearcher sub = new CountingSubSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(main, sub)) {
            assertRejectionReachesTheCaller(processor, rejection, fusionParams(0));
        }
        assertEquals(0, sub.searchCount.get(), "Fess must not have fused the search itself");
    }

    /** A search engine that refuses a search for lack of capacity, as the search engine client reports it. */
    private static RuntimeException capacityRejection() {
        return new org.codelibs.fess.exception.SearchEngineUnavailableException("The search engine is out of capacity.",
                new OpenSearchStatusException("OpenSearch exception [type=circuit_breaking_exception, reason=[parent] Data too large]",
                        RestStatus.TOO_MANY_REQUESTS, null));
    }

    private static RankFusionSearcher searcherThrowing(final RuntimeException failure) {
        return new RankFusionSearcher() {
            {
                name = "throwing";
            }

            @Override
            protected SearchResult search(final String query, final SearchRequestParams params,
                    final OptionalThing<FessUserBean> userBean) {
                throw failure;
            }
        };
    }

    private void assertRejectionReachesTheCaller(final RankFusionProcessor processor, final RuntimeException rejection,
            final SearchRequestParams params) {
        try {
            processor.search("q", params, OptionalThing.empty());
            fail("a capacity rejection must reach the caller instead of becoming a degraded answer");
        } catch (final RuntimeException e) {
            assertEquals(rejection, e);
        }
    }

    /** A bad request of the search engine, as the search engine client reports it. */
    private static InvalidQueryException engineError(final String reason) {
        final OpenSearchStatusException cause =
                new OpenSearchStatusException("OpenSearch exception [reason=" + reason + "]", RestStatus.BAD_REQUEST, null);
        return new InvalidQueryException(messages -> messages.addErrorsInvalidQueryCannotProcess(UserMessages.GLOBAL_PROPERTY_KEY),
                "Failed to process the query.", cause);
    }

    /** Runs a search that the search engine side cannot fuse and checks that Fess fused it with one embedding. */
    private void assertFallsBackToFessWithOneEmbedding(final RefusingMainSearcher main, final SearchRequestParams params) throws Exception {
        final EmbeddingSemanticSearcher semantic = new EmbeddingSemanticSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(main, semantic)) {
            processor.search("q", params, OptionalThing.empty());
        }
        assertEquals(0, main.fusedCount.get(), "the search must not have been fused by the engine");
        assertEquals(1, semantic.searchCount.get(), "the search must have been fused by Fess");
        assertEquals(1, semantic.embedCount.get(), "the query must be embedded once");
    }

    private static SearchRequestParams fusionParams(final int start) {
        return new TestSearchRequestParams(start, 10, 0) {
            @Override
            public Map<String, String[]> getConditions() {
                return Map.of();
            }
        };
    }

    private static SearchRequestParams sortedParams(final int start) {
        return new TestSearchRequestParams(start, 10, 0) {
            @Override
            public Map<String, String[]> getConditions() {
                return Map.of();
            }

            @Override
            public String getSort() {
                return "last_modified.desc";
            }
        };
    }

    private RankFusionProcessor newEngineFusionProcessor(final RankFusionSearcher main, final RankFusionSearcher sub) {
        final RankFusionProcessor processor = new RankFusionProcessor();
        processor.setSearcher(main);
        processor.register(sub);
        processor.init();
        return processor;
    }

    @Test
    public void test_keywordMode_fusesAnAddedSearcherInFess() throws Exception {
        givenEngineFusion("");
        RankFusionModes.use("keyword");
        final FusingMainSearcher main = new FusingMainSearcher();
        final CountingSubSearcher sub = new CountingSubSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(main, sub)) {
            processor.search("q", fusionParams(0), OptionalThing.empty());
        }
        assertEquals(0, sub.buildCount.get(), "keyword mode builds no sub query");
        assertEquals(1, sub.searchCount.get(), "a searcher that registered itself still takes part");
        assertEquals(0, main.fusedCount.get(), "the search engine fuses nothing");
    }

    @Test
    public void test_legacyMode_fusesInFessOnly() throws Exception {
        givenEngineFusion("", 10, 10000, false);
        final FusingMainSearcher main = new FusingMainSearcher();
        final CountingSubSearcher sub = new CountingSubSearcher();
        try (RankFusionProcessor processor = newEngineFusionProcessor(main, sub)) {
            processor.search("q", fusionParams(0), OptionalThing.empty());
        }
        assertEquals(0, sub.buildCount.get(), "legacy mode builds no sub query");
        assertEquals(1, sub.searchCount.get(), "legacy mode runs the searcher itself");
        assertEquals(0, main.fusedCount.get(), "the search engine fuses nothing");
    }

    @Test
    public void test_fusionMode_reportsTheEnginesTotalAndStopsThePagerAt1023() throws Exception {
        givenEngineFusion("", 5000, 10000);
        RankFusionModes.use("fusion");
        final FusingMainSearcher main = new FusingMainSearcher(2000);
        try (RankFusionProcessor processor = newEngineFusionProcessor(main, new CountingSubSearcher())) {
            final QueryResponseList list = (QueryResponseList) processor.search("q", fusionParams(0), OptionalThing.empty());
            assertEquals(1, main.fusedCount.get(), "fusion mode fuses in the search engine");
            assertEquals(Relation.EQUAL_TO.toString(), list.getAllRecordCountRelation());
            assertEquals(2000, list.getAllRecordCount());
            assertThrows(InvalidQueryException.class, () -> processor.search("q", fusionParams(1023), OptionalThing.empty()));
        }
    }

    @Test
    public void test_getConfigurationWarnings_cleanSetup() throws Exception {
        for (final String mode : new String[] { "keyword", "hybrid" }) {
            RankFusionModes.use(mode);
            assertTrue(new RankFusionProcessor().getConfigurationWarnings().isEmpty(), mode);
        }
    }

    @Test
    public void test_getConfigurationWarnings_legacyModeIsDeprecated() throws Exception {
        final List<String> warnings = new RankFusionProcessor().getConfigurationWarnings();
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).startsWith("rank.fusion.mode=legacy is deprecated"), warnings.get(0));
    }

    @Test
    public void test_getConfigurationWarnings_removedSettingsAreReported() throws Exception {
        RankFusionModes.use("hybrid", "true");
        ComponentUtil.getSystemProperties().setProperty("content_chunker.search.enabled", "true");
        try {
            final List<String> warnings = new RankFusionProcessor().getConfigurationWarnings();
            assertEquals(2, warnings.size(), warnings.toString());
            assertTrue(warnings.get(0).startsWith("content_chunker.search.enabled was removed"), warnings.get(0));
            assertTrue(warnings.get(1).startsWith("rank.fusion.engine.enabled was removed"), warnings.get(1));
        } finally {
            ComponentUtil.getSystemProperties().remove("content_chunker.search.enabled");
        }
    }

    @Test
    public void test_getConfigurationWarnings_removedEngineKeyDoesNotAdviseHybridForEveryone() throws Exception {
        // an installation that only had the engine key on searched by keyword, so hybrid is not the answer for it
        RankFusionModes.use("keyword", "true");
        final List<String> warnings = new RankFusionProcessor().getConfigurationWarnings();
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("If semantic search or a searcher added by a plugin was in use"), warnings.get(0));
    }

    @Test
    public void test_getConfigurationWarnings_legacySearcherInTheAllowList() throws Exception {
        RankFusionModes.use("keyword");
        final String before = System.getProperty("rank.fusion.searchers");
        System.setProperty("rank.fusion.searchers", "default, legacy");
        try {
            final List<String> warnings = new RankFusionProcessor().getConfigurationWarnings();
            assertEquals(1, warnings.size(), warnings.toString());
            assertTrue(warnings.get(0).contains("unrelated to rank.fusion.mode=legacy"), warnings.get(0));
        } finally {
            if (before == null) {
                System.clearProperty("rank.fusion.searchers");
            } else {
                System.setProperty("rank.fusion.searchers", before);
            }
        }
    }

    @Test
    public void test_reportConfiguration_unknownModeIsAnError() throws Exception {
        RankFusionModes.use("fusoin");
        final LogCapturingAppender appender = LogCapturingAppender.attach(RankFusionProcessor.class);
        try {
            new RankFusionProcessor().reportConfiguration();
            final List<String> errors = appender.messagesAt(org.apache.logging.log4j.Level.ERROR);
            assertEquals(1, errors.size(), errors.toString());
            assertTrue(errors.get(0).contains("rank.fusion.mode='fusoin'"), errors.get(0));
        } finally {
            appender.detach();
        }
    }

    private String combinationTechnique = "rrf";

    private int rankFusionTimeout = 10000;

    private String normalizationTechnique = "min_max";

    private void givenEngineFusion(final String weights) {
        givenEngineFusion(weights, 10, 10000);
    }

    private void givenEngineFusion(final String weights, final int paginationDepth, final int maxResultWindow) {
        givenEngineFusion(weights, paginationDepth, maxResultWindow, true);
    }

    private void givenEngineFusion(final String weights, final int paginationDepth, final int maxResultWindow,
            final boolean engineEnabled) {
        // the semantic branch reads the additional query from it
        ComponentUtil.register(new org.codelibs.fess.helper.QueryHelper(), "queryHelper");
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getOrDefault(final String key, final String defaultValue) {
                return defaultValue;
            }

            @Override
            public String getRankFusionMode() {
                return engineEnabled ? "hybrid" : "legacy";
            }

            @Override
            public Integer getIndexerMaxResultWindowSizeAsInteger() {
                return Integer.valueOf(maxResultWindow);
            }

            @Override
            public String getRankFusionCombinationTechnique() {
                return combinationTechnique;
            }

            @Override
            public String getRankFusionNormalizationTechnique() {
                return normalizationTechnique;
            }

            @Override
            public String getRankFusionCombinationWeights() {
                return weights;
            }

            @Override
            public Integer getRankFusionPaginationDepthAsInteger() {
                return Integer.valueOf(paginationDepth);
            }

            @Override
            public Integer getRankFusionTimeoutAsInteger() {
                return Integer.valueOf(rankFusionTimeout);
            }

            @Override
            public Integer getPagingSearchPageMaxSizeAsInteger() {
                return Integer.valueOf(100);
            }

            @Override
            public Integer getRankFusionWindowSizeAsInteger() {
                return Integer.valueOf(200);
            }

            @Override
            public Integer getRankFusionRankConstantAsInteger() {
                return Integer.valueOf(20);
            }

            @Override
            public Integer getRankFusionThreadsAsInteger() {
                return Integer.valueOf(-1);
            }

            @Override
            public String getRankFusionScoreField() {
                return "rf_score";
            }

            @Override
            public String getIndexFieldId() {
                return ID_FIELD;
            }
        });
    }

    /**
     * A main searcher that fuses without a search engine: the fused request is answered by a
     * canned result instead of being sent.
     */
    static class FusingMainSearcher extends DefaultSearcher {

        final AtomicInteger fusedCount = new AtomicInteger();

        private final int allRecordCount;

        FusingMainSearcher() {
            this(100);
        }

        FusingMainSearcher(final int allRecordCount) {
            name = "fusing_main";
            this.allRecordCount = allRecordCount;
        }

        @Override
        protected SearchResult execute(final SearchRequestParams params, final SearchCondition<SearchRequestBuilder> condition) {
            return new TestMainSearcher(allRecordCount).search(null, params, OptionalThing.empty());
        }

        @Override
        protected Optional<SearchResult> searchWithSubQueries(final String query, final SearchRequestParams params,
                final OptionalThing<FessUserBean> userBean, final List<QueryBuilder> subQueries) {
            final Optional<SearchResult> result = super.searchWithSubQueries(query, params, userBean, subQueries);
            result.ifPresent(r -> fusedCount.incrementAndGet());
            return result;
        }
    }

    /**
     * A main searcher that fuses without a search engine, and refuses the fused request - the first
     * request it is asked to run - with the given failure.
     */
    static class RefusingMainSearcher extends FusingMainSearcher {

        RuntimeException refusal;

        private final AtomicInteger executed = new AtomicInteger();

        @Override
        protected SearchResult execute(final SearchRequestParams params, final SearchCondition<SearchRequestBuilder> condition) {
            if (executed.getAndIncrement() == 0 && refusal != null) {
                throw refusal;
            }
            return super.execute(params, condition);
        }
    }

    /**
     * The built-in semantic branch over a stub embedding provider, counting the queries it embeds,
     * the branches it builds and the searches it runs on its own.
     */
    static class EmbeddingSemanticSearcher extends SemanticChunkSearcher {

        final AtomicInteger embedCount = new AtomicInteger();

        final AtomicInteger buildCount = new AtomicInteger();

        final AtomicInteger searchCount = new AtomicInteger();

        private final StubProcessorSplitter splitter = new StubProcessorSplitter();

        /** Makes the provider fail every embedding, as a provider that refuses or answers 500 does. */
        volatile RuntimeException embedFailure;

        /** Makes the provider take this long to embed, as a provider that accepted the query and never replied does. */
        volatile long embedDelayMillis;

        /** Makes the provider configured but unavailable, as its availability check reports it during an outage. */
        volatile boolean providerDown;

        /** The request the branch saw while it built its query. */
        volatile Object requestSeenOnBuild;

        EmbeddingSemanticSearcher() {
            name = "semantic_chunk";
        }

        @Override
        protected boolean isEmbeddingProviderDown(final EmbeddingClientManager embeddingClientManager) {
            return providerDown;
        }

        @Override
        protected boolean isSearchEnabled() {
            return true;
        }

        @Override
        protected boolean isKnnIndexReady() {
            return false;
        }

        @Override
        protected StructuredQuerySplitter getQuerySplitter() {
            return splitter;
        }

        @Override
        protected EmbeddingClientManager getEmbeddingClientManager() {
            return new EmbeddingClientManager() {
                @Override
                public boolean available() {
                    return !providerDown;
                }

                @Override
                public float[] embedQuery(final String query) {
                    embedCount.incrementAndGet();
                    if (embedDelayMillis > 0) {
                        try {
                            Thread.sleep(embedDelayMillis);
                        } catch (final InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new EmbeddingException("interrupted", e);
                        }
                    }
                    if (embedFailure != null) {
                        throw embedFailure;
                    }
                    return new float[] { 0.1f, 0.2f };
                }
            };
        }

        @Override
        protected Optional<QueryBuilder> buildSubQuery(final String query, final SearchRequestParams params,
                final OptionalThing<FessUserBean> userBean) {
            buildCount.incrementAndGet();
            requestSeenOnBuild = LaRequestUtil.getOptionalRequest().orElse(null);
            return super.buildSubQuery(query, params, userBean);
        }

        @Override
        protected SearchResult search(final String query, final SearchRequestParams params, final OptionalThing<FessUserBean> userBean) {
            searchCount.incrementAndGet();
            return super.search(query, params, userBean);
        }

        @Override
        protected QueryBuilder buildSemanticQuery(final SemanticQueryContext context, final SearchRequestParams params) {
            return QueryBuilders.matchAllQuery();
        }

        @Override
        protected OptionalEntity<SearchResponse> sendRequest(final SearchRequestParams params,
                final SearchCondition<SearchRequestBuilder> condition) {
            return OptionalEntity.empty();
        }
    }

    /**
     * A branch that counts how often its query is built - for the semantic branch, each build
     * embeds the query - and how often it runs a search of its own.
     */
    static class CountingSubSearcher extends TestMainSearcher {

        final AtomicInteger buildCount = new AtomicInteger();

        final AtomicInteger searchCount = new AtomicInteger();

        SearchRequestParams builtWith;

        CountingSubSearcher() {
            super(100);
            name = "counting_sub";
        }

        @Override
        protected Optional<QueryBuilder> buildSubQuery(final String query, final SearchRequestParams params,
                final OptionalThing<FessUserBean> userBean) {
            buildCount.incrementAndGet();
            builtWith = params;
            return Optional.of(QueryBuilders.matchAllQuery());
        }

        @Override
        protected SearchResult search(final String query, final SearchRequestParams params, final OptionalThing<FessUserBean> userBean) {
            searchCount.incrementAndGet();
            return super.search(query, params, userBean);
        }
    }

    /** The WARN lines are written at the default level, so the query in them carries no user name or password of a URL. */
    @Test
    public void test_mainSearcherFailure_isWarnedWithoutTheUserInfoOfAUrl() throws Exception {
        RankFusionModes.use("keyword");
        final LogCapturingAppender appender = LogCapturingAppender.attach(RankFusionProcessor.class);
        try (RankFusionProcessor processor = new RankFusionProcessor()) {
            processor.setSearcher(new FailingMainSearcher(searchEngineDown()));
            processor.init();
            processor.search("url:http\\://u\\:s3cr3t@host.example.test/p", new TestSearchRequestParams(0, 10, 0), OptionalThing.empty());
            assertEquals(java.util.List.of("Main searcher failed to execute search for query: url:http://host.example.test/p"),
                    appender.messagesAt(org.apache.logging.log4j.Level.WARN));
        } finally {
            appender.detach();
        }
    }

    /** A main searcher whose search fails with the given exception. */
    static class FailingMainSearcher extends RankFusionSearcher {

        private final RuntimeException failure;

        FailingMainSearcher(final RuntimeException failure) {
            this.failure = failure;
        }

        @Override
        protected SearchResult search(final String query, final SearchRequestParams params, final OptionalThing<FessUserBean> userBean) {
            throw failure;
        }
    }

    /** A main searcher that fuses without a search engine, and fails every request it is asked to run. */
    static class FailingFusingMainSearcher extends FusingMainSearcher {

        private final RuntimeException failure;

        FailingFusingMainSearcher(final RuntimeException failure) {
            this.failure = failure;
        }

        @Override
        protected SearchResult execute(final SearchRequestParams params, final SearchCondition<SearchRequestBuilder> condition) {
            throw failure;
        }
    }

    /** A branch that takes part in a fused request and finds nothing. */
    static class EmptyBranchSearcher extends TestSubSearcher {

        EmptyBranchSearcher() {
            super(0, 0, 0);
            name = "empty_branch";
        }

        @Override
        protected Optional<QueryBuilder> buildSubQuery(final String query, final SearchRequestParams params,
                final OptionalThing<FessUserBean> userBean) {
            return Optional.of(QueryBuilders.matchAllQuery());
        }
    }

    /** A keyword searcher over the documents "0" .. "allRecordCount - 1", ranked in that order, that records what it is asked. */
    static class TestMainSearcher extends RankFusionSearcher {

        private long allRecordCount;

        /** The (start, size) of every search. */
        final List<int[]> requests = new java.util.concurrent.CopyOnWriteArrayList<>();

        TestMainSearcher(int allRecordCount) {
            this.allRecordCount = allRecordCount;
        }

        @Override
        protected SearchResult search(String query, SearchRequestParams params, OptionalThing<FessUserBean> userBean) {
            int start = params.getStartPosition();
            int size = params.getPageSize();
            requests.add(new int[] { start, size });
            SearchResultBuilder builder = SearchResult.create();
            for (int i = start; i < start + size && i < allRecordCount; i++) {
                Map<String, Object> doc = new HashMap<>();
                doc.put(ID_FIELD, Integer.toString(i));
                doc.put("score", 1.0f / (i + 1));
                builder.addDocument(doc);
            }
            builder.allRecordCount(allRecordCount);
            if (allRecordCount < 10000) {
                builder.allRecordCountRelation(Relation.EQUAL_TO.toString());
            }
            return builder.build();
        }
    }

    /** A vector-like searcher that answers with the given ids, best first, cut to the size it is asked for. */
    static class ListSubSearcher extends RankFusionSearcher {

        private final List<String> ids;

        final AtomicInteger searchCount = new AtomicInteger();

        ListSubSearcher(final List<String> ids) {
            this.ids = ids;
        }

        @Override
        protected SearchResult search(String query, SearchRequestParams params, OptionalThing<FessUserBean> userBean) {
            searchCount.incrementAndGet();
            final SearchResultBuilder builder = SearchResult.create();
            for (int i = 0; i < ids.size() && i < params.getPageSize(); i++) {
                final Map<String, Object> doc = new HashMap<>();
                doc.put(ID_FIELD, ids.get(i));
                builder.addDocument(doc);
            }
            builder.allRecordCount(ids.size());
            return builder.build();
        }
    }

    static class TestSubSearcher extends RankFusionSearcher {

        private int mainSize;
        private int inSize;
        private int outSize;

        TestSubSearcher(int mainSize, int inSize, int outSize) {
            this.mainSize = mainSize;
            this.inSize = inSize;
            this.outSize = outSize;
        }

        @Override
        protected SearchResult search(String query, SearchRequestParams params, OptionalThing<FessUserBean> userBean) {
            SearchResultBuilder builder = SearchResult.create();
            for (int i = 0; i < mainSize; i++) {
                Map<String, Object> doc = new HashMap<>();
                doc.put(ID_FIELD, Integer.toString(mainSize - i - 1));
                doc.put("score", 1.0f / (i + 2));
                builder.addDocument(doc);
            }
            for (int i = 100; i < inSize + 100; i++) {
                Map<String, Object> doc = new HashMap<>();
                doc.put(ID_FIELD, Integer.toString(i));
                doc.put("score", 1.0f / (mainSize + i + 2));
                builder.addDocument(doc);
            }
            for (int i = 200; i < outSize + 200; i++) {
                Map<String, Object> doc = new HashMap<>();
                doc.put(ID_FIELD, Integer.toString(i));
                doc.put("score", 1.0f / (mainSize + i + 3));
                builder.addDocument(doc);
            }
            builder.allRecordCount(mainSize + inSize + outSize);
            return builder.build();
        }
    }

    static class TestSearchRequestParams extends SearchRequestParams {

        private int startPosition;

        private int pageSize;

        private int offset;

        TestSearchRequestParams(int startPosition, int pageSize, int offset) {
            this.startPosition = startPosition;
            this.pageSize = pageSize;
            this.offset = offset;
        }

        @Override
        public String getQuery() {
            return null;
        }

        @Override
        public Map<String, String[]> getFields() {
            return null;
        }

        @Override
        public Map<String, String[]> getConditions() {
            return null;
        }

        @Override
        public String[] getLanguages() {
            return null;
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
            return null;
        }

        @Override
        public String getSort() {
            return null;
        }

        @Override
        public int getStartPosition() {
            return startPosition;
        }

        @Override
        public int getOffset() {
            return offset;
        }

        @Override
        public int getPageSize() {
            return pageSize;
        }

        @Override
        public String[] getExtraQueries() {
            return null;
        }

        @Override
        public Object getAttribute(String name) {
            return null;
        }

        @Override
        public Locale getLocale() {
            return null;
        }

        @Override
        public SearchRequestType getType() {
            return null;
        }

        @Override
        public String getCollapseGroup() {
            return null;
        }

    }
}
