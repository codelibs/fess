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
package org.codelibs.fess.helper;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.fess.embedding.AbstractEmbeddingClient;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.session.SessionStore;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.SystemUtil;

import jakarta.annotation.PostConstruct;

/**
 * Tells the operator at startup which experimental features are enabled. An experimental feature may
 * change incompatibly or be removed in a future release. Each one is off by default, so an
 * installation that does not turn one on logs nothing.
 */
public class ExperimentalFeatureHelper {

    private static final Logger logger = LogManager.getLogger(ExperimentalFeatureHelper.class);

    /**
     * An experimental feature.
     *
     * @param name the name of the feature
     * @param key the setting that enables it
     */
    public record Feature(String name, String key) {
    }

    /**
     * Default constructor.
     */
    public ExperimentalFeatureHelper() {
    }

    /**
     * Writes one warning for each enabled experimental feature. Only the web application does: the
     * job processes boot the same container to run a single job. Called by the DI container.
     */
    @PostConstruct
    public void init() {
        if (!isWebappProcess()) {
            return;
        }
        getEnabledFeatures().forEach(feature -> logger.warn(
                "Experimental feature is enabled: feature={}, key={}. It may change or be removed in a future release. "
                        + "If you notice any issue, please let us know: https://discuss.codelibs.org/c/FessEN/",
                feature.name(), feature.key()));
    }

    /**
     * Returns the experimental features whose setting turns them on, whether or not the rest of
     * their configuration lets them work.
     *
     * @return the enabled experimental features
     */
    public List<Feature> getEnabledFeatures() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final List<Feature> features = new ArrayList<>();
        if (fessConfig.isPasskeyEnabled()) {
            features.add(new Feature("passkey", FessConfig.PASSKEY_ENABLED));
        }
        final String sessionStore = getEnv(SessionStore.ENV_NAME);
        if (sessionStore != null && SessionStore.ENV_VALUE.equalsIgnoreCase(sessionStore.trim())) {
            features.add(new Feature("session-store", SessionStore.ENV_NAME));
        }
        if (fessConfig.isApiSearchSimilar()) {
            features.add(new Feature("similar-documents", FessConfig.API_SEARCH_SIMILAR));
        }
        if (fessConfig.isUserTagEnabled()) {
            features.add(new Feature("user-tag", FessConfig.USER_TAG_ENABLED));
        }
        if (fessConfig.isRankFusionEngineEnabled()) {
            features.add(new Feature("engine-rank-fusion", FessConfig.RANK_FUSION_ENGINE_ENABLED));
        }
        if (Boolean.parseBoolean(fessConfig.getSystemProperty(ChunkVectorHelper.SEMANTIC_SEARCH_ENABLED_PROPERTY, "false"))) {
            features.add(new Feature("semantic-search", ChunkVectorHelper.SEMANTIC_SEARCH_ENABLED_PROPERTY));
        }
        if (Boolean.parseBoolean(fessConfig.getSystemProperty(AbstractEmbeddingClient.CONTENT_CHUNKER_ENABLED_PROPERTY, "false"))) {
            features.add(new Feature("content-chunker", AbstractEmbeddingClient.CONTENT_CHUNKER_ENABLED_PROPERTY));
        }
        if (fessConfig.isRagChatEnabled()) {
            features.add(new Feature("ai-search-mode", FessConfig.RAG_CHAT_ENABLED));
        }
        if (fessConfig.isRagSummaryEnabled()) {
            features.add(new Feature("ai-summary", FessConfig.RAG_SUMMARY_ENABLED));
        }
        if (fessConfig.isBotChallengeEnabled()) {
            features.add(new Feature("bot-challenge", FessConfig.BOT_CHALLENGE_ENABLED));
        }
        return features;
    }

    /**
     * Tells whether this is the web application process.
     *
     * @return true in the web application process
     */
    protected boolean isWebappProcess() {
        return SystemUtil.isWebappProcess();
    }

    /**
     * Reads an environment variable.
     *
     * @param name the name of the variable
     * @return the value, or null if it is not set
     */
    protected String getEnv(final String name) {
        return System.getenv(name);
    }
}
