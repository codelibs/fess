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
package org.codelibs.fess.app.web.admin.group;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

import org.codelibs.fess.app.service.GroupService;
import org.codelibs.fess.app.web.CrudMode;
import org.codelibs.fess.app.web.base.FessBaseAction;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.opensearch.user.exentity.Group;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalEntity;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link AdminGroupAction}.
 */
public class AdminGroupActionTest extends UnitFessTestCase {

    /**
     * Attributes that are named like a property of the group itself are ignored. A property is looked up
     * without regard to case, so the reserved names are compared the same way.
     */
    @Test
    public void test_getGroup_attributesDoNotReachTheOtherFields() {
        for (final Map<String, String> attributes : java.util.List.of(Map.of("id", "other-id", "versionNo", "99", "name", "other"),
                Map.of("ID", "other-id", "VersionNo", "99", "Name", "other"))) {
            final Group entity = createGroup(attributes);

            assertEquals("c2FsZXM=", entity.getId());
            assertNull(entity.getVersionNo());
            assertEquals(Map.of("name", "sales"), entity.toSource());
        }
    }

    @Test
    public void test_getGroup_anAttributeNamedAttributesIsIgnored() {
        final Group entity = createGroup(Map.of("attributes", "other", "gidNumber", "1000"));

        assertEquals(Map.of("name", "sales", "gidNumber", "1000"), entity.toSource());
    }

    @Test
    public void test_getGroup_otherAttributesAreKept() {
        final Group entity = createGroup(Map.of("gidNumber", "1000"));

        assertEquals(Map.of("name", "sales", "gidNumber", "1000"), entity.toSource());
    }

    /**
     * A value that only LDAP holds is set on the group, not in its attributes. The edit form has to show it, or the
     * blank it posts back removes the value from the LDAP entry.
     */
    @Test
    public void test_edit_showsValueOnlyLdapHolds() throws Exception {
        final Group group = new Group();
        group.setId("c2FsZXM=");
        group.setVersionNo(1L);
        group.setName("sales");
        group.setAttributes(new HashMap<>(Map.of("gidNumber", "1")));
        // what LdapManager#apply sets on a group
        group.setGidNumber(2000L);

        final AdminGroupAction action = new AdminGroupAction();
        suppressBindingOf(GroupService.class);
        inject(action);
        final SystemHelper systemHelper = new SystemHelper();
        ComponentUtil.register(systemHelper, "systemHelper");
        final Field systemHelperField = FessBaseAction.class.getDeclaredField("systemHelper");
        systemHelperField.setAccessible(true);
        systemHelperField.set(action, systemHelper);
        final Field field = AdminGroupAction.class.getDeclaredField("groupService");
        field.setAccessible(true);
        field.set(action, new GroupService() {
            @Override
            public OptionalEntity<Group> getGroup(final String id) {
                return OptionalEntity.of(group);
            }
        });

        final EditForm form = new EditForm();
        form.crudMode = CrudMode.DETAILS;
        form.id = group.getId();
        form.name = group.getName();
        form.versionNo = 1;
        action.edit(form);

        assertEquals(Map.of("gidNumber", "2000"), form.attributes);
    }

    private static Group createGroup(final Map<String, String> attributes) {
        final CreateForm form = new CreateForm();
        form.crudMode = CrudMode.CREATE;
        form.name = "sales";
        form.attributes.putAll(attributes);
        return AdminGroupAction.getGroup(form).get();
    }
}
