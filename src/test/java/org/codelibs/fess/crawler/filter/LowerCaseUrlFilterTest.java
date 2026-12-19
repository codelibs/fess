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
package org.codelibs.fess.crawler.filter;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

public class LowerCaseUrlFilterTest extends UnitFessTestCase {

    @Test
    public void test_match_seesTheLowerCasedUrl() {
        final LowerCaseUrlFilter filter = new LowerCaseUrlFilter(new PatternUrlFilter("http://example.com/dir/.*"));

        assertTrue(filter.match("http://Example.com/Dir/Page.html"));
        assertTrue(filter.match("http://example.com/dir/page.html"));
        assertFalse(filter.match("http://example.com/other/page.html"));
    }

    @Test
    public void test_match_keepsTheCaseOfTheQuery() {
        final LowerCaseUrlFilter filter = new LowerCaseUrlFilter(new PatternUrlFilter("http://example.com/q\\.html\\?Id=A"));

        assertTrue(filter.match("http://example.com/Q.html?Id=A"));
        assertFalse(filter.match("http://example.com/q.html?id=a"));
    }

    @Test
    public void test_otherMethods_delegate() {
        final PatternUrlFilter delegate = new PatternUrlFilter(".*");
        final LowerCaseUrlFilter filter = new LowerCaseUrlFilter(delegate);

        filter.init("s1");
        filter.addInclude("a");
        filter.addExclude("b");
        filter.processUrl("c");
        filter.clear();

        assertEquals(List.of("init:s1", "addInclude:a", "addExclude:b", "processUrl:c", "clear"), delegate.calls);
    }

    private static class PatternUrlFilter implements UrlFilter {
        final List<String> calls = new ArrayList<>();
        private final Pattern pattern;

        PatternUrlFilter(final String regex) {
            pattern = Pattern.compile(regex);
        }

        @Override
        public void init(final String sessionId) {
            calls.add("init:" + sessionId);
        }

        @Override
        public boolean match(final String url) {
            return pattern.matcher(url).matches();
        }

        @Override
        public void addInclude(final String urlPattern) {
            calls.add("addInclude:" + urlPattern);
        }

        @Override
        public void addExclude(final String urlPattern) {
            calls.add("addExclude:" + urlPattern);
        }

        @Override
        public void processUrl(final String url) {
            calls.add("processUrl:" + url);
        }

        @Override
        public void clear() {
            calls.add("clear");
        }
    }
}
