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
package org.codelibs.fess.ds;

import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

public class DataStoreTemplateTest extends UnitFessTestCase {

    @Test
    public void test_theDefaultPermissionIsKeptUnlessTheDataStoreSaysSo() {
        final DataStoreTemplate template = new DataStoreTemplate("url=\n", "url=url\n");

        assertEquals("url=\n", template.getParameters());
        assertEquals("url=url\n", template.getScript());
        assertFalse(template.isClearDefaultPermission());

        template.setClearDefaultPermission(true);

        assertTrue(template.isClearDefaultPermission());
    }

    @Test
    public void test_missingTextsAreEmpty() {
        final DataStoreTemplate template = new DataStoreTemplate(null, null);

        assertEquals("", template.getParameters());
        assertEquals("", template.getScript());
    }
}
