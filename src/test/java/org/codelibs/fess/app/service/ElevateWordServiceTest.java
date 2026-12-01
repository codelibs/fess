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
package org.codelibs.fess.app.service;

import java.util.ArrayList;
import java.util.List;

import org.codelibs.fesen.opensearch.action.search.SearchAction;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fess.app.pager.ElevateWordPager;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.config.allcommon.EsPagingResultBean;
import org.codelibs.fess.opensearch.config.cbean.ElevateWordCB;
import org.codelibs.fess.opensearch.config.cbean.ElevateWordToLabelCB;
import org.codelibs.fess.opensearch.config.exbhv.ElevateWordBhv;
import org.codelibs.fess.opensearch.config.exbhv.ElevateWordToLabelBhv;
import org.codelibs.fess.opensearch.config.exentity.ElevateWord;
import org.codelibs.fess.opensearch.config.exentity.ElevateWordToLabel;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.dbflute.bhv.readable.CBCall;
import org.dbflute.bhv.readable.EntityRowHandler;
import org.dbflute.cbean.result.PagingResultBean;
import org.junit.jupiter.api.Test;

public class ElevateWordServiceTest extends UnitFessTestCase {

    @Test
    public void test_getElevateWordList_carriesTheLabelTypeIds() {
        final List<String> mappingQueries = new ArrayList<>();
        final ElevateWordService service = createService(List.of(elevateWord("e1"), elevateWord("e2"), elevateWord("e3")),
                List.of(mapping("e1", "l1"), mapping("e1", "l2"), mapping("e3", "l3")), mappingQueries);

        final List<ElevateWord> list = service.getElevateWordList(new ElevateWordPager());

        assertEquals(3, list.size());
        assertEquals(List.of("l1", "l2"), List.of(list.get(0).getLabelTypeIds()));
        assertEquals(0, list.get(1).getLabelTypeIds().length);
        assertEquals(List.of("l3"), List.of(list.get(2).getLabelTypeIds()));
        // the mappings of the whole page are read in one query
        assertEquals(1, mappingQueries.size());
        assertTrue(mappingQueries.get(0).contains("e1") && mappingQueries.get(0).contains("e2") && mappingQueries.get(0).contains("e3"),
                mappingQueries.get(0));
    }

    @Test
    public void test_getElevateWordList_emptyPageReadsNoMapping() {
        final List<String> mappingQueries = new ArrayList<>();
        final ElevateWordService service = createService(List.of(), List.of(), mappingQueries);

        assertTrue(service.getElevateWordList(new ElevateWordPager()).isEmpty());
        assertTrue(mappingQueries.isEmpty());
    }

    private ElevateWordService createService(final List<ElevateWord> page, final List<ElevateWordToLabel> mappings,
            final List<String> mappingQueries) {
        final ElevateWordService service = new ElevateWordService();
        service.fessConfig = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getPagingPageRangeSizeAsInteger() {
                return 5;
            }
        };
        service.elevateWordBhv = new ElevateWordBhv() {
            @Override
            public PagingResultBean<ElevateWord> selectPage(final CBCall<ElevateWordCB> cbLambda) {
                final EsPagingResultBean<ElevateWord> result =
                        new EsPagingResultBean<>(new SearchRequestBuilder(null, SearchAction.INSTANCE));
                result.setTableDbName("elevate_word");
                result.addAll(page);
                result.setAllRecordCount(page.size());
                result.setPageSize(25);
                result.setCurrentPageNumber(1);
                return result;
            }
        };
        service.elevateWordToLabelBhv = new ElevateWordToLabelBhv() {
            @Override
            public void selectCursor(final CBCall<ElevateWordToLabelCB> cbLambda, final EntityRowHandler<ElevateWordToLabel> entityLambda) {
                final ElevateWordToLabelCB cb = new ElevateWordToLabelCB();
                cbLambda.callback(cb);
                final SearchRequestBuilder builder = new SearchRequestBuilder(null, SearchAction.INSTANCE);
                cb.build(builder);
                mappingQueries.add(builder.toString());
                mappings.forEach(entityLambda::handle);
            }
        };
        return service;
    }

    private static ElevateWord elevateWord(final String id) {
        final ElevateWord entity = new ElevateWord();
        entity.setId(id);
        entity.setSuggestWord("word-" + id);
        return entity;
    }

    private static ElevateWordToLabel mapping(final String elevateWordId, final String labelTypeId) {
        final ElevateWordToLabel mapping = new ElevateWordToLabel();
        mapping.setElevateWordId(elevateWordId);
        mapping.setLabelTypeId(labelTypeId);
        return mapping;
    }
}
