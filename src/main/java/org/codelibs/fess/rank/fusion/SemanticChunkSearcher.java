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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.lucene.search.join.ScoreMode;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.embedding.EmbeddingClientManager;
import org.codelibs.fess.embedding.EmbeddingException;
import org.codelibs.fess.entity.FacetInfo;
import org.codelibs.fess.entity.GeoInfo;
import org.codelibs.fess.entity.HighlightInfo;
import org.codelibs.fess.entity.SearchRequestParams;
import org.codelibs.fess.entity.SearchRequestParams.SearchRequestType;
import org.codelibs.fess.helper.ChunkVectorHelper;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient.SearchCondition;
import org.codelibs.fess.opensearch.query.KnnQueryBuilder;
import org.codelibs.fess.query.StructuredQuerySplitter;
import org.codelibs.fess.query.StructuredQuerySplitter.Split;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.web.util.LaRequestUtil;
import org.codelibs.fesen.opensearch.action.admin.indices.mapping.get.GetMappingsResponse;
import org.codelibs.fesen.opensearch.action.admin.indices.settings.get.GetSettingsResponse;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fesen.opensearch.cluster.metadata.MappingMetadata;
import org.codelibs.fesen.opensearch.index.query.BoolQueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilders;
import org.codelibs.fesen.opensearch.script.Script;
import org.codelibs.fesen.opensearch.script.ScriptType;

