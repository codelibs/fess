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

import java.util.List;

import org.codelibs.curl.CurlException;
import org.codelibs.fesen.opensearch.OpenSearchStatusException;
import org.codelibs.fesen.opensearch.core.rest.RestStatus;
import org.codelibs.fess.crawler.exception.CrawlingAccessException;
import org.codelibs.fess.crawler.exception.OpenSearchAccessException;
import org.codelibs.fess.exception.SearchEngineUnavailableException;
import org.codelibs.fess.opensearch.client.BulkRejectedException;
import org.codelibs.fess.opensearch.client.SearchEngineClientException;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

public class EngineFailureUtilTest extends UnitFessTestCase {

    @Test
    public void test_isEngineFailure_failedRequests() {
        assertTrue(EngineFailureUtil.isEngineFailure(new CurlException("Connection reset")));
        assertTrue(EngineFailureUtil.isEngineFailure(new OpenSearchAccessException("Failed to insert")));
        assertTrue(EngineFailureUtil.isEngineFailure(new SearchEngineClientException("timeout")));
        assertTrue(EngineFailureUtil.isEngineFailure(new OpenSearchStatusException("unavailable", RestStatus.SERVICE_UNAVAILABLE, null)));
        assertTrue(EngineFailureUtil.isEngineFailure(
                new CrawlingAccessException("failed", new OpenSearchStatusException("blocked", RestStatus.FORBIDDEN, null))));
    }

    @Test
    public void test_isEngineFailure_closedIndex() {
        // a closed index is answered with a bad request, and only the message tells it apart
        final OpenSearchStatusException closed =
                new OpenSearchStatusException("OpenSearch exception [type=index_closed_exception]", RestStatus.BAD_REQUEST, null);
        assertTrue(EngineFailureUtil.isEngineFailure(
                new CrawlingAccessException("failed", new SearchEngineUnavailableException("The index to search is closed.", closed))));
        assertTrue(EngineFailureUtil.isEngineFailure(new OpenSearchAccessException("failed", closed)));
    }

    @Test
    public void test_isEngineFailure_problemsOfADocument() {
        assertFalse(EngineFailureUtil.isEngineFailure(new CrawlingAccessException("404")));
        assertFalse(EngineFailureUtil.isEngineFailure(new IllegalStateException("parse error")));
        assertFalse(EngineFailureUtil.isEngineFailure(
                new CrawlingAccessException("duplicate", new OpenSearchStatusException("conflict", RestStatus.CONFLICT, null))));
        assertFalse(EngineFailureUtil.isEngineFailure(
                new OpenSearchAccessException("bad", new OpenSearchStatusException("too long", RestStatus.BAD_REQUEST, null))));
        assertFalse(EngineFailureUtil.isEngineFailure(new BulkRejectedException("rejected", List.of())));
    }

    @Test
    public void test_isEngineFailure_rejectionByTheEngine() {
        assertTrue(EngineFailureUtil.isEngineFailure(new BulkRejectedException("rejected", List.of(), true)));
    }
}
