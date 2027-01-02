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

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;

import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.entity.SearchRequestParams;
import org.codelibs.fess.exception.InvalidQueryException;
import org.codelibs.fess.exception.SearchEngineUnavailableException;
import org.codelibs.fess.exception.SearchQueryException;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient.SearchCondition;
import org.codelibs.fess.opensearch.query.HybridQueryBuilder;
import org.codelibs.fess.query.StructuredQuerySplitter;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.core.message.UserMessages;
import org.codelibs.fesen.opensearch.OpenSearchStatusException;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fesen.opensearch.core.rest.RestStatus;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.codelibs.fesen.opensearch.search.builder.SearchSourceBuilder;

/**
 * The searcher Fess uses by default for document searches.
 *
 * <p>On its own it is the keyword searcher it inherits from {@link AbstractDocumentSearcher}. It
 * additionally knows how to fold other searchers' queries into a single request, so that the
 * search engine ranks the combined result set instead of Fess merging separate result lists.
 * That is what makes facets, total hits, sorting and highlighting describe the whole result
 * rather than the keyword branch of it.</p>
 *
 * <p>The fused request is a {@code hybrid} query carrying every branch as a subquery, plus an
 * inline search pipeline that normalizes and combines the per-branch scores. Both are written in
 * {@link #fuse}, together, because a hybrid query sent without its pipeline does not fail - it
 * returns duplicated hits and sentinel scores.</p>
 */
public class DefaultSearcher extends AbstractDocumentSearcher {

    private static final Logger logger = LogManager.getLogger(DefaultSearcher.class);

    /** Combination technique that selects the score-ranker (reciprocal rank fusion) processor. */
    protected static final String TECHNIQUE_RRF = "rrf";

    /** Normalization technique the search engine combines with arithmetic_mean only. */
    protected static final String NORMALIZATION_Z_SCORE = "z_score";

    /** The only combination technique the search engine accepts after z_score normalization. */
    protected static final String TECHNIQUE_ARITHMETIC_MEAN = "arithmetic_mean";

    /** Combination techniques the search engine knows. */
    protected static final Set<String> COMBINATION_TECHNIQUES =
            Set.of(TECHNIQUE_RRF, TECHNIQUE_ARITHMETIC_MEAN, "geometric_mean", "harmonic_mean");

    /** Normalization techniques the search engine's normalization processor knows. */
    protected static final Set<String> NORMALIZATION_TECHNIQUES = Set.of("min_max", "l2", NORMALIZATION_Z_SCORE, TECHNIQUE_RRF);

    /** Lowest rank constant the score-ranker processor accepts. */
    protected static final int MIN_RANK_CONSTANT = 1;

    /** Highest rank constant the score-ranker processor accepts. */
    protected static final int MAX_RANK_CONSTANT = 10000;

    /** How far a weight sum may drift from 1.0 before it is rejected. */
    protected static final float WEIGHT_SUM_TOLERANCE = 0.001f;

    /**
     * Creates a new instance.
     */
    public DefaultSearcher() {
    }

    /** The answers that say the cluster cannot run a fused request at all. */
    private static final List<String> UNSUPPORTED_FEATURE_MESSAGES = List.of("unknown query [", "Invalid processor type ");

    /** The answers that say the cluster cannot run a {@code fusion} block, looked for only when one was sent. */
    private static final List<String> UNSUPPORTED_FUSION_BLOCK_MESSAGES = List.of("is turned off on this cluster",
            "requires all nodes in the cluster to be on version", "Field is not supported by [hybrid] query");

    /** The error type of a query with more clauses than the search engine accepts. */
    private static final String TOO_MANY_CLAUSES_ERROR = "type=too_many_nested_clauses";

