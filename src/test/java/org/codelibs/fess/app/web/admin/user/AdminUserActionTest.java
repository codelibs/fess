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
package org.codelibs.fess.app.web.admin.user;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.codelibs.core.beans.util.BeanUtil;

import org.codelibs.fess.Constants;
import org.codelibs.fess.app.service.GroupService;
import org.codelibs.fess.app.service.PasskeyService;
import org.codelibs.fess.app.service.RoleService;
import org.codelibs.fess.app.service.UserService;
import org.codelibs.fess.app.web.CrudMode;
import org.codelibs.fess.app.web.base.FessBaseAction;
import org.codelibs.fess.helper.PasswordHashHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.opensearch.user.exentity.Group;
import org.codelibs.fess.opensearch.user.exentity.Role;
import org.codelibs.fess.opensearch.user.exentity.User;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

/**
 * Unit tests for {@link AdminUserAction}.
 * Tests user management action logic including password validation, form handling, and CRUD modes.
 */
public class AdminUserActionTest extends UnitFessTestCase {

    private AdminUserAction adminUserAction;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        adminUserAction = new AdminUserAction();
    }

    /**
     * A value that only LDAP holds is set on the user, not in its attributes. The edit form has to show it, or the
     * blank it posts back removes the value from the LDAP entry. Every attribute of the edit page is checked.
     */
    @Test
    public void test_edit_showsValuesOnlyLdapHolds() throws Exception {
        final String jsp = Files.readString(Paths.get("src/main/webapp/WEB-INF/view/admin/user/admin_user_edit.jsp"));
        final Matcher matcher = Pattern.compile("(?:property|name)=\"attributes\\.(\\w+)\"").matcher(jsp);
        final Map<String, String> ldapValues = new HashMap<>();
        while (matcher.find()) {
            ldapValues.put(matcher.group(1), "1000");
        }
        assertTrue(ldapValues.size() > 30);

        final User user = new User();
        user.setId("dGFybw==");
        user.setVersionNo(1L);
        user.setName("taro");
        user.setRoles(new String[0]);
        user.setGroups(new String[0]);
        user.setAttributes(new HashMap<>(Map.of("surname", "index")));
        // what LdapManager#apply sets on a user
        BeanUtil.copyMapToBean(ldapValues, user);

        suppressBindingOf(UserService.class);
        suppressBindingOf(RoleService.class);
        suppressBindingOf(GroupService.class);
        suppressBindingOf(PasskeyService.class);
        inject(adminUserAction);
        final SystemHelper systemHelper = new SystemHelper();
        ComponentUtil.register(systemHelper, "systemHelper");
        final Field systemHelperField = FessBaseAction.class.getDeclaredField("systemHelper");
        systemHelperField.setAccessible(true);
        systemHelperField.set(adminUserAction, systemHelper);
        final Field field = AdminUserAction.class.getDeclaredField("userService");
        field.setAccessible(true);
        field.set(adminUserAction, new UserService() {
            @Override
            public OptionalEntity<User> getUser(final String id) {
                return OptionalEntity.of(user);
            }
        });

        final EditForm form = new EditForm();
        form.crudMode = CrudMode.DETAILS;
        form.id = user.getId();
        form.name = user.getName();
        form.versionNo = 1;
        adminUserAction.edit(form);

        assertEquals(ldapValues, form.attributes);
    }

    @Test
    public void test_defaultConstructor() {
        final AdminUserAction action = new AdminUserAction();
        assertNotNull(action);
    }

    @Test
    public void test_roleConstant() {
        assertEquals("admin-user", AdminUserAction.ROLE);
    }

    @Test
    public void test_createForm_initialize() {
        final CreateForm form = new CreateForm();
        assertNull(form.crudMode);
        assertNull(form.name);
        assertNull(form.password);
        assertNull(form.confirmPassword);
        assertNotNull(form.attributes);
        assertTrue(form.attributes.isEmpty());

        form.initialize();
        assertEquals(CrudMode.CREATE, form.crudMode.intValue());
    }

    @Test
    public void test_createForm_setName() {
        final CreateForm form = new CreateForm();
        form.name = "testuser";
        assertEquals("testuser", form.name);
    }

    @Test
    public void test_createForm_setPassword() {
        final CreateForm form = new CreateForm();
        form.password = "testpassword";
        form.confirmPassword = "testpassword";
        assertEquals("testpassword", form.password);
        assertEquals("testpassword", form.confirmPassword);
    }

    @Test
    public void test_createForm_setRolesAndGroups() {
        final CreateForm form = new CreateForm();
        form.roles = new String[] { "admin", "user" };
        form.groups = new String[] { "group1", "group2" };

        assertNotNull(form.roles);
        assertEquals(2, form.roles.length);
        assertEquals("admin", form.roles[0]);
        assertEquals("user", form.roles[1]);

        assertNotNull(form.groups);
        assertEquals(2, form.groups.length);
        assertEquals("group1", form.groups[0]);
        assertEquals("group2", form.groups[1]);
    }

    @Test
    public void test_createForm_attributes() {
        final CreateForm form = new CreateForm();
        form.attributes.put("department", "Engineering");
        form.attributes.put("location", "Tokyo");

        assertEquals(2, form.attributes.size());
        assertEquals("Engineering", form.attributes.get("department"));
        assertEquals("Tokyo", form.attributes.get("location"));
    }

    @Test
    public void test_editForm_extends_createForm() {
        final EditForm form = new EditForm();
        assertNull(form.id);
        assertNull(form.crudMode);
        assertNull(form.name);

        form.id = "user-id-123";
        form.name = "edituser";
        form.crudMode = CrudMode.EDIT;

        assertEquals("user-id-123", form.id);
        assertEquals("edituser", form.name);
        assertEquals(CrudMode.EDIT, form.crudMode.intValue());
    }

    @Test
    public void test_searchForm() {
        final SearchForm form = new SearchForm();
        assertNull(form.id);

        form.id = "search-id";
        assertEquals("search-id", form.id);
    }

    @Test
    public void test_resetPassword() {
        final CreateForm form = new CreateForm();
        form.password = "somepassword";
        form.confirmPassword = "somepassword";

        AdminUserAction.resetPassword(form);

        assertNull(form.password);
        assertNull(form.confirmPassword);
    }

    @Test
    public void test_createItem() {
        final Map<String, String> item = adminUserAction.createItem("Label", "value");

        assertNotNull(item);
        assertEquals(2, item.size());
        assertEquals("Label", item.get(Constants.ITEM_LABEL));
        assertEquals("value", item.get(Constants.ITEM_VALUE));
    }

    @Test
    public void test_createItem_emptyValues() {
        final Map<String, String> item = adminUserAction.createItem("", "");

        assertNotNull(item);
        assertEquals(2, item.size());
        assertEquals("", item.get(Constants.ITEM_LABEL));
        assertEquals("", item.get(Constants.ITEM_VALUE));
    }

    @Test
    public void test_crudMode_constants() {
        assertEquals(0, CrudMode.LIST);
        assertEquals(1, CrudMode.CREATE);
        assertEquals(2, CrudMode.EDIT);
        assertEquals(3, CrudMode.DELETE);
        assertEquals(4, CrudMode.DETAILS);
    }

    /**
     * The password policy is shared with the REST API, so a password the screens refuse cannot be
     * set through an API call instead. A blacklisted password is one such case.
     */
    @Test
    public void test_verifyPasswordPolicy_rejectsABlacklistedPassword() {
        assertTrue(policyErrorOf("admin").contains("password"));
    }

    /**
     * A password shorter than password.min.length is refused too.
     */
    @Test
    public void test_verifyPasswordPolicy_rejectsATooShortPassword() {
        assertTrue(policyErrorOf("x").contains("password"));
    }

    /**
     * A password that satisfies the policy reports nothing, and the form keeps it.
     */
    @Test
    public void test_verifyPasswordPolicy_acceptsACompliantPassword() {
        assertEquals("", policyErrorOf("Str0ng-Passw0rd!"));
    }

    /**
     * An edit that leaves the password empty keeps the stored one, so a blank value is not a policy
     * violation at this point.
     */
    @Test
    public void test_verifyPasswordPolicy_ignoresABlankPassword() {
        assertEquals("", policyErrorOf(null));
        assertEquals("", policyErrorOf(""));
    }

    /**
     * Roles are stored by id, and a user entity Base64-decodes those ids to read them back. A role
     * name is a natural thing for an API caller to send and is not an id, so it has to be refused
     * here; storing it leaves an account that can no longer log in.
     */
    @Test
    public void test_verifyRolesAndGroups_rejectsARoleName() {
        final String reported = roleAndGroupErrorOf(new String[] { "guest" }, null);
        assertTrue(reported.contains("roles"));
        assertTrue(reported.contains("errors.invalid_role_or_group_id"));
    }

    /**
     * Groups have the same shape and the same failure, so they are checked the same way.
     */
    @Test
    public void test_verifyRolesAndGroups_rejectsAGroupName() {
        final String reported = roleAndGroupErrorOf(null, new String[] { "sales" });
        assertTrue(reported.contains("groups"));
        assertTrue(reported.contains("errors.invalid_role_or_group_id"));
    }

    /**
     * An id that is valid Base64 but names no stored role is refused too: it would give the account
     * a permission for a role that does not exist.
     */
    @Test
    public void test_verifyRolesAndGroups_rejectsAnUnknownId() {
        assertTrue(roleAndGroupErrorOf(new String[] { "bm9ib2R5" }, null).contains("errors.invalid_role_or_group_id"));
    }

    /**
     * The ids the screens offer resolve, so nothing is reported for them.
     */
    @Test
    public void test_verifyRolesAndGroups_acceptsStoredIds() {
        assertEquals("", roleAndGroupErrorOf(new String[] { "Z3Vlc3Q=" }, new String[] { "c2FsZXM=" }));
    }

    /**
     * A user with no roles and no groups is allowed, as it always was.
     */
    @Test
    public void test_verifyRolesAndGroups_acceptsNothingAssigned() {
        assertEquals("", roleAndGroupErrorOf(null, null));
    }

    /**
     * Runs the shared role and group check over one set of ids and returns what it reported, or an
     * empty string when it reported nothing. Only "Z3Vlc3Q=" resolves as a role and only "c2FsZXM="
     * as a group.
     */
    private String roleAndGroupErrorOf(final String[] roles, final String[] groups) {
        final CreateForm form = new CreateForm();
        form.crudMode = CrudMode.CREATE;
        form.name = "tester";
        form.roles = roles;
        form.groups = groups;
        final RoleService roleService = new RoleService() {
            @Override
            public OptionalEntity<Role> getRole(final String id) {
                return "Z3Vlc3Q=".equals(id) ? OptionalEntity.of(new Role()) : OptionalEntity.empty();
            }
        };
        final GroupService groupService = new GroupService() {
            @Override
            public OptionalEntity<Group> getGroup(final String id) {
                return "c2FsZXM=".equals(id) ? OptionalEntity.of(new Group()) : OptionalEntity.empty();
            }
        };
        final StringBuilder reported = new StringBuilder();
        AdminUserAction.verifyRolesAndGroups(form, roleService, groupService, messenger -> {
            final FessMessages messages = new FessMessages();
            messenger.message(messages);
            reported.append(messages.toString());
        });
        return reported.toString();
    }

    /**
     * Attributes are the profile fields of a user. One that is named like a property of the user itself is
     * ignored, so that name, password, roles and groups are only ever taken from their own fields.
     */
    @Test
    public void test_getUser_attributesDoNotReachTheOtherFields() {
        final User entity = createUserWithAttributes(Map.of("id", "other-id", "versionNo", "99", "name", "other", "password",
                "other-password", "originalPassword", "other-password", "password_changed_at", "1", "surname", "Smith"));

        assertEquals("YWxpY2U=", entity.getId());
        assertNull(entity.getVersionNo());
        assertEquals("Str0ng-Passw0rd!", entity.getOriginalPassword());
        final Map<String, Object> source = entity.toSource();
        assertEquals("alice", source.get("name"));
        assertEquals(entity.getPassword(), source.get("password"));
        assertFalse(source.containsKey(User.PASSWORD_CHANGED_AT));
        assertEquals("Smith", source.get("surname"));
    }

    @Test
    public void test_getUser_rolesAndGroupsAreNotTakenFromAttributes() {
        final Map<String, Object> source = createUserWithAttributes(Map.of("roles", "other-role", "groups", "other-group")).toSource();

        assertFalse(source.containsKey("roles"));
        assertFalse(source.containsKey("groups"));
    }

    /**
     * A property is looked up without regard to case, so the reserved names are compared the same way.
     */
    @Test
    public void test_getUser_reservedAttributeNamesIgnoreCase() {
        final User entity = createUserWithAttributes(Map.of("ID", "other-id", "VersionNo", "99", "OriginalPassword", "other-password",
                "PasswordChangedAt", "1", "Name", "other"));

        assertEquals("YWxpY2U=", entity.getId());
        assertNull(entity.getVersionNo());
        assertEquals("Str0ng-Passw0rd!", entity.getOriginalPassword());
        assertNull(entity.getPasswordChangedAt());
        assertFalse(entity.toSource().containsKey("Name"));
    }

    @Test
    public void test_getUser_anAttributeNamedAttributesIsIgnored() {
        final User entity = createUserWithAttributes(Map.of("attributes", "other", "surname", "Smith"));

        assertEquals("Smith", entity.toSource().get("surname"));
        assertFalse(entity.toSource().containsKey("attributes"));
    }

    @Test
    public void test_getUser_profileAttributesAreKept() {
        final User entity = createUserWithAttributes(Map.of("surname", "Smith", "gidNumber", "1000", "displayName", "Alice"));

        assertEquals("Smith", entity.getSurname());
        assertEquals(Long.valueOf(1000L), entity.getGidNumber());
        assertEquals("Alice", entity.toSource().get("displayName"));
        assertEquals("1000", entity.toSource().get("gidNumber"));
    }

    @Test
    public void test_getUser_anEditWithoutAPasswordKeepsTheStoredOne() {
        ComponentUtil.register(new UserService() {
            @Override
            public OptionalEntity<User> getUser(final String id) {
                final User stored = storedUserOfVersion(3);
                stored.setPassword("stored-hash");
                return OptionalEntity.of(stored);
            }
        }, UserService.class.getCanonicalName());
        final EditForm form = editFormToSave(3);
        form.attributes.put("password", "other-password");
        form.attributes.put("originalPassword", "other-password");

        final User entity = AdminUserAction.getUser(form).get();

        assertEquals("stored-hash", entity.getPassword());
        assertEquals("stored-hash", entity.toSource().get("password"));
        assertNull(entity.getOriginalPassword());
    }

    private static User createUserWithAttributes(final Map<String, String> attributes) {
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        ComponentUtil.register(new PasswordHashHelper(), "passwordHashHelper");
        final CreateForm form = new CreateForm();
        form.crudMode = CrudMode.CREATE;
        form.name = "alice";
        form.password = "Str0ng-Passw0rd!";
        form.attributes.putAll(attributes);
        return AdminUserAction.getUser(form).get();
    }

    private static User storedUserOfVersion(final long version) {
        final User stored = new User();
        stored.setId("id-alice");
        stored.setName("alice");
        stored.setVersionNo(version);
        return stored;
    }

    private static EditForm editFormOfVersion(final Integer version) {
        final EditForm form = new EditForm();
        form.versionNo = version;
        return form;
    }

    @Test
    public void test_isStaleForm_userSavedSinceTheFormWasShown() {
        assertTrue(AdminUserAction.isStaleForm(storedUserOfVersion(4), editFormOfVersion(3)));
        assertTrue(AdminUserAction.isStaleForm(storedUserOfVersion(1), editFormOfVersion(-1)));
    }

    @Test
    public void test_isStaleForm_userNotChangedSince() {
        assertFalse(AdminUserAction.isStaleForm(storedUserOfVersion(3), editFormOfVersion(3)));
    }

    @Test
    public void test_isStaleForm_versionThatWasNotReadCannotBeCompared() {
        assertFalse(AdminUserAction.isStaleForm(storedUserOfVersion(-1), editFormOfVersion(3)));
        assertFalse(AdminUserAction.isStaleForm(new User(), editFormOfVersion(3)));
        assertFalse(AdminUserAction.isStaleForm(storedUserOfVersion(4), editFormOfVersion(null)));
    }

    @Test
    public void test_getUser_doesNotJudgeTheVersion() {
        // getUser also builds a new user; the version is judged only by getUserToUpdate
        registerStoredUserOfVersion(9);

        assertTrue(AdminUserAction.getUser(editFormToSave(1)).isPresent());
    }

    @Test
    public void test_getUserToUpdate_staleFormIsReportedAndNotApplied() {
        registerStoredUserOfVersion(9);
        final EditForm form = editFormToSave(1);
        final boolean[] reported = { false };

        try {
            AdminUserAction.getUserToUpdate(form, () -> {
                reported[0] = true;
                throw new IllegalStateException("refused");
            });
            fail();
        } catch (final IllegalStateException e) {
            assertEquals("refused", e.getMessage());
        }
        assertTrue(reported[0]);
    }

    @Test
    public void test_getUserToUpdate_currentFormIsApplied() {
        registerStoredUserOfVersion(9);

        final OptionalEntity<User> entity = AdminUserAction.getUserToUpdate(editFormToSave(9), () -> fail());

        assertTrue(entity.isPresent());
        assertEquals("alice", entity.get().getName());
    }

    private static void registerStoredUserOfVersion(final long version) {
        ComponentUtil.register(new UserService() {
            @Override
            public OptionalEntity<User> getUser(final String id) {
                return OptionalEntity.of(storedUserOfVersion(version));
            }
        }, UserService.class.getCanonicalName());
    }

    private static EditForm editFormToSave(final Integer version) {
        final EditForm form = editFormOfVersion(version);
        form.crudMode = CrudMode.EDIT;
        form.id = "id-alice";
        form.name = "alice";
        return form;
    }

    /**
     * Runs the shared policy check over one password and returns what it reported, or an empty
     * string when it reported nothing.
     */
    private String policyErrorOf(final String password) {
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        ComponentUtil.register(new PasswordHashHelper(), "passwordHashHelper");
        final CreateForm form = new CreateForm();
        form.crudMode = CrudMode.CREATE;
        form.password = password;
        form.confirmPassword = password;
        final StringBuilder reported = new StringBuilder();
        AdminUserAction.verifyPasswordPolicy(form, messenger -> {
            final FessMessages messages = new FessMessages();
            messenger.message(messages);
            reported.append(messages.toString());
        });
        return reported.toString();
    }

    @Test
    public void test_deletePasskey_requiresAdminRole() throws Exception {
        final org.codelibs.fess.annotation.Secured reset = AdminUserAction.class.getMethod("deletePasskey", DeletePasskeyForm.class)
                .getAnnotation(org.codelibs.fess.annotation.Secured.class);
        final org.codelibs.fess.annotation.Secured delete =
                AdminUserAction.class.getMethod("delete", EditForm.class).getAnnotation(org.codelibs.fess.annotation.Secured.class);
        assertNotNull(reset);
        // the edit role like delete, never the view-only role
        assertEquals(List.of(AdminUserAction.ROLE), List.of(reset.value()));
        assertEquals(List.of(delete.value()), List.of(reset.value()));
    }

    @Test
    public void test_deletePasskeyForm_validatesTheShapeOfBothIds() throws Exception {
        assertNotNull(DeletePasskeyForm.class.getField("id").getAnnotation(org.lastaflute.web.validation.Required.class));
        assertNotNull(DeletePasskeyForm.class.getField("credentialId").getAnnotation(org.lastaflute.web.validation.Required.class));
        final jakarta.validation.constraints.Pattern pattern =
                DeletePasskeyForm.class.getField("credentialId").getAnnotation(jakarta.validation.constraints.Pattern.class);
        assertNotNull(pattern);
        assertEquals("[A-Za-z0-9_-]{1,512}", pattern.regexp());
        assertTrue("abc-DEF_123".matches(pattern.regexp()));
        assertFalse("abc/def".matches(pattern.regexp()));
        assertFalse("".matches(pattern.regexp()));
        // the longest document id the search engine takes
        assertTrue("a".repeat(org.codelibs.fess.app.service.PasskeyService.MAX_CREDENTIAL_ID_LENGTH).matches(pattern.regexp()));
        assertFalse("a".repeat(513).matches(pattern.regexp()));
    }

    @Test
    public void test_registerPasskeys_visibility() throws Exception {
        // {enabled, disabled} x {has passkeys, has none}: the card shows while the feature is on, and
        // while the user still has passkeys to reset after it was turned off
        for (final boolean enabled : new boolean[] { true, false }) {
            for (final boolean hasPasskeys : new boolean[] { true, false }) {
                final List<org.codelibs.fess.opensearch.user.exentity.Passkey> passkeys = new java.util.ArrayList<>();
                if (hasPasskeys) {
                    final org.codelibs.fess.opensearch.user.exentity.Passkey passkey =
                            new org.codelibs.fess.opensearch.user.exentity.Passkey();
                    passkey.setId("AAEC");
                    passkey.setUserName("alice");
                    passkeys.add(passkey);
                }
                final List<String> asked = new java.util.ArrayList<>();
                final AdminUserAction action = new AdminUserAction();
                final java.lang.reflect.Field field = AdminUserAction.class.getDeclaredField("passkeyService");
                field.setAccessible(true);
                field.set(action, new org.codelibs.fess.app.service.PasskeyService() {
                    @Override
                    public boolean isEnabled() {
                        return enabled;
                    }

                    @Override
                    public List<org.codelibs.fess.opensearch.user.exentity.Passkey> getPasskeys(final String userName) {
                        asked.add(userName);
                        return passkeys;
                    }
                });
                final org.lastaflute.web.response.render.RenderData data = new org.lastaflute.web.response.render.RenderData();
                action.registerPasskeys(data, "alice");
                final String label = "enabled=" + enabled + ", hasPasskeys=" + hasPasskeys;
                assertEquals(label, Boolean.valueOf(enabled || hasPasskeys), data.getDataMap().get("passkeyVisible"));
                assertEquals(label, passkeys.size(), ((List<?>) data.getDataMap().get("passkeyItems")).size());
                assertEquals(label, List.of("alice"), asked);
            }
        }
    }
}
