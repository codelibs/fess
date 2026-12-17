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

import java.util.List;

import org.apache.logging.log4j.Level;
import org.apache.lucene.search.Query;
import org.codelibs.fess.entity.QueryContext;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

/**
 * A URL that holds a user name and a password can be typed into a search, on the url field or as a plain word. The DEBUG
 * lines of the query commands, which write the query they are given, must not keep the password.
 */
public class QueryCommandLogUserInfoTest extends QueryTestBase {

    private static final String SECRET = "s3cr3tpw";

    @Override
    protected void setUpChild() throws Exception {
        new TermQueryCommand().register();
        new PhraseQueryCommand().register();
        new PrefixQueryCommand().register();
        new WildcardQueryCommand().register();
        new FuzzyQueryCommand().register();
        new BooleanQueryCommand().register();
        new BoostQueryCommand().register();
        new TermRangeQueryCommand().register();
        new MatchAllQueryCommand().register();
        new MarkedQueryCommand().register();
    }

    private List<String> debugLinesOf(final String queryString) throws Exception {
        final LogCapturingAppender appender = LogCapturingAppender.attach("org.codelibs.fess.query");
        try {
            final QueryContext context = new QueryContext(queryString, false);
            final Query query = ComponentUtil.getQueryParser().parse(queryString);
            queryProcessor.execute(context, query, 1.0f);
            return appender.messagesAt(Level.DEBUG);
        } finally {
            appender.detach();
        }
    }

    private void assertNoSecret(final String queryString) throws Exception {
        final List<String> lines = debugLinesOf(queryString);
        // the commands did write the query, with the host that the user typed
        assertTrue(lines.stream().anyMatch(line -> line.contains("host.example.test")), queryString + " => " + lines);
        for (final String line : lines) {
            assertFalse(line.contains(SECRET), queryString + " => " + line);
        }
    }

    /** The URL as the query syntax wants it typed outside quotes: every colon and slash is escaped. */
    private static String escaped(final String path) {
        return "http\\:\\/\\/crawluser\\:" + SECRET + "@host.example.test" + path.replace("/", "\\/");
    }

    @Test
    public void test_aQuotedUrl() throws Exception {
        assertNoSecret("url:\"http://crawluser:" + SECRET + "@host.example.test/dir/page.html\"");
    }

    @Test
    public void test_aBareUrlOnTheUrlField() throws Exception {
        assertNoSecret("url:" + escaped("/dir/page.html"));
    }

    @Test
    public void test_aUrlWithoutAField() throws Exception {
        assertNoSecret(escaped("/dir/page.html"));
    }

    @Test
    public void test_aPrefixAndAWildcard() throws Exception {
        assertNoSecret("url:" + escaped("/dir") + "*");
        assertNoSecret("url:" + escaped("/d") + "?r" + "\\/*.html");
    }

    @Test
    public void test_aFuzzyTerm() throws Exception {
        assertNoSecret("url:" + escaped("/page") + "~1");
    }

    @Test
    public void test_aBoostedAndGroupedUrl() throws Exception {
        assertNoSecret("(url:\"http://crawluser:" + SECRET + "@host.example.test/a\"^2 OR title:fess) AND NOT title:other");
    }

    @Test
    public void test_aRangeOfUrls() throws Exception {
        assertNoSecret("url:[" + escaped("/a") + " TO " + escaped("/z") + "]");
    }

    @Test
    public void test_aPasswordWithAnAtSign() throws Exception {
        assertNoSecret("url:\"http://crawluser:p@" + SECRET + "@host.example.test/a\"");
    }
}
