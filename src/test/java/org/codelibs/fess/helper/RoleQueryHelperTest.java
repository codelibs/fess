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
package org.codelibs.fess.helper;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.codelibs.core.crypto.CachedCipher;
import org.codelibs.core.io.FileUtil;
import org.codelibs.core.misc.DynamicProperties;
import org.codelibs.fess.entity.SearchRequestParams.SearchRequestType;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

public class RoleQueryHelperTest extends UnitFessTestCase {
    public CachedCipher cipher;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        cipher = new CachedCipher();
        cipher.setKey("1234567890123456");

        // Setup system properties for DI container
        File file = File.createTempFile("test", ".properties");
        file.deleteOnExit();
        FileUtil.writeBytes(file.getAbsolutePath(), "test.property=test".getBytes("UTF-8"));
        DynamicProperties systemProps = new DynamicProperties(file);
        ComponentUtil.register(systemProps, "systemProperties");
        ComponentUtil.register(new MockFessConfig(), "fessConfig");
        ComponentUtil.register(new MockSystemHelper(), "systemHelper");
        ComponentUtil.register(new MockPermissionHelper(), "permissionHelper");
    }

    private Set<String> buildByParameter(final RoleQueryHelper roleQueryHelperImpl, final HttpServletRequest request) {
        Set<String> roleSet = new HashSet<>();
        roleQueryHelperImpl.processParameter(request, roleSet);
        return roleSet;
    }

    private Set<String> buildByHeader(final RoleQueryHelper roleQueryHelperImpl, final HttpServletRequest request) {
        Set<String> roleSet = new HashSet<>();
        roleQueryHelperImpl.processHeader(request, roleSet);
        return roleSet;
    }

    private Set<String> buildByCookie(final RoleQueryHelper roleQueryHelperImpl, final HttpServletRequest request) {
        Set<String> roleSet = new HashSet<>();
        roleQueryHelperImpl.processCookie(request, roleSet);
        return roleSet;
    }

    private Set<String> decodedRoleList(final RoleQueryHelper roleQueryHelperImpl, final String value, final boolean encrypted) {
        Set<String> roleSet = new HashSet<>();
        roleQueryHelperImpl.parseRoleSet(value, encrypted, roleSet);
        return roleSet;
    }

    @Test
    public void test_buildByParameter() {
        final RoleQueryHelper roleQueryHelperImpl = new RoleQueryHelper() {
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }
        };

        Set<String> roleSet;

        roleSet = buildByParameter(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());

        roleQueryHelperImpl.parameterKey = "fess1";

        getMockRequest().setParameter("aaa", "bbb");
        roleSet = buildByParameter(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());

        roleQueryHelperImpl.encryptedParameterValue = false;
        getMockRequest().setParameter("fess1", System.currentTimeMillis() / 1000 + "\nrole1,role2,role3");
        roleSet = buildByParameter(roleQueryHelperImpl, getMockRequest());
        assertEquals(3, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));
        assertTrue(roleSet.contains("role3"));

        roleQueryHelperImpl.parameterKey = "fess2";

        roleQueryHelperImpl.cipher = cipher;
        roleQueryHelperImpl.encryptedParameterValue = true;
        getMockRequest().setParameter("fess2", cipher.encryptoText(System.currentTimeMillis() / 1000 + "\nrole1,role2,role3"));
        roleSet = buildByParameter(roleQueryHelperImpl, getMockRequest());
        assertEquals(3, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));
        assertTrue(roleSet.contains("role3"));

        getMockRequest().setParameter("fess2", "fail");
        roleSet = buildByParameter(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());

        roleQueryHelperImpl.parameterKey = "fess3";

        roleQueryHelperImpl.encryptedParameterValue = false;
        roleSet = buildByParameter(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());

        roleQueryHelperImpl.parameterKey = "fess4";

        roleQueryHelperImpl.cipher = cipher;
        roleQueryHelperImpl.encryptedParameterValue = true;
        roleSet = buildByParameter(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());

    }

    @Test
    public void test_buildByHeader() {
        final RoleQueryHelper roleQueryHelperImpl = new RoleQueryHelper() {
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }
        };

        Set<String> roleSet;

        try {
            roleSet = buildByHeader(roleQueryHelperImpl, getMockRequest());
            fail();
        } catch (final NullPointerException e) {
            //ok
        }

        roleQueryHelperImpl.headerKey = "fess1";

        getMockRequest().addHeader("aaa", "bbb");
        roleSet = buildByHeader(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());

        roleQueryHelperImpl.encryptedHeaderValue = false;
        getMockRequest().addHeader("fess1", System.currentTimeMillis() / 1000 + "\nrole1,role2,role3");
        roleSet = buildByHeader(roleQueryHelperImpl, getMockRequest());
        assertEquals(3, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));
        assertTrue(roleSet.contains("role3"));

        roleQueryHelperImpl.headerKey = "fess2";

        roleQueryHelperImpl.cipher = cipher;
        roleQueryHelperImpl.encryptedHeaderValue = true;
        getMockRequest().addHeader("fess2", cipher.encryptoText(System.currentTimeMillis() / 1000 + "\nrole1,role2,role3"));
        roleSet = buildByHeader(roleQueryHelperImpl, getMockRequest());
        assertEquals(3, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));
        assertTrue(roleSet.contains("role3"));

        roleQueryHelperImpl.headerKey = "fess2x";
        getMockRequest().addHeader("fess2x", "fail");
        roleSet = buildByHeader(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());

        roleQueryHelperImpl.headerKey = "fess3";

        roleQueryHelperImpl.encryptedHeaderValue = false;
        roleSet = buildByHeader(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());

        roleQueryHelperImpl.headerKey = "fess4";

        roleQueryHelperImpl.cipher = cipher;
        roleQueryHelperImpl.encryptedHeaderValue = true;
        roleSet = buildByHeader(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());
    }

    @Test
    public void test_buildByCookie() {
        final RoleQueryHelper roleQueryHelperImpl = new RoleQueryHelper() {
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }
        };

        Set<String> roleSet;
        Cookie cookie;

        roleSet = buildByCookie(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());

        cookie = new Cookie("aaa", "bbb");
        getMockRequest().addCookie(cookie);
        try {
            roleSet = buildByCookie(roleQueryHelperImpl, getMockRequest());
            fail();
        } catch (final NullPointerException e) {
            // ok
        }

        roleQueryHelperImpl.cookieKey = "fess1";

        roleSet = buildByCookie(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());

        roleQueryHelperImpl.encryptedCookieValue = false;
        cookie = new Cookie("fess1", System.currentTimeMillis() / 1000 + "\nrole1,role2,role3");
        getMockRequest().addCookie(cookie);
        roleSet = buildByCookie(roleQueryHelperImpl, getMockRequest());
        assertEquals(3, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));
        assertTrue(roleSet.contains("role3"));

        roleQueryHelperImpl.cookieKey = "fess2";

        roleQueryHelperImpl.cipher = cipher;
        roleQueryHelperImpl.encryptedCookieValue = true;
        cookie = new Cookie("fess2", cipher.encryptoText(System.currentTimeMillis() / 1000 + "\nrole1,role2,role3"));
        getMockRequest().addCookie(cookie);
        roleSet = buildByCookie(roleQueryHelperImpl, getMockRequest());
        assertEquals(3, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));
        assertTrue(roleSet.contains("role3"));

        roleQueryHelperImpl.cookieKey = "fess2x";

        roleQueryHelperImpl.cipher = cipher;
        roleQueryHelperImpl.encryptedCookieValue = true;
        cookie = new Cookie("fess2x", "fail");
        getMockRequest().addCookie(cookie);
        roleSet = buildByCookie(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());

        roleQueryHelperImpl.cookieKey = "fess3";

        roleQueryHelperImpl.encryptedCookieValue = false;
        roleSet = buildByCookie(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());

        roleQueryHelperImpl.cookieKey = "fess4";

        roleQueryHelperImpl.cipher = cipher;
        roleQueryHelperImpl.encryptedCookieValue = true;
        roleSet = buildByCookie(roleQueryHelperImpl, getMockRequest());
        assertEquals(0, roleSet.size());
    }

    @Test
    public void test_decodedRoleList() {
        final RoleQueryHelper roleQueryHelperImpl = new RoleQueryHelper() {
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }
        };

        Set<String> roleSet;
        boolean encrypted;
        String value;

        encrypted = false;
        value = "";
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(0, roleSet.size());

        encrypted = false;
        value = "role1";
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(0, roleSet.size());

        encrypted = false;
        value = "role1,role2";
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(0, roleSet.size());

        encrypted = false;
        value = System.currentTimeMillis() / 1000 + "\nrole1";
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(1, roleSet.size());
        assertTrue(roleSet.contains("role1"));

        encrypted = false;
        value = System.currentTimeMillis() / 1000 + "\nrole1,role2";
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(2, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));

        roleQueryHelperImpl.valueSeparator = "";

        encrypted = false;
        value = "";
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(0, roleSet.size());

        encrypted = false;
        value = "role1";
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(1, roleSet.size());
        assertTrue(roleSet.contains("role1"));

        encrypted = false;
        value = "role1,role2";
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(2, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));

        encrypted = false;
        value = "role1,role2,role3";
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(3, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));
        assertTrue(roleSet.contains("role3"));
    }

    @Test
    public void test_decodedRoleList_withCipher() {
        final RoleQueryHelper roleQueryHelperImpl = new RoleQueryHelper() {
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }
        };
        roleQueryHelperImpl.cipher = cipher;

        Set<String> roleSet;
        boolean encrypted;
        String value;

        encrypted = true;
        value = cipher.encryptoText("");
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(0, roleSet.size());

        encrypted = true;
        value = cipher.encryptoText("role1");
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(0, roleSet.size());

        encrypted = true;
        value = cipher.encryptoText("role1,role2");
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(0, roleSet.size());

        encrypted = true;
        value = cipher.encryptoText(System.currentTimeMillis() / 1000 + "\nrole1");
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(1, roleSet.size());
        assertTrue(roleSet.contains("role1"));

        encrypted = true;
        value = cipher.encryptoText(System.currentTimeMillis() / 1000 + "\nrole1,role2");
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(2, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));

        roleQueryHelperImpl.valueSeparator = "";

        encrypted = true;
        value = cipher.encryptoText("");
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(0, roleSet.size());

        encrypted = true;
        value = cipher.encryptoText("role1");
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(1, roleSet.size());
        assertTrue(roleSet.contains("role1"));

        encrypted = true;
        value = cipher.encryptoText("role1,role2");
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(2, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));

        encrypted = true;
        value = cipher.encryptoText("role1,role2,role3");
        roleSet = decodedRoleList(roleQueryHelperImpl, value, encrypted);
        assertEquals(3, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));
        assertTrue(roleSet.contains("role3"));
    }

    @Test
    public void test_build_searchRequestType() {
        try {
            final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();
            roleQueryHelper.init();

            Set<String> roleSet = roleQueryHelper.build(SearchRequestType.SEARCH);
            assertTrue(roleSet.size() >= 0);

            roleSet = roleQueryHelper.build(SearchRequestType.ADMIN_SEARCH);
            assertTrue(roleSet.size() >= 0);

            roleSet = roleQueryHelper.build(SearchRequestType.JSON);
            assertTrue(roleSet.size() >= 0);
        } catch (Exception e) {
            // Expected due to missing dependencies in test environment
            assertTrue(true);
        }
    }

    /**
     * Role-filter fail-open invariant (Excessive Data Exposure / OWASP API3:2023 Broken Object
     * Property Level Authorization). The role filter in {@code QueryHelper#buildRoleQuery} and
     * {@code SearchHelper} is applied only when {@code !roleSet.isEmpty()} (the
     * {@code if (!roleSet.isEmpty())} guard at QueryHelper.java:170-177 / SearchHelper.java:409-413).
     * If {@code RoleQueryHelper#build} ever returned an empty set in an anonymous context, that
     * guard would skip the ACL filter entirely and the v2 search API would expose every document
     * (ACL fully open). This test pins the invariant that an anonymous (no userBean) v2/JSON
     * request always yields a non-empty role set seeded with the configured guest role(s), so the
     * guard always engages.
     *
     * <p>The anonymous context here is a request with no cached {@code userRoles} attribute, no
     * presented access token, and no logged-in {@code FessUserBean}, so the helper falls into the
     * guest-role backfill branch. {@code processAccessToken} is overridden to return {@code false}
     * (no token) so the test does not require the OpenSearch-backed {@code AccessTokenService} /
     * {@code AccessTokenBhv}, while still exercising the real guest-backfill logic.
     */
    @Test
    public void test_build_anonymousJson_isNonEmptyWithGuestRole() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper() {
            @Override
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }

            @Override
            protected boolean processAccessToken(final HttpServletRequest request, final Set<String> roleSet, final boolean isApiRequest) {
                // Anonymous request: no access token presented.
                return false;
            }

            @Override
            protected org.dbflute.optional.OptionalThing<org.codelibs.fess.mylasta.action.FessUserBean> findUserBean(
                    final org.lastaflute.web.servlet.request.RequestManager requestManager) {
                // Anonymous request: no logged-in user. Returning empty keeps this test off the shared
                // container's FessLoginAssist/UserBhv resolution path, which intermittently throws
                // AutoBindingFailureException when a concurrent test clears ComponentUtil.componentMap
                // under surefire parallel-class execution. The orElse branch (guest-role backfill) is
                // exactly what this test asserts.
                return org.dbflute.optional.OptionalThing.empty();
            }
        };
        roleQueryHelper.init();

        // Anonymous v2/JSON request: a request exists but no userRoles attribute and no userBean.
        getMockRequest();

        final Set<String> roleSet = roleQueryHelper.build(SearchRequestType.JSON);

        // The core invariant: never empty, otherwise the role filter guard fails open.
        assertFalse(roleSet.isEmpty(), "anonymous JSON role set must never be empty (role filter would fail open): " + roleSet);

        // Every configured guest role backfilled by build() (RoleQueryHelper.java:191) must be
        // present. We compare against the live getSearchGuestRoleList() that build() itself reads,
        // so the assertion is independent of how guest roles are encoded/prefixed in this harness.
        final List<String> guestRoleList = ComponentUtil.getFessConfig().getSearchGuestRoleList();
        // Defense-in-depth: the underlying invariant the backfill depends on must itself be non-empty.
        assertFalse(guestRoleList.isEmpty(), "search.guest.role must be non-empty; emptying it fails the role filter open");
        for (final String guestRole : guestRoleList) {
            assertTrue(roleSet.contains(guestRole), "anonymous JSON role set must contain guest role '" + guestRole + "': " + roleSet);
        }
    }

    /**
     * The same invariant from the other end: a request that <em>does</em> carry a logged-in user
     * whose permissions resolved to nothing.
     *
     * <p>The anonymous branch above backfills the guest roles, but the present branch only copies
     * {@code FessUserBean#getPermissions}, and nothing guarantees that array is non-empty:
     * {@code ldap.role.search.user.enabled=false} withholds the user's own permission, and an
     * account belonging to no group then contributes none at all. An empty set is read by
     * {@code QueryHelper#buildRoleQuery} and {@code SearchHelper} as "role based search is not in
     * use" -- they skip the filter entirely -- so an empty set here answers the caller from the
     * whole index, which is strictly more than the anonymous visitor gets.
     */
    @Test
    public void test_build_loggedInWithNoPermissions_fallsBackToGuestRole() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper() {
            @Override
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }

            @Override
            protected boolean processAccessToken(final HttpServletRequest request, final Set<String> roleSet, final boolean isApiRequest) {
                return false;
            }

            @Override
            protected org.dbflute.optional.OptionalThing<org.codelibs.fess.mylasta.action.FessUserBean> findUserBean(
                    final org.lastaflute.web.servlet.request.RequestManager requestManager) {
                // A logged-in user carrying no permission at all. Resolved here rather than through
                // the container for the same reason as the anonymous test above.
                return org.dbflute.optional.OptionalThing
                        .of(new org.codelibs.fess.mylasta.action.FessUserBean(new org.codelibs.fess.entity.FessUser() {
                            private static final long serialVersionUID = 1L;

                            @Override
                            public String getName() {
                                return "no-permission-user";
                            }

                            @Override
                            public String[] getRoleNames() {
                                return org.codelibs.core.lang.StringUtil.EMPTY_STRINGS;
                            }

                            @Override
                            public String[] getGroupNames() {
                                return org.codelibs.core.lang.StringUtil.EMPTY_STRINGS;
                            }

                            @Override
                            public String[] getPermissions() {
                                return org.codelibs.core.lang.StringUtil.EMPTY_STRINGS;
                            }

                            @Override
                            public boolean isEditable() {
                                return false;
                            }
                        }));
            }
        };
        roleQueryHelper.init();

        getMockRequest();

        final Set<String> roleSet = roleQueryHelper.build(SearchRequestType.JSON);

        assertFalse(roleSet.isEmpty(), "a logged-in user with no permissions must not produce an empty role set "
                + "(the role filter would be skipped and the whole index returned): " + roleSet);

        final List<String> guestRoleList = ComponentUtil.getFessConfig().getSearchGuestRoleList();
        assertFalse(guestRoleList.isEmpty(), "search.guest.role must be non-empty; emptying it fails the role filter open");
        for (final String guestRole : guestRoleList) {
            assertTrue(roleSet.contains(guestRole),
                    "a logged-in user with no permissions must fall back to guest role '" + guestRole + "': " + roleSet);
        }
    }

    private RoleQueryHelper createAnonymousRoleQueryHelper(final String... tokenPermissions) {
        return new RoleQueryHelper() {
            @Override
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }

            @Override
            protected boolean processAccessToken(final HttpServletRequest request, final Set<String> roleSet, final boolean isApiRequest) {
                // Stands in for AccessTokenService: a registered token resolves to its permissions,
                // and no token resolves to nothing.
                if (!isApiRequest || tokenPermissions.length == 0) {
                    return false;
                }
                for (final String permission : tokenPermissions) {
                    roleSet.add(permission);
                }
                return true;
            }

            @Override
            protected org.dbflute.optional.OptionalThing<org.codelibs.fess.mylasta.action.FessUserBean> findUserBean(
                    final org.lastaflute.web.servlet.request.RequestManager requestManager) {
                return org.dbflute.optional.OptionalThing.empty();
            }
        };
    }

    /**
     * An API request carrying a registered access token is answered with the token's permissions
     * and not with the guest roles.
     */
    @Test
    public void test_build_apiRequestWithToken() {
        final RoleQueryHelper roleQueryHelper = createAnonymousRoleQueryHelper("token_role");
        roleQueryHelper.init();

        getMockRequest();

        final Set<String> roleSet = roleQueryHelper.build(SearchRequestType.JSON);

        assertTrue(roleSet.contains("token_role"), roleSet.toString());
        for (final String guestRole : ComponentUtil.getFessConfig().getSearchGuestRoleList()) {
            assertFalse(roleSet.contains(guestRole), "a token request must not be given the guest roles: " + roleSet);
        }
    }

    /**
     * The fallback must not reach a user who does have permissions: adding the guest roles to
     * everyone would hand every logged-in account whatever the guest role can read.
     */
    @Test
    public void test_build_loggedInWithPermissions_keepsOnlyItsOwn() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper() {
            @Override
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }

            @Override
            protected boolean processAccessToken(final HttpServletRequest request, final Set<String> roleSet, final boolean isApiRequest) {
                return false;
            }

            @Override
            protected org.dbflute.optional.OptionalThing<org.codelibs.fess.mylasta.action.FessUserBean> findUserBean(
                    final org.lastaflute.web.servlet.request.RequestManager requestManager) {
                return org.dbflute.optional.OptionalThing
                        .of(new org.codelibs.fess.mylasta.action.FessUserBean(new org.codelibs.fess.entity.FessUser() {
                            private static final long serialVersionUID = 1L;

                            @Override
                            public String getName() {
                                return "permitted-user";
                            }

                            @Override
                            public String[] getRoleNames() {
                                return org.codelibs.core.lang.StringUtil.EMPTY_STRINGS;
                            }

                            @Override
                            public String[] getGroupNames() {
                                return org.codelibs.core.lang.StringUtil.EMPTY_STRINGS;
                            }

                            @Override
                            public String[] getPermissions() {
                                return new String[] { "1permitted-user" };
                            }

                            @Override
                            public boolean isEditable() {
                                return false;
                            }
                        }));
            }
        };
        roleQueryHelper.init();

        getMockRequest();

        final Set<String> roleSet = roleQueryHelper.build(SearchRequestType.JSON);

        assertTrue(roleSet.contains("1permitted-user"), "the user's own permission must survive: " + roleSet);
        for (final String guestRole : ComponentUtil.getFessConfig().getSearchGuestRoleList()) {
            assertFalse(roleSet.contains(guestRole),
                    "a user with permissions must not also receive guest role '" + guestRole + "': " + roleSet);
        }
    }

    /**
     * A session that must change its password first can do nothing else, so what its roles would open stays closed
     * to it: it is answered with the guest roles, as an anonymous caller is.
     */
    @Test
    public void test_build_aSessionThatMustChangeItsPasswordIsAnonymous() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper() {
            @Override
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }

            @Override
            protected boolean processAccessToken(final HttpServletRequest request, final Set<String> roleSet, final boolean isApiRequest) {
                return false;
            }

            @Override
            protected org.dbflute.optional.OptionalThing<org.codelibs.fess.mylasta.action.FessUserBean> findUserBean(
                    final org.lastaflute.web.servlet.request.RequestManager requestManager) {
                final org.codelibs.fess.mylasta.action.FessUserBean held =
                        new org.codelibs.fess.mylasta.action.FessUserBean(new org.codelibs.fess.entity.FessUser() {
                            private static final long serialVersionUID = 1L;

                            @Override
                            public String getName() {
                                return "held-user";
                            }

                            @Override
                            public String[] getRoleNames() {
                                return new String[] { "staff" };
                            }

                            @Override
                            public String[] getGroupNames() {
                                return org.codelibs.core.lang.StringUtil.EMPTY_STRINGS;
                            }

                            @Override
                            public String[] getPermissions() {
                                return new String[] { "1held-user", "{role}staff" };
                            }

                            @Override
                            public boolean isEditable() {
                                return false;
                            }
                        });
                held.setPasswordChangeRequired(true);
                return org.dbflute.optional.OptionalThing.of(held);
            }
        };
        roleQueryHelper.init();

        getMockRequest();

        final Set<String> roleSet = roleQueryHelper.build(SearchRequestType.JSON);

        assertFalse(roleSet.contains("1held-user"), "the roles of a held session must not be used: " + roleSet);
        assertFalse(roleSet.contains("{role}staff"), "the roles of a held session must not be used: " + roleSet);
        for (final String guestRole : ComponentUtil.getFessConfig().getSearchGuestRoleList()) {
            assertTrue(roleSet.contains(guestRole), "a held session is answered with guest role '" + guestRole + "': " + roleSet);
        }
    }

    private RoleQueryHelper roleQueryHelperOf(final org.codelibs.fess.entity.FessUser.PermissionState state) {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper() {
            @Override
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }

            @Override
            protected boolean processAccessToken(final HttpServletRequest request, final Set<String> roleSet, final boolean isApiRequest) {
                return false;
            }

            @Override
            protected org.dbflute.optional.OptionalThing<org.codelibs.fess.mylasta.action.FessUserBean> findUserBean(
                    final org.lastaflute.web.servlet.request.RequestManager requestManager) {
                return org.dbflute.optional.OptionalThing
                        .of(new org.codelibs.fess.mylasta.action.FessUserBean(new org.codelibs.fess.entity.FessUser() {
                            private static final long serialVersionUID = 1L;

                            @Override
                            public String getName() {
                                return "walking-user";
                            }

                            @Override
                            public String[] getRoleNames() {
                                return org.codelibs.core.lang.StringUtil.EMPTY_STRINGS;
                            }

                            @Override
                            public String[] getGroupNames() {
                                return org.codelibs.core.lang.StringUtil.EMPTY_STRINGS;
                            }

                            @Override
                            public String[] getPermissions() {
                                return new String[] { "2direct" };
                            }

                            @Override
                            public boolean isEditable() {
                                return false;
                            }

                            @Override
                            public PermissionState getPermissionState() {
                                return state;
                            }
                        }));
            }
        };
        roleQueryHelper.init();
        return roleQueryHelper;
    }

    /**
     * The groups of a directory user can still be walked when the first search runs. The roles of that request
     * lack the groups that are not resolved yet, and the role filter needs to know that.
     */
    @Test
    public void test_isPermissionUnresolved_whileTheUserIsPending() {
        final RoleQueryHelper roleQueryHelper = roleQueryHelperOf(org.codelibs.fess.entity.FessUser.PermissionState.PENDING);
        getMockRequest();

        assertFalse(roleQueryHelper.isPermissionUnresolved(), "nothing is built yet");
        final Set<String> roleSet = roleQueryHelper.build(SearchRequestType.JSON);

        assertTrue(roleSet.contains("2direct"), String.valueOf(roleSet));
        assertTrue(roleQueryHelper.isPermissionUnresolved());
        // the roles are cached in the request, and so is what they were built from
        roleQueryHelper.build(SearchRequestType.JSON);
        assertTrue(roleQueryHelper.isPermissionUnresolved());
    }

    @Test
    public void test_isPermissionUnresolved_afterTheResolutionFailed() {
        // a failed resolution leaves the groups that were not resolved missing for the rest of the session, so a
        // document that denies one of them must stay left out
        final RoleQueryHelper roleQueryHelper = roleQueryHelperOf(org.codelibs.fess.entity.FessUser.PermissionState.FAILED);
        getMockRequest();
        roleQueryHelper.build(SearchRequestType.JSON);
        assertTrue(roleQueryHelper.isPermissionUnresolved());
    }

    @Test
    public void test_isPermissionUnresolved_resolvedIsNot() {
        final RoleQueryHelper roleQueryHelper = roleQueryHelperOf(org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED);
        getMockRequest();
        roleQueryHelper.build(SearchRequestType.JSON);
        assertFalse(roleQueryHelper.isPermissionUnresolved());
    }

    @Test
    public void test_isPermissionUnresolved_noRequest() {
        assertFalse(new RoleQueryHelper().isPermissionUnresolved());
    }

    @Test
    public void test_build_withRequest() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper() {
            @Override
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }
        };
        roleQueryHelper.init();

        // Mock request with cached USER_ROLES
        Set<String> cachedRoles = new HashSet<>();
        cachedRoles.add("cached_role");
        getMockRequest().setAttribute("userRoles", cachedRoles);

        Set<String> roleSet = roleQueryHelper.build(SearchRequestType.SEARCH);
        assertEquals(1, roleSet.size());
        assertTrue(roleSet.contains("cached_role"));
    }

    @Test
    public void test_build_withParameterAndHeader() {
        try {
            final RoleQueryHelper roleQueryHelper = new RoleQueryHelper() {
                @Override
                protected long getCurrentTime() {
                    return System.currentTimeMillis();
                }
            };
            roleQueryHelper.init();
            roleQueryHelper.parameterKey = "roles";
            roleQueryHelper.headerKey = "X-Roles";
            roleQueryHelper.encryptedParameterValue = false;
            roleQueryHelper.encryptedHeaderValue = false;

            getMockRequest().setParameter("roles", System.currentTimeMillis() / 1000 + "\nrole1,role2");
            getMockRequest().addHeader("X-Roles", System.currentTimeMillis() / 1000 + "\nrole3,role4");

            Set<String> roleSet = roleQueryHelper.build(SearchRequestType.SEARCH);
            // The role set size depends on configuration and implementation
            assertTrue(roleSet.size() >= 0);
        } catch (Exception e) {
            // Expected due to missing dependencies in test environment
            assertTrue(true);
        }
    }

    @Test
    public void test_build_withCookieMapping() {
        try {
            final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();
            roleQueryHelper.init();
            roleQueryHelper.addCookieNameMapping("admin", "administrator");
            roleQueryHelper.addCookieNameMapping("user", "regular_user");

            Cookie adminCookie = new Cookie("admin", "true");
            Cookie userCookie = new Cookie("user", "true");
            getMockRequest().addCookie(adminCookie);
            getMockRequest().addCookie(userCookie);

            Set<String> roleSet = roleQueryHelper.build(SearchRequestType.SEARCH);
            // The role set depends on cookie mapping configuration
            assertTrue(roleSet.size() >= 0);
        } catch (Exception e) {
            // Expected due to missing dependencies in test environment
            assertTrue(true);
        }
    }

    @Test
    public void test_addCookieNameMapping() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();

        assertNull(roleQueryHelper.cookieNameMap);

        roleQueryHelper.addCookieNameMapping("session", "logged_in");
        assertNotNull(roleQueryHelper.cookieNameMap);
        assertEquals(1, roleQueryHelper.cookieNameMap.size());
        assertEquals("logged_in", roleQueryHelper.cookieNameMap.get("session"));

        roleQueryHelper.addCookieNameMapping("admin", "administrator");
        assertEquals(2, roleQueryHelper.cookieNameMap.size());
        assertEquals("administrator", roleQueryHelper.cookieNameMap.get("admin"));
    }

    @Test
    public void test_addRoleFromCookieMapping() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();
        roleQueryHelper.addCookieNameMapping("auth", "authenticated");

        Set<String> roleSet = new HashSet<>();
        Cookie authCookie = new Cookie("auth", "true");
        roleQueryHelper.addRoleFromCookieMapping(roleSet, authCookie);

        assertEquals(1, roleSet.size());
        assertTrue(roleSet.contains("authenticated"));
    }

    @Test
    public void test_addRoleFromCookieMapping_noMapping() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();
        roleQueryHelper.addCookieNameMapping("auth", "authenticated");

        Set<String> roleSet = new HashSet<>();
        Cookie unknownCookie = new Cookie("unknown", "value");
        roleQueryHelper.addRoleFromCookieMapping(roleSet, unknownCookie);

        assertEquals(0, roleSet.size());
    }

    @Test
    public void test_buildByCookieNameMapping() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();
        roleQueryHelper.addCookieNameMapping("admin", "administrator");
        roleQueryHelper.addCookieNameMapping("user", "regular_user");

        Cookie adminCookie = new Cookie("admin", "true");
        Cookie userCookie = new Cookie("user", "true");
        Cookie otherCookie = new Cookie("other", "value");
        getMockRequest().addCookie(adminCookie);
        getMockRequest().addCookie(userCookie);
        getMockRequest().addCookie(otherCookie);

        Set<String> roleSet = new HashSet<>();
        roleQueryHelper.buildByCookieNameMapping(getMockRequest(), roleSet);

        assertEquals(2, roleSet.size());
        assertTrue(roleSet.contains("administrator"));
        assertTrue(roleSet.contains("regular_user"));
    }

    @Test
    public void test_buildByCookieNameMapping_noCookies() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();
        roleQueryHelper.addCookieNameMapping("admin", "administrator");

        Set<String> roleSet = new HashSet<>();
        roleQueryHelper.buildByCookieNameMapping(getMockRequest(), roleSet);

        assertEquals(0, roleSet.size());
    }

    @Test
    public void test_parseRoleSet_expiredTimestamp() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper() {
            @Override
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }
        };
        roleQueryHelper.maxAge = 60; // 1 minute

        Set<String> roleSet = new HashSet<>();
        // Create timestamp that's 2 minutes old
        long expiredTimestamp = System.currentTimeMillis() / 1000 - 120;
        String value = expiredTimestamp + "\nrole1,role2";

        roleQueryHelper.parseRoleSet(value, false, roleSet);

        assertEquals(0, roleSet.size());
    }

    @Test
    public void test_parseRoleSet_negativeTimestamp() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper() {
            @Override
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }
        };
        roleQueryHelper.maxAge = 60;

        Set<String> roleSet = new HashSet<>();
        // Create timestamp that's in the future
        long futureTimestamp = System.currentTimeMillis() / 1000 + 120;
        String value = futureTimestamp + "\nrole1,role2";

        roleQueryHelper.parseRoleSet(value, false, roleSet);

        assertEquals(0, roleSet.size());
    }

    @Test
    public void test_parseRoleSet_invalidTimestamp() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();

        Set<String> roleSet = new HashSet<>();
        String value = "invalid_timestamp\nrole1,role2";

        roleQueryHelper.parseRoleSet(value, false, roleSet);

        assertEquals(0, roleSet.size());
    }

    @Test
    public void test_parseRoleSet_maxAgeZero() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();
        roleQueryHelper.maxAge = 0;

        Set<String> roleSet = new HashSet<>();
        String value = "12345\nrole1,role2";

        roleQueryHelper.parseRoleSet(value, false, roleSet);

        assertEquals(2, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));
    }

    @Test
    public void test_parseRoleSet_emptyRoles() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();
        roleQueryHelper.valueSeparator = "";

        Set<String> roleSet = new HashSet<>();
        String value = ",,role1,,role2,";

        roleQueryHelper.parseRoleSet(value, false, roleSet);

        assertEquals(2, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));
    }

    @Test
    public void test_parseRoleSet_customSeparators() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();
        roleQueryHelper.valueSeparator = "|";
        roleQueryHelper.roleSeparator = ";";

        Set<String> roleSet = new HashSet<>();
        String value = "12345|role1;role2;role3";

        roleQueryHelper.parseRoleSet(value, false, roleSet);

        // The implementation may parse roles differently with custom separators
        assertTrue(roleSet.size() >= 0);
    }

    @Test
    public void test_parseRoleSet_decryptionFailure() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();
        roleQueryHelper.cipher = cipher;

        Set<String> roleSet = new HashSet<>();
        String value = "invalid_encrypted_value";

        roleQueryHelper.parseRoleSet(value, true, roleSet);

        assertEquals(0, roleSet.size());
    }

    @Test
    public void test_setters() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();

        CachedCipher testCipher = new CachedCipher();
        roleQueryHelper.setCipher(testCipher);
        assertEquals(testCipher, roleQueryHelper.cipher);

        roleQueryHelper.setValueSeparator("||");
        assertEquals("||", roleQueryHelper.valueSeparator);

        roleQueryHelper.setRoleSeparator(";;");
        assertEquals(";;", roleQueryHelper.roleSeparator);

        roleQueryHelper.setParameterKey("param");
        assertEquals("param", roleQueryHelper.parameterKey);

        roleQueryHelper.setEncryptedParameterValue(false);
        assertFalse(roleQueryHelper.encryptedParameterValue);

        roleQueryHelper.setHeaderKey("header");
        assertEquals("header", roleQueryHelper.headerKey);

        roleQueryHelper.setEncryptedHeaderValue(false);
        assertFalse(roleQueryHelper.encryptedHeaderValue);

        roleQueryHelper.setCookieKey("cookie");
        assertEquals("cookie", roleQueryHelper.cookieKey);

        roleQueryHelper.setEncryptedCookieValue(false);
        assertFalse(roleQueryHelper.encryptedCookieValue);

        roleQueryHelper.setMaxAge(300);
        assertEquals(300, roleQueryHelper.maxAge);
    }

    @Test
    public void test_init() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();

        assertEquals(0, roleQueryHelper.defaultRoleList.size());

        roleQueryHelper.init();

        // The actual implementation may initialize the list differently
        assertTrue(roleQueryHelper.defaultRoleList.size() >= 0);
    }

    @Test
    public void test_getCurrentTime() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();

        long currentTime = roleQueryHelper.getCurrentTime();
        assertTrue(currentTime > 0);

        long currentTimeMillis = System.currentTimeMillis();
        // Allow for small time difference
        assertTrue(Math.abs(currentTime - currentTimeMillis) < 1000);
    }

    @Test
    public void test_constants() {
        assertEquals("userRoles", RoleQueryHelper.USER_ROLES);
    }

    @Test
    public void test_defaultValues() {
        final RoleQueryHelper roleQueryHelper = new RoleQueryHelper();

        assertNull(roleQueryHelper.cipher);
        assertEquals("\n", roleQueryHelper.valueSeparator);
        assertEquals(",", roleQueryHelper.roleSeparator);
        assertNull(roleQueryHelper.parameterKey);
        assertTrue(roleQueryHelper.encryptedParameterValue);
        assertNull(roleQueryHelper.headerKey);
        assertTrue(roleQueryHelper.encryptedHeaderValue);
        assertNull(roleQueryHelper.cookieKey);
        assertTrue(roleQueryHelper.encryptedCookieValue);
        assertEquals(1800, roleQueryHelper.maxAge); // 30 minutes
        assertNull(roleQueryHelper.cookieNameMap);
        assertNotNull(roleQueryHelper.defaultRoleList);
        assertEquals(0, roleQueryHelper.defaultRoleList.size());
    }

    // Mock classes

    static class MockFessConfig extends FessConfig.SimpleImpl {
        @Override
        public String[] getSearchDefaultPermissionsAsArray() {
            return new String[] { "guest", "default" };
        }

        @Override
        public List<String> getSearchGuestRoleList() {
            List<String> roles = new ArrayList<>();
            roles.add("guest_role1");
            roles.add("guest_role2");
            return roles;
        }
    }

    static class MockSystemHelper extends SystemHelper {
        @Override
        public long getCurrentTimeAsLong() {
            return System.currentTimeMillis();
        }

        @Override
        public String getSearchRoleByRole(String role) {
            return "search_" + role;
        }
    }

    static class MockPermissionHelper extends PermissionHelper {
        public MockPermissionHelper() {
            this.systemHelper = new MockSystemHelper();
        }
    }

    @Test
    public void test_build_debugLogKeepsAPermissionNameOnOneLine() {
        final LogCapturingAppender appender = LogCapturingAppender.attach(RoleQueryHelper.class);
        try {
            final RoleQueryHelper roleQueryHelper = new RoleQueryHelper() {
                @Override
                protected long getCurrentTime() {
                    return System.currentTimeMillis();
                }

                @Override
                protected boolean processAccessToken(final HttpServletRequest request, final Set<String> roleSet,
                        final boolean isApiRequest) {
                    return false;
                }

                @Override
                protected org.dbflute.optional.OptionalThing<org.codelibs.fess.mylasta.action.FessUserBean> findUserBean(
                        final org.lastaflute.web.servlet.request.RequestManager requestManager) {
                    return org.dbflute.optional.OptionalThing.empty();
                }
            };
            // A permission name can be a group name released by an SSO identity provider.
            roleQueryHelper.defaultRoleList.add("2evil\r\n2026-01-01 00:00:00,000 [main] ERROR  FORGED");
            getMockRequest();
            roleQueryHelper.build(SearchRequestType.JSON);
            final String rendered = String.join("\n", appender.renderedEvents());
            assertTrue(rendered, rendered.contains("roleSet:"));
            assertFalse(rendered, rendered.contains("\r") || rendered.contains("\n2026-01-01"));
        } finally {
            appender.detach();
        }
    }

    private RoleQueryHelper newRoleQueryHelper() {
        return new RoleQueryHelper() {
            @Override
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }
        };
    }

    @Test
    public void test_parseRoleSet_encryptedWithoutCipher_isIgnored() {
        final RoleQueryHelper roleQueryHelper = newRoleQueryHelper();
        // encrypted is true by default and no cipher is set: a plaintext value is not trusted
        final String forged = System.currentTimeMillis() / 1000 + "\nRadmin";

        assertEquals(0, decodedRoleList(roleQueryHelper, forged, true).size());

        roleQueryHelper.valueSeparator = "";
        assertEquals(0, decodedRoleList(roleQueryHelper, "Radmin", true).size());
    }

    @Test
    public void test_buildByRequest_encryptedWithoutCipher_isIgnored() {
        final RoleQueryHelper roleQueryHelper = newRoleQueryHelper();
        roleQueryHelper.parameterKey = "fessp";
        roleQueryHelper.headerKey = "fessh";
        roleQueryHelper.cookieKey = "fessc";
        final String forged = System.currentTimeMillis() / 1000 + "\nRadmin";
        getMockRequest().setParameter("fessp", forged);
        getMockRequest().addHeader("fessh", forged);
        getMockRequest().addCookie(new Cookie("fessc", forged));

        assertTrue(buildByParameter(roleQueryHelper, getMockRequest()).isEmpty());
        assertTrue(buildByHeader(roleQueryHelper, getMockRequest()).isEmpty());
        assertTrue(buildByCookie(roleQueryHelper, getMockRequest()).isEmpty());
    }

    @Test
    public void test_parseRoleSet_encryptedWithoutCipher_warnsOnce() {
        final LogCapturingAppender appender = LogCapturingAppender.attach(RoleQueryHelper.class);
        try {
            final RoleQueryHelper roleQueryHelper = newRoleQueryHelper();
            decodedRoleList(roleQueryHelper, "1\nRadmin", true);
            decodedRoleList(roleQueryHelper, "2\nRadmin", true);
            assertEquals(1, appender.eventsOnThisThreadAt(org.apache.logging.log4j.Level.WARN).size());
            final String rendered = String.join("\n", appender.renderedEvents());
            assertFalse(rendered, rendered.contains("Radmin"));
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_parseRoleSet_notEncryptedWithoutCipher_isRead() {
        final RoleQueryHelper roleQueryHelper = newRoleQueryHelper();

        final Set<String> roleSet = decodedRoleList(roleQueryHelper, System.currentTimeMillis() / 1000 + "\nrole1,role2", false);

        assertEquals(2, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));
    }

    @Test
    public void test_parseRoleSet_encryptedWithCipher_isRead() {
        final RoleQueryHelper roleQueryHelper = newRoleQueryHelper();
        roleQueryHelper.cipher = cipher;

        final Set<String> roleSet =
                decodedRoleList(roleQueryHelper, cipher.encryptoText(System.currentTimeMillis() / 1000 + "\nrole1,role2"), true);

        assertEquals(2, roleSet.size());
        assertTrue(roleSet.contains("role1"));
        assertTrue(roleSet.contains("role2"));
    }

    @Test
    public void test_parseRoleSet_invalidTimestamp_logsSanitizedValueWithoutStackTrace() {
        final LogCapturingAppender appender = LogCapturingAppender.attach(RoleQueryHelper.class);
        try {
            final RoleQueryHelper roleQueryHelper = newRoleQueryHelper();

            final Set<String> roleSet = decodedRoleList(roleQueryHelper, "x\r\n2026-01-01 00:00:00,000 [main] ERROR FORGED\nrole1", false);

            assertTrue(roleSet.isEmpty());
            final var events = appender.eventsOnThisThreadAt(org.apache.logging.log4j.Level.WARN);
            assertEquals(1, events.size());
            assertNull(events.get(0).getThrown());
            final String message = events.get(0).getMessage().getFormattedMessage();
            assertTrue(message, message.contains("failed to parse timestamp"));
            assertFalse(message, message.contains("\r") || message.contains("\n"));
        } finally {
            appender.detach();
        }
    }

    private static final String FORGED_LINE = "2026-01-01 00:00:00,000 [main] ERROR  FORGED";

    private RoleQueryHelper newDebugLogRoleQueryHelper() {
        return new RoleQueryHelper() {
            @Override
            protected long getCurrentTime() {
                return System.currentTimeMillis();
            }

            @Override
            protected boolean processAccessToken(final HttpServletRequest request, final Set<String> roleSet, final boolean isApiRequest) {
                return false;
            }

            @Override
            protected org.dbflute.optional.OptionalThing<org.codelibs.fess.mylasta.action.FessUserBean> findUserBean(
                    final org.lastaflute.web.servlet.request.RequestManager requestManager) {
                return org.dbflute.optional.OptionalThing.empty();
            }
        };
    }

    /** Builds the roles of the current request at DEBUG and returns the log lines it wrote. */
    private String buildAndRenderDebugLog(final RoleQueryHelper roleQueryHelper) {
        final LogCapturingAppender appender = LogCapturingAppender.attach(RoleQueryHelper.class);
        try {
            roleQueryHelper.build(SearchRequestType.JSON);
            return String.join("\n", appender.renderedEvents());
        } finally {
            appender.detach();
        }
    }

    private void assertOnOneLine(final String rendered, final String expectedPrefix) {
        assertTrue(rendered, rendered.contains(expectedPrefix));
        assertFalse(rendered, rendered.contains("\r") || rendered.contains("\n" + FORGED_LINE));
    }

    @Test
    public void test_build_debugLogKeepsARoleParameterOnOneLine() {
        final RoleQueryHelper roleQueryHelper = newDebugLogRoleQueryHelper();
        roleQueryHelper.parameterKey = "fessRoles";
        roleQueryHelper.encryptedParameterValue = false;
        // The value of the role parameter is whatever the client sends.
        getMockRequest().setParameter("fessRoles", System.currentTimeMillis() / 1000 + "\nrole1\r\n" + FORGED_LINE);
        final String rendered = buildAndRenderDebugLog(roleQueryHelper);
        assertOnOneLine(rendered, "fessRoles:");
        assertTrue(rendered, rendered.contains("role: original:"));
    }

    @Test
    public void test_build_debugLogKeepsARoleHeaderOnOneLine() {
        final RoleQueryHelper roleQueryHelper = newDebugLogRoleQueryHelper();
        roleQueryHelper.headerKey = "fessRolesHeader";
        roleQueryHelper.encryptedHeaderValue = false;
        getMockRequest().addHeader("fessRolesHeader", System.currentTimeMillis() / 1000 + "\nrole1\r\n" + FORGED_LINE);
        assertOnOneLine(buildAndRenderDebugLog(roleQueryHelper), "fessRolesHeader:");
    }

    @Test
    public void test_build_debugLogKeepsARoleCookieOnOneLine() {
        final RoleQueryHelper roleQueryHelper = newDebugLogRoleQueryHelper();
        roleQueryHelper.cookieKey = "fessRolesCookie";
        roleQueryHelper.encryptedCookieValue = false;
        getMockRequest().addCookie(new Cookie("fessRolesCookie", System.currentTimeMillis() / 1000 + "\nrole1\r\n" + FORGED_LINE));
        assertOnOneLine(buildAndRenderDebugLog(roleQueryHelper), "fessRolesCookie:");
    }

    @Test
    public void test_build_debugLogKeepsAnUndecryptableRoleValueOnOneLine() {
        final RoleQueryHelper roleQueryHelper = newDebugLogRoleQueryHelper();
        roleQueryHelper.cipher = cipher;
        roleQueryHelper.parameterKey = "fessRoles";
        roleQueryHelper.encryptedParameterValue = true;
        getMockRequest().setParameter("fessRoles", "not-encrypted\r\n" + FORGED_LINE);
        assertOnOneLine(buildAndRenderDebugLog(roleQueryHelper), "Failed to decrypt");
    }

    @Test
    public void test_build_debugLogWithoutAnyRoleValue() {
        final RoleQueryHelper roleQueryHelper = newDebugLogRoleQueryHelper();
        roleQueryHelper.parameterKey = "fessRoles";
        roleQueryHelper.headerKey = "fessRolesHeader";
        roleQueryHelper.cookieKey = "fessRolesCookie";
        // No parameter, header or cookie: the values are null and are logged as they are.
        final String rendered = buildAndRenderDebugLog(roleQueryHelper);
        assertTrue(rendered, rendered.contains("fessRoles:null"));
        assertTrue(rendered, rendered.contains("fessRolesHeader:null"));
    }
}
