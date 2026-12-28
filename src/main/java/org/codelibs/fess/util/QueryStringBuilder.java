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
package org.codelibs.fess.util;

import static org.codelibs.core.stream.StreamUtil.split;
import static org.codelibs.core.stream.StreamUtil.stream;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.entity.SearchRequestParams;
import org.codelibs.fess.helper.RelatedQueryHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;

/**
 * A utility class for building query strings with proper escaping and parameters.
 * This class provides methods to construct search queries from various parameters,
 * handle special characters, and format the final query string for search operations.
 */
public class QueryStringBuilder {

    private static final String OR_ALT = " || ";

    private static final String OR = " OR ";

    private static final String SPACE = " ";

    /** A question mark that ends the text right after a letter or a digit. */
    private static final Pattern TRAILING_QUESTION_MARK = Pattern.compile("(?<=[\\p{L}\\p{N}])\\?\\z");

    private static final Pattern WHITESPACE = Pattern.compile("(?U)\\s+");

    private static final Pattern OPERATOR_WORD = Pattern.compile("AND|OR|NOT");

    /**
     * What the query syntax would take out of a site value: the characters that end or change a term
     * wherever they are, and the ones that do so only at its start. {@code *} and {@code ?} are not
     * here, so that they stay wildcards. A value that is an operator word as a whole is taken too.
     */
    private static final Pattern SITE_SYNTAX = Pattern.compile("(?U)[\\\\()\\[\\]{}:^\"~/!\\s]|^[+\\-&|<>=]|^(?=(?:AND|OR|NOT)$)");

    private SearchRequestParams params;

    private boolean escape = false;

    private String sortField;

    private boolean relatedQuery = true;

    /**
     * Default constructor for QueryStringBuilder.
     * Initializes a new instance with default settings for escape and sortField.
     */
    public QueryStringBuilder() {
        // Default constructor
    }

    /**
     * Quotes a string value if it contains spaces.
     * Multi-word values are wrapped in double quotes with internal quotes replaced by spaces.
     *
     * @param value the string value to quote
     * @return the quoted string if it contains spaces, otherwise the original value
     */
    protected String quote(final String value) {
        if (value.split("\\s").length > 1) {
            return new StringBuilder().append('"').append(value.replace('"', ' ')).append('"').toString();
        }
        return value;
    }

    /**
     * Escapes special characters in a query string if escaping is enabled.
     * Replaces reserved characters with their escaped equivalents based on the Constants.RESERVED array.
     *
     * <p>The double quote is not reserved - a pair of them is a phrase the retry wants to keep - but
     * a quote with no partner is a phrase that never ends, which the parser rejects however
     * everything else is escaped. When the quotes do not pair up they are escaped too: which one is
     * the stray cannot be told.</p>
     *
     * @param value the query string to escape
     * @return the escaped query string, or the original value if escaping is disabled
     */
    protected String escapeQuery(final String value) {
        if (!escape) {
            return value;
        }

        String newValue = value;
        for (final String element : Constants.RESERVED) {
            final String replacement = element.replaceAll("(.)", "\\\\$1");
            newValue = newValue.replace(element, replacement);
        }
        if (value.chars().filter(c -> c == '"').count() % 2 == 1) {
            // The backslashes were escaped above, so every quote left is a live one.
            newValue = newValue.replace("\"", "\\\"");
        }
        return newValue;
    }

    /**
     * Builds the complete query string from the configured parameters.
     * Combines base query, extra queries, field filters, and sort field into a single query string.
     *
     * @return the complete formatted query string
     */
    public String build() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final int maxQueryLength = fessConfig.getQueryMaxLengthAsInteger();
        final StringBuilder queryBuf = new StringBuilder(255);

        final String query = buildBaseQuery();
        if (StringUtil.isNotBlank(query)) {
            // conditions are escaped value by value, so that their filters are still filters
            queryBuf.append(params.hasConditionQuery() ? query : escapeQuery(query));
        }

        stream(params.getExtraQueries())
                .of(stream -> stream.filter(q -> StringUtil.isNotBlank(q) && q.length() <= maxQueryLength).forEach(q -> {
                    appendQuery(queryBuf, q);
                }));

        stream(params.getFields()).of(stream -> stream.forEach(entry -> {
            final String key = entry.getKey();
            final String[] values = entry.getValue();
            if (values == null) {
                // nothing
            } else if (values.length == 1) {
                queryBuf.append(' ').append(key).append(":\"").append(escape(values[0], "\\", "\"")).append('\"');
            } else if (values.length > 1) {
                boolean first = true;
                queryBuf.append(" (");
                for (final String value : values) {
                    if (first) {
                        first = false;
                    } else {
                        queryBuf.append(OR);
                    }
                    queryBuf.append(key).append(":\"").append(escape(value, "\\", "\"")).append('\"');
                }
                queryBuf.append(')');
            }
        }));

