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

import org.codelibs.fess.helper.PermissionHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.opensearch.config.cbean.ElevateWordCB;
import org.codelibs.fess.opensearch.config.cbean.ElevateWordToLabelCB;
import org.codelibs.fess.opensearch.config.exbhv.ElevateWordBhv;
import org.codelibs.fess.opensearch.config.exbhv.ElevateWordToLabelBhv;
import org.codelibs.fess.opensearch.config.exentity.ElevateWord;
import org.codelibs.fess.opensearch.config.exentity.ElevateWordToLabel;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fesen.opensearch.action.admin.indices.refresh.RefreshResponse;
import org.dbflute.bhv.readable.CBCall;
import org.dbflute.bhv.readable.EntityRowHandler;
import org.dbflute.cbean.result.ListResultBean;
import org.dbflute.optional.OptionalEntity;
import org.junit.jupiter.api.Test;

public class ElevateWordServiceCsvTest extends UnitFessTestCase {

    @Test
    public void test_importCsv_skipsAWordThatCannotBeIndexed() {
        final SystemHelper sysHelper = new SystemHelper();
        ComponentUtil.register(sysHelper, "systemHelper");
        ComponentUtil.register(new PermissionHelper() {
            {
                systemHelper = sysHelper;
            }
        }, "permissionHelper");
        final List<ElevateWord> inserted = new ArrayList<>();
        final ElevateWordService service = new ElevateWordService();
        service.elevateWordBhv = new ElevateWordBhv() {
            @Override
            public OptionalEntity<ElevateWord> selectEntity(final CBCall<ElevateWordCB> cbLambda) {
                return OptionalEntity.empty();
            }

            @Override
            public void insert(final ElevateWord entity) {
                inserted.add(entity);
            }

            @Override
            public RefreshResponse refresh() {
                return null;
            }
        };

        final String longest = "w".repeat(ElevateWordService.MAX_WORD_LENGTH);
        final LogCapturingAppender appender = LogCapturingAppender.attach(ElevateWordService.class);
        try {
            service.importCsv(new StringReader("\"SuggestWord\",\"Reading\",\"Permissions\",\"Labels\",\"Boost\"\n" //
                    + "\"" + longest + "\",\"\",\"{role}guest\",\"\",\"5\"\n" //
                    + "\"" + longest + "w\",\"\",\"{role}guest\",\"\",\"5\"\n" //
                    + "\"zsgbelvafter\",\"\",\"{role}guest\",\"\",\"5\"\n"));
        } finally {
            appender.detach();
        }

        assertEquals(List.of(longest, "zsgbelvafter"), inserted.stream().map(ElevateWord::getSuggestWord).toList());
        assertEquals(List.of("Skipped an elevate word longer than 120 characters: length=121"),
                appender.messagesOnThisThreadAt(Level.WARN));
    }

    @Test
    public void test_importCsv_deletesAStoredWordThatIsTooLong() {
        final List<String> calls = new ArrayList<>();

        final List<String> warnings = importOverStoredWord("w".repeat(400), "", calls);

        assertEquals(List.of("delete", "deleteLabels"), calls);
        assertEquals(List.of(), warnings);
    }

    @Test
    public void test_importCsv_doesNotUpdateAStoredWordThatIsTooLong() {
        final List<String> calls = new ArrayList<>();

        final List<String> warnings = importOverStoredWord("w".repeat(400), "5", calls);

        assertEquals(List.of(), calls);
        assertEquals(List.of("Skipped an elevate word longer than 120 characters: length=400"), warnings);
    }

    // imports one row for a word that is already stored, records the writes and returns the warnings
    private List<String> importOverStoredWord(final String word, final String boost, final List<String> calls) {
        final SystemHelper sysHelper = new SystemHelper();
        ComponentUtil.register(sysHelper, "systemHelper");
        ComponentUtil.register(new PermissionHelper() {
            {
                systemHelper = sysHelper;
            }
        }, "permissionHelper");
        final ElevateWord stored = new ElevateWord();
        stored.setSuggestWord(word);
        final ElevateWordService service = new ElevateWordService();
        service.elevateWordBhv = new ElevateWordBhv() {
            @Override
            public OptionalEntity<ElevateWord> selectEntity(final CBCall<ElevateWordCB> cbLambda) {
                return OptionalEntity.of(stored);
            }

            @Override
            public void update(final ElevateWord entity) {
                calls.add("update");
            }

            @Override
            public void delete(final ElevateWord entity) {
                calls.add("delete");
            }

            @Override
            public RefreshResponse refresh() {
                return null;
            }
        };
        service.elevateWordToLabelBhv = new ElevateWordToLabelBhv() {
            @Override
            public int queryDelete(final CBCall<ElevateWordToLabelCB> cbLambda) {
                calls.add("deleteLabels");
                return 0;
            }
        };

        final LogCapturingAppender appender = LogCapturingAppender.attach(ElevateWordService.class);
        try {
            service.importCsv(new StringReader("\"SuggestWord\",\"Reading\",\"Permissions\",\"Labels\",\"Boost\"\n" //
                    + "\"" + word + "\",\"\",\"{role}guest\",\"\",\"" + boost + "\"\n"));
        } finally {
            appender.detach();
        }
        return appender.messagesOnThisThreadAt(Level.WARN);
    }

