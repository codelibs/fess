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

import static org.codelibs.core.stream.StreamUtil.split;
import static org.codelibs.core.stream.StreamUtil.stream;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.lang.ThreadUtil;
import org.codelibs.core.misc.Pair;
import org.codelibs.fess.Constants;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.config.exbhv.BadWordBhv;
import org.codelibs.fess.opensearch.config.exbhv.ElevateWordBhv;
import org.codelibs.fess.opensearch.config.exentity.BadWord;
import org.codelibs.fess.opensearch.config.exentity.ElevateWord;
import org.codelibs.fess.opensearch.log.exbhv.SearchLogBhv;
import org.codelibs.fess.opensearch.log.exentity.SearchLog;
import org.codelibs.fess.suggest.Suggester;
import org.codelibs.fess.suggest.constants.FieldNames;
import org.codelibs.fess.suggest.entity.SuggestItem;
import org.codelibs.fess.suggest.exception.SuggestSettingsException;
import org.codelibs.fess.suggest.index.SuggestDeleteResponse;
import org.codelibs.fess.suggest.index.SuggestIndexResponse;
import org.codelibs.fess.suggest.index.contents.document.ESSourceReader;
import org.codelibs.fess.suggest.settings.SuggestSettings;
import org.codelibs.fess.suggest.settings.SuggestSettingsBuilder;
import org.codelibs.fess.suggest.util.SuggestUtil;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fesen.opensearch.common.lucene.search.function.CombineFunction;
import org.codelibs.fesen.opensearch.index.IndexNotFoundException;
import org.codelibs.fesen.opensearch.index.query.BoolQueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilders;
import org.codelibs.fesen.opensearch.index.query.functionscore.FunctionScoreQueryBuilder;
import org.codelibs.fesen.opensearch.index.query.functionscore.ScoreFunctionBuilders;
import org.codelibs.fesen.opensearch.search.sort.SortBuilders;

import jakarta.annotation.PostConstruct;

/**
 * Helper class for managing the suggest feature.
 * This class provides methods for initializing the suggester, indexing data from
 * various sources, and managing elevate words and bad words.
 */
public class SuggestHelper {
    /**
     * Constructs a new suggest helper.
     */
    public SuggestHelper() {
        // do nothing
    }

    private static final Logger logger = LogManager.getLogger(SuggestHelper.class);

    /** The separator for text content. */
    protected static final String TEXT_SEP = " ";

    /** The key of the search engine type in the suggest settings document. */
    protected static final String SEARCH_ENGINE_TYPE_KEY = "search_engine.type";

    /** The suggester instance for handling suggest operations. */
    protected Suggester suggester;

    /** The Fess configuration for accessing system settings. */
    protected FessConfig fessConfig;

    /** The set of field names for content. */
    protected final Set<String> contentFieldNameSet = new HashSet<>();

    /** The set of field names for tags. */
    protected final Set<String> tagFieldNameSet = new HashSet<>();

    /** The set of field names for roles. */
    protected final Set<String> roleFieldNameSet = new HashSet<>();

    /** The list of content field names. */
    protected List<String> contentFieldList;

    /** The popular word helper for handling popular words. */
    protected PopularWordHelper popularWordHelper = null;

    /** The interval for storing search logs. */
    protected long searchStoreInterval = 1; // min

