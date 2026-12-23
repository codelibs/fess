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
package org.codelibs.fess.query;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.BoostQuery;
import org.apache.lucene.search.MultiTermQuery;
import org.apache.lucene.search.PhraseQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.TermQuery;
import org.codelibs.fess.Constants;
import org.codelibs.fess.entity.QueryContext;
import org.codelibs.fess.exception.InvalidQueryException;
import org.codelibs.fess.util.ComponentUtil;
import org.lastaflute.core.message.UserMessages;
import org.codelibs.fesen.opensearch.index.query.BoolQueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilders;
import org.codelibs.fesen.opensearch.index.search.MatchQuery.ZeroTermsQuery;

/**
 * Query command implementation for handling Boolean queries.
 * Converts Lucene BooleanQuery objects to OpenSearch BoolQueryBuilder objects.
 */
public class BooleanQueryCommand extends QueryCommand {
    /**
     * Default constructor for BooleanQueryCommand.
     */
    public BooleanQueryCommand() {
    }

    private static final Logger logger = LogManager.getLogger(BooleanQueryCommand.class);

    /** The length of the longest English stop word shipped with the index. A longer word is taken not to be one. */
    protected static final int MAX_STOP_WORD_LENGTH = 5;

    @Override
    protected String getQueryClassName() {
        return BooleanQuery.class.getSimpleName();
    }

    @Override
    public QueryBuilder execute(final QueryContext context, final Query query, final float boost) {
        if (query instanceof final BooleanQuery booleanQuery) {
            if (logger.isDebugEnabled()) {
                logger.debug("BooleanQuery: query={}, boost={}", query, boost);
            }
            return convertBooleanQuery(context, booleanQuery, boost);
        }
        throw new InvalidQueryException(messages -> messages.addErrorsInvalidQueryUnknown(UserMessages.GLOBAL_PROPERTY_KEY),
                "Unknown q: " + query.getClass() + " => " + query);
    }

    /**
     * Converts a Lucene BooleanQuery to an OpenSearch BoolQueryBuilder.
     * <p>
     * The analyzer of the content field removes stop words and symbols, so a query for such a word matches nothing.
     * Among other required words it is therefore ignored. A query that has only such words still has to find one of
     * them, so a query made of stop words alone does not match every document.
     * </p>
     * @param context The query context.
     * @param booleanQuery The boolean query to convert.
     * @param boost The boost factor to apply.
     * @return The converted BoolQueryBuilder.
     */
    protected QueryBuilder convertBooleanQuery(final QueryContext context, final BooleanQuery booleanQuery, final float boost) {
        final BoolQueryBuilder boolQuery = QueryBuilders.boolQuery();
        final boolean severalRequired =
                booleanQuery.clauses().stream().filter(clause -> clause.occur() == BooleanClause.Occur.MUST).count() > 1;
        final List<QueryBuilder> ignorableWords = new ArrayList<>();
        boolean hasOtherWord = false;
        for (final BooleanClause clause : booleanQuery.clauses()) {
            final QueryBuilder queryBuilder = getQueryProcessor().execute(context, clause.query(), boost);
            if (queryBuilder != null) {
                switch (clause.occur()) {
                case MUST:
                    final String word = severalRequired ? getStopWordCandidate(context, clause.query()) : null;
                    if (word != null) {
                        boolQuery.must(buildIgnorableQuery(queryBuilder, word));
                        ignorableWords.add(queryBuilder);
                    } else {
                        boolQuery.must(queryBuilder);
                        hasOtherWord |= !isFieldCondition(clause.query());
                    }
                    break;
                case SHOULD:
                    boolQuery.should(queryBuilder);
                    break;
                case MUST_NOT:
                    boolQuery.mustNot(queryBuilder);
                    break;
                default:
                    break;
                }
            }
        }
        if (!ignorableWords.isEmpty() && !hasOtherWord) {
            final BoolQueryBuilder anyWord = QueryBuilders.boolQuery().minimumShouldMatch(1);
            ignorableWords.forEach(anyWord::should);
            boolQuery.filter(anyWord);
        }
        if (boolQuery.hasClauses()) {
            return boolQuery;
        }
        return null;
    }

    /**
     * Returns the word of a clause that the analyzer of the content field may remove, which is a short word or a symbol
     * searched in the default fields.
     * @param context The query context.
     * @param query The query of the clause.
     * @return The word, or null if the clause is not such a word.
     */
    protected String getStopWordCandidate(final QueryContext context, final Query query) {
        if (query instanceof final TermQuery termQuery
                && Constants.DEFAULT_FIELD.equals(getSearchField(context.getDefaultField(), termQuery.getTerm().field()))) {
            final String text = termQuery.getTerm().text();
            if (!text.endsWith("*") && canBeRemoved(text)) {
                return text;
            }
        }
        return null;
    }

    /**
     * Checks if a word can be an English stop word or a symbol. Punctuation next to the word is not counted.
     * A word of two or more letters that are all in upper case is taken to be an abbreviation, such as IT or NO, which
     * the analyzer of another language keeps.
     * @param text The word.
     * @return True if the word has no digit, no letter outside ASCII, only a few letters and is no abbreviation.
     */
    protected boolean canBeRemoved(final String text) {
        if (text.codePoints().anyMatch(c -> Character.isDigit(c) || c > 0x7f && Character.isLetter(c))) {
            return false;
        }
        final int[] letters = text.codePoints().filter(Character::isLetter).toArray();
        return letters.length <= MAX_STOP_WORD_LENGTH && (letters.length < 2 || !Arrays.stream(letters).allMatch(Character::isUpperCase));
    }

    /**
     * Lets a word that the analyzer of the content field removes match every document. A word that the analyzer keeps
     * matches as before. The added clause does not change the score.
     * @param queryBuilder The query of the word.
     * @param word The word.
     * @return The query that also accepts a removed word.
     */
    protected QueryBuilder buildIgnorableQuery(final QueryBuilder queryBuilder, final String word) {
        // The highlighter gives a word the boost of the last clause that names it, so the clause with no boost has to
        // come first. After the query of the word, it would leave the word out of the choice of the snippet.
        return QueryBuilders.boolQuery()
                .should(QueryBuilders.matchPhraseQuery(ComponentUtil.getFessConfig().getIndexFieldContent(), word)
                        .zeroTermsQuery(ZeroTermsQuery.ALL)
                        .boost(0.0f))
                .should(queryBuilder);
    }

    /**
     * Checks if a query only narrows the result by the value of a field, such as a label, a file name or a date range.
     * @param query The query.
     * @return True if the query has no word searched in the default fields.
     */
    protected boolean isFieldCondition(final Query query) {
        if (query instanceof final BoostQuery boostQuery) {
            return isFieldCondition(boostQuery.getQuery());
        }
        if (query instanceof final BooleanQuery booleanQuery) {
            return booleanQuery.clauses().stream().allMatch(clause -> isFieldCondition(clause.query()));
        }
        if (query instanceof final TermQuery termQuery) {
            return !Constants.DEFAULT_FIELD.equals(termQuery.getTerm().field());
        }
        if (query instanceof final PhraseQuery phraseQuery) {
            return !Constants.DEFAULT_FIELD.equals(phraseQuery.getTerms()[0].field());
        }
        if (query instanceof final MultiTermQuery multiTermQuery) {
            // a range, prefix, wildcard or fuzzy condition
            return !Constants.DEFAULT_FIELD.equals(multiTermQuery.getField());
        }
        return false;
    }
}
