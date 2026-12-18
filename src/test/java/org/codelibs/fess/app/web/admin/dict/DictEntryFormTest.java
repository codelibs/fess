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
package org.codelibs.fess.app.web.admin.dict;

import java.util.List;

import jakarta.validation.Validation;

import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

/**
 * An entry of these dictionaries is written as one line of the file. A value holding a line break would be stored as
 * several lines, which the search engine refuses to load, or reads as entries nobody added.
 */
public class DictEntryFormTest extends UnitFessTestCase {

    private static int violations(final Class<?> formClass, final String property, final String value) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            return factory.getValidator().validateValue(formClass, property, value).size();
        }
    }

    private void assertSingleLine(final Class<?> formClass, final String... properties) {
        for (final String property : properties) {
            assertEquals(property, 0, violations(formClass, property, "one two\t,#\\\""));
            for (final String value : List.of("a\nb", "a\rb", "a\r\n", "\na")) {
                assertEquals(property, 1, violations(formClass, property, value));
            }
        }
    }

    @Test
    public void test_kuromoji() {
        assertSingleLine(org.codelibs.fess.app.web.admin.dict.kuromoji.CreateForm.class, "token", "segmentation", "reading", "pos");
    }

    @Test
    public void test_mapping() {
        assertSingleLine(org.codelibs.fess.app.web.admin.dict.mapping.CreateForm.class, "output");
    }

    @Test
    public void test_stemmerOverride() {
        assertSingleLine(org.codelibs.fess.app.web.admin.dict.stemmeroverride.CreateForm.class, "input", "output");
    }

    @Test
    public void test_protwords() {
        assertSingleLine(org.codelibs.fess.app.web.admin.dict.protwords.CreateForm.class, "input");
    }

    @Test
    public void test_stopwords() {
        assertSingleLine(org.codelibs.fess.app.web.admin.dict.stopwords.CreateForm.class, "input");
    }

    @Test
    public void test_apiBodiesInheritTheRule() {
        assertSingleLine(org.codelibs.fess.app.web.api.admin.dict.kuromoji.EditBody.class, "token");
        assertSingleLine(org.codelibs.fess.app.web.api.admin.dict.mapping.CreateBody.class, "output");
    }
}
