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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.lucene.search.TotalHits;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.BulkRejectedException;
import org.codelibs.fess.opensearch.client.BulkRejectedException.RejectedDocument;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.client.SearchEngineClientException;
import org.codelibs.fess.thumbnail.ThumbnailManager;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.CredentialUrlUtil;
import org.codelibs.fess.util.DocList;
import org.codelibs.fess.util.EngineFailureUtil;
import org.codelibs.fess.util.MemoryUtil;
import org.codelibs.fesen.opensearch.action.admin.indices.refresh.RefreshResponse;
import org.codelibs.fesen.opensearch.action.bulk.BulkItemResponse;
import org.codelibs.fesen.opensearch.action.bulk.BulkItemResponse.Failure;
import org.codelibs.fesen.opensearch.action.bulk.BulkResponse;
import org.codelibs.fesen.opensearch.action.search.SearchResponse;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilders;

/**
 * Helper class for indexing operations in the Fess search engine.
 * This class provides functionality for sending documents to the search engine,
 * managing document lifecycle operations (create, update, delete), and handling
 * thumbnail processing during indexing.
 *
 * <p>The IndexingHelper manages bulk operations, handles retries on failures,
 * and provides various query-based operations for document management.
 * It also integrates with the thumbnail generation system and handles
 * the cleanup of old documents during updates.</p>
 */
public class IndexingHelper {
    /** Logger for this class */
    private static final Logger logger = LogManager.getLogger(IndexingHelper.class);

    /** Maximum number of retry attempts for failed operations */
    protected int maxRetryCount = 5;

    /** Default number of rows to process in a single batch */
    protected int defaultRowSize = 100;

    /**
     * Default constructor for indexing helper.
     * Creates a new instance with default values.
     */
    public IndexingHelper() {
        // Default constructor
    }

    /** The message of an OpenSearchException that is built from an error response. */
    private static final Pattern OPENSEARCH_EXCEPTION_PATTERN =
            Pattern.compile("OpenSearch exception \\[type=([^,\\]]+), reason=(.*)\\]", Pattern.DOTALL);

    /** What the search engine appends to a reason to show the rejected value, or the first bytes of a term that is too long. */
    private static final Pattern VALUE_PREVIEW_PATTERN =
            Pattern.compile("\\s*(?:Preview of field's value:|The prefix of the first immense term is).*", Pattern.DOTALL);

    /** The error types whose reason, apart from the preview of a value, is made of fixed text and names. */
    private static final Set<String> REASON_ERROR_TYPES =
            Set.of("mapper_parsing_exception", "strict_dynamic_mapping_exception", "cluster_block_exception");

    /** The start of the reason of a term that is too long, which the search engine reports as an illegal argument. */
    private static final String IMMENSE_TERM_REASON = "Document contains at least one immense term in field=";

    /** What is shown instead of a reason that may repeat a value of the document. */
    private static final String OMITTED_REASON = "<omitted>";

    /** The maximum length of the reason in the log. */
    private static final int MAX_REASON_LENGTH = 500;

    /** The maximum number of URLs of rejected documents in the message of the exception. */
    private static final int MAX_REJECTED_URLS = 10;

    /** Interval between requests in milliseconds */
    protected long requestInterval = 500;

