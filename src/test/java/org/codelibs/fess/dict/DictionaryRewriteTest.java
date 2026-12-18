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

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

import org.codelibs.curl.CurlResponse;
import org.codelibs.fess.dict.kuromoji.KuromojiFile;
import org.codelibs.fess.dict.kuromoji.KuromojiItem;
import org.codelibs.fess.dict.mapping.CharMappingFile;
import org.codelibs.fess.dict.mapping.CharMappingItem;
import org.codelibs.fess.dict.stemmeroverride.StemmerOverrideFile;
import org.codelibs.fess.dict.stemmeroverride.StemmerOverrideItem;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

/**
 * Saving an entry writes the whole file again. Every rule already in it has to come back meaning what it meant to the
 * search engine: a comment is a line that starts with {@code #}, and a {@code #} or a comma anywhere else is content.
 */
public class DictionaryRewriteTest extends UnitFessTestCase {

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
    public void test_mapping_savingKeepsTheBundledRules() throws Exception {
        assertBundledRulesKept("mapping.txt", this::arrowRule, path -> {
            final CharMappingFile mappingFile = new CharMappingFile("1", path, new Date());
            mappingFile.manager(dictionaryManager);
            mappingFile.insert(new CharMappingItem(0, new String[] { "zzz" }, "z"));
        }, "zzz\0z");
    }

    @Test
    public void test_stemmerOverride_savingKeepsTheBundledRules() throws Exception {
        assertBundledRulesKept("stemmer_override.txt", this::arrowRule, path -> {
            final StemmerOverrideFile stemmerFile = new StemmerOverrideFile("1", path, new Date());
            stemmerFile.manager(dictionaryManager);
            stemmerFile.insert(new StemmerOverrideItem(0, "zzz", "z"));
        }, "zzz\0z");
    }

    @Test
    public void test_kuromoji_savingKeepsTheBundledRules() throws Exception {
        assertBundledRulesKept("kuromoji.txt", line -> line, path -> {
            final KuromojiFile kuromojiFile = new KuromojiFile("1", path, new Date());
            kuromojiFile.manager(dictionaryManager);
            kuromojiFile.insert(new KuromojiItem(0, "zzz", "zzz", "ゼット", "名詞"));
        }, "zzz,zzz,ゼット,名詞");
    }

    /** The key and the value as the search engine reads them: split at the last arrow. */
    private String arrowRule(final String line) {
        final int arrow = line.lastIndexOf("=>");
        return line.substring(0, arrow).trim() + "\0" + line.substring(arrow + 2).trim();
    }

    private void assertBundledRulesKept(final String name, final Function<String, String> rule, final Consumer<String> save,
            final String added) throws IOException {
        final List<Path> paths;
        try (Stream<Path> walk = Files.walk(Path.of("src/main/resources/fess_indices"))) {
            paths = walk.filter(path -> path.getFileName().toString().equals(name)).sorted().toList();
        }
        assertFalse(name, paths.isEmpty());
        for (final Path path : paths) {
            Files.copy(path, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            final List<String> expected = new ArrayList<>(rules(file.toPath(), rule));
            expected.add(added);
            save.accept(file.getAbsolutePath());
            assertEquals(path.toString(), String.join("\n", expected), String.join("\n", rules(file.toPath(), rule)));
        }
    }

    private List<String> rules(final Path path, final Function<String, String> rule) throws IOException {
        return Arrays.stream(Files.readString(path, StandardCharsets.UTF_8).split("\n"))
                .map(String::trim)
                .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .map(rule)
                .toList();
    }
}
