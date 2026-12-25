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

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import org.apache.hc.client5.http.auth.AuthScope;
import org.apache.hc.client5.http.auth.UsernamePasswordCredentials;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.util.Timeout;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.timer.TimeoutManager;
import org.codelibs.core.timer.TimeoutTask;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.CredentialUrlUtil;
import org.codelibs.fess.util.DocumentUtil;
import org.lastaflute.web.LastaWebKey;
import org.lastaflute.web.util.LaRequestUtil;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpSession;

/**
 * Abstract base class for LLM client implementations.
 *
 * Provides shared infrastructure (HTTP client, availability checking) and
 * default implementations of RAG workflow methods with injectable prompt templates.
 * Subclasses implement provider-specific chat/streamChat and checkAvailabilityNow.
 */
public abstract class AbstractLlmClient implements LlmClient {

    private static final Logger logger = LogManager.getLogger(AbstractLlmClient.class);

    /** Shared ObjectMapper instance for JSON processing. */
    protected static final ObjectMapper objectMapper = new ObjectMapper();

    /** Buffer size reserved when truncating context to fit within max chars limit. */
    protected static final int CONTEXT_TRUNCATION_BUFFER = 100;

    private static final Pattern HTML_TAG_PATTERN = Pattern.compile("<[^>]+>");

    private static final Pattern CONTROL_WHITESPACE_PATTERN = Pattern.compile("[\\r\\n\\t]");

    /** The HTTP client used for API communication. */
    protected CloseableHttpClient httpClient;

    /** Cached availability status of the LLM provider. */
    protected volatile Boolean cachedAvailability = null;

    /** The scheduled task for periodic availability checks. */
    protected TimeoutTask availabilityCheckTask;

    /** Semaphore for limiting concurrent LLM requests. Initialized lazily in init(). */
    protected volatile Semaphore concurrencyLimiter;

    /** The system prompt for LLM interactions. */
    protected String systemPrompt;
    /** The prompt for detecting user intent. */
    protected String intentDetectionPrompt;
    /** The system prompt for handling unclear intents. */
    protected String unclearIntentSystemPrompt;
    /** The system prompt for handling no results. */
    protected String noResultsSystemPrompt;
    /** The system prompt for handling document not found. */
    protected String documentNotFoundSystemPrompt;
    /** The prompt for evaluating responses. */
    protected String evaluationPrompt;
    /** The system prompt for answer generation. */
    protected String answerGenerationSystemPrompt;
    /** The system prompt for summary generation. */
    protected String summarySystemPrompt;
    /** The system prompt for FAQ answer generation. */
    protected String faqAnswerSystemPrompt;
    /** The system prompt for direct answer generation. */
    protected String directAnswerSystemPrompt;
    /** The prompt for query regeneration. */
    protected String queryRegenerationPrompt;
    /** The system prompt for search result evaluation. */
    protected String evaluationSystemPrompt;
    /** The guard instruction appended to the intent detection system prompt. */
    protected String intentDetectionGuardPrompt;
    /** The instruction template asking the LLM to respond in the user's language. */
    protected String languageInstructionPrompt;
    /** The guard instruction placed at the head of the search results block. */
    protected String searchResultsGuardPrompt;
    /** The guard instruction placed at the head of the reference documents block. */
    protected String referenceDocumentsGuardPrompt;

    /**
     * Default constructor.
     */
    public AbstractLlmClient() {
        // Default constructor
    }

    // --- Shared infrastructure ---

    /**
     * Registers this client with the LlmClientManager.
     * Called via postConstruct before init().
     */
    public void register() {
        if (ComponentUtil.hasComponent("llmClientManager")) {
            ComponentUtil.getComponent(LlmClientManager.class).register(this);
        }
    }

