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
package org.codelibs.fess.app.web.admin.badword;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

/**
 * A bad word stored before the length of a word was limited can be longer than the create and edit forms allow.
 * Deleting it is the way out, so the form of the delete action must not judge the word.
 */
public class DeleteFormTest extends UnitFessTestCase {

    private static DeleteForm form(final String word) {
        final DeleteForm form = new DeleteForm();
        form.id = "id";
        form.versionNo = 1L;
        form.suggestWord = word;
        return form;
    }

    private static int violations(final DeleteForm form) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            final Validator validator = factory.getValidator();
            return validator.validate(form).size();
        }
    }

    @Test
    public void test_storedWordIsNotJudged() throws Exception {
        assertEquals(0, violations(form("word")));
        assertEquals(0, violations(form("w".repeat(400))));
        assertEquals(0, violations(form("two words")));
    }

    @Test
    public void test_idAndVersionNoAreRequired() throws Exception {
        final DeleteForm noId = form("word");
        noId.id = null;
        assertTrue(violations(noId) >= 1);
        final DeleteForm noVersionNo = form("word");
        noVersionNo.versionNo = null;
        assertTrue(violations(noVersionNo) >= 1);
    }

    @Test
    public void test_deleteActionTakesThisForm() throws Exception {
        assertEquals(DeleteForm.class,
                java.util.Arrays.stream(AdminBadwordAction.class.getDeclaredMethods())
                        .filter(method -> "delete".equals(method.getName()))
                        .findFirst()
                        .get()
                        .getParameterTypes()[0]);
    }
}