    /**
     * Sends a list of documents to the search engine for indexing.
     * This method handles thumbnail processing, deletes old documents with the same URL,
     * and performs bulk indexing operations with proper error handling.
     *
     * @param searchEngineClient the search engine client to use for indexing
     * @param docList the list of documents to be indexed
     * @throws BulkRejectedException if the search engine rejects documents of the bulk request
     * @throws SearchEngineClientException if the bulk indexing operation fails
     */
    public void sendDocuments(final SearchEngineClient searchEngineClient, final DocList docList) {
        if (docList.isEmpty()) {
            return;
        }
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
        final long execTime = systemHelper.getCurrentTimeAsLong();
        if (logger.isDebugEnabled()) {
            logger.debug("Sending {} documents to a server.", docList.size());
        }
        try {
            if (fessConfig.isThumbnailCrawlerEnabled()) {
                final ThumbnailManager thumbnailManager = ComponentUtil.getThumbnailManager();
                final String thumbnailField = fessConfig.getIndexFieldThumbnail();
                docList.stream().forEach(doc -> {
                    if (!thumbnailManager.offer(doc)) {
                        if (logger.isDebugEnabled()) {
                            logger.debug("Removing {}={} from doc[{}]", thumbnailField, doc.get(thumbnailField),
                                    CredentialUrlUtil.removeUserInfoInText(String.valueOf(doc.get(fessConfig.getIndexFieldUrl()))));
                        }
                        doc.remove(thumbnailField);
                    }
                });
            }
            if (fessConfig.isUserTagEnabled()) {
                ComponentUtil.getTagTypeHelper().applyTags(docList);
            }
            final CrawlingConfigHelper crawlingConfigHelper = ComponentUtil.getCrawlingConfigHelper();
            synchronized (searchEngineClient) {
                final long deletedDocCount = deleteOldDocuments(searchEngineClient, docList);
                if (logger.isDebugEnabled()) {
                    logger.debug("Deleted {} stale documents", deletedDocCount);
                }
                final BulkResponse response =
                        searchEngineClient.addAll(fessConfig.getIndexDocumentUpdateIndex(), docList, (doc, builder) -> {
                            final String configId = (String) doc.get(fessConfig.getIndexFieldConfigId());
                            crawlingConfigHelper.getPipeline(configId).ifPresent(s -> builder.setPipeline(s));
                        });
                if (response.hasFailures()) {
                    logFailedItems(docList, response);
                    // a caller may log this failure for the document that filled the batch, so the rejected ones are named here
                    throw new BulkRejectedException(
                            "Rejected documents: " + getRejectedUrls(docList, response) + "\n" + buildFailureMessage(response),
                            getRejectedDocuments(docList, response),
                            Arrays.stream(response.getItems())
                                    .anyMatch(item -> item.isFailed() && item.getFailure() != null
                                            && EngineFailureUtil.isEngineFailure(item.getFailure().getStatus())));
                }
            }
            if (logger.isInfoEnabled()) {
                if (docList.getContentSize() > 0) {
                    logger.info("Sent {} documents (process={}ms, send={}ms, size={}, {})", docList.size(), docList.getProcessingTime(),
                            systemHelper.getCurrentTimeAsLong() - execTime, MemoryUtil.byteCountToDisplaySize(docList.getContentSize()),
                            MemoryUtil.getMemoryUsageLog());
                } else {
                    logger.info("Sent {} documents (send={}ms, {})", docList.size(), systemHelper.getCurrentTimeAsLong() - execTime,
                            MemoryUtil.getMemoryUsageLog());
                }
            }
        } finally {
            docList.clear();
        }
    }

    /**
     * Logs a warning for every document that the search engine rejected in a bulk request.
     * The log has the URL, the status, the error type and the reason of the rejection, but never the document content.
     *
     * @param docList the documents that were sent
     * @param response the bulk response that has failures
     */
    protected void logFailedItems(final DocList docList, final BulkResponse response) {
        final String urlField = ComponentUtil.getFessConfig().getIndexFieldUrl();
        final BulkItemResponse[] items = response.getItems();
        // the items are in the order of the requests
        final boolean aligned = docList.size() == items.length;
        for (int i = 0; i < items.length; i++) {
            final BulkItemResponse item = items[i];
            if (!item.isFailed() || item.getFailure() == null) {
                continue;
            }
            final Failure failure = item.getFailure();
            final Object url = aligned ? docList.get(i).get(urlField) : null;
            logger.warn("Failed to index a document: url={}, id={}, {}", CredentialUrlUtil.removeUserInfoInText(String.valueOf(url)),
                    failure.getId(), describeFailure(failure));
        }
    }

    /**
     * Describes why the search engine rejected a document, without the document content.
     *
     * @param failure the failure of the bulk item
     * @return the status, the error type and the reason
     */
    private String describeFailure(final Failure failure) {
        final Throwable cause = failure.getCause();
        final Matcher matcher = matchOpenSearchException(cause);
        return "status=" + failure.getStatus() + ", type=" + getErrorType(cause) + ", reason="
                + abbreviateReason(matcher != null ? matcher.group(2) : null, cause);
    }

