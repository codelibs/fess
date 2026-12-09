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

import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import org.codelibs.fess.Constants;
import org.codelibs.fess.entity.CollapseType;
import org.codelibs.fess.entity.QueryContext;
import org.codelibs.fess.entity.SearchRequestParams.SearchRequestType;
import org.codelibs.fess.helper.DocumentHelper;
import org.codelibs.fess.helper.QueryHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient.SearchConditionBuilder;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fesen.opensearch.action.search.SearchAction;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fesen.opensearch.index.query.BoolQueryBuilder;
import org.codelibs.fesen.opensearch.index.query.InnerHitBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilders;
import org.codelibs.fesen.opensearch.search.collapse.CollapseBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

/**
 * Tests that {@link SearchConditionBuilder#collapseGroup(String)} filters on the field the results are
 * collapsed by, and on the content signature while they are not collapsed, only when the search engine
 * has the field. The plugin-less index does not index the content signature, so the term query would
 * fail the whole search with HTTP 400.
 */
public class SearchEngineClientCollapseGroupTest extends UnitFessTestCase {

    /** Stands in for the query parser: the keyword query is a fixed match query. */
    private static final QueryBuilder KEYWORD_QUERY = QueryBuilders.matchQuery("content", "fess");

    private static class StubQueryHelper extends QueryHelper {
        @Override
        public QueryContext build(final SearchRequestType searchRequestType, final String query, final Consumer<QueryContext> context) {
            final QueryContext queryContext = new QueryContext(query, true);
            queryContext.setQueryBuilder(KEYWORD_QUERY);
            context.accept(queryContext);
            return queryContext;
        }
    }

