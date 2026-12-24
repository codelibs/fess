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
package org.codelibs.fess.ds.callback;

import org.codelibs.fess.util.EngineFailureUtil;
import org.codelibs.fess.opensearch.client.IndexingFailureException;
import org.codelibs.core.lang.StringUtil;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Objects;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.stream.StreamUtil;
import org.codelibs.fess.app.service.FailureUrlService;
import org.codelibs.fess.entity.DataStoreParams;
import org.codelibs.fess.exception.DataStoreException;
import org.codelibs.fess.helper.CrawlingConfigHelper;
import org.codelibs.fess.helper.CrawlingInfoHelper;
import org.codelibs.fess.helper.IndexingHelper;
import org.codelibs.fess.helper.SearchLogHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.ingest.IngestFactory;
import org.codelibs.fess.ingest.Ingester;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.BulkRejectedException;
import org.codelibs.fess.opensearch.client.BulkRejectedException.RejectedDocument;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.client.SearchEngineClientException;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.DocList;
import org.codelibs.fess.util.DocumentUtil;
import org.codelibs.fess.util.MemoryUtil;

import jakarta.annotation.PostConstruct;

/**
 * Implementation of IndexUpdateCallback for handling document indexing operations.
 * This class manages the process of updating the search index with documents from
 * data stores, including bulk operations, document transformation, and error handling.
 */
public class IndexUpdateCallbackImpl implements IndexUpdateCallback {
    private static final Logger logger = LogManager.getLogger(IndexUpdateCallbackImpl.class);

    /**
     * Default constructor for index update callback implementation.
     * Creates a new instance with default values.
     */
    public IndexUpdateCallbackImpl() {
        // Default constructor
    }

    /** Atomic counter for the number of documents processed */
    protected AtomicLong documentSize = new AtomicLong(0);

    /** Total execution time for all operations */
    protected volatile long executeTime = 0;

    /** List of documents waiting to be indexed */
    protected final DocList docList = new DocList();

    /** Maximum size of document requests in bytes */
    protected long maxDocumentRequestSize;

    /** Maximum number of documents to cache before indexing */
    protected int maxDocumentCacheSize;

    /** The failed requests to the search engine, by the ID of the data configuration whose documents they left out */
    private final Map<String, Throwable> failureMap = new ConcurrentHashMap<>();

    /** Factory for creating ingesters to process documents */
    private IngestFactory ingestFactory = null;

    /**
     * Initializes the callback implementation after dependency injection.
     * Sets up configuration values and initializes the ingest factory if available.
     */
    @PostConstruct
    public void init() {
        if (logger.isDebugEnabled()) {
            logger.debug("Initializing {}", this.getClass().getSimpleName());
        }
        maxDocumentRequestSize = Long.parseLong(ComponentUtil.getFessConfig().getIndexerDataMaxDocumentRequestSize());
        maxDocumentCacheSize = ComponentUtil.getFessConfig().getIndexerDataMaxDocumentCacheSizeAsInteger();
        if (ComponentUtil.hasIngestFactory()) {
            ingestFactory = ComponentUtil.getIngestFactory();
        }
    }

    /**
     * Stores a document in the index after processing and validation.
     * Handles document transformation, field addition, and batched indexing.
     *
     * @param paramMap the data store parameters
     * @param dataMap the document data to store
     * @throws DataStoreException if required fields are missing or other errors occur
     */
    @Override
    public void store(final DataStoreParams paramMap, final Map<String, Object> dataMap) {
        try {
            addDocument(paramMap, dataMap);
        } catch (final BulkRejectedException | IndexingFailureException e) {
            // kept where the documents were sent
            throw e;
        } catch (final RuntimeException e) {
            if (!EngineFailureUtil.isEngineFailure(e)) {
                throw e;
            }
            // this document is not in the list to send: a request to prepare it has failed
            keepFailure(getConfigId(dataMap), e);
            throw new IndexingFailureException("Failed to add a document.", e);
        }
    }