    private Matcher matchOpenSearchException(final Throwable t) {
        if (t == null || t.getMessage() == null) {
            return null;
        }
        final Matcher matcher = OPENSEARCH_EXCEPTION_PATTERN.matcher(t.getMessage());
        return matcher.matches() ? matcher : null;
    }

    private String getErrorType(final Throwable t) {
        if (t == null) {
            return "unknown";
        }
        final Matcher matcher = matchOpenSearchException(t);
        return matcher != null ? matcher.group(1) : t.getClass().getSimpleName();
    }

    /**
     * Builds the failure message of a bulk response without the document content. The message of
     * {@link BulkResponse#buildFailureMessage()} is not used, because it repeats every cause of a rejection.
     * The crawler logs the exception that carries this message and stores it as a failure URL.
     *
     * @param response the bulk response that has failures
     * @return the index, the ID and the description of every failed item
     */
    private String buildFailureMessage(final BulkResponse response) {
        final BulkItemResponse[] items = response.getItems();
        return IntStream.range(0, items.length).filter(i -> items[i].isFailed()).mapToObj(i -> {
            final Failure failure = items[i].getFailure();
            return "\n[" + i + "]: index [" + failure.getIndex() + "], id [" + failure.getId() + "], message [" + describeFailure(failure)
                    + "]";
        }).collect(Collectors.joining("", "failure in bulk execution:", ""));
    }

