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

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.fess.Constants;
import org.codelibs.fess.exception.ClientDisconnectedException;
import org.codelibs.fess.util.ComponentUtil;

/**
 * Manager class for coordinating LLM (Large Language Model) client operations.
 *
 * This class serves as the central coordinator for LLM operations in Fess.
 * It manages registered LLM clients and provides access to the configured
 * LLM provider based on the current configuration.
 */
public class LlmClientManager {

    private static final Logger logger = LogManager.getLogger(LlmClientManager.class);

    /** The list of registered LLM clients. */
    protected final List<LlmClient> clientList = new CopyOnWriteArrayList<>();

    /**
     * Default constructor.
     */
    public LlmClientManager() {
        // Default constructor
    }

    /**
     * Checks whether LLM chat functionality is available and configured.
     *
     * @return true if LLM chat is configured and available, false otherwise
     */
    public boolean available() {
        final String llmType = getLlmType();
        if (Constants.NONE.equals(llmType)) {
            if (logger.isTraceEnabled()) {
                logger.trace("[LLM] LLM not available. llmType=none");
            }
            return false;
        }
        if (!isRagChatEnabled()) {
            if (logger.isTraceEnabled()) {
                logger.trace("[LLM] LLM not available. ragChatEnabled=false");
            }
            return false;
        }
        final LlmClient client = getClient();
        final boolean isAvailable = client != null && client.isAvailable();
        if (logger.isTraceEnabled()) {
            logger.trace("[LLM] LLM availability check. llmType={}, clientFound={}, isAvailable={}", llmType, client != null, isAvailable);
        }
        return isAvailable;
    }

    /**
     * Checks whether an LLM client is configured and available for the AI summary. Unlike
     * {@link #available()} it does not depend on {@code rag.chat.enabled}: the summary is switched
     * on by {@code rag.summary.enabled}, so it works without exposing the chat.
     *
     * @return true if an LLM type other than none is configured and its client is available
     */
    public boolean availableForSummary() {
        if (Constants.NONE.equals(getLlmType())) {
            return false;
        }
        final LlmClient client = getClient();
        return client != null && client.isAvailable();
    }

    /**
     * Gets the LLM client instance for the configured LLM type.
     *
     * @return The LLM client instance, or null if not found
     */
    public LlmClient getClient() {
        final String llmType = getLlmType();
        final String name = llmType + "LlmClient";
        if (ComponentUtil.hasComponent(name)) {
            final LlmClient client = ComponentUtil.getComponent(name);
            if (logger.isTraceEnabled()) {
                logger.trace("[LLM] LlmClient found via DI. componentName={}, clientName={}, available={}", name, client.getName(),
                        client.isAvailable());
            }
            return client;
        }
        // Fallback: search registered clients
        for (final LlmClient client : clientList) {
            if (llmType.equals(client.getName())) {
                if (logger.isTraceEnabled()) {
                    logger.trace("[LLM] LlmClient found via registration. name={}", client.getName());
                }
                return client;
            }
        }
        logger.warn("[LLM] LlmClient not found. componentName={}", name);
        return null;
    }

    /**
     * Gets the configured LLM type from the system configuration.
     *
     * @return The LLM type string from configuration (e.g., "ollama", "openai", "gemini")
     */
    protected String getLlmType() {
        return ComponentUtil.getFessConfig().getSystemProperty("rag.llm.name", "ollama");
    }

    /**
     * Checks if RAG chat feature is enabled.
     *
     * @return true if RAG chat is enabled, false otherwise
     */
    protected boolean isRagChatEnabled() {
        return ComponentUtil.getFessConfig().isRagChatEnabled();
    }

    /**
     * Gets all registered LLM clients.
     *
     * @return Array of all registered LLM clients
     */
    public LlmClient[] getClients() {
        return clientList.toArray(new LlmClient[clientList.size()]);
    }

    /**
     * Registers an LLM client with this manager.
     *
     * @param client The LLM client to register
     */
    public void register(final LlmClient client) {
        if (logger.isDebugEnabled()) {
            logger.debug("Loaded LlmClient: {}", client.getClass().getSimpleName());
        }
        clientList.add(client);
    }

