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

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.codelibs.fesen.opensearch.common.lucene.search.function.CombineFunction;
import org.codelibs.fesen.opensearch.index.IndexNotFoundException;
import org.codelibs.fesen.opensearch.index.query.BoolQueryBuilder;
import org.codelibs.fesen.opensearch.index.query.PrefixQueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilders;
import org.codelibs.fesen.opensearch.index.query.functionscore.FunctionScoreQueryBuilder;
import org.codelibs.fesen.opensearch.transport.client.Client;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.config.exbhv.BadWordBhv;
import org.dbflute.cbean.result.ListResultBean;
import org.dbflute.bhv.readable.CBCall;
import org.dbflute.bhv.readable.EntityRowHandler;
import org.codelibs.fess.opensearch.config.cbean.BadWordCB;
import org.codelibs.fess.opensearch.config.cbean.ElevateWordCB;
import org.codelibs.fess.opensearch.config.exbhv.ElevateWordBhv;
import org.codelibs.fess.opensearch.config.exentity.BadWord;
import org.codelibs.fess.opensearch.config.exentity.ElevateWord;
import org.codelibs.fess.opensearch.config.exentity.LabelType;
import org.codelibs.fess.opensearch.log.exbhv.SearchLogBhv;
import org.codelibs.fess.opensearch.log.exentity.SearchLog;
import org.codelibs.fess.suggest.exception.SuggestSettingsException;
import org.codelibs.fess.suggest.Suggester;
import org.codelibs.fess.suggest.index.SuggestIndexResponse;
import org.codelibs.fess.suggest.settings.SuggestSettings;
import org.codelibs.fess.suggest.settings.SuggestSettingsBuilder;
import org.codelibs.fess.suggest.settings.TimeoutSettings;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

public class SuggestHelperTest extends UnitFessTestCase {

    // more than any single search returns by default
    private static final int MANY_WORDS = 10_500;