    /**
     * Collects the documents that the search engine rejected in a bulk request.
     *
     * @param docList the documents that were sent
     * @param response the bulk response that has failures
     * @return the rejected documents, or an empty list if the response items cannot be matched with the documents
     */
    protected List<RejectedDocument> getRejectedDocuments(final DocList docList, final BulkResponse response) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final BulkItemResponse[] items = response.getItems();
        // the items are in the order of the requests
        if (docList.size() != items.length) {
            return List.of();
        }
        return IntStream.range(0, items.length).filter(i -> items[i].isFailed()).mapToObj(i -> {
            final Map<String, Object> doc = docList.get(i);
            return new RejectedDocument(Objects.toString(doc.get(fessConfig.getIndexFieldUrl()), null),
                    Objects.toString(doc.get(fessConfig.getIndexFieldConfigId()), null), describeFailure(items[i].getFailure()));
        }).toList();
    }

    /**
     * Lists the URLs of the documents that the search engine rejected in a bulk request, without their userinfo.
     * Only the first ones are listed, followed by the number of the others.
     *
     * @param docList the documents that were sent
     * @param response the bulk response that has failures
     * @return the comma separated URLs, or "unknown" if the response items cannot be matched with the documents
     */
    protected String getRejectedUrls(final DocList docList, final BulkResponse response) {
        final String urlField = ComponentUtil.getFessConfig().getIndexFieldUrl();
        final BulkItemResponse[] items = response.getItems();
        // the items are in the order of the requests
        if (docList.size() != items.length) {
            return "unknown";
        }
        final int[] rejected = IntStream.range(0, items.length).filter(i -> items[i].isFailed()).toArray();
        final String urls = Arrays.stream(rejected)
                .limit(MAX_REJECTED_URLS)
                .mapToObj(i -> CredentialUrlUtil.removeUserInfoInText(String.valueOf(docList.get(i).get(urlField))))
                .collect(Collectors.joining(", "));
        return rejected.length > MAX_REJECTED_URLS ? urls + " and " + (rejected.length - MAX_REJECTED_URLS) + " more" : urls;
    }

    /**
     * Builds the reason of a rejection for the log, the exception and the failure URL. The search engine repeats
     * values of the document in many of its messages, so only a reason that is known to be made of fixed text and
     * names is kept, without the preview of a value that is appended to it. Of the root cause, only the error type
     * is added.
     *
     * @param reason the reason reported by the search engine, or null if there is none
     * @param cause the exception of the rejection
     * @return the reason to show
     */
    protected String abbreviateReason(final String reason, final Throwable cause) {
        final String text = VALUE_PREVIEW_PATTERN.matcher(StringUtils.defaultString(reason)).replaceAll("");
        final boolean kept = REASON_ERROR_TYPES.contains(getErrorType(cause)) || text.startsWith(IMMENSE_TERM_REASON);
        final StringBuilder buf = new StringBuilder(kept ? text : OMITTED_REASON);
        Throwable root = cause;
        while (root != null && root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        if (root != cause) {
            buf.append(" (caused by: ").append(getErrorType(root)).append(')');
        }
        return StringUtils.abbreviate(buf.toString(), MAX_REASON_LENGTH);
    }

    /**
     * Deletes old documents that have the same URL but different document IDs
     * as the documents in the provided list. This prevents duplicate documents
     * from accumulating in the index.
     *
     * @param searchEngineClient the search engine client to use for deletion
     * @param docList the list of new documents to check against
     * @return the number of old documents that were deleted
     */
    protected long deleteOldDocuments(final SearchEngineClient searchEngineClient, final DocList docList) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();

        final List<String> docIdList = new ArrayList<>();
        for (final Map<String, Object> inputDoc : docList) {
            final Object idValue = inputDoc.get(fessConfig.getIndexFieldId());
            if (idValue == null) {
                continue;
            }

            final Object configIdValue = inputDoc.get(fessConfig.getIndexFieldConfigId());
            if (configIdValue == null) {
                continue;
            }

            final QueryBuilder queryBuilder = QueryBuilders.boolQuery()
                    .must(QueryBuilders.termQuery(fessConfig.getIndexFieldUrl(), inputDoc.get(fessConfig.getIndexFieldUrl())))
                    .filter(QueryBuilders.termQuery(fessConfig.getIndexFieldConfigId(), configIdValue));

            final List<Map<String, Object>> docs = getDocumentListByQuery(searchEngineClient, queryBuilder,
                    new String[] { fessConfig.getIndexFieldId(), fessConfig.getIndexFieldDocId() });
            for (final Map<String, Object> doc : docs) {
                final Object oldIdValue = doc.get(fessConfig.getIndexFieldId());
                if (oldIdValue != null && !idValue.equals(oldIdValue)) {
                    final Object oldDocIdValue = doc.get(fessConfig.getIndexFieldDocId());
                    if (oldDocIdValue != null) {
                        docIdList.add(oldDocIdValue.toString());
                    }
                }
            }
            if (logger.isDebugEnabled()) {
                logger.debug("{} => {}", CredentialUrlUtil.removeUserInfoInText(queryBuilder.toString()), docs);
            }
        }
        if (!docIdList.isEmpty()) {
            return deleteDocumentByQuery(searchEngineClient, fessConfig.getIndexDocumentUpdateIndex(),
                    QueryBuilders.termsQuery(fessConfig.getIndexFieldDocId(), docIdList.stream().toArray(n -> new String[n])));
        }
        return 0L;
    }

    /**
     * Updates a specific field of a document in the search index.
     *
     * @param searchEngineClient the search engine client to use for the update
     * @param id the document ID to update
     * @param field the field name to update
     * @param value the new value for the field
     * @return true if the update was successful, false otherwise
     */
    public boolean updateDocument(final SearchEngineClient searchEngineClient, final String id, final String field, final Object value) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return searchEngineClient.update(fessConfig.getIndexDocumentUpdateIndex(), id, field, value);
    }

    /**
     * Deletes a document from the search index by its ID.
     *
     * @param searchEngineClient the search engine client to use for deletion
     * @param id the document ID to delete
     * @return true if the deletion was successful, false otherwise
     */
    public boolean deleteDocument(final SearchEngineClient searchEngineClient, final String id) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return searchEngineClient.delete(fessConfig.getIndexDocumentUpdateIndex(), id);
    }

    /**
     * Deletes all documents that match the specified URL.
     *
     * @param searchEngineClient the search engine client to use for deletion
     * @param url the URL to match for document deletion
     * @return the number of documents that were deleted
     */
    public long deleteDocumentByUrl(final SearchEngineClient searchEngineClient, final String url) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return deleteDocumentByQuery(searchEngineClient, fessConfig.getIndexDocumentUpdateIndex(),
                QueryBuilders.termQuery(fessConfig.getIndexFieldUrl(), url));
    }

    /**
     * Deletes all documents that match the specified document IDs.
     *
     * @param searchEngineClient the search engine client to use for deletion
     * @param docIdList the list of document IDs to delete
     * @return the number of documents that were deleted
     */
    public long deleteDocumentsByDocId(final SearchEngineClient searchEngineClient, final List<String> docIdList) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return deleteDocumentByQuery(searchEngineClient, fessConfig.getIndexDocumentUpdateIndex(),
                QueryBuilders.termsQuery(fessConfig.getIndexFieldDocId(), docIdList.stream().toArray(n -> new String[n])));
    }

    /**
     * Deletes all documents that match the specified query from the default update index.
     *
     * @param searchEngineClient the search engine client to use for deletion
     * @param queryBuilder the query to match documents for deletion
     * @return the number of documents that were deleted
     */
    public long deleteDocumentByQuery(final SearchEngineClient searchEngineClient, final QueryBuilder queryBuilder) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return deleteDocumentByQuery(searchEngineClient, fessConfig.getIndexDocumentUpdateIndex(), queryBuilder);
    }

    /**
     * Deletes all documents that match the specified query from the specified index.
     *
     * @param searchEngineClient the search engine client to use for deletion
     * @param index the index name to delete documents from
     * @param queryBuilder the query to match documents for deletion
     * @return the number of documents that were deleted
     */
    protected long deleteDocumentByQuery(final SearchEngineClient searchEngineClient, final String index, final QueryBuilder queryBuilder) {
        return searchEngineClient.deleteByQuery(index, queryBuilder);
    }

    /**
     * Retrieves a document from the search index by its ID.
     *
     * @param searchEngineClient the search engine client to use for retrieval
     * @param id the document ID to retrieve
     * @param fields the fields to include in the response (null for all fields)
     * @return the document as a map of field names to values, or null if not found
     */
    public Map<String, Object> getDocument(final SearchEngineClient searchEngineClient, final String id, final String[] fields) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return searchEngineClient.getDocument(fessConfig.getIndexDocumentUpdateIndex(), builder -> {
            builder.setQuery(QueryBuilders.idsQuery().addIds(id));
            builder.setFetchSource(fields, null);
            return true;
        }).orElse(null);
    }

    /**
     * Retrieves a list of documents whose IDs start with the specified prefix.
     *
     * @param searchEngineClient the search engine client to use for retrieval
     * @param id the ID prefix to match documents
     * @param fields the fields to include in the response (null for all fields)
     * @return a list of documents that match the prefix
     */
    public List<Map<String, Object>> getDocumentListByPrefixId(final SearchEngineClient searchEngineClient, final String id,
            final String[] fields) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final QueryBuilder queryBuilder = QueryBuilders.prefixQuery(fessConfig.getIndexFieldId(), id);
        return getDocumentListByQuery(searchEngineClient, queryBuilder, fields);
    }

    /**
     * Deletes all child documents that belong to the specified parent document.
     *
     * @param searchEngineClient the search engine client to use for deletion
     * @param id the parent document ID whose children should be deleted
     * @return the number of child documents that were deleted
     */
    public long deleteChildDocument(final SearchEngineClient searchEngineClient, final String id) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return searchEngineClient.deleteByQuery(fessConfig.getIndexDocumentUpdateIndex(),
                QueryBuilders.termQuery(fessConfig.getIndexFieldParentId(), id));
    }

    /**
     * Retrieves all child documents that belong to the specified parent document.
     *
     * @param searchEngineClient the search engine client to use for retrieval
     * @param id the parent document ID whose children should be retrieved
     * @param fields the fields to include in the response (null for all fields)
     * @return a list of child documents
     */
    public List<Map<String, Object>> getChildDocumentList(final SearchEngineClient searchEngineClient, final String id,
            final String[] fields) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final QueryBuilder queryBuilder = QueryBuilders.termQuery(fessConfig.getIndexFieldParentId(), id);
        return getDocumentListByQuery(searchEngineClient, queryBuilder, fields);
    }

    /**
     * Retrieves a list of documents that match the specified query.
     * This method handles large result sets by using scroll search when necessary
     * and enforces maximum document size limits.
     *
     * @param searchEngineClient the search engine client to use for retrieval
     * @param queryBuilder the query to match documents
     * @param fields the fields to include in the response (null for all fields)
     * @return a list of documents that match the query
     */
    protected List<Map<String, Object>> getDocumentListByQuery(final SearchEngineClient searchEngineClient, final QueryBuilder queryBuilder,
            final String[] fields) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();

        final long numFound = getDocumentSizeByQuery(searchEngineClient, queryBuilder, fessConfig);
        final long maxSearchDocSize = fessConfig.getIndexerMaxSearchDocSizeAsInteger().longValue();
        final boolean exceeded = numFound > maxSearchDocSize;
        if (exceeded) {
            logger.warn("Max search document size exceeded: found={}, limit={}. query={}", numFound,
                    fessConfig.getIndexerMaxSearchDocSize(), queryBuilder);
        }

        if (numFound > fessConfig.getIndexerMaxResultWindowSizeAsInteger().longValue()) {
            final List<Map<String, Object>> entityList = new ArrayList<>(Long.valueOf(numFound).intValue());
            searchEngineClient.scrollSearch(fessConfig.getIndexDocumentUpdateIndex(), requestBuilder -> {
                requestBuilder.setQuery(queryBuilder).setSize((int) numFound);
                if (fields != null) {
                    requestBuilder.setFetchSource(fields, null);
                }
                return true;
            }, entity -> {
                entityList.add(entity);
                return entityList.size() <= (exceeded ? maxSearchDocSize : numFound);
            });
            return entityList;
        }
        return searchEngineClient.getDocumentList(fessConfig.getIndexDocumentUpdateIndex(), requestBuilder -> {
            requestBuilder.setQuery(queryBuilder).setSize((int) numFound);
            if (fields != null) {
                requestBuilder.setFetchSource(fields, null);
            }
            return true;
        });
    }

    /**
     * Gets the total number of documents that match the specified query.
     *
     * @param searchEngineClient the search engine client to use for the count
     * @param queryBuilder the query to count documents for
     * @param fessConfig the Fess configuration
     * @return the number of documents that match the query
     */
    protected long getDocumentSizeByQuery(final SearchEngineClient searchEngineClient, final QueryBuilder queryBuilder,
            final FessConfig fessConfig) {
        final SearchResponse countResponse = searchEngineClient.prepareSearch(fessConfig.getIndexDocumentUpdateIndex())
                .setQuery(queryBuilder)
                .setSize(0)
                .setTrackTotalHits(true)
                .execute()
                .actionGet(fessConfig.getIndexSearchTimeout());
        final TotalHits totalHits = countResponse.getHits().getTotalHits();
        if (totalHits != null) {
            return totalHits.value();
        }
        return 0;
    }

    /**
     * Deletes all documents associated with the specified session ID.
     *
     * @param sessionId the session ID to delete documents for
     * @return the number of documents that were deleted
     */
    public long deleteBySessionId(final String sessionId) {
        final SearchEngineClient searchEngineClient = ComponentUtil.getSearchEngineClient();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final String index = fessConfig.getIndexDocumentUpdateIndex();
        return deleteBySessionId(searchEngineClient, index, sessionId);
    }

    /**
     * Deletes all documents associated with the specified session ID from the given index.
     *
     * @param searchEngineClient the search engine client to use for deletion
     * @param index the index name to delete documents from
     * @param sessionId the session ID to delete documents for
     * @return the number of documents that were deleted
     */
    public long deleteBySessionId(final SearchEngineClient searchEngineClient, final String index, final String sessionId) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final QueryBuilder queryBuilder = QueryBuilders.termQuery(fessConfig.getIndexFieldSegment(), sessionId);
        return deleteByQueryBuilder(searchEngineClient, index, queryBuilder);
    }

    /**
     * Deletes all documents associated with the specified configuration ID.
     *
     * @param configId the configuration ID to delete documents for
     * @return the number of documents that were deleted
     */
    public long deleteByConfigId(final String configId) {
        final SearchEngineClient searchEngineClient = ComponentUtil.getSearchEngineClient();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final String index = fessConfig.getIndexDocumentUpdateIndex();
        return deleteByConfigId(searchEngineClient, index, configId);
    }

    /**
     * Deletes all documents associated with the specified configuration ID from the given index.
     *
     * @param searchEngineClient the search engine client to use for deletion
     * @param index the index name to delete documents from
     * @param configId the configuration ID to delete documents for
     * @return the number of documents that were deleted
     */
    public long deleteByConfigId(final SearchEngineClient searchEngineClient, final String index, final String configId) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final QueryBuilder queryBuilder = QueryBuilders.termQuery(fessConfig.getIndexFieldConfigId(), configId);
        return deleteByQueryBuilder(searchEngineClient, index, queryBuilder);
    }

    /**
     * Deletes all documents associated with the specified virtual host.
     *
     * @param virtualHost the virtual host to delete documents for
     * @return the number of documents that were deleted
     */
    public long deleteByVirtualHost(final String virtualHost) {
        final SearchEngineClient searchEngineClient = ComponentUtil.getSearchEngineClient();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final String index = fessConfig.getIndexDocumentUpdateIndex();
        return deleteByVirtualHost(searchEngineClient, index, virtualHost);
    }

    /**
     * Deletes all documents associated with the specified virtual host from the given index.
     *
     * @param searchEngineClient the search engine client to use for deletion
     * @param index the index name to delete documents from
     * @param virtualHost the virtual host to delete documents for
     * @return the number of documents that were deleted
     */
    public long deleteByVirtualHost(final SearchEngineClient searchEngineClient, final String index, final String virtualHost) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final QueryBuilder queryBuilder = QueryBuilders.termQuery(fessConfig.getIndexFieldVirtualHost(), virtualHost);
        return deleteByQueryBuilder(searchEngineClient, index, queryBuilder);
    }

    /**
     * Deletes documents using the specified query builder and refreshes the index.
     * This method first refreshes the index, then performs the deletion, and logs the result.
     *
     * @param searchEngineClient the search engine client to use for deletion
     * @param index the index name to delete documents from
     * @param queryBuilder the query to match documents for deletion
     * @return the number of documents that were deleted
     */
    protected long deleteByQueryBuilder(final SearchEngineClient searchEngineClient, final String index, final QueryBuilder queryBuilder) {
        refreshIndex(searchEngineClient, index);
        final long numOfDeleted = searchEngineClient.deleteByQuery(index, queryBuilder);
        if (logger.isDebugEnabled()) {
            logger.debug("Deleted {} stale documents.", numOfDeleted);
        }
        return numOfDeleted;
    }

    /**
     * Refreshes the specified index to make recent changes visible for search.
     * This operation ensures that all pending writes are persisted and searchable.
     *
     * @param searchEngineClient the search engine client to use for refresh
     * @param index the index name to refresh
     * @return the refresh status code
     */
    protected int refreshIndex(final SearchEngineClient searchEngineClient, final String index) {
        final RefreshResponse response = searchEngineClient.admin().indices().prepareRefresh(index).execute().actionGet();
        if (logger.isDebugEnabled()) {
            logger.debug("[{}] refresh status: {} ({}/{}/{})", index, response.getStatus(), response.getTotalShards(),
                    response.getSuccessfulShards(), response.getFailedShards());
        }
        return response.getStatus().getStatus();
    }

    /**
     * Calculates the memory size of a document data map.
     * This is useful for monitoring memory usage during indexing operations.
     *
     * @param dataMap the document data as a map of field names to values
     * @return the estimated memory size in bytes
     */
    public long calculateDocumentSize(final Map<String, Object> dataMap) {
        return MemoryUtil.sizeOf(dataMap);
    }

    /**
     * Sets the maximum number of retry attempts for failed operations.
     *
     * @param maxRetryCount the maximum retry count
     */
    public void setMaxRetryCount(final int maxRetryCount) {
        this.maxRetryCount = maxRetryCount;
    }

    /**
     * Sets the default number of rows to process in a single batch.
     *
     * @param defaultRowSize the default row size
     */
    public void setDefaultRowSize(final int defaultRowSize) {
        this.defaultRowSize = defaultRowSize;
    }

    /**
     * Sets the interval between requests in milliseconds.
     *
     * @param requestInterval the request interval in milliseconds
     */
    public void setRequestInterval(final long requestInterval) {
        this.requestInterval = requestInterval;
    }

}