    /**
     * Initializes the SuggestHelper.
     * This method sets up the suggester, configures field names, and initializes
     * the connection to the search engine.
     */
    @PostConstruct
    public void init() {
        if (logger.isDebugEnabled()) {
            logger.debug("Initializing {}", this.getClass().getSimpleName());
        }
        fessConfig = ComponentUtil.getFessConfig();
        split(fessConfig.getSuggestFieldContents(), ",")
                .of(stream -> stream.filter(StringUtil::isNotBlank).forEach(contentFieldNameSet::add));
        split(fessConfig.getSuggestFieldTags(), ",").of(stream -> stream.filter(StringUtil::isNotBlank).forEach(tagFieldNameSet::add));
        split(fessConfig.getSuggestFieldRoles(), ",").of(stream -> stream.filter(StringUtil::isNotBlank).forEach(roleFieldNameSet::add));
        contentFieldList = Arrays.asList(stream(fessConfig.getSuggestFieldContents()).get(stream -> stream.toArray(n -> new String[n])));

        final SearchEngineClient searchEngineClient = ComponentUtil.getSearchEngineClient();
        waitForYellowStatus(searchEngineClient);

        final String resourceType = fessConfig.getFesenResourceType();
        final SuggestSettingsBuilder settingsBuilder = newSuggestSettingsBuilder();
        settingsBuilder.addInitialSettings(SEARCH_ENGINE_TYPE_KEY, resourceType);
        settingsBuilder.bulkTimeout(fessConfig.getIndexBulkTimeout());
        settingsBuilder.clusterTimeout(fessConfig.getIndexHealthTimeout());
        settingsBuilder.indexTimeout(fessConfig.getIndexIndexTimeout());
        settingsBuilder.indicesTimeout(fessConfig.getIndexIndicesTimeout());
        settingsBuilder.searchTimeout(fessConfig.getIndexSearchTimeout());
        settingsBuilder.setSettingsIndexName(fessConfig.getIndexDocumentSuggestIndex() + "_suggest");
        final SuggestSettings suggestSettings = settingsBuilder.build(searchEngineClient, fessConfig.getIndexDocumentSuggestIndex());
        updatePersistedSearchEngineType(suggestSettings, resourceType);
        suggester = buildSuggester(searchEngineClient, suggestSettings);
        if (ComponentUtil.hasPopularWordHelper()) {
            popularWordHelper = ComponentUtil.getPopularWordHelper();
        }
        try {
            suggester.settings().array().delete(SuggestSettings.DefaultKeys.SUPPORTED_FIELDS);
            split(fessConfig.getSuggestFieldIndexContents(), ",").of(stream -> stream.filter(StringUtil::isNotBlank).forEach(field -> {
                try {
                    suggester.settings().array().add(SuggestSettings.DefaultKeys.SUPPORTED_FIELDS, field);
                } catch (final SuggestSettingsException e) {
                    logger.warn("Failed to add suggest field: field={}", field, e);
                }
            }));
            suggester.createIndexIfNothing();
        } catch (final Exception e) {
            logger.warn("Failed to initialize Suggester.", e);
        }
    }

    /**
     * Waits for the cluster to reach yellow status.
     *
     * @param searchEngineClient the search engine client
     */
    protected void waitForYellowStatus(final SearchEngineClient searchEngineClient) {
        searchEngineClient.admin()
                .cluster()
                .prepareHealth()
                .setWaitForYellowStatus()
                .execute()
                .actionGet(fessConfig.getIndexHealthTimeout());
    }

    /**
     * Creates the builder of the suggest settings.
     *
     * @return the settings builder
     */
    protected SuggestSettingsBuilder newSuggestSettingsBuilder() {
        return SuggestSettings.builder();
    }

    /**
     * Builds the suggester, which creates the suggest analyzer index from the definitions of the
     * search engine type stored in the settings if the index is missing.
     *
     * @param searchEngineClient the search engine client
     * @param suggestSettings the suggest settings
     * @return the suggester
     */
    protected Suggester buildSuggester(final SearchEngineClient searchEngineClient, final SuggestSettings suggestSettings) {
        return Suggester.builder().settings(suggestSettings).build(searchEngineClient, fessConfig.getIndexDocumentSuggestIndex());
    }

