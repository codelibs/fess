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

import static org.codelibs.core.stream.StreamUtil.stream;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.lucene.search.BooleanClause.Occur;
import org.apache.lucene.search.Query;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.entity.FacetInfo;
import org.codelibs.fess.entity.GeoInfo;
import org.codelibs.fess.entity.QueryContext;
import org.codelibs.fess.entity.SearchRequestParams.SearchRequestType;
import org.codelibs.fess.exception.InvalidQueryException;
import org.codelibs.fess.exception.QueryParseException;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.query.QueryFieldConfig;
import org.codelibs.fess.query.parser.QueryParser;
import org.codelibs.fess.score.QueryRescorer;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.core.message.UserMessages;
import org.lastaflute.web.util.LaRequestUtil;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fesen.opensearch.index.query.BoolQueryBuilder;
import org.codelibs.fesen.opensearch.index.query.MatchNoneQueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilderVisitor;
import org.codelibs.fesen.opensearch.index.query.QueryBuilders;
import org.codelibs.fesen.opensearch.index.query.WithFieldName;
import org.codelibs.fesen.opensearch.index.query.functionscore.FunctionScoreQueryBuilder.FilterFunctionBuilder;
import org.codelibs.fesen.opensearch.index.query.functionscore.ScoreFunctionBuilder;
import org.codelibs.fesen.opensearch.index.query.functionscore.ScoreFunctionBuilders;
import org.codelibs.fesen.opensearch.search.rescore.RescorerBuilder;
import org.codelibs.fesen.opensearch.search.sort.SortBuilder;
import org.codelibs.fesen.opensearch.search.sort.SortBuilders;
import org.codelibs.fesen.opensearch.search.sort.SortOrder;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * QueryHelper is responsible for building and managing OpenSearch queries for Fess search functionality.
 * It handles query construction, role-based access control, boost functions, sorting, and search preferences.
 * This class serves as the central component for translating user search requests into properly formatted
 * OpenSearch queries with appropriate filters and scoring mechanisms.
 */
public class QueryHelper {

    /**
     * Default constructor.
     */
    public QueryHelper() {
        // Default constructor
    }

    /** Logger for this class */
    private static final Logger logger = LogManager.getLogger(QueryHelper.class);

    /** Constant used to indicate that query-based preference should be used for search routing */
    protected static final String PREFERENCE_QUERY = "_query";

    /** Prefix used to identify sort parameters in search queries */
    protected String sortPrefix = "sort:";

    /** Query string that every search has to match in addition to the user's query */
    protected String additionalQuery;

    /** Default sort builders to be applied when no explicit sorting is specified */
    protected SortBuilder<?>[] defaultSortBuilders;

    /** Prefix used for highlight field names in search results */
    protected String highlightPrefix = "hl_";

    /** Default facet information configuration for search results */
    protected FacetInfo defaultFacetInfo;

    /** Default geographic information configuration for location-based searches */
    protected GeoInfo defaultGeoInfo;

    /** Map containing field-specific boost values for search scoring */
    protected Map<String, String> fieldBoostMap = new HashMap<>();

    /** List of boost functions to be applied to search queries for custom scoring */
    protected List<FilterFunctionBuilder> boostFunctionList = new ArrayList<>();

    /** List of query rescorers for post-processing search results */
    protected List<QueryRescorer> queryRescorerList = new ArrayList<>();

