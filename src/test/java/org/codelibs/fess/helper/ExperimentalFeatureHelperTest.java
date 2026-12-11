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

import java.util.List;

import org.codelibs.fess.helper.ExperimentalFeatureHelper.Feature;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class ExperimentalFeatureHelperTest extends UnitFessTestCase {

    private boolean passkey;

    private boolean similar;

    private boolean userTag;

    private boolean engineFusion;

    private boolean ragChat;

    private boolean ragSummary;

    private boolean botChallenge;

    private String semanticSearch;

    private String contentChunker;

    private String sessionStore;

    private boolean webappProcess = true;

    @Override
    protected void setUp(final org.junit.jupiter.api.TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isPasskeyEnabled() {
                return passkey;
            }

            @Override
            public boolean isApiSearchSimilar() {
                return similar;
            }

            @Override
            public boolean isUserTagEnabled() {
                return userTag;
            }

            @Override
            public boolean isRankFusionEngineEnabled() {
                return engineFusion;
            }

            @Override
            public boolean isRagChatEnabled() {
                return ragChat;
            }

            @Override
            public boolean isRagSummaryEnabled() {
                return ragSummary;
            }

            @Override
            public boolean isBotChallengeEnabled() {
                return botChallenge;
            }

            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                if ("content_chunker.search.enabled".equals(key) && semanticSearch != null) {
                    return semanticSearch;
                }
                if ("content_chunker.enabled".equals(key) && contentChunker != null) {
                    return contentChunker;
                }
                return defaultValue;
            }
        });
    }

    private ExperimentalFeatureHelper helper() {
        return new ExperimentalFeatureHelper() {
            @Override
            protected boolean isWebappProcess() {
                return webappProcess;
            }

            @Override
            protected String getEnv(final String name) {
                return "FESS_SESSION_STORE".equals(name) ? sessionStore : null;
            }
        };
    }

    private void enableAll() {
        passkey = true;
        sessionStore = "opensearch";
        similar = true;
        userTag = true;
        engineFusion = true;
        semanticSearch = "TRUE";
        contentChunker = "true";
        ragChat = true;
        ragSummary = true;
        botChallenge = true;
    }

    @Test
    public void test_getEnabledFeatures_default() {
        assertEquals(List.of(), helper().getEnabledFeatures());
    }

    @Test
    public void test_getEnabledFeatures_all() {
        enableAll();
        assertEquals(List.of(new Feature("passkey", "passkey.enabled"), //
                new Feature("session-store", "FESS_SESSION_STORE"), //
                new Feature("similar-documents", "api.search.similar"), //
                new Feature("user-tag", "user.tag.enabled"), //
                new Feature("engine-rank-fusion", "rank.fusion.engine.enabled"), //
                new Feature("semantic-search", "content_chunker.search.enabled"), //
                new Feature("content-chunker", "content_chunker.enabled"), //
                new Feature("ai-search-mode", "rag.chat.enabled"), //
                new Feature("ai-summary", "rag.summary.enabled"), //
                new Feature("bot-challenge", "bot.challenge.enabled")), helper().getEnabledFeatures());
    }

    @Test
    public void test_getEnabledFeatures_aiSummaryOnly() {
        ragSummary = true;
        assertEquals(List.of(new Feature("ai-summary", "rag.summary.enabled")), helper().getEnabledFeatures());
    }

    @Test
    public void test_getEnabledFeatures_botChallengeOnly() {
        botChallenge = true;
        assertEquals(List.of(new Feature("bot-challenge", "bot.challenge.enabled")), helper().getEnabledFeatures());
    }

    @Test
    public void test_getEnabledFeatures_chunkerOnly() {
        contentChunker = "true";
        assertEquals(List.of(new Feature("content-chunker", "content_chunker.enabled")), helper().getEnabledFeatures());
    }

    @Test
    public void test_getEnabledFeatures_aiSearchModeOnly() {
        ragChat = true;
        assertEquals(List.of(new Feature("ai-search-mode", "rag.chat.enabled")), helper().getEnabledFeatures());
    }

    @Test
    public void test_getEnabledFeatures_sessionStoreCaseAndSpaces() {
        sessionStore = " OpenSearch ";
        assertEquals(List.of(new Feature("session-store", "FESS_SESSION_STORE")), helper().getEnabledFeatures());
    }

    @Test
    public void test_getEnabledFeatures_sessionStoreMemory() {
        sessionStore = "memory";
        assertEquals(List.of(), helper().getEnabledFeatures());
    }

    @Test
    public void test_init_warnsOncePerFeature() {
        passkey = true;
        userTag = true;
        final LogCapturingAppender appender = LogCapturingAppender.attach(ExperimentalFeatureHelper.class);
        try {
            helper().init();
            final List<String> warnings = appender.warnings();
            assertEquals(2, warnings.size());
            assertEquals("Experimental feature is enabled: feature=passkey, key=passkey.enabled. "
                    + "It may change or be removed in a future release. "
                    + "If you notice any issue, please let us know: https://discuss.codelibs.org/c/FessEN/", warnings.get(0));
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_init_childProcessIsSilent() {
        enableAll();
        webappProcess = false;
        final LogCapturingAppender appender = LogCapturingAppender.attach(ExperimentalFeatureHelper.class);
        try {
            helper().init();
            assertEquals(List.of(), appender.warnings());
        } finally {
            appender.detach();
        }
    }
}
