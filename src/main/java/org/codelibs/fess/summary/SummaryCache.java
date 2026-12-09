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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.LongSupplier;

/**
 * A bounded, in-memory cache of AI summaries. Entries expire after a time to live and the least
 * recently used entry is evicted above the maximum size. A maximum size or a time to live of 0 or
 * less turns the cache off.
 *
 * <p>The value is the summary text, or {@link SummaryPrompt#NO_ANSWER} for a question the sources
 * did not answer.</p>
 */
public class SummaryCache {

    /**
     * The key of a cached summary. Everything that decides the sources of the summary is part of it,
     * the roles of the caller included, so a summary written from permission-filtered content is
     * never served to a caller who has other roles.
     *
     * @param query the normalized query
     * @param labels the label filter, as {@code name=value} entries sorted
     * @param extraQueries the extra queries, sorted
     * @param languages the languages, sorted
     * @param virtualHost the virtual host key
     * @param roles the roles of the caller, sorted
     * @param docIds the IDs of the documents the summary is written from, in rank order
     */
    public record Key(String query, List<String> labels, List<String> extraQueries, List<String> languages, String virtualHost,
            List<String> roles, List<String> docIds) {
    }

    private record Entry(String value, long expiresAt) {
    }

    private final int maxEntries;

    private final long ttlMillis;

    private final LongSupplier clock;

    private final Map<Key, Entry> entries = new LinkedHashMap<>(16, 0.75f, true);

    /**
     * Creates a cache.
     *
     * @param maxEntries the maximum number of entries; 0 or less turns the cache off
     * @param ttlSeconds the seconds an entry is served; 0 or less turns the cache off
     */
    public SummaryCache(final int maxEntries, final long ttlSeconds) {
        this(maxEntries, ttlSeconds, System::currentTimeMillis);
    }

    SummaryCache(final int maxEntries, final long ttlSeconds, final LongSupplier clock) {
        this.maxEntries = maxEntries;
        this.ttlMillis = ttlSeconds * 1000L;
        this.clock = clock;
    }

    /**
     * Normalizes a query for the key: surrounding and repeated white space does not matter.
     *
     * @param query the query
     * @return the normalized query
     */
    public static String normalizeQuery(final String query) {
        return query == null ? "" : query.trim().replaceAll("\\s+", " ");
    }

    /**
     * Builds the key of a summary.
     *
     * @param query the query
     * @param fields the label filter (field name to values)
     * @param extraQueries the extra queries
     * @param languages the languages
     * @param virtualHost the virtual host key (may be null)
     * @param roles the roles of the caller
     * @param docIds the IDs of the documents the summary is written from, in rank order
     * @return the key
     */
    public static Key key(final String query, final Map<String, String[]> fields, final String[] extraQueries, final String[] languages,
            final String virtualHost, final Collection<String> roles, final List<String> docIds) {
        final Map<String, SortedSet<String>> sortedFields = new TreeMap<>();
        fields.forEach((name, values) -> sortedFields.computeIfAbsent(name, k -> new TreeSet<>()).addAll(List.of(values)));
        final List<String> labels =
                sortedFields.entrySet().stream().flatMap(e -> e.getValue().stream().map(v -> e.getKey() + "=" + v)).toList();
        return new Key(normalizeQuery(query), labels, sorted(extraQueries), sorted(languages), virtualHost == null ? "" : virtualHost,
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
        if (!enabled()) {
            return null;
        }
        synchronized (entries) {
            final Entry entry = entries.get(key);
            if (entry == null) {
                return null;
            }
            if (entry.expiresAt() <= clock.getAsLong()) {
                entries.remove(key);
                return null;
            }
            return entry.value();
        }
    }

    /**
     * Caches a summary.
     *
     * @param key the key
     * @param value the summary or {@link SummaryPrompt#NO_ANSWER}
     */
    public void put(final Key key, final String value) {
        if (!enabled()) {
            return;
        }
        synchronized (entries) {
            entries.put(key, new Entry(value, clock.getAsLong() + ttlMillis));
            while (entries.size() > maxEntries) {
                final Key eldest = entries.keySet().iterator().next();
                entries.remove(eldest);
            }
        }
    }

    private boolean enabled() {
        return maxEntries > 0 && ttlMillis > 0;
    }
}
