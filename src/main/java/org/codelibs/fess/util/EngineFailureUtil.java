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
package org.codelibs.fess.util;

import org.apache.commons.lang3.exception.ExceptionUtils;
import org.codelibs.curl.CurlException;
import org.codelibs.fesen.opensearch.OpenSearchException;
import org.codelibs.fesen.opensearch.core.rest.RestStatus;
import org.codelibs.fess.crawler.exception.OpenSearchAccessException;
import org.codelibs.fess.exception.SearchEngineUnavailableException;
import org.codelibs.fess.opensearch.client.BulkRejectedException;
import org.codelibs.fess.opensearch.client.SearchEngineClientException;

/**
 * Tells a failed request to the search engine from a problem of a document.
 */
public final class EngineFailureUtil {

    private EngineFailureUtil() {
    }

    /**
     * Checks whether the status of an answer of the search engine is a failure of the request. A bad request is
     * the fault of the document that was sent, and a conflict says that the document is already there.
     *
     * @param status the status of the answer
     * @return true if the search engine failed to do what was asked
     */
    public static boolean isEngineFailure(final RestStatus status) {
        return status != RestStatus.BAD_REQUEST && status != RestStatus.CONFLICT;
    }

    /**
     * Checks whether the throwable is, or is caused by, a failed request to the search engine. The first cause
     * that carries the answer of the search engine decides.
     *
     * @param t the throwable
     * @return true if a request to the search engine failed
     */
    public static boolean isEngineFailure(final Throwable t) {
        boolean failure = false;
        for (final Throwable cause : ExceptionUtils.getThrowableList(t)) {
            if (cause instanceof final BulkRejectedException e) {
                return e.isEngineFailure();
            }
            if (cause instanceof SearchEngineUnavailableException) {
                // a closed index is answered with a bad request, but no document is at fault
                return true;
            }
            if (cause instanceof final OpenSearchException e) {
                return isEngineFailure(e.status());
            }
            if (cause instanceof OpenSearchAccessException || cause instanceof SearchEngineClientException
                    || cause instanceof CurlException) {
                failure = true;
            }
        }
        return failure;
    }
}
