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

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.logging.log4j.Level;
import org.codelibs.fess.exception.ClientDisconnectedException;
import org.codelibs.fess.llm.LlmClientManager;
import org.codelibs.fess.llm.LlmMessage;
import org.codelibs.fess.llm.LlmStreamCallback;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

/**
 * A client that closes the connection ends a streaming chat, but that is not a failure of the chat:
 * nothing is warned about and no error event is reported.
 */
public class ChatClientDisconnectTest extends UnitFessTestCase {

    private final ClientDisconnectedException disconnect = new ClientDisconnectedException();

    private final List<String> errors = new ArrayList<>();

    @Test
    public void test_streamChatEnhanced_disconnectIsNotReportedAsAnError() {
        final ChatClient client = new ChatClient();
        client.chatSessionManager = new ChatSessionManager();

        assertQuietDisconnect(() -> client.streamChatEnhanced(null, "hello", null, disconnectingAt(ChatPhaseCallback.PHASE_INTENT)));
    }

    @Test
    public void test_streamChatAboutDocument_disconnectIsNotReportedAsAnError() {
        ComponentUtil.register(new ChatContentFetcher() {
            @Override
            public List<Map<String, Object>> fetchContent(final ChatContentRequest request) {
                return List.of();
            }

            @Override
            public Optional<Map<String, Object>> fetchWholeDocument(final String docId) {
                return Optional.of(new java.util.HashMap<>(Map.of("doc_id", docId, "title", "t", "content", "short")));
            }
        }, "chatContentFetcher");
        final ChatClient client = new ChatClient();
        client.chatSessionManager = new ChatSessionManager();
        client.llmClientManager = new LlmClientManager() {
            @Override
            public int getSummaryContextMaxChars() {
                return 10000;
            }

            @Override
            public void generateSummaryResponse(final String userMessage, final List<Map<String, Object>> documents,
                    final List<LlmMessage> history, final LlmStreamCallback callback) {
                callback.onChunk("an answer", true);
            }
        };

        assertQuietDisconnect(() -> client.streamChatAboutDocument(null, "hello", null, "doc1", disconnectingAt(null)));
    }

    private void assertQuietDisconnect(final Runnable chat) {
        final LogCapturingAppender appender = LogCapturingAppender.attach(ChatClient.class);
        try {
            assertSame(disconnect, assertThrows(ClientDisconnectedException.class, chat::run));
            assertEquals(List.of(), errors);
            assertEquals(List.of(), appender.eventsOnThisThreadAt(Level.WARN));
            assertEquals(List.of(), appender.eventsOnThisThreadAt(Level.ERROR));
        } finally {
            appender.detach();
        }
    }

    /** A callback whose client is gone when the given phase starts, or, with null, at the first chunk. */
    private ChatPhaseCallback disconnectingAt(final String disconnectPhase) {
        return new ChatPhaseCallback() {
            @Override
            public void onPhaseStart(final String phase, final String message) {
                if (phase.equals(disconnectPhase)) {
                    throw disconnect;
                }
            }

            @Override
            public void onPhaseComplete(final String phase) {
            }

            @Override
            public void onChunk(final String content, final boolean done) {
                if (disconnectPhase == null) {
                    throw disconnect;
                }
            }

            @Override
            public void onError(final String phase, final String error) {
                errors.add(phase + "|" + error);
            }
        };
    }
}