    /**
     * Builds a complete QueryContext for search operations, applying all necessary filters,
     * boosts, and role-based access controls.
     *
     * @param searchRequestType the type of search request (e.g., regular search, admin search)
     * @param query the user's search query string
     * @param context a consumer that allows additional customization of the query context
     * @return a fully constructed QueryContext ready for OpenSearch execution
     */
    public QueryContext build(final SearchRequestType searchRequestType, final String query, final Consumer<QueryContext> context) {
        final QueryContext queryContext = new QueryContext(query, true);
        queryContext.setSearchRequestType(searchRequestType);
        buildBaseQuery(queryContext, baseContext -> {
            if (StringUtil.isNotBlank(query)) {
                applyAdditionalQuery(baseContext);
            }
            context.accept(baseContext);
        });
        buildBoostQuery(queryContext);
        buildRoleQuery(queryContext, searchRequestType);
        buildVirtualHostQuery(queryContext, searchRequestType);

        if (!queryContext.hasSorts() && defaultSortBuilders != null) {
            queryContext.addSorts(defaultSortBuilders);
        }
        return queryContext;
    }

    /**
     * Requires the additional query as a clause of its own, next to the user's query. It is parsed
     * apart from that query, with the configured default operator and without the default field of
     * an {@code allintitle:} or {@code allinurl:} search, so it means the same in every search.
     *
     * @param queryContext the context that holds the query built from the user's query string
     * @throws InvalidQueryException if the additional query cannot be parsed
     */
    protected void applyAdditionalQuery(final QueryContext queryContext) {
        if (StringUtil.isBlank(additionalQuery)) {
            return;
        }
        final Query parsedQuery;
        try {
            parsedQuery = QueryParser.withConfiguredOperator(() -> getQueryParser().parse(additionalQuery));
        } catch (final QueryParseException e) {
            LogUtil.warnOnce(logger, "additionalQuery", "Failed to parse the additional query: {}", additionalQuery, e);
            throw new InvalidQueryException(messages -> messages.addErrorsInvalidQueryParseError(UserMessages.GLOBAL_PROPERTY_KEY),
                    "Invalid additional query.");
        }
        final String defaultField = queryContext.getDefaultField();
        queryContext.setDefaultField(null);
        try {
            final QueryBuilder queryBuilder = ComponentUtil.getQueryProcessor().execute(queryContext, parsedQuery, 1.0f);
            if (queryBuilder != null) {
                // not addQuery, which drops a match-all query and its score
                queryContext.setQueryBuilder(QueryBuilders.boolQuery().must(queryContext.getQueryBuilder()).must(queryBuilder));
            }
        } finally {
            queryContext.setDefaultField(defaultField);
        }
    }

    /**
     * Appends the configured additional query to the user's query string, for the highlight query.
     *
     * @param query the user's search query string
     * @return the query string to parse
     */
    protected String appendAdditionalQuery(final String query) {
        if (additionalQuery != null && StringUtil.isNotBlank(query)) {
            return query + " " + additionalQuery;
        }
        return query;
    }

    /**
     * Builds a query that names only the terms the highlighter should mark.
     *
     * <p>The query string is parsed and converted as {@link #build} does it, so the terms and
     * their analysis match the keyword search. The additional query is read as part of the same
     * string here, because this query only marks terms and filters nothing. Only the clauses on
     * the highlighted fields are kept, gathered into one disjunction. Excluded terms, other
     * fields, the permission and virtual host filters, and the boost functions are dropped: they
     * mark nothing, and the search engine would otherwise parse them again on every shard, and
     * the fast vector highlighter would expand their wildcard and fuzzy terms against the
     * index.</p>
     *
     * @param query the user's search query string
     * @return the highlight query, which matches nothing when no clause targets a highlighted field
     * @throws InvalidQueryException if the query string cannot be parsed
     */
    public QueryBuilder buildHighlightQuery(final String query) {
        // not Set.of: query.additional.highlighted.fields may repeat a field
        final Set<String> fields = new HashSet<>(Arrays.asList(ComponentUtil.getQueryFieldConfig().getHighlightedFields()));
        final QueryContext queryContext = new QueryContext(appendAdditionalQuery(query), false);
        final QueryBuilder queryBuilder;
        try {
            final Query parsedQuery = getQueryParser().parse(queryContext.getQueryString());
            queryBuilder = ComponentUtil.getQueryProcessor().execute(queryContext, parsedQuery, 1.0f);
        } catch (final QueryParseException e) {
            throw new InvalidQueryException(messages -> messages.addErrorsInvalidQueryParseError(UserMessages.GLOBAL_PROPERTY_KEY),
                    "Invalid query: " + queryContext.getQueryString(), e);
        }
        final List<QueryBuilder> clauses = new ArrayList<>();
        if (queryBuilder != null) {
            queryBuilder.visit(new QueryBuilderVisitor() {
                @Override
                public void accept(final QueryBuilder qb) {
                    if (qb instanceof final WithFieldName withFieldName && fields.contains(withFieldName.fieldName())) {
                        clauses.add(qb);
                    }
                }

                @Override
                public QueryBuilderVisitor getChildVisitor(final Occur occur) {
                    return occur == Occur.MUST_NOT ? NO_OP_VISITOR : this;
                }
            });
        }
        if (clauses.isEmpty()) {
            // Nothing to mark, and saying so keeps the highlighter from reading the request's query.
            return new MatchNoneQueryBuilder();
        }
        if (clauses.size() == 1) {
            return clauses.get(0);
        }
        final BoolQueryBuilder boolQuery = QueryBuilders.boolQuery();
        clauses.forEach(boolQuery::should);
        return boolQuery;
    }

