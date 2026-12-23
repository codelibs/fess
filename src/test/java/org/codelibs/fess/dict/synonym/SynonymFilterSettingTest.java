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
package org.codelibs.fess.dict.synonym;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Map;

import org.junit.jupiter.api.Test;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

public class SynonymFilterSettingTest {

    /**
     * A rule whose word the analyzer removes entirely, such as a single symbol, must be skipped by the search
     * engine. Without "lenient" the index cannot be opened, and every search fails.
     */
    @SuppressWarnings("unchecked")
    @Test
    public void test_dictionarySynonymFilterIsLenient() throws IOException {
        final Map<String, Object> index = new ObjectMapper().readValue(
                Files.readString(Paths.get("src/main/resources/fess_indices/fess.json")), new TypeReference<Map<String, Object>>() {
                });
        final Map<String, Object> analysis = (Map<String, Object>) ((Map<String, Object>) index.get("settings")).get("analysis");
        final Map<String, Object> filter = (Map<String, Object>) ((Map<String, Object>) analysis.get("filter")).get("synonym_filter");

        assertEquals(Boolean.TRUE, filter.get("lenient"));
    }
}
