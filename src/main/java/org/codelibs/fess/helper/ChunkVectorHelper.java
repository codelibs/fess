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

import java.io.InterruptedIOException;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.chunk.ChunkerManager;
import org.codelibs.fess.embedding.AbstractEmbeddingClient;
import org.codelibs.fess.embedding.EmbeddingClientManager;
import org.codelibs.fess.embedding.EmbeddingException;
import org.codelibs.fess.embedding.RetryableEmbeddingException;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.client.SearchEngineClientException;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.codelibs.fesen.opensearch.action.admin.indices.mapping.get.GetMappingsResponse;
import org.codelibs.fesen.opensearch.cluster.metadata.MappingMetadata;
import org.codelibs.fesen.opensearch.index.query.BoolQueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilders;

import jakarta.annotation.PostConstruct;

/**
 * Orchestrates the ingestion half of content-chunk vector search: the
 * {@code content_chunk_vector} field is defined statically in the shipped OpenSearch document
 * mapping ({@code doc.json}), and this helper performs the per-document
 * CAS chunk+embed read-modify-write ({@link #processDocument(String)} /
 * {@link #processBatch(List)}), and owns the whole scheduled processing run
 * ({@link #executeChunkVectorProcessing()}): pending-document scroll, batch
 * partitioning, bounded-concurrency fan-out, and the per-run mode resolution
 * between full embedding, chunk-only mode (embedding configured off:
 * {@code content_chunker.embedding.name=none} or no client registered), and
 * skipping the run entirely (embedding configured but transiently
 * unreachable).
 */
public class ChunkVectorHelper {

    private static final Logger logger = LogManager.getLogger(ChunkVectorHelper.class);

    /** Sub-field of {@link Constants#CONTENT_CHUNK_VECTOR_FIELD} holding the knn_vector value. */
    public static final String VECTOR_SUBFIELD = "vector";

    /** System property key enabling the semantic chunk search integration. */
    public static final String SEMANTIC_SEARCH_ENABLED_PROPERTY = "content_chunker.search.enabled";

    /**
     * System property key for the ANN engine: the shipped {@code content_chunk_vector} mapping's
     * {@code method.engine} is resolved from this key via the
     * {@code ${fess.content_chunker.search.knn.engine}} placeholder in {@code doc.json}
     * (substituted at index-creation time). It has no query-time reader --
     * {@code SemanticChunkSearcher}'s score-scale conversion is the same for every engine -- so
     * {@link #getKnnEngine()} exists solely to validate the value before it is spliced into the
     * shipped mapping.
     */
    public static final String KNN_ENGINE_PROPERTY = "content_chunker.search.knn.engine";

    /**
     * Default value of {@link #KNN_ENGINE_PROPERTY}. Exposed as a constant (rather than requiring
     * callers to go through {@link #getKnnEngine()}) so {@link
     * org.codelibs.fess.opensearch.client.SearchEngineClient SearchEngineClient}'s pre-flight
     * embedded-engine WARN -- which runs very early in {@code open()}, before this helper component
     * would otherwise be resolved for the first time in that method -- can share this literal
     * without adding a new live component lookup at that point. See that class's Javadoc for the
     * fuller rationale for choosing the constant over the getter there.
     */
    public static final String DEFAULT_KNN_ENGINE = "lucene";

    /**
     * System property key for the ANN method used by the {@code content_chunk_vector} mapping's
     * {@code method.name}, resolved via the {@code ${fess.content_chunker.search.knn.method}}
     * placeholder in {@code doc.json} (substituted at index-creation time). Unlike
     * {@link #KNN_SPACE_TYPE_PROPERTY}, this key has no query-time reader --
     * {@code SemanticChunkSearcher}'s score-scale conversion does not depend on the ANN
     * method -- so {@link #getKnnMethod()} exists solely to validate the value before it is spliced
     * into the shipped mapping.
     */
    public static final String KNN_METHOD_PROPERTY = "content_chunker.search.knn.method";

    /**
     * System property key for the ANN space type, read by both sides of the k-NN feature: the
     * shipped {@code content_chunk_vector} mapping's {@code method.space_type} is resolved from
     * this same key via the {@code ${fess.content_chunker.search.knn.space_type}} placeholder in
     * {@code doc.json} (substituted at index-creation time), and {@link #getKnnSpaceType()} reads
     * it again at query time so {@code SemanticChunkSearcher}'s score-scale conversion always
     * agrees with the space type actually baked into the live mapping.
     */
    public static final String KNN_SPACE_TYPE_PROPERTY = "content_chunker.search.knn.space_type";

    /**
     * The k-NN plugin's own maximum {@code dimension} for a {@code knn_vector} field, uniform across
     * every engine (verified against {@code KNNEngine.MAX_DIMENSIONS_BY_ENGINE} in the k-NN plugin
     * source at the OpenSearch version this project targets -- 16,000 for nmslib, faiss, and lucene
     * alike). {@link #getKnnDimension()} rejects anything above this the same way it rejects a
     * non-positive value: a dimension the k-NN plugin will refuse would otherwise reach {@code
     * preparePutMapping} unvalidated and 400 it, exactly like an empty or non-numeric value.
     */
    protected static final int MAX_KNN_DIMENSION = 16_000;

    /** System property key for the maximum number of chunks a single document may produce. */
    protected static final String MAX_CHUNKS_PER_DOCUMENT_PROPERTY = "content_chunker.max_chunks_per_document";

    /** Default value of {@link #MAX_CHUNKS_PER_DOCUMENT_PROPERTY}. */
    protected static final int DEFAULT_MAX_CHUNKS_PER_DOCUMENT = 1000;

    /** Number of document IDs fetched per scroll batch. */
    protected static final int SCROLL_SIZE = 100;

    /**
     * System property key for the bounded concurrency of the run's embedding calls: the number of
     * concurrently in-flight batches (each up to {@link #JOB_BULK_SIZE_PROPERTY} documents).
     */
    protected static final String JOB_CONCURRENCY_PROPERTY = "content_chunker.job.concurrency";

    /** System property key for the number of documents grouped into a single embedding call. */
    protected static final String JOB_BULK_SIZE_PROPERTY = "content_chunker.job.bulk_size";

    /**
     * System property key for the maximum number of pending document IDs collected (and therefore
     * processed) in a single run; bounds the memory the scroll phase holds.
     */
    protected static final String JOB_MAX_DOCUMENTS_PER_RUN_PROPERTY = "content_chunker.job.max_documents_per_run";

    /** Default value of {@link #JOB_CONCURRENCY_PROPERTY}. */
    protected static final int DEFAULT_JOB_CONCURRENCY = 2;

    /** Default value of {@link #JOB_BULK_SIZE_PROPERTY}. */
    protected static final int DEFAULT_JOB_BULK_SIZE = 20;

    /** Default value of {@link #JOB_MAX_DOCUMENTS_PER_RUN_PROPERTY}. A non-positive value means unlimited. */
    protected static final int DEFAULT_JOB_MAX_DOCUMENTS_PER_RUN = -1;

    /**
     * System property key (default {@code false}) opting a run in to reprocessing documents a
     * previous run marked {@code content_chunk_status="fail"}. Without it the {@code "fail"} status
     * is terminal for this job: {@link #buildPendingQuery(boolean)} never selects it again and
     * there is no attempt counter, so an operator who has fixed the root cause (a wrong model id,
     * an undeployed model, a provider that was returning 500s) has no in-product way to retry
     * short of a recrawl. Read live via {@code getSystemProperty}, like the feature's other keys,
     * so it can be flipped for one run and flipped back.
     */
    protected static final String JOB_RETRY_FAILED_PROPERTY = "content_chunker.job.retry_failed";

    /**
     * Config key of the built-in OpenSearch embedding client's model id, quoted verbatim in the
     * "provider not available" remediation message. Duplicated as a literal rather than read from
     * {@code OpenSearchEmbeddingClient} (where it is assembled from a private prefix and suffix)
     * purely so the operator-facing message can name it; pinned by a unit test.
     */
    protected static final String OPENSEARCH_MODEL_ID_PROPERTY = "content_chunker.embedding.opensearch.model.id";

    /** Maximum number of frames {@link #isRetryableEmbeddingFailure(Throwable)} walks in a cause chain. */
    private static final int MAX_CAUSE_CHAIN_DEPTH = 32;

    /**
     * How many times a document whose write lost a compare-and-set race is re-read and written
     * again before it is left pending for the next run. Each retry costs one read and one write and
     * no embedding call, so the bound only has to cover a writer that is briefly active (a thumbnail
     * update, a recrawl) and stops a document that keeps changing from holding the run.
     */
    protected static final int MAX_CONFLICT_RETRIES = 3;

    /** Documents whose write lost a compare-and-set race at least once in the current run. */
    private final AtomicInteger conflictRetried = new AtomicInteger();

    /** Of {@link #conflictRetried}, the documents a retry then stored. */
    private final AtomicInteger conflictRecovered = new AtomicInteger();

    /** Documents the current run durably marked {@code skipped}. */
    private final AtomicInteger skippedMarked = new AtomicInteger();

    /** Documents the current run durably marked {@code fail}. */
    private final AtomicInteger failedMarked = new AtomicInteger();

    /**
     * Default constructor.
     */
    public ChunkVectorHelper() {
        // Default constructor
    }