    /**
     * Builds virtual host query filters to restrict search results to the current virtual host.
     * This method adds filters based on the virtual host key, except for admin searches.
     *
     * @param queryContext the query context to modify
     * @param searchRequestType the type of search request to determine if virtual host filtering should be applied
     */
    protected void buildVirtualHostQuery(final QueryContext queryContext, final SearchRequestType searchRequestType) {
        switch (searchRequestType) {
        case ADMIN_SEARCH:
            // nothing to do
            break;
        default:
            final String key = ComponentUtil.getVirtualHostHelper().getVirtualHostKey();
            if (StringUtil.isNotBlank(key)) {
                queryContext.addQuery(boolQuery -> buildVirtualHostQuery(key, boolQuery));
            }
            break;
        }
    }

    /**
     * Adds the virtual host filter to the given boolean query. A blank virtual host key means that
     * no virtual host is resolved for the request, and then nothing is added. Documents that do not
     * have the given virtual host key are filtered out.
     *
     * @param virtualHostKey the virtual host key of the current request
     * @param boolQuery the boolean query builder to add the virtual host filter to
     */
    public void buildVirtualHostQuery(final String virtualHostKey, final BoolQueryBuilder boolQuery) {
        if (StringUtil.isNotBlank(virtualHostKey)) {
            boolQuery.filter(QueryBuilders.termQuery(ComponentUtil.getFessConfig().getIndexFieldVirtualHost(), virtualHostKey));
        }
    }

    /**
     * Builds role-based access control query filters to restrict search results based on user roles.
     * This method applies role-based filtering to ensure users only see documents they have access to.
     *
     * @param queryContext the query context to modify
     * @param searchRequestType the type of search request to determine role filtering requirements
     */
    protected void buildRoleQuery(final QueryContext queryContext, final SearchRequestType searchRequestType) {
        if (queryContext.roleQueryEnabled()) {
            final Set<String> roleSet = ComponentUtil.getRoleQueryHelper().build(searchRequestType);
            if (!roleSet.isEmpty()) {
                queryContext.addQuery(boolQuery -> buildRoleQuery(roleSet, boolQuery));
            }
        }
    }

