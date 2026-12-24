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
package org.codelibs.fess.llm;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.apache.logging.log4j.Level;
import org.codelibs.fess.exception.ClientDisconnectedException;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

/**
 * Tests that the AI summary needs an available LLM client but not {@code rag.chat.enabled}, and that the chat is unchanged.
 */
public class LlmClientManagerSummaryTest extends UnitFessTestCase {

    private boolean chatEnabled;

    private boolean summaryEnabled;

    private String llmType = "test";

    private boolean clientAvailable = true;

    private final CountingClient client = new CountingClient();

    private LlmClientManager manager() {
        final LlmClientManager manager = new LlmClientManager() {
            @Override
            protected String getLlmType() {
                return llmType;
            }

            @Override
            protected boolean isRagChatEnabled() {
                return chatEnabled;
            }
        };
        manager.register(client);
        return manager;
    }

    @Override
    protected void setUp(final org.junit.jupiter.api.TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isRagSummaryEnabled() {
                return summaryEnabled;
            }
        });
    }

    @Test
    public void test_summaryIsAvailableWithoutTheChat() {
        chatEnabled = false;
        final LlmClientManager manager = manager();
        assertTrue(manager.availableForSummary());
        assertFalse(manager.available(), "the chat stays unavailable");
        try {
            manager.getAvailableClient();
            fail("the chat path must still require rag.chat.enabled");
        } catch (final LlmException e) {
            // expected
        }
        assertNotNull(manager.getAvailableClient(false));
    }

    @Test
    public void test_chatBehaviourIsUnchanged() {
        chatEnabled = true;
        final LlmClientManager manager = manager();
        assertTrue(manager.available());
        assertTrue(manager.availableForSummary());
        assertNotNull(manager.getAvailableClient());
    }

    @Test
    public void test_summaryNeedsAnAvailableClientOfAConfiguredType() {
        final LlmClientManager manager = manager();
        clientAvailable = false;
        assertFalse(manager.availableForSummary());
        clientAvailable = true;
        llmType = "none";
        assertFalse(manager.availableForSummary());
        llmType = "other";
        assertFalse(manager.availableForSummary(), "no client is registered for the type");
    }

    @Test
    public void test_availabilityCheckRuns_onlyWhenTheChatOrTheSummaryIsOn() {
        chatEnabled = false;
        summaryEnabled = false;
        client.startAvailabilityCheck();
        assertEquals(0, client.checks);

        summaryEnabled = true;
        client.startAvailabilityCheck();
        try {
            assertEquals(1, client.checks);
            // the result is cached: no probe per request
            assertTrue(client.isAvailable());
            assertTrue(client.isAvailable());
            assertEquals(1, client.checks);
        } finally {
            client.destroy();
        }
    }

    @Test
    public void test_streamChatWithUsage_appliesThePromptTypeParamsOfTheClientBeforeTheCall() {
        final LlmClientManager manager = manager();
        final LlmChatRequest request = new LlmChatRequest().addUserMessage("q").setStream(true);
        manager.streamChatWithUsage(request, "summary", 0, (chunk, done) -> {});
        assertEquals("summary", client.promptType);
        assertEquals(Integer.valueOf(0), client.sent.getThinkingBudget(), "the plugin's summary default reaches the request that is sent");
        assertEquals(Double.valueOf(0.3), client.sent.getTemperature());
        assertEquals(Integer.valueOf(8192), client.sent.getMaxTokens(), "no cap: what the plugin set stays");
    }

    @Test
    public void test_streamChatWithUsage_capsTheMaxTokensAfterThePromptTypeParams() {
        final LlmClientManager manager = manager();
        manager.streamChatWithUsage(new LlmChatRequest(), "summary", 2048, (chunk, done) -> {});
        assertEquals(Integer.valueOf(2048), client.sent.getMaxTokens());

        manager.streamChatWithUsage(new LlmChatRequest(), "summary", 10000, (chunk, done) -> {});
        assertEquals(Integer.valueOf(8192), client.sent.getMaxTokens(), "a cap above the plugin's value does not raise it");
    }

    @Test
    public void test_streamChatWithUsage_withoutPromptTypeLeavesTheRequestAlone() {
        final LlmClientManager manager = manager();
        manager.streamChatWithUsage(new LlmChatRequest(), (chunk, done) -> {});
        assertNull(client.promptType);
        assertNull(client.sent.getThinkingBudget());
        assertNull(client.sent.getMaxTokens());
    }

    @Test
    public void test_streamChatWithUsage_passesOnAClientDisconnectWithoutWarning() {
        final LlmClientManager manager = manager();
        final ClientDisconnectedException disconnect = new ClientDisconnectedException();
        final LogCapturingAppender appender = LogCapturingAppender.attach(LlmClientManager.class);
        try {
            assertSame(disconnect, assertThrows(ClientDisconnectedException.class,
                    () -> manager.streamChatWithUsage(new LlmChatRequest(), (chunk, done) -> {
                        throw disconnect;
                    })));
            assertTrue(appender.eventsOnThisThreadAt(Level.WARN).isEmpty());
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_unavailableClient_isReportedAsServiceUnavailable() {
        chatEnabled = true;
        final LlmClientManager manager = manager();
        clientAvailable = false;
        final LlmException unavailable = assertThrows(LlmException.class, () -> manager.getAvailableClient());
        assertEquals(LlmException.ERROR_SERVICE_UNAVAILABLE, unavailable.getErrorCode());
        clientAvailable = true;
        llmType = "none";
        final LlmException notConfigured = assertThrows(LlmException.class, () -> manager.getAvailableClient());
        assertEquals(LlmException.ERROR_SERVICE_UNAVAILABLE, notConfigured.getErrorCode());
    }

    private class CountingClient extends AbstractLlmClientWaitingTest.TestLlmClient {
        int checks;

        String promptType;

        LlmChatRequest sent;

        @Override
        protected void applyPromptTypeParams(final LlmChatRequest request, final String promptType) {
            this.promptType = promptType;
            request.setTemperature(0.3).setMaxTokens(8192).setThinkingBudget(0);
        }

        @Override
        public void streamChat(final LlmChatRequest request, final LlmStreamCallback callback) {
            sent = request;
            callback.onChunk("", true);
        }

        @Override
        public String getName() {
            return "test";
        }

        @Override
        protected boolean checkAvailabilityNow() {
            checks++;
            return clientAvailable;
        }

        @Override
        protected boolean isRagChatEnabled() {
            return chatEnabled;
        }

        @Override
        protected int getAvailabilityCheckInterval() {
            return 3600;
        }
    }
}