    private void addDocument(final DataStoreParams paramMap, final Map<String, Object> dataMap) {
        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
        systemHelper.calibrateCpuLoad();

        final long startTime = systemHelper.getCurrentTimeAsLong();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final SearchEngineClient searchEngineClient = ComponentUtil.getSearchEngineClient();

        if (logger.isDebugEnabled()) {
            logger.debug("Adding document: url={}", dataMap.get(fessConfig.getIndexFieldUrl()));
        }

        //   required check
        final Object urlObj = dataMap.get(fessConfig.getIndexFieldUrl());
        if (urlObj == null) {
            final Object configId = dataMap.get(fessConfig.getIndexFieldConfigId());
            throw new DataStoreException("URL field is null in dataMap. Cannot index document without a URL. configId: " + configId);
        }

        final IndexingHelper indexingHelper = ComponentUtil.getIndexingHelper();
        final CrawlingInfoHelper crawlingInfoHelper = ComponentUtil.getCrawlingInfoHelper();
        // scripts may give a string, an array or a script engine object
        for (final String field : new String[] { fessConfig.getIndexFieldRole(), fessConfig.getIndexFieldVirtualHost() }) {
            final List<String> list = toStringList(field, dataMap.get(field));
            if (list != null) {
                dataMap.put(field, list);
            }
        }
        dataMap.put(fessConfig.getIndexFieldId(), crawlingInfoHelper.generateId(dataMap));

        final String url = dataMap.get(fessConfig.getIndexFieldUrl()).toString();

        ComponentUtil.getCrawlingInfoHelper().setHostIfBlank(dataMap);

        if (fessConfig.getIndexerClickCountEnabledAsBoolean()) {
            addClickCountField(dataMap, url, fessConfig.getIndexFieldClickCount());
        }

        if (fessConfig.getIndexerFavoriteCountEnabledAsBoolean()) {
            addFavoriteCountField(dataMap, url, fessConfig.getIndexFieldFavoriteCount());
        }

        final Set<String> matchedLabelSet = ComponentUtil.getLabelTypeHelper().getMatchedLabelValueSet(url);
        if (!matchedLabelSet.isEmpty()) {
            final Set<String> newLabelSet = new HashSet<>();
            final String[] oldLabels = DocumentUtil.getValue(dataMap, fessConfig.getIndexFieldLabel(), String[].class);
            StreamUtil.stream(oldLabels).of(stream -> stream.forEach(newLabelSet::add));
            matchedLabelSet.stream().forEach(newLabelSet::add);
            dataMap.put(fessConfig.getIndexFieldLabel(), newLabelSet.toArray(new String[newLabelSet.size()]));
        }

        if (!dataMap.containsKey(fessConfig.getIndexFieldDocId())) {
            dataMap.put(fessConfig.getIndexFieldDocId(), systemHelper.generateDocId(dataMap));
        }

        ComponentUtil.getLanguageHelper().updateDocument(dataMap);

        synchronized (docList) {
            docList.add(ingest(paramMap, dataMap));
            final long contentSize = indexingHelper.calculateDocumentSize(dataMap);
            docList.addContentSize(contentSize);
            final long processingTime = systemHelper.getCurrentTimeAsLong() - startTime;
            docList.addProcessingTime(processingTime);
            if (logger.isDebugEnabled()) {
                logger.debug("Added document (size={}, time={}ms). Document cache count: {}",
                        MemoryUtil.byteCountToDisplaySize(contentSize), processingTime, docList.size());
            }

            if (docList.getContentSize() >= maxDocumentRequestSize || docList.size() >= maxDocumentCacheSize) {
                sendDocuments(indexingHelper, searchEngineClient);
            }
            executeTime += processingTime;
        }

        documentSize.getAndIncrement();

        if (logger.isDebugEnabled()) {
            logger.debug("Total documents added: {}", documentSize.get());
        }

    }

    /**
     * Converts a field value to a list of strings. A string becomes a single element list,
     * a collection, an array or a script engine array (a map keyed by index) becomes a list of its values.
     *
     * @param field the field name
     * @param value the field value
     * @return the list of strings, or null if the value is null
     * @throws DataStoreException if the value type is not supported
     */
    protected static List<String> toStringList(final String field, final Object value) {
        if (value == null) {
            return null;
        }
        final Collection<?> values;
        if (value instanceof final String str) {
            values = List.of(str);
        } else if (value instanceof final Collection<?> collection) {
            values = collection;
        } else if (value instanceof final Object[] array) {
            values = Arrays.asList(array);
        } else if (value instanceof final Map<?, ?> map) {
            values = map.values();
        } else {
            throw new DataStoreException(
                    "Unsupported type for " + field + ": " + value.getClass().getName() + ". Use a string or an array.");
        }
        final List<String> list = new ArrayList<>(values.size());
        for (final Object element : values) {
            if (element != null) {
                list.add(element.toString());
            }
        }
        return list;
    }

    /**
     * Processes a document through the ingest pipeline.
     * Applies all available ingesters to transform the document data.
     *
     * @param paramMap the data store parameters
     * @param dataMap the document data to process
     * @return the processed document data
     */
    protected Map<String, Object> ingest(final DataStoreParams paramMap, final Map<String, Object> dataMap) {
        if (ingestFactory == null) {
            return dataMap;
        }
        Map<String, Object> target = dataMap;
        for (final Ingester ingester : ingestFactory.getIngesters()) {
            try {
                target = ingester.process(target, paramMap);
            } catch (final Exception e) {
                logger.warn("[{}] Failed to process ingester", ingester.getClass().getSimpleName(), e);
            }
        }
        return target;
    }

    /**
     * Commits any remaining documents in the cache to the index.
     * This method ensures all pending documents are processed.
     */
    @Override
    public void commit() {
        synchronized (docList) {
            if (!docList.isEmpty()) {
                final IndexingHelper indexingHelper = ComponentUtil.getIndexingHelper();
                final SearchEngineClient searchEngineClient = ComponentUtil.getSearchEngineClient();
                sendDocuments(indexingHelper, searchEngineClient);
            }
        }
    }