    /**
     * Builds role-based query filters using the provided role set.
     * This method adds a should clause for the allowed roles and a must-not clause for the denied roles.
     * Each of them is a single terms query, because OpenSearch rejects a bool query that has
     * more than 1024 clauses and a user can have that many roles.
     *
     * @param roleSet the set of roles to use for filtering
     * @param boolQuery the boolean query builder to add role filters to
     */
    public void buildRoleQuery(final Set<String> roleSet, final BoolQueryBuilder boolQuery) {
        final BoolQueryBuilder roleQuery = QueryBuilders.boolQuery();
        if (!roleSet.isEmpty()) {
            final FessConfig fessConfig = ComponentUtil.getFessConfig();
            final String roleField = fessConfig.getIndexFieldRole();
            final String deniedPrefix = fessConfig.getRoleSearchDeniedPrefix();
            roleQuery.should(QueryBuilders.termsQuery(roleField, roleSet));
            roleQuery.mustNot(QueryBuilders.termsQuery(roleField, roleSet.stream().map(name -> deniedPrefix + name).toList()));
            if (ComponentUtil.getRoleQueryHelper().isPermissionUnresolved()) {
                // The roles are those of a user whose groups are still being resolved or could not be resolved. A group
                // that is not in the set cannot be matched against the deny entries above, so no document with a deny
                // entry is returned while that is so: an entry is the denied prefix followed by a permission, and an
                // allow entry never begins with that prefix.
                roleQuery.mustNot(QueryBuilders.prefixQuery(roleField, deniedPrefix));
            }
        }
        boolQuery.filter(roleQuery);
    }

    /**
     * Builds boost query functions to modify document scoring based on various factors.
     * This method adds field value factors, key matching boosts, and custom boost functions.
     *
     * @param queryContext the query context to add boost functions to
     */
    protected void buildBoostQuery(final QueryContext queryContext) {
        queryContext.addFunctionScore(list -> {
            list.add(new FilterFunctionBuilder(
                    ScoreFunctionBuilders.fieldValueFactorFunction(ComponentUtil.getFessConfig().getIndexFieldBoost())));
            ComponentUtil.getKeyMatchHelper().buildQuery(queryContext.getDefaultKeyword(), list);
            list.addAll(boostFunctionList);
        });
    }

    /**
     * Builds the base query from the user's search string using the configured query parser.
     * This method parses the query string, processes it, and applies any additional customizations.
     *
     * @param queryContext the query context containing the query string
     * @param context a consumer for additional query context customization
     * @throws InvalidQueryException if the query string cannot be parsed
     */
    public void buildBaseQuery(final QueryContext queryContext, final Consumer<QueryContext> context) {
        try {
            final Query query = getQueryParser().parse(queryContext.getQueryString());
            final QueryBuilder queryBuilder = ComponentUtil.getQueryProcessor().execute(queryContext, query, 1.0f);
            if (queryBuilder != null) {
                queryContext.setQueryBuilder(queryBuilder);
            } else {
                queryContext.setQueryBuilder(QueryBuilders.matchAllQuery());
            }
            // TODO options query
            context.accept(queryContext);
        } catch (final QueryParseException e) {
            throw new InvalidQueryException(messages -> messages.addErrorsInvalidQueryParseError(UserMessages.GLOBAL_PROPERTY_KEY),
                    "Invalid query: " + queryContext.getQueryString(), e);
        }
    }

    /**
     * Gets the query parser instance for parsing search query strings.
     *
     * @return the configured query parser
     */
    protected QueryParser getQueryParser() {
        return ComponentUtil.getQueryParser();
    }

