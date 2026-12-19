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
package org.codelibs.fess.app.service;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.Level;
import org.codelibs.fesen.opensearch.index.query.TermQueryBuilder;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.config.cbean.BadWordCB;
import org.codelibs.fess.opensearch.config.exbhv.BadWordBhv;
import org.codelibs.fess.opensearch.config.exentity.BadWord;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.bhv.readable.CBCall;
import org.dbflute.bhv.readable.EntityRowHandler;
import org.dbflute.optional.OptionalEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

public class BadWordServiceTest extends UnitFessTestCase {

    private final List<BadWord> table = new ArrayList<>();

    private BadWordService badWordService;

    @Override
    @BeforeEach
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        badWordService = new BadWordService();
        badWordService.badWordBhv = new BadWordBhv() {
            @Override
            public OptionalEntity<BadWord> selectEntity(final CBCall<BadWordCB> cbLambda) {
                return OptionalEntity.empty();
            }

            @Override
            public void selectCursor(final CBCall<BadWordCB> cbLambda, final EntityRowHandler<BadWord> entityLambda) {
                table.forEach(entityLambda::handle);
            }

            @Override
            public void insert(final BadWord entity) {
                table.add(entity);
            }
        };
        badWordService.searchEngineClient = new SearchEngineClient() {
            @Override
            public void refresh(final String... indices) {
                // nothing to refresh
            }
        };
    }

    @Test
    public void test_importCsv_quotedValues() {
        badWordService.importCsv(new StringReader("\"BadWord\"\n" //
                + "\"zsgbcsvone\"\n" //
                + "\"zsgbcsv,comma\"\n" //
                + "zsgbcsvplain\n" //
                + "\"say\"\"hi\"\"\"\n"));

        assertEquals(List.of("zsgbcsvone", "zsgbcsv,comma", "zsgbcsvplain", "say\"hi\""), words());
    }

    @Test
    public void test_exportThenImport_keepsTheWords() {
        final List<String> original = List.of("plain", "with,comma", "\"leading-quote", "in\"the\"middle", "検索除外語", "=zsg", "-zsg", "+zsg",
                "@zsg", "--zsg", "'=zsg", "'zsg");
        for (final String word : original) {
            final BadWord badWord = new BadWord();
            badWord.setSuggestWord(word);
            table.add(badWord);
        }
        final StringWriter writer = new StringWriter();
        badWordService.exportCsv(writer);

        table.clear();
        badWordService.importCsv(new StringReader(writer.toString()));

        assertEquals(original, words());
    }

    @Test
    public void test_exportCsv_writesAFormulaLikeWordAsText() {
        for (final String word : List.of("=zsg", "-zsg", "'=zsg", "'zsg", "zsg=")) {
            final BadWord badWord = new BadWord();
            badWord.setSuggestWord(word);
            table.add(badWord);
        }
        final StringWriter writer = new StringWriter();
        badWordService.exportCsv(writer);

        assertEquals(List.of("\"BadWord\"", "\"'=zsg\"", "\"'-zsg\"", "\"''=zsg\"", "\"'zsg\"", "\"zsg=\""),
                writer.toString().lines().toList());
    }

    @Test
    public void test_importCsv_deletesTheWordNamedAfterTheDeletePrefix() {
        final List<Object> searched = new ArrayList<>();
        final List<BadWord> deleted = new ArrayList<>();
        badWordService.badWordBhv = new BadWordBhv() {
            @Override
            public OptionalEntity<BadWord> selectEntity(final CBCall<BadWordCB> cbLambda) {
                final BadWordCB cb = new BadWordCB();
                cbLambda.callback(cb);
                searched.add(((TermQueryBuilder) cb.query().getQuery()).value());
                return OptionalEntity.of(new BadWord());
            }

            @Override
            public void delete(final BadWord entity) {
                deleted.add(entity);
            }
        };

        // the word as typed, and as copied from a download
        badWordService.importCsv(new StringReader("BadWord\n--zsg\n--=zsg\n\"--'=zsg\"\n"));

        assertEquals(List.of("zsg", "=zsg", "=zsg"), searched);
        assertEquals(3, deleted.size());
    }

    @Test
    public void test_importCsv_skipsAWordThatCannotBeIndexed() {
        final String longest = "w".repeat(BadWordService.MAX_WORD_LENGTH);
        // the downloaded cell of this one is a character longer than the word
        final String longestFormula = "=" + longest.substring(1);
        badWordService.importCsv(new StringReader("BadWord\n" //
                + "zsgbcsvbefore\n" //
                + longest + "\n" //
                + longest + "w\n" //
                + "'" + longestFormula + "\n" //
                + "zsgbcsvafter\n"));

        assertEquals(List.of("zsgbcsvbefore", longest, longestFormula, "zsgbcsvafter"), words());
    }

    @Test
    public void test_importCsv_skipsAWordWithSpace() {
        badWordService.importCsv(new StringReader("BadWord\n" //
                + "zsgbcsvbefore\n" //
                + "\"zsgbcsv space\"\n" //
                + "\"zsgbcsv\ttab\"\n" //
                + "zsgbcsvafter\n"));

        assertEquals(List.of("zsgbcsvbefore", "zsgbcsvafter"), words());
    }

    @Test
    public void test_importCsv_logsASkippedWordOnOneLine() {
        final LogCapturingAppender appender = LogCapturingAppender.attach(BadWordService.class);
        try {
            badWordService.importCsv(new StringReader("BadWord\n" //
                    + "\"zsgbcsv\nsecondline\"\n"));
        } finally {
            appender.detach();
        }

        assertEquals(List.of("Skipped a suggest bad word with a space: zsgbcsv?secondline"), appender.messagesOnThisThreadAt(Level.WARN));
    }

    private List<String> words() {
        return table.stream().map(BadWord::getSuggestWord).toList();
    }
}
