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

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;

import org.codelibs.curl.Curl;
import org.codelibs.curl.CurlException;
import org.codelibs.curl.CurlRequest;
import org.codelibs.curl.CurlResponse;
import org.codelibs.curl.io.ContentCache;
import org.codelibs.fess.helper.CurlHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

/**
 * Tests that {@link SearchEngineClient#reindex(String, String, boolean)} waits for a reindex by polling its task,
 * and answers true only for one that copied without a failure.
 */
public class SearchEngineClientReindexTest extends UnitFessTestCase {

    private static final String START = "POST /_reindex wait_for_completion=";

    private static final String GET_TASK = "GET /_tasks/node1:42";

    private static final String DELETE_RESULT = "DELETE /.tasks/_doc/node1:42";

    private static final String RUNNING = "{\"completed\":false,\"task\":{}}";

    private static final String SUCCEEDED = completed("\"timed_out\":false,\"failures\":[]");

    private final List<String> requests = new ArrayList<>();

    private final Deque<Supplier<CurlResponse>> taskAnswers = new ArrayDeque<>();

    private Supplier<CurlResponse> startAnswer;

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getIndexReindexSize() {
                return "100";
            }

            @Override
            public String getIndexReindexRefresh() {
                return "false";
            }

            @Override
            public String getIndexReindexRequestsPerSecond() {
                return "";
            }

            @Override
            public String getIndexReindexScroll() {
                return "5m";
            }

