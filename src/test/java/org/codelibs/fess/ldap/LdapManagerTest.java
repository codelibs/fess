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
package org.codelibs.fess.ldap;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.naming.CommunicationException;
import javax.naming.Context;
import javax.naming.Name;
import javax.naming.NameNotFoundException;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.PartialResultException;
import javax.naming.SizeLimitExceededException;
import javax.naming.TimeLimitExceededException;
import javax.naming.directory.BasicAttribute;
import javax.naming.directory.BasicAttributes;
import javax.naming.directory.InitialDirContext;
import javax.naming.directory.SearchControls;
import javax.naming.directory.SearchResult;

import org.apache.logging.log4j.Level;
import org.codelibs.fess.entity.FessUser;
import org.codelibs.fess.entity.FessUser.PermissionState;
import org.codelibs.fess.exception.LdapOperationException;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalEntity;
import org.junit.jupiter.api.Test;
import org.codelibs.fess.opensearch.user.exentity.User;
import org.codelibs.fess.opensearch.user.exentity.Role;
import org.codelibs.fess.opensearch.user.exentity.Group;
import javax.naming.directory.SchemaViolationException;
import javax.naming.directory.ModificationItem;
import javax.naming.directory.DirContext;
import javax.naming.directory.Attributes;
import javax.naming.directory.Attribute;
import javax.naming.directory.InvalidAttributeValueException;
import javax.naming.NameAlreadyBoundException;
import java.util.Deque;
import java.util.Base64;
import java.util.ArrayDeque;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.TestInfo;