import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Rank-fusion searcher that scores documents by the cosine similarity between the
 * query embedding and the per-chunk vectors ingested by {@link ChunkVectorHelper}
 * ({@code content_chunk_vector}), fusing semantic hits with the default BM25
 * searcher via reciprocal rank fusion.
 *
 * <p>The query mode is selected automatically per request from the live index:</p>
 * <ul>
 * <li><b>ann</b> — when the index was created with {@code index.knn=true} (see
 * {@link ChunkVectorHelper}'s setting/mapping rewrite rules), an approximate-kNN
 * {@code knn} query runs against the HNSW graph; search cost stays sub-linear in
 * the number of stored chunk vectors, so this is the mode for large indexes.
 * Enabling it on an existing index requires recreating/reindexing the index so
 * the setting and the ANN method are baked in.</li>
 * <li><b>exact</b> — otherwise, a {@code nested} + {@code script_score} (Painless
 * {@code cosineSimilarity}) full scan over stored chunk vectors is used. It needs
 * no index recreation but scales linearly, so it is only suitable for
 * small-to-medium indexes.</li>
 * </ul>
 *
 * <p>Activation requires a {@code rank.fusion.mode} other than {@code keyword} at
 * startup in addition to the chunking pipeline being enabled.
 * The searcher degrades to a no-op (BM25-only fusion result) when embedding is configured
 * off, when the query is blank, or when the query carries syntax a
 * vector cannot keep (see {@link StructuredQuerySplitter}) — plain keyword or
 * natural-language queries take the semantic branch, field conditions become filters, and
 * a wildcard, prefix or fuzzy term is embedded as it was typed. When the branch applies but
 * cannot run - the embedding provider is unavailable or fails, or the vector request fails -
 * it degrades the same way, and its result is flagged as partial so that the fused response
 * is too. That holds for a search engine that refuses the vector request for lack of capacity
 * as well: the keyword results are still answered, with HTTP 200, rather than refused as the
 * main search is.</p>
 */
public class SemanticChunkSearcher extends AbstractDocumentSearcher {

    private static final Logger logger = LogManager.getLogger(SemanticChunkSearcher.class);

    /** System property key for the number of nearest neighbors requested per shard in ann mode. */
    public static final String KNN_K_PROPERTY = "content_chunker.search.knn.k";

    /** System property key for the optional per-query HNSW ef_search override in ann mode. */
    public static final String KNN_PARAM_EF_SEARCH_PROPERTY = "content_chunker.search.knn.param.ef_search";

    /** Default value of {@link #KNN_K_PROPERTY}. */
    protected static final int DEFAULT_KNN_K = 100;

    /** How long a live index.knn readiness answer is cached. */
    protected static final long KNN_READY_CHECK_INTERVAL_MS = 60_000L;

    /**
     * System property key for the minimum cosine similarity (0..1 range) a document's
     * best chunk must reach to be returned by the semantic branch. Unset means no cutoff.
     */
    public static final String SEARCH_MIN_SCORE_PROPERTY = "content_chunker.search.min_score";

    /**
     * Matches queries that use Fess/Lucene query syntax.
     *
     * @deprecated {@link StructuredQuerySplitter} decides this now, by separating the words to
     *             embed from the conditions to filter on instead of refusing the whole query.
     */
    @Deprecated
    protected static final Pattern QUERY_SYNTAX_PATTERN =
            Pattern.compile("[\"():\\[\\]{}^~*?\\\\]|&&|\\|\\||(?:^|\\s)[+\\-]\\S|\\b(?:AND|OR|NOT|TO)\\b");

    /**
     * The offset added to the cosine similarity inside the Painless script so scores
     * stay positive (OpenSearch rejects negative script scores).
     */
    protected static final float SCORE_OFFSET = 1.0f;

    /** Request attribute holding the {@link QueryEmbedding} the request computed last. */
    protected static final String QUERY_EMBEDDING_ATTRIBUTE = "fess.QueryEmbedding";

    /** Timestamp of the last {@link #isKnnIndexReady()} probe. */
    private volatile long knnReadyCheckedAt;

    /** Cached result of the last {@link #isKnnIndexReady()} probe. */
    private volatile boolean knnReady;

    /** Separates the words to embed from the conditions to filter on. */
    private final StructuredQuerySplitter querySplitter = new StructuredQuerySplitter();

    /**
     * Default constructor.
     */
    public SemanticChunkSearcher() {
    }

    /**
     * Registers this searcher with the rank fusion processor when
     * {@code rank.fusion.mode} is not {@code keyword}. Called by the DI container.
     */
    @PostConstruct
    public void register() {
        if (!isSearchEnabled()) {
            // This @PostConstruct is the only src/main caller of RankFusionProcessor#register, and
            // registering allocates the fusion executor service, so the guard has to stay. That
            // makes the mode a startup-only switch, which has to be said out loud rather than
            // hidden behind DEBUG.
            logger.info("SemanticChunkSearcher is disabled ({}=keyword); it is not registered with the rank fusion processor. "
                    + "Changing the mode requires a restart to take effect.", FessConfig.RANK_FUSION_MODE);
            return;
        }
        logger.info("Load {}", getClass().getSimpleName());
        ComponentUtil.getRankFusionProcessor().register(this);
    }

    @Override
    protected SearchResult search(final String query, final SearchRequestParams params, final OptionalThing<FessUserBean> userBean) {
        final OptionalThing<SemanticQueryContext> contextOpt;
        try {
            contextOpt = prepare(query, params);
        } catch (final EmbeddingProviderDownException e) {
            // a known state, reported on every search while it lasts: one line, no stack trace
            logger.warn("Embedding provider is unavailable; semantic chunk search falls back to keyword-only results.");
            return failedResult();
        } catch (final Exception e) {
            logger.warn("Semantic chunk search could not embed the query; falling back to keyword-only results. query={}",
                    LogUtil.sanitize(LogUtil.queryText(query)), e);
            return failedResult();
        }
        if (!contextOpt.isPresent()) {
            return emptyResult();
        }
        final SemanticQueryContext context = contextOpt.get();
        final SearchRequestParams semanticParams = new SemanticSearchRequestParams(params);
        try {
            return execute(semanticParams, createSemanticSearchCondition(context, query, semanticParams, userBean));
        } catch (final Exception e) {
            // This searcher is auxiliary: never let its failure (e.g. a knn query hitting an
            // index that was reindexed without index.knn while the readiness cache was still
            // warm) escape as a search error -- RankFusionProcessor rethrows InvalidQueryException
            // and the escape-retry cannot change a plain query. Degrade to keyword-only results
            // and re-probe the index on the next request.
            // a cancelled request (rank.fusion.timeout) says nothing about the index
            if (context.isAnnMode() && !isInterrupted(e)) {
                knnReadyCheckedAt = 0;
            }
            logger.warn("Semantic chunk search failed (mode={}); falling back to keyword-only results. query={}",
                    context.isAnnMode() ? "ann" : "exact", LogUtil.sanitize(LogUtil.queryText(query)), e);
            return failedResult();
        }
    }

    @Override
    protected Optional<QueryBuilder> buildSubQuery(final String query, final SearchRequestParams params,
            final OptionalThing<FessUserBean> userBean) {
        final OptionalThing<SemanticQueryContext> contextOpt = prepare(query, params);
        if (!contextOpt.isPresent()) {
            return Optional.empty();
        }
        return Optional.of(buildSemanticQuery(contextOpt.get(), params));
    }

    /**
     * Resolves everything a semantic request needs before its query can be built: whether the
     * branch applies to this request at all, the query embedding, and the vector mode the live
     * index can serve.
     *
     * <p>The result is returned rather than stashed somewhere for a later callback to pick up, so
     * that a caller which only wants the query - and never issues a request of its own - can
     * reuse the same gates.</p>
     *
     * <p>Empty means the branch does not apply to this request: semantic search is off, the query
     * carries nothing to embed, or embedding is configured off. A branch that applies but cannot
     * run - the provider is configured but unavailable, or the embedding fails - throws instead, so
     * that the caller can report the search as partial rather than as complete keyword-only
     * results.</p>
     *
     * @param query the assembled query string
     * @param params the search request parameters
     * @return the context, or empty when the semantic branch does not apply
     * @throws EmbeddingException when the embedding provider is configured but unavailable
     * @throws RuntimeException when the query cannot be embedded
     */
    protected OptionalThing<SemanticQueryContext> prepare(final String query, final SearchRequestParams params) {
        if (!isSearchEnabled() || StringUtil.isBlank(query)) {
            return OptionalThing.empty();
        }
        // The assembled query is not the user's words: QueryStringBuilder has appended whatever
        // the user narrowed by, so a search stops being embeddable the moment a facet is
        // clicked. Split it instead of refusing it - embed the words, filter on the rest.
        final Split split = getQuerySplitter().split(toSemanticQuery(query, params), params.getType());
        if (split == null) {
            return OptionalThing.empty();
        }
        // Geo and collapse-group constraints are hard filters on the default path; the
        // semantic branch does not apply them, so skip it rather than fuse unfiltered hits.
        if (params.getGeoInfo() != null && params.getGeoInfo().toQueryBuilder() != null || hasCollapseGroupFilter(params)) {
            return OptionalThing.empty();
        }
        // The keyword branch requires the configured additional query in every search, usually to
        // exclude documents (`-label:internal`). Apply it here as a condition as well, or those
        // documents come back through this branch. What cannot be applied as a condition cannot
        // be left out either, so the branch is skipped.
        QueryBuilder conditionFilter = split.conditionFilter;
        final String additionalQuery = ComponentUtil.getQueryHelper().getAdditionalQuery();
        if (StringUtil.isNotBlank(additionalQuery)) {
            final QueryBuilder additional = getQuerySplitter().conditionsOf(additionalQuery, params.getType());
            if (additional == null) {
                LogUtil.warnOnce(logger, "additionalQuery",
                        "The additional query of the query helper holds more than conditions, so semantic chunk search is skipped: {}",
                        additionalQuery);
                return OptionalThing.empty();
            }
            conditionFilter = conditionFilter == null ? additional : QueryBuilders.boolQuery().filter(conditionFilter).filter(additional);
        }
        final EmbeddingClientManager embeddingClientManager = getEmbeddingClientManager();
        if (!embeddingClientManager.available()) {
            if (isEmbeddingProviderDown(embeddingClientManager)) {
                // configured and registered, so the semantic results are missing, not off
                throw new EmbeddingProviderDownException();
            }
            logger.warn("Embedding provider is unavailable; semantic chunk search falls back to keyword-only results.");
            return OptionalThing.empty();
        }
        final float[] queryVector = embedQuery(embeddingClientManager, split.text);
        if (queryVector == null || queryVector.length == 0) {
            return OptionalThing.empty();
        }
        final boolean annMode = isKnnIndexReady();
        // an interrupted probe answers nothing about the index, and its request is abandoned
        if (!Thread.currentThread().isInterrupted()) {
            warnExactModeOnce(annMode);
        }
        return OptionalThing.of(new SemanticQueryContext(queryVector, annMode, conditionFilter));
    }

    /**
     * Embeds the words of a query, once for the running request.
     *
     * <p>A request can ask for the same words more than once. Engine-side rank fusion builds this
     * branch before the search engine has had its say, so when the engine refuses the fused
     * request, or Fess refuses it after the branch is built, Fess fuses the search itself and runs
     * the branch again. {@code SearchHelper} runs a search again as well when it retries a query
     * that was rejected, with its reserved characters escaped. The embedding is a function of the
     * words alone, so the one computed for the request is kept on the request and handed back for
     * the same words. It is never handed back for other words - an escaped retry that changes the
     * words embeds again - and it goes away with the request, so another request, whatever the
     * user, computes its own. A failed embedding is not kept.</p>
     *
     * @param embeddingClientManager the provider to embed with
     * @param text the words to embed
     * @return the embedding
     */
    protected float[] embedQuery(final EmbeddingClientManager embeddingClientManager, final String text) {
        final HttpServletRequest request = LaRequestUtil.getOptionalRequest().orElse(null);
        if (request != null && request.getAttribute(QUERY_EMBEDDING_ATTRIBUTE) instanceof final QueryEmbedding embedded
                && embedded.text().equals(text)) {
            return embedded.vector();
        }
        final float[] vector = embeddingClientManager.embedQuery(text);
        if (request != null && vector != null && vector.length > 0) {
            request.setAttribute(QUERY_EMBEDDING_ATTRIBUTE, new QueryEmbedding(text, vector));
        }
        return vector;
    }

    /**
     * Returns the query string the semantic branch splits: the assembled query, rebuilt without
     * related-query expansion when the user's query has related queries.
     *
     * <p>Related queries widen keyword recall. Expanded into the assembled query they turn
     * {@code password} into {@code (password OR "password reset")}: a phrase the splitter cannot
     * separate from the conditions, which silently drops the vector branch, or - for a one-word
     * related query - words that drift into the embedding. The rebuild keeps everything else the
     * user narrowed by (fields, extra queries, sort), so what the splitter accepts or rejects is
     * otherwise unchanged.</p>
     *
     * @param query the assembled query string
     * @param params the search request parameters
     * @return the query string to split
     */
    protected String toSemanticQuery(final String query, final SearchRequestParams params) {
        final String userQuery = params.getQuery();
        if (params.hasConditionQuery() || StringUtil.isBlank(userQuery) || !ComponentUtil.hasRelatedQueryHelper()
                || ComponentUtil.getRelatedQueryHelper().getRelatedQueries(userQuery).length == 0) {
            return query;
        }
        // SearchHelper retries a query the engine rejected with its reserved characters escaped,
        // and the searchers are not told which of the two they received. Tell them apart by
        // rebuilding the escaped form, and rebuild the semantic query the same way.
        final boolean escaped =
                query.equals(ComponentUtil.getQueryStringBuilder().params(params).sortField(params.getSort()).escape(true).build());
        return ComponentUtil.getQueryStringBuilder().params(params).sortField(params.getSort()).escape(escaped).relatedQuery(false).build();
    }

    /**
     * Returns the splitter that separates the words to embed from the conditions to filter on.
     * Overridable so a test can supply one that does not need a container.
     *
     * @return the splitter
     */
    protected StructuredQuerySplitter getQuerySplitter() {
        return querySplitter;
    }

    /**
     * Builds the condition for a semantic-only request: the semantic query, sized and sourced
     * from the request params.
     *
     * @param context the resolved query embedding and vector mode
     * @param query the assembled query string, used only to pick the search preference
     * @param params the search request parameters
     * @param userBean the optional user bean for access control
     * @return the search condition
     */
    protected SearchCondition<SearchRequestBuilder> createSemanticSearchCondition(final SemanticQueryContext context, final String query,
            final SearchRequestParams params, final OptionalThing<FessUserBean> userBean) {
        return searchRequestBuilder -> {
            ComponentUtil.getQueryHelper().processSearchPreference(searchRequestBuilder, userBean, query);
            searchRequestBuilder.setQuery(buildSemanticQuery(context, params))
                    .setFrom(params.getStartPosition())
                    .setSize(params.getPageSize())
                    .setFetchSource(params.getResponseFields(), null);
            if (logger.isDebugEnabled()) {
                logger.debug("Semantic chunk search mode: {}", context.isAnnMode() ? "ann" : "exact");
            }
            return true;
        };
    }

    /**
     * Builds the semantic query: the chunk query constrained by the caller's permissions.
     *
     * <p>The permission clause is applied twice on purpose. The outer {@code bool} filter is what
     * enforces it; the copy handed to the knn query is a recall aid, so the ANN search does not
     * spend its {@code k} on documents that are about to be discarded.</p>
     *
     * @param context the resolved query embedding and vector mode
     * @param params the search request parameters
     * @return the semantic query
     */
    protected QueryBuilder buildSemanticQuery(final SemanticQueryContext context, final SearchRequestParams params) {
        final BoolQueryBuilder permissionQuery = buildPermissionQuery(params);
        final QueryBuilder conditionFilter = context.getConditionFilter();
        final BoolQueryBuilder boolQuery = QueryBuilders.boolQuery();
        if (permissionQuery.hasClauses()) {
            boolQuery.filter(permissionQuery);
        }
        if (conditionFilter != null) {
            boolQuery.filter(conditionFilter);
        }
        final float[] queryVector = context.getQueryVector();
        final QueryBuilder chunkQuery =
                context.isAnnMode() ? buildKnnChunkQuery(queryVector, params, mergeKnnFilter(permissionQuery, conditionFilter))
                        : buildExactChunkQuery(queryVector);
        return boolQuery.must(applyMinScore(chunkQuery, context.isAnnMode()));
    }

    /**
     * Combines the constraints handed to the knn query itself.
     *
     * <p>The clauses on the surrounding bool are what enforce them; this copy is a recall aid, so
     * the approximate search does not spend its {@code k} on documents that are about to be
     * discarded. Both constraints belong in it for the same reason: a user narrowing by label
     * would otherwise get whichever of the nearest {@code k} chunks happened to carry that label,
     * which is usually none of them.</p>
     *
     * @param permissionQuery the role and virtual-host constraint, possibly with no clauses
     * @param conditionFilter the conditions recovered from the query, or null
     * @return the combined filter, or null when there is nothing to constrain by
     */
    protected QueryBuilder mergeKnnFilter(final BoolQueryBuilder permissionQuery, final QueryBuilder conditionFilter) {
        if (!permissionQuery.hasClauses()) {
            return conditionFilter;
        }
        if (conditionFilter == null) {
            return permissionQuery;
        }
        return QueryBuilders.boolQuery().filter(permissionQuery).filter(conditionFilter);
    }

    /**
     * Applies the configured similarity cutoff to the chunk query.
     *
     * <p>The cutoff is expressed inside the query rather than as the request's {@code min_score}
     * so that it means the same thing however the request is run. A request that fuses several
     * searchers has one {@code min_score} for the combined result, applied after the engine has
     * normalized the branches, so there it could not mean "this branch's own similarity floor" -
     * the cutoff has to travel with the branch it belongs to.</p>
     *
     * <p>Wrapping keeps retrieval bounded: the chunk query still returns its {@code k} nearest
     * neighbors and the cutoff then discards the ones that are not close enough, which is what
     * this cutoff has always meant. Asking the engine for every chunk above a threshold instead
     * ({@code knn} radial search) would drop {@code k} entirely, because the two cannot both be
     * set.</p>
     *
     * @param chunkQuery the chunk query to bound
     * @param annMode whether the ann (knn query) mode is active
     * @return the chunk query, wrapped when a usable cutoff is configured
     */
    protected QueryBuilder applyMinScore(final QueryBuilder chunkQuery, final boolean annMode) {
        final OptionalThing<Float> minScore = getMinScore();
        if (!minScore.isPresent()) {
            return chunkQuery;
        }
        final OptionalThing<Float> engineMinScore = resolveEngineMinScore(minScore.get().floatValue(), annMode);
        if (!engineMinScore.isPresent()) {
            return chunkQuery;
        }
        // function_score with no functions leaves the score alone and only applies the cutoff,
        // so this needs no script.
        return QueryBuilders.functionScoreQuery(chunkQuery).setMinScore(engineMinScore.get().floatValue());
    }

    /**
     * The embedding a request computed, with the words it was computed for.
     *
     * @param text the words that were embedded
     * @param vector the embedding, never modified
     */
    protected record QueryEmbedding(String text, float[] vector) {
    }

    /**
     * What a semantic request needs, resolved once by {@link #prepare} and passed explicitly to
     * whatever builds the query.
     */
    public static class SemanticQueryContext {

        /** The query embedding. */
        private final float[] queryVector;

        /** Whether the live index can serve approximate kNN. */
        private final boolean annMode;

        /** The conditions the query carried, as a filter clause, or null when it carried none. */
        private final QueryBuilder conditionFilter;

        /**
         * Creates a new context for a query that carried no conditions.
         *
         * @param queryVector the query embedding
         * @param annMode whether the ann (knn query) mode is active
         */
        public SemanticQueryContext(final float[] queryVector, final boolean annMode) {
            this(queryVector, annMode, null);
        }

        /**
         * Creates a new context.
         *
         * @param queryVector the query embedding
         * @param annMode whether the ann (knn query) mode is active
         * @param conditionFilter the conditions to filter on, or null
         */
        public SemanticQueryContext(final float[] queryVector, final boolean annMode, final QueryBuilder conditionFilter) {
            this.queryVector = queryVector;
            this.annMode = annMode;
            this.conditionFilter = conditionFilter;
        }

        /**
         * Returns the conditions the query carried.
         *
         * @return the filter clause, or null when the query carried none
         */
        public QueryBuilder getConditionFilter() {
            return conditionFilter;
        }

        /**
         * Returns the query embedding.
         *
         * @return the query embedding
         */
        public float[] getQueryVector() {
            return queryVector;
        }

        /**
         * Returns whether the ann (knn query) mode is active.
         *
         * @return true when the ann mode is active
         */
        public boolean isAnnMode() {
            return annMode;
        }
    }

    /**
     * Warns once when the exact (full-scan) vector mode is selected, i.e. the feature is enabled
     * but the live index cannot serve approximate kNN. The exact mode is a
     * {@code script_score} scan over every stored chunk vector on every plain-text query, and the
     * only remedy is recreating/reindexing the index with the feature enabled, so a silent
     * degradation would leave a permanent full scan undiagnosed. Later queries in the exact mode
     * are logged at DEBUG. The WARN is not re-armed when the ann mode becomes available again,
     * as {@link LogUtil#warnOnce} has no reset, so a later regression is reported by the DEBUG
     * line only.
     *
     * @param annMode whether the ann (knn query) mode was selected for this request
     */
    protected void warnExactModeOnce(final boolean annMode) {
        if (annMode) {
            return;
        }
        if (!LogUtil.warnOnce(logger, "exact", """
                Semantic chunk search is falling back to the exact vector scan: the live index was not created with \
                index.knn and an ANN method on {}. Every plain-text query now scans all stored chunk vectors. \
                Recreate or reindex the index so the ANN setting and method are baked in.""", Constants.CONTENT_CHUNK_VECTOR_FIELD)
                && logger.isDebugEnabled()) {
            logger.debug("Semantic chunk search still using the exact vector scan.");
        }
    }

    /**
     * Builds the approximate-kNN (HNSW) query for indexes created with
     * {@code index.knn=true} and an ANN method on the chunk vector field. This is
     * the scalable path: search cost stays sub-linear in the number of stored
     * chunk vectors.
     *
     * @param queryVector the query embedding
     * @param params the request params (used to size k against the requested window)
     * @return the nested knn query
     */
    protected QueryBuilder buildKnnChunkQuery(final float[] queryVector, final SearchRequestParams params) {
        return buildKnnChunkQuery(queryVector, params, null);
    }

    /**
     * Builds the approximate-kNN (HNSW) query, pushing the caller's permission constraint into
     * the {@code knn} query itself (efficient filtering).
     *
     * <p>Without the in-query filter the ANN search collects the {@code k} globally nearest chunk
     * vectors first and the sibling role/virtual-host clauses only post-filter that top-k, so a
     * user whose roles cover a small slice of the corpus sees almost nothing. OpenSearch allows a
     * filter inside a nested {@code knn} query to target a top-level field, and Fess builds this
     * filter exclusively from term queries, which the k-NN plugin has always supported for
     * nested-field filtering on the HNSW/Lucene and HNSW/Faiss combinations Fess defaults to.</p>
     *
     * @param queryVector the query embedding
     * @param params the request params (used to size k against the requested window)
     * @param filter the permission filter to apply during the ANN search, or null for none
     * @return the nested knn query
     */
    protected QueryBuilder buildKnnChunkQuery(final float[] queryVector, final SearchRequestParams params, final QueryBuilder filter) {
        final String vectorField = Constants.CONTENT_CHUNK_VECTOR_FIELD + "." + ChunkVectorHelper.VECTOR_SUBFIELD;
        final int k = Math.max(getKnnK(), params.getStartPosition() + params.getPageSize());
        final KnnQueryBuilder knnQuery = new KnnQueryBuilder(vectorField, queryVector, k);
        if (filter != null) {
            knnQuery.filter(filter);
        }
        getKnnEfSearch().ifPresent(knnQuery::efSearch);
        return QueryBuilders.nestedQuery(Constants.CONTENT_CHUNK_VECTOR_FIELD, knnQuery, ScoreMode.Max).ignoreUnmapped(true);
    }

    /**
     * Builds the exact-kNN query scoring each document by the cosine similarity of
     * its best chunk vector. This works on any index carrying chunk vectors — even
     * one created without {@code index.knn} — but scans every stored vector, so it
     * is only suitable for small-to-medium indexes; ANN-ready indexes use
     * {@link #buildKnnChunkQuery(float[], SearchRequestParams)} instead.
     *
     * @param queryVector the query embedding
     * @return the nested script_score query
     */
    protected QueryBuilder buildExactChunkQuery(final float[] queryVector) {
        final List<Float> vector = new ArrayList<>(queryVector.length);
        for (final float v : queryVector) {
            vector.add(v);
        }
        final Map<String, Object> scriptParams = new HashMap<>();
        scriptParams.put("query_vector", vector);
        final String vectorField = Constants.CONTENT_CHUNK_VECTOR_FIELD + "." + ChunkVectorHelper.VECTOR_SUBFIELD;
        final Script script = new Script(ScriptType.INLINE, "painless",
                "cosineSimilarity(params.query_vector, doc['" + vectorField + "']) + " + SCORE_OFFSET, scriptParams);
        return QueryBuilders
                .nestedQuery(Constants.CONTENT_CHUNK_VECTOR_FIELD, QueryBuilders.scriptScoreQuery(QueryBuilders.matchAllQuery(), script),
                        ScoreMode.Max)
                .ignoreUnmapped(true);
    }

    /**
     * Converts the configured cosine cutoff (0..1) to the engine score scale of the
     * active mode. The exact script adds {@link #SCORE_OFFSET} to the cosine. In ann
     * mode the k-NN plugin's score depends on the space type baked into the mapping:
     * {@code cosinesimil} scores as {@code (2 - d) / 2 = (1 + cos) / 2} for both engines
     * {@link ChunkVectorHelper#getKnnEngine()} can return ({@code lucene} and {@code faiss}),
     * where {@code d = 1 - cos} is the distance the plugin documents for that space. For any
     * other space type a cosine cutoff is not well-defined, so the cutoff is skipped with a
     * warning rather than silently mis-filtering.
     *
     * @param minCosine the configured minimum cosine similarity
     * @param annMode whether the ann (knn query) mode is active
     * @return the score cutoff on the engine's scale, or empty to skip the cutoff
     */
    protected OptionalThing<Float> resolveEngineMinScore(final float minCosine, final boolean annMode) {
        if (!annMode) {
            return OptionalThing.of(minCosine + SCORE_OFFSET);
        }
        final ChunkVectorHelper chunkVectorHelper = ComponentUtil.getComponent(ChunkVectorHelper.class);
        final String spaceType = chunkVectorHelper.getKnnSpaceType();
        if (!"cosinesimil".equals(spaceType)) {
            // Resolved on every ann-mode search, anonymous ones included, so each space type is
            // reported once rather than per query; a changed space type is reported again.
            LogUtil.warnOnce(logger, "spaceType=" + spaceType,
                    "{} is cosine-based and cannot be applied to space_type={}; the cutoff is skipped in ann mode.",
                    SEARCH_MIN_SCORE_PROPERTY, spaceType);
            return OptionalThing.empty();
        }
        return OptionalThing.of((1.0f + minCosine) / 2.0f);
    }

    /**
     * Checks (with a short-lived cache) whether the live document index can serve
     * the ann mode: the index was created with {@code index.knn=true} AND the
     * {@code content_chunk_vector.vector} field is mapped as a {@code knn_vector}
     * with an explicit ANN {@code method} block (the settings flag alone is not
     * enough — e.g. another feature may have enabled {@code index.knn} while the
     * chunk field was mapped method-less, whose engine defaults would score on a
     * different scale). Both are baked at index creation, so a cached answer only
     * changes when the index is recreated; the cache avoids the probes per search,
     * and probing is serialized so concurrent expiries do not stampede the engine.
     *
     * @return true if the ann mode can be used
     */
    protected boolean isKnnIndexReady() {
        final long now = System.currentTimeMillis();
        if (now - knnReadyCheckedAt < KNN_READY_CHECK_INTERVAL_MS) {
            return knnReady;
        }
        synchronized (this) {
            if (now - knnReadyCheckedAt < KNN_READY_CHECK_INTERVAL_MS) {
                return knnReady;
            }
            boolean ready = knnReady;
            try {
                ready = hasKnnIndexSetting() && hasAnnChunkVectorMapping();
            } catch (final Exception e) {
                if (isInterrupted(e)) {
                    // the caller gave up on this request (rank.fusion.timeout): nothing is learned about the index
                    Thread.currentThread().interrupt();
                    if (logger.isDebugEnabled()) {
                        logger.debug("The ann readiness probe was interrupted.", e);
                    }
                    if (knnReadyCheckedAt == 0) {
                        // no answer to keep (never probed, or refuted by a failed search): probe again next time
                        return ready;
                    }
                    // cache the previous answer, so the next searches do not wait out the same timeout
                } else {
                    logger.warn("Failed to probe the live index for ann readiness; keeping the previous answer (ann={}) for now.", ready,
                            e);
                }
            }
            knnReady = ready;
            knnReadyCheckedAt = System.currentTimeMillis();
            return ready;
        }
    }

    /**
     * Checks whether a probe failed because its thread was interrupted.
     *
     * @param e the failure of the probe
     * @return true if the thread is interrupted or the failure was caused by an interruption
     */
    private static boolean isInterrupted(final Throwable e) {
        if (Thread.currentThread().isInterrupted()) {
            return true;
        }
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof InterruptedException) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks whether any live index behind the search alias has {@code index.knn=true}.
     *
     * @return true if the setting is enabled
     */
    protected boolean hasKnnIndexSetting() {
        final GetSettingsResponse response = readLiveIndexSettings();
        for (final String index : response.getIndexToSettings().keySet()) {
            if (response.getIndexToSettings().get(index).getAsBoolean("index.knn", false)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks whether the live {@code content_chunk_vector.vector} mapping is a
     * {@code knn_vector} with an explicit ANN {@code method} block.
     *
     * @return true if the chunk vector field is ANN-ready
     */
    protected boolean hasAnnChunkVectorMapping() {
        final GetMappingsResponse response = readLiveIndexMappings();
        final ChunkVectorHelper chunkVectorHelper = ComponentUtil.getComponent(ChunkVectorHelper.class);
        for (final MappingMetadata metadata : response.mappings().values()) {
            final Map<?, ?> propertiesMap = chunkVectorHelper.resolveMappingFields(metadata);
            if (propertiesMap == null) {
                continue;
            }
            final Object chunkVector = propertiesMap.get(Constants.CONTENT_CHUNK_VECTOR_FIELD);
            if (!(chunkVector instanceof final Map<?, ?> chunkVectorMap)
                    || !(chunkVectorMap.get("properties") instanceof final Map<?, ?> subPropertiesMap)
                    || !(subPropertiesMap.get(ChunkVectorHelper.VECTOR_SUBFIELD) instanceof final Map<?, ?> vectorMap)) {
                continue;
            }
            if ("knn_vector".equals(vectorMap.get("type")) && vectorMap.get("method") instanceof Map) {
                return true;
            }
        }
        return false;
    }

    /**
     * Reads the live settings of every index behind the search alias. Overridable seam for tests
     * (the settings/mappings round trip needs a live cluster, which unit tests do not stand up).
     *
     * @return the settings response
     */
    protected GetSettingsResponse readLiveIndexSettings() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return ComponentUtil.getSearchEngineClient()
                .admin()
                .indices()
                .prepareGetSettings(fessConfig.getIndexDocumentSearchIndex())
                .execute()
                .actionGet(fessConfig.getIndexIndicesTimeout());
    }

    /**
     * Reads the live mappings of every index behind the search alias. Overridable seam for tests.
     *
     * @return the mappings response
     */
    protected GetMappingsResponse readLiveIndexMappings() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return ComponentUtil.getSearchEngineClient()
                .admin()
                .indices()
                .prepareGetMappings(fessConfig.getIndexDocumentSearchIndex())
                .execute()
                .actionGet(fessConfig.getIndexIndicesTimeout());
    }

    /**
     * Checks whether the semantic branch should handle the query: plain keyword or
     * natural-language text only, no Fess/Lucene query syntax.
     *
     * @param query the assembled query string
     * @return true if the query is plain text
     * @deprecated {@link StructuredQuerySplitter} decides this now: it separates the words to
     *             embed from the conditions to filter on, instead of refusing a query for
     *             carrying conditions at all. Retained because it is an override point.
     */
    @Deprecated
    protected boolean isPlainQuery(final String query) {
        return !QUERY_SYNTAX_PATTERN.matcher(query).find();
    }

    /**
     * Checks whether {@code rank.fusion.mode} lets a vector searcher take part.
     *
     * @return true if the mode is not {@code keyword}
     */
    protected boolean isSearchEnabled() {
        return ComponentUtil.getFessConfig().getRankFusionModeType() != RankFusionMode.KEYWORD;
    }

    /**
     * Reads the configured k for the ann mode.
     *
     * @return the number of nearest neighbors requested per shard
     */
    protected int getKnnK() {
        final String value = ComponentUtil.getFessConfig().getSystemProperty(KNN_K_PROPERTY, null);
        if (StringUtil.isBlank(value)) {
            return DEFAULT_KNN_K;
        }
        try {
            final int parsed = Integer.parseInt(value.trim());
            if (parsed > 0) {
                return parsed;
            }
        } catch (final NumberFormatException e) {
            // fall through
        }
        logger.warn("Invalid integer for {}: {}", KNN_K_PROPERTY, value);
        return DEFAULT_KNN_K;
    }

    /**
     * Reads the optional per-query HNSW ef_search override for the ann mode.
     *
     * @return the ef_search value, or empty when unset or unparsable
     */
    protected OptionalThing<Integer> getKnnEfSearch() {
        final String value = ComponentUtil.getFessConfig().getSystemProperty(KNN_PARAM_EF_SEARCH_PROPERTY, null);
        if (StringUtil.isBlank(value)) {
            return OptionalThing.empty();
        }
        try {
            final int parsed = Integer.parseInt(value.trim());
            if (parsed > 0) {
                return OptionalThing.of(parsed);
            }
        } catch (final NumberFormatException e) {
            // fall through
        }
        logger.warn("Invalid integer for {}: {}", KNN_PARAM_EF_SEARCH_PROPERTY, value);
        return OptionalThing.empty();
    }

    /**
     * Reads the optional minimum cosine similarity cutoff.
     *
     * @return the cutoff, or empty when unset or unparsable
     */
    protected OptionalThing<Float> getMinScore() {
        final String value = ComponentUtil.getFessConfig().getSystemProperty(SEARCH_MIN_SCORE_PROPERTY, null);
        if (StringUtil.isBlank(value)) {
            return OptionalThing.empty();
        }
        try {
            return OptionalThing.of(Float.valueOf(value));
        } catch (final NumberFormatException e) {
            logger.warn("Invalid float for {}: {}", SEARCH_MIN_SCORE_PROPERTY, value);
            return OptionalThing.empty();
        }
    }

    /**
     * Gets the embedding client manager component.
     *
     * @return the embedding client manager
     */
    protected EmbeddingClientManager getEmbeddingClientManager() {
        return ComponentUtil.getComponent(EmbeddingClientManager.class);
    }

    /**
     * Tells an embedding provider that is down from embedding that is configured off, once
     * {@link EmbeddingClientManager#available()} has said no.
     *
     * <p>Content chunking enabled and a client registered under the configured name means the
     * operator asked for semantic results: the periodic availability check of the provider has
     * found it unreachable. Anything else - content chunking disabled, the name {@code none}, no
     * such client - is a configuration in which this branch does not apply.</p>
     *
     * @param embeddingClientManager the embedding client manager
     * @return true when the provider is configured but unavailable
     */
    protected boolean isEmbeddingProviderDown(final EmbeddingClientManager embeddingClientManager) {
        return ComponentUtil.getComponent(ChunkVectorHelper.class).isContentChunkerEnabled()
                && embeddingClientManager.hasConfiguredClient();
    }

    /**
     * Builds an empty search result, degrading the fused response to the other
     * searchers' results.
     *
     * @return an empty result
     */
    protected SearchResult emptyResult() {
        return SearchResult.create().build();
    }

    /**
     * Thrown by {@link #prepare(String, SearchRequestParams)} when the configured embedding
     * provider is reported unavailable. It is a known state that lasts until the availability check
     * sees the provider again, and it would be logged on every search meanwhile, so it carries no
     * stack trace.
     */
    protected static class EmbeddingProviderDownException extends EmbeddingException {

        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception.
         */
        public EmbeddingProviderDownException() {
            super("Embedding provider is unavailable.");
        }

        @Override
        public synchronized Throwable fillInStackTrace() {
            return this;
        }
    }

    /**
     * Builds the result of a semantic branch that applied to the request but could not run: empty,
     * and flagged as partial, so that the fused response says that the semantic results are
     * missing rather than presenting the other searchers' results as complete.
     *
     * @return an empty result flagged as partial
     */
    protected SearchResult failedResult() {
        return SearchResult.create().partialResults(true).build();
    }

    /**
     * Wraps the caller's params to strip facet/geo/highlight from the semantic
     * request: those aggregations belong to the main searcher only (rank fusion
     * uses the main searcher's facets), so requesting them here would be wasted
     * work on a query that scores by vectors.
     */
    protected static class SemanticSearchRequestParams extends SearchRequestParams {
        private final SearchRequestParams parent;

        /**
         * Creates a wrapper around the caller's params.
         *
         * @param parent the original request params
         */
        protected SemanticSearchRequestParams(final SearchRequestParams parent) {
            this.parent = parent;
        }

        @Override
        public String getQuery() {
            return parent.getQuery();
        }

        @Override
        public Map<String, String[]> getFields() {
            return parent.getFields();
        }

        @Override
        public Map<String, String[]> getConditions() {
            return parent.getConditions();
        }

        @Override
        public String[] getLanguages() {
            return parent.getLanguages();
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
            return parent.getSort();
        }

        @Override
        public int getStartPosition() {
            return parent.getStartPosition();
        }

        @Override
        public int getPageSize() {
            return parent.getPageSize();
        }

        @Override
        public int getOffset() {
            return parent.getOffset();
        }

        @Override
        public String[] getExtraQueries() {
            return parent.getExtraQueries();
        }

        @Override
        public Object getAttribute(final String name) {
            return parent.getAttribute(name);
        }

        @Override
        public Locale getLocale() {
            return parent.getLocale();
        }

        @Override
        public SearchRequestType getType() {
            return parent.getType();
        }

        @Override
        public String getCollapseGroup() {
            return parent.getCollapseGroup();
        }

        @Override
        public String getTrackTotalHits() {
            return parent.getTrackTotalHits();
        }

        @Override
        public Float getMinScore() {
            return parent.getMinScore();
        }

        @Override
        public List<QueryBuilder> getFilterQueries() {
            return parent.getFilterQueries();
        }

        @Override
        public String[] getResponseFields() {
            return parent.getResponseFields();
        }
    }
}