    /**
     * Executes one full chunk-vector processing run: resolves the run mode, scroll-collects
     * pending document IDs, partitions them into {@code content_chunker.job.bulk_size}-sized
     * batches, then fans those batches out across a bounded thread pool via
     * {@link #processBatch(List, boolean)}. This is the single entry the
     * {@link org.codelibs.fess.exec.ChunkVectorIndexer} child process (launched by
     * {@link org.codelibs.fess.job.ChunkVectorJob}) runs.
     *
     * <p>Run-mode resolution (only reached when {@link #isContentChunkerEnabled()}):</p>
     * <ul>
     * <li><b>chunk-only</b> -- embedding is configured off ({@code content_chunker.embedding.name}
     * is {@code "none"}, or no matching embedding client is registered; probed quietly via
     * {@link #isEmbeddingConfigured()}): content is chunked and written back as an array with
     * {@code content_chunk_status="chunked"}, and NO vector field is written. In a stock build the
     * "no client registered" half of that condition is unreachable -- {@code opensearchEmbeddingClient}
     * is declared unconditionally in core's own DI -- so the only way to select chunk-only mode is
     * {@code content_chunker.embedding.name=none}. Leaving the model id unset does NOT select it;
     * that lands in the <b>skip</b> branch below, forever.</li>
     * <li><b>skip</b> -- embedding is configured but the provider's liveness ping fails right now
     * (a transient outage): the whole run is skipped so pending documents stay pending. A
     * transient outage must NEVER flip processing into chunk-only mode, which would rewrite the
     * corpus without vectors.</li>
     * <li><b>embedding</b> -- embedding is configured and available: chunk + embed + write vectors
     * with {@code content_chunk_status="done"}, including the upgrade path for documents a prior
     * chunk-only run left {@code "chunked"} (their stored array elements are embedded directly,
     * never re-chunked).</li>
     * </ul>
     *
     * <p>The dimension-consistency and vector-mapping-presence guards
     * ({@link #checkDimensionConsistency()}, {@link #checkVectorMappingReady()}) run only when
     * embedding is active -- in chunk-only mode no vector is written, so neither can apply.</p>
     *
     * <p>A pending-document scroll failure is deliberately NOT caught here: it propagates to the
     * caller so the {@link org.codelibs.fess.exec.ChunkVectorIndexer} child process exits non-zero
     * and the parent {@link org.codelibs.fess.job.ChunkVectorJob} raises a
     * {@code JobProcessingException} -- unlike the intentional skips above, which are healthy
     * outcomes returned as a summary message (exit 0).</p>
     *
     * <p>No in-code overlap guard is present, and the scheduler serializes runs of the owning job
     * only within a single JVM. Every scheduled job is registered by {@code JobHelper#register}
     * with {@code uniqueBy(id)} plus {@code fessConfig.getSchedulerConcurrentExecModeAsEnum()}
     * (default {@code scheduler.concurrent.exec.mode=QUIT}), and all three
     * {@code JobConcurrentExec} modes forbid concurrent execution of the same unique job -- but
     * that registry is per-process. In a multi-node deployment where the job's scheduler target is
     * {@code all}, every Fess node starts its own run concurrently: the CAS write
     * ({@code _seq_no}/{@code _primary_term} conditional index) keeps the outcome correct, yet
     * each node still chunks and embeds the same pending documents, multiplying embedding-provider
     * spend. When running multiple Fess nodes, pin this job to a single node via its scheduler
     * target setting.</p>
     *
     * @return a summary result message (how many documents were processed and how many of them
     *         succeeded; when some did not, how many of those were marked failed, marked skipped or left
     *         pending; then how many documents lost a write race and were retried when any did; or the
     *         skip reason)
     */
    public String executeChunkVectorProcessing() {
        if (!isContentChunkerEnabled()) {
            // content_chunker.enabled is false: the scheduled run must be a complete no-op -- no
            // scroll, no fetch, no chunk, no write. Without this early return, enabling the
            // "Content Chunk Vector Indexer" job (an ordinary Admin > Scheduler action) without also
            // setting the separate content_chunker.enabled system property would run the full chunk
            // pipeline. Logged only at DEBUG so a site that simply does not use this feature never
            // sees WARN/INFO spam on each run.
            if (logger.isDebugEnabled()) {
                logger.debug("Content chunking is disabled; skipping chunk-vector processing.");
            }
            return "Content chunking is disabled. Skipped.";
        }

        final boolean embeddingActive = isEmbeddingConfigured();
        if (embeddingActive) {
            if (!isEmbeddingClientAvailable()) {
                // The embedding provider is configured but unreachable. Skip the whole run WITHOUT
                // scrolling/fetching/processing so pending documents stay pending -- and, critically,
                // do NOT fall back to chunk-only mode: a transient outage must never rewrite the
                // corpus without vectors. Logged at WARN so a genuine outage is visible; the
                // documents are retried once the provider recovers.
                //
                // The message must NOT describe this as a transient outage only: the identical
                // branch is taken forever by a PERMANENT misconfiguration -- content_chunker.enabled
                // is true but the model id was never set, so checkAvailabilityNow() can never
                // succeed -- and the operator sees this same line on every scheduled run with no
                // hint of what to change. Name both remediations.
                logger.warn("""
                        [ChunkVector] The embedding provider is not available; skipping chunk-vector processing to keep pending \
                        documents pending. If this repeats on every run it is a misconfiguration rather than a transient \
                        outage: set {} to a deployed model, or set {}={} to run chunk-only mode (content is chunked and \
                        marked "{}" without vectors).""", OPENSEARCH_MODEL_ID_PROPERTY, AbstractEmbeddingClient.EMBEDDING_NAME_PROPERTY,
                        Constants.NONE, Constants.CHUNKED);
                return "Embedding provider is not available. Skipped. If this repeats on every run, it is a misconfiguration rather "
                        + "than a transient outage: set " + OPENSEARCH_MODEL_ID_PROPERTY + " to a deployed model, or set "
                        + AbstractEmbeddingClient.EMBEDDING_NAME_PROPERTY + "=" + Constants.NONE + " to run chunk-only mode.";
            }
            if (!checkDimensionConsistency()) {
                // A confirmed embedding-dimension mismatch between the configured provider/model and
                // the live content_chunk_vector mapping was already logged at ERROR by
                // checkDimensionConsistency() -- skip this run entirely rather than letting every
                // pending document independently fail against OpenSearch's k-NN dimension-mismatch
                // rejection.
                return "Embedding dimension mismatch detected between the configured embedding provider and the existing "
                        + "content_chunk_vector mapping; skipping this run. See the ERROR log for details.";
            }
            if (!checkVectorMappingReady()) {
                // The live index confirmedly has no content_chunk_vector knn_vector mapping (e.g. it
                // was created by an older Fess version whose document mapping didn't define it).
                // Writing vectors now would dynamic-map them as a useless non-knn field -- skip the
                // run; the WARN with the remediation was already logged by checkVectorMappingReady().
                return "The live index has no content_chunk_vector (knn_vector) mapping; skipping this run to avoid "
                        + "dynamic-mapping vectors as a non-knn field. See the WARN log for details.";
            }
        } else if (logger.isInfoEnabled()) {
            logger.info(
                    "[ChunkVector] Embedding is not configured ({} is \"{}\" or no embedding client is registered); running in "
                            + "chunk-only mode: content is chunked and marked \"{}\" without vectors.",
                    AbstractEmbeddingClient.EMBEDDING_NAME_PROPERTY, Constants.NONE, Constants.CHUNKED);
        }

        conflictRetried.set(0);
        conflictRecovered.set(0);
        skippedMarked.set(0);
        failedMarked.set(0);

        // A scroll failure is a genuine run failure, not an intentional skip: let it propagate so
        // the ChunkVectorIndexer child process exits non-zero and the parent ChunkVectorJob
        // surfaces it as a JobProcessingException, instead of a healthy-looking summary string.
        final List<String> idList = scrollPendingIds(embeddingActive);

        final AtomicInteger processed = new AtomicInteger();
        final AtomicInteger recorded = new AtomicInteger();
        final AtomicInteger unrecorded = new AtomicInteger();

        final int bulkSize = Math.max(1, getJobBulkSize());
        final List<List<String>> batches = partitionIds(idList, bulkSize);

        final int concurrency = Math.max(1, getConcurrency());
        final ExecutorService executor = Executors.newFixedThreadPool(concurrency);
        try {
            final List<Future<?>> futures = new ArrayList<>(batches.size());
            for (final List<String> batch : batches) {
                futures.add(executor.submit(() -> {
                    try {
                        final Map<String, Boolean> results = processBatch(batch, embeddingActive);
                        for (final String id : batch) {
                            processed.incrementAndGet();
                            if (Boolean.TRUE.equals(results.get(id))) {
                                recorded.incrementAndGet();
                            } else {
                                unrecorded.incrementAndGet();
                            }
                        }
                    } catch (final Exception e) {
                        for (final String id : batch) {
                            processed.incrementAndGet();
                            unrecorded.incrementAndGet();
                        }
                        logger.warn("Failed to process a batch of {} document(s). ids={}", batch.size(), batch, e);
                    }
                }));
            }
            for (final Future<?> future : futures) {
                try {
                    future.get();
                } catch (final Exception e) {
                    logger.warn("Failed to wait for a batch-processing task.", e);
                }
            }
        } finally {
            executor.shutdown();
        }

        // "Recorded" means a terminal status was written, whichever one: the success path and the writes
        // of the skipped and failed statuses all return true. Only the first is a success.
        final int skipped = skippedMarked.get();
        final int failed = failedMarked.get();
        final int succeeded = recorded.get() - skipped - failed;
        final int notSucceeded = processed.get() - succeeded;
        final String summary = "Processed " + processed.get() + " documents. Succeeded: " + succeeded + ", Failed/Skipped: " + notSucceeded
                + "."
                + (notSucceeded == 0 ? "" : " Failed: " + failed + ", skipped: " + skipped + ", left pending: " + unrecorded.get() + ".");
        if (failed > 0) {
            logger.warn("[ChunkVector] {} document(s) were marked failed in this run. A failed document is not selected again unless "
                    + "{}=true; set it for one run once the cause is fixed.", failed, JOB_RETRY_FAILED_PROPERTY);
        }
        final int retried = conflictRetried.get();
        if (retried == 0) {
            return summary;
        }
        // Reported only when it happened, so a run nothing else wrote to reads as it always did.
        final int recovered = conflictRecovered.get();
        return summary + " Concurrent updates: " + retried + " document(s) were changed by another process before they could be written; "
                + recovered + " stored after a retry, " + (retried - recovered) + " left pending for the next run.";
    }

    /**
     * Quietly reports whether embedding is configured at all -- {@code content_chunker.embedding.name}
     * is not {@code "none"} AND a matching client is registered -- WITHOUT a liveness ping and
     * WITHOUT the per-miss WARN {@code EmbeddingClientManager#getClient()} logs, so a chunk-only
     * run probing this every execution stays quiet. Deliberately excludes availability: that
     * distinguishes "configured off" (chunk-only mode) from "configured but transiently down"
     * (skip the run). Overridable seam for tests.
     *
     * <p>Note that in a stock build the "no matching client is registered" half can never be false
     * for the default name: {@code opensearchEmbeddingClient} is declared unconditionally in core's
     * DI, so the only route into chunk-only mode is an explicit
     * {@code content_chunker.embedding.name=none}. An install that enables chunking but never sets
     * a model id therefore does NOT degrade to chunk-only -- it takes the availability-skip branch
     * on every run.</p>
     *
     * @return true if an embedding client is configured and registered
     */
    protected boolean isEmbeddingConfigured() {
        return ComponentUtil.getComponent(EmbeddingClientManager.class).hasConfiguredClient();
    }

    /**
     * Partitions {@code idList} into consecutive sub-lists of at most {@code bulkSize} elements
     * each (the last partition may be smaller).
     *
     * @param idList the full list of pending document IDs
     * @param bulkSize the maximum number of IDs per partition
     * @return the list of partitions, in order
     */
    protected List<List<String>> partitionIds(final List<String> idList, final int bulkSize) {
        final List<List<String>> batches = new ArrayList<>();
        for (int i = 0; i < idList.size(); i += bulkSize) {
            batches.add(idList.subList(i, Math.min(i + bulkSize, idList.size())));
        }
        return batches;
    }

