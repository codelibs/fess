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
package org.codelibs.fess.dict;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Date;
import java.util.List;
import java.util.stream.Stream;

import org.codelibs.curl.CurlResponse;
import org.codelibs.fess.dict.kuromoji.KuromojiFile;
import org.codelibs.fess.dict.mapping.CharMappingFile;
import org.codelibs.fess.dict.protwords.ProtwordsFile;
import org.codelibs.fess.dict.stemmeroverride.StemmerOverrideFile;
import org.codelibs.fess.dict.stopwords.StopwordsFile;
import org.codelibs.fess.dict.synonym.SynonymFile;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

/**
 * A line that the search engine cannot load keeps it from opening the index, so an uploaded file that holds one is
 * refused, and the dictionary is left as it was.
 */
public class DictionaryUploadTest extends UnitFessTestCase {

    private File file;

    private DictionaryManager dictionaryManager;

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        file = File.createTempFile("rewrite", ".txt");
        file.deleteOnExit();
        ComponentUtil.register(new SystemHelper() {
            @Override
            public File createTempFile(final String prefix, final String suffix) {
                try {
                    final File tempFile = File.createTempFile(prefix, suffix);
                    tempFile.deleteOnExit();
                    return tempFile;
                } catch (final IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }, "systemHelper");
        dictionaryManager = new DictionaryManager() {
            @Override
            public CurlResponse getContentResponse(final DictionaryFile<?> dictFile) {
                return new CurlResponse() {
                    @Override
                    public InputStream getContentAsStream() throws IOException {
                        return new FileInputStream(file);
                    }

                    @Override
                    public void close() throws IOException {
                        // nothing to close
                    }
                };
            }

            @Override
            public void store(final DictionaryFile<?> dictFile, final File newFile) {
                try {
                    Files.copy(newFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                } catch (final IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        };
    }

    @Override
    protected void tearDown(final TestInfo testInfo) throws Exception {
        file.delete();
        super.tearDown(testInfo);
    }

    @Test
    public void test_mapping() throws Exception {
        assertRejectedAt(mapping(), 2, "a=>b\nabc\n");
        assertRejectedAt(mapping(), 1, "=>b\n");
        assertRejectedAt(mapping(), 3, "a=>x\n# comment\na=>y\n");
        // the same key, written with an escape
        assertRejectedAt(mapping(), 2, "a=>x\n\\u0061=>y\n");
        assertRejectedAt(mapping(), 1, "a=>b\\\n");
        assertRejectedAt(mapping(), 1, "a=>\\u004\n");
        assertRejectedAt(mapping(), 1, "a=>\\uzzzz\n");

        assertAccepted(mapping(), "# comment\n  # abc\n\nc#=>csharp\na=>\n1,000=>1000\nb=>c=>d\n\\u0020=>x\n\\q=>y\n");
    }

    @Test
    public void test_stemmerOverride() throws Exception {
        for (final String line : List.of("abc", "a=>", "=>b", "a=>b=>c", "a=>b,c", "a,,b=>c", "a,=>c")) {
            assertRejectedAt(stemmerOverride(), 2, "x=>y\n" + line + "\n");
        }

        assertAccepted(stemmerOverride(), "# comment\n  # abc\n a , b => c \na=>b\na=>c # note\n");
    }

    @Test
    public void test_kuromoji() throws Exception {
        final String entry = "ab,a b,A B,noun\n";
        assertRejectedAt(kuromoji(), 2, entry + "cd,c d,C D\n");
        assertRejectedAt(kuromoji(), 2, entry + "cd,c e,C E,noun\n");
        assertRejectedAt(kuromoji(), 2, entry + "cd,c d,CD,noun\n");
        assertRejectedAt(kuromoji(), 2, entry + "cd, c d,C D,noun\n");
        assertRejectedAt(kuromoji(), 2, entry + " " + entry);

        assertAccepted(kuromoji(), "# comment\n  # abc\n\n" + entry + "cd,c d ,C D,noun,extra\n\"e,f\",\"e,f\",E,noun\n");
    }

    @Test
    public void test_synonym() throws Exception {
        assertRejectedAt(synonym(), 2, "x,y\na=>b=>c\n");

        assertAccepted(synonym(), "# comment\nx,y\na=>b\na=>c\n");
    }

    @Test
    public void test_byteOrderMarkIsNotPartOfTheFirstLine() throws Exception {
        assertAccepted(mapping(), "\ufeff# comment\na=>b\n");
        assertFalse(Files.readString(file.toPath()).startsWith("\ufeff"));
        assertAccepted(synonym(), "\ufeffx,y\n");
        assertFalse(Files.readString(file.toPath()).contains("\ufeff"));
        assertAccepted(stopwords(), "\ufeffthe\n");
        assertFalse(Files.readString(file.toPath()).contains("\ufeff"));
        assertAccepted(protwords(), "\ufeffrunning\n");
        assertFalse(Files.readString(file.toPath()).contains("\ufeff"));
    }

    @Test
    public void test_theBundledDictionariesAreAccepted() throws Exception {
        assertBundledAccepted("mapping.txt", mapping());
        assertBundledAccepted("stemmer_override.txt", stemmerOverride());
        assertBundledAccepted("kuromoji.txt", kuromoji());
        assertBundledAccepted("synonym.txt", synonym());
    }

    private interface Upload {
        void accept(InputStream in) throws IOException;
    }

    private Upload mapping() {
        final CharMappingFile dictFile = new CharMappingFile("1", file.getAbsolutePath(), new Date());
        dictFile.manager(dictionaryManager);
        return dictFile::update;
    }

    private Upload stemmerOverride() {
        final StemmerOverrideFile dictFile = new StemmerOverrideFile("1", file.getAbsolutePath(), new Date());
        dictFile.manager(dictionaryManager);
        return dictFile::update;
    }

    private Upload kuromoji() {
        final KuromojiFile dictFile = new KuromojiFile("1", file.getAbsolutePath(), new Date());
        dictFile.manager(dictionaryManager);
        return dictFile::update;
    }

    private Upload synonym() {
        final SynonymFile dictFile = new SynonymFile("1", file.getAbsolutePath(), new Date());
        dictFile.manager(dictionaryManager);
        return dictFile::update;
    }

    private Upload stopwords() {
        final StopwordsFile dictFile = new StopwordsFile("1", file.getAbsolutePath(), new Date());
        dictFile.manager(dictionaryManager);
        return dictFile::update;
    }

    private Upload protwords() {
        final ProtwordsFile dictFile = new ProtwordsFile("1", file.getAbsolutePath(), new Date());
        dictFile.manager(dictionaryManager);
        return dictFile::update;
    }

    private void assertRejectedAt(final Upload upload, final int lineNumber, final String content) throws IOException {
        Files.writeString(file.toPath(), "# stored\n");
        try {
            upload.accept(new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)));
            fail("accepted: " + content);
        } catch (final DictionaryLineException e) {
            assertEquals(content, lineNumber, e.getLineNumber());
        }
        assertEquals("# stored\n", Files.readString(file.toPath()));
    }

    private void assertAccepted(final Upload upload, final String content) throws IOException {
        upload.accept(new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)));
    }

    private void assertBundledAccepted(final String name, final Upload upload) throws IOException {
        final List<Path> paths;
        try (Stream<Path> walk = Files.walk(Path.of("src/main/resources/fess_indices"))) {
            paths = walk.filter(path -> path.getFileName().toString().equals(name)).sorted().toList();
        }
        assertFalse(name, paths.isEmpty());
        for (final Path path : paths) {
            try {
                assertAccepted(upload, Files.readString(path));
            } catch (final DictionaryLineException e) {
                fail(path + ": line " + e.getLineNumber());
            }
        }
    }
}