    private static FessConfig useSearchEngineType(final String type) {
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSearchEngineType() {
                return type;
            }

            @Override
            public String getIndexFieldContentMinhashBits() {
                return "content_minhash_bits";
            }

            @Override
            public String getIndexFieldHost() {
                return "host";
            }

            @Override
            public String getIndexFieldSite() {
                return "site";
            }

            @Override
            public String getQueryCollapseInnerHitsName() {
                return "collapsed_docs";
            }

            @Override
            public Integer getQueryCollapseInnerHitsSizeAsInteger() {
                return 0;
            }

            @Override
            public Integer getQueryCollapseMaxConcurrentGroupResultsAsInteger() {
                return 4;
            }

            @Override
            public String getQueryCollapseInnerHitsSorts() {
                return "";
            }
        };
        ComponentUtil.setFessConfig(fessConfig);
        return fessConfig;
    }

    private static SearchConditionBuilder builderWithGroup(final String group) {
        return SearchConditionBuilder.builder(null).query("fess").searchRequestType(SearchRequestType.JSON).collapseGroup(group);
    }

    private static void collapsedBy(final String value) {
        ComponentUtil.getSystemProperties().setProperty(Constants.RESULT_COLLAPSED_PROPERTY, value);
    }

    @Override
    public void tearDown(final TestInfo testInfo) throws Exception {
        ComponentUtil.getSystemProperties().remove(Constants.RESULT_COLLAPSED_PROPERTY);
        super.tearDown(testInfo);
    }

    @Test
    public void test_collapseGroup_filtersOnTheContentSignatureWhenThePluginsAreAvailable() {
        ComponentUtil.register(new DocumentHelper(), "documentHelper");
        for (final String type : new String[] { "default", "opensearch" }) {
            final FessConfig fessConfig = useSearchEngineType(type);

            final QueryBuilder query =
                    builderWithGroup("0101").buildQueryContext(new StubQueryHelper(), null, fessConfig).getQueryBuilder();

            assertTrue(type + ": " + query, query instanceof BoolQueryBuilder);
            final BoolQueryBuilder bool = (BoolQueryBuilder) query;
            assertEquals(type, List.of(KEYWORD_QUERY), bool.must());
            assertEquals(type, List.of(QueryBuilders.termQuery("content_minhash_bits", "0101")), bool.filter());
        }
    }

    @Test
    public void test_collapseGroup_isIgnoredWithoutThePlugins() {
        ComponentUtil.register(new DocumentHelper(), "documentHelper");
        for (final String type : new String[] { "vanilla", "aws", "cloud" }) {
            final FessConfig fessConfig = useSearchEngineType(type);
            final SearchConditionBuilder builder = builderWithGroup("0101");

            assertNull(builder.collapseGroup, type);
            assertSame(KEYWORD_QUERY, builder.buildQueryContext(new StubQueryHelper(), null, fessConfig).getQueryBuilder());
        }
    }

    @Test
    public void test_collapseGroup_filtersOnTheHostOrSiteTheResultsAreCollapsedBy() {
        ComponentUtil.register(new DocumentHelper(), "documentHelper");
        // the host and the site are keyword fields, so no plugin is needed
        for (final String type : new String[] { "default", "vanilla" }) {
            for (final String field : new String[] { "host", "site" }) {
                final FessConfig fessConfig = useSearchEngineType(type);
                collapsedBy(field);

                final QueryBuilder query =
                        builderWithGroup("example.com").buildQueryContext(new StubQueryHelper(), null, fessConfig).getQueryBuilder();

                assertEquals(type + "/" + field, List.of(QueryBuilders.termQuery(field, "example.com")),
                        ((BoolQueryBuilder) query).filter());
            }
        }
    }

    @Test
    public void test_collapseGroup_aMinhashSettingOfAPluginlessEngineIsNotCollapsing() {
        collapsedBy("minhash");
        final FessConfig fessConfig = useSearchEngineType("vanilla");

        assertEquals(CollapseType.NONE, fessConfig.getResultCollapseType());
        assertNull(builderWithGroup("0101").collapseGroup);
    }

    @Test
    public void test_getCollapseBuilder_collapsesByTheConfiguredField() {
        final FessConfig fessConfig = useSearchEngineType("default");
        for (final String type : new String[] { "minhash", "host", "site" }) {
            collapsedBy(type);

            final String field = "minhash".equals(type) ? "content_minhash_bits" : type;
            final CollapseBuilder expected = new CollapseBuilder(field).setMaxConcurrentGroupRequests(4)
                    .setInnerHits(new InnerHitBuilder().setName("collapsed_docs").setSize(0));

            assertEquals(type, expected, builderWithGroup(null).getCollapseBuilder(fessConfig));
        }
    }

    private static String collapseRequest(final String group, final UnaryOperator<SearchConditionBuilder> customize,
            final FessConfig fessConfig) {
        final SearchRequestBuilder requestBuilder = new SearchRequestBuilder(new SearchEngineClient(), SearchAction.INSTANCE);
        final SearchConditionBuilder builder = customize.apply(SearchConditionBuilder.builder(requestBuilder)
                .query("fess")
                .searchRequestType(SearchRequestType.JSON)
                .collapseGroup(group));
        builder.buildCollapse(fessConfig);
        return requestBuilder.toString().replaceAll("\\s+", "");
    }

    private static String collapseRequest(final FessConfig fessConfig) {
        return collapseRequest(null, UnaryOperator.identity(), fessConfig);
    }

    @Test
    public void test_buildCollapse_hostAndSiteCountTheGroupsForThePager() {
        final FessConfig fessConfig = useSearchEngineType("default");
        for (final String type : new String[] { "host", "site" }) {
            collapsedBy(type);

            final String request = collapseRequest(fessConfig);

            assertTrue(request, request.contains("\"collapse\":{\"field\":\"" + type + "\""));
            assertTrue(request, request.contains("\"collapse_group_count\":{\"cardinality\":{\"field\":\"" + type + "\"}}"));
        }
    }

    @Test
    public void test_buildCollapse_minhashIsCollapsedWithoutCountingTheGroups() {
        collapsedBy("minhash");

        final String request = collapseRequest(useSearchEngineType("default"));

        assertTrue(request, request.contains("\"collapse\":{\"field\":\"content_minhash_bits\""));
        assertFalse(request, request.contains("cardinality"));
    }

    @Test
    public void test_buildCollapse_isSkippedForAGroupListingAnAdminSearchAndAScroll() {
        final FessConfig fessConfig = useSearchEngineType("default");
        ComponentUtil.register(new DocumentHelper(), "documentHelper");
        collapsedBy("host");

        assertFalse(collapseRequest("example.com", UnaryOperator.identity(), fessConfig).contains("collapse"));
        assertFalse(collapseRequest(null, b -> b.searchRequestType(SearchRequestType.ADMIN_SEARCH), fessConfig).contains("collapse"));
        assertFalse(collapseRequest(null, SearchConditionBuilder::scroll, fessConfig).contains("collapse"));
        collapsedBy("none");
        assertFalse(collapseRequest(fessConfig).contains("collapse"));
    }
}
