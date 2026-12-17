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
package org.codelibs.fess.summary;

import java.util.Collection;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;

import com.google.common.base.Ticker;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;

/**
 * A bounded, in-memory cache of AI summaries. An entry expires a time to live after it was written,
 * and entries that were not used recently are evicted around the maximum size. A maximum size or a
 * time to live of 0 or less turns the cache off.
 *
 * <p>The value is the summary text, or {@link SummaryPrompt#NO_ANSWER} for a question the sources
 * did not answer.</p>
 */
public class SummaryCache {

    /**
     * The key of a cached summary. The roles of the caller are part of it, so a summary written from
     * permission-filtered content is never served to a caller who has other roles. The label filter of a
     * request is not: it decides which documents the search returns, and the IDs of those documents are
     * part of the key.
     *
     * @param query the normalized query
     * @param extraQueries the extra queries, sorted
     * @param languages the languages, sorted
     * @param virtualHost the virtual host key
     * @param roles the roles of the caller, sorted
     * @param docIds the IDs of the documents the summary is written from, in rank order
     */
    public record Key(String query, List<String> extraQueries, List<String> languages, String virtualHost, List<String> roles,
            List<String> docIds) {
    }

    /** The entries, or null when the cache is off. */
    private final Cache<Key, String> entries;

    /**
     * Creates a cache.
     *
     * @param maxEntries the maximum number of entries; 0 or less turns the cache off
     * @param ttlSeconds the seconds an entry is served; 0 or less turns the cache off
     */
    public SummaryCache(final int maxEntries, final long ttlSeconds) {
        this(maxEntries, ttlSeconds, Ticker.systemTicker());
    }

    SummaryCache(final int maxEntries, final long ttlSeconds, final Ticker ticker) {
        if (maxEntries > 0 && ttlSeconds > 0) {
            entries =
                    CacheBuilder.newBuilder().maximumSize(maxEntries).expireAfterWrite(ttlSeconds, TimeUnit.SECONDS).ticker(ticker).build();
        } else {
            entries = null;
        }
    }

    /**
     * Normalizes a query for the key: surrounding and repeated white space, the ideographic space
     * (U+3000) included, does not matter.
     *
     * @param query the query
     * @return the normalized query
     */
    public static String normalizeQuery(final String query) {
        return query == null ? "" : query.replaceAll("[\\s\\u3000]+", " ").trim();
    }

    /**
     * Builds the key of a summary.
     *
     * @param query the query
     * @param extraQueries the extra queries
     * @param languages the languages
     * @param virtualHost the virtual host key (may be null)
     * @param roles the roles of the caller
     * @param docIds the IDs of the documents the summary is written from, in rank order
     * @return the key
     */
    public static Key key(final String query, final String[] extraQueries, final String[] languages, final String virtualHost,
            final Collection<String> roles, final List<String> docIds) {
        return new Key(normalizeQuery(query), sorted(extraQueries), sorted(languages), virtualHost == null ? "" : virtualHost,
                List.copyOf(new TreeSet<>(roles)), List.copyOf(docIds));
    }

    private static List<String> sorted(final String[] values) {
        return List.copyOf(new TreeSet<>(List.of(values)));
    }

    /**
     * Gets a cached summary.
     *
     * @param key the key
     * @return the summary or {@link SummaryPrompt#NO_ANSWER}, or null if there is none or it expired
     */
    public String get(final Key key) {
        return entries == null ? null : entries.getIfPresent(key);
    }

    /**
     * Caches a summary.
     *
     * @param key the key
     * @param value the summary or {@link SummaryPrompt#NO_ANSWER}
     */
    public void put(final Key key, final String value) {
        if (entries != null) {
            entries.put(key, value);
        }
    }
}
