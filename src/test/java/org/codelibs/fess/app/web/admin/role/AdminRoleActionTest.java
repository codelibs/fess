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
package org.codelibs.fess.app.web.admin.role;

import java.util.Map;

import org.codelibs.fess.app.web.CrudMode;
import org.codelibs.fess.opensearch.user.exentity.Role;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link AdminRoleAction}.
 */
public class AdminRoleActionTest extends UnitFessTestCase {

    /**
     * Attributes that are named like a property of the role itself are ignored. A property is looked up
     * without regard to case, so the reserved names are compared the same way.
     */
    @Test
    public void test_getRole_attributesDoNotReachTheOtherFields() {
        for (final Map<String, String> attributes : java.util.List.of(Map.of("id", "other-id", "versionNo", "99", "name", "other"),
                Map.of("ID", "other-id", "VersionNo", "99", "Name", "other"))) {
            final Role entity = createRole(attributes);

            assertEquals("c2FsZXM=", entity.getId());
            assertNull(entity.getVersionNo());
            assertEquals(Map.of("name", "sales"), entity.toSource());
        }
    }

    @Test
    public void test_getRole_anAttributeNamedAttributesIsIgnored() {
        final Role entity = createRole(Map.of("attributes", "other", "description", "1000"));

        assertEquals(Map.of("name", "sales", "description", "1000"), entity.toSource());
    }

    @Test
    public void test_getRole_otherAttributesAreKept() {
        final Role entity = createRole(Map.of("description", "1000"));

        assertEquals(Map.of("name", "sales", "description", "1000"), entity.toSource());
    }

    private static Role createRole(final Map<String, String> attributes) {
        final CreateForm form = new CreateForm();
        form.crudMode = CrudMode.CREATE;
        form.name = "sales";
        form.attributes.putAll(attributes);
        return AdminRoleAction.getRole(form).get();
    }
}