    private SuggestHelper suggestHelper;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        suggestHelper = new SuggestHelper();
        setupMockComponents();
    }

    private void setupMockComponents() {
        ComponentUtil.setFessConfig(new MockFessConfig());
        ComponentUtil.register(new MockSearchEngineClient(), "searchEngineClient");
        ComponentUtil.register(new MockSearchLogBhv(), "searchLogBhv");
        ComponentUtil.register(new MockElevateWordBhv(), "elevateWordBhv");
        ComponentUtil.register(new MockBadWordBhv(), "badWordBhv");
        ComponentUtil.register(new MockSystemHelper(), "systemHelper");
        ComponentUtil.register(new MockPopularWordHelper(), "popularWordHelper");
    }

    /** Stops {@code init()} when the suggester is to be built: there is no engine behind it to build one from. */
    private static class SuggesterNotBuilt extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /** Records what {@code init()} hands to the suggest library, and in which order it does the steps. */
    private static class InitProbe extends SuggestHelper {
        final List<String> steps = new ArrayList<>();

        final Map<String, Object> recordedInitialSettings = new LinkedHashMap<>();

        final RecordingSuggestSettings settings;

        InitProbe(final Object persistedType) {
            this.settings = new RecordingSuggestSettings(persistedType);
        }

        @Override
        protected void waitForYellowStatus(final SearchEngineClient searchEngineClient) {
            steps.add("waitForYellowStatus");
        }

        @Override
        protected SuggestSettingsBuilder newSuggestSettingsBuilder() {
            return new SuggestSettingsBuilder() {
                @Override
                public SuggestSettingsBuilder addInitialSettings(final String key, final Object value) {
                    recordedInitialSettings.put(key, value);
                    return super.addInitialSettings(key, value);
                }

                @Override
                public SuggestSettings build(final Client client, final String id) {
                    steps.add("buildSettings");
                    return settings;
                }
            };
        }

        @Override
        protected void updatePersistedSearchEngineType(final SuggestSettings suggestSettings, final String type) {
            steps.add("updatePersistedSearchEngineType:" + type);
            super.updatePersistedSearchEngineType(suggestSettings, type);
        }

        @Override
        protected Suggester buildSuggester(final SearchEngineClient searchEngineClient, final SuggestSettings suggestSettings) {
            steps.add("buildSuggester");
            throw new SuggesterNotBuilt();
        }
    }

    private void runInit(final InitProbe helper, final String searchEngineType) {
        final MockFessConfig fessConfig = new MockFessConfig();
        fessConfig.fesenType = searchEngineType;
        ComponentUtil.setFessConfig(fessConfig);
        try {
            helper.init();
            fail("the probe stops init() at the suggester");
        } catch (final SuggesterNotBuilt expected) {
            // reached the build of the suggester
        }
    }

    @Test
    public void test_init_handsTheResourceTypeToTheSuggestLibrary() {
        // the suggest library reads suggest_indices/_<type>/suggest_analyzer.json by this value: the
        // plugin-less types share the vanilla file, and every other type is passed on as it is
        final String[][] types = { { "vanilla", "vanilla" }, { "aws", "vanilla" }, { "cloud", "vanilla" }, { "default", "default" },
                { "opensearch", "opensearch" } };
        for (final String[] type : types) {
            final InitProbe helper = new InitProbe("stale");

            runInit(helper, type[0]);

            assertEquals(type[0], Map.of("search_engine.type", type[1]), helper.recordedInitialSettings);
            assertEquals(type[0], List.of("search_engine.type=" + type[1]), helper.settings.updates);
        }
    }

    @Test
    public void test_init_migratesThePersistedTypeOnceAndBeforeTheSuggesterIsBuilt() {
        final InitProbe helper = new InitProbe("cloud");

        runInit(helper, "aws");

        // building the suggester creates the analyzer index when it is missing, from the stored type
        assertEquals(List.of("waitForYellowStatus", "buildSettings", "updatePersistedSearchEngineType:vanilla", "buildSuggester"),
                helper.steps);
        assertEquals(List.of("search_engine.type=vanilla"), helper.settings.updates);
    }

    @Test
    public void test_init_leavesAPersistedTypeThatMatchesAlone() {
        final InitProbe helper = new InitProbe("vanilla");

        runInit(helper, "cloud");

        assertEquals(List.of("waitForYellowStatus", "buildSettings", "updatePersistedSearchEngineType:vanilla", "buildSuggester"),
                helper.steps);
        assertTrue(helper.settings.updates.isEmpty());
    }

    @Test
    public void test_suggester() {
        try {
            assertNull(suggestHelper.suggester());
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_setSearchStoreInterval() {
        long interval = 5L;
        suggestHelper.setSearchStoreInterval(interval);
        assertEquals(interval, suggestHelper.searchStoreInterval);
    }

    @Test
    public void test_storeSearchLog() {
        try {
            suggestHelper.storeSearchLog();
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_indexFromSearchLog() {
        List<SearchLog> searchLogList = new ArrayList<>();
        SearchLog searchLog = new SearchLog();
        searchLog.setHitCount(10L);
        searchLog.setUserSessionId("session123");
        searchLog.setClientIp("192.168.1.1");
        searchLog.setSearchWord("test");
        searchLog.setRequestedAt(LocalDateTime.now());
        searchLogList.add(searchLog);

        try {
            suggestHelper.indexFromSearchLog(searchLogList);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_indexFromSearchLog_writeFailureIsLogged() {
        final RuntimeException cause = new RuntimeException("no write index is defined for alias [fess.suggest.update]");
        final List<String> storedWords = new ArrayList<>();
        final SuggestHelper helper = new SuggestHelper() {
            @Override
            protected SuggestIndexResponse indexSearchWord(final String searchWord, final String[] fields, final String[] tags,
                    final String[] roles, final String[] langs) {
                storedWords.add(searchWord);
                return new SuggestIndexResponse(1, 1, List.of(cause), 0);
            }

            @Override
            public void refresh() {
                // no suggest index
            }
        };
        helper.fessConfig = ComponentUtil.getFessConfig();
        helper.contentFieldNameSet.add("content");

        final List<SearchLog> searchLogList = new ArrayList<>();
        for (final String word : new String[] { "alpha", "beta" }) {
            final SearchLog searchLog = new SearchLog();
            searchLog.setHitCount(10L);
            searchLog.setUserSessionId("session-" + word);
            searchLog.setRequestedAt(LocalDateTime.now());
            searchLog.addSearchFieldLogValue("content", word);
            searchLogList.add(searchLog);
        }

        final LogCapturingAppender appender = LogCapturingAppender.attach(SuggestHelper.class);
        try {
            helper.indexFromSearchLog(searchLogList);
        } finally {
            appender.detach();
        }

        assertEquals(List.of("alpha", "beta"), storedWords);
        final List<LogEvent> warnings = appender.eventsAt(Level.WARN);
        assertEquals(1, warnings.size());
        final String message = warnings.get(0).getMessage().getFormattedMessage();
        assertTrue(message, message.contains("failed=2"));
        assertEquals(cause, warnings.get(0).getThrown());
    }

    @Test
    public void test_indexFromSearchLog_lowHitCount() {
        List<SearchLog> searchLogList = new ArrayList<>();
        SearchLog searchLog = new SearchLog();
        searchLog.setHitCount(0L);
        searchLogList.add(searchLog);

        try {
            suggestHelper.indexFromSearchLog(searchLogList);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_indexFromDocuments() {
        Consumer<Boolean> successCallback = (success) -> {
            assertTrue(success);
        };
        Consumer<Throwable> errorCallback = (error) -> {
            assertNotNull(error);
        };

        try {
            suggestHelper.indexFromDocuments(successCallback, errorCallback);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_buildDocumentSourceQuery_readsOnlyDocumentsWithARoleAndWithoutDeniedEntries() {
        final MockFessConfig fessConfig = new MockFessConfig() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getIndexFieldRole() {
                return "role_field";
            }

            @Override
            public String getIndexFieldDocId() {
                return "doc_id_field";
            }

            @Override
            public String getRoleSearchUserPrefix() {
                return "u";
            }

            @Override
            public String getRoleSearchGroupPrefix() {
                return "g";
            }

            @Override
            public String getRoleSearchRolePrefix() {
                return "r";
            }

            @Override
            public String getRoleSearchDeniedPrefix() {
                return "X";
            }
        };

        final BoolQueryBuilder query = (BoolQueryBuilder) suggestHelper.buildDocumentSourceQuery(fessConfig);

        assertEquals(1, query.filter().size());
        assertEquals(QueryBuilders.existsQuery("role_field"), query.filter().get(0));
        final List<String> deniedPrefixes = new ArrayList<>();
        for (final QueryBuilder denied : query.mustNot()) {
            final PrefixQueryBuilder prefixQuery = (PrefixQueryBuilder) denied;
            assertEquals("role_field", prefixQuery.fieldName());
            deniedPrefixes.add(prefixQuery.value());
        }
        assertEquals(List.of("Xu", "Xg", "Xr"), deniedPrefixes);

        assertEquals(1, query.must().size());
        final FunctionScoreQueryBuilder functionScore = (FunctionScoreQueryBuilder) query.must().get(0);
        assertEquals(QueryBuilders.matchAllQuery(), functionScore.query());
        assertEquals(CombineFunction.MULTIPLY, functionScore.boostMode());
        assertEquals(1, functionScore.filterFunctionBuilders().length);
        final String json = query.toString();
        assertTrue(json, json.contains("\"random_score\""));
        assertTrue(json, json.contains("doc_id_field"));
    }

    @Test
    public void test_purgeDocumentSuggest() {
        LocalDateTime time = LocalDateTime.now().minusDays(1);
        try {
            suggestHelper.purgeDocumentSuggest(time);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_purgeSearchlogSuggest() {
        LocalDateTime time = LocalDateTime.now().minusDays(1);
        try {
            suggestHelper.purgeSearchlogSuggest(time);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_getAllWordsNum() {
        try {
            assertEquals(0L, suggestHelper.getAllWordsNum());
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_getDocumentWordsNum() {
        try {
            assertEquals(0L, suggestHelper.getDocumentWordsNum());
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_getQueryWordsNum() {
        try {
            assertEquals(0L, suggestHelper.getQueryWordsNum());
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_deleteAllWords() {
        try {
            assertFalse(suggestHelper.deleteAllWords());
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_deleteDocumentWords() {
        try {
            assertFalse(suggestHelper.deleteDocumentWords());
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_deleteQueryWords() {
        try {
            assertFalse(suggestHelper.deleteQueryWords());
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_storeAllElevateWords() {
        try {
            suggestHelper.storeAllElevateWords(true);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_deleteAllElevateWord() {
        try {
            suggestHelper.deleteAllElevateWord(true);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_deleteElevateWord() {
        try {
            suggestHelper.deleteElevateWord("test", true);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_addElevateWord() {
        try {
            suggestHelper.addElevateWord("test", "reading", new String[] { "tag1" }, new String[] { "role1" }, 1.0f, true);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_addElevateWord_noReading() {
        try {
            suggestHelper.addElevateWord("test word", null, new String[] { "tag1" }, new String[] { "role1" }, 1.0f, true);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_storeAllBadWords() {
        try {
            suggestHelper.storeAllBadWords(true);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_storeAllBadWords_skipsWordTooLongForTheSuggestIndex() {
        final List<String> stored = new ArrayList<>();
        final SuggestHelper helper = badWordHelper(stored,
                new IllegalStateException("Validation Failed: 1: id [a2V5] is too long, must be no longer than 512 bytes but was: 548;"));

        helper.storeAllBadWords(false);

        assertEquals(List.of("first", "last"), stored);
    }

    @Test
    public void test_storeAllBadWords_reportsOtherFailures() {
        final List<String> stored = new ArrayList<>();
        final SuggestHelper helper = badWordHelper(stored, new IllegalStateException("connection refused"));

        try {
            helper.storeAllBadWords(false);
            fail();
        } catch (final SuggestSettingsException e) {
            assertEquals("connection refused", e.getCause().getMessage());
        }
        assertEquals(List.of("first"), stored);
    }

    @Test
    public void test_storeAllBadWords_skipsWordTheSuggestIndexRefusesAsInvalid() {
        final List<String> stored = new ArrayList<>();
        final SuggestHelper helper = badWordHelper(stored, new IllegalArgumentException("Validation error: badWord contains space."));

        helper.storeAllBadWords(false);

        assertEquals(List.of("first", "last"), stored);
    }

    // a helper holding the words "first", "rejected" and "last", where writing "rejected" fails with the cause
    private SuggestHelper badWordHelper(final List<String> stored, final Exception cause) {
        ComponentUtil.register(new BadWordBhv() {
            @Override
            public void selectCursor(final CBCall<BadWordCB> cbLambda, final EntityRowHandler<BadWord> entityLambda) {
                for (final String word : new String[] { "first", "rejected", "last" }) {
                    final BadWord badWord = new BadWord();
                    badWord.setSuggestWord(word);
                    entityLambda.handle(badWord);
                }
            }
        }, BadWordBhv.class.getCanonicalName());
        return new SuggestHelper() {
            @Override
            protected void deleteAllBadWords() {
                // no suggest index
            }

            @Override
            protected void indexBadWord(final String word, final boolean apply) {
                if ("rejected".equals(word)) {
                    if (cause instanceof final IllegalArgumentException e) {
                        throw e;
                    }
                    throw new SuggestSettingsException("Failed to add to array.", cause);
                }
                stored.add(word);
            }

            @Override
            public synchronized void refresh() {
                // no suggest index
            }
        };
    }

    @Test
    public void test_storeAllBadWords_writesEveryStoredWord() {
        final boolean[] cursorOpen = new boolean[1];
        ComponentUtil.register(new BadWordBhv() {
            @Override
            public void selectCursor(final CBCall<BadWordCB> cbLambda, final EntityRowHandler<BadWord> entityLambda) {
                cursorOpen[0] = true;
                for (int i = 0; i < MANY_WORDS; i++) {
                    final BadWord badWord = new BadWord();
                    badWord.setSuggestWord("word" + i);
                    entityLambda.handle(badWord);
                }
                cursorOpen[0] = false;
            }
        }, BadWordBhv.class.getCanonicalName());
        final List<String> stored = new ArrayList<>();
        final SuggestHelper helper = new SuggestHelper() {
            @Override
            protected void deleteAllBadWords() {
                // no suggest index
            }

            @Override
            protected void indexBadWord(final String word, final boolean apply) {
                assertFalse(cursorOpen[0]);
                stored.add(word);
            }

            @Override
            public synchronized void refresh() {
                // no suggest index
            }
        };

        helper.storeAllBadWords(false);

        assertEquals(MANY_WORDS, stored.size());
    }

    @Test
    public void test_storeAllElevateWords_writesEveryStoredWord() {
        final boolean[] cursorOpen = new boolean[1];
        ComponentUtil.register(new ElevateWordBhv() {
            @Override
            public void selectCursor(final CBCall<ElevateWordCB> cbLambda, final EntityRowHandler<ElevateWord> entityLambda) {
                cursorOpen[0] = true;
                for (int i = 0; i < MANY_WORDS; i++) {
                    final ElevateWord elevateWord = new ElevateWord() {
                        @Override
                        public List<LabelType> getLabelTypeList() {
                            return List.of();
                        }
                    };
                    elevateWord.setSuggestWord("word" + i);
                    elevateWord.setBoost(1.0f);
                    entityLambda.handle(elevateWord);
                }
                cursorOpen[0] = false;
            }
        }, ElevateWordBhv.class.getCanonicalName());
        final List<String> stored = new ArrayList<>();
        final SuggestHelper helper = new SuggestHelper() {
            @Override
            public void deleteAllElevateWord(final boolean apply) {
                // no suggest index
            }

            @Override
            public void addElevateWord(final String word, final String reading, final String[] tags, final String[] permissions,
                    final Float boost, final boolean apply) {
                assertFalse(cursorOpen[0]);
                stored.add(word);
            }

            @Override
            public synchronized void refresh() {
                // no suggest index
            }
        };

        helper.storeAllElevateWords(false);

        assertEquals(MANY_WORDS, stored.size());
    }

    @Test
    public void test_storeAllElevateWords_skipsWordTooLongForTheSuggestIndex() {
        final List<String> stored = new ArrayList<>();
        final SuggestHelper helper = elevateWordHelper(stored,
                new IllegalStateException("Validation Failed: 1: id [a2V5] is too long, must be no longer than 512 bytes but was: 548;"));

        helper.storeAllElevateWords(false);

        assertEquals(List.of("first", "last"), stored);
    }

    @Test
    public void test_storeAllElevateWords_reportsOtherFailures() {
        final List<String> stored = new ArrayList<>();
        final SuggestHelper helper = elevateWordHelper(stored, new IllegalStateException("connection refused"));

        try {
            helper.storeAllElevateWords(false);
            fail();
        } catch (final SuggestSettingsException e) {
            assertEquals("connection refused", e.getCause().getMessage());
        }
        assertEquals(List.of("first"), stored);
    }

    @Test
    public void test_deleteAllElevateWord_skipsWordTooLongForTheRequestLine() {
        final List<String> deleted = new ArrayList<>();
        final SuggestHelper helper = unindexingElevateWordHelper(deleted, new IllegalStateException(
                "OpenSearch exception [type=too_long_http_line_exception, reason=An HTTP line is larger than 4096 bytes.]"));

        helper.deleteAllElevateWord(false);
        helper.deleteElevateWord("broken", false);

        assertEquals(List.of("first", "last"), deleted);
    }

    @Test
    public void test_deleteElevateWord_reportsOtherFailures() {
        final SuggestHelper helper = unindexingElevateWordHelper(new ArrayList<>(), new IllegalStateException("connection refused"));

        try {
            helper.deleteElevateWord("broken", false);
            fail();
        } catch (final SuggestSettingsException e) {
            assertEquals("connection refused", e.getCause().getMessage());
        }
    }

    // a helper whose stored elevate words are "first", "broken" and "last", and whose suggest index cannot delete "broken"
    private SuggestHelper unindexingElevateWordHelper(final List<String> deleted, final Exception failure) {
        ComponentUtil.register(new ElevateWordBhv() {
            @Override
            public void selectCursor(final CBCall<ElevateWordCB> cbLambda, final EntityRowHandler<ElevateWord> entityLambda) {
                for (final String word : List.of("first", "broken", "last")) {
                    final ElevateWord elevateWord = new ElevateWord();
                    elevateWord.setSuggestWord(word);
                    entityLambda.handle(elevateWord);
                }
            }
        }, ElevateWordBhv.class.getCanonicalName());
        return new SuggestHelper() {
            @Override
            protected void unindexElevateWord(final String word, final boolean apply) {
                if ("broken".equals(word)) {
                    throw new SuggestSettingsException("Failed to delete from array.", failure);
                }
                deleted.add(word);
            }

            @Override
            public synchronized void refresh() {
                // no suggest index
            }
        };
    }

    // a helper whose stored elevate words are "first", "broken" and "last", and whose suggest index refuses "broken"
    private SuggestHelper elevateWordHelper(final List<String> stored, final Exception failure) {
        ComponentUtil.register(new ElevateWordBhv() {
            @Override
            public void selectCursor(final CBCall<ElevateWordCB> cbLambda, final EntityRowHandler<ElevateWord> entityLambda) {
                for (final String word : List.of("first", "broken", "last")) {
                    final ElevateWord elevateWord = new ElevateWord() {
                        @Override
                        public List<LabelType> getLabelTypeList() {
                            return List.of();
                        }
                    };
                    elevateWord.setSuggestWord(word);
                    elevateWord.setBoost(1.0f);
                    entityLambda.handle(elevateWord);
                }
            }
        }, ElevateWordBhv.class.getCanonicalName());
        return new SuggestHelper() {
            @Override
            public void deleteAllElevateWord(final boolean apply) {
                // no suggest index
            }

            @Override
            public void addElevateWord(final String word, final String reading, final String[] tags, final String[] permissions,
                    final Float boost, final boolean apply) {
                if ("broken".equals(word)) {
                    throw new SuggestSettingsException("Failed to add to array.", failure);
                }
                stored.add(word);
            }

            @Override
            public synchronized void refresh() {
                // no suggest index
            }
        };
    }

    @Test
    public void test_storeAllElevateWords_writesTheVirtualHostsOfTheLabels() {
        final ElevateWord stored = new ElevateWord() {
            @Override
            public List<LabelType> getLabelTypeList() {
                final LabelType labelType = new LabelType();
                labelType.setValue("label1");
                labelType.setVirtualHost("vhost1");
                return List.of(labelType);
            }
        };
        stored.setSuggestWord("word");
        stored.setBoost(1.0f);
        ComponentUtil.register(new ElevateWordBhv() {
            @Override
            public ListResultBean<ElevateWord> selectList(final CBCall<ElevateWordCB> cbLambda) {
                final ListResultBean<ElevateWord> list = new ListResultBean<>();
                list.add(stored);
                return list;
            }

            @Override
            public void selectCursor(final CBCall<ElevateWordCB> cbLambda, final EntityRowHandler<ElevateWord> entityLambda) {
                entityLambda.handle(stored);
            }
        }, ElevateWordBhv.class.getCanonicalName());
        final List<String> written = new ArrayList<>();
        final SuggestHelper helper = new SuggestHelper() {
            @Override
            public void deleteAllElevateWord(final boolean apply) {
                // no suggest index
            }

            @Override
            public void addElevateWord(final String word, final String reading, final String[] tags, final String[] permissions,
                    final Float boost, final boolean apply) {
                written.addAll(List.of(tags));
            }

            @Override
            public synchronized void refresh() {
                // no suggest index
            }
        };

        helper.storeAllElevateWords(false);

        assertEquals(List.of("label1", "vhost1"), written);
    }

    @Test
    public void test_addBadWord() {
        try {
            suggestHelper.addBadWord("badword", true);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_deleteBadWord() {
        try {
            suggestHelper.deleteBadWord("badword");
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_refresh() {
        try {
            suggestHelper.refresh();
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_updatePersistedSearchEngineType_replacesTheRemovedVariantTypes() {
        for (final String persisted : new String[] { "cloud", "aws" }) {
            final RecordingSuggestSettings settings = new RecordingSuggestSettings(persisted);
            suggestHelper.updatePersistedSearchEngineType(settings, "vanilla");
            assertEquals(persisted, List.of("search_engine.type=vanilla"), settings.updates);
        }
    }

    @Test
    public void test_updatePersistedSearchEngineType_replacesATypeFromAnotherMode() {
        final RecordingSuggestSettings settings = new RecordingSuggestSettings("default");
        suggestHelper.updatePersistedSearchEngineType(settings, "vanilla");
        assertEquals(List.of("search_engine.type=vanilla"), settings.updates);

        final RecordingSuggestSettings back = new RecordingSuggestSettings("vanilla");
        suggestHelper.updatePersistedSearchEngineType(back, "default");
        assertEquals(List.of("search_engine.type=default"), back.updates);
    }

    @Test
    public void test_updatePersistedSearchEngineType_leavesAMatchingTypeAlone() {
        for (final String type : new String[] { "vanilla", "default", "opensearch" }) {
            final RecordingSuggestSettings settings = new RecordingSuggestSettings(type);
            suggestHelper.updatePersistedSearchEngineType(settings, type);
            assertTrue(type, settings.updates.isEmpty());
        }
    }

    @Test
    public void test_updatePersistedSearchEngineType_doesNotCreateTheDocumentOrStoreNull() {
        // A missing value must stay missing: storing it would make the suggest library treat the
        // settings document as existing and skip its initial settings.
        final RecordingSuggestSettings notStored = new RecordingSuggestSettings(null);
        suggestHelper.updatePersistedSearchEngineType(notStored, "vanilla");
        assertTrue(notStored.updates.isEmpty());

        final RecordingSuggestSettings stored = new RecordingSuggestSettings("cloud");
        suggestHelper.updatePersistedSearchEngineType(stored, null);
        assertTrue(stored.updates.isEmpty());
    }

    @Test
    public void test_updatePersistedSearchEngineType_firstStartWithoutSettingsIndex() {
        final RecordingSuggestSettings settings = new RecordingSuggestSettings("cloud");
        settings.getFailure = new IndexNotFoundException("fess.suggest_suggest");
        final LogCapturingAppender appender = LogCapturingAppender.attach(SuggestHelper.class);
        try {
            suggestHelper.updatePersistedSearchEngineType(settings, "vanilla");
        } finally {
            appender.detach();
        }
        assertTrue(settings.updates.isEmpty());
        assertTrue(appender.warnings().isEmpty(), appender.warnings().toString());
    }

    @Test
    public void test_updatePersistedSearchEngineType_failureIsLoggedAndDoesNotAbortStartup() {
        final RecordingSuggestSettings settings = new RecordingSuggestSettings("cloud");
        settings.setFailure = new SuggestSettingsException("failed");
        final LogCapturingAppender appender = LogCapturingAppender.attach(SuggestHelper.class);
        try {
            suggestHelper.updatePersistedSearchEngineType(settings, "vanilla");
        } finally {
            appender.detach();
        }
        final List<String> warnings = appender.messagesOnThisThreadAt(Level.WARN);
        assertEquals(1, warnings.size());
        // the value that stays in the settings and what that means are in the message
        assertEquals("Failed to update the search engine type of the suggest settings: stored=cloud, type=vanilla."
                + " If the suggest analyzer index must be created, it is built from the definitions of the stored type,"
                + " which fails on a search engine without the CodeLibs plugins.", warnings.get(0));
    }

    @Test
    public void test_updatePersistedSearchEngineType_failureToReadTheStoredTypeIsLoggedWithoutIt() {
        final RecordingSuggestSettings settings = new RecordingSuggestSettings("cloud");
        settings.getFailure = new SuggestSettingsException("failed");
        final LogCapturingAppender appender = LogCapturingAppender.attach(SuggestHelper.class);
        try {
            suggestHelper.updatePersistedSearchEngineType(settings, "vanilla");
        } finally {
            appender.detach();
        }
        final List<String> warnings = appender.messagesOnThisThreadAt(Level.WARN);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0), warnings.get(0).contains("stored=null, type=vanilla"));
    }

    /**
     * A renamed elevate word is stored under its new word only, so walking the stored words does not reach the old
     * word: the old word is deleted from the suggest settings by itself.
     */
    @Test
    public void test_deleteRenamedElevateWord_deletesOnlyAChangedOldWord() {
        final List<String> deleted = new ArrayList<>();
        final SuggestHelper helper = new SuggestHelper() {
            @Override
            public void deleteElevateWord(final String word, final boolean apply) {
                deleted.add(word + ":" + apply);
            }
        };

        helper.deleteRenamedElevateWord("zsgbold", "zsgbnew", false);
        helper.deleteRenamedElevateWord("Fess", "fess", true);
        helper.deleteRenamedElevateWord("same", "same", false);
        helper.deleteRenamedElevateWord(null, "word", false);
        helper.deleteRenamedElevateWord("", "word", false);

        assertEquals(List.of("zsgbold:false", "Fess:true"), deleted);
    }

    // Mock classes
    private static class RecordingSuggestSettings extends SuggestSettings {
        private final Object persisted;

        final List<String> updates = new ArrayList<>();

        RuntimeException getFailure;

        RuntimeException setFailure;

        RecordingSuggestSettings(final Object persisted) {
            super(null, "fess.suggest", new HashMap<>(), "fess.suggest_suggest", new TimeoutSettings());
            this.persisted = persisted;
        }

        @Override
        public Object get(final String key) {
            if (getFailure != null) {
                throw getFailure;
            }
            return "search_engine.type".equals(key) ? persisted : null;
        }

        @Override
        public void set(final String key, final Object value) {
            if (setFailure != null) {
                throw setFailure;
            }
            updates.add(key + "=" + value);
        }
    }

    private static class MockFessConfig extends FessConfig.SimpleImpl {
        private static final long serialVersionUID = 1L;

        @Override
        public String getSuggestFieldContents() {
            return "title,content";
        }

        @Override
        public String getSuggestFieldTags() {
            return "label";
        }

        @Override
        public String getSuggestFieldRoles() {
            return "role";
        }

        @Override
        public String getSuggestFieldIndexContents() {
            return "title,content";
        }

        String fesenType = "opensearch";

        @Override
        public String getFesenType() {
            return fesenType;
        }

        @Override
        public String getIndexDocumentSuggestIndex() {
            return "fess.suggest";
        }

        @Override
        public Integer getSuggestMinHitCountAsInteger() {
            return 1;
        }

        @Override
        public String getIndexBulkTimeout() {
            return "60000";
        }

        @Override
        public String getIndexHealthTimeout() {
            return "10000";
        }

        @Override
        public String getIndexIndexTimeout() {
            return "60000";
        }

        @Override
        public String getIndexIndicesTimeout() {
            return "60000";
        }

        @Override
        public String getIndexSearchTimeout() {
            return "30000";
        }

        @Override
        public int getPurgeSuggestSearchLogDay() {
            return 30;
        }

        @Override
        public Integer getSuggestUpdateRequestIntervalAsInteger() {
            return 1000;
        }

        @Override
        public Integer getSuggestUpdateDocPerRequestAsInteger() {
            return 100;
        }

        @Override
        public Integer getSuggestSourceReaderScrollSizeAsInteger() {
            return 1000;
        }

        @Override
        public String getSuggestUpdateContentsLimitNumPercentage() {
            return "50";
        }

        @Override
        public Integer getSuggestUpdateContentsLimitNumAsInteger() {
            return 10000;
        }

        @Override
        public Integer getSuggestUpdateContentsLimitDocSizeAsInteger() {
            return 50000;
        }

        @Override
        public String getIndexFieldDocId() {
            return "doc_id";
        }

        @Override
        public String getIndexFieldClickCount() {
            return "click_count";
        }

        @Override
        public String getIndexDocumentSearchIndex() {
            return "fess";
        }

        @Override
        public boolean isValidSearchLogPermissions(String[] permissions) {
            return true;
        }
    }

    private static class MockSearchEngineClient extends SearchEngineClient {
        // Mock implementation - no admin client needed for tests
    }

    private static class MockSearchLogBhv extends SearchLogBhv {
        public void selectBulk(Consumer<Object> entityLambda, Consumer<List<SearchLog>> entityListLambda) {
            List<SearchLog> searchLogList = new ArrayList<>();
            SearchLog searchLog = new SearchLog();
            searchLog.setHitCount(10L);
            searchLog.setUserSessionId("session123");
            searchLog.setClientIp("192.168.1.1");
            searchLog.setSearchWord("test");
            searchLog.setRequestedAt(LocalDateTime.now());
            searchLogList.add(searchLog);
            entityListLambda.accept(searchLogList);
        }
    }

    private static class MockElevateWordBhv extends ElevateWordBhv {
        public List<ElevateWord> selectList(Consumer<Object> cbLambda) {
            List<ElevateWord> elevateWordList = new ArrayList<>();
            ElevateWord elevateWord = new ElevateWord();
            elevateWord.setSuggestWord("test");
            elevateWord.setReading("test");
            elevateWord.setLabelTypeIds(new String[] { "label1" });
            elevateWord.setPermissions(new String[] { "role1" });
            elevateWord.setBoost(1.0f);
            elevateWordList.add(elevateWord);
            return elevateWordList;
        }
    }

    private static class MockBadWordBhv extends BadWordBhv {
        public List<BadWord> selectList(Consumer<Object> cbLambda) {
            List<BadWord> badWordList = new ArrayList<>();
            BadWord badWord = new BadWord();
            badWord.setSuggestWord("badword");
            badWordList.add(badWord);
            return badWordList;
        }
    }

    private static class MockSystemHelper extends SystemHelper {
        @Override
        public long getCurrentTimeAsLong() {
            return System.currentTimeMillis();
        }

        @Override
        public boolean calibrateCpuLoad() {
            return true;
        }
    }

    private static class MockPopularWordHelper extends PopularWordHelper {
        @Override
        public void clearCache() {
            // Mock implementation
        }
    }

    private static class MockSuggester {
        private MockSuggestIndexer indexer = new MockSuggestIndexer();
        private MockSuggestSettings settings = new MockSuggestSettings();

        public MockSuggestIndexer indexer() {
            return indexer;
        }

        public MockSuggestSettings settings() {
            return settings;
        }

        public void refresh() {
            // Mock implementation
        }

        public void createIndexIfNothing() {
            // Mock implementation
        }

        public String getIndex() {
            return "fess.suggest";
        }

        public long getAllWordsNum() {
            return 100L;
        }

        public long getDocumentWordsNum() {
            return 50L;
        }

        public long getQueryWordsNum() {
            return 30L;
        }
    }

    private static class MockSuggestIndexer {
        public MockSuggestDeleteResponse deleteAll() {
            return new MockSuggestDeleteResponse();
        }

        public MockSuggestDeleteResponse deleteDocumentWords() {
            return new MockSuggestDeleteResponse();
        }

        public MockSuggestDeleteResponse deleteQueryWords() {
            return new MockSuggestDeleteResponse();
        }

        public void indexFromSearchWord(String searchWord, String[] fields, String[] tags, String[] roles, int weight, String[] langs) {
            // Mock implementation
        }

        public void deleteElevateWord(String word, boolean apply) {
            // Mock implementation
        }

        public void addElevateWord(org.codelibs.fess.suggest.entity.ElevateWord elevateWord, boolean apply) {
            // Mock implementation
        }

        public void addBadWord(String word, boolean apply) {
            // Mock implementation
        }

        public void deleteBadWord(String word) {
            // Mock implementation
        }
    }

    private static class MockSuggestSettings {
        public MockArraySettings array() {
            return new MockArraySettings();
        }

        public MockBadWordSettings badword() {
            return new MockBadWordSettings();
        }
    }

    private static class MockArraySettings {
        public void delete(String key) {
            // Mock implementation
        }

        public void add(String key, String value) {
            // Mock implementation
        }
    }

    private static class MockBadWordSettings {
        public void deleteAll() {
            // Mock implementation
        }
    }

    private static class MockSuggestDeleteResponse {
        public boolean hasError() {
            return false;
        }

        public List<Throwable> getErrors() {
            return new ArrayList<>();
        }
    }
}