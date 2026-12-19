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
package org.codelibs.fess.app.web.admin.elevateword;

import java.nio.charset.StandardCharsets;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

/**
 * An elevate word becomes part of the ID of its document in the suggest index, and an ID of more than 512 bytes is refused
 * by the search engine. A word that passes the form but cannot be indexed is stored in the configuration index all the same,
 * and then fails every later update of an elevate word and the suggest index creation, which write all the words again.
 */
public class CreateFormTest extends UnitFessTestCase {

    private static int violations(final String word) {
        final CreateForm form = new CreateForm();
        form.suggestWord = word;
        form.boost = 1.0f;
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            final Validator validator = factory.getValidator();
            return validator.validate(form).size();
        }
    }

    @Test
    public void test_suggestWord_acceptsWordsThatCanBeIndexed() throws Exception {
        assertEquals(0, violations("word"));
        assertEquals(0, violations("two words"));
        assertEquals(0, violations("w".repeat(120)));
        // 120 characters of 3 bytes each: the ID of the suggest document stays below 512 bytes
        assertEquals(0, violations("語".repeat(120)));
    }

    @Test
    public void test_suggestWord_rejectsWordsThatCannotBeIndexed() throws Exception {
        assertEquals(1, violations("w".repeat(121)));
        assertEquals(1, violations("w".repeat(10000)));
    }

    @Test
    public void test_suggestWord_longestWordGivesAnIdBelowTheEngineLimit() throws Exception {
        final String word = "語".repeat(120);
        final String id = java.util.Base64.getEncoder().encodeToString(("key:elevatewordvalue:" + word).getBytes(StandardCharsets.UTF_8));
        assertTrue(id.getBytes(StandardCharsets.UTF_8).length <= 512);
    }
}
