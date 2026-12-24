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

/**
 * Exception thrown when the search engine rejects documents in a bulk request.
 * It tells which documents were rejected, so that the failures can be recorded for them and not for
 * whatever the caller was working on when the request was sent.
 */
public class BulkRejectedException extends SearchEngineClientException {

    private static final long serialVersionUID = 1L;

    /** The rejected documents. */
    private final transient List<RejectedDocument> rejectedDocuments;

    /** Whether the search engine, not the documents, is the cause of a rejection. */
    private final boolean engineFailure;

    /** Whether a failure URL has been stored for each of the rejected documents. */
    private volatile boolean recorded;

    /**
     * Constructs a new BulkRejectedException.
     *
     * @param message the detail message explaining the exception
     * @param rejectedDocuments the rejected documents, empty if they could not be identified
     */
    public BulkRejectedException(final String message, final List<RejectedDocument> rejectedDocuments) {
        this(message, rejectedDocuments, false);
    }

    /**
     * Constructs a new BulkRejectedException.
     *
     * @param message the detail message explaining the exception
     * @param rejectedDocuments the rejected documents, empty if they could not be identified
     * @param engineFailure true if the search engine could not index a document that may be fine
     */
    public BulkRejectedException(final String message, final List<RejectedDocument> rejectedDocuments, final boolean engineFailure) {
        super(message);
        this.rejectedDocuments = rejectedDocuments;
        this.engineFailure = engineFailure;
    }

    /**
     * Checks whether the search engine could not index a document that may be fine, for example because a shard was
     * not available or a write was blocked.
     *
     * @return true if at least one document was rejected for such a reason
     */
    public boolean isEngineFailure() {
        return engineFailure;
    }

    /**
     * Gets the rejected documents.
     *
     * @return the rejected documents, empty if they could not be identified
     */
    public List<RejectedDocument> getRejectedDocuments() {
        return rejectedDocuments;
    }

    /**
     * Tells that a failure URL has been stored for each of the rejected documents.
     */
    public void setRecorded() {
        recorded = true;
    }

    /**
     * Checks whether a failure URL has been stored for each of the rejected documents.
     * fess-ds-git looks this method up by name, so it must not be renamed.
     *
     * @return true if this failure needs no other failure URL
     */
    public boolean isRecorded() {
        return recorded;
    }

    /**
     * A document that the search engine rejected. It has no document content.
     *
     * @param url the URL of the document, or null if it has none
     * @param configId the ID of the crawling configuration of the document
     * @param reason the status, the error type and the reason of the rejection
     */
    public record RejectedDocument(String url, String configId, String reason) {
    }
}