public class LdapManagerTest extends UnitFessTestCase {

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.register(new SystemHelper(), "systemHelper");
    }

    @SuppressWarnings("serial")
    @Test
    public void test_getSearchRoleName() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            public boolean isLdapIgnoreNetbiosName() {
                return true;
            }

            public boolean isLdapGroupNameWithUnderscores() {
                return false;
            }
        });
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        assertEquals("aaa", ldapManager.getSearchRoleName("cn=aaa"));
        assertEquals("aaa", ldapManager.getSearchRoleName("CN=aaa"));
        assertEquals("aaa", ldapManager.getSearchRoleName("cn=aaa,du=test"));
        // A backslash inside a CN reaches this method escaped, the way a directory writes it into
        // a DN.  It must survive here: stripping it is getCanonicalLdapName's job, and only for a
        // name a user typed.
        assertEquals("aaa\\bbb", ldapManager.getSearchRoleName("cn=aaa\\\\bbb"));
        assertEquals("aaa\\bbb", ldapManager.getSearchRoleName("cn=aaa\\\\bbb,du=test"));
        assertEquals("aaa\\bbb\\ccc", ldapManager.getSearchRoleName("cn=aaa\\\\bbb\\\\ccc"));
        assertEquals("aaa\\bbb\\ccc", ldapManager.getSearchRoleName("cn=aaa\\\\bbb\\\\ccc,du=test"));

        assertNull(ldapManager.getSearchRoleName(null));
        assertNull(ldapManager.getSearchRoleName(""));
        assertNull(ldapManager.getSearchRoleName(" "));
        assertNull(ldapManager.getSearchRoleName("aaa"));
    }

    /**
     * A comma is legal inside a CN and a directory escapes it in the DN.  Reading the DN as text
     * and cutting at the first comma stops inside the name and hands back a prefix of it, so
     * "sales,EMEA" and "sales,APAC" both become the permission of the unrelated group "sales" --
     * and a group named after a privileged name gains that privilege.
     */
    @SuppressWarnings("serial")
    @Test
    public void test_getSearchRoleName_escapedComma() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            public boolean isLdapIgnoreNetbiosName() {
                return true;
            }

            public boolean isLdapGroupNameWithUnderscores() {
                return false;
            }
        });
        final LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        assertEquals("sales,EMEA", ldapManager.getSearchRoleName("CN=sales\\,EMEA,CN=Users,DC=example,DC=com"));
        assertEquals("sales,APAC", ldapManager.getSearchRoleName("CN=sales\\,APAC,CN=Users,DC=example,DC=com"));
        assertEquals("admin,decoy", ldapManager.getSearchRoleName("CN=admin\\,decoy,OU=Role,DC=example,DC=com"));
        // The hex form of the same escape has to read the same way.
        assertEquals("sales,EMEA", ldapManager.getSearchRoleName("CN=sales\\2CEMEA,CN=Users,DC=example,DC=com"));
        // Other escapes a CN can legally carry.
        assertEquals("a+b", ldapManager.getSearchRoleName("CN=a\\+b,CN=Users,DC=example,DC=com"));
        assertEquals(" pad ", ldapManager.getSearchRoleName("CN=\\ pad\\ ,CN=Users,DC=example,DC=com"));
    }

    /**
     * The CN nearest the leaf names the entry itself.  A DN whose leaf RDN is not a CN must not
     * report a container further up as the entry's name unless that container is the only CN.
     */
    @SuppressWarnings("serial")
    @Test
    public void test_getSearchRoleName_leafCommonName() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            public boolean isLdapIgnoreNetbiosName() {
                return true;
            }

            public boolean isLdapGroupNameWithUnderscores() {
                return false;
            }
        });
        final LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        assertEquals("leaf", ldapManager.getSearchRoleName("CN=leaf,CN=Users,DC=example,DC=com"));
        assertEquals("Users", ldapManager.getSearchRoleName("OU=sub,CN=Users,DC=example,DC=com"));
        // A multi-valued RDN must report its CN half, not whichever half sorts first.
        assertEquals("multi", ldapManager.getSearchRoleName("OU=other+CN=multi,DC=example,DC=com"));
        // A DN the provider cannot parse contributes no permission rather than a guessed one.
        assertNull(ldapManager.getSearchRoleName("CN=broken\\q,DC=example,DC=com"));
    }

    /**
     * A name a user typed at a login form may be NetBIOS-qualified, and dropping the domain half
     * is what makes it match the documents.  A name an identity provider asserted carries no such
     * qualifier, so reading one out of it takes the tail of a backslash that is part of the name --
     * naming the permission after a different account.
     */
    @SuppressWarnings("serial")
    @Test
    public void test_getUserPermissionName_assertedNameKeepsItsBackslash() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            public boolean isLdapIgnoreNetbiosName() {
                return true;
            }

            public String getRoleSearchUserPrefix() {
                return "1";
            }

            public boolean isLdapLowercasePermissionName() {
                return false;
            }
        });
        final LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Typed at the login form: the NetBIOS domain is dropped, as it always was.
        assertEquals("1alice", ldapManager.getUserPermissionName(new LdapUser(new Hashtable<>(), "EXAMPLE\\alice")));
        // Asserted by an identity provider: the whole name is the name.
        assertEquals("1zz\\alice", ldapManager.getUserPermissionName(new LdapUser(new Hashtable<>(), "zz\\alice", true)));
        // A name with no backslash reads the same either way.
        assertEquals("1alice", ldapManager.getUserPermissionName(new LdapUser(new Hashtable<>(), "alice")));
        assertEquals("1alice", ldapManager.getUserPermissionName(new LdapUser(new Hashtable<>(), "alice", true)));
    }

    /**
     * The user's own permission has one spelling, and folding reaches the name only.
     *
     * <p>This class built it as {@code normalizePermissionName(prefix + name)} while LdapUser built
     * it as {@code prefix + normalizePermissionName(name)}, and both landed in the same set. The
     * two agree only while the prefix has no case of its own -- the shipped user prefix is "1" --
     * and diverge as soon as it has one, which a prefix may: {@code role.search.role.prefix} ships
     * as "R". Folding the joined string is also what no other permission does; the group, role and
     * SID-derived names have all folded the name alone since the setting was added.
     */
    @SuppressWarnings("serial")
    @Test
    public void test_getUserPermissionName_foldsTheNameNotThePrefix() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public boolean isLdapIgnoreNetbiosName() {
                return true;
            }

            @Override
            public String getRoleSearchUserPrefix() {
                return "U";
            }

            @Override
            public boolean isLdapLowercasePermissionName() {
                return true;
            }
        });
        final LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // One spelling for one identity: "Ualice" here and "Ualice" in LdapUser, not "ualice" here.
        assertEquals("Ualice", ldapManager.getUserPermissionName(new LdapUser(new Hashtable<>(), "Alice")));
        assertEquals("Ualice", ldapManager.getUserPermissionName(new LdapUser(new Hashtable<>(), "EXAMPLE\\Alice")));
        // And the asserted-name distinction survives folding.
        assertEquals("Uzz\\alice", ldapManager.getUserPermissionName(new LdapUser(new Hashtable<>(), "zz\\Alice", true)));
    }

    @Test
    public void test_replaceWithUnderscores() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        assertEquals("_", ldapManager.replaceWithUnderscores("/"));
        assertEquals("_", ldapManager.replaceWithUnderscores("\\"));
        assertEquals("_", ldapManager.replaceWithUnderscores("["));
        assertEquals("_", ldapManager.replaceWithUnderscores("]"));
        assertEquals("_", ldapManager.replaceWithUnderscores(":"));
        assertEquals("_", ldapManager.replaceWithUnderscores(";"));
        assertEquals("_", ldapManager.replaceWithUnderscores("|"));
        assertEquals("_", ldapManager.replaceWithUnderscores("="));
        assertEquals("_", ldapManager.replaceWithUnderscores(","));
        assertEquals("_", ldapManager.replaceWithUnderscores("+"));
        assertEquals("_", ldapManager.replaceWithUnderscores("*"));
        assertEquals("_", ldapManager.replaceWithUnderscores("?"));
        assertEquals("_", ldapManager.replaceWithUnderscores("<"));
        assertEquals("_", ldapManager.replaceWithUnderscores(">"));

        assertEquals("_a_", ldapManager.replaceWithUnderscores("/a/"));
        assertEquals("___", ldapManager.replaceWithUnderscores("///"));
        assertEquals("a_a", ldapManager.replaceWithUnderscores("a/a"));
    }

    @Test
    public void test_allowEmptyGroupAndRole() {
        final AtomicBoolean allowEmptyPermission = new AtomicBoolean();
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            public boolean isLdapAllowEmptyPermission() {
                return allowEmptyPermission.get();
            }

            public String getRoleSearchUserPrefix() {
                return "1";
            }
        });
        LdapManager ldapManager = new LdapManager();
        ldapManager.fessConfig = ComponentUtil.getFessConfig();
        final List<String> permissionList = new ArrayList<>();
        LdapUser user = new LdapUser(new Hashtable<>(), "test") {
            @Override
            public String[] getPermissions() {
                return permissionList.toArray(n -> new String[n]);
            }
        };

        allowEmptyPermission.set(true);
        assertTrue(ldapManager.allowEmptyGroupAndRole(user));
        allowEmptyPermission.set(false);
        assertFalse(ldapManager.allowEmptyGroupAndRole(user));

        permissionList.add("2aaa");

        allowEmptyPermission.set(true);
        assertTrue(ldapManager.allowEmptyGroupAndRole(user));
        allowEmptyPermission.set(false);
        assertTrue(ldapManager.allowEmptyGroupAndRole(user));

        permissionList.clear();
        permissionList.add("Raaa");

        allowEmptyPermission.set(true);
        assertTrue(ldapManager.allowEmptyGroupAndRole(user));
        allowEmptyPermission.set(false);
        assertTrue(ldapManager.allowEmptyGroupAndRole(user));
    }

    // ========================================================================
    // Tests for LDAP Injection Prevention
    // ========================================================================

    @Test
    public void test_escapeLDAPSearchFilter_withNull() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Null input should return empty string
        assertEquals("", ldapManager.escapeLDAPSearchFilter(null));
    }

    @Test
    public void test_escapeLDAPSearchFilter_withEmptyString() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        assertEquals("", ldapManager.escapeLDAPSearchFilter(""));
    }

    @Test
    public void test_escapeLDAPSearchFilter_withNormalInput() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Normal input should not be escaped
        assertEquals("normaluser", ldapManager.escapeLDAPSearchFilter("normaluser"));
        assertEquals("user123", ldapManager.escapeLDAPSearchFilter("user123"));
        assertEquals("user.name", ldapManager.escapeLDAPSearchFilter("user.name"));
    }

    @Test
    public void test_escapeLDAPSearchFilter_withBackslash() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Backslash should be escaped to \5c
        assertEquals("\\5c", ldapManager.escapeLDAPSearchFilter("\\"));
        assertEquals("test\\5cvalue", ldapManager.escapeLDAPSearchFilter("test\\value"));
        assertEquals("\\5c\\5c", ldapManager.escapeLDAPSearchFilter("\\\\"));
    }

    @Test
    public void test_escapeLDAPSearchFilter_withAsterisk() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Asterisk should be escaped to \2a (prevents wildcard injection)
        assertEquals("\\2a", ldapManager.escapeLDAPSearchFilter("*"));
        assertEquals("user\\2a", ldapManager.escapeLDAPSearchFilter("user*"));
        assertEquals("\\2aadmin\\2a", ldapManager.escapeLDAPSearchFilter("*admin*"));
    }

    @Test
    public void test_escapeLDAPSearchFilter_withParentheses() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Parentheses should be escaped (prevents filter injection)
        assertEquals("\\28", ldapManager.escapeLDAPSearchFilter("("));
        assertEquals("\\29", ldapManager.escapeLDAPSearchFilter(")"));
        assertEquals("\\28admin\\29", ldapManager.escapeLDAPSearchFilter("(admin)"));
        assertEquals("\\28objectClass=\\2a\\29", ldapManager.escapeLDAPSearchFilter("(objectClass=*)"));
    }

    @Test
    public void test_escapeLDAPSearchFilter_withNullByte() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Null byte should be escaped to \00
        assertEquals("\\00", ldapManager.escapeLDAPSearchFilter("\0"));
        assertEquals("test\\00value", ldapManager.escapeLDAPSearchFilter("test\0value"));
    }

    @Test
    public void test_escapeLDAPSearchFilter_withComplexInjectionAttempt() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Complex injection attempt should be fully escaped
        String injectionAttempt = "admin)(|(password=*";
        String expected = "admin\\29\\28|\\28password=\\2a";
        assertEquals(expected, ldapManager.escapeLDAPSearchFilter(injectionAttempt));
    }

    @Test
    public void test_escapeLDAPSearchFilter_withAllSpecialCharacters() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Test all special characters together (note: = is not escaped per RFC 4515)
        String input = "\\*()\0";
        String expected = "\\5c\\2a\\28\\29\\00";
        assertEquals(expected, ldapManager.escapeLDAPSearchFilter(input));
    }

    // ========================================================================
    // Tests for Defensive Null/Blank Checks
    // ========================================================================

    @Test
    public void test_getSAMAccountGroupName_withNullGroupDn() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Null groupDn should return empty
        OptionalEntity<String> result = ldapManager.getSAMAccountGroupName(null);
        assertFalse(result.isPresent());
    }

    @Test
    public void test_getSAMAccountGroupName_withBlankGroupDn() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Blank groupDn should return empty
        OptionalEntity<String> result = ldapManager.getSAMAccountGroupName("");
        assertFalse(result.isPresent());

        result = ldapManager.getSAMAccountGroupName("   ");
        assertFalse(result.isPresent());
    }

    @Test
    public void test_changePassword_withNullUsername() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public boolean isLdapAdminEnabled(String username) {
                return true;
            }
        });
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Null username should return false
        assertFalse(ldapManager.changePassword(null, "newPassword"));
    }

    @Test
    public void test_changePassword_withBlankUsername() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public boolean isLdapAdminEnabled(String username) {
                return true;
            }
        });
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Blank username should return false
        assertFalse(ldapManager.changePassword("", "newPassword"));
        assertFalse(ldapManager.changePassword("   ", "newPassword"));
    }

    @Test
    public void test_changePassword_withNullPassword() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public boolean isLdapAdminEnabled(String username) {
                return true;
            }
        });
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Null password should return false
        assertFalse(ldapManager.changePassword("testuser", null));
    }

    @Test
    public void test_changePassword_withBlankPassword() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public boolean isLdapAdminEnabled(String username) {
                return true;
            }
        });
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Blank password should return false
        assertFalse(ldapManager.changePassword("testuser", ""));
        assertFalse(ldapManager.changePassword("testuser", "   "));
    }

    @Test
    public void test_changePassword_withAdminDisabled() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public boolean isLdapAdminEnabled(String username) {
                return false;
            }
        });
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Admin disabled should return false
        assertFalse(ldapManager.changePassword("testuser", "newPassword"));
    }

    // ========================================================================
    // Tests for Improved Error Handling
    // ========================================================================

    @Test
    public void test_normalizePermissionName_withNull() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public boolean isLdapLowercasePermissionName() {
                return false;
            }
        });
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Should handle null gracefully (though it may throw NPE in actual implementation)
        // This test documents the expected behavior
        try {
            String result = ldapManager.normalizePermissionName(null);
            assertNull(result);
        } catch (NullPointerException e) {
            // NPE is acceptable for null input
        }
    }

    @Test
    public void test_normalizePermissionName_withLowercaseEnabled() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public boolean isLdapLowercasePermissionName() {
                return true;
            }
        });
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        assertEquals("admin", ldapManager.normalizePermissionName("ADMIN"));
        assertEquals("admin", ldapManager.normalizePermissionName("Admin"));
        assertEquals("admin", ldapManager.normalizePermissionName("admin"));
    }

    @Test
    public void test_normalizePermissionName_withLowercaseDisabled() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public boolean isLdapLowercasePermissionName() {
                return false;
            }
        });
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        assertEquals("ADMIN", ldapManager.normalizePermissionName("ADMIN"));
        assertEquals("Admin", ldapManager.normalizePermissionName("Admin"));
        assertEquals("admin", ldapManager.normalizePermissionName("admin"));
    }

    // ========================================================================
    // Tests for Edge Cases
    // ========================================================================

    @Test
    public void test_escapeLDAPSearchFilter_withUnicodeCharacters() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Unicode characters should pass through unchanged
        assertEquals("テスト", ldapManager.escapeLDAPSearchFilter("テスト"));
        assertEquals("用户", ldapManager.escapeLDAPSearchFilter("用户"));
        assertEquals("사용자", ldapManager.escapeLDAPSearchFilter("사용자"));
    }

    @Test
    public void test_escapeLDAPSearchFilter_withMixedContent() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Mixed normal and special characters
        assertEquals("user\\28test\\29", ldapManager.escapeLDAPSearchFilter("user(test)"));
        assertEquals("admin\\2auser", ldapManager.escapeLDAPSearchFilter("admin*user"));
        assertEquals("test\\5cpath", ldapManager.escapeLDAPSearchFilter("test\\path"));
    }

    @Test
    public void test_getSearchRoleName_withEdgeCases() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public boolean isLdapIgnoreNetbiosName() {
                return true;
            }

            @Override
            public boolean isLdapGroupNameWithUnderscores() {
                return false;
            }
        });
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Edge cases that should return null
        assertNull(ldapManager.getSearchRoleName(null));
        assertNull(ldapManager.getSearchRoleName(""));
        assertNull(ldapManager.getSearchRoleName("   "));
        assertNull(ldapManager.getSearchRoleName("no_cn_prefix"));
        assertNull(ldapManager.getSearchRoleName("dn=test"));
    }

    @Test
    public void test_replaceWithUnderscores_withEdgeCases() {
        LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        // Edge cases
        assertEquals("", ldapManager.replaceWithUnderscores(""));
        assertEquals("normal", ldapManager.replaceWithUnderscores("normal"));
        // Input "//\\[]:;" has 8 special characters that should be replaced
        assertEquals("________", ldapManager.replaceWithUnderscores("//\\\\[]:;"));
    }

    // ==============================================================================
    //                                              Nested group resolution reporting
    //                                              ==================================

    /** Builds a search result carrying the given memberOf values. */
    private SearchResult memberOfResult(final String... entryDns) {
        final BasicAttributes attributes = new BasicAttributes();
        final BasicAttribute memberOf = new BasicAttribute("memberOf");
        for (final String entryDn : entryDns) {
            memberOf.add(entryDn);
        }
        attributes.put(memberOf);
        final SearchResult result = new SearchResult("cn=testuser", null, attributes);
        result.setNameInNamespace("cn=testuser,dc=example,dc=com");
        return result;
    }

    /** The configuration the nested-group tests share: a group DN yields a group-typed role. */
    private void registerGroupResolvingConfig() {
        registerGroupResolvingConfig(false);
    }

    /** The shared configuration of the group tests, with or without {@code ldap.samaccountname.group}. */
    private void registerGroupResolvingConfig(final boolean samaccountnameGroup) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public String getLdapMemberofAttribute() {
                return "memberOf";
            }

            @Override
            public boolean isLdapIgnoreNetbiosName() {
                return true;
            }

            @Override
            public boolean isLdapGroupNameWithUnderscores() {
                return false;
            }

            @Override
            public boolean isLdapRoleSearchUserEnabled() {
                return false;
            }

            @Override
            public boolean isLdapRoleSearchGroupEnabled() {
                return true;
            }

            @Override
            public boolean isLdapRoleSearchRoleEnabled() {
                return true;
            }

            @Override
            public String getRoleSearchGroupPrefix() {
                return "2";
            }

            @Override
            public String getRoleSearchRolePrefix() {
                return "R";
            }

            @Override
            public boolean isLdapLowercasePermissionName() {
                return false;
            }

            @Override
            public boolean isLdapSamaccountnameGroup() {
                return samaccountnameGroup;
            }
        });
    }

    /** Builds a group search result whose name-in-namespace is the given DN. */
    private SearchResult groupResult(final String groupDn) {
        final SearchResult result = new SearchResult(groupDn, null, new BasicAttributes());
        result.setNameInNamespace(groupDn);
        return result;
    }

    @Test
    public void test_getRoles_leavesThePermissionsResolvedWhenNoWalkIsScheduled() {
        // The shipped default leaves ldap.group.filter blank, so subRoleSet stays empty and nothing
        // is ever scheduled. Reporting PENDING here would strand the notice on screen forever,
        // which is why LdapUser starts RESOLVED rather than PENDING the way EntraIdUser does.
        registerGroupResolvingConfig();
        final AtomicBoolean scheduled = new AtomicBoolean(false);
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected void search(final String baseDn, final String filter, final String[] returningAttrs,
                    final java.util.function.Supplier<Hashtable<String, String>> envSupplier, final SearchConsumer consumer)
                    throws RuntimeException {
                try {
                    consumer.accept(List.of(memberOfResult("CN=group1,OU=group,DC=example,DC=com")));
                } catch (final javax.naming.NamingException e) {
                    throw new IllegalStateException(e);
                }
            }

            @Override
            protected void scheduleSubRoleUpdate(final LdapUser user, final String bindDn, final java.util.Set<String> subRoleSet,
                    final String groupFilter, final java.util.Set<String> roleSet, final java.util.Set<String> sAMAccountGroupNameSet,
                    final java.util.function.Consumer<String[]> lazyLoading) {
                scheduled.set(true);
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();

        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "testuser");
        ldapManager.getRoles(ldapUser, "dc=example,dc=com", "(uid=%s)", "", roles -> {});

        assertFalse(scheduled.get());
        assertEquals(FessUser.PermissionState.RESOLVED, ldapUser.getPermissionState());
    }

    @Test
    public void test_getRoles_marksThePermissionsPendingWhenItSchedulesTheWalk() {
        // Set before the task is handed to the timer, not inside it: the timer only notices a
        // second later, and the user is being given their direct groups right now.
        registerGroupResolvingConfig();
        final AtomicBoolean scheduled = new AtomicBoolean(false);
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected void search(final String baseDn, final String filter, final String[] returningAttrs,
                    final java.util.function.Supplier<Hashtable<String, String>> envSupplier, final SearchConsumer consumer)
                    throws RuntimeException {
                try {
                    consumer.accept(List.of(memberOfResult("CN=group1,OU=group,DC=example,DC=com")));
                } catch (final javax.naming.NamingException e) {
                    throw new IllegalStateException(e);
                }
            }

            @Override
            protected void scheduleSubRoleUpdate(final LdapUser user, final String bindDn, final java.util.Set<String> subRoleSet,
                    final String groupFilter, final java.util.Set<String> roleSet, final java.util.Set<String> sAMAccountGroupNameSet,
                    final java.util.function.Consumer<String[]> lazyLoading) {
                // The state must already be PENDING by the time the task is scheduled.
                assertEquals(FessUser.PermissionState.PENDING, user.getPermissionState());
                scheduled.set(true);
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();

        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "testuser");
        ldapManager.getRoles(ldapUser, "dc=example,dc=com", "(uid=%s)", "(member=%s)", roles -> {});

        assertTrue(scheduled.get());
        assertEquals(FessUser.PermissionState.PENDING, ldapUser.getPermissionState());
    }

    @Test
    public void test_updateSubRoles_marksTheUserResolvedOnceTheWalkLands() {
        registerGroupResolvingConfig();
        final AtomicReference<String[]> published = new AtomicReference<>();
        final AtomicReference<FessUser.PermissionState> stateWhenPublished = new AtomicReference<>();
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected void processSubRoles(final LdapUser user, final String bindDn, final java.util.Set<String> subRoleSet,
                    final String groupFilter, final java.util.Set<String> roleSet) {
                roleSet.add("2parent");
            }

            @Override
            protected OptionalEntity<String> getSAMAccountGroupName(final String groupDn) {
                return OptionalEntity.of(getLeafCommonName(groupDn) + "sam");
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();

        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "testuser");
        ldapUser.setPermissionState(FessUser.PermissionState.PENDING);
        final java.util.Set<String> roleSet = new java.util.HashSet<>(List.of("2group1"));

        ldapManager.updateSubRoles(ldapUser, "dc=example,dc=com", java.util.Set.of("CN=group1"), "(member=%s)", roleSet,
                java.util.Set.of("CN=group1"), roles -> {
                    published.set(roles);
                    // The permissions must be published before the state that describes them, or a
                    // reader that sees RESOLVED can still be looking at the previous set.
                    stateWhenPublished.set(ldapUser.getPermissionState());
                });

        assertEquals(FessUser.PermissionState.RESOLVED, ldapUser.getPermissionState());
        assertEquals(FessUser.PermissionState.PENDING, stateWhenPublished.get());
        assertNotNull(published.get());
        // 2group1 from the direct pass, 2parent from the walk, and the sAMAccountName batch entry.
        assertEquals(3, published.get().length);
    }

    /** Records the state the user is in when the session is written, as the settled state must reach the other nodes. */
    private LdapManager sessionWritingManager(final List<FessUser.PermissionState> writtenIn, final boolean walkFails) {
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected void processSubRoles(final LdapUser user, final String bindDn, final java.util.Set<String> subRoleSet,
                    final String groupFilter, final java.util.Set<String> roleSet) {
                if (walkFails) {
                    throw new org.codelibs.fess.exception.LdapOperationException("Failed to search.");
                }
                roleSet.add("2parent");
            }

            @Override
            protected void persistSession(final LdapUser user) {
                writtenIn.add(user.getPermissionState());
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();
        return ldapManager;
    }

    @Test
    public void test_updateSubRoles_writesTheSessionOnceTheUserIsResolved() {
        registerGroupResolvingConfig();
        final List<FessUser.PermissionState> writtenIn = new ArrayList<>();
        final LdapManager ldapManager = sessionWritingManager(writtenIn, false);
        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "testuser");
        ldapUser.setPermissionState(FessUser.PermissionState.PENDING);

        ldapManager.updateSubRoles(ldapUser, "dc=example,dc=com", java.util.Set.of("CN=group1"), "(member=%s)",
                new java.util.HashSet<>(List.of("2group1")), java.util.Set.of(), roles -> {});

        // once, and after RESOLVED was set: what is written is what the other nodes will see
        assertEquals(List.of(FessUser.PermissionState.RESOLVED), writtenIn);
    }

    @Test
    public void test_updateSubRoles_writesTheSessionWhenTheWalkFailed() {
        registerGroupResolvingConfig();
        final List<FessUser.PermissionState> writtenIn = new ArrayList<>();
        final LdapManager ldapManager = sessionWritingManager(writtenIn, true);
        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "testuser");
        ldapUser.setPermissionState(FessUser.PermissionState.PENDING);

        ldapManager.updateSubRoles(ldapUser, "dc=example,dc=com", java.util.Set.of("CN=group1"), "(member=%s)",
                new java.util.HashSet<>(List.of("2group1")), java.util.Set.of(), roles -> {});

        assertEquals(List.of(FessUser.PermissionState.FAILED), writtenIn);
    }

    @Test
    public void test_persistSession_asksTheStoreForTheSessionsThatHoldThisUser() {
        final AtomicReference<java.util.function.Predicate<Object>> asked = new AtomicReference<>();
        ComponentUtil.register(new org.codelibs.fess.session.SessionStore() {
            @Override
            public void persistHolding(final java.util.function.Predicate<Object> holds) {
                asked.set(holds);
            }
        }, "sessionStore");
        final LdapManager ldapManager = new LdapManager();
        final String[] resolved = { "1testuser", "2parent", "2child" };
        final LdapUser ldapUser = new LdapUser("testuser", false, resolved, FessUser.PermissionState.RESOLVED);

        ldapManager.persistSession(ldapUser);

        final java.util.function.Predicate<Object> holds = asked.get();
        assertNotNull(holds);
        // the instance that was resolved is held
        assertTrue(holds.test(new org.codelibs.fess.mylasta.action.FessUserBean(ldapUser)));
        // a restored copy of the same user that is still PENDING is held too (a refresh from the store replaced the instance),
        // and takes the result
        final LdapUser copy = new LdapUser("testuser", false, new String[] { "1testuser", "2parent" }, FessUser.PermissionState.PENDING);
        assertTrue(holds.test(new org.codelibs.fess.mylasta.action.FessUserBean(copy)));
        assertEquals(FessUser.PermissionState.RESOLVED, copy.getPermissionState());
        assertEquals(List.of(resolved), List.of(copy.getResolvedPermissions()));
        // the same copy again, now that it holds the result
        assertTrue(holds.test(new org.codelibs.fess.mylasta.action.FessUserBean(copy)));
        // another user, a bean without a user, and a value that is no user bean are not this session
        final LdapUser other = new LdapUser("another", false, new String[] { "1another" }, FessUser.PermissionState.PENDING);
        assertFalse(holds.test(new org.codelibs.fess.mylasta.action.FessUserBean(other)));
        assertEquals(FessUser.PermissionState.PENDING, other.getPermissionState());
        assertFalse(holds.test(org.codelibs.fess.mylasta.action.FessUserBean.empty()));
        assertFalse(holds.test("testuser"));
    }

    @Test
    public void test_persistSession_neverThrows() {
        // no session store component at all
        new LdapManager().persistSession(new LdapUser(new Hashtable<>(), "testuser"));

        // a store that fails
        ComponentUtil.register(new org.codelibs.fess.session.SessionStore() {
            @Override
            public void persistHolding(final java.util.function.Predicate<Object> holds) {
                throw new IllegalStateException("store down");
            }
        }, "sessionStore");
        new LdapManager().persistSession(new LdapUser(new Hashtable<>(), "testuser"));
    }

    @Test
    public void test_updateSubRoles_doesNotDowngradeAStateAnotherWalkAlreadySettled() {
        // Two concurrent first requests each schedule a walk. If one succeeds and a later one fails,
        // the user still holds the groups the first published, so reporting FAILED over them would
        // show a failure notice on a complete permission set.
        registerGroupResolvingConfig();
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected void processSubRoles(final LdapUser user, final String bindDn, final java.util.Set<String> subRoleSet,
                    final String groupFilter, final java.util.Set<String> roleSet) {
                throw new org.codelibs.fess.exception.LdapOperationException("Failed to search.");
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();

        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "testuser");
        ldapUser.setPermissionState(FessUser.PermissionState.RESOLVED);

        ldapManager.updateSubRoles(ldapUser, "dc=example,dc=com", java.util.Set.of("CN=group1"), "(member=%s)",
                new java.util.HashSet<>(List.of("2group1")), java.util.Set.of(), roles -> {});

        assertEquals(FessUser.PermissionState.RESOLVED, ldapUser.getPermissionState());
    }

    @Test
    public void test_updateSubRoles_marksTheUserFailedWhenTheWalkThrows() {
        // Without the catch this throw escapes the TimeoutManager task, where corelib logs
        // "Failed to process a task." -- naming neither LDAP nor the user -- and lazyLoading is
        // never called, so the direct-only groups stand for the whole session with nothing saying
        // so. The permissions already published stay; what changes is that the user is told.
        registerGroupResolvingConfig();
        final AtomicBoolean publishedAnything = new AtomicBoolean(false);
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected void processSubRoles(final LdapUser user, final String bindDn, final java.util.Set<String> subRoleSet,
                    final String groupFilter, final java.util.Set<String> roleSet) {
                throw new org.codelibs.fess.exception.LdapOperationException("Failed to search.");
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();

        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "testuser");
        ldapUser.setPermissionState(FessUser.PermissionState.PENDING);

        ldapManager.updateSubRoles(ldapUser, "dc=example,dc=com", java.util.Set.of("CN=group1"), "(member=%s)",
                new java.util.HashSet<>(List.of("2group1")), java.util.Set.of(), roles -> publishedAnything.set(true));

        assertEquals(FessUser.PermissionState.FAILED, ldapUser.getPermissionState());
        assertFalse(publishedAnything.get());
    }

    @Test
    public void test_processSubRoles_looksUpSamAccountNamesAsTheAdminPrincipal() {
        // getSAMAccountGroupName asks for the admin credentials, but getDirContext discards that
        // request whenever a context is already open on the thread -- and inside search()'s consumer
        // one is, the one search() opened with the end user's own credentials. So the lookups must
        // not run from inside the consumer, or they bind as whoever is logging in. They now run
        // after search() has closed its context, under a single admin context opened for the batch.
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public boolean isLdapIgnoreNetbiosName() {
                return true;
            }

            @Override
            public boolean isLdapGroupNameWithUnderscores() {
                return false;
            }

            @Override
            public boolean isLdapSamaccountnameGroup() {
                return true;
            }

            @Override
            public boolean isLdapRoleSearchGroupEnabled() {
                return true;
            }

            @Override
            public boolean isLdapRoleSearchRoleEnabled() {
                return true;
            }

            @Override
            public String getRoleSearchGroupPrefix() {
                return "2";
            }

            @Override
            public String getRoleSearchRolePrefix() {
                return "R";
            }

            @Override
            public boolean isLdapLowercasePermissionName() {
                return false;
            }
        });

        final Hashtable<String, String> userEnv = new Hashtable<>();
        userEnv.put("principal", "end-user");
        final Hashtable<String, String> adminEnv = new Hashtable<>();
        adminEnv.put("principal", "admin");

        final AtomicReference<String> envOfOpenContext = new AtomicReference<>();
        final AtomicReference<String> principalAtLookup = new AtomicReference<>();
        final AtomicInteger contextsOpened = new AtomicInteger();

        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected Hashtable<String, String> createSearchEnv() {
                return adminEnv;
            }

            @Override
            protected DirContextHolder getDirContext(final java.util.function.Supplier<Hashtable<String, String>> envSupplier) {
                // Mirrors the real one: an already-open context on this thread is reused, and the
                // supplied environment is then never consulted.
                final DirContextHolder existing = contextLocal.get();
                if (existing != null) {
                    existing.inc();
                    return existing;
                }
                envOfOpenContext.set(envSupplier.get().get("principal"));
                contextsOpened.incrementAndGet();
                final DirContextHolder holder = new DirContextHolder(null);
                contextLocal.set(holder);
                return holder;
            }

            @Override
            protected void search(final String baseDn, final String filter, final String[] returningAttrs,
                    final java.util.function.Supplier<Hashtable<String, String>> envSupplier, final SearchConsumer consumer) {
                try (DirContextHolder holder = getDirContext(envSupplier)) {
                    consumer.accept(List.of(groupResult("CN=group1,OU=group,DC=example,DC=com"),
                            groupResult("CN=group2,OU=group,DC=example,DC=com")));
                } catch (final javax.naming.NamingException e) {
                    throw new IllegalStateException(e);
                }
            }

            @Override
            protected OptionalEntity<String> getSAMAccountGroupName(final String groupDn) {
                principalAtLookup.set(envOfOpenContext.get());
                return OptionalEntity.of(getLeafCommonName(groupDn) + "sam");
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();

        final java.util.Set<String> roleSet = new java.util.HashSet<>();
        ldapManager.processSubRoles(new LdapUser(userEnv, "testuser"), "dc=example,dc=com", java.util.Set.of("CN=user1"), "(member=%s)",
                roleSet);

        // The lookups ran, and under the admin principal rather than the end user's.
        assertEquals("admin", principalAtLookup.get());
        // Two groups, but only two contexts in total: the search's, and one shared by the batch.
        assertEquals(2, contextsOpened.get());
        assertTrue(roleSet.toString(), roleSet.contains("2group1sam"));
        assertTrue(roleSet.toString(), roleSet.contains("2group2sam"));
    }

    /** Runs processSubRoles for the given DNs and returns the filter handed to the directory search. */
    private String captureSubRoleFilter(final java.util.Set<String> subRoleSet) {
        registerGroupResolvingConfig();
        final AtomicReference<String> captured = new AtomicReference<>();
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected void search(final String baseDn, final String filter, final String[] returningAttrs,
                    final java.util.function.Supplier<Hashtable<String, String>> envSupplier, final SearchConsumer consumer) {
                captured.set(filter);
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();
        ldapManager.processSubRoles(new LdapUser(new Hashtable<>(), "testuser"), "dc=example,dc=com", subRoleSet,
                "(member:1.2.840.113556.1.4.1941:=%s)", new java.util.HashSet<>());
        return captured.get();
    }

    @Test
    public void test_processSubRoles_filterOfPlainDn() {
        assertEquals("(member:1.2.840.113556.1.4.1941:=CN=Sales,OU=Groups,DC=example,DC=com)",
                captureSubRoleFilter(java.util.Set.of("CN=Sales,OU=Groups,DC=example,DC=com")));
    }

    @Test
    public void test_processSubRoles_filterEscapesBackslashInDn() {
        // A DN writes the comma inside a CN as "\,"; the filter must carry that backslash as \5c,
        // otherwise the directory reads "\," as an escape of its own and never matches the entry.
        assertEquals("(member:1.2.840.113556.1.4.1941:=CN=Sales\\5c, EMEA,OU=Groups,DC=example,DC=com)",
                captureSubRoleFilter(java.util.Set.of("CN=Sales\\, EMEA,OU=Groups,DC=example,DC=com")));
    }

    @Test
    public void test_processSubRoles_filterCannotBeInjectedThroughDn() {
        final String filter = captureSubRoleFilter(java.util.Set.of("CN=x)(objectClass=*)(cn=z,DC=example,DC=com"));
        assertEquals("(member:1.2.840.113556.1.4.1941:=CN=x\\29\\28objectClass=\\2a\\29\\28cn=z,DC=example,DC=com)", filter);
    }

    @Test
    public void test_processSubRoles_filterKeepsTheOrWrapperForSeveralDns() {
        final java.util.Set<String> subRoleSet = new java.util.LinkedHashSet<>();
        subRoleSet.add("CN=a,DC=example,DC=com");
        subRoleSet.add("CN=b\\, c,DC=example,DC=com");
        subRoleSet.add("CN=d)(cn=*,DC=example,DC=com");
        assertEquals("(|(member:1.2.840.113556.1.4.1941:=CN=a,DC=example,DC=com)"
                + "(member:1.2.840.113556.1.4.1941:=CN=b\\5c, c,DC=example,DC=com)"
                + "(member:1.2.840.113556.1.4.1941:=CN=d\\29\\28cn=\\2a,DC=example,DC=com))", captureSubRoleFilter(subRoleSet));
    }

    /** Resolves the permission of an entry DN through updateSearchRoles with the given feature flags. */
    private String searchRoleOf(final String entryDn, final boolean roleEnabled, final boolean groupEnabled) {
        return searchRoleOf(entryDn, null, roleEnabled, groupEnabled);
    }

    /** As above, with the role name given instead of read from the DN (null reads it from the DN). */
    private String searchRoleOf(final String entryDn, final String givenName, final boolean roleEnabled, final boolean groupEnabled) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public boolean isLdapIgnoreNetbiosName() {
                return true;
            }

            @Override
            public boolean isLdapGroupNameWithUnderscores() {
                return false;
            }

            @Override
            public boolean isLdapRoleSearchRoleEnabled() {
                return roleEnabled;
            }

            @Override
            public boolean isLdapRoleSearchGroupEnabled() {
                return groupEnabled;
            }

            @Override
            public String getRoleSearchGroupPrefix() {
                return "2";
            }

            @Override
            public String getRoleSearchRolePrefix() {
                return "R";
            }

            @Override
            public boolean isLdapLowercasePermissionName() {
                return false;
            }
        });
        final LdapManager ldapManager = new LdapManager();
        ldapManager.fessConfig = ComponentUtil.getFessConfig();
        ldapManager.init();
        final java.util.Set<String> roleSet = new java.util.HashSet<>();
        final String name = givenName != null ? givenName : ldapManager.getSearchRoleName(entryDn);
        final String type = ldapManager.updateSearchRoles(roleSet, entryDn, name);
        // The returned type and the permission added must agree.
        if (type == null) {
            assertTrue(roleSet.toString(), roleSet.isEmpty());
            return null;
        }
        assertEquals(1, roleSet.size());
        final String permission = roleSet.iterator().next();
        assertTrue(permission, permission.startsWith(type));
        return permission;
    }

    @Test
    public void test_updateSearchRoles_ouRoleIsARole() {
        assertEquals("Radmin", searchRoleOf("CN=admin,OU=Role,DC=example,DC=com", true, true));
        assertEquals("Radmin", searchRoleOf("CN=admin,OU=Roles,DC=example,DC=com", true, true));
        // A role organizational unit may sit anywhere above the entry.
        assertEquals("Radmin", searchRoleOf("CN=admin,OU=Sub,OU=Roles,OU=Corp,DC=example,DC=com", true, true));
        // The attribute type and the value are both case-insensitive.
        assertEquals("Radmin", searchRoleOf("cn=admin,ou=role,dc=example,dc=com", true, true));
        assertEquals("Radmin", searchRoleOf("CN=admin,OU=ROLES,DC=example,DC=com", true, true));
        assertEquals("Radmin", searchRoleOf("CN=admin,Ou=rOlE,DC=example,DC=com", true, true));
    }

    @Test
    public void test_updateSearchRoles_otherOuIsAGroup() {
        assertEquals("2admin", searchRoleOf("CN=admin,OU=Groups,DC=example,DC=com", true, true));
        // The old substring check took these for roles.
        assertEquals("2admin", searchRoleOf("CN=admin,OU=Roles-Requests,OU=Groups,DC=example,DC=com", true, true));
        assertEquals("2admin", searchRoleOf("CN=admin,OU=Groups,OU=RoleOwners,DC=example,DC=com", true, true));
        assertEquals("2admin", searchRoleOf("CN=admin,OU=Role Requests,DC=example,DC=com", true, true));
        assertEquals("2admin", searchRoleOf("CN=admin,OU=NoRole,DC=example,DC=com", true, true));
        // "role" has to be an ou value, not the value of another attribute type.
        assertEquals("2admin", searchRoleOf("CN=admin,CN=Role,DC=example,DC=com", true, true));
        assertEquals("2admin", searchRoleOf("CN=admin,DC=Role,DC=example,DC=com", true, true));
    }

    @Test
    public void test_updateSearchRoles_escapedTextInCnIsNotAnOu() {
        // The comma is escaped, so "ou=role" is part of the CN value and not an RDN of its own.
        assertEquals("2x,ou=role", searchRoleOf("CN=x\\,ou=role,OU=Groups,DC=example,DC=com", true, true));
        assertEquals("2x,ou=roles", searchRoleOf("CN=x\\,ou=roles,OU=Groups,DC=example,DC=com", true, true));
    }

    @Test
    public void test_updateSearchRoles_multiValuedRdn() {
        assertEquals("Radmin", searchRoleOf("CN=admin+OU=Role,DC=example,DC=com", true, true));
        assertEquals("2admin", searchRoleOf("CN=admin+OU=Roles-Requests,DC=example,DC=com", true, true));
    }

    @Test
    public void test_updateSearchRoles_malformedDnIsAGroup() {
        // getSearchRoleName reads no name from such a DN, so the name is given here: what matters is
        // that a DN that does not parse falls to the less privileged class, never to a role.
        assertEquals("2admin", searchRoleOf("CN=admin,OU=Role,DC", "admin", true, true));
        assertEquals("2admin", searchRoleOf("CN=admin,OU=Role\\zz,DC=example,DC=com", "admin", true, true));
        // No role permission is produced for it even when the group feature is off.
        assertNull(searchRoleOf("CN=admin,OU=Role,DC", "admin", true, false));
        assertFalse(new LdapManager().isRoleEntry("CN=admin,OU=Role,DC"));
        assertFalse(new LdapManager().isRoleEntry("OU=Role\\zz"));
    }

    @Test
    public void test_updateSearchRoles_featureFlagsStillGate() {
        final String roleDn = "CN=admin,OU=Role,DC=example,DC=com";
        final String groupDn = "CN=admin,OU=Groups,DC=example,DC=com";
        assertEquals("Radmin", searchRoleOf(roleDn, true, false));
        assertNull(searchRoleOf(roleDn, false, true));
        assertNull(searchRoleOf(roleDn, false, false));
        assertEquals("2admin", searchRoleOf(groupDn, false, true));
        assertNull(searchRoleOf(groupDn, true, false));
        assertNull(searchRoleOf(groupDn, false, false));
    }

    @Test
    public void test_updateSubRoles_marksTheUserFailedWhenTheWalkThrowsAnError() {
        // The state write is in a finally, not only in the catch, so that a Throwable that is not an
        // Exception cannot strand the user in PENDING. corelib's own task handler also catches only
        // Exception, so nothing further downstream would settle it.
        registerGroupResolvingConfig();
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected void processSubRoles(final LdapUser user, final String bindDn, final java.util.Set<String> subRoleSet,
                    final String groupFilter, final java.util.Set<String> roleSet) {
                throw new StackOverflowError("walk blew the stack");
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();

        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "testuser");
        ldapUser.setPermissionState(FessUser.PermissionState.PENDING);

        try {
            ldapManager.updateSubRoles(ldapUser, "dc=example,dc=com", java.util.Set.of("CN=group1"), "(member=%s)",
                    new java.util.HashSet<>(List.of("2group1")), java.util.Set.of(), roles -> {});
            fail("the Error must still propagate");
        } catch (final StackOverflowError expected) {
            // propagating is correct; what matters is that the state was settled on the way out
        }

        assertEquals(FessUser.PermissionState.FAILED, ldapUser.getPermissionState());
    }

    // ========================================================================
    // Tests for Directory Timeouts
    // ========================================================================

    /**
     * Pins the shipped defaults. They are read with the raw keys rather than the generated accessors so this
     * assertion is about what {@code fess_config.properties} actually ships, not about the accessor wiring.
     */
    @Test
    public void test_ldapTimeoutDefaults() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();

        assertEquals("10000", fessConfig.get("ldap.connect.timeout"));
        assertEquals("30000", fessConfig.get("ldap.read.timeout"));
        assertEquals("60000", fessConfig.get("ldap.search.time.limit"));
    }

    @Test
    public void test_createEnvironment_appliesTimeouts() {
        ComponentUtil.setFessConfig(timeoutConfig(10000, 30000, 60000));
        final LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        final Hashtable<String, String> env =
                ldapManager.createEnvironment("com.sun.jndi.ldap.LdapCtxFactory", "simple", "ldap://localhost:389", "cn=admin", "secret");

        assertEquals("10000", env.get("com.sun.jndi.ldap.connect.timeout"));
        assertEquals("30000", env.get("com.sun.jndi.ldap.read.timeout"));
        // The pre-existing entries must survive.
        assertEquals("ldap://localhost:389", env.get(Context.PROVIDER_URL));
        assertEquals("cn=admin", env.get(Context.SECURITY_PRINCIPAL));
        assertEquals("secret", env.get(Context.SECURITY_CREDENTIALS));
    }

    @Test
    public void test_createEnvironment_omitsNonPositiveTimeouts() {
        ComponentUtil.setFessConfig(timeoutConfig(0, 1500, 60000));
        final LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        Hashtable<String, String> env =
                ldapManager.createEnvironment("com.sun.jndi.ldap.LdapCtxFactory", "simple", "ldap://localhost:389", "cn=admin", "secret");

        // 0 means "leave it to the JDK/OS default", so the property must not be present at all.
        assertNull(env.get("com.sun.jndi.ldap.connect.timeout"));
        assertEquals("1500", env.get("com.sun.jndi.ldap.read.timeout"));

        ComponentUtil.setFessConfig(timeoutConfig(1500, -1, 60000));
        ldapManager.init();
        env = ldapManager.createEnvironment("com.sun.jndi.ldap.LdapCtxFactory", "simple", "ldap://localhost:389", "cn=admin", "secret");

        assertEquals("1500", env.get("com.sun.jndi.ldap.connect.timeout"));
        assertNull(env.get("com.sun.jndi.ldap.read.timeout"));
    }

    @Test
    public void test_search_appliesSearchTimeLimit() throws Exception {
        ComponentUtil.setFessConfig(timeoutConfig(10000, 30000, 45000));
        final CapturingDirContext context = new CapturingDirContext();
        final CapturingLdapManager ldapManager = new CapturingLdapManager(context);
        ldapManager.init();

        final String[] returningAttrs = { "memberOf" };
        ldapManager.search("dc=example,dc=com", "(cn=test)", returningAttrs, Hashtable::new, result -> {});

        assertEquals("dc=example,dc=com", context.capturedName);
        assertEquals("(cn=test)", context.capturedFilter);
        assertEquals(45000, context.capturedControls.getTimeLimit());
        assertEquals(SearchControls.SUBTREE_SCOPE, context.capturedControls.getSearchScope());
        assertEquals(1, context.capturedControls.getReturningAttributes().length);
        assertEquals("memberOf", context.capturedControls.getReturningAttributes()[0]);
    }

    @Test
    public void test_search_nonPositiveTimeLimitMeansNoLimit() throws Exception {
        final CapturingDirContext context = new CapturingDirContext();
        final CapturingLdapManager ldapManager = new CapturingLdapManager(context);

        // 0 is SearchControls' own contract for "wait indefinitely", and a negative value must not be
        // forwarded to SearchControls either.
        for (final int timeLimit : new int[] { 0, -1 }) {
            ComponentUtil.setFessConfig(timeoutConfig(10000, 30000, timeLimit));
            ldapManager.init();
            ldapManager.search("dc=example,dc=com", "(cn=test)", null, Hashtable::new, result -> {});
            assertEquals(0, context.capturedControls.getTimeLimit());
        }

        ComponentUtil.setFessConfig(timeoutConfig(10000, 30000, 5000));
        ldapManager.init();
        ldapManager.search("dc=example,dc=com", "(cn=test)", null, Hashtable::new, result -> {});
        assertEquals(5000, context.capturedControls.getTimeLimit());
    }

    @Test
    public void test_getSAMAccountGroupName_appliesSearchTimeLimit() throws Exception {
        ComponentUtil.setFessConfig(timeoutConfig(10000, 30000, 45000));
        final CapturingDirContext context = new CapturingDirContext();
        // getSAMAccountGroupName runs context.search directly instead of going through search().
        final CapturingLdapManager ldapManager = new CapturingLdapManager(context) {
            @Override
            protected Hashtable<String, String> createSearchEnv() {
                return new Hashtable<>();
            }
        };
        ldapManager.init();

        ldapManager.getSAMAccountGroupName("cn=testGroup,dc=example,dc=com");

        assertEquals("cn=testGroup,dc=example,dc=com", context.capturedName);
        assertEquals("(objectClass=*)", context.capturedFilter);
        assertEquals(45000, context.capturedControls.getTimeLimit());
        assertEquals(SearchControls.OBJECT_SCOPE, context.capturedControls.getSearchScope());
    }

    @Test
    public void test_search_warnsOnlyWhenTheDirectoryDoesNotAnswer() throws Exception {
        ComponentUtil.setFessConfig(timeoutConfig(10000, 30000, 45000));
        final CapturingDirContext context = new CapturingDirContext();
        final CapturingLdapManager ldapManager = new CapturingLdapManager(context);
        ldapManager.init();

        final LogCapturingAppender appender = LogCapturingAppender.attach(LdapManager.class);
        try {
            // A read timeout reaches JNDI callers as a CommunicationException.
            context.searchException = new CommunicationException("LDAP response read timed out, timeout used: 30000 ms.");
            try {
                ldapManager.search("dc=example,dc=com", "(cn=test)", null, Hashtable::new, result -> {});
                fail("LdapOperationException should be thrown.");
            } catch (final LdapOperationException e) {
                assertTrue(e.getMessage().contains("dc=example,dc=com"));
            }

            final List<String> warnings = appender.warnings();
            assertEquals(1, warnings.size());
            assertTrue(warnings.get(0).contains("dc=example,dc=com"));
            assertTrue(warnings.get(0).contains("(cn=test)"));
            assertTrue(warnings.get(0).contains("30000"));
            assertTrue(warnings.get(0).contains("45000"));

            // An ordinary directory error is not a timeout and must not be promoted to WARN.
            context.searchException = new NameNotFoundException("dc=example,dc=com");
            try {
                ldapManager.search("dc=example,dc=com", "(cn=test)", null, Hashtable::new, result -> {});
                fail("LdapOperationException should be thrown.");
            } catch (final LdapOperationException e) {
                // expected
            }
            assertEquals(1, appender.warnings().size());
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_getDirContext_failureNamesTheTarget() {
        ComponentUtil.setFessConfig(timeoutConfig(10000, 30000, 45000));
        final LdapManager ldapManager = new LdapManager();
        ldapManager.init();

        final Hashtable<String, String> env = new Hashtable<>();
        // An unresolvable factory fails inside InitialDirContext without touching the network.
        env.put(Context.INITIAL_CONTEXT_FACTORY, "org.codelibs.fess.ldap.NoSuchLdapCtxFactory");
        env.put(Context.PROVIDER_URL, "ldap://ldap.example.com:389");

        try {
            ldapManager.getDirContext(() -> env);
            fail("LdapOperationException should be thrown.");
        } catch (final LdapOperationException e) {
            // validate() reports this message at WARN, so it has to say which directory and which bound.
            assertTrue(e.getMessage().contains("ldap://ldap.example.com:389"), e.getMessage());
            assertTrue(e.getMessage().contains("connectTimeout=10000ms"), e.getMessage());
        }
    }

    private static FessConfig timeoutConfig(final int connectTimeout, final int readTimeout, final int searchTimeLimit) {
        return new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getLdapConnectTimeoutAsInteger() {
                return Integer.valueOf(connectTimeout);
            }

            @Override
            public Integer getLdapReadTimeoutAsInteger() {
                return Integer.valueOf(readTimeout);
            }

            @Override
            public Integer getLdapSearchTimeLimitAsInteger() {
                return Integer.valueOf(searchTimeLimit);
            }
        };
    }

    /**
     * What one {@link LdapManager#login(String, String)} call handed to the directory: the name the bind principal was
     * built from, and the name of the {@link LdapUser} it produced.
     */
    private static class LoginProbe {
        final List<String> boundNames = new ArrayList<>();

        final List<String> userNames = new ArrayList<>();

        OptionalEntity<FessUser> result;
    }

    /** Runs a password login against an {@link LdapManager} whose directory is replaced by a recorder. */
    private LoginProbe probeLogin(final String typed) {
        final LoginProbe probe = new LoginProbe();
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected boolean validate() {
                return true;
            }

            @Override
            protected Hashtable<String, String> createSearchEnv(final String username, final String password) {
                probe.boundNames.add(username);
                return new Hashtable<>();
            }

            @Override
            protected DirContextHolder getDirContext(final Supplier<Hashtable<String, String>> envSupplier) {
                return new DirContextHolder(null);
            }

            @Override
            protected LdapUser createLdapUser(final String username, final Hashtable<String, String> env) {
                probe.userNames.add(username);
                return super.createLdapUser(username, env);
            }

            @Override
            protected boolean allowEmptyGroupAndRole(final LdapUser ldapUser) {
                return true;
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();
        probe.result = ldapManager.login(typed, "secret");
        return probe;
    }

    private void registerProviderConfig() {
        registerProviderConfig(-1);
    }

    @SuppressWarnings("serial")
    private void registerProviderConfig(final int maxUsernameLength) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public String getLdapProviderUrl() {
                return "ldap://localhost:389";
            }

            @Override
            public Integer getLdapMaxUsernameLengthAsInteger() {
                return Integer.valueOf(maxUsernameLength);
            }
        });
    }

    /**
     * The directory ignores the blanks around a uid when it compares it, so a bind with " alice" succeeds as alice. The
     * name Fess keeps for the session, the audit log and the login attempt limit must then be alice as well, not a
     * second spelling of the same account.
     */
    @Test
    public void test_login_surroundingWhitespaceIsDropped() {
        registerProviderConfig();
        for (final String typed : new String[] { " alice", "alice ", "  alice  ", "\talice", "alice\t", "\talice \t",
                "\u3000alice\u3000" }) {
            final LoginProbe probe = probeLogin(typed);
            assertEquals(typed, List.of("alice"), probe.boundNames);
            assertEquals(typed, List.of("alice"), probe.userNames);
            assertTrue(typed, probe.result.isPresent());
            assertEquals(typed, "alice", probe.result.get().getName());
        }
    }

    @Test
    public void test_login_innerWhitespaceIsKept() {
        registerProviderConfig();
        final LoginProbe probe = probeLogin(" al ice ");
        assertEquals(List.of("al ice"), probe.boundNames);
        assertEquals(List.of("al ice"), probe.userNames);
    }

    @Test
    public void test_login_nameWithoutSurroundingWhitespaceIsUnchanged() {
        registerProviderConfig();
        final LoginProbe probe = probeLogin("alice");
        assertEquals(List.of("alice"), probe.boundNames);
        assertEquals(List.of("alice"), probe.userNames);
    }

    @Test
    public void test_login_whitespaceOnlyNameIsStillRejectedBeforeAnyBind() {
        registerProviderConfig();
        for (final String typed : new String[] { "", " ", "   ", "\t", " \t ", "\u3000", null }) {
            final LoginProbe probe = probeLogin(typed);
            assertTrue(String.valueOf(typed), probe.boundNames.isEmpty());
            assertFalse(String.valueOf(typed), probe.result.isPresent());
        }
    }

    /**
     * ldap.max.username.length cuts a long name down to what an old Active Directory accepts as a logon name, and
     * the directory then binds the cut name. Everything Fess derives from the name -- the user, the role search,
     * the permission name, the session -- has to use the cut name too, or "aliceroot" with alice's password signs in
     * as alice and is then looked up, and granted roles, as the unrelated account aliceroot.
     */
    @Test
    public void test_login_longNameIsCutOnceForEverything() {
        registerProviderConfig(5);
        for (final String typed : new String[] { "aliceroot", " aliceroot", "aliceroot ", "alice", "alice ", " alice " }) {
            final LoginProbe probe = probeLogin(typed);
            assertEquals(typed, List.of("alice"), probe.boundNames);
            assertEquals(typed, List.of("alice"), probe.userNames);
            assertTrue(typed, probe.result.isPresent());
            assertEquals(typed, "alice", probe.result.get().getName());
        }
    }

    /** The blanks are dropped before the cut, and a blank the cut leaves at the end goes as well. */
    @Test
    public void test_login_blanksAreDroppedBeforeAndAfterTheCut() {
        registerProviderConfig(6);
        // 9 characters once the blanks around it are gone; the cut falls right behind the blank
        final LoginProbe probe = probeLogin("  alice bob  ");
        assertEquals(List.of("alice"), probe.boundNames);
        assertEquals(List.of("alice"), probe.userNames);
    }

    @Test
    public void test_login_nameWithinTheLimitIsUnchanged() {
        registerProviderConfig(5);
        for (final String typed : new String[] { "alice", "bob", "a b" }) {
            final LoginProbe probe = probeLogin(typed);
            assertEquals(typed, List.of(typed), probe.boundNames);
            assertEquals(typed, List.of(typed), probe.userNames);
        }
    }

    @Test
    public void test_login_aNegativeLimitCutsNothing() {
        for (final int disabled : new int[] { -1, -100 }) {
            registerProviderConfig(disabled);
            final String longName = "a".repeat(300);
            final LoginProbe probe = probeLogin(longName);
            assertEquals(List.of(longName), probe.boundNames);
            assertEquals(List.of(longName), probe.userNames);
        }
    }

    @Test
    public void test_login_cuttingTheNameIsLoggedAtDebugOnce() {
        registerProviderConfig(5);
        final LogCapturingAppender appender = LogCapturingAppender.attach(LdapManager.class.getName(), Level.DEBUG);
        try {
            probeLogin("aliceroot");
            final List<String> cut =
                    appender.messagesOnThisThreadAt(Level.DEBUG).stream().filter(m -> m.contains("ldap.max.username.length")).toList();
            assertEquals(cut.toString(), 1, cut.size());
            assertTrue(cut.get(0), cut.get(0).contains("aliceroot") && cut.get(0).contains("alice"));

            // normalizing a name by itself, as the reserved-name check of the login form does, logs nothing
            registerProviderConfig(5);
            final LdapManager ldapManager = new LdapManager();
            ldapManager.init();
            assertEquals("alice", ldapManager.normalizeLoginName("aliceroot"));
            assertEquals("alice", ldapManager.normalizeLoginName("aliceroot"));

            // a name that needs no cut adds nothing
            probeLogin("alice");
            assertEquals(1,
                    appender.messagesOnThisThreadAt(Level.DEBUG).stream().filter(m -> m.contains("ldap.max.username.length")).count());
        } finally {
            appender.detach();
        }
    }

    /**
     * The directory can end a search with an error after it has sent some of the entries. What arrived
     * is not the answer: a group missing from it is a deny entry the search filter never sees.
     */
    @Test
    public void test_search_cutShort_isFailure() throws Exception {
        final List<NamingException> cuts = List.of(new SizeLimitExceededException(), new TimeLimitExceededException());
        for (final NamingException cut : cuts) {
            final CapturingDirContext context = new CapturingDirContext();
            context.results = new CutShortSearchResults(cut, "cn=sales,dc=example,dc=com");
            final AtomicBoolean consumed = new AtomicBoolean();

            assertThrows(LdapOperationException.class, () -> directory(context).search("dc=example,dc=com", "(cn=*)", null,
                    () -> new Hashtable<>(), result -> consumed.set(true)));
            assertFalse(consumed.get(), cut.getClass().getSimpleName());
        }
    }

    /**
     * A search from the root of an Active Directory domain returns continuation references, which the
     * provider reports as a {@link PartialResultException} after the last entry. The entries are the answer.
     */
    @Test
    public void test_search_unfollowedReferral_keepsEntries() throws Exception {
        final CapturingDirContext context = new CapturingDirContext();
        context.results = new CutShortSearchResults(new PartialResultException(), "cn=sales,dc=example,dc=com");
        final List<String> names = new ArrayList<>();

        directory(context).search("dc=example,dc=com", "(cn=*)", null, () -> new Hashtable<>(),
                result -> result.forEach(entry -> names.add(entry.getName())));

        assertEquals(List.of("cn=sales,dc=example,dc=com"), names);
    }

    @Test
    public void test_updateSubRoles_cutShortSearch_isNotResolved() throws Exception {
        final CapturingDirContext context = new CapturingDirContext();
        context.results = new CutShortSearchResults(new SizeLimitExceededException(), "cn=all-staff,dc=example,dc=com");
        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "alice");
        ldapUser.setPermissionState(PermissionState.PENDING);
        final AtomicBoolean published = new AtomicBoolean();

        directory(context).updateSubRoles(ldapUser, "dc=example,dc=com", Set.of("cn=sales,dc=example,dc=com"), "(member=%s)",
                new HashSet<>(), new HashSet<>(), roles -> published.set(true));

        assertEquals(PermissionState.FAILED, ldapUser.getPermissionState());
        assertFalse(published.get());
    }

    /** The lookup of the account itself must not turn into a user who is a member of nothing. */
    @Test
    public void test_getRoles_cutShortAccountSearch_isFailure() throws Exception {
        final CapturingDirContext context = new CapturingDirContext();
        context.results = new CutShortSearchResults(new TimeLimitExceededException());

        assertThrows(LdapOperationException.class, () -> directory(context).getRoles(new LdapUser(new Hashtable<>(), "alice"),
                "dc=example,dc=com", "(uid=%s)", "", roles -> {}));
    }

    // ========================================================================
    // Tests for the sAMAccountName of a group (ldap.samaccountname.group)
    // ========================================================================

    /**
     * The sAMAccountName permissions of the direct groups do not depend on the nested-group walk: with a
     * blank ldap.group.filter they still have to be looked up, off the login thread.
     */
    @Test
    public void test_getRoles_blankGroupFilter_looksUpSamAccountNamesInTheBackground() {
        registerGroupResolvingConfig(true);
        final List<String> lookedUp = new ArrayList<>();
        final List<Runnable> scheduled = new ArrayList<>();
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected void search(final String baseDn, final String filter, final String[] returningAttrs,
                    final Supplier<Hashtable<String, String>> envSupplier, final SearchConsumer consumer) {
                try {
                    consumer.accept(List.of(memberOfResult("CN=group1,OU=group,DC=example,DC=com")));
                } catch (final NamingException e) {
                    throw new IllegalStateException(e);
                }
            }

            @Override
            protected void scheduleSubRoleUpdate(final LdapUser user, final String bindDn, final Set<String> subRoleSet,
                    final String groupFilter, final Set<String> roleSet, final Set<String> sAMAccountGroupNameSet,
                    final Consumer<String[]> lazyLoading) {
                scheduled.add(() -> updateSubRoles(user, bindDn, subRoleSet, groupFilter, roleSet, sAMAccountGroupNameSet, lazyLoading));
            }

            @Override
            protected OptionalEntity<String> getSAMAccountGroupName(final String groupDn) {
                lookedUp.add(groupDn);
                return OptionalEntity.of(getLeafCommonName(groupDn) + "sam");
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();
        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "testuser");
        final AtomicReference<String[]> published = new AtomicReference<>();

        final String[] direct = ldapManager.getRoles(ldapUser, "dc=example,dc=com", "(uid=%s)", "", published::set);

        assertEquals(List.of("2group1"), List.of(direct));
        assertTrue(lookedUp.isEmpty(), lookedUp.toString());
        assertEquals(1, scheduled.size());
        assertEquals(PermissionState.PENDING, ldapUser.getPermissionState());

        scheduled.get(0).run();

        assertEquals(List.of("CN=group1,OU=group,DC=example,DC=com"), lookedUp);
        assertEquals(Set.of("2group1", "2group1sam"), Set.of(published.get()));
        assertEquals(PermissionState.RESOLVED, ldapUser.getPermissionState());
    }

    /** A user whose direct entries are all roles has no group to look up, so nothing is scheduled. */
    @Test
    public void test_getRoles_blankGroupFilter_withoutADirectGroup_schedulesNothing() {
        registerGroupResolvingConfig(true);
        final AtomicBoolean scheduled = new AtomicBoolean(false);
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected void search(final String baseDn, final String filter, final String[] returningAttrs,
                    final Supplier<Hashtable<String, String>> envSupplier, final SearchConsumer consumer) {
                try {
                    consumer.accept(List.of(memberOfResult("CN=admin,OU=Role,DC=example,DC=com")));
                } catch (final NamingException e) {
                    throw new IllegalStateException(e);
                }
            }

            @Override
            protected void scheduleSubRoleUpdate(final LdapUser user, final String bindDn, final Set<String> subRoleSet,
                    final String groupFilter, final Set<String> roleSet, final Set<String> sAMAccountGroupNameSet,
                    final Consumer<String[]> lazyLoading) {
                scheduled.set(true);
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();
        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "testuser");

        ldapManager.getRoles(ldapUser, "dc=example,dc=com", "(uid=%s)", "", roles -> {});

        assertFalse(scheduled.get());
        assertEquals(PermissionState.RESOLVED, ldapUser.getPermissionState());
    }

    /** A sAMAccountName that could not be read may be the one a document denies. */
    @Test
    public void test_updateSubRoles_failedSamAccountNameSearch_isNotResolved() throws Exception {
        final List<NamingException> failures =
                List.of(new CommunicationException(), new TimeLimitExceededException(), new NamingException("refused"));
        for (final NamingException failure : failures) {
            final CapturingDirContext context = new CapturingDirContext();
            context.searchException = failure;

            assertSamAccountNameLookupFails(samDirectory(context), failure.getClass().getSimpleName());
        }
    }

    /** The same when the failure only shows up while the results are read. */
    @Test
    public void test_updateSubRoles_cutShortSamAccountNameSearch_isNotResolved() throws Exception {
        final CapturingDirContext context = new CapturingDirContext();
        context.results = new CutShortSearchResults(new TimeLimitExceededException());

        assertSamAccountNameLookupFails(samDirectory(context), "cut short");
    }

    /** The lookup binds on its own; a bind that fails leaves the name as unread as a failed search does. */
    @Test
    public void test_updateSubRoles_failedSamAccountNameBind_isNotResolved() {
        registerGroupResolvingConfig(true);
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected Hashtable<String, String> createSearchEnv() {
                return new Hashtable<>();
            }

            @Override
            protected DirContextHolder getDirContext(final Supplier<Hashtable<String, String>> envSupplier) {
                throw new LdapOperationException("Failed to create DirContext.");
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();

        assertSamAccountNameLookupFails(ldapManager, "bind");
    }

    /** The lookups for the nested groups report a failure in the same way as those for the direct ones. */
    @Test
    public void test_updateSubRoles_failedSamAccountNameSearchOfANestedGroup_isNotResolved() throws Exception {
        final CapturingDirContext context = new CapturingDirContext();
        context.searchException = new CommunicationException();
        registerGroupResolvingConfig(true);
        final LdapManager ldapManager = new CapturingLdapManager(context) {
            @Override
            protected Hashtable<String, String> createSearchEnv() {
                return new Hashtable<>();
            }

            @Override
            protected int getSearchTimeLimit() {
                return 0;
            }

            @Override
            protected void search(final String baseDn, final String filter, final String[] returningAttrs,
                    final Supplier<Hashtable<String, String>> envSupplier, final SearchConsumer consumer) {
                try {
                    consumer.accept(List.of(groupResult("CN=parent,OU=group,DC=example,DC=com")));
                } catch (final NamingException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();
        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "alice");
        ldapUser.setPermissionState(PermissionState.PENDING);
        final AtomicBoolean published = new AtomicBoolean();

        ldapManager.updateSubRoles(ldapUser, "dc=example,dc=com", Set.of("CN=group1"), "(member=%s)", new HashSet<>(), new HashSet<>(),
                roles -> published.set(true));

        assertEquals(PermissionState.FAILED, ldapUser.getPermissionState());
        assertFalse(published.get());
    }

    /**
     * Answers that simply carry no sAMAccountName are the whole answer: no entry (a directory other than
     * Active Directory), no entry but continuation references (a search from the root of an Active
     * Directory domain), or an entry without the attribute.
     */
    @Test
    public void test_updateSubRoles_groupWithoutSamAccountName_isResolved() throws Exception {
        final List<NamingEnumeration<SearchResult>> answers =
                List.of(new EmptySearchResults(), new CutShortSearchResults(new PartialResultException()),
                        new CutShortSearchResults(new PartialResultException(), "cn=sales,dc=example,dc=com"));
        for (final NamingEnumeration<SearchResult> answer : answers) {
            final CapturingDirContext context = new CapturingDirContext();
            context.results = answer;
            final LdapManager ldapManager = samDirectory(context);
            final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "alice");
            ldapUser.setPermissionState(PermissionState.PENDING);
            final AtomicReference<String[]> published = new AtomicReference<>();

            ldapManager.updateSubRoles(ldapUser, "dc=example,dc=com", Set.of(), "", new HashSet<>(Set.of("2sales")),
                    Set.of("cn=sales,dc=example,dc=com"), published::set);

            assertEquals(PermissionState.RESOLVED, ldapUser.getPermissionState());
            assertEquals(List.of("2sales"), List.of(published.get()));
        }
    }

    /** Two groups may have the same CN in different OUs: a member of one gets the sAMAccountName of that group only. */
    @Test
    public void test_getRoles_samAccountNameComesFromTheGroupsOwnEntry() throws Exception {
        assertEquals(Set.of("2twin", "2sam-tokyo"), resolveAgainstTwinGroups("", "CN=twin,OU=Tokyo,DC=example,DC=com"));
    }

    /** The same for a group that the nested-group filter adds. */
    @Test
    public void test_getRoles_samAccountNameOfANestedGroupComesFromItsOwnEntry() throws Exception {
        assertEquals(Set.of("2child", "2sam-child", "2twin", "2sam-tokyo"),
                resolveAgainstTwinGroups("(member=%s)", "CN=child,OU=Tokyo,DC=example,DC=com", "CN=twin,OU=Tokyo,DC=example,DC=com"));
    }

    private Set<String> resolveAgainstTwinGroups(final String groupFilter, final String directGroupDn, final String... nestedGroupDns)
            throws NamingException {
        registerGroupResolvingConfig(true);
        final List<Runnable> scheduled = new ArrayList<>();
        final LdapManager ldapManager = new CapturingLdapManager(new TwinGroupsDirContext()) {
            @Override
            protected Hashtable<String, String> createSearchEnv() {
                return new Hashtable<>();
            }

            @Override
            protected int getSearchTimeLimit() {
                return 0;
            }

            @Override
            protected void search(final String baseDn, final String filter, final String[] returningAttrs,
                    final Supplier<Hashtable<String, String>> envSupplier, final SearchConsumer consumer) {
                final List<SearchResult> results = new ArrayList<>();
                if (filter.startsWith("(uid=")) {
                    results.add(memberOfResult(directGroupDn));
                } else {
                    for (final String nestedGroupDn : nestedGroupDns) {
                        results.add(groupResult(nestedGroupDn));
                    }
                }
                try {
                    consumer.accept(results);
                } catch (final NamingException e) {
                    throw new IllegalStateException(e);
                }
            }

            @Override
            protected void scheduleSubRoleUpdate(final LdapUser user, final String bindDn, final Set<String> subRoleSet,
                    final String filter, final Set<String> roleSet, final Set<String> sAMAccountGroupSet,
                    final Consumer<String[]> lazyLoading) {
                scheduled.add(() -> updateSubRoles(user, bindDn, subRoleSet, filter, roleSet, sAMAccountGroupSet, lazyLoading));
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();
        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "testuser");
        final AtomicReference<String[]> published = new AtomicReference<>();

        ldapManager.getRoles(ldapUser, "dc=example,dc=com", "(uid=%s)", groupFilter, published::set);
        scheduled.forEach(Runnable::run);

        assertEquals(PermissionState.RESOLVED, ldapUser.getPermissionState());
        return Set.of(published.get());
    }

    /** A read of an entry reports a missing one, or a reference that is not followed, with an exception. */
    @Test
    public void test_updateSubRoles_noEntryForTheGroupDn_isResolved() throws Exception {
        for (final NamingException answer : List.of(new NameNotFoundException(), new PartialResultException())) {
            final CapturingDirContext context = new CapturingDirContext();
            context.searchException = answer;
            final LdapManager ldapManager = samDirectory(context);
            final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "alice");
            ldapUser.setPermissionState(PermissionState.PENDING);
            final AtomicReference<String[]> published = new AtomicReference<>();

            ldapManager.updateSubRoles(ldapUser, "dc=example,dc=com", Set.of(), "", new HashSet<>(Set.of("2sales")),
                    Set.of("cn=sales,dc=example,dc=com"), published::set);

            assertEquals(PermissionState.RESOLVED, ldapUser.getPermissionState());
            assertEquals(List.of("2sales"), List.of(published.get()));
        }
    }

    /** A directory whose sAMAccountName lookups run against the given context. */
    private LdapManager samDirectory(final CapturingDirContext context) {
        registerGroupResolvingConfig(true);
        final LdapManager ldapManager = new CapturingLdapManager(context) {
            @Override
            protected Hashtable<String, String> createSearchEnv() {
                return new Hashtable<>();
            }

            @Override
            protected int getSearchTimeLimit() {
                return 0;
            }
        };
        ldapManager.fessConfig = ComponentUtil.getFessConfig();
        return ldapManager;
    }

    private void assertSamAccountNameLookupFails(final LdapManager ldapManager, final String message) {
        final LdapUser ldapUser = new LdapUser(new Hashtable<>(), "alice");
        ldapUser.setPermissionState(PermissionState.PENDING);
        final AtomicBoolean published = new AtomicBoolean();

        ldapManager.updateSubRoles(ldapUser, "dc=example,dc=com", Set.of(), "", new HashSet<>(Set.of("2sales")),
                Set.of("cn=sales,dc=example,dc=com"), roles -> published.set(true));

        assertEquals(message, PermissionState.FAILED, ldapUser.getPermissionState());
        assertFalse(published.get(), message);
    }

    private static LdapManager directory(final CapturingDirContext context) {
        final LdapManager ldapManager = new CapturingLdapManager(context);
        ldapManager.init();
        return ldapManager;
    }

    /**
     * Results that end in an error, behaving like the JDK provider: {@link #hasMore()} reports the error
     * and {@link #hasMoreElements()} swallows it and answers false.
     */
    private static class CutShortSearchResults extends EmptySearchResults {
        private final NamingException cut;

        private final Iterator<String> names;

        CutShortSearchResults(final NamingException cut, final String... names) {
            this.cut = cut;
            this.names = List.of(names).iterator();
        }

        @Override
        public boolean hasMoreElements() {
            try {
                return hasMore();
            } catch (final NamingException e) {
                return false;
            }
        }

        @Override
        public boolean hasMore() throws NamingException {
            if (names.hasNext()) {
                return true;
            }
            throw cut;
        }

        @Override
        public SearchResult nextElement() {
            return next();
        }

        @Override
        public SearchResult next() {
            final String name = names.next();
            final SearchResult result = new SearchResult(name, null, new BasicAttributes());
            // the group walk reads the full name, which a result only has when the provider set one
            result.setNameInNamespace(name);
            return result;
        }
    }

    /** An {@link LdapManager} whose directory context is a {@link CapturingDirContext}. */
    private static class CapturingLdapManager extends LdapManager {
        private final CapturingDirContext context;

        CapturingLdapManager(final CapturingDirContext context) {
            this.context = context;
        }

        @Override
        protected DirContextHolder getDirContext(final Supplier<Hashtable<String, String>> envSupplier) {
            return new DirContextHolder(context);
        }
    }

    /** A directory context that records the {@link SearchControls} it is handed. */
    private static class CapturingDirContext extends InitialDirContext {
        String capturedName;

        String capturedFilter;

        SearchControls capturedControls;

        NamingException searchException;

        NamingEnumeration<SearchResult> results;

        CapturingDirContext() throws NamingException {
            super(true); // lazy: do not resolve an initial context
        }

        @Override
        public NamingEnumeration<SearchResult> search(final String name, final String filter, final SearchControls cons)
                throws NamingException {
            capturedName = name;
            capturedFilter = filter;
            capturedControls = cons;
            if (searchException != null) {
                throw searchException;
            }
            return results != null ? results : new EmptySearchResults();
        }

        @Override
        public NamingEnumeration<SearchResult> search(final Name name, final String filter, final SearchControls cons)
                throws NamingException {
            return search(name.toString(), filter, cons);
        }

        @Override
        public void close() {
            // nothing to release
        }
    }

    /** An empty result enumeration, enough for {@link java.util.Collections#list}. */
    private static class EmptySearchResults implements NamingEnumeration<SearchResult> {
        @Override
        public boolean hasMoreElements() {
            return false;
        }

        @Override
        public SearchResult nextElement() {
            throw new NoSuchElementException();
        }

        @Override
        public boolean hasMore() throws NamingException {
            return false;
        }

        @Override
        public SearchResult next() throws NamingException {
            throw new NoSuchElementException();
        }

        @Override
        public void close() {
            // nothing to release
        }
    }

    /**
     * A directory with two groups named "twin" in two OUs. A subtree search by name answers both, the
     * Osaka one first; a read of an entry answers that entry only.
     */
    private static class TwinGroupsDirContext extends CapturingDirContext {
        private final Map<String, String> samAccountNames = new LinkedHashMap<>();

        TwinGroupsDirContext() throws NamingException {
            samAccountNames.put("CN=twin,OU=Osaka,DC=example,DC=com", "sam-osaka");
            samAccountNames.put("CN=twin,OU=Tokyo,DC=example,DC=com", "sam-tokyo");
            samAccountNames.put("CN=child,OU=Tokyo,DC=example,DC=com", "sam-child");
        }

        @Override
        public NamingEnumeration<SearchResult> search(final String name, final String filter, final SearchControls cons) {
            final String prefix = "CN=" + filter.substring("(name=".length(), filter.length() - 1) + ",";
            return resultsOf(samAccountNames.keySet().stream().filter(dn -> dn.startsWith(prefix)).toList());
        }

        @Override
        public NamingEnumeration<SearchResult> search(final Name name, final String filter, final SearchControls cons)
                throws NamingException {
            if (cons.getSearchScope() != SearchControls.OBJECT_SCOPE || !samAccountNames.containsKey(name.toString())) {
                throw new NameNotFoundException(name.toString());
            }
            return resultsOf(List.of(name.toString()));
        }

        private NamingEnumeration<SearchResult> resultsOf(final List<String> dns) {
            final Iterator<String> iterator = dns.iterator();
            return new EmptySearchResults() {
                @Override
                public boolean hasMore() {
                    return iterator.hasNext();
                }

                @Override
                public SearchResult next() {
                    final String dn = iterator.next();
                    return new SearchResult(dn, null, new BasicAttributes("sAMAccountName", samAccountNames.get(dn)));
                }
            };
        }
    }

    /** A directory that answers as scripted and keeps what was sent to it. */
    private static class RecordingLdapManager extends LdapManager {
        final List<String> requests = new ArrayList<>();
        final Deque<NamingException> refusals = new ArrayDeque<>();

        @Override
        protected void insert(final String entryDN, final Attributes entry, final Supplier<Hashtable<String, String>> envSupplier) {
            record("add " + entryDN + (entry.get("member") == null ? "" : " member=[" + value(entry.get("member")) + "]"));
        }

        @Override
        protected void modify(final String dn, final List<ModificationItem> modifyList,
                final Supplier<Hashtable<String, String>> envSupplier) {
            final StringBuilder buf = new StringBuilder("modify ").append(dn);
            modifyList.forEach(m -> buf.append(m.getModificationOp() == DirContext.ADD_ATTRIBUTE ? " +" : " -")
                    .append(m.getAttribute().getID())
                    .append("=[")
                    .append(value(m.getAttribute()))
                    .append(']'));
            record(buf.toString());
        }

        @Override
        protected void delete(final String entryDN, final Supplier<Hashtable<String, String>> envSupplier) {
            requests.add("delete " + entryDN);
        }

        @Override
        protected void search(final String baseDn, final String filter, final String[] returningAttrs,
                final Supplier<Hashtable<String, String>> envSupplier, final SearchConsumer consumer) {
            try {
                // Roles and groups to be added are not there yet; everything else is.
                final SearchResult entry = new SearchResult(filter, null, new BasicAttributes());
                entry.setNameInNamespace(filter + "," + baseDn);
                consumer.accept(baseDn.startsWith("ou=New") ? new ArrayList<>() : List.of(entry));
            } catch (final NamingException e) {
                throw new LdapOperationException(e.getMessage(), e);
            }
        }

        private void record(final String request) {
            requests.add(request);
            final NamingException refusal = refusals.poll();
            if (refusal != null) {
                throw new LdapOperationException("refused " + request, refusal);
            }
        }

        private static Object value(final Attribute attribute) {
            try {
                return attribute.get();
            } catch (final NamingException e) {
                throw new LdapOperationException(e.getMessage(), e);
            }
        }
    }

    @SuppressWarnings("serial")
    private RecordingLdapManager recordingLdapManager(final String baseDn) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public String getLdapAttrSurname() {
                return "sn";
            }

            @Override
            public String getLdapAttrGivenName() {
                return "givenName";
            }

            @Override
            public String getLdapAttrMail() {
                return "mail";
            }

            @Override
            public String getLdapAttrUidNumber() {
                return "uidNumber";
            }

            @Override
            public String getLdapAttrGidNumber() {
                return "gidNumber";
            }

            @Override
            public boolean isLdapAdminEnabled() {
                return true;
            }

            @Override
            public boolean isLdapAdminEnabled(final String username) {
                return true;
            }

            @Override
            public String getLdapAdminRoleBaseDn() {
                return baseDn;
            }

            @Override
            public String getLdapAdminRoleFilter() {
                return "cn=%s";
            }

            @Override
            public String getLdapAdminRoleObjectClasses() {
                return "groupOfNames";
            }

            @Override
            public String getLdapAdminGroupBaseDn() {
                return baseDn;
            }

            @Override
            public String getLdapAdminGroupFilter() {
                return "cn=%s";
            }

            @Override
            public String getLdapAdminGroupObjectClasses() {
                return "groupOfNames";
            }

            @Override
            public String getLdapAdminUserBaseDn() {
                return "ou=People";
            }

            @Override
            public String getLdapAdminUserFilter() {
                return "uid=%s";
            }
        });
        final RecordingLdapManager ldapManager = new RecordingLdapManager();
        ldapManager.init();
        return ldapManager;
    }

    private static Role role(final String name) {
        final Role role = new Role();
        role.setName(name);
        return role;
    }

    private static Group group(final String name) {
        final Group group = new Group();
        group.setName(name);
        return group;
    }

    /** A user that belongs to group "g" and has role "r". */
    private static User member(final String name) {
        final User user = new User();
        user.setName(name);
        user.setGroups(new String[] { Base64.getUrlEncoder().encodeToString("g".getBytes(StandardCharsets.UTF_8)) });
        user.setRoles(new String[] { Base64.getUrlEncoder().encodeToString("r".getBytes(StandardCharsets.UTF_8)) });
        return user;
    }

    /** An accepted add is all that is sent: Active Directory, for one, has no use for an empty member. */
    @Test
    public void test_insert_roleAndGroup_accepted() {
        final RecordingLdapManager ldapManager = recordingLdapManager("ou=New");

        ldapManager.insert(role("r"));
        ldapManager.insert(group("g"));

        assertEquals(List.of("add cn=r,ou=New", "add cn=g,ou=New"), ldapManager.requests);
    }

    /** groupOfNames requires a member, which a new role or group does not have. */
    @Test
    public void test_insert_roleAndGroup_requiringMember() {
        final RecordingLdapManager ldapManager = recordingLdapManager("ou=New");

        ldapManager.refusals.add(new SchemaViolationException("requires attribute 'member'"));
        ldapManager.insert(role("r"));
        ldapManager.refusals.add(new SchemaViolationException("requires attribute 'member'"));
        ldapManager.insert(group("g"));

        assertEquals(List.of("add cn=r,ou=New", "add cn=r,ou=New member=[]", "add cn=g,ou=New", "add cn=g,ou=New member=[]"),
                ldapManager.requests);
    }

    /** With a member there, what the schema still objects to is the answer that matters. */
    @Test
    public void test_insert_group_stillAgainstTheSchema() {
        final RecordingLdapManager ldapManager = recordingLdapManager("ou=New");
        ldapManager.refusals.add(new SchemaViolationException("requires attribute 'member'"));
        final SchemaViolationException second = new SchemaViolationException("attribute 'gidNumber' not allowed");
        ldapManager.refusals.add(second);

        final LdapOperationException e = assertThrows(LdapOperationException.class, () -> ldapManager.insert(group("g")));

        assertSame(second, e.getCause());
        assertEquals(2, ldapManager.requests.size());
    }

    /** A directory that will not take an empty member keeps its first answer, as Active Directory does. */
    @Test
    public void test_insert_group_emptyMemberRefused() {
        final RecordingLdapManager ldapManager = recordingLdapManager("ou=New");
        final SchemaViolationException first = new SchemaViolationException("requires attribute 'member'");
        ldapManager.refusals.add(first);
        ldapManager.refusals.add(new InvalidAttributeValueException("member has empty attribute"));

        final LdapOperationException e = assertThrows(LdapOperationException.class, () -> ldapManager.insert(group("g")));

        assertSame(first, e.getCause());
        assertEquals(2, ldapManager.requests.size());
    }

    @Test
    public void test_insert_role_refusedForAnotherReason() {
        final RecordingLdapManager ldapManager = recordingLdapManager("ou=New");
        ldapManager.refusals.add(new NameAlreadyBoundException("exists"));

        assertThrows(LdapOperationException.class, () -> ldapManager.insert(role("r")));

        assertEquals(List.of("add cn=r,ou=New"), ldapManager.requests);
    }

    @Test
    public void test_delete_user_removesMemberships() {
        final RecordingLdapManager ldapManager = recordingLdapManager("ou=Old");

        ldapManager.delete(member("u"));

        final String userDN = ComponentUtil.getFessConfig().getLdapAdminUserSecurityPrincipal("u");
        assertEquals(
                List.of("modify cn=g,ou=Old -member=[" + userDN + "]", "modify cn=r,ou=Old -member=[" + userDN + "]", "delete " + userDN),
                ldapManager.requests);
    }

    /** The last member of a groupOfNames entry can only leave when another takes its place. */
    @Test
    public void test_delete_user_lastMember() {
        final RecordingLdapManager ldapManager = recordingLdapManager("ou=Old");
        ldapManager.refusals.add(new SchemaViolationException("requires attribute 'member'"));

        ldapManager.delete(member("u"));

        final String userDN = ComponentUtil.getFessConfig().getLdapAdminUserSecurityPrincipal("u");
        assertEquals(List.of("modify cn=g,ou=Old -member=[" + userDN + "]", "modify cn=g,ou=Old -member=[" + userDN + "] +member=[]",
                "modify cn=r,ou=Old -member=[" + userDN + "]", "delete " + userDN), ldapManager.requests);
    }

    /** JNDI only sends strings and byte arrays, so the numbers of a user or group go as text. */
    @Test
    public void test_numericAttributes_areSentAsText() throws Exception {
        final RecordingLdapManager ldapManager = recordingLdapManager("ou=New");
        final Group group = group("g");
        group.setGidNumber(1000L);
        final BasicAttributes groupEntry = new BasicAttributes();
        final User user = member("u");
        user.setUidNumber(1001L);
        user.setGidNumber(1002L);
        final BasicAttributes userEntry = new BasicAttributes();

        ldapManager.addGroupAttributes(groupEntry, group);
        ldapManager.addUserAttributes(userEntry, user);

        assertEquals("1000", groupEntry.get("gidNumber").get());
        assertEquals("1001", userEntry.get("uidNumber").get());
        assertEquals("1002", userEntry.get("gidNumber").get());
    }

    @Test
    public void test_changePassword_lineBreakInTheName_isReplacedInTheWarningAndTheMessage() {
        recordingLdapManager("ou=Old"); // for the configuration that lets Fess change the directory
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected void search(final String baseDn, final String filter, final String[] returningAttrs,
                    final Supplier<Hashtable<String, String>> envSupplier, final SearchConsumer consumer) {
                try {
                    consumer.accept(new ArrayList<>());
                } catch (final NamingException e) {
                    throw new LdapOperationException(e.getMessage(), e);
                }
            }
        };
        ldapManager.init();
        final LogCapturingAppender appender = LogCapturingAppender.attach(LdapManager.class);
        try {
            ldapManager.changePassword("al\nice", "new-password");
            fail();
        } catch (final LdapOperationException e) {
            assertEquals("User is not found: al?ice", e.getMessage());
            assertEquals(List.of("Failed to change password for user: al?ice"),
                    appender.eventsOnThisThreadAt(Level.WARN).stream().map(ev -> ev.getMessage().getFormattedMessage()).toList());
        } finally {
            appender.detach();
        }
    }
}