    /**
     * Processes and sets search preferences for routing search requests to appropriate OpenSearch shards.
     * This method determines the preference value based on user roles, session information, or request parameters.
     *
     * @param searchRequestBuilder the search request builder to configure
     * @param userBean the optional user bean containing user information
     * @param query the search query string
     */
    public void processSearchPreference(final SearchRequestBuilder searchRequestBuilder, final OptionalThing<FessUserBean> userBean,
            final String query) {
        userBean.map(user -> {
            if (user.hasRoles(ComponentUtil.getFessConfig().getAuthenticationAdminRolesAsArray())) {
                return Constants.SEARCH_PREFERENCE_LOCAL;
            }
            return user.getUserId();
        }).ifPresent(p -> searchRequestBuilder.setPreference(p)).orElse(() -> LaRequestUtil.getOptionalRequest().map(r -> {
            final HttpSession session = r.getSession(false);
            if (session != null) {
                // the session id logs its holder in, so it is not sent to the search engine as it is
                return Integer.toString(session.getId().hashCode());
            }
            final String preference = r.getParameter("preference");
            if (preference != null) {
                return Integer.toString(preference.hashCode());
            }
            final Object accessType = r.getAttribute(Constants.SEARCH_LOG_ACCESS_TYPE);
            if (Constants.SEARCH_LOG_ACCESS_TYPE_JSON.equals(accessType)) {
                return processJsonSearchPreference(r, query);
            }
            if (Constants.SEARCH_LOG_ACCESS_TYPE_GSA.equals(accessType)) {
                return processGsaSearchPreference(r, query);
            }
            return null;
        }).ifPresent(p -> searchRequestBuilder.setPreference(p)));
    }

    /**
     * Processes search preferences specifically for JSON API requests.
     * This method determines the preference value based on configuration and query content.
     *
     * @param req the HTTP servlet request
     * @param query the search query string
     * @return the preference value for JSON search requests, or null if not applicable
     */
    protected String processJsonSearchPreference(final HttpServletRequest req, final String query) {
        final String pref = ComponentUtil.getFessConfig().getQueryJsonDefaultPreference();
        if (PREFERENCE_QUERY.equals(pref)) {
            return Integer.toString(query.hashCode());
        }
        if (StringUtil.isNotBlank(pref)) {
            return pref;
        }
        return null;
    }

    /**
     * Processes search preferences specifically for GSA (Google Search Appliance) compatible requests.
     * This method determines the preference value based on configuration and query content.
     *
     * @param req the HTTP servlet request
     * @param query the search query string
     * @return the preference value for GSA search requests, or null if not applicable
     */
    protected String processGsaSearchPreference(final HttpServletRequest req, final String query) {
        final String pref = ComponentUtil.getFessConfig().getQueryGsaDefaultPreference();
        if (PREFERENCE_QUERY.equals(pref)) {
            return Integer.toString(query.hashCode());
        }
        if (StringUtil.isNotBlank(pref)) {
            return pref;
        }
        return null;
    }

    /**
     * Gets the sort prefix used for identifying sort parameters in search queries.
     *
     * @return the sortPrefix
     */
    public String getSortPrefix() {
        return sortPrefix;
    }

    /**
     * Sets the sort prefix used for identifying sort parameters in search queries.
     *
     * @param sortPrefix the sortPrefix to set
     */
    public void setSortPrefix(final String sortPrefix) {
        this.sortPrefix = sortPrefix;
    }

    /**
     * Gets the additional query string that is appended to all search queries.
     *
     * @return the additionalQuery
     */
    public String getAdditionalQuery() {
        return additionalQuery;
    }

    /**
     * Sets the additional query string that is appended to all search queries.
     *
     * @param additionalQuery the additionalQuery to set
     */
    public void setAdditionalQuery(final String additionalQuery) {
        this.additionalQuery = additionalQuery;
    }

    /**
     * Adds a default sort configuration to be applied when no explicit sorting is specified.
     * This method appends the new sort to existing default sorts.
     *
     * @param fieldName the field name to sort by
     * @param order the sort order ("ASC" or "DESC")
     */
    public void addDefaultSort(final String fieldName, final String order) {
        final List<SortBuilder<?>> list = new ArrayList<>();
        if (defaultSortBuilders != null) {
            stream(defaultSortBuilders).of(stream -> stream.forEach(builder -> list.add(builder)));
        }
        list.add(createFieldSortBuilder(fieldName, SortOrder.DESC.toString().equalsIgnoreCase(order) ? SortOrder.DESC : SortOrder.ASC));
        defaultSortBuilders = list.toArray(new SortBuilder[list.size()]);
    }