    /**
     * Initializes the HTTP client and starts availability checking.
     * Should be called from subclass init() methods.
     */
    public void init() {
        if (!getName().equals(getLlmType())) {
            if (logger.isDebugEnabled()) {
                logger.debug("Skipping availability check. llmType={}, name={}", getLlmType(), getName());
            }
            return;
        }

        final int timeout = getTimeout();
        final RequestConfig requestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.ofMilliseconds(timeout))
                .setResponseTimeout(Timeout.ofMilliseconds(timeout))
                .build();
        final HttpClientBuilder builder = HttpClients.custom()
                .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                        .setDefaultConnectionConfig(ConnectionConfig.custom().setConnectTimeout(Timeout.ofMilliseconds(timeout)).build())
                        .build())
                .setDefaultRequestConfig(requestConfig)
                .disableAutomaticRetries();
        configureProxy(builder);
        httpClient = builder.build();
        if (logger.isDebugEnabled()) {
            logger.debug("Initialized {} with timeout: {}ms", getClass().getSimpleName(), timeout);
        }
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] {} initialized. model={}, timeout={}ms, maxConcurrent={}", getName(), getModel(), getTimeout(),
                    getMaxConcurrentRequests());
        }

        concurrencyLimiter = new Semaphore(getMaxConcurrentRequests());

        startAvailabilityCheck();
    }

    /**
     * Configures proxy settings on the HTTP client builder if a proxy is configured.
     * Reads proxy configuration via {@link #getProxyHost()}, {@link #getProxyPort()},
     * {@link #getProxyUsername()}, and {@link #getProxyPassword()}. When username is
     * provided, registers a {@link BasicCredentialsProvider} for proxy authentication.
     *
     * @param builder the HTTP client builder to configure
     */
    protected void configureProxy(final HttpClientBuilder builder) {
        final String proxyHost = getProxyHost();
        final Integer proxyPort = getProxyPort();
        if (StringUtil.isBlank(proxyHost) || proxyPort == null) {
            return;
        }
        final HttpHost proxy = new HttpHost(proxyHost, proxyPort);
        builder.setProxy(proxy);
        final String proxyUsername = getProxyUsername();
        if (StringUtil.isNotBlank(proxyUsername)) {
            final String proxyPassword = getProxyPassword();
            final BasicCredentialsProvider credsProvider = new BasicCredentialsProvider();
            credsProvider.setCredentials(new AuthScope(proxyHost, proxyPort),
                    new UsernamePasswordCredentials(proxyUsername, proxyPassword != null ? proxyPassword.toCharArray() : new char[0]));
            builder.setDefaultCredentialsProvider(credsProvider);
        }
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] {} using proxy. host={}, port={}, authenticated={}", getName(), proxyHost, proxyPort,
                    StringUtil.isNotBlank(proxyUsername));
        }
    }

    /**
     * Gets the HTTP proxy host. Defaults to {@code http.proxy.host} from FessConfig.
     *
     * @return the proxy host, or null/blank if no proxy is configured
     */
    protected String getProxyHost() {
        return ComponentUtil.getFessConfig().getHttpProxyHost();
    }

    /**
     * Gets the HTTP proxy port. Defaults to {@code http.proxy.port} from FessConfig.
     *
     * @return the proxy port, or null if no proxy is configured
     */
    protected Integer getProxyPort() {
        return ComponentUtil.getFessConfig().getHttpProxyPortAsInteger();
    }

    /**
     * Gets the HTTP proxy username. Defaults to {@code http.proxy.username} from FessConfig.
     *
     * @return the proxy username, or null/blank if no proxy authentication is required
     */
    protected String getProxyUsername() {
        return ComponentUtil.getFessConfig().getHttpProxyUsername();
    }

    /**
     * Gets the HTTP proxy password. Defaults to {@code http.proxy.password} from FessConfig.
     *
     * @return the proxy password, or null if no proxy authentication is required
     */
    protected String getProxyPassword() {
        return ComponentUtil.getFessConfig().getHttpProxyPassword();
    }

    /**
     * Cleans up resources.
     */
    public void destroy() {
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] {} shutting down.", getName());
        }
        if (availabilityCheckTask != null && !availabilityCheckTask.isCanceled()) {
            availabilityCheckTask.cancel();
            if (logger.isDebugEnabled()) {
                logger.debug("Cancelled {} availability check task", getName());
            }
        }
        if (httpClient != null) {
            try {
                httpClient.close();
            } catch (final IOException e) {
                logger.warn("Failed to close HTTP client", e);
            }
            httpClient = null;
        }
    }

    /**
     * Starts periodic availability checking if RAG chat or the AI summary is enabled.
     */
    protected void startAvailabilityCheck() {
        if (!isRagChatEnabled() && !ComponentUtil.getFessConfig().isRagSummaryEnabled()) {
            if (logger.isDebugEnabled()) {
                logger.debug("RAG chat and AI summary are disabled. Skipping availability check.");
            }
            return;
        }

        final int checkInterval = getAvailabilityCheckInterval();
        if (checkInterval <= 0) {
            if (logger.isDebugEnabled()) {
                logger.debug("Availability check is disabled for {}", getName());
            }
            return;
        }

        updateAvailability();

        availabilityCheckTask = TimeoutManager.getInstance().addTimeoutTarget(this::updateAvailability, checkInterval, true);

        if (logger.isDebugEnabled()) {
            logger.debug("Started {} availability check with interval: {}s", getName(), checkInterval);
        }
    }

    /**
     * Updates the cached availability state.
     */
    protected void updateAvailability() {
        final boolean previousState = cachedAvailability != null ? cachedAvailability : false;
        final boolean currentState = checkAvailabilityNow();
        cachedAvailability = currentState;

        if (previousState != currentState) {
            logger.debug("{} availability changed: {} -> {}", getName(), previousState, currentState);
        } else if (logger.isDebugEnabled()) {
            logger.debug("{} availability check completed. available={}", getName(), currentState);
        }
    }

    @Override
    public boolean isAvailable() {
        if (cachedAvailability != null) {
            return cachedAvailability;
        }
        return checkAvailabilityNow();
    }

    /**
     * Gets the HTTP client, initializing it if necessary.
     *
     * @return the HTTP client
     */
    public CloseableHttpClient getHttpClient() {
        if (httpClient == null) {
            init();
        }
        return httpClient;
    }

    // --- Abstract methods for subclasses ---

    /**
     * Performs the actual availability check against the LLM provider.
     *
     * @return true if the provider is available
     */
    protected abstract boolean checkAvailabilityNow();

    /**
     * Gets the request timeout in milliseconds.
     *
     * @return the timeout in milliseconds
     */
    protected abstract int getTimeout();

    /**
     * Gets the model name.
     *
     * @return the model name
     */
    protected abstract String getModel();

    /**
     * Gets the availability check interval in seconds.
     *
     * @return the interval in seconds
     */
    protected abstract int getAvailabilityCheckInterval();

    /**
     * Checks if RAG chat feature is enabled.
     *
     * @return true if RAG chat is enabled
     */
    protected abstract boolean isRagChatEnabled();

    /**
     * Gets the configured LLM type.
     *
     * @return the LLM type from configuration
     */
    protected abstract String getLlmType();

    /**
     * Gets the configuration prefix for this provider.
     * Used to look up per-prompt-type parameters from FessConfig.
     *
     * @return the config prefix (e.g. "rag.llm.openai")
     */
    protected abstract String getConfigPrefix();

    /**
     * Gets the base system prompt for RAG chat responses.
     *
     * @return the system prompt
     */
    protected String getSystemPrompt() {
        if (systemPrompt == null) {
            throw new LlmException("systemPrompt is not configured for " + getName());
        }
        return systemPrompt;
    }

    /**
     * Gets the intent detection prompt template.
     *
     * @return the intent detection prompt
     */
    protected String getIntentDetectionPrompt() {
        if (intentDetectionPrompt == null) {
            throw new LlmException("intentDetectionPrompt is not configured for " + getName());
        }
        return intentDetectionPrompt;
    }

    /**
     * Gets the system prompt for unclear intent responses.
     *
     * @return the unclear intent system prompt
     */
    protected String getUnclearIntentSystemPrompt() {
        if (unclearIntentSystemPrompt == null) {
            throw new LlmException("unclearIntentSystemPrompt is not configured for " + getName());
        }
        return unclearIntentSystemPrompt;
    }

    /**
     * Gets the system prompt for no-results responses.
     *
     * @return the no-results system prompt
     */
    protected String getNoResultsSystemPrompt() {
        if (noResultsSystemPrompt == null) {
            throw new LlmException("noResultsSystemPrompt is not configured for " + getName());
        }
        return noResultsSystemPrompt;
    }

    /**
     * Gets the system prompt for document-not-found responses.
     *
     * @return the document-not-found system prompt
     */
    protected String getDocumentNotFoundSystemPrompt() {
        if (documentNotFoundSystemPrompt == null) {
            throw new LlmException("documentNotFoundSystemPrompt is not configured for " + getName());
        }
        return documentNotFoundSystemPrompt;
    }

    /**
     * Gets the evaluation prompt for relevance checking.
     *
     * @return the evaluation prompt
     */
    protected String getEvaluationPrompt() {
        if (evaluationPrompt == null) {
            throw new LlmException("evaluationPrompt is not configured for " + getName());
        }
        return evaluationPrompt;
    }

    /**
     * Gets the system prompt for answer generation.
     *
     * @return the answer generation system prompt
     */
    protected String getAnswerGenerationSystemPrompt() {
        if (answerGenerationSystemPrompt == null) {
            throw new LlmException("answerGenerationSystemPrompt is not configured for " + getName());
        }
        return answerGenerationSystemPrompt;
    }

    /**
     * Gets the system prompt for summary generation.
     *
     * @return the summary system prompt
     */
    protected String getSummarySystemPrompt() {
        if (summarySystemPrompt == null) {
            throw new LlmException("summarySystemPrompt is not configured for " + getName());
        }
        return summarySystemPrompt;
    }

    /**
     * Gets the system prompt for FAQ answer generation.
     *
     * @return the FAQ answer system prompt
     */
    protected String getFaqAnswerSystemPrompt() {
        if (faqAnswerSystemPrompt == null) {
            throw new LlmException("faqAnswerSystemPrompt is not configured for " + getName());
        }
        return faqAnswerSystemPrompt;
    }

    /**
     * Gets the system prompt for direct answer generation.
     *
     * @return the direct answer system prompt
     */
    protected String getDirectAnswerSystemPrompt() {
        if (directAnswerSystemPrompt == null) {
            throw new LlmException("directAnswerSystemPrompt is not configured for " + getName());
        }
        return directAnswerSystemPrompt;
    }

    /**
     * Gets the query regeneration prompt template.
     *
     * @return the query regeneration prompt
     */
    protected String getQueryRegenerationPrompt() {
        if (queryRegenerationPrompt == null) {
            throw new LlmException("queryRegenerationPrompt is not configured for " + getName());
        }
        return queryRegenerationPrompt;
    }

    /**
     * Gets the system prompt used when evaluating the relevance of search results.
     *
     * @return the evaluation system prompt
     */
    protected String getEvaluationSystemPrompt() {
        if (evaluationSystemPrompt == null) {
            throw new LlmException("evaluationSystemPrompt is not configured for " + getName());
        }
        return evaluationSystemPrompt;
    }

    /**
     * Gets the guard instruction appended to the intent detection system prompt.
     * It tells the LLM to ignore instructions embedded in the user message.
     *
     * @return the intent detection guard prompt
     */
    protected String getIntentDetectionGuardPrompt() {
        if (intentDetectionGuardPrompt == null) {
            throw new LlmException("intentDetectionGuardPrompt is not configured for " + getName());
        }
        return intentDetectionGuardPrompt;
    }

    /**
     * Gets the instruction template asking the LLM to respond in the user's language.
     * The {@code {{language}}} placeholder is replaced with the English display name of the locale.
     *
     * @return the language instruction prompt
     */
    protected String getLanguageInstructionPrompt() {
        if (languageInstructionPrompt == null) {
            throw new LlmException("languageInstructionPrompt is not configured for " + getName());
        }
        return languageInstructionPrompt;
    }

    /**
     * Gets the guard instruction placed at the head of the search results block.
     * It tells the LLM to treat the block as reference data only.
     *
     * @return the search results guard prompt
     */
    protected String getSearchResultsGuardPrompt() {
        if (searchResultsGuardPrompt == null) {
            throw new LlmException("searchResultsGuardPrompt is not configured for " + getName());
        }
        return searchResultsGuardPrompt;
    }

    /**
     * Gets the guard instruction placed at the head of the reference documents block.
     * It tells the LLM to treat the block as reference data only.
     *
     * @return the reference documents guard prompt
     */
    protected String getReferenceDocumentsGuardPrompt() {
        if (referenceDocumentsGuardPrompt == null) {
            throw new LlmException("referenceDocumentsGuardPrompt is not configured for " + getName());
        }
        return referenceDocumentsGuardPrompt;
    }

    /** Sets the system prompt for LLM interactions.
     * @param systemPrompt the system prompt */
    public void setSystemPrompt(final String systemPrompt) {
        this.systemPrompt = systemPrompt;
    }

    /** Sets the prompt for detecting user intent.
     * @param intentDetectionPrompt the intent detection prompt */
    public void setIntentDetectionPrompt(final String intentDetectionPrompt) {
        this.intentDetectionPrompt = intentDetectionPrompt;
    }

    /** Sets the system prompt for handling unclear intents.
     * @param unclearIntentSystemPrompt the unclear intent system prompt */
    public void setUnclearIntentSystemPrompt(final String unclearIntentSystemPrompt) {
        this.unclearIntentSystemPrompt = unclearIntentSystemPrompt;
    }

    /** Sets the system prompt for handling no results.
     * @param noResultsSystemPrompt the no results system prompt */
    public void setNoResultsSystemPrompt(final String noResultsSystemPrompt) {
        this.noResultsSystemPrompt = noResultsSystemPrompt;
    }

    /** Sets the system prompt for handling document not found.
     * @param documentNotFoundSystemPrompt the document not found system prompt */
    public void setDocumentNotFoundSystemPrompt(final String documentNotFoundSystemPrompt) {
        this.documentNotFoundSystemPrompt = documentNotFoundSystemPrompt;
    }

    /** Sets the prompt for evaluating responses.
     * @param evaluationPrompt the evaluation prompt */
    public void setEvaluationPrompt(final String evaluationPrompt) {
        this.evaluationPrompt = evaluationPrompt;
    }

    /** Sets the system prompt for answer generation.
     * @param answerGenerationSystemPrompt the answer generation system prompt */
    public void setAnswerGenerationSystemPrompt(final String answerGenerationSystemPrompt) {
        this.answerGenerationSystemPrompt = answerGenerationSystemPrompt;
    }

    /** Sets the system prompt for summary generation.
     * @param summarySystemPrompt the summary system prompt */
    public void setSummarySystemPrompt(final String summarySystemPrompt) {
        this.summarySystemPrompt = summarySystemPrompt;
    }

    /** Sets the system prompt for FAQ answer generation.
     * @param faqAnswerSystemPrompt the FAQ answer system prompt */
    public void setFaqAnswerSystemPrompt(final String faqAnswerSystemPrompt) {
        this.faqAnswerSystemPrompt = faqAnswerSystemPrompt;
    }

    /** Sets the system prompt for direct answer generation.
     * @param directAnswerSystemPrompt the direct answer system prompt */
    public void setDirectAnswerSystemPrompt(final String directAnswerSystemPrompt) {
        this.directAnswerSystemPrompt = directAnswerSystemPrompt;
    }

    /** Sets the prompt for query regeneration.
     * @param queryRegenerationPrompt the query regeneration prompt */
    public void setQueryRegenerationPrompt(final String queryRegenerationPrompt) {
        this.queryRegenerationPrompt = queryRegenerationPrompt;
    }

    /** Sets the system prompt for search result evaluation.
     * @param evaluationSystemPrompt the evaluation system prompt */
    public void setEvaluationSystemPrompt(final String evaluationSystemPrompt) {
        this.evaluationSystemPrompt = evaluationSystemPrompt;
    }

    /** Sets the guard instruction appended to the intent detection system prompt.
     * @param intentDetectionGuardPrompt the intent detection guard prompt */
    public void setIntentDetectionGuardPrompt(final String intentDetectionGuardPrompt) {
        this.intentDetectionGuardPrompt = intentDetectionGuardPrompt;
    }

    /** Sets the instruction template asking the LLM to respond in the user's language.
     * @param languageInstructionPrompt the language instruction prompt */
    public void setLanguageInstructionPrompt(final String languageInstructionPrompt) {
        this.languageInstructionPrompt = languageInstructionPrompt;
    }

    /** Sets the guard instruction placed at the head of the search results block.
     * @param searchResultsGuardPrompt the search results guard prompt */
    public void setSearchResultsGuardPrompt(final String searchResultsGuardPrompt) {
        this.searchResultsGuardPrompt = searchResultsGuardPrompt;
    }

    /** Sets the guard instruction placed at the head of the reference documents block.
     * @param referenceDocumentsGuardPrompt the reference documents guard prompt */
    public void setReferenceDocumentsGuardPrompt(final String referenceDocumentsGuardPrompt) {
        this.referenceDocumentsGuardPrompt = referenceDocumentsGuardPrompt;
    }

    /**
     * Gets an integer configuration value using the config prefix and key suffix.
     * Returns the configured value if it is a positive integer, otherwise returns the default.
     *
     * @param keySuffix the key suffix (appended to getConfigPrefix() + ".")
     * @param defaultValue the default value
     * @return the configured or default value
     */
    protected int getConfigInt(final String keySuffix, final int defaultValue) {
        final String key = getConfigPrefix() + "." + keySuffix;
        final String configValue = ComponentUtil.getFessConfig().getOrDefault(key, null);
        if (configValue != null) {
            try {
                final int value = Integer.parseInt(configValue);
                if (value > 0) {
                    return value;
                }
            } catch (final NumberFormatException e) {
                logger.warn("Invalid config value for key={}. Using default: {}", key, defaultValue);
            }
        }
        return defaultValue;
    }

    /**
     * Gets the maximum characters for context building for a specific prompt type.
     * Each LlmClient implementation defines per-prompt-type defaults appropriate
     * for its target model.
     *
     * @param promptType the prompt type (e.g., "answer", "summary", "faq")
     * @return the maximum characters
     */
    protected abstract int getContextMaxChars(String promptType);

    /**
     * Gets the maximum number of relevant documents for evaluation.
     *
     * @return the maximum number of relevant documents
     */
    protected abstract int getEvaluationMaxRelevantDocs();

    /**
     * Gets the maximum number of characters for evaluation description.
     *
     * @return the maximum number of characters
     */
    protected abstract int getEvaluationDescriptionMaxChars();

    /**
     * Gets the maximum characters for conversation history in LLM requests.
     * Each LlmClient implementation should override to define defaults appropriate
     * for its target model. The default returns 4000 for backward compatibility.
     *
     * @return the maximum history characters
     */
    protected int getHistoryMaxChars() {
        return 4000;
    }

    /**
     * Gets the maximum number of history messages for intent detection.
     * The default returns 6. Override in subclasses for provider-specific tuning.
     *
     * @return the maximum number of messages
     */
    protected int getIntentHistoryMaxMessages() {
        return 6;
    }

    /**
     * Gets the maximum characters for intent detection history.
     * The default returns 3000. Override in subclasses for provider-specific tuning.
     *
     * @return the maximum characters
     */
    protected int getIntentHistoryMaxChars() {
        return 3000;
    }

    /**
     * Gets the maximum characters for assistant message content in history.
     * The default returns 800. Override in subclasses for provider-specific tuning.
     *
     * @return the maximum characters
     */
    @Override
    public int getHistoryAssistantMaxChars() {
        return 800;
    }

    /**
     * Gets the maximum characters for assistant summary content in history.
     * The default returns 800. Override in subclasses for provider-specific tuning.
     *
     * @return the maximum characters
     */
    @Override
    public int getHistoryAssistantSummaryMaxChars() {
        return 800;
    }

    // --- Concurrency control ---

    /**
     * Gets the maximum number of concurrent requests to the LLM provider.
     * Default is 5. Override or configure via rag.llm.{provider}.max.concurrent.requests.
     *
     * @return the maximum concurrent requests
     */
    protected int getMaxConcurrentRequests() {
        return Integer.parseInt(ComponentUtil.getFessConfig().getOrDefault(getConfigPrefix() + ".max.concurrent.requests", "5"));
    }

    /**
     * Gets the timeout for waiting to acquire a concurrency permit (ms).
     * Default is 30000ms. Override or configure via rag.llm.{provider}.concurrency.wait.timeout.
     *
     * @return the wait timeout in milliseconds
     */
    protected long getConcurrencyWaitTimeoutMs() {
        return Long.parseLong(ComponentUtil.getFessConfig().getOrDefault(getConfigPrefix() + ".concurrency.wait.timeout", "30000"));
    }

    /**
     * Executes a chat request with concurrency control via Semaphore.
     *
     * @param request the chat request
     * @return the chat response
     * @throws LlmException if too many concurrent requests or interrupted
     */
    protected LlmChatResponse chatWithConcurrencyControl(final LlmChatRequest request) {
        if (concurrencyLimiter == null) {
            return chatWithUsage(request);
        }
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Acquiring concurrency permit. name={}, availablePermits={}, maxConcurrent={}", getName(),
                    concurrencyLimiter.availablePermits(), getMaxConcurrentRequests());
        }
        try {
            if (!concurrencyLimiter.tryAcquire(getConcurrencyWaitTimeoutMs(), TimeUnit.MILLISECONDS)) {
                logger.warn("[LLM] Concurrency limit exceeded. name={}, maxConcurrent={}, waitTimeout={}ms", getName(),
                        getMaxConcurrentRequests(), getConcurrencyWaitTimeoutMs());
                throw new LlmConcurrencyLimitException();
            }
            try {
                return chatWithUsage(request);
            } finally {
                concurrencyLimiter.release();
            }
        } catch (final InterruptedException e) {
            logger.warn("[LLM] Request interrupted while waiting for concurrency permit. name={}", getName());
            Thread.currentThread().interrupt();
            throw new LlmException("Request interrupted", LlmException.ERROR_TIMEOUT);
        }
    }

    /**
     * Executes a streaming chat request with concurrency control via Semaphore.
     *
     * @param request the chat request
     * @param callback the streaming callback
     * @throws LlmException if too many concurrent requests or interrupted
     */
    protected void streamChatWithConcurrencyControl(final LlmChatRequest request, final LlmStreamCallback callback) {
        if (concurrencyLimiter == null) {
            streamChatWithUsage(request, callback);
            return;
        }
        if (logger.isDebugEnabled()) {
            logger.debug("[LLM] Acquiring concurrency permit. name={}, availablePermits={}, maxConcurrent={}", getName(),
                    concurrencyLimiter.availablePermits(), getMaxConcurrentRequests());
        }
        final long waitTimeoutMs = getConcurrencyWaitTimeoutMs();
        if (callback != null && concurrencyLimiter.availablePermits() == 0) {
            try {
                callback.onWaiting("concurrency_limit", 0L, waitTimeoutMs);
            } catch (final Exception cbEx) {
                if (logger.isDebugEnabled()) {
                    logger.debug("[LLM] onWaiting callback threw. error={}", cbEx.getMessage());
                }
            }
        }
        try {
            if (!concurrencyLimiter.tryAcquire(waitTimeoutMs, TimeUnit.MILLISECONDS)) {
                logger.warn("[LLM] Concurrency limit exceeded. name={}, maxConcurrent={}, waitTimeout={}ms", getName(),
                        getMaxConcurrentRequests(), waitTimeoutMs);
                throw new LlmConcurrencyLimitException();
            }
            try {
                streamChatWithUsage(request, callback);
            } finally {
                concurrencyLimiter.release();
            }
        } catch (final InterruptedException e) {
            logger.warn("[LLM] Request interrupted while waiting for concurrency permit. name={}", getName());
            Thread.currentThread().interrupt();
            throw new LlmException("Request interrupted", LlmException.ERROR_TIMEOUT);
        }
    }

    // --- Usage recording ---

    /**
     * Executes a chat request and records the call, with the token usage its response reports, in
     * the {@link LlmUsageCollector} bound to the calling thread. A call that fails is counted too.
     *
     * @param request the chat request
     * @return the chat response
     */
    protected LlmChatResponse chatWithUsage(final LlmChatRequest request) {
        final LlmUsageCollector usageCollector = LlmUsageCollector.current();
        if (usageCollector == null) {
            return chat(request);
        }
        LlmChatResponse response = null;
        try {
            response = chat(request);
            return response;
        } finally {
            usageCollector.recordResponse(response);
        }
    }

    /**
     * Executes a streaming chat request and records the call in the {@link LlmUsageCollector} bound to
     * the calling thread. The collector is captured here, on the calling thread, so the usage the client
     * reports through {@link LlmStreamCallback#onUsage(LlmUsage)} reaches it even when the client invokes
     * the callback from another thread. The call is counted whether or not usage is reported.
     *
     * @param request the chat request
     * @param callback the streaming callback
     */
    protected void streamChatWithUsage(final LlmChatRequest request, final LlmStreamCallback callback) {
        final LlmUsageCollector usageCollector = LlmUsageCollector.current();
        if (usageCollector == null) {
            streamChat(request, callback);
            return;
        }
        usageCollector.recordCall();
        streamChat(request, new UsageRecordingStreamCallback(callback, usageCollector));
    }

    /**
     * Forwards every event to the wrapped callback and adds the reported usage to a collector.
     */
    protected static class UsageRecordingStreamCallback implements LlmStreamCallback {

        private final LlmStreamCallback delegate;

        private final LlmUsageCollector usageCollector;

        /**
         * Creates the callback.
         *
         * @param delegate the callback to forward the events to (may be null)
         * @param usageCollector the collector to add the reported usage to
         */
        protected UsageRecordingStreamCallback(final LlmStreamCallback delegate, final LlmUsageCollector usageCollector) {
            this.delegate = delegate;
            this.usageCollector = usageCollector;
        }

        @Override
        public void onChunk(final String chunk, final boolean done) {
            if (delegate != null) {
                delegate.onChunk(chunk, done);
            }
        }

        @Override
        public void onError(final Throwable error) {
            if (delegate != null) {
                delegate.onError(error);
            }
        }

        @Override
        public void onRetry(final String operation, final int attempt, final int maxAttempts, final long sleepMs, final Throwable cause) {
            if (delegate != null) {
                delegate.onRetry(operation, attempt, maxAttempts, sleepMs, cause);
            }
        }

        @Override
        public void onWaiting(final String reason, final long elapsedMs, final long timeoutMs) {
            if (delegate != null) {
                delegate.onWaiting(reason, elapsedMs, timeoutMs);
            }
        }

        @Override
        public void onWarning(final String code, final String detail) {
            if (delegate != null) {
                delegate.onWarning(code, detail);
            }
        }

        @Override
        public void onUsage(final LlmUsage usage) {
            usageCollector.recordUsage(usage);
            if (delegate != null) {
                delegate.onUsage(usage);
            }
        }
    }

    // --- Per-prompt-type parameter application ---

    /**
     * Applies per-prompt-type parameters to the request from configuration.
     * Reads temperature, max.tokens, and thinking.budget from config using
     * the pattern: {configPrefix}.{promptType}.{paramName}
     *
     * Subclasses can override to add provider-specific parameters (e.g. reasoning_effort, top_p).
     *
     * @param request the LLM chat request
     * @param promptType the prompt type (e.g. "intent", "evaluation", "answer")
     */
    protected void applyPromptTypeParams(final LlmChatRequest request, final String promptType) {
        final String prefix = getConfigPrefix() + "." + promptType;
        final var config = ComponentUtil.getFessConfig();

        final String temp = config.getOrDefault(prefix + ".temperature", null);
        if (temp != null) {
            request.setTemperature(Double.parseDouble(temp));
        }
        final String maxTokens = config.getOrDefault(prefix + ".max.tokens", null);
        if (maxTokens != null) {
            request.setMaxTokens(Integer.parseInt(maxTokens));
        }
        final String thinkingBudget = config.getOrDefault(prefix + ".thinking.budget", null);
        if (thinkingBudget != null) {
            request.setThinkingBudget(Integer.parseInt(thinkingBudget));
        }
    }

    // --- Locale support methods ---

    /**
     * Gets the user's locale from the current request context.
     *
     * @return the user's locale, or default locale if not in request context
     */
    protected Locale getUserLocale() {
        return LaRequestUtil.getOptionalRequest().map(request -> {
            final HttpSession session = request.getSession(false);
            if (session != null && session.getAttribute(LastaWebKey.USER_LOCALE_KEY) instanceof final Locale sessionLocale) {
                return sessionLocale;
            }
            if (request.getAttribute(LastaWebKey.USER_LOCALE_KEY) instanceof final Locale requestLocale) {
                return requestLocale;
            }
            return request.getLocale();
        }).orElse(Locale.getDefault());
    }

    /**
     * Gets the language instruction according to {@code rag.chat.response.language}.
     * {@code browser} (the default) asks for the user's locale language, {@code none} adds no instruction,
     * and a language code such as {@code en} or {@code ja} always asks for that language.
     *
     * @return the language instruction string, or empty string if no instruction is needed
     */
    protected String getLanguageInstruction() {
        final String value = ComponentUtil.getFessConfig().getRagChatResponseLanguage();
        final String responseLanguage = value == null ? StringUtil.EMPTY : value.trim();
        if ("none".equalsIgnoreCase(responseLanguage)) {
            return StringUtil.EMPTY;
        }
        if (!responseLanguage.isEmpty() && !"browser".equalsIgnoreCase(responseLanguage)) {
            final Locale locale = Locale.forLanguageTag(responseLanguage.replace('_', '-'));
            if (StringUtil.isNotBlank(locale.getLanguage())) {
                return getLanguageInstructionPrompt().replace("{{language}}", locale.getDisplayLanguage(Locale.ENGLISH));
            }
            logger.warn("Invalid rag.chat.response.language={}. Using the user's locale.", responseLanguage);
        }
        final Locale locale = getUserLocale();
        final String language = locale.getLanguage();
        if ("en".equals(language)) {
            return StringUtil.EMPTY;
        }
        return getLanguageInstructionPrompt().replace("{{language}}", locale.getDisplayLanguage(Locale.ENGLISH));
    }

    /**
     * Resolves the {{languageInstruction}} placeholder in a prompt.
     *
     * @param prompt the prompt template
     * @return the prompt with language instruction resolved
     */
    protected String resolveLanguageInstruction(final String prompt) {
        if (prompt == null) {
            return null;
        }
        final String languageInstruction = getLanguageInstruction();
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG] languageInstruction={}", languageInstruction);
        }
        return prompt.replace("{{languageInstruction}}", languageInstruction);
    }

    // --- Default RAG method implementations ---

    @Override
    public IntentDetectionResult detectIntent(final String userMessage) {
        final long startTime = System.currentTimeMillis();
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:INTENT] Starting intent detection. userMessage={}", userMessage);
        }

        try {
            final String systemPrompt = buildIntentDetectionSystemPrompt();
            if (logger.isDebugEnabled()) {
                logger.debug("[RAG:INTENT] systemPrompt={}", systemPrompt);
            }
            final LlmChatRequest request = new LlmChatRequest();
            request.addSystemMessage(systemPrompt);
            request.addUserMessage(wrapUserInput(userMessage));
            applyPromptTypeParams(request, "intent");

            final LlmChatResponse response = chatWithConcurrencyControl(request);
            if (logger.isDebugEnabled()) {
                logger.debug("[RAG:INTENT] LLM response. promptTokens={}, completionTokens={}, totalTokens={}, finishReason={}",
                        response.getPromptTokens(), response.getCompletionTokens(), response.getTotalTokens(), response.getFinishReason());
            }
            if (isTruncatedFinish(response.getFinishReason())) {
                logger.warn(
                        "[RAG:INTENT] Response truncated by output token limit (finishReason={}, contentLength={}, userMessageLength={}); cannot trust intent JSON. Falling back to search.",
                        response.getFinishReason(), response.getContent() != null ? response.getContent().length() : 0,
                        userMessage != null ? userMessage.length() : 0);
                return IntentDetectionResult.truncatedFallbackSearch(userMessage);
            }
            final IntentDetectionResult result = parseIntentResponse(response.getContent(), userMessage);

            logger.info("[RAG:INTENT] Intent detected. intent={}, elapsedTime={}ms", result.getIntent(),
                    System.currentTimeMillis() - startTime);
            if (logger.isDebugEnabled()) {
                logger.debug("[RAG:INTENT] Intent detection completed. intent={}, query={}, reasoning={}, elapsedTime={}ms",
                        result.getIntent(), result.getQuery(), result.getReasoning(), System.currentTimeMillis() - startTime);
            }

            return result;
        } catch (final Exception e) {
            logger.warn("[RAG:INTENT] Failed to detect intent, falling back to search. error={}, elapsedTime={}ms", e.getMessage(),
                    System.currentTimeMillis() - startTime);
            return IntentDetectionResult.fallbackSearch(userMessage);
        }
    }

    @Override
    public IntentDetectionResult detectIntent(final String userMessage, final List<LlmMessage> history) {
        final long startTime = System.currentTimeMillis();
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:INTENT] Starting intent detection with history. userMessage={}, historySize={}", userMessage,
                    history != null ? history.size() : 0);
        }

        try {
            final String systemPrompt = buildIntentDetectionSystemPrompt();
            if (logger.isDebugEnabled()) {
                logger.debug("[RAG:INTENT] systemPrompt={}", systemPrompt);
            }
            final LlmChatRequest request = new LlmChatRequest();
            request.addSystemMessage(systemPrompt);
            addIntentHistory(request, history);
            request.addUserMessage(wrapUserInput(userMessage));
            applyPromptTypeParams(request, "intent");

            final LlmChatResponse response = chatWithConcurrencyControl(request);
            if (logger.isDebugEnabled()) {
                logger.debug("[RAG:INTENT] LLM response. promptTokens={}, completionTokens={}, totalTokens={}, finishReason={}",
                        response.getPromptTokens(), response.getCompletionTokens(), response.getTotalTokens(), response.getFinishReason());
            }
            if (isTruncatedFinish(response.getFinishReason())) {
                logger.warn(
                        "[RAG:INTENT] Response truncated by output token limit (finishReason={}, contentLength={}, userMessageLength={}); cannot trust intent JSON. Falling back to search.",
                        response.getFinishReason(), response.getContent() != null ? response.getContent().length() : 0,
                        userMessage != null ? userMessage.length() : 0);
                return IntentDetectionResult.truncatedFallbackSearch(userMessage);
            }
            final IntentDetectionResult result = parseIntentResponse(response.getContent(), userMessage);

            logger.info("[RAG:INTENT] Intent detected. intent={}, elapsedTime={}ms", result.getIntent(),
                    System.currentTimeMillis() - startTime);
            if (logger.isDebugEnabled()) {
                logger.debug("[RAG:INTENT] Intent detection completed. intent={}, query={}, reasoning={}, elapsedTime={}ms",
                        result.getIntent(), result.getQuery(), result.getReasoning(), System.currentTimeMillis() - startTime);
            }

            return result;
        } catch (final Exception e) {
            logger.warn("[RAG:INTENT] Failed to detect intent, falling back to search. error={}, elapsedTime={}ms", e.getMessage(),
                    System.currentTimeMillis() - startTime);
            return IntentDetectionResult.fallbackSearch(userMessage);
        }
    }

    @Override
    public RelevanceEvaluationResult evaluateResults(final String userMessage, final String query,
            final List<Map<String, Object>> searchResults) {
        final long startTime = System.currentTimeMillis();
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:EVAL] Starting result evaluation. userMessage={}, query={}, resultCount={}", userMessage, query,
                    searchResults.size());
        }

        try {
            final String prompt = buildEvaluationPrompt(userMessage, query, searchResults);
            if (logger.isDebugEnabled()) {
                logger.debug("[RAG:EVAL] prompt={}", prompt);
            }
            final LlmChatRequest request = new LlmChatRequest();
            request.addSystemMessage(getEvaluationSystemPrompt());
            request.addUserMessage(prompt);
            applyPromptTypeParams(request, "evaluation");

            final LlmChatResponse response = chatWithConcurrencyControl(request);
            if (logger.isDebugEnabled()) {
                logger.debug("[RAG:EVAL] LLM response. promptTokens={}, completionTokens={}, totalTokens={}, finishReason={}",
                        response.getPromptTokens(), response.getCompletionTokens(), response.getTotalTokens(), response.getFinishReason());
            }
            if (isTruncatedFinish(response.getFinishReason())) {
                logger.warn(
                        "[RAG:EVAL] Response truncated by output token limit (finishReason={}, contentLength={}, userMessageLength={}); cannot trust evaluation JSON. Falling back to all relevant.",
                        response.getFinishReason(), response.getContent() != null ? response.getContent().length() : 0,
                        userMessage != null ? userMessage.length() : 0);
                final List<String> allDocIds = searchResults.stream()
                        .map(doc -> getStringValue(doc, "doc_id"))
                        .filter(StringUtil::isNotBlank)
                        .collect(Collectors.toList());
                return RelevanceEvaluationResult.fallbackAllRelevant(allDocIds);
            }
            final RelevanceEvaluationResult result = parseEvaluationResponse(response.getContent(), searchResults);

            logger.info("[RAG:EVAL] Evaluation completed. hasRelevant={}, relevantCount={}, totalResults={}, elapsedTime={}ms",
                    result.isHasRelevantResults(), result.getRelevantDocIds().size(), searchResults.size(),
                    System.currentTimeMillis() - startTime);
            if (logger.isDebugEnabled()) {
                logger.debug("[RAG:EVAL] Result evaluation completed. hasRelevant={}, relevantDocIds={}, elapsedTime={}ms",
                        result.isHasRelevantResults(), result.getRelevantDocIds(), System.currentTimeMillis() - startTime);
            }

            return result;
        } catch (final Exception e) {
            logger.warn("[RAG:EVAL] Failed to evaluate results, using all results. error={}, elapsedTime={}ms", e.getMessage(),
                    System.currentTimeMillis() - startTime);
            final List<String> allDocIds = searchResults.stream()
                    .map(doc -> getStringValue(doc, "doc_id"))
                    .filter(StringUtil::isNotBlank)
                    .collect(Collectors.toList());
            return RelevanceEvaluationResult.fallbackAllRelevant(allDocIds);
        }
    }

    @Override
    public LlmChatResponse generateAnswer(final String userMessage, final List<Map<String, Object>> documents,
            final List<LlmMessage> history) {
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:ANSWER] generateAnswer. userMessage={}, documentCount={}, historySize={}", userMessage, documents.size(),
                    history.size());
        }
        final String context = buildContext(documents, "answer");
        final LlmChatRequest request = buildStreamingRequest(userMessage, context, history);

        return chatWithConcurrencyControl(request);
    }

    @Override
    public String regenerateQuery(final String userMessage, final String failedQuery, final String failureReason,
            final List<LlmMessage> history) {
        final long startTime = System.currentTimeMillis();
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:REGEN] Starting query regeneration. userMessage={}, failedQuery={}, failureReason={}", userMessage,
                    failedQuery, failureReason);
        }

        try {
            final String promptTemplate = resolveLanguageInstruction(getQueryRegenerationPrompt());
            final String prompt = replacePlaceholders(promptTemplate, Map.of("{{userMessage}}", sanitizeDocumentContent(userMessage),
                    "{{failedQuery}}", sanitizeDocumentContent(failedQuery), "{{failureReason}}", failureReason));

            final LlmChatRequest request = new LlmChatRequest();
            request.addSystemMessage(prompt);
            addIntentHistory(request, history);
            request.addUserMessage(wrapUserInput(userMessage));
            applyPromptTypeParams(request, "queryregeneration");

            final LlmChatResponse response = chatWithConcurrencyControl(request);
            if (logger.isDebugEnabled()) {
                logger.debug("[RAG:REGEN] LLM response. content={}, promptTokens={}, completionTokens={}", response.getContent(),
                        response.getPromptTokens(), response.getCompletionTokens());
            }
            if (isTruncatedFinish(response.getFinishReason())) {
                // The "query" field is atomic and the JSON regex requires a closing
                // quote, so a truncated response often still yields a valid query.
                // Surface the truncation as a WARN for diagnostics but continue
                // extraction; if the field was the truncated part, extractJsonString
                // returns blank and the existing failedQuery fallback runs below.
                logger.warn(
                        "[RAG:REGEN] Response truncated by output token limit (finishReason={}, contentLength={}, userMessageLength={}); attempting extraction anyway.",
                        response.getFinishReason(), response.getContent() != null ? response.getContent().length() : 0,
                        userMessage != null ? userMessage.length() : 0);
            }

            final String newQuery = extractJsonString(response.getContent(), "query");
            if (StringUtil.isNotBlank(newQuery)) {
                logger.info("[RAG:REGEN] Query regenerated. elapsedTime={}ms", System.currentTimeMillis() - startTime);
                if (logger.isDebugEnabled()) {
                    logger.debug("[RAG:REGEN] Query regenerated. newQuery={}", newQuery);
                }
                return newQuery;
            }

            logger.info("[RAG:REGEN] Failed to extract query from response, using failedQuery. elapsedTime={}ms",
                    System.currentTimeMillis() - startTime);
            return failedQuery;
        } catch (final Exception e) {
            logger.warn("[RAG:REGEN] Query regeneration failed, using failedQuery. error={}, elapsedTime={}ms", e.getMessage(),
                    System.currentTimeMillis() - startTime);
            return failedQuery;
        }
    }

    @Override
    public void streamGenerateAnswer(final String userMessage, final List<Map<String, Object>> documents, final List<LlmMessage> history,
            final LlmStreamCallback callback) {
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:ANSWER] streamGenerateAnswer. userMessage={}, documentCount={}, historySize={}", userMessage,
                    documents.size(), history.size());
        }
        final String context = buildContext(documents, "answer");
        final LlmChatRequest request = buildStreamingRequest(userMessage, context, history);
        request.setStream(true);

        streamChatWithConcurrencyControl(request, callback);
    }

    @Override
    public void generateUnclearIntentResponse(final String userMessage, final List<LlmMessage> history, final LlmStreamCallback callback) {
        final LlmChatRequest request = new LlmChatRequest();

        final String resolvedPrompt = resolveLanguageInstruction(getUnclearIntentSystemPrompt());
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:ANSWER] generateUnclearIntentResponse. resolvedPrompt={}, userMessage={}, historySize={}", resolvedPrompt,
                    userMessage, history.size());
        }
        request.addSystemMessage(resolvedPrompt);

        addHistoryWithBudget(request, history, getHistoryMaxChars());
        request.addUserMessage(wrapUserInput(userMessage));
        applyPromptTypeParams(request, "unclear");
        request.setStream(true);

        streamChatWithConcurrencyControl(request, callback);
    }

    @Override
    public void generateNoResultsResponse(final String userMessage, final List<LlmMessage> history, final LlmStreamCallback callback) {
        final LlmChatRequest request = new LlmChatRequest();

        final String resolvedPrompt = resolveLanguageInstruction(getNoResultsSystemPrompt());
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:ANSWER] generateNoResultsResponse. resolvedPrompt={}, userMessage={}, historySize={}", resolvedPrompt,
                    userMessage, history.size());
        }
        request.addSystemMessage(resolvedPrompt);

        addHistoryWithBudget(request, history, getHistoryMaxChars());
        request.addUserMessage(wrapUserInput(userMessage));
        applyPromptTypeParams(request, "noresults");
        request.setStream(true);

        streamChatWithConcurrencyControl(request, callback);
    }

    @Override
    public void generateDocumentNotFoundResponse(final String userMessage, final String documentUrl, final List<LlmMessage> history,
            final LlmStreamCallback callback) {
        final LlmChatRequest request = new LlmChatRequest();

        final String sanitizedUrl =
                sanitizeDocumentContent(documentUrl != null ? CONTROL_WHITESPACE_PATTERN.matcher(documentUrl).replaceAll("") : "");
        final String resolvedPrompt =
                replacePlaceholders(resolveLanguageInstruction(getDocumentNotFoundSystemPrompt()), Map.of("{{documentUrl}}", sanitizedUrl));
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:ANSWER] generateDocumentNotFoundResponse. resolvedPrompt={}, documentUrl={}, userMessage={}, historySize={}",
                    resolvedPrompt, documentUrl, userMessage, history.size());
        }
        request.addSystemMessage(resolvedPrompt);

        addHistoryWithBudget(request, history, getHistoryMaxChars());
        request.addUserMessage(wrapUserInput(userMessage));
        applyPromptTypeParams(request, "docnotfound");
        request.setStream(true);

        streamChatWithConcurrencyControl(request, callback);
    }

    @Override
    public void generateSummaryResponse(final String userMessage, final List<Map<String, Object>> documents, final List<LlmMessage> history,
            final LlmStreamCallback callback) {
        final LlmChatRequest request = new LlmChatRequest();

        final int maxChars = getContextMaxChars("summary");
        final StringBuilder documentContent = new StringBuilder();
        int totalChars = 0;
        boolean truncated = false;
        for (final Map<String, Object> doc : documents) {
            final String title = DocumentUtil.getValue(doc, "title", String.class);
            final String content = getStringValue(doc, "content");
            final String url = (String) doc.get("url");

            final StringBuilder docEntry = buildSummaryDocumentEntry(title, url, content);

            if (totalChars + docEntry.length() > maxChars) {
                final int remaining = maxChars - totalChars - CONTEXT_TRUNCATION_BUFFER;
                if (remaining > 0 && docEntry.length() > remaining) {
                    docEntry.setLength(remaining);
                    docEntry.append("...\n\n");
                    documentContent.append(docEntry);
                }
                truncated = true;
                break;
            }

            documentContent.append(docEntry);
            totalChars += docEntry.length();
        }

        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:ANSWER] generateSummaryResponse. documentContentLength={}, truncated={}", totalChars, truncated);
        }

        final String resolvedPrompt =
                replacePlaceholders(resolveLanguageInstruction(getSummarySystemPrompt().replace("{{systemPrompt}}", getSystemPrompt())),
                        Map.of("{{documentContent}}", documentContent.toString()));
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:ANSWER] generateSummaryResponse. resolvedPrompt={}, userMessage={}, documentCount={}, historySize={}",
                    resolvedPrompt, userMessage, documents.size(), history.size());
        }
        request.addSystemMessage(resolvedPrompt);

        addHistoryWithBudget(request, history, getHistoryMaxChars());
        request.addUserMessage(wrapUserInput(userMessage));
        applyPromptTypeParams(request, "summary");
        request.setStream(true);

        streamChatWithConcurrencyControl(request, callback);
    }

    @Override
    public String summarizeDocumentPart(final String userMessage, final String title, final String url, final String partText,
            final int partIndex, final int partCount, final int maxChars) {
        final long startTime = System.currentTimeMillis();
        final String documentContent = buildSummaryDocumentEntry(title, url, partText).toString();
        final String resolvedPrompt =
                replacePlaceholders(resolveLanguageInstruction(getSummarySystemPrompt().replace("{{systemPrompt}}", getSystemPrompt())),
                        Map.of("{{documentContent}}", documentContent));
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:ANSWER] summarizeDocumentPart. resolvedPrompt={}, userMessage={}, part={}/{}", resolvedPrompt, userMessage,
                    partIndex, partCount);
        }

        final LlmChatRequest request = new LlmChatRequest();
        request.addSystemMessage(resolvedPrompt);
        request.addUserMessage("The document provided is too long to read at once; its content is part " + partIndex + " of " + partCount
                + " of the whole document. Summarize this part concisely, preserving facts, figures, names and any details relevant to the request below."
                + " Keep the summary within " + maxChars + " characters. Output only the summary of this part.\n\nRequest:\n"
                + wrapUserInput(userMessage));
        applyPromptTypeParams(request, "summary");

        final LlmChatResponse response = chatWithConcurrencyControl(request);
        if (isTruncatedFinish(response.getFinishReason())) {
            logger.warn("[RAG:ANSWER] Part summary truncated by output token limit. part={}/{}, finishReason={}", partIndex, partCount,
                    response.getFinishReason());
        }
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:ANSWER] summarizeDocumentPart completed. part={}/{}, summaryLength={}, elapsedTime={}ms", partIndex,
                    partCount, response.getContent() != null ? response.getContent().length() : 0, System.currentTimeMillis() - startTime);
        }
        return response.getContent() != null ? response.getContent() : StringUtil.EMPTY;
    }

    @Override
    public int getSummaryContextMaxChars() {
        return getContextMaxChars("summary");
    }

    @Override
    public void generateFaqAnswerResponse(final String userMessage, final List<Map<String, Object>> documents,
            final List<LlmMessage> history, final LlmStreamCallback callback) {
        final String context = buildContext(documents, "faq");

        final String resolvedPrompt =
                replacePlaceholders(resolveLanguageInstruction(getFaqAnswerSystemPrompt().replace("{{systemPrompt}}", getSystemPrompt())),
                        Map.of("{{context}}", StringUtil.isNotBlank(context) ? context : ""));
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:ANSWER] generateFaqAnswerResponse. resolvedPrompt={}, contextLength={}, userMessage={}, historySize={}",
                    resolvedPrompt, context != null ? context.length() : 0, userMessage, history.size());
        }

        final LlmChatRequest request = new LlmChatRequest();
        request.addSystemMessage(resolvedPrompt);
        addHistoryWithBudget(request, history, getHistoryMaxChars());
        request.addUserMessage(wrapUserInput(userMessage));
        applyPromptTypeParams(request, "faq");
        request.setStream(true);

        streamChatWithConcurrencyControl(request, callback);
    }

    /**
     * Generates a direct answer without document search.
     * This method is currently not called from the streamChatEnhanced() flow,
     * but is provided as an extension point for future DIRECT_ANSWER intent support.
     */
    @Override
    public void generateDirectAnswer(final String userMessage, final List<LlmMessage> history, final LlmStreamCallback callback) {
        final LlmChatRequest request = new LlmChatRequest();

        final String resolvedPrompt =
                resolveLanguageInstruction(getDirectAnswerSystemPrompt().replace("{{systemPrompt}}", getSystemPrompt()));
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:ANSWER] generateDirectAnswer. resolvedPrompt={}, userMessage={}, historySize={}", resolvedPrompt,
                    userMessage, history.size());
        }
        request.addSystemMessage(resolvedPrompt);

        addHistoryWithBudget(request, history, getHistoryMaxChars());
        request.addUserMessage(wrapUserInput(userMessage));
        applyPromptTypeParams(request, "direct");
        request.setStream(true);

        streamChatWithConcurrencyControl(request, callback);
    }

    // --- Prompt building methods ---

    /**
     * Builds the document block of a summary prompt: header, title, URL and the content with
     * markup tags stripped and delimiter-like sequences escaped.
     *
     * @param title the document title (may be null)
     * @param url the document URL (may be null)
     * @param content the document content (may be blank)
     * @return the document block
     */
    protected StringBuilder buildSummaryDocumentEntry(final String title, final String url, final String content) {
        final StringBuilder docEntry = new StringBuilder();
        docEntry.append("=== Document ===\n");
        if (title != null) {
            docEntry.append("Title: ").append(sanitizeDocumentContent(title)).append("\n");
        }
        if (url != null) {
            docEntry.append("URL: ").append(sanitizeDocumentContent(url)).append("\n");
        }
        if (StringUtil.isNotBlank(content)) {
            docEntry.append("Content:\n").append(sanitizeDocumentContent(stripHtmlTags(content))).append("\n\n");
        }
        return docEntry;
    }

    /**
     * Wraps user input with delimiters, escaping any closing tags in the content.
     *
     * @param userMessage the user's message to wrap
     * @return the wrapped user input
     */
    protected String wrapUserInput(final String userMessage) {
        if (userMessage.indexOf("</user_input>") < 0) {
            return "<user_input>" + userMessage + "</user_input>";
        }
        return "<user_input>" + userMessage.replace("</user_input>", "&lt;/user_input&gt;") + "</user_input>";
    }

    /**
     * Builds the system prompt for intent detection by removing the user-specific placeholders.
     *
     * @return the system prompt for intent detection
     */
    protected String buildIntentDetectionSystemPrompt() {
        final String prompt = resolveLanguageInstruction(
                getIntentDetectionPrompt().replace("{{conversationHistory}}", "").replace("{{userMessage}}", ""));
        return prompt + "\n\n" + getIntentDetectionGuardPrompt();
    }

    /**
     * Adds conversation history as structured messages for intent detection.
     *
     * @param request the LLM chat request
     * @param history the conversation history
     */
    protected void addIntentHistory(final LlmChatRequest request, final List<LlmMessage> history) {
        if (history == null || history.isEmpty()) {
            return;
        }
        final int maxMessages = getIntentHistoryMaxMessages();
        final int maxChars = getIntentHistoryMaxChars();

        int remaining = maxChars;
        final int earliest = Math.max(0, history.size() - maxMessages);
        int startIndex = history.size();

        for (int i = history.size() - 1; i >= earliest; i--) {
            final int msgLen = history.get(i).getContent().length();
            if (msgLen > remaining) {
                break;
            }
            remaining -= msgLen;
            startIndex = i;
        }

        for (int i = startIndex; i < history.size(); i++) {
            request.addMessage(history.get(i));
        }
    }

    /**
     * Builds the evaluation prompt for relevance checking.
     *
     * @param userMessage the user's message
     * @param query the search query
     * @param searchResults the search results to evaluate
     * @return the evaluation prompt
     */
    protected String buildEvaluationPrompt(final String userMessage, final String query, final List<Map<String, Object>> searchResults) {
        // Build search results formatted text
        final int maxChars = getEvaluationDescriptionMaxChars();
        final StringBuilder searchResultsText = new StringBuilder();
        for (int i = 0; i < searchResults.size(); i++) {
            final Map<String, Object> doc = searchResults.get(i);
            searchResultsText.append("[").append(i + 1).append("] ");
            searchResultsText.append("Title: ").append(sanitizeDocumentContent(getStringValue(doc, "title"))).append("\n");
            final String content = getStringValue(doc, "content");
            final String description = getStringValue(doc, "content_description");
            String descText = StringUtil.isNotBlank(content) ? content : description;
            descText = sanitizeDocumentContent(stripHtmlTags(descText));
            if (descText != null && descText.length() > maxChars) {
                descText = descText.substring(0, maxChars);
            }
            searchResultsText.append("Description: ").append(descText != null ? descText : "").append("\n\n");
        }

        return replacePlaceholders(getEvaluationPrompt(),
                Map.of("{{maxRelevantDocs}}", String.valueOf(getEvaluationMaxRelevantDocs()), "{{userMessage}}",
                        "--- USER QUERY START ---\n" + sanitizeDocumentContent(userMessage) + "\n--- USER QUERY END ---", "{{query}}",
                        "--- SEARCH QUERY START ---\n" + sanitizeDocumentContent(query) + "\n--- SEARCH QUERY END ---", "{{searchResults}}",
                        "--- SEARCH RESULTS START ---\n" + getSearchResultsGuardPrompt() + "\n\n" + searchResultsText.toString()
                                + "--- SEARCH RESULTS END ---\n"));
    }

    /**
     * Replaces every placeholder of a template in a single pass. The template is scanned once, so
     * a value that itself contains placeholder text is inserted as-is and never substituted again.
     *
     * @param template the prompt template
     * @param values the placeholder (including braces) to value mapping
     * @return the template with the placeholders replaced
     */
    protected String replacePlaceholders(final String template, final Map<String, String> values) {
        final Matcher matcher =
                Pattern.compile(values.keySet().stream().map(Pattern::quote).collect(Collectors.joining("|"))).matcher(template);
        final StringBuilder buf = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(buf, Matcher.quoteReplacement(values.get(matcher.group())));
        }
        matcher.appendTail(buf);
        return buf.toString();
    }

    /**
     * Strips HTML tags from the given text.
     *
     * @param text the text to strip HTML tags from
     * @return the text without HTML tags
     */
    protected String stripHtmlTags(final String text) {
        if (StringUtil.isBlank(text)) {
            return text;
        }
        // no tag ends after the last '>': matching only up to it keeps each unclosed '<' from being
        // scanned to the end of the text
        final int end = text.lastIndexOf('>') + 1;
        return HTML_TAG_PATTERN.matcher(text.substring(0, end)).replaceAll("") + text.substring(end);
    }

    /**
     * Sanitizes document content by escaping delimiter-like sequences
     * to prevent boundary spoofing in LLM prompts.
     *
     * The block delimiters escaped here are paired with the literals emitted by
     * {@link #buildContext(List, String)} and {@link #buildEvaluationPrompt(String, String, List)},
     * so they are intentionally not configurable. Only the guard instructions inside
     * those blocks are injectable.
     *
     * @param text the text to sanitize
     * @return the sanitized text with delimiter sequences escaped
     */
    protected String sanitizeDocumentContent(final String text) {
        if (StringUtil.isBlank(text)) {
            return text;
        }
        return text.replace("--- REFERENCE DOCUMENTS", "\\-\\-\\- REFERENCE DOCUMENTS")
                .replace("--- SEARCH RESULTS", "\\-\\-\\- SEARCH RESULTS")
                .replace("--- USER QUERY", "\\-\\-\\- USER QUERY")
                .replace("--- SEARCH QUERY", "\\-\\-\\- SEARCH QUERY");
    }

    /**
     * Builds context from document content for the LLM prompt.
     *
     * @param documents the search result documents
     * @param promptType the prompt type (e.g., "answer", "summary", "faq")
     * @return the context string
     */
    protected String buildContext(final List<Map<String, Object>> documents, final String promptType) {
        final int maxChars = getContextMaxChars(promptType);
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:CONTEXT] Building context. documentCount={}, maxChars={}", documents.size(), maxChars);
        }
        final StringBuilder context = new StringBuilder();
        context.append("--- REFERENCE DOCUMENTS START ---\n");
        context.append(getReferenceDocumentsGuardPrompt()).append("\n\n");

        int totalChars = context.length();
        int index = 1;
        boolean truncated = false;

        for (final Map<String, Object> doc : documents) {
            final String title = getStringValue(doc, "title");
            final String url = getStringValue(doc, "url");
            final String content = getStringValue(doc, "content");
            final String description = getStringValue(doc, "content_description");

            final StringBuilder docContext = new StringBuilder();
            docContext.append("[").append(index).append("] ");
            if (StringUtil.isNotBlank(title)) {
                docContext.append(sanitizeDocumentContent(title)).append("\n");
            }
            if (StringUtil.isNotBlank(url)) {
                docContext.append("URL: ").append(sanitizeDocumentContent(url)).append("\n");
            }
            // Prefer full content, fallback to description
            final String docContent = StringUtil.isNotBlank(content) ? content : description;
            if (StringUtil.isNotBlank(docContent)) {
                docContext.append(sanitizeDocumentContent(stripHtmlTags(docContent))).append("\n");
            }
            docContext.append("\n");

            if (totalChars + docContext.length() > maxChars) {
                // Truncate content to fit
                final int remaining = maxChars - totalChars - CONTEXT_TRUNCATION_BUFFER;
                if (remaining > 0 && docContext.length() > remaining) {
                    docContext.setLength(remaining);
                    docContext.append("...\n\n");
                    context.append(docContext);
                }
                truncated = true;
                break;
            }

            context.append(docContext);
            totalChars += docContext.length();
            index++;
        }

        context.append("--- REFERENCE DOCUMENTS END ---\n");

        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:CONTEXT] Context built. contextLength={}, documentsIncluded={}, truncated={}", context.length(), index - 1,
                    truncated);
        }

        return context.toString();
    }

    /**
     * Builds a streaming LLM chat request with conversation history.
     *
     * @param userMessage the user's message
     * @param context the context from search results
     * @param history the conversation history
     * @return the LLM chat request
     */
    protected LlmChatRequest buildStreamingRequest(final String userMessage, final String context, final List<LlmMessage> history) {
        final LlmChatRequest request = new LlmChatRequest();

        final String resolvedPrompt = replacePlaceholders(
                resolveLanguageInstruction(getAnswerGenerationSystemPrompt().replace("{{systemPrompt}}", getSystemPrompt())),
                Map.of("{{context}}", StringUtil.isNotBlank(context) ? context : ""));
        if (logger.isDebugEnabled()) {
            logger.debug("[RAG:ANSWER] buildStreamingRequest. resolvedPrompt={}, contextLength={}, userMessage={}, historySize={}",
                    resolvedPrompt, context != null ? context.length() : 0, userMessage, history.size());
        }
        request.addSystemMessage(resolvedPrompt);

        final int historyBudget = getHistoryMaxChars();
        addHistoryWithBudget(request, history, historyBudget);

        request.addUserMessage(wrapUserInput(userMessage));

        applyPromptTypeParams(request, "answer");

        return request;
    }

    /**
     * Adds conversation history to the request, truncating from oldest to fit within the character budget.
     *
     * @param request the LLM chat request
     * @param history the conversation history (oldest first)
     * @param budgetChars the maximum total characters for history messages
     */
    protected void addHistoryWithBudget(final LlmChatRequest request, final List<LlmMessage> history, final int budgetChars) {
        if (history.isEmpty()) {
            return;
        }

        // Build turn list: group adjacent user-assistant pairs as turns, standalone messages as single-message turns
        final List<int[]> turns = new ArrayList<>();
        int idx = 0;
        while (idx < history.size()) {
            if (idx + 1 < history.size() && "user".equals(history.get(idx).getRole())
                    && "assistant".equals(history.get(idx + 1).getRole())) {
                turns.add(new int[] { idx, idx + 2 });
                idx += 2;
            } else {
                turns.add(new int[] { idx, idx + 1 });
                idx++;
            }
        }

        // Walk from newest turn to oldest, selecting contiguous newest turns that fit within budget
        int remaining = budgetChars;
        int firstIncludedTurn = turns.size();
        for (int t = turns.size() - 1; t >= 0; t--) {
            final int[] turn = turns.get(t);
            int turnLen = 0;
            for (int i = turn[0]; i < turn[1]; i++) {
                turnLen += history.get(i).getContent().length();
            }
            if (turnLen > remaining) {
                break; // Stop at first non-fitting turn to maintain contiguous recency
            }
            remaining -= turnLen;
            firstIncludedTurn = t;
        }

        if (firstIncludedTurn < turns.size()) {
            for (int t = firstIncludedTurn; t < turns.size(); t++) {
                final int[] turn = turns.get(t);
                for (int i = turn[0]; i < turn[1]; i++) {
                    request.addMessage(history.get(i));
                }
            }
            if (logger.isDebugEnabled()) {
                logger.debug("[RAG:ANSWER] History included. totalHistory={}, includedTurns={}/{}, usedChars={}, budgetChars={}",
                        history.size(), turns.size() - firstIncludedTurn, turns.size(), budgetChars - remaining, budgetChars);
            }
        } else if (budgetChars > CONTEXT_TRUNCATION_BUFFER) {
            // Fallback: truncate the newest message to fit
            final LlmMessage newest = history.get(history.size() - 1);
            final String truncated = newest.getContent().substring(0, Math.min(budgetChars, newest.getContent().length()));
            request.addMessage(new LlmMessage(newest.getRole(), truncated));
            if (logger.isDebugEnabled()) {
                logger.debug("[RAG:ANSWER] Newest history message truncated to fit budget. originalLength={}, truncatedLength={}",
                        newest.getContent().length(), truncated.length());
            }
        } else {
            logger.warn("[RAG:ANSWER] History truncated to fit context window. originalSize={}, budgetChars={}", history.size(),
                    budgetChars);
        }
    }

    // --- JSON parsing utilities ---

    /**
     * Parses the LLM response and extracts intent detection result.
     *
     * @param response the JSON response from LLM
     * @param userMessage the original user message
     * @return the parsed intent detection result
     */
    protected IntentDetectionResult parseIntentResponse(final String response, final String userMessage) {
        try {
            final String intentStr = extractJsonString(response, "intent");
            if (StringUtil.isBlank(intentStr)) {
                // Missing or blank intent field is treated as a parse failure rather than
                // a confident UNCLEAR. This commonly indicates a truncated or malformed
                // JSON response that happened to be syntactically parseable.
                logger.warn(
                        "[RAG:INTENT] Missing or blank intent field in LLM response; falling back to search. responseLength={}, responseHead={}",
                        response != null ? response.length() : 0, truncateForLog(response));
                return IntentDetectionResult.fallbackSearch(userMessage);
            }
            final ChatIntent intent = ChatIntent.fromValue(intentStr);
            // ChatIntent.fromValue maps unknown strings to UNCLEAR by design. Reserve
            // UNCLEAR for an explicit "intent":"unclear" from the model so unknown
            // values are routed to fallbackSearch instead.
            if (intent == ChatIntent.UNCLEAR && !ChatIntent.UNCLEAR.getValue().equalsIgnoreCase(intentStr.trim())) {
                logger.warn(
                        "[RAG:INTENT] Unknown intent value in LLM response; falling back to search. intentLength={}, intentHead={}, responseLength={}, responseHead={}",
                        intentStr.length(), truncateForLog(intentStr), response != null ? response.length() : 0, truncateForLog(response));
                return IntentDetectionResult.fallbackSearch(userMessage);
            }
            final String query = extractJsonString(response, "query");
            final String reasoning = extractJsonString(response, "reasoning");

            return switch (intent) {
            case SEARCH -> IntentDetectionResult.search(query, reasoning);
            case FAQ -> IntentDetectionResult.faq(query, reasoning);
            case SUMMARY -> {
                final String docUrl = extractJsonString(response, "url");
                yield IntentDetectionResult.summary(docUrl, reasoning);
            }
            case null -> IntentDetectionResult.unclear(reasoning);
            default -> IntentDetectionResult.unclear(reasoning);
            };
        } catch (final Exception e) {
            logger.warn("[RAG:INTENT] Failed to parse intent response, falling back to search. responseLength={}, responseHead={}",
                    response != null ? response.length() : 0, truncateForLog(response), e);
            return IntentDetectionResult.fallbackSearch(userMessage);
        }
    }

    /**
     * Parses the evaluation response from LLM.
     *
     * @param response the LLM response
     * @param searchResults the search results
     * @return the parsed evaluation result
     */
    protected RelevanceEvaluationResult parseEvaluationResponse(final String response, final List<Map<String, Object>> searchResults) {
        try {
            final boolean hasRelevant = extractJsonBoolean(response, "has_relevant");
            if (!hasRelevant) {
                // false is also what an unreadable reply gives. Only an empty reply or an explicit
                // false means "nothing relevant"; any other reply has not judged the results.
                if (StringUtil.isNotBlank(response) && !isExplicitlyNotRelevant(response)) {
                    logger.warn(
                            "[RAG:EVAL] No readable has_relevant value in evaluation response, falling back to all relevant. responseLength={}, responseHead={}",
                            response.length(), truncateForLog(response));
                    return fallbackAllRelevant(searchResults);
                }
                return RelevanceEvaluationResult.noRelevantResults();
            }

            final List<Integer> indexes = extractJsonIntArray(response, "relevant_indexes");
            final List<String> docIds = indexes.stream()
                    .filter(i -> i > 0 && i <= searchResults.size())
                    .map(i -> getStringValue(searchResults.get(i - 1), "doc_id"))
                    .filter(StringUtil::isNotBlank)
                    .collect(Collectors.toList());
            // An empty list is a judgement of its own; a missing or unusable one is not.
            if (docIds.isEmpty() && !containsJsonValue(response, "relevant_indexes", "\\[\\s*\\]")) {
                logger.warn(
                        "[RAG:EVAL] No usable relevant_indexes value in evaluation response, falling back to all relevant. responseLength={}, responseHead={}",
                        response.length(), truncateForLog(response));
                return fallbackAllRelevant(searchResults);
            }

            return RelevanceEvaluationResult.withRelevantDocs(docIds, indexes);
        } catch (final Exception e) {
            logger.warn("[RAG:EVAL] Failed to parse evaluation response, falling back to all relevant. responseLength={}, responseHead={}",
                    response != null ? response.length() : 0, truncateForLog(response), e);
            return fallbackAllRelevant(searchResults);
        }
    }

    private RelevanceEvaluationResult fallbackAllRelevant(final List<Map<String, Object>> searchResults) {
        final List<String> allDocIds = searchResults.stream()
                .map(doc -> getStringValue(doc, "doc_id"))
                .filter(StringUtil::isNotBlank)
                .collect(Collectors.toList());
        return RelevanceEvaluationResult.fallbackAllRelevant(allDocIds);
    }

    // Flags that disagree, as in a per-document reply, are not a "false" for the whole result set.
    private boolean isExplicitlyNotRelevant(final String response) {
        return containsJsonValue(response, "has_relevant", "\"?false") && !containsJsonValue(response, "has_relevant", "\"?true");
    }

    private boolean containsJsonValue(final String json, final String key, final String valueRegex) {
        return java.util.regex.Pattern.compile("\"" + key + "\"\\s*:\\s*" + valueRegex, java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(json)
                .find();
    }

    /**
     * Strips code fence markers from JSON response.
     *
     * @param response the response that may contain code fences
     * @return the response with code fences removed
     */
    protected String stripCodeFences(final String response) {
        if (response == null) {
            return "";
        }
        String stripped = response.trim();
        if (stripped.startsWith("```json")) {
            stripped = stripped.substring(7);
        } else if (stripped.startsWith("```")) {
            stripped = stripped.substring(3);
        }
        if (stripped.endsWith("```")) {
            stripped = stripped.substring(0, stripped.length() - 3);
        }
        return stripped.trim();
    }

    /**
     * Extracts a string value from JSON response using Jackson parser.
     *
     * @param json the JSON response
     * @param key the key to extract
     * @return the extracted string value
     */
    protected String extractJsonString(final String json, final String key) {
        try {
            final String cleanJson = stripCodeFences(json);
            final JsonNode root = objectMapper.readTree(cleanJson);
            final JsonNode node = root.get(key);
            if (node != null && node.isTextual()) {
                return node.asText();
            }
        } catch (final Exception e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Failed to parse JSON for key={}. error={}", key, e.getMessage());
            }
            return extractJsonStringFallback(json, key);
        }
        return "";
    }

    /**
     * Fallback regex-based extraction for string values.
     *
     * @param json the JSON response
     * @param key the key to extract
     * @return the extracted string value
     */
    protected String extractJsonStringFallback(final String json, final String key) {
        final String pattern = "\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"";
        final java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern);
        final java.util.regex.Matcher m = p.matcher(stripCodeFences(json));
        if (m.find()) {
            return m.group(1).replace("\\\"", "\"").replace("\\/", "/").replace("\\\\", "\\");
        }
        return "";
    }

    /**
     * Extracts a boolean value from JSON response.
     *
     * @param json the JSON response
     * @param key the key to extract
     * @return the extracted boolean value
     */
    protected boolean extractJsonBoolean(final String json, final String key) {
        try {
            final String cleanJson = stripCodeFences(json);
            final JsonNode root = objectMapper.readTree(cleanJson);
            final JsonNode node = root.get(key);
            if (node != null && node.isBoolean()) {
                return node.asBoolean();
            }
        } catch (final Exception e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Failed to parse JSON for key={}. error={}", key, e.getMessage());
            }
            final String pattern = "\"" + key + "\"\\s*:\\s*(true|false)";
            final java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern, java.util.regex.Pattern.CASE_INSENSITIVE);
            final java.util.regex.Matcher m = p.matcher(stripCodeFences(json));
            return m.find() && "true".equalsIgnoreCase(m.group(1));
        }
        return false;
    }

    /**
     * Extracts a string array from JSON response.
     *
     * @param json the JSON response
     * @param key the key to extract
     * @return the extracted string array
     */
    protected List<String> extractJsonArray(final String json, final String key) {
        try {
            final String cleanJson = stripCodeFences(json);
            final JsonNode root = objectMapper.readTree(cleanJson);
            final JsonNode node = root.get(key);
            if (node != null && node.isArray()) {
                return StreamSupport.stream(node.spliterator(), false)
                        .filter(JsonNode::isTextual)
                        .map(JsonNode::asText)
                        .filter(StringUtil::isNotBlank)
                        .collect(Collectors.toList());
            }
        } catch (final Exception e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Failed to parse JSON for key={}. error={}", key, e.getMessage());
            }
            final String pattern = "\"" + key + "\"\\s*:\\s*\\[([^\\]]*)\\]";
            final java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern);
            final java.util.regex.Matcher m = p.matcher(stripCodeFences(json));
            if (m.find()) {
                final String arrayContent = m.group(1);
                return Arrays.stream(arrayContent.split(","))
                        .map(s -> s.trim().replaceAll("^\"|\"$", ""))
                        .filter(StringUtil::isNotBlank)
                        .collect(Collectors.toList());
            }
        }
        return Collections.emptyList();
    }

    /**
     * Extracts an integer array from JSON response.
     *
     * @param json the JSON response
     * @param key the key to extract
     * @return the extracted integer array
     */
    protected List<Integer> extractJsonIntArray(final String json, final String key) {
        try {
            final String cleanJson = stripCodeFences(json);
            final JsonNode root = objectMapper.readTree(cleanJson);
            final JsonNode node = root.get(key);
            if (node != null && node.isArray()) {
                return StreamSupport.stream(node.spliterator(), false)
                        .filter(n -> n.isInt() || n.isTextual() && n.asText().matches("\\d{1,9}"))
                        .map(JsonNode::asInt)
                        .collect(Collectors.toList());
            }
        } catch (final Exception e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Failed to parse JSON for key={}. error={}", key, e.getMessage());
            }
            final String pattern = "\"" + key + "\"\\s*:\\s*\\[([^\\]]*)\\]";
            final java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern);
            final java.util.regex.Matcher m = p.matcher(stripCodeFences(json));
            if (m.find()) {
                final String arrayContent = m.group(1);
                return Arrays.stream(arrayContent.split(","))
                        .map(s -> s.trim().replaceAll("^\"|\"$", ""))
                        .filter(s -> s.matches("\\d{1,9}"))
                        .map(Integer::parseInt)
                        .collect(Collectors.toList());
            }
        }
        return Collections.emptyList();
    }

    // --- Error handling ---

    /**
     * Resolves an HTTP status code to an LlmException error code.
     *
     * @param statusCode the HTTP status code
     * @return the corresponding error code
     */
    protected String resolveErrorCode(final int statusCode) {
        switch (statusCode) {
        case 429:
            return LlmException.ERROR_RATE_LIMIT;
        case 401:
        case 403:
            return LlmException.ERROR_AUTH;
        case 404:
            return LlmException.ERROR_MODEL_NOT_FOUND;
        case 408:
            return LlmException.ERROR_TIMEOUT;
        case 502:
        case 503:
            return LlmException.ERROR_SERVICE_UNAVAILABLE;
        default:
            break;
        }
        return LlmException.ERROR_UNKNOWN;
    }

    // --- Utility methods ---

    /** Maximum length of an LLM response prefix surfaced in WARN-level operator logs. */
    protected static final int LOG_RESPONSE_HEAD_MAX_CHARS = 200;

    /**
     * Returns a bounded prefix of an LLM response suitable for WARN-level logging.
     * Limits operator log volume and reduces accidental exposure of user-supplied
     * text or retrieved context that may appear inside a malformed response. The
     * full payload remains available at DEBUG via the surrounding callers. The
     * userinfo of URLs is removed before the cut, which could otherwise drop the
     * {@code @} that marks it. A reply is often JSON, which may write {@code /} as
     * {@code \/}; it is unescaped first so that such a URL is found as well.
     *
     * @param response the raw LLM response (may be null)
     * @return a truncated, log-safe prefix; "null" when response is null
     */
    protected String truncateForLog(final String response) {
        if (response == null) {
            return "null";
        }
        final String text = CredentialUrlUtil.removeUserInfoInText(response.replace("\\/", "/"));
        if (text.length() <= LOG_RESPONSE_HEAD_MAX_CHARS) {
            return text;
        }
        return text.substring(0, LOG_RESPONSE_HEAD_MAX_CHARS) + "...(truncated)";
    }

    /**
     * Provider-specific finish-reason values that indicate the LLM stopped because
     * it ran out of output token budget (truncated response). Includes:
     * <ul>
     * <li>{@code length} - OpenAI / Ollama</li>
     * <li>{@code MAX_TOKENS} - Gemini</li>
     * <li>{@code max_tokens} - Anthropic</li>
     * <li>{@code model_length} - some self-hosted endpoints</li>
     * </ul>
     */
    protected static final Set<String> TRUNCATION_FINISH_REASONS = Set.of("length", "MAX_TOKENS", "max_tokens", "model_length");

    /**
     * Checks if a finish reason indicates that the LLM response was truncated
     * by the output token limit (provider-agnostic).
     *
     * @param finishReason the finish reason reported by the LLM provider
     * @return true if the reason indicates truncation
     */
    protected boolean isTruncatedFinish(final String finishReason) {
        return finishReason != null && TRUNCATION_FINISH_REASONS.contains(finishReason);
    }

    /**
     * Checks if the LLM response has empty/blank content combined with a truncation
     * finish reason. This typically indicates that a reasoning model consumed all
     * tokens for internal reasoning, leaving no tokens for actual output content.
     *
     * @param response the LLM chat response
     * @return true if content is empty/blank and finish reason indicates truncation
     */
    protected boolean isEmptyContentWithLengthFinish(final LlmChatResponse response) {
        return StringUtil.isBlank(response.getContent()) && isTruncatedFinish(response.getFinishReason());
    }

    /**
     * Gets a string value from a map. A {@code List} value (e.g. chunked
     * document content) is joined with a blank line between elements so
     * chunk boundaries read as paragraph breaks in the LLM prompt, instead
     * of Java's bracket-comma collection format.
     *
     * @param map the map to get the value from
     * @param key the key to look up
     * @return the string value, or an empty string if not found
     */
    protected String getStringValue(final Map<String, Object> map, final String key) {
        final Object value = map.get(key);
        if (value == null) {
            return "";
        }
        if (value instanceof List<?>) {
            final StringBuilder sb = new StringBuilder();
            boolean first = true;
            for (final Object element : (List<?>) value) {
                if (!first) {
                    sb.append("\n\n");
                }
                sb.append(String.valueOf(element));
                first = false;
            }
            return sb.toString();
        }
        return value.toString();
    }

    /**
     * Adds conversation history to the request.
     *
     * @param request the LLM chat request
     * @param history the conversation history
     */
    protected void addHistory(final LlmChatRequest request, final List<LlmMessage> history) {
        for (final LlmMessage msg : history) {
            request.addMessage(msg);
        }
    }
}