    /**
     * Sends the cached documents. The cache is shared by all data configurations of a job, so a failure
     * of the request is not a failure of the document that filled it. The failure URLs of rejected
     * documents are therefore stored here, for each of them.
     *
     * @param indexingHelper the indexing helper
     * @param searchEngineClient the search engine client
     * @throws BulkRejectedException if the search engine rejects documents
     * @throws IndexingFailureException if the request to send the documents fails
     */
    private void sendDocuments(final IndexingHelper indexingHelper, final SearchEngineClient searchEngineClient) {
        // kept for a failure: the request empties the list
        final List<Map<String, Object>> batch = docList.stream().toList();
        try {
            indexingHelper.sendDocuments(searchEngineClient, docList);
        } catch (final BulkRejectedException e) {
            storeFailureUrls(e);
            if (e.isEngineFailure()) {
                final List<RejectedDocument> rejected = e.getRejectedDocuments();
                if (rejected.isEmpty()) {
                    batch.forEach(doc -> keepFailure(getConfigId(doc), e));
                } else {
                    rejected.forEach(d -> keepFailure(Objects.toString(d.configId(), StringUtil.EMPTY), e));
                }
            }
            // still thrown: the data store counts it or stops the crawl, and a failed commit keeps the old documents
            throw e;
        } catch (final RuntimeException e) {
            // the data store may go on with the next document, so the failure is kept for the end of the crawl
            batch.forEach(doc -> keepFailure(getConfigId(doc), e));
            throw new IndexingFailureException("Failed to send documents to the search engine.", e);
        }
    }

    private String getConfigId(final Map<String, Object> dataMap) {
        return Objects.toString(dataMap.get(ComponentUtil.getFessConfig().getIndexFieldConfigId()), StringUtil.EMPTY);
    }

    private void keepFailure(final String configId, final Throwable t) {
        failureMap.putIfAbsent(configId, t);
    }

    @Override
    public Throwable getFailure() {
        return failureMap.values().stream().findFirst().orElse(null);
    }

    @Override
    public Throwable getFailure(final String configId) {
        return failureMap.get(Objects.toString(configId, StringUtil.EMPTY));
    }

    /**
     * Stores a failure URL for each rejected document, under its own URL and crawling configuration,
     * and marks the exception so that {@link FailureUrlService} stores nothing else for it. If one of them
     * cannot be stored, the exception is left unmarked and the caller records it as any other failure.
     *
     * @param e the exception that has the rejected documents
     */
    protected void storeFailureUrls(final BulkRejectedException e) {
        final List<RejectedDocument> rejectedDocuments = e.getRejectedDocuments();
        if (rejectedDocuments.isEmpty() || rejectedDocuments.stream().anyMatch(d -> d.url() == null)) {
            return;
        }
        try {
            final FailureUrlService failureUrlService = ComponentUtil.getComponent(FailureUrlService.class);
            final CrawlingConfigHelper crawlingConfigHelper = ComponentUtil.getCrawlingConfigHelper();
            for (final RejectedDocument document : rejectedDocuments) {
                failureUrlService.store(crawlingConfigHelper.getCrawlingConfig(document.configId()),
                        SearchEngineClientException.class.getCanonicalName(), document.url(),
                        new SearchEngineClientException("Failed to index a document: " + document.reason()));
            }
            e.setRecorded();
        } catch (final Exception ex) {
            logger.warn("Failed to store the failure URLs of {} rejected documents.", rejectedDocuments.size(), ex);
        }
    }

    /**
     * Adds click count information to the document.
     *
     * @param doc the document to update
     * @param url the URL to get click count for
     * @param clickCountField the field name to store click count
     */
    protected void addClickCountField(final Map<String, Object> doc, final String url, final String clickCountField) {
        final SearchLogHelper searchLogHelper = ComponentUtil.getSearchLogHelper();
        final int count = searchLogHelper.getClickCount(url);
        doc.put(clickCountField, count);
        if (logger.isDebugEnabled()) {
            logger.debug("Updated click count: count={}, url={}", count, url);
        }
    }

    /**
     * Adds favorite count information to the document.
     *
     * @param doc the document to update
     * @param url the URL to get favorite count for
     * @param favoriteCountField the field name to store favorite count
     */
    protected void addFavoriteCountField(final Map<String, Object> doc, final String url, final String favoriteCountField) {
        final SearchLogHelper searchLogHelper = ComponentUtil.getSearchLogHelper();
        final long count = searchLogHelper.getFavoriteCount(url);
        doc.put(favoriteCountField, count);
        if (logger.isDebugEnabled()) {
            logger.debug("Updated favorite count: count={}, url={}", count, url);
        }
    }

    /**
     * Returns the total number of documents processed.
     *
     * @return the number of documents processed
     */
    @Override
    public long getDocumentSize() {
        return documentSize.get();
    }

    /**
     * Returns the total execution time for all operations.
     *
     * @return the total execution time in milliseconds
     */
    @Override
    public long getExecuteTime() {
        return executeTime;
    }

}
