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
package org.codelibs.fess.chat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.codelibs.fess.helper.ChunkVectorHelper;
import org.codelibs.fess.helper.ViewHelper;
import org.codelibs.fess.llm.IntentDetectionResult;
import org.codelibs.fess.llm.LlmClientManager;
import org.codelibs.fess.llm.LlmMessage;
import org.codelibs.fess.llm.LlmStreamCallback;
import org.codelibs.fess.llm.RelevanceEvaluationResult;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class ChatClientWarningTest extends UnitFessTestCase {

    @Test
    public void test_intentResult_fallback_marker_isSet_by_factory() {
        final IntentDetectionResult fallback = IntentDetectionResult.fallbackSearch("hello");
        assertTrue("fallbackSearch() must mark the result as fallback", fallback.isFallback());
    }

    @Test
    public void test_streamChatEnhanced_unreadableIntentFallback_sendsNoTokenWarning() {
        // A reply that could not be read is not a token limit: the user must not be told it was.
        assertEquals(List.of(), streamWarnings(IntentDetectionResult.fallbackSearch("hello")));
    }

    @Test
    public void test_streamChatEnhanced_truncatedIntentFallback_sendsTokenWarning() {
        assertEquals(List.of("intent|reasoning_token_exhausted|search"),
                streamWarnings(IntentDetectionResult.truncatedFallbackSearch("hello")));
    }

    /** Runs one streaming chat with the given intent result and returns the warnings sent to the browser. */
    private List<String> streamWarnings(final IntentDetectionResult intentResult) {
        ComponentUtil.register(new ChunkVectorHelper(), ChunkVectorHelper.class.getCanonicalName());
        ComponentUtil.register(new ViewHelper() {
            @Override
            public String getUrlLink(final Map<String, Object> document) {
                return "view-helper-link";
            }
        }, "viewHelper");
        // mutable: the chat adds url_link to the documents it shows
        final List<Map<String, Object>> docs =
                List.of(new HashMap<>(Map.of("doc_id", "id1", "title", "t", "url", "http://example.com/id1")));
        ComponentUtil.register((ChatContentFetcher) request -> docs, "chatContentFetcher");

        final ChatClient client = new ChatClient() {
            @Override
            protected ChatSearchResult searchDocuments(final String query, final Map<String, String[]> fields,
                    final String[] extraQueries) {
                return new ChatSearchResult(docs, "query-id-1", 4242L);
            }
        };
        client.chatSessionManager = new ChatSessionManager();
        client.llmClientManager = new LlmClientManager() {
            @Override
            public IntentDetectionResult detectIntent(final String userMessage, final List<LlmMessage> history) {
                return intentResult;
            }

            @Override
            public RelevanceEvaluationResult evaluateResults(final String userMessage, final String query,
                    final List<Map<String, Object>> searchResults) {
                return RelevanceEvaluationResult.withRelevantDocs(List.of("id1"), List.of(1));
            }

            @Override
            public void streamGenerateAnswer(final String userMessage, final List<Map<String, Object>> documents,
                    final List<LlmMessage> history, final LlmStreamCallback callback) {
                callback.onChunk("an answer", true);
            }
        };

        final List<String> events = new ArrayList<>();
        final List<String> errors = new ArrayList<>();
        client.streamChatEnhanced(null, "hello", null, new ChatPhaseCallback() {
            @Override
            public void onPhaseStart(final String p, final String m) {
            }

            @Override
            public void onPhaseComplete(final String p) {
            }

            @Override
            public void onChunk(final String c, final boolean d) {
            }

            @Override
            public void onError(final String p, final String e) {
                errors.add(p + "|" + e);
            }

            @Override
            public void onWarning(final String phase, final String code, final String detail) {
                events.add(phase + "|" + code + "|" + detail);
            }
        });
        assertEquals("the chat itself must run to the end", List.of(), errors);
        return events;
    }

    @Test
    public void test_callback_records_warning_event() {
        final List<String> events = new ArrayList<>();
        final ChatPhaseCallback cb = new ChatPhaseCallback() {
            @Override
            public void onPhaseStart(final String p, final String m) {
            }

            @Override
            public void onPhaseComplete(final String p) {
            }

            @Override
            public void onChunk(final String c, final boolean d) {
            }

            @Override
            public void onError(final String p, final String e) {
            }

            @Override
            public void onWarning(final String phase, final String code, final String detail) {
                events.add(phase + "|" + code + "|" + detail);
            }
        };
        cb.onWarning(ChatPhaseCallback.PHASE_INTENT, "reasoning_token_exhausted", "search");
        assertEquals(1, events.size());
        assertEquals("intent|reasoning_token_exhausted|search", events.get(0));
    }
}