    /**
     * Brings the {@code search_engine.type} stored in an existing suggest settings document in line
     * with the current resource type.
     * <p>
     * The suggest library reads {@code suggest_indices/_<type>/suggest_analyzer.json} by that stored
     * value, and {@code addInitialSettings} seeds it only when the settings document is created.
     * An installation created with {@code cloud} or {@code aws} therefore keeps a value that no
     * longer names a resource directory, and the analyzer index would be rebuilt from the default
     * file, whose tokenizers need the CodeLibs plugins. This has to run before the suggester is
     * built, because building it creates the analyzer index if it is missing.
     * </p>
     *
     * @param settings the suggest settings, not yet initialized
     * @param type the resource type to store
     */
    protected void updatePersistedSearchEngineType(final SuggestSettings settings, final String type) {
        Object persisted = null;
        try {
            persisted = settings.get(SEARCH_ENGINE_TYPE_KEY);
            if (persisted != null && type != null && !type.equals(persisted.toString())) {
                settings.set(SEARCH_ENGINE_TYPE_KEY, type);
                logger.info("Updated the search engine type of the suggest settings: {} -> {}", persisted, type);
            }
        } catch (final IndexNotFoundException e) {
            // first start: the initial settings are stored when the suggester is built
            if (logger.isDebugEnabled()) {
                logger.debug("The suggest settings index does not exist yet: {}", settings.getSettingsIndexName());
            }
        } catch (final Exception e) {
            logger.warn("Failed to update the search engine type of the suggest settings: stored={}, type={}. If the suggest analyzer index"
                    + " must be created, it is built from the definitions of the stored type, which fails on a search engine"
                    + " without the CodeLibs plugins.", persisted, type, e);
        }
    }

    /**
     * Gets the suggester instance.
     *
     * @return The suggester instance.
     */
    public Suggester suggester() {
        return suggester;
    }

    /**
     * Stores search logs in the suggest index.
     */
    public void storeSearchLog() {
        final SearchLogBhv searchLogBhv = ComponentUtil.getComponent(SearchLogBhv.class);

        searchLogBhv.selectBulk(cb -> {
            final String from = LocalDateTime.now().minusDays(fessConfig.getPurgeSuggestSearchLogDay()).format(DateTimeFormatter.ISO_DATE);
            cb.query().addQuery(QueryBuilders.rangeQuery("requestedAt").gte(from));
            cb.query().addOrderBy_RequestedAt_Asc();
            cb.specify().columnAccessType();
            cb.specify().columnUserSessionId();
            cb.specify().columnHitCount();
            cb.specify().columnClientIp();
            cb.specify().columnSearchWord();
            cb.specify().columnRequestedAt();
            cb.specify().columnHitCount();
            cb.specify().columnVirtualHost();
            cb.specify().columnLanguages();
            cb.specify().columnRoles();
            cb.specify().doColumn("searchField.*");
        }, this::indexFromSearchLog);
    }

    /**
     * Indexes suggest data from a list of search logs.
     *
     * @param searchLogList The list of search logs to index.
     */
    public void indexFromSearchLog(final List<SearchLog> searchLogList) {
        final Map<String, LocalDateTime> duplicateSessionMap = new HashMap<>();
        final List<Throwable> failures = new ArrayList<>();
        searchLogList.stream().forEach(searchLog -> {
            if (searchLog.getHitCount() == null
                    || searchLog.getHitCount().longValue() < fessConfig.getSuggestMinHitCountAsInteger().longValue()) {
                return;
            }

            final String sessionId;
            if (searchLog.getUserSessionId() != null) {
                sessionId = searchLog.getUserSessionId();
            } else if (Constants.SEARCH_LOG_ACCESS_TYPE_WEB.equals(searchLog.getAccessType())) {
                sessionId = searchLog.getClientIp();
            } else {
                sessionId = searchLog.getClientIp() + '_' + searchLog.getSearchWord();
            }

            final LocalDateTime requestedAt = searchLog.getRequestedAt();
            if (sessionId == null || duplicateSessionMap.containsKey(sessionId)
                    && duplicateSessionMap.get(sessionId).plusMinutes(searchStoreInterval).isAfter(requestedAt)) {
                return;
            }

            final StringBuilder sb = new StringBuilder(100);
            final List<String> fields = new ArrayList<>();
            final List<String> tags = new ArrayList<>();
            final List<String> roles = new ArrayList<>();

            for (final Pair<String, String> searchFieldLog : searchLog.getSearchFieldLogList()) {
                final String name = searchFieldLog.getFirst();
                if (contentFieldNameSet.contains(name)) {
                    if (sb.length() > 0) {
                        sb.append(TEXT_SEP);
                    }
                    sb.append(searchFieldLog.getSecond());
                    fields.add(name);
                } else if (tagFieldNameSet.contains(name)) {
                    tags.add(searchFieldLog.getSecond());
                } else if (roleFieldNameSet.contains(name)) {
                    roles.add(searchFieldLog.getSecond());
                }
            }

            final String virtualHost = searchLog.getVirtualHost();
            if (virtualHost != null) {
                tags.add(virtualHost);
            }

            if (sb.length() > 0) {
                final String[] langs = searchLog.getLanguages() == null ? new String[] {} : searchLog.getLanguages().split(",");
                stream(searchLog.getRoles()).of(stream -> stream.forEach(role -> roles.add(role)));
                if (fessConfig.isValidSearchLogPermissions(roles.toArray(new String[roles.size()]))) {
                    final SuggestIndexResponse response = indexSearchWord(sb.toString(), fields.toArray(new String[fields.size()]),
                            tags.toArray(new String[tags.size()]), roles.toArray(new String[roles.size()]), langs);
                    if (response.hasError()) {
                        failures.add(response.getErrors().get(0));
                    }
                    duplicateSessionMap.put(sessionId, requestedAt);
                }
            }
        });
        if (!failures.isEmpty()) {
            logger.warn("Failed to store search words in the suggest index: failed={}", failures.size(), failures.get(0));
        }
        refresh();
    }

