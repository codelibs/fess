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

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

public class SummaryCacheTest extends UnitFessTestCase {

    private static final Map<String, String[]> NO_FIELDS = Map.of();

    private static final String[] NONE = new String[0];

    private static SummaryCache.Key key(final String query, final Set<String> roles, final String... docIds) {
        return SummaryCache.key(query, NO_FIELDS, NONE, NONE, "", roles, List.of(docIds));
    }

    @Test
    public void test_putAndGet() {
        final SummaryCache cache = new SummaryCache(10, 60);
        final SummaryCache.Key key = key("waste", Set.of("guest"), "a", "b");
        assertNull(cache.get(key), "nothing cached yet");
        cache.put(key, "Burnable waste is collected on Monday [1].");
        assertEquals("Burnable waste is collected on Monday [1].", cache.get(key));
    }

    @Test
    public void test_noAnswerIsCachedAsTheSentinel() {
        final SummaryCache cache = new SummaryCache(10, 60);
        final SummaryCache.Key key = key("weather", Set.of("guest"), "a");
        cache.put(key, SummaryPrompt.NO_ANSWER);
        assertEquals(SummaryPrompt.NO_ANSWER, cache.get(key));
    }

    @Test
    public void test_rolesAreIsolated() {
        final SummaryCache cache = new SummaryCache(10, 60);
        final SummaryCache.Key guest = key("salary", Set.of("Rguest"), "a", "b");
        final SummaryCache.Key staff = key("salary", Set.of("Rguest", "Rstaff"), "a", "b");
        final SummaryCache.Key other = key("salary", Set.of("Rother"), "a", "b");
        cache.put(staff, "summary from staff-only pages");
        assertNull(cache.get(guest), "a caller with fewer roles must not get it");
        assertNull(cache.get(other), "a caller with other roles must not get it");
        assertEquals("summary from staff-only pages", cache.get(staff));
    }

    @Test
    public void test_keyIgnoresOrderOfRolesLabelsAndQueryWhitespace() {
        final SummaryCache.Key k1 =
                SummaryCache.key("  fee   table ", Map.of("label", new String[] { "b", "a" }), new String[] { "y", "x" },
                        new String[] { "ja", "en" }, "vh", new java.util.LinkedHashSet<>(List.of("r2", "r1")), List.of("d1", "d2"));
        final SummaryCache.Key k2 = SummaryCache.key("fee table", Map.of("label", new String[] { "a", "b" }), new String[] { "x", "y" },
                new String[] { "en", "ja" }, "vh", Set.of("r1", "r2"), List.of("d1", "d2"));
        assertEquals(k1, k2);
    }

    @Test
    public void test_keyDependsOnDocumentsAndTheirOrder() {
        final Set<String> roles = Set.of("r");
        assertFalse(key("q", roles, "a", "b").equals(key("q", roles, "b", "a")));
        assertFalse(key("q", roles, "a", "b").equals(key("q", roles, "a", "c")));
    }

    @Test
    public void test_keyDependsOnFiltersLanguageAndVirtualHost() {
        final Set<String> roles = Set.of("r");
        final SummaryCache.Key base = key("q", roles, "a");
        assertFalse(base.equals(SummaryCache.key("q", Map.of("label", new String[] { "x" }), NONE, NONE, "", roles, List.of("a"))));
        assertFalse(base.equals(SummaryCache.key("q", NO_FIELDS, new String[] { "filetype:pdf" }, NONE, "", roles, List.of("a"))));
        assertFalse(base.equals(SummaryCache.key("q", NO_FIELDS, NONE, new String[] { "ja" }, "", roles, List.of("a"))));
        assertFalse(base.equals(SummaryCache.key("q", NO_FIELDS, NONE, NONE, "other-host", roles, List.of("a"))));
    }

    @Test
    public void test_entryExpiresAfterTtl() {
        final AtomicLong now = new AtomicLong(1_000L);
        final SummaryCache cache = new SummaryCache(10, 60, now::get);
        final SummaryCache.Key key = key("q", Set.of("r"), "a");
        cache.put(key, "answer");
        now.addAndGet(59_999L);
        assertEquals("answer", cache.get(key));
        now.addAndGet(1L);
        assertNull(cache.get(key), "expired at the ttl");
    }

    @Test
    public void test_leastRecentlyUsedEntryIsEvictedAboveTheMaximum() {
        final SummaryCache cache = new SummaryCache(2, 60);
        final SummaryCache.Key k1 = key("q1", Set.of("r"), "a");
        final SummaryCache.Key k2 = key("q2", Set.of("r"), "a");
        final SummaryCache.Key k3 = key("q3", Set.of("r"), "a");
        cache.put(k1, "1");
        cache.put(k2, "2");
        assertEquals("1", cache.get(k1)); // k1 is now the most recently used
        cache.put(k3, "3");
        assertEquals("1", cache.get(k1));
        assertNull(cache.get(k2), "k2 was the least recently used");
        assertEquals("3", cache.get(k3));
    }

    @Test
    public void test_zeroSizeOrTtlTurnsTheCacheOff() {
        final SummaryCache.Key key = key("q", Set.of("r"), "a");
        final SummaryCache noSize = new SummaryCache(0, 60);
        noSize.put(key, "answer");
        assertNull(noSize.get(key));
        final SummaryCache noTtl = new SummaryCache(10, 0);
        noTtl.put(key, "answer");
        assertNull(noTtl.get(key));
    }
}