    /**
     * Performs a chat completion request using the configured LLM client.
     *
     * @param request the chat request
     * @return the chat response
     * @throws LlmException if LLM is not available or an error occurs
     */
    public LlmChatResponse chat(final LlmChatRequest request) {
        final long startTime = System.currentTimeMillis();
        final String llmType = getLlmType();
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Starting LLM chat request. llmType={}, messageCount={}", llmType, request.getMessages().size());
            for (final LlmMessage msg : request.getMessages()) {
                logger.debug("[LLM] message: role={}, content={}", msg.getRole(), msg.getContent());
            }
        }
        try {
            final LlmClient client = getAvailableClient();
            if (logger.isDebugEnabled()) {
                logger.debug("[LLM] Using LLM client. clientName={}", client.getName());
            }
            final LlmChatResponse response = client.chat(request);
            if (logger.isDebugEnabled()) {
                logger.debug("[LLM] LLM chat request completed. llmType={}", llmType);
            }
            return response;
        } catch (final LlmException e) {
            logger.warn("[LLM] Chat request failed. llmType={}, error={}, elapsedTime={}ms", llmType, e.getMessage(),
                    System.currentTimeMillis() - startTime);
            throw e;
        } catch (final Exception e) {
            logger.warn("[LLM] Chat request failed with unexpected error. llmType={}, error={}, elapsedTime={}ms", llmType, e.getMessage(),
                    System.currentTimeMillis() - startTime, e);
            throw new LlmException("LLM chat request failed", e);
        }
    }

    /**
     * Performs a streaming chat completion request using the configured LLM client.
     *
     * @param request the chat request
     * @param callback the callback to receive streaming chunks
     * @throws LlmException if LLM is not available or an error occurs
     */
    public void streamChat(final LlmChatRequest request, final LlmStreamCallback callback) {
        final long startTime = System.currentTimeMillis();
        final String llmType = getLlmType();
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Starting LLM streaming chat request. llmType={}, messageCount={}", llmType, request.getMessages().size());
            for (final LlmMessage msg : request.getMessages()) {
                logger.debug("[LLM] message: role={}, content={}", msg.getRole(), msg.getContent());
            }
        }
        try {
            final LlmClient client = getAvailableClient();
            if (logger.isDebugEnabled()) {
                logger.debug("[LLM] Using LLM client for streaming. clientName={}", client.getName());
            }
            client.streamChat(request, callback);
            if (logger.isDebugEnabled()) {
                logger.debug("[LLM] LLM streaming chat request completed. llmType={}", llmType);
            }
        } catch (final LlmException e) {
            logger.warn("[LLM] Stream chat request failed. llmType={}, error={}, elapsedTime={}ms", llmType, e.getMessage(),
                    System.currentTimeMillis() - startTime);
            throw e;
        } catch (final Exception e) {
            logger.warn("[LLM] Stream chat request failed with unexpected error. llmType={}, error={}, elapsedTime={}ms", llmType,
                    e.getMessage(), System.currentTimeMillis() - startTime, e);
            throw new LlmException("LLM streaming chat request failed", e);
        }
    }

    /**
     * Performs a streaming chat completion request like {@link #streamChat}, but through the
     * concurrency limit and the usage recording that the RAG calls of an {@link AbstractLlmClient}
     * go through: the call is counted, with the token usage the client reports, in the
     * {@link LlmUsageCollector} bound to the calling thread. A client that is not an
     * {@link AbstractLlmClient} is called as {@link #streamChat} does. It is the call of the AI summary,
     * so it does not require {@code rag.chat.enabled}.
     *
     * <p>When the client is an {@link AbstractLlmClient}, the request first gets the parameters of the
     * given prompt type (temperature, max tokens, thinking, and what the plugin adds), exactly as the
     * RAG chat gives them to its own requests. A request that is sent without them lets a thinking model
     * think by default.</p>
     *
     * @param request the chat request
     * @param promptType the prompt type whose parameters are applied (e.g. "summary"), or null to apply none
     * @param maxTokensCap the upper bound of the max tokens after the prompt type parameters are applied; 0 or less for none
     * @param callback the callback to receive streaming chunks
     * @throws LlmException if LLM is not available or an error occurs
     */
    public void streamChatWithUsage(final LlmChatRequest request, final String promptType, final int maxTokensCap,
            final LlmStreamCallback callback) {
        try {
            final LlmClient client = getAvailableClient(false);
            if (client instanceof final AbstractLlmClient abstractClient) {
                if (promptType != null) {
                    abstractClient.applyPromptTypeParams(request, promptType);
                }
                if (maxTokensCap > 0 && (request.getMaxTokens() == null || request.getMaxTokens() > maxTokensCap)) {
                    request.setMaxTokens(maxTokensCap);
                }
                abstractClient.streamChatWithConcurrencyControl(request, callback);
            } else {
                client.streamChat(request, callback);
            }
        } catch (final ClientDisconnectedException e) {
            // The callback stops the stream because the client is gone: not a failure of the LLM.
            throw e;
        } catch (final LlmException e) {
            logger.warn("[LLM] Stream chat request failed. llmType={}, error={}", getLlmType(), e.getMessage());
            throw e;
        } catch (final Exception e) {
            logger.warn("[LLM] Stream chat request failed with unexpected error. llmType={}, error={}", getLlmType(), e.getMessage(), e);
            throw new LlmException("LLM streaming chat request failed", e);
        }
    }

    /**
     * Performs a streaming chat completion request like {@link #streamChat}, through the concurrency limit
     * and the usage recording, without applying the parameters of a prompt type.
     *
     * @param request the chat request
     * @param callback the callback to receive streaming chunks
     * @throws LlmException if LLM is not available or an error occurs
     * @see #streamChatWithUsage(LlmChatRequest, String, int, LlmStreamCallback)
     */
    public void streamChatWithUsage(final LlmChatRequest request, final LlmStreamCallback callback) {
        streamChatWithUsage(request, null, 0, callback);
    }

    /**
     * Gets the available LLM client, performing a single lookup.
     *
     * @return the available LLM client
     * @throws LlmException if LLM client is not available
     */
    protected LlmClient getAvailableClient() {
        return getAvailableClient(true);
    }

    /**
     * Gets the available LLM client, performing a single lookup.
     *
     * @param requireChatEnabled true to require {@code rag.chat.enabled}, false for the AI summary, which does not
     * @return the available LLM client
     * @throws LlmException if LLM client is not available
     */
    protected LlmClient getAvailableClient(final boolean requireChatEnabled) {
        final String llmType = getLlmType();
        if (Constants.NONE.equals(llmType) || (requireChatEnabled && !isRagChatEnabled())) {
            throw new LlmException("LLM client is not available", LlmException.ERROR_SERVICE_UNAVAILABLE);
        }
        final LlmClient client = getClient();
        if (client == null || !client.isAvailable()) {
            throw new LlmException("LLM client is not available", LlmException.ERROR_SERVICE_UNAVAILABLE);
        }
        return client;
    }

    // RAG workflow delegation methods

    /**
     * Detects the intent of a user message using the configured LLM client.
     *
     * @param userMessage the user's message
     * @return the detected intent with extracted keywords
     * @throws LlmException if LLM is not available
     */
    public IntentDetectionResult detectIntent(final String userMessage) {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Delegating detectIntent. llmType={}", getLlmType());
        }
        return recordIntent(getAvailableClient().detectIntent(userMessage));
    }

    /**
     * Detects the intent of a user message with conversation history context.
     *
     * @param userMessage the user's message
     * @param history the conversation history for context
     * @return the detected intent with extracted keywords
     * @throws LlmException if LLM is not available
     */
    public IntentDetectionResult detectIntent(final String userMessage, final List<LlmMessage> history) {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Delegating detectIntent with history. llmType={}, historySize={}", getLlmType(),
                    history != null ? history.size() : 0);
        }
        return recordIntent(getAvailableClient().detectIntent(userMessage, history));
    }

    /**
     * Records the detected intent in the {@link LlmUsageCollector} bound to the current thread, if any.
     *
     * @param result the intent detection result (may be null)
     * @return the given result
     */
    protected IntentDetectionResult recordIntent(final IntentDetectionResult result) {
        final LlmUsageCollector usageCollector = LlmUsageCollector.current();
        if (usageCollector != null && result != null) {
            usageCollector.recordIntent(result.getIntent());
        }
        return result;
    }

    /**
     * Evaluates search results for relevance using the configured LLM client.
     *
     * @param userMessage the original user message
     * @param query the search query used
     * @param searchResults the search results to evaluate
     * @return evaluation result with relevant document IDs
     * @throws LlmException if LLM is not available
     */
    public RelevanceEvaluationResult evaluateResults(final String userMessage, final String query,
            final List<Map<String, Object>> searchResults) {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Delegating evaluateResults. llmType={}", getLlmType());
        }
        return getAvailableClient().evaluateResults(userMessage, query, searchResults);
    }

    /**
     * Generates an answer using document content (synchronous).
     *
     * @param userMessage the user's message
     * @param documents the documents with content
     * @param history the conversation history
     * @return the chat response
     * @throws LlmException if LLM is not available
     */
    public LlmChatResponse generateAnswer(final String userMessage, final List<Map<String, Object>> documents,
            final List<LlmMessage> history) {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Delegating generateAnswer. llmType={}", getLlmType());
        }
        return getAvailableClient().generateAnswer(userMessage, documents, history);
    }

    /**
     * Regenerates a search query when the previous query failed.
     *
     * @param userMessage the user's original message
     * @param failedQuery the query that failed
     * @param failureReason the reason for failure
     * @param history the conversation history
     * @return a new query string
     * @throws LlmException if LLM is not available
     */
    public String regenerateQuery(final String userMessage, final String failedQuery, final String failureReason,
            final List<LlmMessage> history) {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Delegating regenerateQuery. llmType={}", getLlmType());
        }
        return getAvailableClient().regenerateQuery(userMessage, failedQuery, failureReason, history);
    }

    /**
     * Generates an answer using document content (streaming).
     *
     * @param userMessage the user's message
     * @param documents the documents with content
     * @param history the conversation history
     * @param callback the streaming callback
     * @throws LlmException if LLM is not available
     */
    public void streamGenerateAnswer(final String userMessage, final List<Map<String, Object>> documents, final List<LlmMessage> history,
            final LlmStreamCallback callback) {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Delegating streamGenerateAnswer. llmType={}", getLlmType());
        }
        getAvailableClient().streamGenerateAnswer(userMessage, documents, history, callback);
    }

    /**
     * Generates a response asking user for clarification.
     *
     * @param userMessage the user's message
     * @param history the conversation history
     * @param callback the streaming callback
     * @throws LlmException if LLM is not available
     */
    public void generateUnclearIntentResponse(final String userMessage, final List<LlmMessage> history, final LlmStreamCallback callback) {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Delegating generateUnclearIntentResponse. llmType={}", getLlmType());
        }
        getAvailableClient().generateUnclearIntentResponse(userMessage, history, callback);
    }

    /**
     * Generates a response when no relevant documents are found.
     *
     * @param userMessage the user's message
     * @param history the conversation history
     * @param callback the streaming callback
     * @throws LlmException if LLM is not available
     */
    public void generateNoResultsResponse(final String userMessage, final List<LlmMessage> history, final LlmStreamCallback callback) {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Delegating generateNoResultsResponse. llmType={}", getLlmType());
        }
        getAvailableClient().generateNoResultsResponse(userMessage, history, callback);
    }

    /**
     * Generates a response when the specified document URL is not found.
     *
     * @param userMessage the user's message
     * @param documentUrl the URL that was not found
     * @param history the conversation history
     * @param callback the streaming callback
     * @throws LlmException if LLM is not available
     */
    public void generateDocumentNotFoundResponse(final String userMessage, final String documentUrl, final List<LlmMessage> history,
            final LlmStreamCallback callback) {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Delegating generateDocumentNotFoundResponse. llmType={}", getLlmType());
        }
        getAvailableClient().generateDocumentNotFoundResponse(userMessage, documentUrl, history, callback);
    }

    /**
     * Generates a summary of the specified documents.
     *
     * @param userMessage the user's message
     * @param documents the documents to summarize
     * @param history the conversation history
     * @param callback the streaming callback
     * @throws LlmException if LLM is not available
     */
    public void generateSummaryResponse(final String userMessage, final List<Map<String, Object>> documents, final List<LlmMessage> history,
            final LlmStreamCallback callback) {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Delegating generateSummaryResponse. llmType={}", getLlmType());
        }
        getAvailableClient().generateSummaryResponse(userMessage, documents, history, callback);
    }

    /**
     * Summarizes one part of a document that is too long for a single request.
     *
     * @param userMessage the user's request the summary has to serve
     * @param title the document title (may be null)
     * @param url the document URL (may be null)
     * @param partText the text of this part
     * @param partIndex the 1-based index of this part
     * @param partCount the total number of parts
     * @param maxChars the length, in characters, the summary is asked to stay within
     * @return the summary of this part
     * @throws LlmException if LLM is not available or the request fails
     */
    public String summarizeDocumentPart(final String userMessage, final String title, final String url, final String partText,
            final int partIndex, final int partCount, final int maxChars) {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Delegating summarizeDocumentPart. llmType={}, part={}/{}", getLlmType(), partIndex, partCount);
        }
        return getAvailableClient().summarizeDocumentPart(userMessage, title, url, partText, partIndex, partCount, maxChars);
    }

    /**
     * Gets the maximum number of characters of document text the configured LLM client accepts in
     * one summary request.
     *
     * @return the maximum characters
     * @throws LlmException if LLM is not available
     */
    public int getSummaryContextMaxChars() {
        return getAvailableClient().getSummaryContextMaxChars();
    }

    /**
     * Generates an FAQ answer using document content (streaming).
     *
     * @param userMessage the user's message
     * @param documents the documents with content
     * @param history the conversation history
     * @param callback the streaming callback
     * @throws LlmException if LLM is not available
     */
    public void generateFaqAnswerResponse(final String userMessage, final List<Map<String, Object>> documents,
            final List<LlmMessage> history, final LlmStreamCallback callback) {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Delegating generateFaqAnswerResponse. llmType={}", getLlmType());
        }
        getAvailableClient().generateFaqAnswerResponse(userMessage, documents, history, callback);
    }

    /**
     * Generates a direct answer without document search.
     *
     * @param userMessage the user's message
     * @param history the conversation history
     * @param callback the streaming callback
     * @throws LlmException if LLM is not available
     */
    public void generateDirectAnswer(final String userMessage, final List<LlmMessage> history, final LlmStreamCallback callback) {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Delegating generateDirectAnswer. llmType={}", getLlmType());
        }
        getAvailableClient().generateDirectAnswer(userMessage, history, callback);
    }
}
