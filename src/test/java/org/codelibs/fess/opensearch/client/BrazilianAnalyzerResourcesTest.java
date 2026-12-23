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
package org.codelibs.fess.opensearch.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Guards how {@code brazilian_analyzer} reads Portuguese plurals. The Brazilian stemmer gives
 * {@code ação} and {@code ações}, or {@code animal} and {@code animais}, different stems, so the
 * singular of such a plural is stemmed as well. It is added to the stem of the word as written, not
 * put in its place: the stemmer folds accents, so {@code acoes} finds {@code ações} only through the
 * stem of the written form.
 */
public class BrazilianAnalyzerResourcesTest {

    private static final List<String> FILES = List.of("fess_indices/fess.json", "fess_indices/_vanilla/fess.json");

    @SuppressWarnings("unchecked")
    private static Map<String, Object> analysis(final String resource) throws IOException {
        final Map<String, Object> source = new ObjectMapper().readValue(Files.readString(Paths.get("src/main/resources", resource)),
                new TypeReference<Map<String, Object>>() {
                });
        return (Map<String, Object>) ((Map<String, Object>) source.get("settings")).get("analysis");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> filter(final Map<String, Object> analysis, final String name) {
        final Map<String, Object> filter = (Map<String, Object>) ((Map<String, Object>) analysis.get("filter")).get(name);
        assertNotNull(filter, name);
        return filter;
    }

    /** The filters of the second chain of the multiplexer, the one that stems the singular. */
    @SuppressWarnings("unchecked")
    private static List<String> pluralChain(final Map<String, Object> analysis) {
        final List<String> chains = (List<String>) filter(analysis, "brazilian_plural_stemmer").get("filters");
        return List.of(chains.get(1).split(", "));
    }

    /** The word after the pattern_replace rules of that chain, applied as the engine does. */
    private static String singular(final Map<String, Object> analysis, final String word) {
        final List<String> chain = pluralChain(analysis);
        String result = word;
        for (final String name : chain.subList(0, chain.size() - 1)) {
            final Map<String, Object> rule = filter(analysis, name);
            assertEquals("pattern_replace", rule.get("type"), name);
            result = Pattern.compile((String) rule.get("pattern")).matcher(result).replaceAll((String) rule.get("replacement"));
        }
        return result;
    }

    @Test
    @SuppressWarnings("unchecked")
    public void test_stemsTheWrittenFormAndTheSingular() throws IOException {
        for (final String resource : FILES) {
            final Map<String, Object> analysis = analysis(resource);
            final Map<String, Object> analyzer =
                    (Map<String, Object>) ((Map<String, Object>) analysis.get("analyzer")).get("brazilian_analyzer");
            assertEquals(List.of("truncate20_filter", "lowercase", "brazilian_stop", "brazilian_keywords", "brazilian_override",
                    "brazilian_plural_stemmer"), analyzer.get("filter"), resource);

            final Map<String, Object> multiplexer = filter(analysis, "brazilian_plural_stemmer");
            assertEquals("multiplexer", multiplexer.get("type"), resource);
            assertEquals(Boolean.FALSE, multiplexer.get("preserve_original"), resource);
            final List<String> chains = (List<String>) multiplexer.get("filters");
            assertEquals(2, chains.size(), resource);
            assertEquals("brazilian_stemmer", chains.get(0), resource);
            final List<String> plural = pluralChain(analysis);
            assertEquals("brazilian_stemmer", plural.get(plural.size() - 1), resource);
            // no scripted filter: an engine that does not allow scripts in analysis could not create the index
            for (final String name : plural.subList(0, plural.size() - 1)) {
                assertEquals("pattern_replace", filter(analysis, name).get("type"), resource + " " + name);
            }
        }
    }

    @Test
    public void test_pluralRules() throws IOException {
        final Map<String, String> expected = Map.ofEntries(Map.entry("ações", "ação"), Map.entry("alemães", "alemão"),
                Map.entry("irmãos", "irmão"), Map.entry("mães", "mãe"), Map.entry("animais", "animal"), Map.entry("papéis", "papel"),
                Map.entry("lençóis", "lençol"), Map.entry("homens", "homem"), Map.entry("itens", "item"),
                // too short for a stem, or not a plural of these kinds
                Map.entry("mais", "mais"), Map.entry("acoes", "acoes"), Map.entry("trabalhamos", "trabalhamos"),
                Map.entry("casas", "casas"),
                // dói must not become dol, the stem of dólar
                Map.entry("dói", "dói"),
                // short words that a wildcard query may start with: cons* must not take in com*
                Map.entry("cons", "cons"), Map.entry("ins", "ins"), Map.entry("trans", "trans"), Map.entry("dens", "dens"),
                Map.entry("sens", "sens"), Map.entry("tens", "tens"), Map.entry("bons", "bom"), Map.entry("trens", "trem"),
                Map.entry("fins", "fim"));
        for (final String resource : FILES) {
            final Map<String, Object> analysis = analysis(resource);
            expected.forEach((plural, singular) -> assertEquals(singular, singular(analysis, plural), resource + " " + plural));
        }
    }
}