    @Override
    protected Optional<SearchResult> searchWithSubQueries(final String query, final SearchRequestParams params,
            final OptionalThing<FessUserBean> userBean, final List<QueryBuilder> subQueries) {
        if (!isEngineFusionApplicable(params, subQueries)) {
            return Optional.empty();
        }
        final List<String> names = new ArrayList<>(subQueries.size() + 1);
        names.add(getName());
        subQueries.forEach(subQuery -> names.add(subQuery.queryName()));
        final boolean fusionBlock = ComponentUtil.getFessConfig().isRankFusionEngineFusionBlock();
        final Map<String, Object> settings = fusionBlock ? buildFusionSource(names) : buildPipelineSource(names);
        if (settings == null) {
            return Optional.empty();
        }
        final SearchRequestParams pageParams = toFusedPage(params);
        try {
            final SearchResult searchResult = executeFused(query, params, pageParams, userBean, subQueries, fusionBlock, settings);
            warnIfNotNormalized(searchResult);
            return Optional.of(searchResult);
        } catch (final RuntimeException e) {
            final String unsupported = findUnsupportedFeature(e, fusionBlock);
            if (unsupported == null) {
                if (fusionBlock && isTooManyClauses(e)) {
                    // Every ranked result of a fusion block takes a clause, so a query that matches many documents can
                    // exceed the limit. Fess-side fusion sends the branches one by one and is not affected.
                    logger.warn("The fused request has more clauses than the search engine accepts, so rank fusion is performed by Fess "
                            + "for this search. Lowering rank.fusion.pagination_depth, now {}, leaves room for the clauses of the query. "
                            + "query={}", getPaginationDepth(), LogUtil.sanitize(LogUtil.queryText(query)));
                    return Optional.empty();
                }
                if (isRejectedLaterPage(params, e)) {
                    // The engine refuses a page that starts after the last fused hit instead of
                    // returning it empty.
                    if (logger.isDebugEnabled()) {
                        logger.debug("The search engine rejected a later page of a fused request. start={}, query={}",
                                params.getStartPosition(), query, e);
                    }
                    return searchPagePastLastHit(query, params, userBean, subQueries, fusionBlock, settings);
                }
                if (isBadRequest(e)) {
                    // The engine may refuse the fused request for one branch only, as it does for a query
                    // vector of another dimension than the index has. Fess-side fusion drops that branch
                    // and answers with the others, and a query that is invalid on its own fails there too.
                    final Throwable root = ExceptionUtils.getRootCause(e);
                    if (logger.isDebugEnabled()) {
                        logger.warn(
                                "The search engine rejected a fused request, so rank fusion is performed by Fess for this search. "
                                        + "reason={}, query={}",
                                LogUtil.sanitize(LogUtil.queryText(root.getMessage())), LogUtil.sanitize(LogUtil.queryText(query)), e);
                    } else {
                        logger.warn(
                                "The search engine rejected a fused request, so rank fusion is performed by Fess for this search. "
                                        + "reason={}, query={}",
                                LogUtil.sanitize(LogUtil.queryText(root.getMessage())), LogUtil.sanitize(LogUtil.queryText(query)));
                    }
                    return Optional.empty();
                }
                // A closed index or a failed shard says nothing about the next search. Leave it to
                // the caller, which reports it exactly as it would without engine-side fusion, and
                // keep fusing for everyone else.
                throw e;
            }
            // A cluster that does not know the hybrid query or the pipeline processor cannot fuse
            // this search, so Fess fuses it instead. The next search asks the cluster again, so
            // fusion comes back by itself once the plugin is installed or upgraded.
            if (logger.isDebugEnabled()) {
                logger.warn(
                        "The search engine cannot run a fused request, so rank fusion falls back to Fess for this search. "
                                + "Check that every node has the Neural Search plugin installed; rank.fusion.mode=fusion also "
                                + "needs OpenSearch 3.10 or later with hybrid fusion turned on. reason={}, query={}",
                        unsupported, LogUtil.sanitize(LogUtil.queryText(query)), e);
            } else {
                logger.warn(
                        "The search engine cannot run a fused request, so rank fusion falls back to Fess for this search. "
                                + "Check that every node has the Neural Search plugin installed; rank.fusion.mode=fusion also "
                                + "needs OpenSearch 3.10 or later with hybrid fusion turned on. reason={}, query={}",
                        unsupported, LogUtil.sanitize(LogUtil.queryText(query)));
            }
            return Optional.empty();
        }
    }