    /**
     * Creates a sort builder for the specified field and order.
     * This method handles special cases for score fields and regular field sorting.
     *
     * @param field the field name to sort by
     * @param order the sort order (ASC or DESC)
     * @return a configured sort builder
     */
    protected SortBuilder<?> createFieldSortBuilder(final String field, final SortOrder order) {
        if (QueryFieldConfig.SCORE_FIELD.equals(field) || QueryFieldConfig.DOC_SCORE_FIELD.equals(field)) {
            return SortBuilders.scoreSort().order(order);
        }
        return SortBuilders.fieldSort(field).order(order);
    }

    /**
     * Sets the prefix used for highlight field names in search results.
     *
     * @param highlightPrefix the prefix string to use for highlight fields
     */
    public void setHighlightPrefix(final String highlightPrefix) {
        this.highlightPrefix = highlightPrefix;
    }

    /**
     * Gets the current highlight prefix used for highlight field names.
     *
     * @return the current highlight prefix
     */
    public String getHighlightPrefix() {
        return highlightPrefix;
    }

    /**
     * Gets the default facet information configuration.
     *
     * @return the default facet information, or null if not configured
     */
    public FacetInfo getDefaultFacetInfo() {
        return defaultFacetInfo;
    }

    /**
     * Sets the default facet information configuration for search results.
     *
     * @param defaultFacetInfo the facet information to use as default
     */
    public void setDefaultFacetInfo(final FacetInfo defaultFacetInfo) {
        this.defaultFacetInfo = defaultFacetInfo;
    }

    /**
     * Gets the default geographic information configuration.
     *
     * @return the default geographic information, or null if not configured
     */
    public GeoInfo getDefaultGeoInfo() {
        return defaultGeoInfo;
    }

    /**
     * Sets the default geographic information configuration for location-based searches.
     *
     * @param defaultGeoInfo the geographic information to use as default
     */
    public void setDefaultGeoInfo(final GeoInfo defaultGeoInfo) {
        this.defaultGeoInfo = defaultGeoInfo;
    }

    /**
     * Generates a unique identifier string by creating a UUID and removing hyphens.
     *
     * @return a unique identifier string
     */
    public String generateId() {
        return UUID.randomUUID().toString().replace("-", StringUtil.EMPTY);
    }

    /**
     * Adds a boost function to modify document scoring during search.
     * This method adds a boost function that applies to all documents.
     *
     * @param scoreFunction the score function to add for boosting
     */
    public void addBoostFunction(final ScoreFunctionBuilder<?> scoreFunction) {
        boostFunctionList.add(new FilterFunctionBuilder(scoreFunction));
    }

    /**
     * Adds a boost function with a filter to modify document scoring during search.
     * This method adds a boost function that applies only to documents matching the filter.
     *
     * @param filter the query filter to determine which documents the boost applies to
     * @param scoreFunction the score function to add for boosting
     */
    public void addBoostFunction(final QueryBuilder filter, final ScoreFunctionBuilder<?> scoreFunction) {
        boostFunctionList.add(new FilterFunctionBuilder(filter, scoreFunction));
    }

    /**
     * Gets an array of rescorer builders for post-processing search results.
     * This method evaluates all configured query rescorers with the provided parameters.
     *
     * @param params parameters to pass to the rescorers during evaluation
     * @return an array of rescorer builders, filtered to exclude null values
     */
    public RescorerBuilder<?>[] getRescorers(final Map<String, Object> params) {
        return queryRescorerList.stream().map(r -> r.evaluate(params)).filter(b -> b != null).toArray(n -> new RescorerBuilder<?>[n]);
    }

    /**
     * Adds a query rescorer for post-processing search results.
     * Query rescorers allow modification of search scores after the initial query execution.
     *
     * @param rescorer the query rescorer to add
     */
    public void addQueryRescorer(final QueryRescorer rescorer) {
        queryRescorerList.add(rescorer);
    }
}
