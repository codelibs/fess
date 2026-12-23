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

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

public class StandardAnalyzerSettingTest {

    /**
     * Without the possessive stemmer, the English stemmer turns "library's" into "library'", which "library" does
     * not match. The filter comes after the stop words, so that "it's" is not stripped to a stop word and dropped.
     */
    @SuppressWarnings("unchecked")
    @Test
    public void test_possessiveIsStrippedAfterStopWords() throws IOException {
        for (final String path : new String[] { "src/main/resources/fess_indices/fess.json",
                "src/main/resources/fess_indices/_vanilla/fess.json" }) {
            final Map<String, Object> index =
                    new ObjectMapper().readValue(Files.readString(Paths.get(path)), new TypeReference<Map<String, Object>>() {
                    });
            final Map<String, Object> analysis = (Map<String, Object>) ((Map<String, Object>) index.get("settings")).get("analysis");
            final Map<String, Object> analyzers = (Map<String, Object>) analysis.get("analyzer");
            for (final String name : new String[] { "standard_analyzer", "standard_search_analyzer" }) {
                final List<String> filters = (List<String>) ((Map<String, Object>) analyzers.get(name)).get("filter");
                final int possessive = filters.indexOf("possessive_stemmer_en_filter");

                assertTrue(possessive > filters.indexOf("stopword_en_filter"), path + " " + name);
                assertTrue(possessive < filters.indexOf("stemmer_en_filter"), path + " " + name);
            }
        }
    }
}
