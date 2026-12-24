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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.lucene.search.TotalHits.Relation;
import org.codelibs.core.collection.ArrayUtil;
import org.codelibs.core.concurrent.CommonPoolUtil;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.stream.StreamUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.entity.FacetInfo;
import org.codelibs.fess.entity.GeoInfo;
import org.codelibs.fess.entity.HighlightInfo;
import org.codelibs.fess.entity.SearchRequestParams;
import org.codelibs.fess.exception.InvalidAccessTokenException;
import org.codelibs.fess.exception.InvalidQueryException;
import org.codelibs.fess.exception.ResultOffsetExceededException;
import org.codelibs.fess.exception.SearchEngineUnavailableException;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.DocumentUtil;
import org.codelibs.fess.util.FacetResponse;
import org.codelibs.fess.util.LogUtil;
import org.codelibs.fess.util.QueryResponseList;
import org.codelibs.fess.util.SystemUtil;
import org.dbflute.optional.OptionalThing;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.lastaflute.di.core.ExternalContext;
import org.lastaflute.di.core.factory.SingletonLaContainerFactory;
import org.lastaflute.web.util.LaRequestUtil;
import org.lastaflute.web.util.LaResponseUtil;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * RankFusionProcessor manages multiple search engines and combines their results using rank fusion algorithms.
 * This processor supports searching with multiple searchers concurrently and merging their results based on
 * ranking scores to provide more comprehensive and accurate search results.
 *
 * The processor maintains a pool of searchers and an executor service for concurrent operations.
 * It implements rank fusion techniques to combine results from different search engines
 * and provides a unified search interface.
 */
public class RankFusionProcessor implements AutoCloseable {

    private static final Logger logger = LogManager.getLogger(RankFusionProcessor.class);

    /** The system property that enabled semantic search until 15.10. */
    protected static final String REMOVED_SEMANTIC_SEARCH_PROPERTY = "content_chunker.search.enabled";

    /** The setting that enabled engine-side fusion until 15.10. */
    protected static final String REMOVED_ENGINE_FUSION_KEY = "rank.fusion.engine.enabled";

    /** Thread-safe list of rank fusion searchers available for processing search requests */
    protected final List<RankFusionSearcher> searchers = new CopyOnWriteArrayList<>();

    /** Executor service for concurrent search operations across multiple searchers */
    protected ExecutorService executorService;

    /** Size of the window for rank fusion processing, determines how many results to consider */
    protected int windowSize;

    /** Set of available searcher names that can be used for search processing */
    protected volatile Set<String> availableSearcherNameSet;

    /** The rank.fusion.searchers value {@link #availableSearcherNameSet} was loaded from */
    protected volatile String availableSearcherNames;

    /**
     * Default constructor for RankFusionProcessor.
     * Initializes the processor with default values. The actual initialization
     * is performed by the init() method which is called after construction.
     */
    public RankFusionProcessor() {
        // Default constructor - initialization is done in init() method
    }

    /**
     * Initializes the rank fusion processor after construction.
     * Sets up the window size based on configuration and loads available searchers.
     * This method is called automatically after the bean is constructed.
     */
    @PostConstruct
    public void init() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final int maxPageSize = fessConfig.getPagingSearchPageMaxSizeAsInteger();
        final int configuredWindowSize = fessConfig.getRankFusionWindowSizeAsInteger();
        final int minimumWindowSize = maxPageSize * 2;

        if (configuredWindowSize < minimumWindowSize) {
            logger.warn("Configured rank.fusion.window_size ({}) is less than required minimum size ({}). " + "Using minimum size instead.",
                    configuredWindowSize, minimumWindowSize);
            this.windowSize = minimumWindowSize;
        } else {
            this.windowSize = configuredWindowSize;
        }