            @Override
            public String getIndexReindexMaxDocs() {
                return "";
            }
        });
        startAnswer = () -> answer(200, "{\"task\":\"node1:42\"}");
        ComponentUtil.register(new CurlHelper() {
            @Override
            public CurlRequest post(final String path) {
                return new CurlRequest(Curl.Method.POST, "http://localhost:9200") {
                    private String waitForCompletion;

                    @Override
                    public CurlRequest param(final String key, final String value) {
                        if ("wait_for_completion".equals(key)) {
                            waitForCompletion = value;
                        }
                        return this;
                    }

                    @Override
                    public CurlResponse execute() {
                        requests.add("POST " + path + " wait_for_completion=" + waitForCompletion);
                        return startAnswer.get();
                    }
                };
            }

            @Override
            public CurlRequest get(final String path) {
                return new CurlRequest(Curl.Method.GET, "http://localhost:9200") {
                    @Override
                    public CurlResponse execute() {
                        requests.add("GET " + path);
                        // the last answer repeats
                        return (taskAnswers.size() > 1 ? taskAnswers.poll() : taskAnswers.peek()).get();
                    }
                };
            }

            @Override
            public CurlRequest delete(final String path) {
                return new CurlRequest(Curl.Method.DELETE, "http://localhost:9200") {
                    @Override
                    public CurlResponse execute() {
                        requests.add("DELETE " + path);
                        return answer(200, "{}");
                    }
                };
            }
        }, "curlHelper");
    }

    @Override
    protected void tearDown(final TestInfo testInfo) throws Exception {
        ComponentUtil.setFessConfig(null);
        super.tearDown(testInfo);
    }

    @Test
    public void test_reindex_pollsTheTaskUntilItIsCompleted() {
        taskAnswers.add(() -> answer(200, RUNNING));
        taskAnswers.add(() -> answer(200, SUCCEEDED));

        assertTrue(new SearchEngineClient().reindex("from", "to", true));
        assertEquals(List.of(START + "false", GET_TASK, GET_TASK, DELETE_RESULT), requests);
    }

    @Test
    public void test_reindex_withoutWaitingDoesNotPoll() {
        assertTrue(new SearchEngineClient().reindex("from", "to", false));
        assertEquals(List.of(START + "false"), requests);
    }

    @Test
    public void test_reindex_rejectedRequestIsNotPolled() {
        startAnswer = () -> answer(400, "{\"error\":{\"type\":\"action_request_validation_exception\"},\"status\":400}");

        assertFalse(new SearchEngineClient().reindex("from", "to", true));
        assertEquals(List.of(START + "false"), requests);
    }

    @Test
    public void test_reindex_completedTaskThatDidNotCopyEverythingIsFalse() {
        final List<String> results = List.of(//
                "{\"completed\":true,\"task\":{},\"error\":{\"type\":\"index_not_found_exception\"}}",
                completed("\"timed_out\":false,\"failures\":[{\"index\":\"to\",\"status\":400}]"),
                completed("\"timed_out\":true,\"failures\":[]"), //
                completed("\"timed_out\":false,\"failures\":[],\"canceled\":\"by user request\""), //
                "{\"completed\":true,\"task\":{}}");
        for (final String result : results) {
            requests.clear();
            taskAnswers.clear();
            taskAnswers.add(() -> answer(200, result));

            assertFalse(result, new SearchEngineClient().reindex("from", "to", true));
            assertEquals(result, List.of(START + "false", GET_TASK, DELETE_RESULT), requests);
        }
    }

    @Test
    public void test_reindex_lostTaskIsNotAskedForAgain() {
        taskAnswers.add(() -> answer(404, "{\"error\":{\"type\":\"resource_not_found_exception\"},\"status\":404}"));

        assertFalse(new SearchEngineClient().reindex("from", "to", true));
        assertEquals(List.of(START + "false", GET_TASK), requests);
    }

    @Test
    public void test_reindex_givesUpAfterConsecutiveFailedPolls() {
        for (final Supplier<CurlResponse> failure : List.<Supplier<CurlResponse>> of(unreachable(), () -> answer(503, "{}"))) {
            requests.clear();
            taskAnswers.clear();
            taskAnswers.add(failure);
            final SearchEngineClient client = new SearchEngineClient();
            client.maxReindexTaskPollFailures = 3;

            assertFalse(client.reindex("from", "to", true));
            assertEquals(List.of(START + "false", GET_TASK, GET_TASK, GET_TASK), requests);
        }
    }

    @Test
    public void test_reindex_failedPollsAreCountedAnewAfterASuccessfulOne() {
        taskAnswers.add(unreachable());
        taskAnswers.add(() -> answer(503, "{}"));
        taskAnswers.add(() -> answer(200, RUNNING));
        taskAnswers.add(unreachable());
        taskAnswers.add(() -> answer(429, "{}"));
        taskAnswers.add(() -> answer(200, SUCCEEDED));
        final SearchEngineClient client = new SearchEngineClient();
        client.maxReindexTaskPollFailures = 3;

        assertTrue(client.reindex("from", "to", true));
        assertEquals(List.of(START + "false", GET_TASK, GET_TASK, GET_TASK, GET_TASK, GET_TASK, GET_TASK, DELETE_RESULT), requests);
    }

    @Test
    public void test_reindex_interruptedWaitKeepsTheInterrupt() {
        taskAnswers.add(() -> answer(200, RUNNING));

        Thread.currentThread().interrupt();
        try {
            assertFalse(new SearchEngineClient().reindex("from", "to", true));
            assertTrue(Thread.currentThread().isInterrupted());
            assertEquals(List.of(START + "false"), requests);
        } finally {
            Thread.interrupted();
        }
    }

    private static Supplier<CurlResponse> unreachable() {
        return () -> {
            throw new CurlException("Failed to process a request.");
        };
    }

    private static String completed(final String response) {
        return "{\"completed\":true,\"task\":{},\"response\":{" + response + "}}";
    }

    private static CurlResponse answer(final int statusCode, final String body) {
        final CurlResponse response = new CurlResponse();
        response.setHttpStatusCode(statusCode);
        response.setEncoding("UTF-8");
        response.setContentCache(new ContentCache(body.getBytes(StandardCharsets.UTF_8)));
        return response;
    }
}