    @Test
    public void test_importCsv_skipsARowWithADenyEntry() {
        final SystemHelper sysHelper = new SystemHelper();
        ComponentUtil.register(sysHelper, "systemHelper");
        ComponentUtil.register(new PermissionHelper() {
            {
                systemHelper = sysHelper;
            }
        }, "permissionHelper");
        final List<ElevateWord> inserted = new ArrayList<>();
        final ElevateWordService service = new ElevateWordService();
        service.elevateWordBhv = new ElevateWordBhv() {
            @Override
            public OptionalEntity<ElevateWord> selectEntity(final CBCall<ElevateWordCB> cbLambda) {
                return OptionalEntity.empty();
            }

            @Override
            public void insert(final ElevateWord entity) {
                inserted.add(entity);
            }

            @Override
            public RefreshResponse refresh() {
                return null;
            }
        };

        final LogCapturingAppender appender = LogCapturingAppender.attach(ElevateWordService.class);
        try {
            service.importCsv(new StringReader("\"SuggestWord\",\"Reading\",\"Permissions\",\"Labels\",\"Boost\"\n" //
                    + "\"zsgbelvcsv\",\"zsgbelvcsv\",\"{role}guest\",\"\",\"50\"\n" //
                    + "\"zsgbelvdeny\",\"\",\"{group}sgbg,(deny){user}sgbu2\",\"\",\"5\"\n" //
                    + "\"zsgbelvdeny2\",\"\",\"(Allow)(DENY){role}x\",\"\",\"5\"\n" //
                    + "\"zsgbelvallow\",\"\",\"(allow){user}sgbu1\",\"\",\"5\"\n" //
                    + "\"zsgbelv\nsecondline\",\"\",\"(deny){user}sgbu2\",\"\",\"5\"\n"));
        } finally {
            appender.detach();
        }
        final List<String> warnings = appender.messagesOnThisThreadAt(Level.WARN);

        assertEquals(List.of("zsgbelvcsv", "zsgbelvallow"), inserted.stream().map(ElevateWord::getSuggestWord).toList());
        assertEquals(List.of("Skipped an elevate word with a (deny) permission entry, which suggest cannot apply: suggestWord=zsgbelvdeny",
                "Skipped an elevate word with a (deny) permission entry, which suggest cannot apply: suggestWord=zsgbelvdeny2",
                "Skipped an elevate word with a (deny) permission entry, which suggest cannot apply: suggestWord=zsgbelv?secondline"),
                warnings);
    }

    @Test
    public void test_getValue_removesTheAddedQuoteFromAListCell() {
        // the permissions and labels cells hold a comma separated list
        assertEquals("@zsgbelv,{role}guest", ElevateWordService.getValue(List.of("'@zsgbelv,{role}guest"), 0));
    }

    @Test
    public void test_exportThenImport_keepsAFormulaLikeValueAsText() {
        final SystemHelper sysHelper = new SystemHelper();
        ComponentUtil.register(sysHelper, "systemHelper");
        ComponentUtil.register(new PermissionHelper() {
            {
                systemHelper = sysHelper;
            }
        }, "permissionHelper");
        final ElevateWord stored = new ElevateWord();
        stored.setId("e1");
        stored.setSuggestWord("=zsgbelv");
        stored.setReading("-zsgbelv");
        stored.setPermissions(new String[0]);
        stored.setBoost(-1.0f);
        final List<ElevateWord> inserted = new ArrayList<>();
        final ElevateWordService service = new ElevateWordService();
        service.elevateWordBhv = new ElevateWordBhv() {
            @Override
            public void selectCursor(final CBCall<ElevateWordCB> cbLambda, final EntityRowHandler<ElevateWord> entityLambda) {
                entityLambda.handle(stored);
            }

            @Override
            public OptionalEntity<ElevateWord> selectEntity(final CBCall<ElevateWordCB> cbLambda) {
                return OptionalEntity.empty();
            }

            @Override
            public void insert(final ElevateWord entity) {
                inserted.add(entity);
            }

            @Override
            public RefreshResponse refresh() {
                return null;
            }
        };
        service.elevateWordToLabelBhv = new ElevateWordToLabelBhv() {
            @Override
            public ListResultBean<ElevateWordToLabel> selectList(final CBCall<ElevateWordToLabelCB> cbLambda) {
                return new ListResultBean<>();
            }
        };

        final StringWriter writer = new StringWriter();
        service.exportCsv(writer);

        // a number stays a number
        assertEquals("\"'=zsgbelv\",\"'-zsgbelv\",\"\",\"\",\"-1.0\"", writer.toString().lines().toList().get(1));

        service.importCsv(new StringReader(writer.toString()));

        assertEquals(1, inserted.size());
        assertEquals("=zsgbelv", inserted.get(0).getSuggestWord());
        assertEquals("-zsgbelv", inserted.get(0).getReading());
        assertEquals(Float.valueOf(-1.0f), inserted.get(0).getBoost());
    }
}
