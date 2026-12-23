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
package org.codelibs.fess.opensearch.log.exbhv;

import java.util.HashMap;
import java.util.Map;

import org.codelibs.fess.opensearch.log.exentity.SearchLog;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

public class SearchLogBhvTest extends UnitFessTestCase {

    private static final String SEARCH_PARAMS = "{\"q\":\"fess\",\"fields\":{\"label\":[\"docs\"]},\"sort\":\"score.desc\"}";

    @Test
    public void test_searchParams_roundTrip() {
        final SearchLog searchLog = new SearchLog();
        searchLog.setSearchWord("fess");
        searchLog.setSearchParams(SEARCH_PARAMS);

        final Map<String, Object> source = searchLog.toSource();
        assertEquals(SEARCH_PARAMS, source.get("searchParams"));

        final SearchLog restored = new SearchLogBhv().createEntity(source, SearchLog.class);
        assertEquals("fess", restored.getSearchWord());
        assertEquals(SEARCH_PARAMS, restored.getSearchParams());
    }

    @Test
    public void test_searchParams_absent() {
        final SearchLog searchLog = new SearchLog();
        searchLog.setSearchWord("fess");

        final Map<String, Object> source = searchLog.toSource();
        assertFalse(source.containsKey("searchParams"));

        final SearchLog restored = new SearchLogBhv().createEntity(source, SearchLog.class);
        assertNull(restored.getSearchParams());
    }

    @Test
    public void test_searchParams_nonStringIgnored() {
        final Map<String, Object> source = new HashMap<>();
        source.put("searchWord", "fess");
        source.put("searchParams", 123);

        final SearchLog restored = new SearchLogBhv().createEntity(source, SearchLog.class);
        assertNull(restored.getSearchParams());
    }

    @Test
    public void test_originalSearchWord_roundTrip() {
        final SearchLog searchLog = new SearchLog();
        searchLog.setOriginalSearchWord("OpenSearch");

        final Map<String, Object> source = searchLog.toSource();
        assertEquals("OpenSearch", source.get("originalSearchWord"));
        assertEquals("OpenSearch", new SearchLogBhv().createEntity(source, SearchLog.class).getOriginalSearchWord());
    }

    @Test
    public void test_originalSearchWord_absent() {
        final Map<String, Object> source = new SearchLog().toSource();

        assertFalse(source.containsKey("originalSearchWord"));
        assertNull(new SearchLogBhv().createEntity(source, SearchLog.class).getOriginalSearchWord());
    }

    @Test
    public void test_toOriginalSearchWord_stripsSpacesAndDropsBlank() {
        assertEquals("Fess Search", SearchLog.toOriginalSearchWord(" \u3000Fess Search\u3000 "));
        assertNull(SearchLog.toOriginalSearchWord(null));
        assertNull(SearchLog.toOriginalSearchWord(""));
        assertNull(SearchLog.toOriginalSearchWord(" \u3000 "));
    }

    @Test
    public void test_toOriginalSearchWord_cutsTo1000CharsWithoutSplittingSurrogatePair() {
        assertEquals("a".repeat(1000), SearchLog.toOriginalSearchWord("a".repeat(1001)));
        // U+20BB7 is a surrogate pair
        assertEquals("a".repeat(998) + "\uD842\uDFB7", SearchLog.toOriginalSearchWord("a".repeat(998) + "\uD842\uDFB7b"));
        assertEquals("a".repeat(999), SearchLog.toOriginalSearchWord("a".repeat(999) + "\uD842\uDFB7"));
    }
}