        final String baseQuery = queryBuf.toString().trim();
        if (StringUtil.isBlank(sortField)) {
            return baseQuery;
        }
        return baseQuery + " sort:" + sortField;
    }

    /**
     * Appends a query string to the query buffer with proper formatting.
     * Handles OR operators and wraps complex queries in parentheses when necessary.
     *
     * @param queryBuf the StringBuilder to append to
     * @param query the query string to append
     */
    protected void appendQuery(final StringBuilder queryBuf, final String query) {
        String q = query;
        for (final String s : ComponentUtil.getFessConfig().getCrawlerDocumentSpaces()) {
            q = q.replace(s, SPACE);
        }
        final boolean exists = q.indexOf(OR) != -1 || q.indexOf(OR_ALT) != -1;
        queryBuf.append(' ');
        if (exists) {
            queryBuf.append('(');
        }
        queryBuf.append(query);
        if (exists) {
            queryBuf.append(')');
        }
    }

    /**
     * Builds the base query string from search parameters.
     * Handles both condition-based queries and simple text queries, including related query expansion.
     *
     * @return the base query string
     */
    protected String buildBaseQuery() {
        final StringBuilder queryBuf = new StringBuilder(255);
        if (params.hasConditionQuery()) {
            appendConditions(queryBuf, params.getConditions());
        } else {
            final String query = params.getQuery();
            if (StringUtil.isNotBlank(query)) {
                final String text = stripTrailingQuestionMark(query);
                if (relatedQuery && ComponentUtil.hasRelatedQueryHelper()) {
                    final RelatedQueryHelper relatedQueryHelper = ComponentUtil.getRelatedQueryHelper();
                    final String[] relatedQueries = relatedQueryHelper.getRelatedQueries(query);
                    if (relatedQueries.length == 0) {
                        appendQuery(queryBuf, text);
                    } else {
                        queryBuf.append('(');
                        queryBuf.append(quote(text));
                        for (final String s : relatedQueries) {
                            queryBuf.append(OR);
                            queryBuf.append(quote(s));
                        }
                        queryBuf.append(')');
                    }
                } else {
                    appendQuery(queryBuf, text);
                }
            }
        }
        return queryBuf.toString().trim();
    }

    /**
     * Drops the question mark that ends a question typed as a sentence.
     * In the query syntax a question mark is a single-character wildcard, so the last word of
     * {@code how do I reset my password?} would be read as {@code password} plus one character and
     * match nothing, and a vector search cannot embed it. Only one question mark right after a letter or
     * a digit at the end of a query of two or more words is dropped, so a wildcard in a single word
     * ({@code te?}), inside a word ({@code te?t}) or repeated ({@code te??}) keeps its meaning.
     *
     * @param query the query as it was typed
     * @return the query without its closing question mark, or the query itself
     */
    protected String stripTrailingQuestionMark(final String query) {
        final String text = query.strip();
        if (WHITESPACE.split(text).length < 2) {
            return query;
        }
        final Matcher matcher = TRAILING_QUESTION_MARK.matcher(text);
        return matcher.find() ? text.substring(0, matcher.start()) : query;
    }

    /**
     * Appends various search conditions to the query buffer.
     * Processes advanced search parameters like occurrence, phrases, OR queries, NOT queries,
     * file types, site searches, and timestamp filters.
     *
     * @param queryBuf the StringBuilder to append conditions to
     * @param conditions a map of condition types to their values
     */
    protected void appendConditions(final StringBuilder queryBuf, final Map<String, String[]> conditions) {
        if (conditions == null) {
            return;
        }
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final int maxQueryLength = fessConfig.getQueryMaxLengthAsInteger();

        stream(conditions.get(SearchRequestParams.AS_OCCURRENCE))
                .of(stream -> stream.filter(this::isOccurrence).findFirst().ifPresent(q -> queryBuf.insert(0, q + ":")));

        stream(conditions.get(SearchRequestParams.AS_Q))
                .of(stream -> stream.filter(q -> StringUtil.isNotBlank(q) && q.length() <= maxQueryLength)
                        .forEach(q -> queryBuf.append(' ').append(escapeQuery(q))));
        stream(conditions.get(SearchRequestParams.AS_EPQ))
                .of(stream -> stream.filter(q -> StringUtil.isNotBlank(q) && q.length() <= maxQueryLength)
                        .forEach(q -> queryBuf.append(" \"").append(escapeQuoted(q)).append('"')));
        stream(conditions.get(SearchRequestParams.AS_OQ))
                .of(stream -> stream.filter(q -> StringUtil.isNotBlank(q) && q.length() <= maxQueryLength)
                        .forEach(oq -> split(oq, " ").get(s -> s.filter(StringUtil::isNotBlank)
                                .map(this::escapeWord)
                                .reduce((q1, q2) -> escapeParentheses(q1) + OR + escapeParentheses(q2))).ifPresent(q -> {
                                    appendQuery(queryBuf, q);
                                })));
        stream(conditions.get(SearchRequestParams.AS_NQ))
                .of(stream -> stream.filter(q -> StringUtil.isNotBlank(q) && q.length() <= maxQueryLength).forEach(eq -> {
                    final String nq = split(eq, " ")
                            .get(s -> s.filter(StringUtil::isNotBlank).map(q -> "NOT " + escapeWord(q)).collect(Collectors.joining(" ")));
                    queryBuf.append(' ').append(nq);
                }));
        stream(conditions.get(SearchRequestParams.AS_FILETYPE))
                .of(stream -> stream.filter(q -> StringUtil.isNotBlank(q) && q.length() <= maxQueryLength)
                        .forEach(q -> queryBuf.append(" filetype:\"").append(escape ? escapeQuoted(q.trim()) : q.trim()).append('"')));
        stream(conditions.get(SearchRequestParams.AS_SITESEARCH))
                .of(stream -> stream.filter(q -> StringUtil.isNotBlank(q) && q.length() <= maxQueryLength)
                        .forEach(q -> queryBuf.append(" site:").append(escapeSite(q.trim()))));
        stream(conditions.get(SearchRequestParams.AS_TIMESTAMP))
                .of(stream -> stream.filter(q -> StringUtil.isNotBlank(q) && q.length() <= maxQueryLength)
                        .forEach(q -> queryBuf.append(" timestamp:").append(q.trim())));
    }

    private String escapeWord(final String word) {
        // the retry takes AND, OR and NOT as words too, or they would fail it again
        return escape && OPERATOR_WORD.matcher(word).matches() ? "\\" + word : escapeQuery(word);
    }

    private String escapeQuoted(final String value) {
        return escape ? escape(value, "\\", "\"") : escape(value, "\"");
    }

    private String escapeParentheses(final String value) {
        // the retry has escaped them already
        return escape ? value : escape(value, "(", ")");
    }

    /**
     * Escapes the value of a site condition, which is a path or a host name and not query syntax.
     *
     * @param value the site as it was entered
     * @return the value to put after {@code site:}
     */
    protected String escapeSite(final String value) {
        return SITE_SYNTAX.matcher(value).replaceAll("\\\\$0");
    }

    /**
     * Checks if a value represents an occurrence-based search modifier.
     * Currently supports "allintitle" and "allinurl" modifiers.
     *
     * @param value the value to check
     * @return true if the value is an occurrence modifier, false otherwise
     */
    protected boolean isOccurrence(final String value) {
        return "allintitle".equals(value) || "allinurl".equals(value);
    }

    /**
     * Escapes specific characters in a query string.
     * Replaces each specified character with its escaped version (prefixed with backslash).
     *
     * @param q the query string to escape
     * @param values the characters to escape
     * @return the escaped query string
     */
    protected String escape(final String q, final String... values) {
        String value = q;
        for (final String s : values) {
            value = value.replace(s, "\\" + s);
        }
        return value;
    }

    /**
     * Sets the search request parameters for this builder.
     * This method follows the builder pattern for method chaining.
     *
     * @param params the search request parameters to use
     * @return this QueryStringBuilder instance for method chaining
     */
    public QueryStringBuilder params(final SearchRequestParams params) {
        this.params = params;
        return this;
    }

    /**
     * Sets the sort field for the query.
     * This method follows the builder pattern for method chaining.
     *
     * @param sortField the field name to sort by
     * @return this QueryStringBuilder instance for method chaining
     */
    public QueryStringBuilder sortField(final String sortField) {
        this.sortField = sortField;
        return this;
    }

    /**
     * Sets whether to escape special characters in queries.
     * This method follows the builder pattern for method chaining.
     *
     * @param escape true to enable escaping, false to disable
     * @return this QueryStringBuilder instance for method chaining
     */
    public QueryStringBuilder escape(final boolean escape) {
        this.escape = escape;
        return this;
    }

    /**
     * Sets whether to expand the query with its registered related queries.
     * Enabled by default; disable it where the user's own words matter rather than keyword recall,
     * such as the text a semantic search embeds.
     * This method follows the builder pattern for method chaining.
     *
     * @param relatedQuery true to expand the query with related queries, false to use it as entered
     * @return this QueryStringBuilder instance for method chaining
     */
    public QueryStringBuilder relatedQuery(final boolean relatedQuery) {
        this.relatedQuery = relatedQuery;
        return this;
    }
}