    /**
     * Stores one search word in the suggest index.
     *
     * @param searchWord The search word.
     * @param fields The fields the word was searched in.
     * @param tags The tags.
     * @param roles The roles.
     * @param langs The languages.
     * @return The response of the suggest indexer.
     */
    protected SuggestIndexResponse indexSearchWord(final String searchWord, final String[] fields, final String[] tags,
            final String[] roles, final String[] langs) {
        return suggester.indexer().indexFromSearchWord(searchWord, fields, tags, roles, 1, langs);
    }

    /**
     * Indexes suggest data from documents.
     *
     * @param success A callback for successful indexing.
     * @param error   A callback for indexing errors.
     */
    public void indexFromDocuments(final Consumer<Boolean> success, final Consumer<Throwable> error) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final long interval = fessConfig.getSuggestUpdateRequestIntervalAsInteger().longValue();
        final int docPerReq = fessConfig.getSuggestUpdateDocPerRequestAsInteger();
        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
        suggester.indexer().indexFromDocument(() -> {
            final ESSourceReader reader = new ESSourceReader(ComponentUtil.getSearchEngineClient(), suggester.settings(),
                    fessConfig.getIndexDocumentSearchIndex());
            reader.setScrollSize(fessConfig.getSuggestSourceReaderScrollSizeAsInteger());
            reader.setLimitDocNumPercentage(fessConfig.getSuggestUpdateContentsLimitNumPercentage());
            reader.setLimitNumber(fessConfig.getSuggestUpdateContentsLimitNumAsInteger());
            reader.setLimitOfDocumentSize(fessConfig.getSuggestUpdateContentsLimitDocSizeAsInteger());

            reader.setQuery(buildDocumentSourceQuery(fessConfig));
            reader.addSort(SortBuilders.fieldSort(fessConfig.getIndexFieldClickCount()));
            reader.addSort(SortBuilders.scoreSort());
            return reader;
        }, docPerReq, () -> {
            systemHelper.calibrateCpuLoad();
            ThreadUtil.sleep(interval);
        }).then(response -> {
            refresh();
            success.accept(true);
        }).error(t -> error.accept(t));
    }

    /**
     * Builds the query that selects the documents suggest words are read from.
     * A document is read only if it has a role value and carries no denied entry, because search
     * hides a document without a role from everyone and a document with a denied entry from the
     * denied user, while suggest words are offered through any of the roles that were copied from the document.
     * The documents are read in random order.
     *
     * @param fessConfig The Fess configuration.
     * @return The query for the document reader.
     */
    protected QueryBuilder buildDocumentSourceQuery(final FessConfig fessConfig) {
        final String roleField = fessConfig.getIndexFieldRole();
        final String deniedPrefix = fessConfig.getRoleSearchDeniedPrefix();
        final BoolQueryBuilder query = QueryBuilders.boolQuery().filter(QueryBuilders.existsQuery(roleField));
        for (final String prefix : new String[] { fessConfig.getRoleSearchUserPrefix(), fessConfig.getRoleSearchGroupPrefix(),
                fessConfig.getRoleSearchRolePrefix() }) {
            query.mustNot(QueryBuilders.prefixQuery(roleField, deniedPrefix + prefix));
        }
        return query
                .must(QueryBuilders
                        .functionScoreQuery(QueryBuilders.matchAllQuery(),
                                new FunctionScoreQueryBuilder.FilterFunctionBuilder[] {
                                        new FunctionScoreQueryBuilder.FilterFunctionBuilder(ScoreFunctionBuilders.randomFunction()
                                                .seed(ComponentUtil.getSystemHelper().getCurrentTimeAsLong())
                                                .setField(fessConfig.getIndexFieldDocId())) })
                        .boostMode(CombineFunction.MULTIPLY));
    }

    /**
     * Purges old suggest data from documents.
     *
     * @param time The timestamp to purge data before.
     */
    public void purgeDocumentSuggest(final LocalDateTime time) {
        final BoolQueryBuilder boolQueryBuilder = QueryBuilders.boolQuery();
        boolQueryBuilder
                .must(QueryBuilders.rangeQuery(FieldNames.TIMESTAMP).lt(time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()));

        boolQueryBuilder.must(QueryBuilders.termQuery(FieldNames.KINDS, SuggestItem.Kind.DOCUMENT.toString()));
        boolQueryBuilder.mustNot(QueryBuilders.termQuery(FieldNames.KINDS, SuggestItem.Kind.QUERY.toString()));
        boolQueryBuilder.mustNot(QueryBuilders.termQuery(FieldNames.KINDS, SuggestItem.Kind.USER.toString()));

        SuggestUtil.deleteByQuery(ComponentUtil.getSearchEngineClient(), suggester.settings(), suggester.getIndex(), boolQueryBuilder);
    }

    /**
     * Purges old suggest data from search logs.
     *
     * @param time The timestamp to purge data before.
     */
    public void purgeSearchlogSuggest(final LocalDateTime time) {
        final BoolQueryBuilder boolQueryBuilder = QueryBuilders.boolQuery();
        boolQueryBuilder
                .must(QueryBuilders.rangeQuery(FieldNames.TIMESTAMP).lt(time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()));

        boolQueryBuilder.mustNot(QueryBuilders.termQuery(FieldNames.KINDS, SuggestItem.Kind.DOCUMENT.toString()));
        boolQueryBuilder.must(QueryBuilders.termQuery(FieldNames.KINDS, SuggestItem.Kind.QUERY.toString()));
        boolQueryBuilder.mustNot(QueryBuilders.termQuery(FieldNames.KINDS, SuggestItem.Kind.USER.toString()));

        SuggestUtil.deleteByQuery(ComponentUtil.getSearchEngineClient(), suggester.settings(), suggester.getIndex(), boolQueryBuilder);
    }

    /**
     * Gets the total number of words in the suggest index.
     *
     * @return The total number of words.
     */
    public long getAllWordsNum() {
        return suggester.getAllWordsNum();
    }

    /**
     * Gets the number of words from documents in the suggest index.
     *
     * @return The number of document words.
     */
    public long getDocumentWordsNum() {
        return suggester.getDocumentWordsNum();
    }

    /**
     * Gets the number of words from queries in the suggest index.
     *
     * @return The number of query words.
     */
    public long getQueryWordsNum() {
        return suggester.getQueryWordsNum();
    }

    /**
     * Deletes all words from the suggest index.
     *
     * @return true if the operation was successful, false otherwise.
     */
    public boolean deleteAllWords() {
        final SuggestDeleteResponse response = suggester.indexer().deleteAll();
        if (response.hasError()) {
            logger.warn("Failed to delete all words.", response.getErrors().get(0));
            return false;
        }
        refresh();
        return true;
    }

    /**
     * Deletes all document-based words from the suggest index.
     *
     * @return true if the operation was successful, false otherwise.
     */
    public boolean deleteDocumentWords() {
        final SuggestDeleteResponse response = suggester.indexer().deleteDocumentWords();
        if (response.hasError()) {
            logger.warn("Failed to delete document words.", response.getErrors().get(0));
            return false;
        }
        refresh();
        return true;
    }

    /**
     * Deletes all query-based words from the suggest index.
     *
     * @return true if the operation was successful, false otherwise.
     */
    public boolean deleteQueryWords() {
        final SuggestDeleteResponse response = suggester.indexer().deleteQueryWords();
        if (response.hasError()) {
            logger.warn("Failed to delete query words.", response.getErrors().get(0));
            return false;
        }
        refresh();
        return true;
    }

    /**
     * Stores all elevate words in the suggest index.
     *
     * @param apply true to apply the changes immediately.
     */
    public void storeAllElevateWords(final boolean apply) {
        deleteAllElevateWord(apply);

        for (final ElevateWord elevateWord : loadAllElevateWords()) {
            try {
                addElevateWord(elevateWord.getSuggestWord(), elevateWord.getReading(), elevateWord.getSuggestTags(),
                        elevateWord.getPermissions(), elevateWord.getBoost(), apply);
            } catch (final SuggestSettingsException e) {
                if (!isTooLongForSuggestIndex(e)) {
                    throw e;
                }
                // A word stored before its length was limited: skip it so that the other words are still written.
                logger.warn("Skipped an elevate word that is too long for the suggest index: id={}, length={}", elevateWord.getId(),
                        elevateWord.getSuggestWord().length());
            }
        }
        refresh();
    }

    // every stored word: a cursor is not limited to one page of results. The words are collected before they are used,
    // because writing them is slow and the cursor times out when a page takes too long.
    private List<ElevateWord> loadAllElevateWords() {
        final List<ElevateWord> list = new ArrayList<>();
        ComponentUtil.getComponent(ElevateWordBhv.class).selectCursor(cb -> cb.query().matchAll(), list::add);
        return list;
    }

    /**
     * Deletes all elevate words from the suggest index.
     *
     * @param apply true to apply the changes immediately.
     */
    public void deleteAllElevateWord(final boolean apply) {
        for (final ElevateWord elevateWord : loadAllElevateWords()) {
            deleteIndexedElevateWord(elevateWord.getSuggestWord(), apply);
        }
        refresh();
    }

    /**
     * Deletes a specific elevate word from the suggest index.
     *
     * @param word  The elevate word to delete.
     * @param apply true to apply the changes immediately.
     */
    public void deleteElevateWord(final String word, final boolean apply) {
        deleteIndexedElevateWord(word, apply);
        refresh();
    }

    private void deleteIndexedElevateWord(final String word, final boolean apply) {
        try {
            unindexElevateWord(word, apply);
        } catch (final SuggestSettingsException e) {
            if (!isTooLongForSuggestIndex(e)) {
                throw e;
            }
            // A word this long was never written, so there is nothing to delete.
            logger.debug("No elevate word to delete from the suggest index: length={}", word.length(), e);
        }
    }

    /**
     * Removes one elevate word from the suggest index.
     *
     * @param word the elevate word
     * @param apply true to apply the change immediately.
     */
    protected void unindexElevateWord(final String word, final boolean apply) {
        suggester.indexer().deleteElevateWord(word, apply);
    }

    /**
     * Deletes the old word of an elevate word whose word was changed by an update.
     * {@link #deleteAllElevateWord(boolean)} only reaches the words that are stored now, so the old word would stay in
     * the suggest settings and be indexed again when all suggest words are deleted. Call it before the elevate words
     * are stored again.
     *
     * @param oldWord The word before the update (may be null).
     * @param newWord The word after the update.
     * @param apply   true to apply the changes immediately.
     */
    public void deleteRenamedElevateWord(final String oldWord, final String newWord, final boolean apply) {
        if (StringUtil.isNotBlank(oldWord) && !oldWord.equals(newWord)) {
            deleteElevateWord(oldWord, apply);
        }
    }

    /**
     * Adds an elevate word to the suggest index.
     *
     * @param word        The elevate word.
     * @param reading     The reading of the word.
     * @param tags        The tags associated with the word.
     * @param permissions The permissions for the word.
     * @param boost       The boost value for the word.
     * @param apply       true to apply the changes immediately.
     */
    public void addElevateWord(final String word, final String reading, final String[] tags, final String[] permissions, final Float boost,
            final boolean apply) {
        final String[] readings;
        if (StringUtil.isBlank(reading)) {
            readings = word.replace("　", TEXT_SEP).replaceAll(TEXT_SEP + "+", TEXT_SEP).split(TEXT_SEP);
        } else {
            readings = reading.replace("　", TEXT_SEP).replaceAll(TEXT_SEP + "+", TEXT_SEP).split(TEXT_SEP);
        }

        final List<String> labelList = new ArrayList<>();
        if (tags != null) {
            Collections.addAll(labelList, tags);
        }
        final List<String> roleList = new ArrayList<>();
        if (permissions != null) {
            Collections.addAll(roleList, permissions);
        }

        suggester.indexer()
                .addElevateWord(new org.codelibs.fess.suggest.entity.ElevateWord(word, boost, Arrays.asList(readings), contentFieldList,
                        labelList, roleList), apply);

        refresh();
    }

    /**
     * Deletes all bad words from the suggest index.
     */
    protected void deleteAllBadWords() {
        suggester.settings().badword().deleteAll();
    }

    /**
     * Stores all bad words in the suggest index.
     *
     * @param apply true to apply the changes immediately.
     */
    public void storeAllBadWords(final boolean apply) {
        deleteAllBadWords();
        // collected first: writing is slow, and the cursor times out when a page takes too long
        final List<BadWord> list = new ArrayList<>();
        ComponentUtil.getComponent(BadWordBhv.class).selectCursor(cb -> cb.query().matchAll(), list::add);
        for (final BadWord badWord : list) {
            final String word = badWord.getSuggestWord();
            try {
                indexBadWord(word, apply);
            } catch (final SuggestSettingsException e) {
                if (!isTooLongForSuggestIndex(e)) {
                    throw e;
                }
                // A word stored before its length was limited: skip it so that the other words are still written.
                logger.warn("Skipped a suggest bad word that is too long for the suggest index: id={}, length={}", badWord.getId(),
                        word.length());
            } catch (final IllegalArgumentException e) {
                // The suggest index refuses a word with a space in it: skip it so that the other words are still written.
                logger.warn("Skipped a suggest bad word that the suggest index refuses: id={}, reason={}", badWord.getId(), e.getMessage());
            }
        }
        refresh();
    }

    /**
     * Writes one stored bad word to the suggest index.
     *
     * @param word the bad word
     * @param apply true to apply the change immediately.
     */
    protected void indexBadWord(final String word, final boolean apply) {
        suggester.indexer().addBadWord(word, apply);
    }

    // the search engine refuses a document ID of more than 512 bytes, and the suggest index builds the ID from the word.
    // A much longer ID does not fit in the request line, which the search engine refuses before it reads the ID.
    private static boolean isTooLongForSuggestIndex(final Throwable t) {
        for (Throwable cause = t; cause != null; cause = cause.getCause()) {
            final String message = cause.getMessage();
            if (message != null
                    && (message.contains("is too long, must be no longer than") || message.contains("too_long_http_line_exception"))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Adds a bad word to the suggest index.
     *
     * @param badWord The bad word to add.
     * @param apply   true to apply the changes immediately.
     */
    public void addBadWord(final String badWord, final boolean apply) {
        suggester.indexer().addBadWord(badWord, apply);
        refresh();
    }

    /**
     * Deletes a bad word from the suggest index.
     *
     * @param badWord The bad word to delete.
     */
    public void deleteBadWord(final String badWord) {
        suggester.indexer().deleteBadWord(badWord);
        refresh();
    }

    /**
     * Refreshes the suggest index.
     */
    public synchronized void refresh() {
        suggester.refresh();
        if (popularWordHelper != null) {
            popularWordHelper.clearCache();
        }
    }

    /**
     * Sets the interval for storing search logs.
     *
     * @param searchStoreInterval The search store interval in minutes.
     */
    public void setSearchStoreInterval(final long searchStoreInterval) {
        this.searchStoreInterval = searchStoreInterval;
    }
}