    private SearchResult executeFused(final String query, final SearchRequestParams params, final SearchRequestParams pageParams,
            final OptionalThing<FessUserBean> userBean, final List<QueryBuilder> subQueries, final boolean fusionBlock,
            final Map<String, Object> settings) {
        // The fast vector highlighter, the default one, reads no terms out of a hybrid query,
        // so the fused request names the terms to highlight itself.
        final QueryBuilder highlightQuery =
                params.getHighlightInfo() != null ? ComponentUtil.getQueryHelper().buildHighlightQuery(query) : null;
        final SearchCondition<SearchRequestBuilder> base = createSearchCondition(query, pageParams, userBean, highlightQuery);
        return execute(params, fusionBlock ? fuseWithBlock(base, subQueries, settings) : fuse(base, subQueries, settings));
    }

    /**
     * Answers a page that starts past the last fused hit with no hits and the total of the fused
     * search, which the first page reports. Fess-side fusion cannot give that total: it counts the
     * keyword hits, without what only another searcher found.
     *
     * @param query the search query string
     * @param params the parameters of the rejected page
     * @param userBean the user information
     * @param subQueries the other searchers' queries
     * @param fusionBlock whether the request carries a {@code fusion} block
     * @param settings the {@code fusion} block or the search pipeline
     * @return the empty page, or empty when the first page fails too or its total reaches the
     *         rejected page, so that Fess-side fusion answers the search
     */
    protected Optional<SearchResult> searchPagePastLastHit(final String query, final SearchRequestParams params,
            final OptionalThing<FessUserBean> userBean, final List<QueryBuilder> subQueries, final boolean fusionBlock,
            final Map<String, Object> settings) {
        final SearchRequestParams firstPage = new RankFusionProcessor.SearchRequestParamsWrapper(params, 0, params.getPageSize());
        try {
            final SearchResult first = executeFused(query, firstPage, toFusedPage(firstPage), userBean, subQueries, fusionBlock, settings);
            if (first.getAllRecordCount() > params.getStartPosition()) {
                return Optional.empty();
            }
            return Optional.of(new SearchResult(Collections.emptyList(), first.getAllRecordCount(), first.getAllRecordCountRelation(),
                    first.getQueryTime(), first.isPartialResults(), first.isTimedOut(), first.isShardFailed(), first.getFacetResponse()));
        } catch (final RuntimeException e) {
            // the query is refused on its own: Fess-side fusion reports that as it would without engine-side fusion
            if (logger.isDebugEnabled()) {
                logger.debug("The first page of the fused request failed too. query={}", query, e);
            }
            return Optional.empty();
        }
    }

    /**
     * Fits the requested page into the fused results a search can page through.
     *
     * <p>The engine ranks {@link #getPaginationDepth()} results of each branch per shard, so a
     * fused search pages through that many results and no further, the same way any other search
     * stops at {@code index.max_result_window}. A page that starts past them is refused exactly
     * like a page past {@code index.max_result_window}, and a page that runs past them is cut
     * short; neither is answered with keyword-only results that the pages before it did not
     * rank.</p>
     *
     * @param params the search request parameters
     * @return the parameters of the page to request
     * @throws InvalidQueryException when the page starts past the fused results
     */
    protected SearchRequestParams toFusedPage(final SearchRequestParams params) {
        final int depth = getPaginationDepth();
        final int start = params.getStartPosition();
        if (start >= depth) {
            if (logger.isDebugEnabled()) {
                logger.debug("A fused search reached past its last page: start={}, rank.fusion.pagination_depth={}", start, depth);
            }
            // The answer to a page past index.max_result_window, as SearchEngineClient reports it: the number is the
            // limit of this search, which is the depth and not the window of the index
            throw new InvalidQueryException(
                    messages -> messages.addErrorsInvalidQueryResultWindowExceeded(UserMessages.GLOBAL_PROPERTY_KEY, String.valueOf(depth)),
                    "The page starts past the fused results.");
        }
        if (start + params.getPageSize() > depth) {
            return new RankFusionProcessor.SearchRequestParamsWrapper(params, start, depth - start);
        }
        return params;
    }