        if (logger.isDebugEnabled()) {
            logger.debug("Initialized RankFusionProcessor with windowSize={}", this.windowSize);
        }
        load();
        if (isWebappProcess()) {
            reportConfiguration();
        }
    }

    /**
     * Tells whether this is the web application, the only process that reports the configuration:
     * the job processes boot the same container to run a single job.
     *
     * @return true in the web application
     */
    protected boolean isWebappProcess() {
        return SystemUtil.isWebappProcess();
    }

    /**
     * Writes what an operator has to know about the rank fusion settings, once at startup.
     */
    protected void reportConfiguration() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final String mode = fessConfig.getRankFusionMode();
        if (RankFusionMode.parse(mode) == null) {
            logger.error("{}='{}' is unknown, so keyword search is used. The values are {}.", FessConfig.RANK_FUSION_MODE,
                    LogUtil.sanitize(mode), Arrays.stream(RankFusionMode.values()).map(m -> m.name().toLowerCase(Locale.ROOT)).toList());
        }
        getConfigurationWarnings().forEach(logger::warn);
    }

    /**
     * Returns the warnings about deprecated and removed rank fusion settings that are in use.
     *
     * @return the warnings, empty when there is nothing to report
     */
    protected List<String> getConfigurationWarnings() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final List<String> warnings = new ArrayList<>();
        if (fessConfig.getRankFusionModeType() == RankFusionMode.LEGACY) {
            warnings.add(FessConfig.RANK_FUSION_MODE + "=legacy is deprecated and will be removed in a future release. Use "
                    + FessConfig.RANK_FUSION_MODE + "=hybrid.");
        }
        if (Boolean.parseBoolean(fessConfig.getSystemProperty(REMOVED_SEMANTIC_SEARCH_PROPERTY, "false"))) {
            warnings.add(REMOVED_SEMANTIC_SEARCH_PROPERTY + " was removed and is ignored. Set " + FessConfig.RANK_FUSION_MODE
                    + "=hybrid to search with vectors.");
        }
        if (Boolean.parseBoolean(fessConfig.getOrDefault(REMOVED_ENGINE_FUSION_KEY, "false"))) {
            warnings.add(REMOVED_ENGINE_FUSION_KEY + " was removed and is ignored, so remove it. If semantic search or a searcher "
                    + "added by a plugin was in use, set " + FessConfig.RANK_FUSION_MODE + "=hybrid.");
        }
        final String searcherNames = System.getProperty("rank.fusion.searchers");
        if (StringUtil.isNotBlank(searcherNames)
                && StreamUtil.split(searcherNames, ",").get(stream -> stream.map(String::trim).anyMatch("legacy"::equals))) {
            warnings.add("The searcher named legacy in rank.fusion.searchers is a keyword-only searcher, not " + FessConfig.RANK_FUSION_MODE
                    + "=legacy. Use " + FessConfig.RANK_FUSION_MODE + "=keyword instead.");
        }
        return warnings;
    }

    /**
     * Updates the processor configuration by reloading available searchers.
     * This method executes the load operation asynchronously in a separate thread.
     */
    public void update() {
        CommonPoolUtil.execute(this::load);
    }

    /**
     * Loads the available searcher names from system properties.
     * Parses the "rank.fusion.searchers" system property to determine which searchers
     * are available for use in rank fusion processing.
     */
    protected void load() {
        final String value = System.getProperty("rank.fusion.searchers");
        if (StringUtil.isBlank(value)) {
            availableSearcherNameSet = Collections.emptySet();
        } else {
            availableSearcherNameSet = StreamUtil.split(value, ",")
                    .get(stream -> stream.map(String::trim).filter(StringUtil::isNotBlank).collect(Collectors.toUnmodifiableSet()));
        }
        availableSearcherNames = value;
        if (isLegacySemanticAllowlist(availableSearcherNameSet.toArray(new String[0]))) {
            logger.warn("rank.fusion.searchers allows 'semantic' but not 'semantic_chunk', so the built-in semantic chunk searcher "
                    + "is silently excluded from search. Remove the rank.fusion.searchers setting or add 'semantic_chunk' to it.");
        }
        if (logger.isDebugEnabled()) {
            logger.debug("Available searchers: names={}", availableSearcherNameSet);
        }
    }

    /**
     * Determines whether the configured searcher allowlist still names the plugin-era
     * {@code semantic} searcher without the built-in {@code semantic_chunk} one.
     *
     * <p>A {@code rank.fusion.searchers} value carried over from the
     * {@code fess-webapp-semantic-search} plugin era (e.g. {@code default,semantic}) does not
     * name the built-in {@code semantic_chunk} searcher, so it is silently excluded from every
     * search -- with no error, since {@link #getAvailableSearchers()} simply filters it out.</p>
     *
     * @param allowlist the configured searcher names
     * @return {@code true} when the allowlist would silently exclude semantic chunk search
     */
    protected boolean isLegacySemanticAllowlist(final String[] allowlist) {
        if (allowlist == null || allowlist.length == 0) {
            return false;
        }
        final List<String> names = Arrays.asList(allowlist);
        return names.contains("semantic") && !names.contains("semantic_chunk");
    }

    @Override
    @PreDestroy
    public void close() throws Exception {
        if (executorService != null) {
            try {
                executorService.shutdown();
                executorService.awaitTermination(60, TimeUnit.SECONDS);
            } catch (final InterruptedException e) {
                if (logger.isDebugEnabled()) {
                    logger.debug("Executor shutdown interrupted", e);
                }
            } finally {
                executorService.shutdownNow();
            }
        }
    }

    /**
     * Performs a search operation using rank fusion across available searchers.
     * If only one searcher is available, uses the main searcher. Otherwise, performs
     * concurrent searches across multiple searchers and fuses the results.
     *
     * @param query the search query string
     * @param params search request parameters including pagination and filters
     * @param userBean optional user information for personalized search
     * @return list of search result documents with fused ranking scores
     */
    public List<Map<String, Object>> search(final String query, final SearchRequestParams params,
            final OptionalThing<FessUserBean> userBean) {
        final RankFusionSearcher[] availableSearchers = getAvailableSearchers();
        if (logger.isDebugEnabled()) {
            logger.debug("Searching with {} available searchers for query={}", availableSearchers.length, query);
        }
        if (availableSearchers.length == 0) {
            logger.warn("No searchers available for query: {}", LogUtil.sanitize(LogUtil.queryText(query)));
            return createDegradedResponseList(params, params.getPageSize());
        }
        final RankFusionMode mode = ComponentUtil.getFessConfig().getRankFusionModeType();
        if (availableSearchers.length == 1 || mode == RankFusionMode.KEYWORD) {
            return searchWithMainSearcher(availableSearchers[0], query, params, userBean);
        }
        if (mode == RankFusionMode.HYBRID || mode == RankFusionMode.FUSION) {
            final List<Map<String, Object>> fused = searchWithEngineFusion(availableSearchers, query, params, userBean);
            if (fused != null) {
                return fused;
            }
        }
        return searchWithMultipleSearchers(availableSearchers, query, params, userBean);
    }

    /**
     * Answers the search with a single request that the search engine ranks across every
     * searcher, instead of merging separate result lists here.
     *
     * <p>The main searcher is asked to host the request and the rest to contribute their queries.
     * Either side can decline - a branch that cannot be expressed as a query, a host that cannot
     * fuse - and declining is explicit rather than silent, so a request never goes out having
     * quietly dropped a branch.</p>
     *
     * <p>The other searchers build their queries on the executor and are waited for up to
     * {@code rank.fusion.timeout} milliseconds, as {@link #searchWithMultipleSearchers} waits for
     * their searches. A searcher that fails to build its query, or has not built it by then, is left
     * out of this search, and the response is flagged as partial - and as timed out for the
     * latter.</p>
     *
     * @param searchers the available searchers, the main one first
     * @param query the search query string
     * @param params the search request parameters
     * @param userBean the optional user bean for access control
     * @return the fused documents, or null when the search engine cannot answer this search
     */
    protected List<Map<String, Object>> searchWithEngineFusion(final RankFusionSearcher[] searchers, final String query,
            final SearchRequestParams params, final OptionalThing<FessUserBean> userBean) {
        if (!searchers[0].supportsEngineFusion()) {
            logger.warn("{} cannot fuse other searchers into one request, so rank fusion is performed by Fess even though {} is {}.",
                    searchers[0].getName(), FessConfig.RANK_FUSION_MODE, ComponentUtil.getFessConfig().getRankFusionMode());
            return null;
        }
        // Decided before any branch is built: a search that is not fused runs every searcher
        // again on its own, and building the semantic branch embeds the query.
        final List<String> branchNames = Arrays.stream(searchers, 1, searchers.length).map(RankFusionSearcher::getName).toList();
        if (!searchers[0].canFuse(params, branchNames)) {
            if (logger.isDebugEnabled()) {
                logger.debug("This search is not fused in the search engine; rank fusion is performed by Fess. query={}", query);
            }
            return null;
        }
        // A branch has no page of its own: the engine pages the fused list. Sized to nothing, the
        // semantic branch asks each shard for content_chunker.search.knn.k neighbours rather than
        // for rank.fusion.pagination_depth of them, which roughly doubled the latency of every
        // fused search at a depth of 1000.
        final SearchRequestParams subQueryParams = new SearchRequestParamsWrapper(params, 0, 0);
        // Building the semantic branch embeds the query, so the branches are built on the executor
        // and waited for up to rank.fusion.timeout, as Fess-side fusion waits for their searches.
        final Integer timeout = ComponentUtil.getFessConfig().getRankFusionTimeoutAsInteger();
        final long timeoutNanos = timeout != null && timeout > 0 ? TimeUnit.MILLISECONDS.toNanos(timeout) : 0L;
        final long startTime = System.nanoTime();
        final List<Future<Optional<QueryBuilder>>> futures = new ArrayList<>(searchers.length - 1);
        for (int i = 1; i < searchers.length; i++) {
            final RankFusionSearcher searcher = searchers[i];
            futures.add(submitInRequestContext(() -> searcher.buildSubQuery(query, subQueryParams, userBean)));
        }
        final List<QueryBuilder> subQueries = new ArrayList<>(searchers.length - 1);
        // A branch that failed or did not answer in time is left out, and the response says so: the
        // results lack what that branch would have found.
        boolean branchFailed = false;
        boolean branchTimedOut = false;
        for (int i = 1; i < searchers.length; i++) {
            final RankFusionSearcher searcher = searchers[i];
            final Future<Optional<QueryBuilder>> future = futures.get(i - 1);
            try {
                final Optional<QueryBuilder> subQuery =
                        timeoutNanos > 0L ? future.get(Math.max(0L, timeoutNanos - (System.nanoTime() - startTime)), TimeUnit.NANOSECONDS)
                                : future.get();
                // The name comes back on each hit in matched_queries, which is how the
                // fused response still says which branch found a document.
                subQuery.map(q -> q.queryName(searcher.getName())).ifPresent(subQueries::add);
            } catch (final TimeoutException e) {
                future.cancel(true);
                logger.warn("{} did not build its query within {}ms ({}); it is left out of this search. query={}", searcher.getName(),
                        timeout, FessConfig.RANK_FUSION_TIMEOUT, LogUtil.sanitize(LogUtil.queryText(query)));
                branchTimedOut = true;
            } catch (final InterruptedException e) {
                logger.warn("Building the query of {} was interrupted; it is left out of this search. query={}", searcher.getName(),
                        LogUtil.sanitize(LogUtil.queryText(query)), e);
                Thread.currentThread().interrupt();
                branchFailed = true;
            } catch (final ExecutionException e) {
                logger.warn("{} could not contribute to a fused search; it is left out of this search. query={}", searcher.getName(),
                        LogUtil.sanitize(LogUtil.queryText(query)), e.getCause());
                branchFailed = true;
            }
        }
        final boolean branchMissing = branchFailed || branchTimedOut;
        if (subQueries.isEmpty()) {
            // Every branch declined or failed. Running them as separate searches would only produce
            // the empty results they just produced, so answer with the main searcher.
            return searchWithMainSearcher(searchers[0], query, params, userBean, branchMissing, branchTimedOut);
        }
        final Optional<SearchResult> fused;
        try {
            fused = searchers[0].searchWithSubQueries(query, params, userBean, subQueries);
        } catch (final InvalidQueryException | ResultOffsetExceededException | InvalidAccessTokenException
                | SearchEngineUnavailableException e) {
            throw e;
        } catch (final Exception e) {
            logger.warn("A fused search failed; falling back to rank fusion in Fess. query={}", LogUtil.sanitize(LogUtil.queryText(query)),
                    e);
            return null;
        }
        if (fused.isEmpty()) {
            if (logger.isDebugEnabled()) {
                logger.debug("{} declined to fuse this search; rank fusion is performed by Fess. query={}", searchers[0].getName(), query);
            }
            return null;
        }
        final SearchResult searchResult = fused.get();
        // The engine ranks pagination_depth results of each branch per shard, so the pager stops
        // there. Its total is exact below the depth; at or above it, the engine can count fewer
        // hits than match while still calling the count exact. A fusion block counts every match.
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final int paginationDepth = fessConfig.getRankFusionEnginePaginationDepth();
        final boolean countMayFallShort =
                !fessConfig.isRankFusionEngineFusionBlock() && searchResult.getAllRecordCount() >= paginationDepth;
        final String relation = countMayFallShort ? Relation.GREATER_THAN_OR_EQUAL_TO.toString() : searchResult.getAllRecordCountRelation();
        final QueryResponseList responseList =
                createResponseList(searchResult.getDocumentList(), searchResult.getAllRecordCount(), relation, searchResult.getQueryTime(),
                        searchResult.isPartialResults() || branchMissing, searchResult.isTimedOut() || branchTimedOut,
                        searchResult.isShardFailed(), searchResult.getFacetResponse(), params.getStartPosition(), params.getPageSize(), 0);
        responseList.limitPagedRecordCount(paginationDepth);
        return responseList;
    }

    /**
     * Gets the array of available searchers based on configuration.
     * Filters the searchers list to include only those specified in the available searcher name set.
     * If no specific searchers are configured, returns all searchers.
     *
     * @return array of available RankFusionSearcher instances
     */
    protected RankFusionSearcher[] getAvailableSearchers() {
        if (searchers.isEmpty()) {
            logger.warn("No searchers registered");
            return new RankFusionSearcher[0];
        }
        // rank.fusion.searchers is usually set from the admin screen's System Property field, which
        // changes it at runtime, so a change is picked up here instead of only by update().
        if (!Objects.equals(System.getProperty("rank.fusion.searchers"), availableSearcherNames)) {
            load();
        }
        final Set<String> nameSet = availableSearcherNameSet;
        if (nameSet.isEmpty()) {
            return searchers.toArray(new RankFusionSearcher[0]);
        }
        final RankFusionSearcher[] availableSearchers =
                searchers.stream().filter(searcher -> nameSet.contains(searcher.getName())).toArray(RankFusionSearcher[]::new);
        if (availableSearchers.length == 0) {
            if (logger.isDebugEnabled()) {
                logger.debug("No available searchers from {}, falling back to default searcher", nameSet);
            }
            return new RankFusionSearcher[] { searchers.get(0) };
        }
        return availableSearchers;
    }

    /**
     * Performs concurrent searches using multiple searchers and fuses the results.
     * Executes searches in parallel across all provided searchers, then combines the results
     * using rank fusion algorithms to produce a unified result set.
     *
     * <p>The main searcher runs on the calling thread and is always waited for. The other searchers
     * run on the executor and are waited for up to {@code rank.fusion.timeout} milliseconds, counted
     * from their submission. One that has not answered by then - an embedding provider that accepted
     * the query and never replied, for instance - is left out of this search, and the response is
     * flagged as partial and timed out. One that fails, or answers with a partial result of its own
     * - the semantic searcher does when the query cannot be embedded or its request fails - makes
     * the response partial as well.</p>
     *
     * <p>The list the pages are cut from is the head - the first {@code windowSize / 2} documents by
     * fused score - followed by the rest of the main searcher's window in its order, then by the
     * main searcher's documents past the window. The offset is the number of the head's documents
     * that are not in the main searcher's window, and the list holds {@code windowSize + offset}
     * positions before the documents past the window begin. A page that starts before that is cut
     * from the one fused request: the main request asks for {@code windowSize + pageSize}
     * documents, so the first rows past the window are in hand. A page that starts at or after
     * {@code windowSize + offset} is answered by the main searcher alone, shifted back by the
     * request's {@code offset} - the offset the response to the previous page reported. Without
     * it, the shift is zero. So the pages from {@code windowSize / 2} up to {@code windowSize +
     * offset} cost the vector searchers' queries too, which they did not before.</p>
     *
     * @param searchers array of searchers to use for concurrent searching
     * @param query the search query string
     * @param params search request parameters including pagination and filters
     * @param userBean optional user information for personalized search
     * @return list of search result documents with fused ranking scores
     */
    protected List<Map<String, Object>> searchWithMultipleSearchers(final RankFusionSearcher[] searchers, final String query,
            final SearchRequestParams params, final OptionalThing<FessUserBean> userBean) {
        if (logger.isDebugEnabled()) {
            logger.debug("Sending query to searchers: query={}", query);
        }
        final int pageSize = params.getPageSize();
        final int startPosition = params.getStartPosition();
        int requestOffset = params.getOffset();
        if (requestOffset < 0) {
            requestOffset = 0;
        } else if (requestOffset > windowSize / 2) {
            requestOffset = windowSize / 2;
        }
        if (startPosition >= windowSize + requestOffset) {
            if (logger.isDebugEnabled()) {
                logger.debug("Deep pagination detected: startPosition={}, windowSize={}, falling back to main searcher", startPosition,
                        windowSize);
            }
            int start = startPosition - requestOffset;
            if (start < 0) {
                start = 0;
            }
            if (logger.isDebugEnabled()) {
                logger.debug("Adjusted start position: original={}, adjusted={}, offset={}", startPosition, start, requestOffset);
            }
            final SearchRequestParams reqParams = new SearchRequestParamsWrapper(params, start, pageSize);
            final SearchResult searchResult = searchers[0].search(query, reqParams, userBean);
            long allRecordCount = searchResult.getAllRecordCount();
            if (Relation.EQUAL_TO.toString().equals(searchResult.getAllRecordCountRelation())) {
                allRecordCount += requestOffset;
            }
            return createResponseList(searchResult.getDocumentList(), allRecordCount, searchResult.getAllRecordCountRelation(),
                    searchResult.getQueryTime(), searchResult.isPartialResults(), searchResult.isTimedOut(), searchResult.isShardFailed(),
                    searchResult.getFacetResponse(), params.getStartPosition(), pageSize, requestOffset);
        }

        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final int rankConstant = fessConfig.getRankFusionRankConstantAsInteger();
        if (searchers.length == 0) {
            logger.warn("searchWithMultipleSearchers called with empty searcher array");
            return createDegradedResponseList(params, params.getPageSize());
        }
        final int size = windowSize / searchers.length;
        if (logger.isDebugEnabled()) {
            logger.debug("Search parameters: windowSize={}, sizePerSearcher={}, rankConstant={}", windowSize, size, rankConstant);
        }
        final Integer timeout = fessConfig.getRankFusionTimeoutAsInteger();
        final long timeoutNanos = timeout != null && timeout > 0 ? TimeUnit.MILLISECONDS.toNanos(timeout) : 0L;
        final long startTime = System.nanoTime();
        final List<Future<SearchResult>> resultList = new ArrayList<>();
        for (int i = 1; i < searchers.length; i++) {
            final SearchRequestParams reqParams = new SearchRequestParamsWrapper(params, 0, size);
            final RankFusionSearcher searcher = searchers[i];
            resultList.add(submitInRequestContext(() -> searcher.search(query, reqParams, userBean)));
        }
        final SearchResult[] results = new SearchResult[searchers.length];
        // The main searcher runs on the calling thread. rank.fusion.timeout does not apply to it -
        // the search engine's own timeouts do - and it never queues for a pool thread behind
        // searchers that are still waiting on an unresponsive provider.
        try {
            // the window, and the first rows past it, which a page just after the window needs
            results[0] = searchers[0].search(query, new SearchRequestParamsWrapper(params, 0, windowSize + pageSize), userBean);
        } catch (final InvalidQueryException | ResultOffsetExceededException | InvalidAccessTokenException
                | SearchEngineUnavailableException e) {
            throw e;
        } catch (final Exception e) {
            logger.warn("Search operation failed with exception", e);
            // The search did not run, so the answer is partial, and its zero total stays a lower
            // bound (the default relation), as createDegradedResponseList reports it. An empty
            // result that is not flagged reads as a complete search that found nothing.
            results[0] = SearchResult.create().partialResults(true).build();
        }
        boolean searcherTimedOut = false;
        for (int i = 1; i < searchers.length; i++) {
            final Future<SearchResult> future = resultList.get(i - 1);
            try {
                if (timeoutNanos > 0L) {
                    results[i] = future.get(Math.max(0L, timeoutNanos - (System.nanoTime() - startTime)), TimeUnit.NANOSECONDS);
                } else {
                    results[i] = future.get();
                }
            } catch (final TimeoutException e) {
                future.cancel(true);
                logger.warn("{} did not return results within {}ms ({}); it is left out of this search. query={}", searchers[i].getName(),
                        timeout, FessConfig.RANK_FUSION_TIMEOUT, LogUtil.sanitize(LogUtil.queryText(query)));
                searcherTimedOut = true;
                results[i] = SearchResult.create().build();
            } catch (final InterruptedException e) {
                logger.warn("Search operation was interrupted", e);
                Thread.currentThread().interrupt(); // Restore interrupt status
                results[i] = SearchResult.create().partialResults(true).build();
            } catch (final ExecutionException e) {
                if (e.getCause() instanceof final InvalidQueryException iqe) {
                    throw iqe;
                }
                if (e.getCause() instanceof final ResultOffsetExceededException roee) {
                    throw roee;
                }
                if (e.getCause() instanceof final InvalidAccessTokenException iate) {
                    throw iate;
                }
                if (e.getCause() instanceof final SearchEngineUnavailableException seue) {
                    throw seue;
                }
                logger.warn("Search operation failed with exception", e.getCause());
                // The searcher did not run, so the fused results lack what it would have found.
                results[i] = SearchResult.create().partialResults(true).build();
            }
        }
        // Another searcher that could not contribute fully - it failed, or its own request came
        // back incomplete - makes the fused results partial as well, as a timed-out one does.
        boolean searcherPartial = searcherTimedOut;
        for (int i = 1; i < results.length; i++) {
            searcherPartial |= results[i].isPartialResults();
        }

        final String scoreField = fessConfig.getRankFusionScoreField();
        // Insertion order is the main searcher's rank first, so documents with equal fused scores
        // are ordered the same way on every request instead of by hash order.
        final Map<String, Map<String, Object>> documentsByIdMap = new LinkedHashMap<>();
        final String idField = fessConfig.getIndexFieldId();
        // The ids the main searcher returned in its window (windowSize documents), best first.
        final List<String> mainSearcherIds = new ArrayList<>();
        final Set<Object> mainSearcherIdSet = new HashSet<>();
        // The main searcher's documents past its window: they are not fused, only listed after it.
        final List<Map<String, Object>> extraDocs = new ArrayList<>();
        for (int searcherIndex = 0; searcherIndex < results.length; searcherIndex++) {
            List<Map<String, Object>> docList = results[searcherIndex].getDocumentList();
            if (logger.isDebugEnabled()) {
                logger.debug("Searcher[{}]: retrieved {} documents / {} total documents", searcherIndex, docList.size(),
                        results[searcherIndex].getAllRecordCount());
            }
            if (searcherIndex == 0 && docList.size() > windowSize) {
                extraDocs.addAll(docList.subList(windowSize, docList.size()));
                docList = docList.subList(0, windowSize);
            }
            for (int docRank = 0; docRank < docList.size(); docRank++) {
                final Map<String, Object> doc = docList.get(docRank);
                if (doc != null && doc.get(idField) instanceof final String id) {
                    // Calculate RRF score: 1 / (rank_constant + rank)
                    final float rrfScore = 1.0f / (rankConstant + docRank);
                    if (documentsByIdMap.containsKey(id)) {
                        final Map<String, Object> existingDoc = documentsByIdMap.get(id);
                        final float currentScore = toFloat(existingDoc.get(scoreField));
                        existingDoc.put(scoreField, currentScore + rrfScore);
                        // Merge searcher names
                        final String[] searcherNames = DocumentUtil.getValue(doc, Constants.SEARCHER, String[].class);
                        if (searcherNames != null) {
                            final String[] existingSearchers = DocumentUtil.getValue(existingDoc, Constants.SEARCHER, String[].class);
                            if (existingSearchers != null) {
                                existingDoc.put(Constants.SEARCHER, ArrayUtil.addAll(existingSearchers, searcherNames));
                            } else {
                                existingDoc.put(Constants.SEARCHER, searcherNames);
                            }
                        }
                    } else {
                        doc.put(scoreField, Float.valueOf(rrfScore));
                        documentsByIdMap.put(id, doc);
                    }
                    if (searcherIndex == 0 && mainSearcherIdSet.add(id)) {
                        mainSearcherIds.add(id);
                    }
                }
            }
        }

        // Sort all documents by fused RRF score (descending)
        final var fusedDocs = documentsByIdMap.values()
                .stream()
                .sorted((doc1, doc2) -> Float.compare(toFloat(doc2.get(scoreField)), toFloat(doc1.get(scoreField))))
                .toList();

        // The list the pages are cut from: the head - the first windowSize / 2 documents by fused
        // score, whichever searcher found them - then the rest of the main searcher's window in its
        // own order, then the main searcher's documents past the window. offset is the number of the
        // head's documents that are not in the main searcher's window (another searcher alone found
        // them, or ranked them below the window). The list has windowSize + offset positions before
        // the documents past the window begin, so the main searcher's document at index
        // (windowSize + n) is at position (windowSize + offset + n). A deep page, which does not
        // fuse, reads it with start - offset, so a client that sends back the offset of the response
        // it got pages through the list without a gap or a repeat.
        // Residual: a head document that matches the main searcher's query but ranked below its
        // window is counted in offset like any other, and is reached again in the main searcher's
        // order, so it is shown twice. Each such document adds one row, which record_count
        // includes, so the pages still tile; there are at most offset of them.
        final int headLimit = windowSize / 2;
        final List<Map<String, Object>> head = fusedDocs.subList(0, Math.min(headLimit, fusedDocs.size()));
        final Set<Object> headIdSet = new HashSet<>();
        int offset = 0;
        for (final Map<String, Object> doc : head) {
            headIdSet.add(doc.get(idField));
            if (!mainSearcherIdSet.contains(doc.get(idField))) {
                offset++;
            }
        }
        final List<Map<String, Object>> orderedDocs = new ArrayList<>(head);
        for (final String id : mainSearcherIds) {
            if (!headIdSet.contains(id)) {
                orderedDocs.add(documentsByIdMap.get(id));
            }
        }
        orderedDocs.addAll(extraDocs);
        if (logger.isDebugEnabled()) {
            logger.debug("Calculated offset: {}, head size: {}, listed documents: {}, total fused documents: {}", offset, head.size(),
                    orderedDocs.size(), fusedDocs.size());
            final int logLimit = Math.min(10, head.size());
            for (int i = 0; i < logLimit; i++) {
                final Map<String, Object> doc = head.get(i);
                logger.debug("Fused rank[{}]: id={}, score={}", i, doc.get(idField), doc.get(scoreField));
            }
        }

        final SearchResult mainResult = results[0];
        long allRecordCount = mainResult.getAllRecordCount();
        if (Relation.EQUAL_TO.toString().equals(mainResult.getAllRecordCountRelation())) {
            allRecordCount += offset;
        }
        return createResponseList(extractList(orderedDocs, pageSize, startPosition), allRecordCount, mainResult.getAllRecordCountRelation(),
                mainResult.getQueryTime(), mainResult.isPartialResults() || searcherPartial, mainResult.isTimedOut() || searcherTimedOut,
                mainResult.isShardFailed(), mainResult.getFacetResponse(), startPosition, pageSize, offset);
    }

    /**
     * Runs a task of the current search on the executor, with the current request and response
     * visible to it.
     *
     * <p>A searcher reads the request - the user's roles, the virtual host, the query embedding
     * kept for the request - when it builds its query, so it must see the same request on a pool
     * thread as on the calling one.</p>
     *
     * @param <T> the type of the task's result
     * @param task the task to run
     * @return the future of the task
     */
    protected <T> Future<T> submitInRequestContext(final Callable<T> task) {
        final ExternalContext externalContext = SingletonLaContainerFactory.getExternalContext();
        final OptionalThing<HttpServletRequest> requestOpt = LaRequestUtil.getOptionalRequest();
        final OptionalThing<HttpServletResponse> responseOpt = LaResponseUtil.getOptionalResponse();
        return executorService.submit(() -> {
            try {
                if (externalContext != null) {
                    requestOpt.ifPresent(externalContext::setRequest);
                    responseOpt.ifPresent(externalContext::setResponse);
                }
                return task.call();
            } finally {
                if (externalContext != null) {
                    externalContext.setRequest(null);
                    externalContext.setResponse(null);
                }
            }
        });
    }

    /**
     * Extracts a subset of documents from the full result list based on pagination parameters.
     * Applies proper bounds checking to ensure the extracted range is within the document list size.
     *
     * @param docs the full list of search result documents
     * @param pageSize the number of documents to include in the page
     * @param startPosition the starting position for pagination
     * @return sublist of documents for the requested page
     */
    protected List<Map<String, Object>> extractList(final List<Map<String, Object>> docs, final int pageSize, final int startPosition) {
        final int size = docs.size();
        if (size == 0 || startPosition >= size) {
            return Collections.emptyList();
        }
        final int fromIndex = Math.max(0, startPosition);
        int toIndex = fromIndex + pageSize;
        if (toIndex >= size) {
            toIndex = size;
        }
        return docs.subList(fromIndex, toIndex);
    }

    /**
     * Performs a search using only the main searcher without rank fusion.
     * This method is used when only one searcher is available or configured.
     *
     * @param searcher the main searcher to use for the search operation
     * @param query the search query string
     * @param params search request parameters including pagination and filters
     * @param userBean optional user information for personalized search
     * @return list of search result documents from the main searcher
     */
    protected List<Map<String, Object>> searchWithMainSearcher(final RankFusionSearcher searcher, final String query,
            final SearchRequestParams params, final OptionalThing<FessUserBean> userBean) {
        return searchWithMainSearcher(searcher, query, params, userBean, false, false);
    }

    /**
     * Performs a search using only the main searcher, for a search that other searchers should
     * have taken part in but could not.
     *
     * @param searcher the main searcher to use for the search operation
     * @param query the search query string
     * @param params search request parameters including pagination and filters
     * @param userBean optional user information for personalized search
     * @param partialResults whether another searcher was left out, so the results are partial whatever the main searcher returns
     * @param timedOut whether another searcher was left out because it did not answer in time
     * @return list of search result documents from the main searcher
     */
    protected List<Map<String, Object>> searchWithMainSearcher(final RankFusionSearcher searcher, final String query,
            final SearchRequestParams params, final OptionalThing<FessUserBean> userBean, final boolean partialResults,
            final boolean timedOut) {
        if (logger.isDebugEnabled()) {
            logger.debug("Sending query to main searcher: query={}", query);
        }
        final int pageSize = params.getPageSize();
        try {
            final SearchResult searchResult = searcher.search(query, params, userBean);
            return createResponseList(searchResult.getDocumentList(), searchResult.getAllRecordCount(),
                    searchResult.getAllRecordCountRelation(), searchResult.getQueryTime(),
                    searchResult.isPartialResults() || partialResults, searchResult.isTimedOut() || timedOut, searchResult.isShardFailed(),
                    searchResult.getFacetResponse(), params.getStartPosition(), pageSize, 0);
        } catch (final InvalidQueryException | ResultOffsetExceededException | InvalidAccessTokenException
                | SearchEngineUnavailableException e) {
            // These say the request was refused, not that the searcher broke. Swallowing one and
            // returning an empty list would report a refusal as a successful search of nothing,
            // and would log a stack trace for a caller-supplied credential on every request.
            // A search engine out of capacity refuses as well, and the caller is told to retry.
            throw e;
        } catch (final Exception e) {
            logger.warn("Main searcher failed to execute search for query: {}", LogUtil.sanitize(LogUtil.queryText(query)), e);
            return createDegradedResponseList(params, pageSize);
        }
    }

    /**
     * Creates the empty response returned when a search could not actually be executed.
     * <p>
     * Distinct from an ordinary zero-hit result: here the query never reached a searcher, or the
     * searcher threw. Both used to be reported with {@code partialResults} set to {@code false},
     * which tells every consumer -- the search UI, {@code /api/v1/documents}, {@code
     * /api/v2/search}, and any MCP or other API client on top of them -- that this is a complete
     * result set that happens to contain nothing. A caller then cannot distinguish "no document
     * matches" from "the search engine is unreachable", and an automated one will report the
     * former. The same flag is already set for a timeout, which is the milder version of exactly
     * this condition.
     * </p>
     * <p>
     * The count relation carries the same distinction. No total was ever obtained here, so the
     * response says {@code GREATER_THAN_OR_EQUAL_TO} rather than {@code EQUAL_TO}: zero or more
     * documents match, which is all that is actually known. Declaring the zero exact would
     * contradict the {@code partialResults} flag set beside it.
     * </p>
     *
     * @param params search request parameters, for the start position
     * @param pageSize the page size to report
     * @return an empty response list flagged as partial
     */
    protected QueryResponseList createDegradedResponseList(final SearchRequestParams params, final int pageSize) {
        return createResponseList(Collections.emptyList(), 0, Relation.GREATER_THAN_OR_EQUAL_TO.toString(), 0, true, false, false, null,
                params.getStartPosition(), pageSize, 0);
    }

    /**
     * Creates a QueryResponseList containing the search results and metadata.
     * Wraps the document list with additional information about the search operation
     * including record counts, timing, and pagination details.
     *
     * @param documentList the list of search result documents
     * @param allRecordCount the total number of records found
     * @param allRecordCountRelation the relationship of the record count (exact, approximate, etc.)
     * @param queryTime the time taken to execute the search query
     * @param partialResults whether the results are partial due to timeout or other constraints
     * @param timedOut whether the query timeout elapsed
     * @param shardFailed whether a shard failed
     * @param facetResponse the facet information for the search results
     * @param start the starting position for pagination
     * @param pageSize the size of the current page
     * @param offset the offset applied to the results
     * @return QueryResponseList containing the search results and metadata
     */
    protected QueryResponseList createResponseList(final List<Map<String, Object>> documentList, final long allRecordCount,
            final String allRecordCountRelation, final long queryTime, final boolean partialResults, final boolean timedOut,
            final boolean shardFailed, final FacetResponse facetResponse, final int start, final int pageSize, final int offset) {
        return new QueryResponseList(documentList, allRecordCount, allRecordCountRelation, queryTime, partialResults, timedOut, shardFailed,
                facetResponse, start, pageSize, offset);
    }

    /**
     * Converts an object value to a float for score calculations.
     * Handles Float and String types, returning 0.0f for unsupported types.
     *
     * @param value the object to convert to float
     * @return float representation of the value, or 0.0f if conversion fails
     */
    protected float toFloat(final Object value) {
        if (value instanceof final Number n) {
            return n.floatValue();
        }
        if (value instanceof final String s) {
            try {
                return Float.parseFloat(s);
            } catch (final NumberFormatException e) {
                if (logger.isDebugEnabled()) {
                    logger.debug("Failed to parse float value: {}", s);
                }
            }
        }
        return 0.0f;
    }

    /**
     * Wrapper class for SearchRequestParams that allows overriding specific parameters.
     * This wrapper is used to modify pagination parameters while preserving all other
     * search request parameters from the parent object.
     */
    protected static class SearchRequestParamsWrapper extends SearchRequestParams {
        private final SearchRequestParams parent;
        private final int startPosition;
        private final int pageSize;

        SearchRequestParamsWrapper(final SearchRequestParams parent, final int startPosition, final int pageSize) {
            this.parent = parent;
            this.startPosition = startPosition;
            this.pageSize = pageSize;
        }

        /**
         * Gets the parent SearchRequestParams object that this wrapper delegates to.
         *
         * @return the parent SearchRequestParams instance
         */
        public SearchRequestParams getParent() {
            return parent;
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
            return parent.getGeoInfo();
        }

        @Override
        public FacetInfo getFacetInfo() {
            return parent.getFacetInfo();
        }

        @Override
        public HighlightInfo getHighlightInfo() {
            return parent.getHighlightInfo();
        }

        @Override
        public String getSort() {
            return parent.getSort();
        }

        @Override
        public int getStartPosition() {
            return startPosition;
        }

        @Override
        public int getOffset() {
            return 0;
        }

        @Override
        public int getPageSize() {
            return pageSize;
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
        public boolean hasConditionQuery() {
            return parent.hasConditionQuery();
        }

        @Override
        public String[] getResponseFields() {
            return parent.getResponseFields();
        }

        @Override
        public int hashCode() {
            return parent.hashCode();
        }

        @Override
        public boolean equals(final Object obj) {
            return parent.equals(obj);
        }

        @Override
        public String toString() {
            return parent.toString();
        }
    }

    /**
     * Sets the main searcher at index 0 of the searchers list.
     * This method is used to configure the primary searcher for rank fusion processing.
     * If searchers list is empty, adds the searcher; otherwise, replaces the first searcher.
     *
     * @param searcher the RankFusionSearcher to set as the main searcher
     */
    public void setSearcher(final RankFusionSearcher searcher) {
        if (searchers.isEmpty()) {
            searchers.add(searcher);
        } else {
            searchers.set(0, searcher);
        }
    }

    /**
     * Registers a new searcher with the rank fusion processor.
     * Adds the searcher to the searchers list and initializes the executor service
     * if it hasn't been created yet. The executor service is created with a thread pool
     * sized based on configuration or system capabilities.
     *
     * @param searcher the RankFusionSearcher to register
     */
    public void register(final RankFusionSearcher searcher) {
        if (logger.isDebugEnabled()) {
            logger.debug("Registering searcher: class={}, name={}", searcher.getClass().getSimpleName(), searcher.getName());
        }
        searchers.add(searcher);
        synchronized (this) {
            if (executorService == null) {
                int numThreads = ComponentUtil.getFessConfig().getRankFusionThreadsAsInteger();
                if (numThreads <= 0) {
                    numThreads = Runtime.getRuntime().availableProcessors() * 3 / 2 + 1;
                }
                if (logger.isDebugEnabled()) {
                    logger.debug("Initializing executor service with {} threads", numThreads);
                }
                executorService = Executors.newFixedThreadPool(numThreads);
            }
        }
    }
}