    /**
     * Scroll-queries {@code fessConfig.getIndexDocumentUpdateIndex()} for
     * documents matching {@link #buildPendingQuery(boolean)}, restricted to just
     * the ID field, and collects matching IDs before returning (the
     * scroll context is fully closed by the time this method returns). Uses the
     * update-index alias -- not the search-index alias -- so this run never diverges
     * from this helper's own read/write index during a blue-green
     * crawl/reindex swap, matching the sibling {@code PurgeDocJob}/{@code UpdateLabelJob}
     * convention.
     *
     * <p>Collection stops once {@link #getJobMaxDocumentsPerRun()} IDs have been gathered, unless the
     * cap is non-positive, in which case every pending ID is collected in a single run. The cap exists
     * to bound the memory a single run holds; with it disabled a very large corpus materializes its
     * entire pending-ID set at once, so the chunk indexer JVM heap ({@code jvm.chunk.options}) may need
     * raising. The remaining pending documents stay pending and are picked up by the next (idempotent)
     * scheduled run. The cap is enforced by returning {@code false} from the cursor, which ends
     * the walk immediately; the point in time is released either way.</p>
     *
     * @param embeddingActive whether embedding is active for this run (widens the pending query to
     *            include {@code "chunked"} upgrade documents)
     * @return the list of pending document IDs: at most {@link #getJobMaxDocumentsPerRun()} entries,
     *         or every pending document when that cap is disabled (see
     *         {@link #isUnlimitedMaxDocuments(int)})
     */
    protected List<String> scrollPendingIds(final boolean embeddingActive) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final SearchEngineClient searchEngineClient = ComponentUtil.getSearchEngineClient();
        final int maxDocuments = getJobMaxDocumentsPerRun();
        final boolean unlimited = isUnlimitedMaxDocuments(maxDocuments);
        final List<String> idList = new ArrayList<>();
        searchEngineClient.scrollSearch(fessConfig.getIndexDocumentUpdateIndex(), requestBuilder -> {
            requestBuilder.setQuery(buildPendingQuery(embeddingActive))
                    .setSize(SCROLL_SIZE)
                    .setFetchSource(new String[] { fessConfig.getIndexFieldId() }, null);
            return true;
        }, source -> {
            final Object idObj = source.get(fessConfig.getIndexFieldId());
            if (idObj != null) {
                idList.add(idObj.toString());
            }
            if (!unlimited && idList.size() >= maxDocuments) {
                if (logger.isInfoEnabled()) {
                    logger.info("[ChunkVector] Reached the per-run document cap ({}); the remaining pending documents will be "
                            + "processed on the next scheduled run.", maxDocuments);
                }
                return false;
            }
            return true;
        });
        return idList;
    }

    /**
     * Builds the query matching documents pending processing for this run's mode:
     * {@code content_chunk_status} absent always matches; when embedding is active, documents a
     * prior chunk-only run left {@code content_chunk_status="chunked"} also match, so they are
     * upgraded in place (their stored chunk arrays embedded directly) once embedding is enabled.
     * In chunk-only mode {@code "chunked"} documents are already in their terminal state for that
     * mode and must NOT be reprocessed every run.
     *
     * <p>Documents a previous run marked {@code "fail"} are excluded by default -- reprocessing a
     * genuine poison document every run would burn provider spend forever. They are included only
     * when {@link #JOB_RETRY_FAILED_PROPERTY} is set, which is the operator's in-product way to
     * retry after fixing the root cause (there is deliberately no attempt counter and no automatic
     * retry). {@code "skipped"} is never reprocessed either way: it is a property of the document's
     * current content, cleared by the next recrawl.</p>
     *
     * @param embeddingActive whether embedding is active for this run
     * @return the query builder
     */
    protected QueryBuilder buildPendingQuery(final boolean embeddingActive) {
        final QueryBuilder statusAbsent =
                QueryBuilders.boolQuery().mustNot(QueryBuilders.existsQuery(Constants.CONTENT_CHUNK_STATUS_FIELD));
        final boolean retryFailed = isRetryFailedEnabled();
        if (!embeddingActive && !retryFailed) {
            return statusAbsent;
        }
        final BoolQueryBuilder query = QueryBuilders.boolQuery().should(statusAbsent).minimumShouldMatch(1);
        if (embeddingActive) {
            query.should(QueryBuilders.termQuery(Constants.CONTENT_CHUNK_STATUS_FIELD, Constants.CHUNKED));
        }
        if (retryFailed) {
            query.should(QueryBuilders.termQuery(Constants.CONTENT_CHUNK_STATUS_FIELD, Constants.FAIL));
        }
        return query;
    }

    /**
     * Reports whether this run should also reprocess documents a previous run marked
     * {@code content_chunk_status="fail"}, per {@link #JOB_RETRY_FAILED_PROPERTY} (default false).
     * Read live so an operator can enable it for a single run and turn it back off.
     *
     * @return true if failed documents must be re-selected as pending
     */
    protected boolean isRetryFailedEnabled() {
        return Boolean.parseBoolean(ComponentUtil.getFessConfig().getSystemProperty(JOB_RETRY_FAILED_PROPERTY, "false"));
    }

    /**
     * Gets the configured run concurrency.
     *
     * @return the value of {@code content_chunker.job.concurrency} (default 2)
     */
    protected int getConcurrency() {
        return getConfigInt(JOB_CONCURRENCY_PROPERTY, DEFAULT_JOB_CONCURRENCY);
    }

    /**
     * Gets the configured number of documents grouped into a single embedding call.
     *
     * @return the value of {@code content_chunker.job.bulk_size} (default 20)
     */
    protected int getJobBulkSize() {
        return getConfigInt(JOB_BULK_SIZE_PROPERTY, DEFAULT_JOB_BULK_SIZE);
    }

    /**
     * Gets the configured maximum number of pending documents collected (and processed) per run.
     *
     * @return the value of {@code content_chunker.job.max_documents_per_run} (default -1, i.e.
     *         unlimited; see {@link #isUnlimitedMaxDocuments(int)})
     */
    protected int getJobMaxDocumentsPerRun() {
        return getConfigInt(JOB_MAX_DOCUMENTS_PER_RUN_PROPERTY, DEFAULT_JOB_MAX_DOCUMENTS_PER_RUN);
    }

    /**
     * Determines whether the per-run document cap is disabled.
     *
     * @param maxDocuments the configured cap
     * @return {@code true} when the cap is non-positive, meaning every pending document is processed in one run
     */
    protected boolean isUnlimitedMaxDocuments(final int maxDocuments) {
        return maxDocuments <= 0;
    }

    /**
     * Post-construction hook, currently a no-op: the document-mapping and settings rewrite rules
     * this used to register have been removed now that the {@code content_chunk_vector} mapping
     * and the k-NN index settings are defined statically in the shipped index definitions
     * ({@code fess_indices/*}/{@code doc.json} and {@code fess_indices/*.json}), so a fresh
     * install has them without a reindex.
     */
    @PostConstruct
    public void init() {
        // no-op
    }

    /**
     * Checks whether the semantic chunk search integration is enabled
     * ({@code content_chunker.search.enabled}). Read by {@code SemanticChunkSearcher} to decide
     * whether ann (knn query) mode may be used at all; unrelated to the {@code content_chunk_vector}
     * mapping's ANN {@code method} block, which the shipped {@code doc.json} now defines
     * unconditionally (via the {@code ${fess.content_chunker.search.knn.*}} placeholders), not only
     * when this flag is on.
     *
     * @return true if semantic chunk search is enabled
     */
    public boolean isSemanticSearchEnabled() {
        return Boolean.parseBoolean(ComponentUtil.getFessConfig().getSystemProperty(SEMANTIC_SEARCH_ENABLED_PROPERTY, "false"));
    }

    /**
     * Gets the ANN method the {@code content_chunk_vector} mapping's knn_vector field is created
     * with. This reads {@link #KNN_METHOD_PROPERTY}, the exact same system property that
     * {@code doc.json}'s {@code ${fess.content_chunker.search.knn.method}} placeholder resolves
     * from at index-creation time. Unlike {@link #getKnnSpaceType()}, no query-time code re-reads
     * this value -- {@code SemanticChunkSearcher}'s score-scale conversion does not depend on the
     * ANN method -- so this getter exists purely to keep the mapping placeholder's validation in
     * one place rather than duplicated in {@code SearchEngineClient}.
     *
     * <p>{@code ivf} is deliberately not in the allowed set even though the k-NN plugin supports it
     * for faiss: {@code doc.json}'s {@code method.parameters} block is hardcoded to {@code {m,
     * ef_construction}} (HNSW-only -- IVF's parameter is {@code nlist}), so {@code ivf} would 400
     * {@code preparePutMapping} regardless of engine. This is not a capability this branch removes;
     * {@code ivf} was never reachable without also making the parameters block conditional, which is
     * a larger, separate change.</p>
     *
     * @return the method name (default {@code hnsw}, currently the only accepted value)
     */
    public String getKnnMethod() {
        return getKnnConfigToken(KNN_METHOD_PROPERTY, "hnsw", Set.of("hnsw"));
    }

    /**
     * Gets the ANN engine the {@code content_chunk_vector} mapping is created with. This reads
     * {@link #KNN_ENGINE_PROPERTY}, the system property that {@code doc.json}'s
     * {@code ${fess.content_chunker.search.knn.engine}} placeholder resolves from at index-creation
     * time. Embedded (zip) OpenSearch only supports {@code lucene} (its bundled
     * {@code opensearch-knn} has no JNI native libraries); Docker/external OpenSearch also
     * supports {@code faiss}.
     *
     * <p>{@code nmslib} is deliberately not in the allowed set: the k-NN plugin's own
     * {@code KNNEngine.ENGINES_SUPPORTING_NESTED_FIELDS} is {@code {LUCENE, FAISS}} only, and
     * {@code content_chunk_vector} is a {@code nested} field, so {@code nmslib} would 400 {@code
     * preparePutMapping} regardless of any other setting. It is also {@code @Deprecated} and
     * {@code restrictedFromVersion(3.0.0)} in the k-NN plugin (verified against {@code
     * KNNEngine.java} at the OpenSearch version this project targets), so it is rejected outright on
     * any OpenSearch this branch supports even for a non-nested field. This is not a capability this
     * branch removes; {@code nmslib} was never usable for this nested field on OpenSearch >= 3.0.</p>
     *
     * @return the engine name (default {@link #DEFAULT_KNN_ENGINE})
     */
    public String getKnnEngine() {
        return getKnnConfigToken(KNN_ENGINE_PROPERTY, DEFAULT_KNN_ENGINE, Set.of("lucene", "faiss"));
    }

    /**
     * Gets the ANN space type {@code SemanticChunkSearcher}'s query-time score-scale conversion
     * should assume. This reads {@link #KNN_SPACE_TYPE_PROPERTY}, the exact same system property
     * that {@code doc.json}'s {@code ${fess.content_chunker.search.knn.space_type}} placeholder
     * resolves from at index-creation time -- so the space type this returns always matches the
     * space type actually baked into the live {@code content_chunk_vector} mapping.
     *
     * <p>{@code l1}/{@code linf} are not in the allowed set: neither the Lucene nor the Faiss HNSW
     * method implementation lists them in its {@code SUPPORTED_SPACES} (verified against {@code
     * LuceneHNSWMethod}/{@code FaissHNSWMethod} in the k-NN plugin source -- both support only
     * {@code {l2, cosinesimil, innerproduct, hamming}}), so either would 400 {@code
     * preparePutMapping} under every engine {@link #getKnnEngine()} can now return. {@code hamming}
     * is nominally supported by both HNSW implementations but is rejected here too: it requires the
     * field's {@code data_type} to be {@code binary} (verified against {@code
     * SpaceType.HAMMING#validateVectorDataType}), and {@code doc.json} never sets {@code data_type}
     * on {@code content_chunk_vector.vector}, which defaults to {@code float} -- so {@code hamming}
     * would also 400. Since {@code {l2, cosinesimil, innerproduct}} is valid under both {@code
     * lucene} and {@code faiss} with the {@code hnsw} method (the only method {@link #getKnnMethod()}
     * now accepts) for a float vector, a single allow-set is sufficient; there is no live
     * configuration this helper accepts where the valid space types actually differ by engine.</p>
     *
     * @return the space type (default {@code cosinesimil})
     */
    public String getKnnSpaceType() {
        return getKnnConfigToken(KNN_SPACE_TYPE_PROPERTY, "cosinesimil", Set.of("cosinesimil", "innerproduct", "l2"));
    }

    /**
     * Reads a token-style knn query-time config value, rejecting anything outside the allowed set.
     * WARNs at most once per distinct invalid {@code key=value} combination, since this is
     * reached from the query path on every ann-mode search request, anonymous ones included, with
     * no caching of its own. A changed bad value is a new combination and is reported again; a
     * value that is fixed and later broken again to the same text is not.
     *
     * @param key the system property key
     * @param defaultValue the fallback value
     * @param allowedValues the accepted values
     * @return the validated value, or the default when unset or invalid
     */
    protected String getKnnConfigToken(final String key, final String defaultValue, final Set<String> allowedValues) {
        final String value = ComponentUtil.getFessConfig().getSystemProperty(key, defaultValue);
        if (value == null || !allowedValues.contains(value)) {
            LogUtil.warnOnce(logger, key + "=" + value, "[ChunkVector] Invalid value for {}: {}; using {}.", key, value, defaultValue);
            return defaultValue;
        }
        return value;
    }

    /**
     * Gets the vector dimension the {@code content_chunk_vector} mapping's knn_vector field is
     * created with. Reads {@link AbstractEmbeddingClient#EMBEDDING_DIMENSION_PROPERTY}, the same
     * system property {@link #getConfiguredEmbeddingDimension()} parses for the live fail-fast
     * consistency check -- but where that method returns {@code 0} on anything unusable (so callers
     * can tell "unset" apart from "checked and matches"), this one always returns a concrete, valid
     * token: the {@code doc.json} placeholder it feeds has no such "skip" state, so an unset, blank,
     * non-numeric, non-positive, or over-{@link #MAX_KNN_DIMENSION} value falls back to the
     * documented default ({@code 768}) instead. A blank, non-numeric, non-positive, or
     * over-the-cap value is WARNed -- mirroring {@link #getKnnConfigToken(String, String, Set)}'s
     * guard for the method/engine/space_type placeholders. This is also what keeps an
     * operator-controlled value (e.g. clearing the property to an empty string rather than deleting
     * it) from ever reaching {@code SearchEngineClient#substitutePlaceholders} unvalidated.
     *
     * <p>An unset value is WARNed only while content chunking is enabled. Most installations never
     * enable it, and for them the default is simply the dimension of a field nothing writes to. With
     * chunking enabled the default is a guess: the dimension is fixed when the index is created, so
     * if the embedding model produces vectors of another size, none of them can be stored and every
     * document ends {@code content_chunk_status=fail}.</p>
     *
     * @return the dimension as a validated positive-integer string (default {@code 768})
     */
    public String getKnnDimension() {
        final String key = AbstractEmbeddingClient.EMBEDDING_DIMENSION_PROPERTY;
        final String defaultValue = "768";
        if (StringUtil.isBlank(ComponentUtil.getFessConfig().getSystemProperty(key, null)) && isContentChunkerEnabled()) {
            // Evaluated for every index definition read at startup, so reported once.
            LogUtil.warnOnce(logger, key + ":unset", """
                    [ChunkVector] {} is not set although {} is true; the {} mapping is created with the default dimension {}. \
                    Set it to the dimension of the embedding model: the dimension is fixed when the index is created, and \
                    vectors of any other dimension cannot be stored.""", key, AbstractEmbeddingClient.CONTENT_CHUNKER_ENABLED_PROPERTY,
                    Constants.CONTENT_CHUNK_VECTOR_FIELD, defaultValue);
            return defaultValue;
        }
        return getKnnConfigPositiveInt(key, defaultValue, MAX_KNN_DIMENSION);
    }

    /**
     * Reads a positive-integer knn config value as a string, suitable for direct JSON splicing,
     * rejecting anything blank, non-numeric, non-positive, or above {@code maxValue} -- an
     * invalid value must never be spliced into the mapping JSON verbatim: an empty {@code
     * "dimension": ""}, a non-numeric value, or a value the k-NN plugin itself rejects (e.g. above
     * its own {@link #MAX_KNN_DIMENSION} cap) would all 400 at {@code preparePutMapping}, which
     * {@code SearchEngineClient#addMapping} only surfaces as a single WARN, silently leaving the
     * index with no proper mapping. WARNs at most once per distinct invalid {@code key=value}
     * combination, matching {@link #getKnnConfigToken(String, String, Set)}.
     *
     * @param key the system property key
     * @param defaultValue the fallback value, itself a valid positive integer string within bounds
     * @param maxValue the inclusive upper bound
     * @return the validated value, or the default when unset, blank, non-numeric, non-positive, or
     *         above {@code maxValue}
     */
    protected String getKnnConfigPositiveInt(final String key, final String defaultValue, final int maxValue) {
        final String value = ComponentUtil.getFessConfig().getSystemProperty(key, defaultValue);
        if (value != null) {
            try {
                final int parsed = Integer.parseInt(value.trim());
                if (parsed > 0 && parsed <= maxValue) {
                    return String.valueOf(parsed);
                }
            } catch (final NumberFormatException ignored) {
                // fall through to the warn+default below
            }
        }
        LogUtil.warnOnce(logger, key + "=" + value, "[ChunkVector] Invalid value for {}: {}; using {}.", key, value, defaultValue);
        return defaultValue;
    }

    /**
     * Checks if content chunking is enabled. Public so callers (e.g.
     * {@code DefaultChatContentFetcher}) can gate on the same
     * flag this helper's own {@link #executeChunkVectorProcessing} reads,
     * rather than duplicating the config lookup with a second, potentially divergent default.
     *
     * @return the value of {@code content_chunker.enabled} (default false)
     */
    public boolean isContentChunkerEnabled() {
        return Boolean.parseBoolean(
                ComponentUtil.getFessConfig().getSystemProperty(AbstractEmbeddingClient.CONTENT_CHUNKER_ENABLED_PROPERTY, "false"));
    }

    /**
     * Gets the raw, unparsed {@code content_chunker.embedding.dimension} config value.
     *
     * @return the configured dimension string, or null if unset
     */
    protected String getEmbeddingDimensionConfig() {
        return ComponentUtil.getFessConfig().getSystemProperty(AbstractEmbeddingClient.EMBEDDING_DIMENSION_PROPERTY, null);
    }

    /**
     * Parses {@code content_chunker.embedding.dimension} as a positive integer, using the same
     * {@code Integer.parseInt} pattern as {@link #checkDimensionConsistency()}. Used by
     * {@link #validateVectorDimensions(List)} (to reject wrong-length vectors before storing).
     *
     * @return the configured dimension if it is a valid positive integer; otherwise {@code 0},
     *         meaning unset, unparsable, or non-positive
     */
    protected int getConfiguredEmbeddingDimension() {
        final String dimensionStr = getEmbeddingDimensionConfig();
        if (StringUtil.isBlank(dimensionStr)) {
            return 0;
        }
        try {
            final int dimension = Integer.parseInt(dimensionStr.trim());
            return dimension > 0 ? dimension : 0;
        } catch (final NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Fail-fast guard, run ONCE per {@link #executeChunkVectorProcessing()} run (not
     * once per document): compares the currently configured embedding dimension against the
     * dimension already baked into the live {@code content_chunk_vector} mapping. Both
     * {@link #getEmbeddingDimensionConfig()} and every {@code EmbeddingClient#getDimension()}
     * read the same live {@code content_chunker.embedding.dimension} config key, so they can
     * never diverge from each other at any single point in time -- the actual failure mode is an
     * operator switching the embedding provider/model (and therefore its native dimension)
     * without recreating the index, so the mapping baked in at index-creation time silently goes
     * stale relative to the now-current config. Without this check every pending document would
     * independently fail against OpenSearch's k-NN dimension-mismatch rejection and end up
     * {@code content_chunk_status=fail}, with the real cause visible only in a per-document WARN
     * log line.
     *
     * <p>Fails open (returns true, proceed) whenever the check cannot meaningfully run --
     * chunking disabled, dimension unset, mapping not created yet, or the mapping readback itself
     * fails -- so this new guard never introduces a regression on top of today's behavior. Fails
     * closed (returns false, caller must skip the run) only on a confirmed, live mismatch.</p>
     *
     * @return true if the job may proceed; false if a confirmed mismatch was detected and the
     *         caller must skip this run entirely without processing any documents
     */
    public boolean checkDimensionConsistency() {
        if (!isContentChunkerEnabled()) {
            return true;
        }
        final String configuredDimensionStr = getEmbeddingDimensionConfig();
        if (StringUtil.isBlank(configuredDimensionStr)) {
            return true;
        }
        final int configuredDimension;
        try {
            configuredDimension = Integer.parseInt(configuredDimensionStr.trim());
        } catch (final NumberFormatException e) {
            logger.warn("[ChunkVector] Invalid integer for {}: {}", AbstractEmbeddingClient.EMBEDDING_DIMENSION_PROPERTY,
                    configuredDimensionStr);
            return true;
        }
        final Integer liveDimension;
        try {
            liveDimension = readLiveMappingDimension();
        } catch (final Exception e) {
            logger.warn("[ChunkVector] Failed to read back the live {} mapping dimension; skipping the fail-fast dimension "
                    + "consistency check for this run.", Constants.CONTENT_CHUNK_VECTOR_FIELD, e);
            return true;
        }
        if (liveDimension == null) {
            // No content_chunk_vector mapping exists yet (e.g. first run before any index has been
            // created) -- nothing to compare the current config against.
            return true;
        }
        if (liveDimension.intValue() != configuredDimension) {
            logger.error("""
                    [ChunkVector] Embedding dimension mismatch: configured {}={} but the live {} mapping was created with \
                    dimension={}. This looks like the embedding provider/model was switched without recreating the index. \
                    Skipping this job run -- recreate the index (or restore the prior dimension) before re-running.""",
                    AbstractEmbeddingClient.EMBEDDING_DIMENSION_PROPERTY, configuredDimension, Constants.CONTENT_CHUNK_VECTOR_FIELD,
                    liveDimension);
            return false;
        }
        return true;
    }

    /**
     * Fail-fast guard, run once per {@link #executeChunkVectorProcessing()} run and only when
     * embedding is active: confirms the live index actually carries the
     * {@code content_chunk_vector} nested knn_vector mapping before any vector is written. The
     * mapping is defined statically in the shipped document mapping ({@code doc.json}), so every
     * index created from it has the field unconditionally -- but an index created by an older Fess
     * version, before the mapping became static, has no such mapping -- and writing vectors into it
     * would make OpenSearch dynamic-map {@code content_chunk_vector} as an ordinary (non-knn) object
     * field: useless for kNN search and unfixable without a reindex. Skipping the run with a clear
     * WARN instead surfaces the real remediation (recreate/reindex the index).
     *
     * <p>Fails open (returns true, proceed) whenever presence cannot be confirmed either way --
     * the mapping readback fails, or no index exists yet behind the update alias (index creation
     * will define the mapping statically, since it ships in {@code doc.json}). Fails closed (returns
     * false, caller must skip the run) only when an index's mapping confirmedly lacks a proper knn
     * {@code content_chunk_vector} field: the field key is absent, or present without an
     * extractable knn dimension (i.e. already dynamic-mapped junk).</p>
     *
     * @return true if the run may write vectors; false if the mapping is confirmedly absent or
     *         malformed and the caller must skip this run entirely
     */
    public boolean checkVectorMappingReady() {
        if (!isContentChunkerEnabled()) {
            return true;
        }
        final Map<String, MappingMetadata> mappings;
        try {
            mappings = readLiveMappings();
        } catch (final Exception e) {
            logger.warn("[ChunkVector] Failed to read back the live document mapping; skipping the {} mapping-presence check for "
                    + "this run.", Constants.CONTENT_CHUNK_VECTOR_FIELD, e);
            return true;
        }
        if (mappings == null || mappings.isEmpty()) {
            // No index exists yet behind the update alias: index creation will define the vector
            // mapping statically (it ships in doc.json), so nothing to guard.
            return true;
        }
        boolean confirmedNotReady = false;
        for (final MappingMetadata metadata : mappings.values()) {
            if (extractDimension(metadata) != null) {
                // A proper nested knn_vector mapping with a dimension is present.
                return true;
            }
            if (resolveMappingFields(metadata) != null) {
                // This index has a real properties map but no extractable knn vector dimension:
                // the field is either absent or present as non-knn junk -- a confirmed miss, not
                // an unknown.
                confirmedNotReady = true;
            }
        }
        if (confirmedNotReady) {
            logger.warn("""
                    [ChunkVector] The live index has no usable {} knn_vector mapping (the index was likely created while \
                    embedding was disabled/chunk-only, or by a version without this feature). Writing vectors now would \
                    dynamic-map them as a non-knn field, so this run is skipped. Recreate or reindex the index with \
                    embedding enabled so the mapping is created, then re-run.""", Constants.CONTENT_CHUNK_VECTOR_FIELD);
            return false;
        }
        return true;
    }

    /**
     * Reads back the live document mappings for the update-index alias from OpenSearch, mirroring
     * {@code SearchEngineClient#addMapping}'s own {@code prepareGetMappings} usage so this reuses
     * the same client/API convention rather than introducing a new one. Overridable seam for tests
     * (constructing a real {@link GetMappingsResponse} requires a live cluster, which unit tests
     * here do not stand up).
     *
     * @return the per-index mapping metadata behind the update alias, possibly empty
     */
    protected Map<String, MappingMetadata> readLiveMappings() {
        final SearchEngineClient searchEngineClient = ComponentUtil.getSearchEngineClient();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final GetMappingsResponse response = searchEngineClient.admin()
                .indices()
                .prepareGetMappings(fessConfig.getIndexDocumentUpdateIndex())
                .execute()
                .actionGet(fessConfig.getIndexIndicesTimeout());
        return response.mappings();
    }

    /**
     * Reads back the {@code dimension} already baked into the live {@code content_chunk_vector}
     * mapping. Overridable seam for tests.
     *
     * @return the live mapping's vector dimension, or null if the {@code content_chunk_vector}
     *         field is not present in any concrete index behind the update alias (e.g. no index
     *         has been created yet)
     */
    protected Integer readLiveMappingDimension() {
        final Map<String, MappingMetadata> mappings = readLiveMappings();
        if (mappings == null) {
            return null;
        }
        for (final MappingMetadata metadata : mappings.values()) {
            final Integer dimension = extractDimension(metadata);
            if (dimension != null) {
                return dimension;
            }
        }
        return null;
    }

    /**
     * Extracts {@code properties.content_chunk_vector.properties.vector.dimension} from one
     * index's mapping metadata.
     *
     * @param metadata one concrete index's mapping metadata
     * @return the vector dimension, or null if the field is absent from this mapping
     */
    protected Integer extractDimension(final MappingMetadata metadata) {
        final Map<?, ?> properties = resolveMappingFields(metadata);
        if (properties == null) {
            return null;
        }
        final Object vectorField = properties.get(Constants.CONTENT_CHUNK_VECTOR_FIELD);
        if (!(vectorField instanceof Map)) {
            return null;
        }
        final Object vectorFieldProperties = ((Map<?, ?>) vectorField).get("properties");
        if (!(vectorFieldProperties instanceof Map)) {
            return null;
        }
        final Object vectorSubField = ((Map<?, ?>) vectorFieldProperties).get(VECTOR_SUBFIELD);
        if (!(vectorSubField instanceof Map)) {
            return null;
        }
        final Object dimensionObj = ((Map<?, ?>) vectorSubField).get("dimension");
        if (dimensionObj instanceof Number) {
            return ((Number) dimensionObj).intValue();
        }
        return null;
    }

    /**
     * Resolves the field-name map ({@code properties} level) of one index's mapping
     * metadata, handling both mapping shapes seen at runtime: the native transport
     * keys metadata by index/type and nests the fields under {@code properties},
     * while fesen-httpclient's {@code GetMappingsResponse} parsing keys metadata by
     * top-level mapping section and hands the section value back directly — its
     * {@code "properties"} entry's source map IS the field map.
     *
     * @param metadata one index's mapping metadata
     * @return the field-name map, or null when no field map is present
     */
    public Map<?, ?> resolveMappingFields(final MappingMetadata metadata) {
        if (metadata == null) {
            return null;
        }
        final Map<String, Object> sourceMap = metadata.getSourceAsMap();
        if (sourceMap == null) {
            return null;
        }
        final Object properties = sourceMap.get("properties");
        if (properties instanceof Map) {
            return (Map<?, ?>) properties;
        }
        if ("properties".equals(metadata.type())) {
            return sourceMap;
        }
        return null;
    }

    /**
     * Processes one document: splits its content into chunks, embeds them,
     * and writes the result back with a CAS (compare-and-swap) guard against
     * a concurrent recrawl. A document a prior chunk-only run left
     * {@code content_chunk_status="chunked"} already stores its chunks as the
     * content array, so its stored elements are embedded directly via the same
     * upgrade path {@link #processBatch(List, boolean)} uses
     * ({@link #extractExistingChunks}) -- never re-chunked and never joined.
     *
     * <p>A write that loses the CAS race is not given up on at once: see
     * {@link #storeWithConflictRetry}.</p>
     *
     * @param id the OpenSearch document {@code _id}
     * @return true if the document was successfully processed, or a
     *         terminal failure was durably recorded (marked failed); false
     *         if the document was not found, had
     *         blank/unchunkable content, the document could not be fetched,
     *         or a CAS write kept losing races to a concurrent writer or the
     *         document's content changed under it (or, on
     *         persistent write failure, could not even record the failure)
     */
    public boolean processDocument(final String id) {
        final FessConfig fessConfig = getFessConfigForContentField();
        final SearchEngineClient searchEngineClient = ComponentUtil.getSearchEngineClient();
        final Map<String, Object> doc;
        try {
            doc = fetchDocument(searchEngineClient, fessConfig, id);
        } catch (final Exception e) {
            // A transient read failure (e.g. SearchEngineClient#getDocument's underlying
            // search() throwing InvalidQueryException on a cluster/timeout issue) is a
            // different exception shape than the CAS-write failures guarded below, but
            // processDocument() must never throw for a single document either way -- there
            // is no document map here to route into handleFailure(), so simply skip this
            // document for this run; the next scheduled run will retry the fetch.
            logger.warn("[ChunkVector] Failed to fetch document, skipping for this run. id={}", id, e);
            return false;
        }
        if (doc == null) {
            if (logger.isInfoEnabled()) {
                logger.info("[ChunkVector] Document not found, skipping. id={}", id);
            }
            return false;
        }
        try {
            // Content extraction lives inside this try (rather than before it) so that even
            // a pathological Object#toString() on a document field value cannot escape
            // processDocument() uncaught -- every per-document, data-dependent operation is
            // guarded uniformly.
            // Upgrade-path parity with processBatch(List, boolean): a status="chunked" document's
            // stored content-array elements ARE its chunks -- embed them directly rather than
            // re-chunking the stringifyContent() join (chunk boundaries could shift mid-word).
            final List<String> existingChunks = extractExistingChunks(fessConfig, doc);
            final List<String> chunks;
            if (existingChunks != null) {
                chunks = existingChunks;
            } else {
                final List<String> freshChunks = extractChunks(fessConfig, doc, id);
                if (freshChunks == null) {
                    return markSkipped(searchEngineClient, fessConfig, doc, id);
                }
                chunks = freshChunks;
            }
            final List<float[]> vectors = embedChunks(chunks);
            if (vectors.size() != chunks.size()) {
                throw new EmbeddingException("Embedding count mismatch: chunks=" + chunks.size() + ", vectors=" + vectors.size());
            }
            validateVectorDimensions(vectors);
            final List<Map<String, Object>> vectorList = new ArrayList<>(vectors.size());
            for (final float[] vector : vectors) {
                final Map<String, Object> vectorMap = new HashMap<>();
                vectorMap.put(VECTOR_SUBFIELD, vector);
                vectorList.add(vectorMap);
            }
            // The fields are applied to a COPY of `doc`, never to the shared `doc` map read
            // above (storeWithConflictRetry copies it) -- if the store below throws (a genuine,
            // non-conflict SearchEngineClientException; see storeSafely's Javadoc), the outer
            // catch falls into handleFailure(doc, ...), which must operate on a document whose
            // content is still exactly as originally fetched. If these success-path fields were
            // applied to `doc` itself, a document whose content_chunk_status never reached
            // "done" could still end up with its `content` permanently overwritten by the chunk
            // array (plus a premature content_chunk_vector) once handleFailure's own write
            // succeeds.
            final Map<String, Object> changes = new HashMap<>();
            // Stored as the native List<String> (not joined into one string): LengthChunker's
            // fixed-character-count splitting has no word-boundary awareness, so a separator
            // joined between chunks would frequently land mid-word. OpenSearch/Elasticsearch
            // text-type fields natively accept a JSON array value for the same field.
            // content_length is deliberately NOT recomputed here: it holds the crawled resource's
            // BYTE size (AbstractFessFileTransformer / FessXpathTransformer write
            // responseData.getContentLength()) and is rendered as a file size by fe:formatFileSize,
            // not the extracted text's character count. Chunking does not change the fetched
            // resource's size, so summing chunk lengths here would corrupt a user-visible value and
            // re-order every sort:content_length query.
            changes.put(fessConfig.getIndexFieldContent(), chunks);
            changes.put(Constants.CONTENT_CHUNK_VECTOR_FIELD, vectorList);
            changes.put(Constants.CONTENT_CHUNK_STATUS_FIELD, Constants.DONE);
            return storeWithConflictRetry(searchEngineClient, fessConfig, doc, changes, id);
        } catch (final Exception e) {
            logger.warn("[ChunkVector] Failed to process document. id={}", id, e);
            // handleFailure() performs its own CAS write via storeSafely(); if that write
            // hits a genuine (non-version-conflict) OpenSearch error it is rethrown (see
            // storeSafely()'s Javadoc), so this must be guarded too -- processDocument()
            // must never throw for a single document's processing failure: this class's
            // processing run (executed by the ChunkVectorIndexer child process) and every
            // other caller rely on each document resolving to a plain boolean.
            try {
                return handleFailure(searchEngineClient, fessConfig, doc, id, e);
            } catch (final Exception inner) {
                logger.warn("[ChunkVector] Failed to record failure state for document; giving up for this run. id={}", id, inner);
                return false;
            }
        }
    }

    /**
     * Extracts and stringifies a document's content field and splits it into chunks. Shared by
     * {@link #processDocument(String)} and {@link #processBatch(List)}. In practice OpenSearch
     * source-map values are always JSON-deserialized String/Number/Boolean/List/Map, whose
     * {@code toString()} is total, so a pathological value cannot throw here in a way that isn't
     * already guarded by each caller's own try/catch. A List value (this document was already
     * chunked into a content array by a prior run) is reconstructed via {@link #stringifyContent}
     * rather than {@code Object#toString()}, which would otherwise produce Java's
     * bracket-comma-space collection format instead of usable re-chunking input.
     *
     * @param fessConfig the fess config
     * @param doc the fetched document map
     * @param id the document ID (log context only)
     * @return the list of chunks, or null if the content is blank, the chunker produced no chunks, or the
     *         chunk count exceeds {@link #getMaxChunksPerDocument()} -- in every null case the caller marks
     *         the document terminally skipped via {@link #markSkipped}
     */
    private List<String> extractChunks(final FessConfig fessConfig, final Map<String, Object> doc, final String id) {
        final Object contentObj = doc.get(fessConfig.getIndexFieldContent());
        final String content = stringifyContent(contentObj);
        if (StringUtil.isBlank(content)) {
            if (logger.isInfoEnabled()) {
                logger.info("[ChunkVector] Blank content, skipping. id={}", id);
            }
            return null;
        }
        final int maxChunks = getMaxChunksPerDocument();
        // Bound chunk PRODUCTION at maxChunks + 1, not just the post-hoc size check below: one more
        // chunk than the cap is all that is needed to detect an over-cap document, and an over-cap
        // document is going to be marked "skipped" with its content untouched anyway. Splitting it
        // fully first would materialize a chunk list that is never used -- and BatchEntry retains
        // each document's chunk list (plus its full _source, plus its vectors) for the whole batch,
        // so with the shipped defaults (bulk_size=20 x concurrency=2) that waste is multiplied 40x
        // inside the chunk-indexer child JVM's small heap.
        final List<String> chunks = splitContent(content, maxChunks + 1);
        if (chunks.isEmpty()) {
            if (logger.isInfoEnabled()) {
                logger.info("[ChunkVector] Chunker produced no chunks, skipping. id={}", id);
            }
            return null;
        }
        if (chunks.size() > maxChunks) {
            // The exact chunk count is deliberately NOT reported: production stopped at the cap + 1,
            // so it is unknown (and computing it would defeat the bound).
            logger.warn(
                    "[ChunkVector] Document produced more than the {}={} chunk cap; marking it skipped and leaving "
                            + "its content intact for keyword search. Raise {} and recrawl to include it in semantic chunking. id={}",
                    MAX_CHUNKS_PER_DOCUMENT_PROPERTY, maxChunks, MAX_CHUNKS_PER_DOCUMENT_PROPERTY, id);
            return null;
        }
        return chunks;
    }

    /**
     * Processes a batch of documents, embedding all of their chunks in a single
     * {@link #embedChunks(List)} call spanning every document in the batch, rather than one
     * embedding call per document. Each document's fetch is still performed individually (only
     * the embed step is batched), and each document's CAS write via {@link #storeSafely} remains
     * fully independent -- a version conflict or write failure for one document never affects the
     * others in the batch. A document whose write loses the CAS race is re-read and written again
     * without being embedded again ({@link #storeWithConflictRetry}).
     *
     * <p>Documents that are not found, have blank content, or produce zero chunks are skipped
     * (recorded {@code false}) exactly as {@link #processDocument(String)} does for a single
     * document, without needing an embedding call. If every document in the batch is skipped this
     * way, {@link #embedChunks(List)} is never called at all.</p>
     *
     * <p>If the single {@link #embedChunks(List)} call spanning the whole batch throws, the batch is
     * not failed as a unit: each document is retried with its own {@link #embedChunks(List)} call
     * ({@link #embedAndStoreIndividually}), so a provider limit tripped by one oversized (or one
     * malformed) document does not drag its healthy siblings to {@code fail}. Only a document that
     * still fails on its individual retry is marked failed via {@link #handleFailure}, mirroring
     * {@link #processDocument(String)}'s own catch block per document.</p>
     *
     * <p>The request text list sent to {@link #embedChunks(List)} is derived directly from a single
     * ordered {@link ChunkRef} list built while chunking (one entry per chunk, in send order,
     * tagging which document and which chunk-index-within-that-document it belongs to), rather than
     * being accumulated in parallel with independently-computed per-document offset bookkeeping.
     * After the embedding call returns, that same {@link ChunkRef} list is walked once, positionally
     * paired against the returned vectors, and each vector is written directly into its owning
     * document's own pre-sized vector slot -- so request-order and response-order are associated in
     * exactly one place, and a document's reassembled vectors cannot silently drift out of sync with
     * its own chunk list the way independently-computed {@code {start,end}} integer ranges could.
     * This closes a purely internal bookkeeping risk; it does not (and cannot) verify that the
     * embedding provider's HTTP response itself preserves request order -- see {@link #embedChunks}.</p>
     *
     * @param ids the OpenSearch document {@code _id}s to process as one batch
     * @return a map from each input ID to whether it was successfully processed (or a terminal
     *         failure durably recorded), using the same boolean semantics as
     *         {@link #processDocument(String)}'s return value
     */
    public Map<String, Boolean> processBatch(final List<String> ids) {
        return processBatch(ids, true);
    }

    /**
     * Processes a batch of documents in the given run mode. With {@code embeddingActive} this is
     * the full chunk+embed pipeline described on {@link #processBatch(List)}, plus the upgrade
     * path: a document a prior chunk-only run left {@code content_chunk_status="chunked"} already
     * stores its chunks as the content array, so those array elements are embedded DIRECTLY --
     * never re-chunked, never joined ({@link #extractExistingChunks}). Without
     * {@code embeddingActive} (chunk-only mode: embedding configured off), each document's content
     * is chunked and written back as an array with {@code content_chunk_status="chunked"} and NO
     * vector field, and no embedding call is ever made; a per-document failure is marked
     * {@code "fail"} immediately (the mid-run provider-outage / retryable-failure leniency in
     * {@link #handleFailure(SearchEngineClient, FessConfig, Map, String, boolean, Throwable)} cannot
     * apply -- there is no provider involved whose transient failure could explain it).
     *
     * @param ids the OpenSearch document {@code _id}s to process as one batch
     * @param embeddingActive whether embedding is active for this run; false selects chunk-only mode
     * @return a map from each input ID to whether it was successfully processed (or a terminal
     *         failure durably recorded), using the same boolean semantics as
     *         {@link #processDocument(String)}'s return value
     */
    public Map<String, Boolean> processBatch(final List<String> ids, final boolean embeddingActive) {
        final FessConfig fessConfig = getFessConfigForContentField();
        final SearchEngineClient searchEngineClient = ComponentUtil.getSearchEngineClient();
        final Map<String, Boolean> results = new HashMap<>();
        final List<BatchEntry> entries = new ArrayList<>();
        final List<ChunkRef> chunkRefs = new ArrayList<>();

        for (final String id : ids) {
            final Map<String, Object> doc;
            try {
                doc = fetchDocument(searchEngineClient, fessConfig, id);
            } catch (final Exception e) {
                logger.warn("[ChunkVector] Failed to fetch document, skipping for this run. id={}", id, e);
                results.put(id, false);
                continue;
            }
            if (doc == null) {
                if (logger.isInfoEnabled()) {
                    logger.info("[ChunkVector] Document not found, skipping. id={}", id);
                }
                results.put(id, false);
                continue;
            }
            final List<String> chunks;
            try {
                // Upgrade path (embedding runs only): a document a prior chunk-only run left
                // status="chunked" already stores its chunks as the content array -- embed those
                // elements directly, never re-chunk (chunk boundaries could shift) and never join.
                final List<String> existingChunks = embeddingActive ? extractExistingChunks(fessConfig, doc) : null;
                if (existingChunks != null) {
                    chunks = existingChunks;
                } else {
                    final List<String> freshChunks = extractChunks(fessConfig, doc, id);
                    if (freshChunks == null) {
                        results.put(id, markSkipped(searchEngineClient, fessConfig, doc, id));
                        continue;
                    }
                    chunks = freshChunks;
                }
            } catch (final Exception e) {
                logger.warn("[ChunkVector] Failed to process document. id={}", id, e);
                try {
                    results.put(id, handleFailure(searchEngineClient, fessConfig, doc, id, embeddingActive, e));
                } catch (final Exception inner) {
                    logger.warn("[ChunkVector] Failed to record failure state for document; giving up for this run. id={}", id, inner);
                    results.put(id, false);
                }
                continue;
            }
            final BatchEntry entry = new BatchEntry(id, doc, chunks);
            entries.add(entry);
            for (int chunkIndex = 0; chunkIndex < chunks.size(); chunkIndex++) {
                chunkRefs.add(new ChunkRef(entry, chunkIndex, chunks.get(chunkIndex)));
            }
        }

        if (entries.isEmpty()) {
            return results;
        }

        if (!embeddingActive) {
            // Chunk-only mode: write each document's chunk array with status="chunked" -- no
            // vector field, no embedding call. A later embedding-enabled run picks these documents
            // up via the pending query's status="chunked" clause and embeds the stored array.
            for (final BatchEntry entry : entries) {
                results.put(entry.id, storeChunkOnlyDocument(searchEngineClient, fessConfig, entry));
            }
            return results;
        }

        final List<String> allChunks = new ArrayList<>(chunkRefs.size());
        for (final ChunkRef ref : chunkRefs) {
            allChunks.add(ref.chunkText);
        }

        final List<float[]> vectors;
        try {
            vectors = embedChunks(allChunks);
            if (vectors.size() != allChunks.size()) {
                throw new EmbeddingException("Embedding count mismatch: chunks=" + allChunks.size() + ", vectors=" + vectors.size());
            }
        } catch (final Exception e) {
            // The single batched embed call spanning every document in this batch failed. A provider's
            // request-size / token / timeout limit can make one oversized (or one malformed) document
            // fail the whole combined call, so do NOT drag every document in the batch into a shared
            // failure. Fall back to embedding each document on its own: healthy documents still
            // succeed, and only a genuinely failing document is marked failed.
            // Each fallback store goes through the same CAS-aware storeSafely() path, so a real
            // version conflict on an individual retry is handled coherently rather than bypassed.
            logger.warn("[ChunkVector] Batch embedding of {} document(s) failed; retrying each document individually.", entries.size(), e);
            for (final BatchEntry entry : entries) {
                results.put(entry.id, embedAndStoreIndividually(searchEngineClient, fessConfig, entry));
            }
            return results;
        }

        // The single point where request-order (chunkRefs, built directly from each document's own
        // chunk list, in the exact order sent to embedChunks) and response-order (vectors, returned
        // by that one combined call) are paired: each chunk's own recorded chunkIndex places its
        // vector directly into that document's pre-sized slot, rather than a document's whole vector
        // range being sliced out via separately-computed {start,end} offsets.
        for (int i = 0; i < chunkRefs.size(); i++) {
            final ChunkRef ref = chunkRefs.get(i);
            ref.entry.vectors.set(ref.chunkIndex, vectors.get(i));
        }

        for (final BatchEntry entry : entries) {
            try {
                if (!hasAllVectorsAssigned(entry)) {
                    throw new EmbeddingException("Per-document embedding count mismatch after batch reassembly: id=" + entry.id
                            + ", chunks=" + entry.chunks.size());
                }
                results.put(entry.id, storeChunkedDocument(searchEngineClient, fessConfig, entry, entry.vectors));
            } catch (final Exception e) {
                logger.warn("[ChunkVector] Failed to store document after batch embedding. id={}", entry.id, e);
                results.put(entry.id, recordFailure(searchEngineClient, fessConfig, entry, true, e));
            }
        }
        return results;
    }

    /**
     * Extracts the already-stored chunk array from a document a prior chunk-only run left
     * {@code content_chunk_status="chunked"}: for such a document the stored content array
     * elements ARE the chunks, so an embedding-enabled run must embed them directly rather than
     * re-chunking (chunk boundaries could shift) or joining them back into one string.
     *
     * <p><b>Chunk boundaries are frozen once a document reaches a terminal status.</b> Nothing
     * records which {@code content_chunker.length.chunk_size}/{@code overlap} produced the stored
     * array, and this method returns it verbatim, so a later chunk-size change applies only to
     * documents that are not yet {@code "chunked"}/{@code "done"}/{@code "skipped"}. Re-chunking an
     * existing corpus requires a recrawl: re-indexing replaces {@code _source} wholesale, which
     * restores a plain-string {@code content} and clears {@code content_chunk_status}, so the new
     * boundaries do take effect for every re-crawled document.</p>
     *
     * @param fessConfig the fess config
     * @param doc the fetched document map
     * @return the stored chunk list, or null if this document is not an upgradable chunked
     *         document (status not {@code "chunked"}, or -- defensively -- its content is not a
     *         non-empty array, in which case the caller falls back to normal re-chunking)
     */
    private List<String> extractExistingChunks(final FessConfig fessConfig, final Map<String, Object> doc) {
        if (!Constants.CHUNKED.equals(doc.get(Constants.CONTENT_CHUNK_STATUS_FIELD))) {
            return null;
        }
        final Object contentObj = doc.get(fessConfig.getIndexFieldContent());
        if (!(contentObj instanceof final List<?> contentList) || ((List<?>) contentObj).isEmpty()) {
            return null;
        }
        final List<String> chunks = new ArrayList<>(contentList.size());
        for (final Object element : contentList) {
            chunks.add(String.valueOf(element));
        }
        return chunks;
    }

    /**
     * CAS-writes one document back in chunk-only mode: content replaced by its chunk array,
     * {@code content_chunk_status="chunked"}, and deliberately NO {@code content_chunk_vector}
     * key -- no vector mapping may exist in this mode, and writing one would dynamic-map it as
     * non-knn junk. Mirrors {@link #storeChunkedDocument}'s copy-then-mutate discipline so a store
     * failure's {@link #handleFailure} write still operates on the originally-fetched content. A
     * non-conflict store failure is marked {@code "fail"} immediately (embedding inactive: the
     * provider-outage leniency cannot apply); even that failure write is guarded so this always
     * resolves to a plain boolean.
     *
     * @param searchEngineClient the search engine client
     * @param fessConfig the fess config
     * @param entry the batch entry (originally-fetched doc + its own chunk list)
     * @return true if the chunk-only write succeeded (or a terminal failure was durably
     *         recorded); false if it kept losing CAS races (see {@link #storeWithConflictRetry})
     *         or even the failure write failed
     */
    private boolean storeChunkOnlyDocument(final SearchEngineClient searchEngineClient, final FessConfig fessConfig,
            final BatchEntry entry) {
        try {
            final Map<String, Object> changes = new HashMap<>();
            // content_length is deliberately NOT recomputed here: it holds the crawled resource's
            // BYTE size (AbstractFessFileTransformer / FessXpathTransformer write
            // responseData.getContentLength()) and is rendered as a file size by fe:formatFileSize,
            // not the extracted text's character count. Chunking does not change the fetched
            // resource's size, so summing chunk lengths here would corrupt a user-visible value and
            // re-order every sort:content_length query.
            changes.put(fessConfig.getIndexFieldContent(), entry.chunks);
            changes.put(Constants.CONTENT_CHUNK_STATUS_FIELD, Constants.CHUNKED);
            return storeWithConflictRetry(searchEngineClient, fessConfig, entry.doc, changes, entry.id);
        } catch (final Exception e) {
            logger.warn("[ChunkVector] Failed to store chunk-only document. id={}", entry.id, e);
            return recordFailure(searchEngineClient, fessConfig, entry, false, e);
        }
    }

    /**
     * Checks whether every chunk-slot in this document's {@link BatchEntry#vectors} was actually
     * assigned a vector by the pairing loop in {@link #processBatch}. Since {@link BatchEntry#vectors}
     * is pre-sized to exactly {@code entry.chunks.size()} at construction and never resized, this is a
     * stronger check than merely comparing sizes (which would always trivially pass): it catches a
     * chunk-index that was never paired with a response vector, which a mere count comparison would
     * miss if, hypothetically, some other slot were paired twice.
     *
     * @param entry the batch entry to check
     * @return true if every slot in {@code entry.vectors} is non-null
     */
    private boolean hasAllVectorsAssigned(final BatchEntry entry) {
        for (final float[] vector : entry.vectors) {
            if (vector == null) {
                return false;
            }
        }
        return true;
    }

    /**
     * Embeds a single document's own chunks and stores the result. Used by {@link #processBatch}'s
     * fallback when the batched embed call for the whole batch failed. Mirrors
     * {@link #processDocument(String)}'s per-document embed+store+failure handling: this document's
     * own embed failure, embedding-count mismatch, or (post-{@link #storeSafely}) non-conflict store
     * failure is routed through {@link #recordFailure} individually, so one document's persistent
     * failure never affects its siblings.
     *
     * @param searchEngineClient the search engine client
     * @param fessConfig the fess config
     * @param entry the batch entry (originally-fetched doc + its own chunk list)
     * @return true if the document was stored (or a terminal failure durably recorded); false otherwise
     */
    private boolean embedAndStoreIndividually(final SearchEngineClient searchEngineClient, final FessConfig fessConfig,
            final BatchEntry entry) {
        try {
            final List<float[]> vectors = embedChunks(entry.chunks);
            if (vectors.size() != entry.chunks.size()) {
                throw new EmbeddingException("Embedding count mismatch: chunks=" + entry.chunks.size() + ", vectors=" + vectors.size());
            }
            return storeChunkedDocument(searchEngineClient, fessConfig, entry, vectors);
        } catch (final Exception e) {
            logger.warn("[ChunkVector] Failed to embed/store document individually after batch embedding failed. id={}", entry.id, e);
            return recordFailure(searchEngineClient, fessConfig, entry, true, e);
        }
    }

    /**
     * Builds this document's vector list and CAS-writes it back as a successfully-chunked document.
     * Shared by {@link #processBatch}'s batched-success loop (vectors reassembled via {@link ChunkRef})
     * and its per-document fallback (vectors from a single-document embed call). Any non-conflict
     * store failure is propagated so the caller can route it through {@link #recordFailure}.
     *
     * @param searchEngineClient the search engine client
     * @param fessConfig the fess config
     * @param entry the batch entry (originally-fetched doc + its own chunk list)
     * @param vectors this document's embedding vectors, in chunk order
     * @return true if the CAS write succeeded; false if it kept losing CAS races (see
     *         {@link #storeWithConflictRetry})
     */
    private boolean storeChunkedDocument(final SearchEngineClient searchEngineClient, final FessConfig fessConfig, final BatchEntry entry,
            final List<float[]> vectors) {
        validateVectorDimensions(vectors);
        final List<Map<String, Object>> vectorList = new ArrayList<>(vectors.size());
        for (final float[] vector : vectors) {
            final Map<String, Object> vectorMap = new HashMap<>();
            vectorMap.put(VECTOR_SUBFIELD, vector);
            vectorList.add(vectorMap);
        }
        // The fields are applied to a COPY, never to the shared entry.doc map (storeWithConflictRetry
        // copies it) -- see processDocument()'s identical rationale for why the failure path must
        // operate on the original fetch.
        final Map<String, Object> changes = new HashMap<>();
        // content_length is deliberately NOT recomputed here: it holds the crawled resource's
        // BYTE size (AbstractFessFileTransformer / FessXpathTransformer write
        // responseData.getContentLength()) and is rendered as a file size by fe:formatFileSize,
        // not the extracted text's character count. Chunking does not change the fetched
        // resource's size, so summing chunk lengths here would corrupt a user-visible value and
        // re-order every sort:content_length query.
        changes.put(fessConfig.getIndexFieldContent(), entry.chunks);
        changes.put(Constants.CONTENT_CHUNK_VECTOR_FIELD, vectorList);
        changes.put(Constants.CONTENT_CHUNK_STATUS_FIELD, Constants.DONE);
        return storeWithConflictRetry(searchEngineClient, fessConfig, entry.doc, changes, entry.id);
    }

    /**
     * Records a per-document processing failure via
     * {@link #handleFailure(SearchEngineClient, FessConfig, Map, String, boolean, Throwable)} (its own
     * CAS write), never letting handleFailure's own write failure escape --
     * {@link #processBatch(List, boolean)} must resolve every document to a plain boolean.
     *
     * @param searchEngineClient the search engine client
     * @param fessConfig the fess config
     * @param entry the batch entry whose failure is being recorded
     * @param embeddingActive whether embedding is active for this run (gates the mid-run
     *            provider-outage leniency in handleFailure)
     * @param cause the exception that caused the failure (gates the retryable-failure leniency)
     * @return the result of handleFailure, or false if even that write failed
     */
    private boolean recordFailure(final SearchEngineClient searchEngineClient, final FessConfig fessConfig, final BatchEntry entry,
            final boolean embeddingActive, final Throwable cause) {
        try {
            return handleFailure(searchEngineClient, fessConfig, entry.doc, entry.id, embeddingActive, cause);
        } catch (final Exception inner) {
            logger.warn("[ChunkVector] Failed to record failure state for document; giving up for this run. id={}", entry.id, inner);
            return false;
        }
    }

    /**
     * One document's originally-fetched document map, its own chunk list, and the vectors
     * reassembled for it from a batch's single combined {@link #embedChunks(List)} call. {@code
     * vectors} is pre-sized to {@code chunks.size()} at construction (every slot initially {@code
     * null}) and filled in by {@link #processBatch}'s single pairing loop via {@link ChunkRef#chunkIndex}
     * -- this document's slice of the batch is never computed via separate {@code {start,end}} integer
     * offset arithmetic. Used only by {@link #processBatch}.
     */
    private static final class BatchEntry {
        final String id;
        final Map<String, Object> doc;
        final List<String> chunks;
        final List<float[]> vectors;

        BatchEntry(final String id, final Map<String, Object> doc, final List<String> chunks) {
            this.id = id;
            this.doc = doc;
            this.chunks = chunks;
            this.vectors = new ArrayList<>(chunks.size());
            for (int i = 0; i < chunks.size(); i++) {
                this.vectors.add(null);
            }
        }
    }

    /**
     * One chunk within a {@link #processBatch} call's single combined embedding request: which
     * {@link BatchEntry} (document) it belongs to, its index within that document's own chunk list,
     * and its text. One {@link ChunkRef} is created per chunk, in the exact order its text is sent to
     * {@link #embedChunks(List)}; after that call returns, this same list is walked once, positionally
     * paired against the returned vectors, to place each vector directly into its owning document's
     * {@link BatchEntry#vectors} slot -- the single place where request-order and response-order are
     * associated for the whole batch.
     */
    private static final class ChunkRef {
        final BatchEntry entry;
        final int chunkIndex;
        final String chunkText;

        ChunkRef(final BatchEntry entry, final int chunkIndex, final String chunkText) {
            this.entry = entry;
            this.chunkIndex = chunkIndex;
            this.chunkText = chunkText;
        }
    }

    /**
     * Fetches the current document by ID, populating {@code _seq_no}/{@code _primary_term}.
     *
     * @param searchEngineClient the search engine client
     * @param fessConfig the fess config
     * @param id the document ID
     * @return the document map, or null if not found
     */
    protected Map<String, Object> fetchDocument(final SearchEngineClient searchEngineClient, final FessConfig fessConfig, final String id) {
        return searchEngineClient.getDocument(fessConfig.getIndexDocumentUpdateIndex(), builder -> {
            builder.setQuery(QueryBuilders.idsQuery().addIds(id));
            // Request the real _seq_no/_primary_term. Without this the search returns the
            // "unassigned" sentinels (SequenceNumbers.UNASSIGNED_SEQ_NO=-2, UNASSIGNED_PRIMARY_TERM=0),
            // which SearchEngineClient#store() forwards to setIfSeqNo/setIfPrimaryTerm as a no-op CAS
            // (an unconditional overwrite) -- silently disabling the compare-and-swap that guards
            // against a concurrent recrawl overwriting this document between fetch and store.
            builder.seqNoAndPrimaryTerm(true);
            return true;
        }).orElse(null);
    }

    /**
     * Marks a document terminally failed ({@code content_chunk_status="fail"})
     * after a processing failure, writing via the same CAS path as the success
     * path -- unless the embedding provider is unreachable right now, in which
     * case the document is left pending (no write at all) so a transient
     * outage never stamps the corpus failed.
     *
     * @param searchEngineClient the search engine client
     * @param fessConfig the fess config
     * @param doc the document map read before the failure occurred
     * @param id the document ID
     * @param cause the exception that caused the failure (may be null when unknown)
     * @return the result of {@link #storeSafely}
     */
    protected boolean handleFailure(final SearchEngineClient searchEngineClient, final FessConfig fessConfig, final Map<String, Object> doc,
            final String id, final Throwable cause) {
        return handleFailure(searchEngineClient, fessConfig, doc, id, true, cause);
    }

    /**
     * Mode-aware variant of {@link #handleFailure(SearchEngineClient, FessConfig, Map, String, Throwable)}:
     * the mid-run provider-outage leniency (leave the document pending, no write) only applies
     * when embedding is active -- in chunk-only mode no embedding provider is involved, so a
     * transient provider outage can never explain a failure and every failure is a genuine
     * per-document one, marked {@code content_chunk_status="fail"} immediately.
     *
     * <p>The leniency is gated on TWO independent signals, either of which is sufficient:</p>
     * <ul>
     * <li>{@link #isEmbeddingClientAvailable()} is false -- the provider died mid-run, after
     * {@link #executeChunkVectorProcessing()}'s pre-flight gate had already passed.</li>
     * <li>the failure is rooted in a retryable transport/HTTP condition
     * ({@link #isRetryableEmbeddingFailure(Throwable)}) even though availability still reports the
     * provider up. This second signal is load-bearing, not belt-and-braces: the availability probe
     * and the embedding call hit DIFFERENT endpoints. OpenSearch ML Commons answers
     * {@code GET /_plugins/_ml/models/{id}} with {@code model_state=DEPLOYED} while {@code _predict}
     * returns 500 under a tripped memory circuit breaker, so a sustained 5xx storm exhausts the
     * client's small retry budget on every document with {@code available() == true}. Gating on
     * availability alone would stamp the entire corpus {@code content_chunk_status="fail"} in one
     * run -- a status the pending query then excludes on every subsequent run. The cached
     * availability can also lag a whole check interval behind the provider, and the model document
     * keeps saying {@code DEPLOYED} for seconds after a restart while {@code _predict} still answers
     * 400, which is why the client classifies those rejections itself
     * ({@link RetryableEmbeddingException}).</li>
     * </ul>
     *
     * <p>A genuine per-document defect (a non-retryable HTTP 400, a count/dimension mismatch, an
     * unparsable response) matches neither signal and is still marked failed immediately, so this
     * never degenerates into retrying a poison document forever. When such a document IS marked
     * failed by mistake, {@link #JOB_RETRY_FAILED_PROPERTY} is the operator's way back.</p>
     *
     * @param searchEngineClient the search engine client
     * @param fessConfig the fess config
     * @param doc the document map read before the failure occurred
     * @param id the document ID
     * @param embeddingActive whether embedding is active for this run
     * @param cause the exception that caused the failure; null means "unknown", which is treated as
     *            a genuine per-document failure (the conservative direction: it preserves the
     *            terminal-status behaviour rather than looping)
     * @return the result of {@link #storeSafely}
     */
    protected boolean handleFailure(final SearchEngineClient searchEngineClient, final FessConfig fessConfig, final Map<String, Object> doc,
            final String id, final boolean embeddingActive, final Throwable cause) {
        if (embeddingActive) {
            if (!isEmbeddingClientAvailable()) {
                // The embedding provider is unreachable RIGHT NOW -- it died mid-run, after
                // executeChunkVectorProcessing()'s pre-flight availability gate had already passed.
                // Every pending document's embed call is now failing purely because of this transient
                // outage, not because the document itself is unprocessable. Marking these outage
                // failures would durably stamp the whole corpus content_chunk_status=fail (which
                // the pending query then excludes unless content_chunker.job.retry_failed is set).
                // Leave the document pending instead -- no status write, no CAS write at all -- so it
                // is retried unchanged once the provider recovers; the next run's pre-flight gate
                // then skips the run entirely while the outage persists. Re-probing the same cached
                // availability the pre-flight gate reads keeps the two gates consistent; the periodic
                // refresher bounds how long the cache can lag a real outage.
                if (logger.isInfoEnabled()) {
                    logger.info(
                            "[ChunkVector] Embedding provider is unavailable; leaving document pending without marking it failed. id={}",
                            id);
                }
                return false;
            }
            if (isRetryableEmbeddingFailure(cause)) {
                // The provider still reports itself available (its liveness endpoint is not the
                // endpoint that is failing), but this document failed on a retryable transport/HTTP
                // condition that the client already retried to exhaustion. That is an environment
                // failure, not a document defect: leave it pending.
                if (logger.isInfoEnabled()) {
                    logger.info("[ChunkVector] Retryable provider failure; leaving document pending without marking it failed. id={}", id,
                            cause);
                }
                return false;
            }
        }
        doc.put(Constants.CONTENT_CHUNK_STATUS_FIELD, Constants.FAIL);
        final boolean stored = storeSafely(searchEngineClient, fessConfig, doc, id);
        if (stored) {
            failedMarked.incrementAndGet();
        }
        return stored;
    }

    /**
     * Tests whether the given throwable (or any of its causes) is a retryable transport/HTTP
     * condition -- i.e. an environment failure that says nothing about the document -- as opposed to
     * a per-document defect.
     *
     * <p>Deliberately a POSITIVE test over a small set of shapes rather than "any
     * {@link java.io.IOException}": {@code OpenSearchEmbeddingClient} also wraps an unparsable
     * predict response in an {@code IOException}/{@code EmbeddingException}, and that IS a genuine
     * defect which must reach the terminal {@code "fail"} status instead of being retried forever.
     * Anything not recognised here falls through to the failure write, so an unrecognised shape
     * keeps the pre-existing behaviour.</p>
     *
     * <p>The embedding client states the verdict itself with a {@link RetryableEmbeddingException}: it
     * knows which failures it retried to exhaustion (a connection that is refused, closed without a
     * response or timed out) and which rejections came from a provider that is not serving, which
     * nothing in the cause chain of a plain {@link EmbeddingException} can tell the job. The shapes
     * below remain for clients that do not use it.</p>
     *
     * <p>The retryable-HTTP case is matched by class name, mirroring {@link #isVersionConflict}:
     * the client's {@code RetryableHttpException} is package-private to
     * {@code org.codelibs.fess.embedding.opensearch}, and it survives in the cause chain of the
     * {@code IOException} that {@code executeWithRetry} throws once its attempts are exhausted. The
     * name check inspects the exception's Java class, never crawl-controlled data, so it cannot be
     * spoofed by document content. Socket/timeout/DNS failures are matched by type
     * ({@link SocketException} covers {@code ConnectException} and hc5's {@code ConnectTimeoutException} /
     * {@code HttpHostConnectException}; {@link InterruptedIOException} covers
     * {@code SocketTimeoutException}).</p>
     *
     * @param t the throwable to inspect; null returns false
     * @return true if the failure is rooted in a retryable transport/HTTP condition
     */
    protected boolean isRetryableEmbeddingFailure(final Throwable t) {
        Throwable cur = t;
        // Bounded walk: a malformed exception chain with a cycle longer than one frame must not
        // spin here.
        for (int depth = 0; cur != null && depth < MAX_CAUSE_CHAIN_DEPTH; depth++) {
            if (cur instanceof RetryableEmbeddingException || cur.getClass().getName().endsWith("RetryableHttpException")
                    || cur instanceof SocketException || cur instanceof InterruptedIOException || cur instanceof UnknownHostException) {
                return true;
            }
            final Throwable next = cur.getCause();
            if (next == cur) {
                break;
            }
            cur = next;
        }
        return false;
    }

    /**
     * Marks a document terminally "skipped": it has no embeddable content (blank/whitespace), produced
     * zero chunks, or produced more chunks than {@link #getMaxChunksPerDocument()}. Writes
     * {@code content_chunk_status="skipped"} — a DISTINCT terminal status, never "done" (the RAG read
     * path keys on "done" to treat {@code content} as a chunk array) — via the same CAS path as the
     * success/failure writes, and never overwrites the document's content, so
     * it stays available to keyword search and display. This takes the document out of
     * {@link #buildPendingQuery(boolean)}'s pending set (which excludes any document whose
     * {@code content_chunk_status} is set, other than "chunked" on embedding runs), so it is no longer re-fetched every run — preventing
     * perpetual reprocessing and, once such documents exceed the per-run cap, starvation of genuinely
     * pending documents. A later recrawl clears the status (full {@code _source} replace), so a document
     * whose content later becomes chunkable is reprocessed.
     *
     * <p>Never throws and never routes into {@link #handleFailure}: "skipped" is a permanent property of
     * the document's current content, not a transient failure, so it must not be marked failed. A lost CAS
     * race (concurrent recrawl) or any other store error simply leaves the document pending, to be
     * re-evaluated on the next run.</p>
     *
     * @param searchEngineClient the search engine client
     * @param fessConfig the fess config
     * @param doc the document map read before chunking (carries {@code _seq_no}/{@code _primary_term})
     * @param id the document ID
     * @return true if the skip status was durably recorded; false if it lost a CAS race or the store failed
     */
    protected boolean markSkipped(final SearchEngineClient searchEngineClient, final FessConfig fessConfig, final Map<String, Object> doc,
            final String id) {
        final Map<String, Object> updatedDoc = new HashMap<>(doc);
        updatedDoc.put(Constants.CONTENT_CHUNK_STATUS_FIELD, Constants.SKIPPED);
        try {
            final boolean stored = storeSafely(searchEngineClient, fessConfig, updatedDoc, id);
            if (stored) {
                skippedMarked.incrementAndGet();
            }
            return stored;
        } catch (final Exception e) {
            logger.warn("[ChunkVector] Failed to mark document skipped; leaving it pending for the next run. id={}", id, e);
            return false;
        }
    }

    /**
     * Writes {@code doc} back via {@link SearchEngineClient#store}, treating
     * a genuine version-conflict {@link SearchEngineClientException} as an
     * expected, self-healing skip: logged at INFO, not WARN/ERROR, per
     * design doc §8.2.
     *
     * <p>{@link SearchEngineClient#store} wraps <em>every</em>
     * {@code OpenSearchException} into {@link SearchEngineClientException} --
     * not just version conflicts (mapping errors, a read-only index from
     * disk-pressure, timeouts, and circuit-breaker trips all surface the
     * same way). Only an exception whose cause chain genuinely looks like a
     * version conflict ({@link #isVersionConflict}) is swallowed here; any
     * other {@link SearchEngineClientException} is rethrown so it reaches
     * the same failure-handling path as a chunking/embedding error (i.e.
     * marked failed via {@link #handleFailure}, logged at WARN) instead of
     * being silently treated as benign forever.
     *
     * <p>The document was read from {@code _source}, which does not hold the language fields such as
     * {@code content_ja}, so they are copied again before it is stored
     * ({@link org.codelibs.fess.helper.LanguageHelper#restoreLanguageFields}); otherwise the document
     * would no longer be found through the analyzer of its language.</p>
     *
     * @param searchEngineClient the search engine client
     * @param fessConfig the fess config
     * @param doc the document map to store (must carry {@code _seq_no}/{@code _primary_term})
     * @param id the document ID (log context only)
     * @return true if the write succeeded; false if it lost a CAS race
     * @throws SearchEngineClientException if the store failed for a reason other than a version conflict
     */
    protected boolean storeSafely(final SearchEngineClient searchEngineClient, final FessConfig fessConfig, final Map<String, Object> doc,
            final String id) {
        ComponentUtil.getLanguageHelper().restoreLanguageFields(doc);
        try {
            return searchEngineClient.store(fessConfig.getIndexDocumentUpdateIndex(), doc);
        } catch (final SearchEngineClientException e) {
            if (!isVersionConflict(e)) {
                throw e;
            }
            if (logger.isInfoEnabled()) {
                logger.info("[ChunkVector] Skipped due to concurrent update (version conflict). id={}", id);
            }
            return false;
        }
    }

    /**
     * Writes {@code changes} onto the document read as {@code fetched}, and when that write loses
     * the compare-and-set race to another writer, re-reads the document and writes the same
     * changes onto what is there now, up to {@link #MAX_CONFLICT_RETRIES} times.
     *
     * <p>The write is conditional on the {@code _seq_no}/{@code _primary_term} of the version it was
     * built from, which is what keeps it from overwriting a concurrent update. Between the read and
     * the write lies the embedding call, long enough for another job to touch the document -- the
     * thumbnail generator updates a document in place, a crawl replaces it -- and a document that
     * lost that race used to stay without vectors until the next scheduled run, while the job still
     * ended as a success.</p>
     *
     * <p>The chunks and vectors depend on the document's content and nothing else, so a retry
     * reuses them instead of embedding again, provided the document still holds the content (and
     * the same {@code content_chunk_status}) they were built from. The retry is built from the
     * document as it is now, so what the other writer changed is kept, and it is conditional on
     * the version just read, so a second writer is detected the same way as the first. A document
     * whose content changed, that was deleted, or that cannot be re-read is not written: its
     * vectors would describe content it no longer has, or there is nothing to write them to, and it
     * stays pending for the next run, which chunks what is there then. A document that keeps
     * changing is left pending after {@link #MAX_CONFLICT_RETRIES} retries.</p>
     *
     * <p>Only the writes that give a document its chunk fields retry. Marking a document skipped or
     * failed ({@link #markSkipped}, {@link #handleFailure}) still treats a lost race as a skip: those
     * documents have no vectors to lose, and the next run re-evaluates them.</p>
     *
     * @param searchEngineClient the search engine client
     * @param fessConfig the fess config
     * @param fetched the document map as it was read before chunking (carries
     *            {@code _seq_no}/{@code _primary_term}); never modified
     * @param changes the fields to set on the document: its chunk fields and status
     * @param id the document ID
     * @return true if the document was written, on the first attempt or on a retry; false if it
     *         was left pending
     * @throws SearchEngineClientException if a write failed for a reason other than a version conflict
     */
    protected boolean storeWithConflictRetry(final SearchEngineClient searchEngineClient, final FessConfig fessConfig,
            final Map<String, Object> fetched, final Map<String, Object> changes, final String id) {
        Map<String, Object> base = fetched;
        for (int retries = 0;; retries++) {
            // store() consumes the map it is given (it strips the id and the sequence numbers from
            // it), so every attempt writes a copy and the document it was built from stays intact.
            final Map<String, Object> updatedDoc = new HashMap<>(base);
            updatedDoc.putAll(changes);
            if (storeSafely(searchEngineClient, fessConfig, updatedDoc, id)) {
                if (retries > 0) {
                    conflictRecovered.incrementAndGet();
                    if (logger.isInfoEnabled()) {
                        logger.info("[ChunkVector] Stored after retrying a concurrent update. id={}, retries={}", id, retries);
                    }
                }
                return true;
            }
            if (retries == 0) {
                conflictRetried.incrementAndGet();
            }
            if (retries >= MAX_CONFLICT_RETRIES) {
                if (logger.isInfoEnabled()) {
                    logger.info("[ChunkVector] Still changing after {} retries; leaving the document pending for the next run. id={}",
                            MAX_CONFLICT_RETRIES, id);
                }
                return false;
            }
            base = rereadUnlessContentChanged(searchEngineClient, fessConfig, fetched, id);
            if (base == null) {
                return false;
            }
        }
    }

    /**
     * Re-reads a document that lost a compare-and-set race, for {@link #storeWithConflictRetry}.
     *
     * @param searchEngineClient the search engine client
     * @param fessConfig the fess config
     * @param fetched the document as it was first read, which the chunks and vectors were built from
     * @param id the document ID
     * @return the document as it is now, with the {@code _seq_no}/{@code _primary_term} to write
     *         against; null if it cannot be written to (it cannot be read, no longer exists, or no
     *         longer holds the content and status the chunks were built from)
     */
    private Map<String, Object> rereadUnlessContentChanged(final SearchEngineClient searchEngineClient, final FessConfig fessConfig,
            final Map<String, Object> fetched, final String id) {
        final Map<String, Object> current;
        try {
            current = fetchDocument(searchEngineClient, fessConfig, id);
        } catch (final Exception e) {
            // Not routed into handleFailure: a read that failed says nothing about the document, and
            // marking it failed would take it out of every later run.
            logger.warn("[ChunkVector] Failed to re-read a document changed by a concurrent update, leaving it pending. id={}", id, e);
            return null;
        }
        if (current == null) {
            if (logger.isInfoEnabled()) {
                logger.info("[ChunkVector] Document no longer exists after a concurrent update, skipping. id={}", id);
            }
            return null;
        }
        final String contentField = fessConfig.getIndexFieldContent();
        if (!Objects.equals(fetched.get(contentField), current.get(contentField))
                || !Objects.equals(fetched.get(Constants.CONTENT_CHUNK_STATUS_FIELD), current.get(Constants.CONTENT_CHUNK_STATUS_FIELD))) {
            if (logger.isInfoEnabled()) {
                logger.info("[ChunkVector] Content or chunk status changed during processing, leaving the document pending. id={}", id);
            }
            return null;
        }
        return current;
    }

    /**
     * Tests whether the given throwable (or any of its causes) represents an
     * OpenSearch optimistic-concurrency conflict. Walks the cause chain and
     * inspects class name / message so this does not have to depend on a
     * specific OpenSearch exception type -- {@link SearchEngineClient#store}
     * wraps every {@code OpenSearchException} into
     * {@link SearchEngineClientException} indiscriminately, so the wrapper
     * type alone cannot distinguish a version conflict from any other
     * OpenSearch write failure. Mirrors {@code UserService.isVersionConflict}.
     *
     * <p>The message check is load-bearing, not merely a belt-and-braces backup: over the HTTP
     * client (fesen-httpclient, Fess's production transport), a version conflict is NOT reconstructed
     * as a real {@code org.codelibs.fesen.opensearch.index.engine.VersionConflictEngineException}. The client parses
     * the server's error body into a generic {@code OpenSearchStatusException} whose class name does
     * not end with {@code VersionConflictEngineException} but whose message is
     * {@code "OpenSearch exception [type=version_conflict_engine_exception, reason=...]"}. The
     * class-name-suffix check therefore only catches the in-process transport-client shape; the HTTP
     * shape is caught solely by this message check.
     *
     * <p>The class-name-suffix check runs on every frame, including {@code t}
     * itself -- that check is safe there, since it inspects the exception's
     * Java class, not attacker/crawl-controlled data. The message check,
     * however, is deliberately skipped on {@code t} itself and only
     * applied starting from {@code t.getCause()}: {@link SearchEngineClient#store}
     * builds its own (outermost) {@link SearchEngineClientException} message
     * as {@code "Failed to store: " + doc}, which embeds the full document
     * map -- including arbitrary crawled {@code content} text. Checking the
     * message on that outer frame would let a document whose crawled content
     * happens to contain the conflict token get a genuine, unrelated write
     * failure misclassified as a benign conflict. OpenSearch's own
     * server-controlled reason string only ever appears on the wrapped cause,
     * never on this outer wrapper. The check also matches the structured
     * {@code type=version_conflict_engine_exception} token rather than the bare
     * {@code version_conflict_engine_exception} word, so crawled content that
     * merely mentions the word in an unrelated error's reason string does not
     * collide -- the server only ever emits the token in that structured form.
     *
     * @param t the throwable to inspect
     * @return true if {@code t} looks like a version conflict
     */
    protected boolean isVersionConflict(final Throwable t) {
        Throwable cur = t;
        boolean checkMessage = false;
        while (cur != null) {
            final String name = cur.getClass().getName();
            if (name.endsWith("VersionConflictEngineException")) {
                return true;
            }
            if (checkMessage) {
                final String msg = cur.getMessage();
                if (msg != null && msg.contains("type=version_conflict_engine_exception")) {
                    return true;
                }
            }
            final Throwable next = cur.getCause();
            if (next == cur) {
                break;
            }
            cur = next;
            checkMessage = true;
        }
        return false;
    }

    /**
     * Converts a {@code content} field value read back from OpenSearch into a
     * plain string suitable for re-chunking. Handles the case where the
     * document was already processed by a prior run and its {@code content}
     * is now a chunk array rather than a single string -- joining the
     * elements directly avoids Java's bracket-comma-space {@code List#toString()}
     * format, which would be nonsense as re-chunking input. Documents a chunk-only
     * run left {@code "chunked"} normally never reach this join on an embedding run
     * (both {@link #processBatch(List, boolean)} and {@link #processDocument(String)} embed their
     * stored array elements directly via the {@link #extractExistingChunks} upgrade path), so this
     * remains a defensive fallback for a malformed chunked document or a future re-embed
     * maintenance job.
     *
     * @param contentObj the raw {@code content} field value
     * @return the reconstructed content string
     */
    protected String stringifyContent(final Object contentObj) {
        if (contentObj == null) {
            return StringUtil.EMPTY;
        }
        if (contentObj instanceof String) {
            return (String) contentObj;
        }
        if (contentObj instanceof List<?>) {
            final StringBuilder sb = new StringBuilder();
            for (final Object element : (List<?>) contentObj) {
                sb.append(String.valueOf(element));
            }
            return sb.toString();
        }
        return contentObj.toString();
    }

    /**
     * Splits content into chunks via {@link ChunkerManager}, unbounded. Overridable seam for tests.
     * The ingestion path itself always goes through {@link #splitContent(String, int)} so chunk
     * production is bounded; this overload is retained as the plain delegate to
     * {@link ChunkerManager#split(String)} and as the seam the bounded one builds on.
     *
     * @param content the document content
     * @return the list of chunks
     */
    protected List<String> splitContent(final String content) {
        return ComponentUtil.getComponent(ChunkerManager.class).split(content);
    }

    /**
     * Splits content into at most {@code limit} chunks via {@link ChunkerManager#split(String, int)},
     * so an oversized document stops <em>producing</em> chunks at the limit instead of materializing
     * its full chunk list only for {@link #extractChunks} to discard it. Overridable seam for tests.
     *
     * @param content the document content
     * @param limit the maximum number of chunks to produce
     * @return the list of chunks, at most {@code limit} entries
     */
    protected List<String> splitContent(final String content, final int limit) {
        return ComponentUtil.getComponent(ChunkerManager.class).split(content, limit);
    }

    /**
     * Embeds chunks via {@link EmbeddingClientManager}. Overridable seam for tests.
     *
     * @param chunks the chunks to embed
     * @return the embedding vectors
     */
    protected List<float[]> embedChunks(final List<String> chunks) {
        return ComponentUtil.getComponent(EmbeddingClientManager.class).embedDocuments(chunks);
    }

    /**
     * Reports whether the configured embedding provider is currently available, so
     * {@link #handleFailure} can tell a transient provider outage (leave the document pending) apart
     * from a genuine per-document failure (mark it failed). Delegates to
     * {@link EmbeddingClientManager#available()} -- the same cached availability the RAG read path and
     * {@link #executeChunkVectorProcessing()}'s pre-flight gate use. Overridable seam for tests.
     *
     * @return true if the embedding provider is available
     */
    protected boolean isEmbeddingClientAvailable() {
        return ComponentUtil.getComponent(EmbeddingClientManager.class).available();
    }

    /**
     * Fails the document loudly if any embedding vector's length does not match the configured
     * {@code content_chunker.embedding.dimension} (when that dimension is a valid positive integer).
     * Without this, a provider that returns a wrong-length vector (a model/config mismatch) would be
     * stored and rejected by OpenSearch's {@code knn_vector} dimension check with only
     * a cryptic mapping error; failing here instead produces a clear
     * diagnostic and still routes the document through the normal failure handling (the caller's
     * catch -> {@code handleFailure}/{@code recordFailure} path). Fails open (no check) when the
     * dimension is unset/unparsable, mirroring {@link #checkDimensionConsistency()}. Complements
     * the {@code vectors.size() != chunks.size()} count check, which does not inspect each vector's
     * length.
     *
     * @param vectors the embedding vectors to validate
     * @throws EmbeddingException if any vector's length differs from the configured dimension
     */
    protected void validateVectorDimensions(final List<float[]> vectors) {
        final int expectedDimension = getConfiguredEmbeddingDimension();
        if (expectedDimension <= 0) {
            return;
        }
        for (int i = 0; i < vectors.size(); i++) {
            final float[] vector = vectors.get(i);
            if (vector == null || vector.length != expectedDimension) {
                throw new EmbeddingException("Embedding vector dimension mismatch: expected " + expectedDimension + " but vector at index "
                        + i + " has length " + (vector == null ? "null" : Integer.toString(vector.length)));
            }
        }
    }

    /**
     * Parses {@code content_chunker.max_chunks_per_document} (default
     * {@link #DEFAULT_MAX_CHUNKS_PER_DOCUMENT}), clamped to at least 1. A document
     * that splits into more chunks than this is marked terminally skipped by {@link #extractChunks}
     * (its content preserved for keyword search) rather than embedded and stored as one enormous
     * document: {@code content_chunk_vector} is a nested field, so more than the index's
     * nested_objects limit (OpenSearch default 10000) of chunks would be rejected at store time and
     * turn into a permanent failure.
     *
     * @return the configured cap, at least 1
     */
    protected int getMaxChunksPerDocument() {
        return Math.max(1, getConfigInt(MAX_CHUNKS_PER_DOCUMENT_PROPERTY, DEFAULT_MAX_CHUNKS_PER_DOCUMENT));
    }

    private int getConfigInt(final String key, final int defaultValue) {
        final String value = ComponentUtil.getFessConfig().getSystemProperty(key, null);
        if (value != null) {
            try {
                return Integer.parseInt(value.trim());
            } catch (final NumberFormatException e) {
                logger.warn("[ChunkVector] Invalid integer for {}: {}", key, value);
            }
        }
        return defaultValue;
    }

    /**
     * Gets the {@link FessConfig}, isolated behind a seam name distinct from
     * {@code ComponentUtil.getFessConfig()} calls elsewhere in this class
     * purely so tests can assert on the exact call site if ever needed; the
     * default implementation just delegates.
     *
     * @return the current FessConfig
     */
    protected FessConfig getFessConfigForContentField() {
        return ComponentUtil.getFessConfig();
    }
}