    /**
     * Finds the part of a failed fused request that says the cluster cannot run fused requests
     * at all.
     *
     * <p>Only these answers mean that: a query type the cluster does not know, which is what it
     * says to a {@code hybrid} query without the Neural Search plugin; a search pipeline
     * processor it does not know, which is what it says when the plugin is too old for the
     * configured technique; and, to a {@code fusion} block, that fusion is turned off, that not
     * every node is new enough, or - before OpenSearch 3.10 - that {@code hybrid} has no such
     * field. Everything else - an invalid query, a closed index, a shard failure,
     * a timeout - belongs to one request.</p>
     *
     * @param e the exception the fused request failed with
     * @param fusionBlock whether the request carried a {@code fusion} block
     * @return the message naming the missing feature, or null when the failure is not one
     */
    protected String findUnsupportedFeature(final Throwable e, final boolean fusionBlock) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            final String message = t.getMessage();
            if (message != null && (UNSUPPORTED_FEATURE_MESSAGES.stream().anyMatch(message::contains)
                    || fusionBlock && UNSUPPORTED_FUSION_BLOCK_MESSAGES.stream().anyMatch(message::contains))) {
                return message;
            }
        }
        return null;
    }

    /**
     * Tells whether a request failed because its query has more clauses than the search engine accepts.
     *
     * @param e the exception the request failed with
     * @return true when the search engine reported too many clauses
     */
    protected boolean isTooManyClauses(final Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            final String message = t.getMessage();
            if (message != null && message.contains(TOO_MANY_CLAUSES_ERROR)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Tells whether the search engine rejected a fused request for a page after the first one.
     *
     * <p>The engine answers a page that starts after the last fused hit, a stale link or a
     * hand-edited offset, with a bad request rather than an empty page. The error carries no
     * type of its own, so any bad request for a later page is checked against the first page
     * (see {@link #searchPagePastLastHit}).</p>
     *
     * @param params the search request parameters
     * @param e the exception the fused request failed with
     * @return true when a page after the first one was rejected as a bad request
     */
    protected boolean isRejectedLaterPage(final SearchRequestParams params, final Throwable e) {
        return params.getStartPosition() > 0 && isBadRequest(e);
    }

    /**
     * Tells whether the search engine answered a request with a bad request.
     *
     * <p>A {@link SearchEngineUnavailableException} is not one, although its cause may be: the
     * engine answers 400 for a closed index, and there is nothing wrong with that request.</p>
     *
     * @param e the exception the request failed with
     * @return true when the search engine reported a bad request
     */
    protected boolean isBadRequest(final Throwable e) {
        if (e instanceof SearchEngineUnavailableException) {
            return false;
        }
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof final OpenSearchStatusException statusException && statusException.status() == RestStatus.BAD_REQUEST) {
                return true;
            }
        }
        return false;
    }

    /**
     * Reports a fused result that the search engine never normalized.
     *
     * <p>A hybrid query whose pipeline did not run comes back with duplicated hits and large
     * negative sentinel scores rather than an error, so the only way to notice is to look at what
     * came back. The scores of a normalized result are never negative.</p>
     *
     * @param searchResult the fused result
     */
    protected void warnIfNotNormalized(final SearchResult searchResult) {
        for (final Map<String, Object> doc : searchResult.getDocumentList()) {
            if (doc.get(Constants.SCORE) instanceof final Number score && score.floatValue() < 0.0f) {
                logger.warn("A fused search came back with negative scores, which is what the search engine returns when a "
                        + "hybrid query runs without the pipeline that normalizes it. These results are unranked and may repeat "
                        + "documents. Check that the cluster accepts an inline search_pipeline carrying phase_results_processors.");
                return;
            }
        }
    }

    /**
     * Wraps the keyword condition so that the request carries every branch and the pipeline that
     * combines them.
     *
     * <p>The keyword query is read back out of the request the base condition just built, rather
     * than rebuilt here, so that everything else that condition set up - facets, highlighting,
     * sorting, collapsing, the offset guard - stays exactly as it was.</p>
     *
     * @param base the keyword search condition
     * @param subQueries the other searchers' queries
     * @param pipeline the inline search pipeline that normalizes and combines the branches
     * @return the fused search condition
     */
    protected SearchCondition<SearchRequestBuilder> fuse(final SearchCondition<SearchRequestBuilder> base,
            final List<QueryBuilder> subQueries, final Map<String, Object> pipeline) {
        return wrapInHybridQuery(base, subQueries, (source, hybridQuery) -> {
            source.query(hybridQuery.paginationDepth(getPaginationDepth()));
            // Written here rather than by the caller: a hybrid query without this pipeline comes
            // back with duplicated hits and sentinel scores instead of an error.
            source.searchPipelineSource(pipeline);
        });
    }

    /**
     * Wraps the keyword condition so that the request carries every branch and the {@code fusion}
     * block the search engine combines them with.
     *
     * @param base the keyword search condition
     * @param subQueries the other searchers' queries
     * @param fusion the {@code fusion} block
     * @return the fused search condition
     */
    protected SearchCondition<SearchRequestBuilder> fuseWithBlock(final SearchCondition<SearchRequestBuilder> base,
            final List<QueryBuilder> subQueries, final Map<String, Object> fusion) {
        return wrapInHybridQuery(base, subQueries, (source, hybridQuery) -> source.query(hybridQuery.fusion(fusion)));
    }

    private SearchCondition<SearchRequestBuilder> wrapInHybridQuery(final SearchCondition<SearchRequestBuilder> base,
            final List<QueryBuilder> subQueries, final BiConsumer<SearchSourceBuilder, HybridQueryBuilder> apply) {
        return searchRequestBuilder -> {
            if (!base.build(searchRequestBuilder)) {
                return false;
            }
            final SearchSourceBuilder source = searchRequestBuilder.request().source();
            if (source == null || source.query() == null) {
                // Fusing means wrapping the keyword query, so there has to be one. Failing here
                // sends the search back to Fess-side fusion instead of quietly issuing a request
                // that has lost every other branch.
                throw new SearchQueryException("The keyword condition did not produce a query to fuse.");
            }
            final HybridQueryBuilder hybridQuery = new HybridQueryBuilder().add(source.query().queryName(getName()));
            subQueries.forEach(hybridQuery::add);
            apply.accept(source, hybridQuery);
            return true;
        };
    }

    @Override
    protected boolean supportsEngineFusion() {
        return true;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Only what holds whichever branches end up taking part is checked here, so that a search
     * this answers false for could never have been fused: the weights are refused only when no
     * subset of the branches could match them.</p>
     */
    @Override
    protected boolean canFuse(final SearchRequestParams params, final List<String> branchNames) {
        return isEngineFusionApplicable(params) && canResolveWeights(branchNames);
    }

    /**
     * Decides whether this request can be fused in the search engine.
     *
     * @param params the search request parameters
     * @return true when the request can be fused, whichever branches take part
     */
    protected boolean isEngineFusionApplicable(final SearchRequestParams params) {
        final RankFusionMode mode = ComponentUtil.getFessConfig().getRankFusionModeType();
        if (mode != RankFusionMode.HYBRID && mode != RankFusionMode.FUSION) {
            return false;
        }
        // Sorting by anything but the score makes the engine report null scores for every hit,
        // which leaves nothing for the fusion to have decided. Best score first is the order the
        // fusion produces itself. Advanced search assembles clauses the vector branches cannot
        // mirror.
        final String sort = params.getSort();
        if (StringUtil.isNotBlank(sort) && !StructuredQuerySplitter.RELEVANCE_SORT.equals(sort) || params.hasConditionQuery()) {
            return false;
        }
        if (params.getGeoInfo() != null && params.getGeoInfo().toQueryBuilder() != null || hasCollapseGroupFilter(params)) {
            return false;
        }
        return true;
    }

    /**
     * Decides whether this request can be fused in the search engine with these branches.
     *
     * @param params the search request parameters
     * @param subQueries the other searchers' queries
     * @return true when the request can be fused
     */
    protected boolean isEngineFusionApplicable(final SearchRequestParams params, final List<QueryBuilder> subQueries) {
        if (subQueries.isEmpty() || subQueries.size() + 1 > HybridQueryBuilder.MAX_SUB_QUERIES) {
            return false;
        }
        return isEngineFusionApplicable(params);
    }

    /**
     * Builds the inline search pipeline that normalizes and combines the branch scores.
     *
     * @param names the branch names, in the order the branches appear in the request
     * @return the pipeline source, or null when the configuration is unusable
     */
    protected Map<String, Object> buildPipelineSource(final List<String> names) {
        final FusionSettings settings = resolveFusionSettings(names);
        if (settings == null) {
            return null;
        }
        final Map<String, Object> combination = new LinkedHashMap<>();
        combination.put("technique", settings.technique());
        if (TECHNIQUE_RRF.equals(settings.technique())) {
            combination.put("rank_constant", Integer.valueOf(getEngineRankConstant()));
        }
        if (!settings.weights().isEmpty()) {
            combination.put("parameters", Map.of("weights", settings.weights()));
        }
        final Map<String, Object> processorBody = new LinkedHashMap<>();
        if (settings.normalization() != null) {
            processorBody.put("normalization", Map.of("technique", settings.normalization()));
        }
        processorBody.put("combination", combination);
        final String processorName = TECHNIQUE_RRF.equals(settings.technique()) ? "score-ranker-processor" : "normalization-processor";
        return Map.of("phase_results_processors", List.of(Map.of(processorName, processorBody)));
    }

    /**
     * Builds the {@code fusion} block the search engine combines the branch scores with.
     *
     * @param names the branch names, in the order the branches appear in the request
     * @return the block, or null when the configuration is unusable
     */
    protected Map<String, Object> buildFusionSource(final List<String> names) {
        final FusionSettings settings = resolveFusionSettings(names);
        if (settings == null) {
            return null;
        }
        final Map<String, Object> normalization = new LinkedHashMap<>();
        if (TECHNIQUE_RRF.equals(settings.technique())) {
            normalization.put("technique", TECHNIQUE_RRF);
            normalization.put("parameters", Map.of("rank_constant", Integer.valueOf(getEngineRankConstant())));
        } else {
            normalization.put("technique", settings.normalization());
        }
        final Map<String, Object> combination = new LinkedHashMap<>();
        combination.put("technique", settings.technique());
        if (!settings.weights().isEmpty()) {
            combination.put("parameters", Map.of("weights", settings.weights()));
        }
        final Map<String, Object> fusion = new LinkedHashMap<>();
        fusion.put("window_size", Integer.valueOf(getPaginationDepth()));
        fusion.put("normalization", normalization);
        fusion.put("combination", combination);
        return fusion;
    }

    /**
     * The configured way to combine the branches.
     *
     * @param technique the combination technique
     * @param normalization the normalization technique, or null for rrf
     * @param weights the weights in request order, empty when none are configured
     */
    private record FusionSettings(String technique, String normalization, List<Float> weights) {
    }

    private FusionSettings resolveFusionSettings(final List<String> names) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final String configuredTechnique = fessConfig.getRankFusionCombinationTechnique();
        // The engine looks the names up exactly, so they are checked and sent in lower case
        final String technique = toTechniqueName(configuredTechnique);
        if (!COMBINATION_TECHNIQUES.contains(technique)) {
            rejectTechnique(FessConfig.RANK_FUSION_COMBINATION_TECHNIQUE, configuredTechnique, COMBINATION_TECHNIQUES);
            return null;
        }
        // rrf ranks rather than normalizes, so the normalization is neither read nor sent for it
        String normalization = null;
        if (!TECHNIQUE_RRF.equals(technique)) {
            final String configuredNormalization = fessConfig.getRankFusionNormalizationTechnique();
            normalization = toTechniqueName(configuredNormalization);
            if (!NORMALIZATION_TECHNIQUES.contains(normalization)) {
                rejectTechnique(FessConfig.RANK_FUSION_NORMALIZATION_TECHNIQUE, configuredNormalization, NORMALIZATION_TECHNIQUES);
                return null;
            }
            if (NORMALIZATION_Z_SCORE.equals(normalization) && !TECHNIQUE_ARITHMETIC_MEAN.equals(technique)) {
                // The engine fails every request for this pair, so name the settings here instead
                logger.error(
                        "{}='{}' cannot be used with {}='{}': the search engine combines z_score only with {}. "
                                + "Rank fusion falls back to Fess for this search.",
                        FessConfig.RANK_FUSION_COMBINATION_TECHNIQUE, configuredTechnique, FessConfig.RANK_FUSION_NORMALIZATION_TECHNIQUE,
                        configuredNormalization, TECHNIQUE_ARITHMETIC_MEAN);
                return null;
            }
        }
        final List<Float> weights = resolveWeights(names);
        return weights == null ? null : new FusionSettings(technique, normalization, weights);
    }

    /**
     * Converts a configured technique to the name the search engine looks up.
     *
     * @param configured the configured value
     * @return the trimmed, lower-case name, or an empty string when unset
     */
    protected String toTechniqueName(final String configured) {
        return configured == null ? "" : configured.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Reports a technique the search engine does not know and refuses to fuse.
     *
     * <p>The engine rejects the whole request for an unknown technique, so this is caught here to
     * name the property instead of failing every search.</p>
     *
     * @param key the property key
     * @param configured the configured value
     * @param supported the techniques the engine knows
     * @return null, meaning the request must not be fused
     */
    protected Map<String, Object> rejectTechnique(final String key, final String configured, final Set<String> supported) {
        logger.error("{}='{}' cannot be used: the search engine supports only {}. Rank fusion falls back to Fess for this search.", key,
                configured, new TreeSet<>(supported));
        return null;
    }

    /**
     * Resolves the configured weights into the order the branches appear in the request.
     *
     * <p>The property names each branch rather than relying on its position, because the set of
     * searchers taking part depends on which plugins are installed and on
     * {@code rank.fusion.searchers}. A positional list would silently start weighting the wrong
     * branch, or be rejected outright by the engine, as soon as that set changed.</p>
     *
     * @param names the branch names, in request order
     * @return the weights in request order, an empty list when none are configured, or null when
     *         the configuration does not match the branches taking part
     */
    protected List<Float> resolveWeights(final List<String> names) {
        final String configured = ComponentUtil.getFessConfig().getRankFusionCombinationWeights();
        if (StringUtil.isBlank(configured)) {
            return List.of();
        }
        final Map<String, Float> byName = parseWeights(configured);
        if (byName == null) {
            return null;
        }
        if (byName.size() != names.size() || !byName.keySet().containsAll(names)) {
            return rejectWeights(configured, "it must name exactly the searchers taking part: " + names);
        }
        float sum = 0.0f;
        final List<Float> weights = new ArrayList<>(names.size());
        for (final String name : names) {
            final Float weight = byName.get(name);
            weights.add(weight);
            sum += weight.floatValue();
        }
        if (Math.abs(sum - 1.0f) > WEIGHT_SUM_TOLERANCE) {
            return rejectWeights(configured, "the weights must sum to 1.0 but sum to " + sum);
        }
        return weights;
    }

    /**
     * Checks, before any branch is built, whether the configured weights could match the
     * branches of this search.
     *
     * <p>Which of the other searchers take part is only known once their queries are built, so
     * this refuses only a configuration that no subset of them could match: one that cannot be
     * parsed, leaves out this searcher, names a searcher not listed, or does not sum to 1.0.
     * {@link #resolveWeights(List)} checks the exact branches afterwards.</p>
     *
     * @param branchNames the names of the other searchers that may take part
     * @return true unless the weights can never be used for this search
     */
    protected boolean canResolveWeights(final List<String> branchNames) {
        final String configured = ComponentUtil.getFessConfig().getRankFusionCombinationWeights();
        if (StringUtil.isBlank(configured)) {
            return true;
        }
        final Map<String, Float> byName = parseWeights(configured);
        if (byName == null) {
            return false;
        }
        final List<String> names = new ArrayList<>(branchNames.size() + 1);
        names.add(getName());
        names.addAll(branchNames);
        if (!byName.containsKey(getName()) || !names.containsAll(byName.keySet())) {
            rejectWeights(configured, "it must name this searcher and only the searchers that can take part: " + names);
            return false;
        }
        float sum = 0.0f;
        for (final Float weight : byName.values()) {
            sum += weight.floatValue();
        }
        if (Math.abs(sum - 1.0f) > WEIGHT_SUM_TOLERANCE) {
            rejectWeights(configured, "the weights must sum to 1.0 but sum to " + sum);
            return false;
        }
        return true;
    }

    /**
     * Parses the configured {@code name:weight} pairs.
     *
     * @param configured the configured value, not blank
     * @return the weights by searcher name, or null when the value is malformed
     */
    protected Map<String, Float> parseWeights(final String configured) {
        final Map<String, Float> byName = new LinkedHashMap<>();
        for (final String entry : configured.split(",")) {
            final String pair = entry.trim();
            if (pair.isEmpty()) {
                continue;
            }
            final int index = pair.lastIndexOf(':');
            if (index <= 0 || index == pair.length() - 1) {
                rejectWeights(configured, "expected name:weight pairs");
                return null;
            }
            final Float weight;
            try {
                weight = Float.valueOf(pair.substring(index + 1).trim());
            } catch (final NumberFormatException e) {
                rejectWeights(configured, "the weight of '" + pair.substring(0, index).trim() + "' is not a number");
                return null;
            }
            if (weight.floatValue() < 0.0f || weight.floatValue() > 1.0f) {
                rejectWeights(configured, "weights must be between 0.0 and 1.0");
                return null;
            }
            byName.put(pair.substring(0, index).trim(), weight);
        }
        return byName;
    }

    /**
     * Reports an unusable weight configuration and refuses to fuse.
     *
     * <p>The engine fails the whole request when the weights do not match the branches, so this
     * is caught here to name the property and the reason instead of surfacing a phase failure.</p>
     *
     * @param configured the configured value
     * @param reason why it cannot be used
     * @return null, meaning the request must not be fused
     */
    protected List<Float> rejectWeights(final String configured, final String reason) {
        logger.error("{}='{}' cannot be used: {}. Rank fusion falls back to Fess for this search.",
                FessConfig.RANK_FUSION_COMBINATION_WEIGHTS, configured, reason);
        return null;
    }

    /**
     * Converts the configured rank constant to the one the search engine needs.
     *
     * <p>Fess ranks from zero and scores a document {@code 1 / (K + rank)}; the engine ranks from
     * one and scores it {@code 1 / (k + rank)}. Passing {@code K - 1} makes the two formulas
     * identical, so turning engine-side fusion on does not change what the constant means.</p>
     *
     * @return the rank constant to send
     */
    protected int getEngineRankConstant() {
        final int configured = ComponentUtil.getFessConfig().getRankFusionRankConstantAsInteger().intValue() - 1;
        if (configured < MIN_RANK_CONSTANT) {
            return MIN_RANK_CONSTANT;
        }
        if (configured > MAX_RANK_CONSTANT) {
            return MAX_RANK_CONSTANT;
        }
        return configured;
    }

    /**
     * Returns how many results each branch contributes per shard, which is also how many fused
     * results a search can page through.
     *
     * @return the pagination depth
     */
    protected int getPaginationDepth() {
        return ComponentUtil.getFessConfig().getRankFusionEnginePaginationDepth();
    }

}
