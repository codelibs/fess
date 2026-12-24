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
package org.codelibs.fess.app.web.login;

import org.codelibs.fess.api.v2.handlers.LoginRateLimiter;
import org.codelibs.fess.app.service.PasskeyService;
import org.codelibs.fess.app.service.UserService;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.entity.FessUser;
import org.codelibs.fess.helper.PasswordHashHelper;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalThing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.lastaflute.web.login.redirect.LoginRedirectBean;
import org.lastaflute.web.response.render.RenderData;

public class LoginActionTest extends UnitFessTestCase {

    private LoginAction action;
    private LoginRateLimiter limiter;

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        limiter = new LoginRateLimiter();
        limiter.init();
        action = new LoginAction() {
            {
                fessConfig = ComponentUtil.getFessConfig();
            }
        };
    }

    @Override
    protected void tearDown(final TestInfo testInfo) throws Exception {
        limiter.destroy();
        super.tearDown(testInfo);
    }

    @Test
    public void test_aGuessingRunIsStoppedAtThePerAddressAllowance() {
        final int ipLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerIpPerMinuteAsInteger();
        int refused = 0;
        for (int i = 0; i < ipLimit * 4; i++) {
            if (action.isThrottled(limiter, "198.51.100.1", "user" + i)) {
                refused++;
            } else {
                action.recordFailure(limiter, "198.51.100.1", "user" + i);
            }
        }
        assertEquals(ipLimit * 3, refused);
    }

    @Test
    public void test_aSuccessGivesBackOnlyItsOwnAddressSlot() {
        final int ipLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerIpPerMinuteAsInteger();
        int admitted = 0;
        for (int round = 0; round < 3; round++) {
            for (int i = 0; i < ipLimit - 1; i++) {
                if (!action.isThrottled(limiter, "198.51.100.2", "spray" + round + "x" + i)) {
                    admitted++;
                }
            }
            // one real login in between: it takes a slot and gives the same slot back
            if (!action.isThrottled(limiter, "198.51.100.2", "real")) {
                action.forgiveAttempt(limiter, "198.51.100.2", "real");
            }
        }
        assertTrue(admitted <= ipLimit);
    }

    @Test
    public void test_theUserAllowanceIsPerAddressAndName() {
        final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        for (int i = 0; i < userLimit; i++) {
            assertFalse(action.isThrottled(limiter, "198.51.100.3", "admin"));
            action.recordFailure(limiter, "198.51.100.3", "admin");
        }
        assertTrue(action.isThrottled(limiter, "198.51.100.3", "admin"));
        // another address is not affected, so the name cannot be locked out from elsewhere
        assertFalse(action.isThrottled(limiter, "198.51.100.4", "admin"));
    }

    @Test
    public void test_theUserAllowanceIgnoresTheCaseOfTheName() {
        final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        for (int i = 0; i < userLimit; i++) {
            assertFalse(action.isThrottled(limiter, "198.51.100.6", "alice"));
            action.recordFailure(limiter, "198.51.100.6", "alice");
        }
        assertTrue(action.isThrottled(limiter, "198.51.100.6", "Alice"));
        assertTrue(action.isThrottled(limiter, "198.51.100.6", "ALICE"));
        // the same bucket as the v2 login uses for the name
        assertTrue(action.isThrottled(limiter, "198.51.100.6", "aLiCe"));
        assertFalse(action.isThrottled(limiter, "198.51.100.7", "Alice"));
    }

    /**
     * The directory ignores the blanks around a uid, so " alice" signs in as alice. Its failures have to be counted
     * against alice's allowance, not against a second bucket of their own.
     */
    @Test
    public void test_theUserAllowanceIgnoresBlanksAroundTheName() {
        final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        for (int i = 0; i < userLimit; i++) {
            assertFalse(action.isThrottled(limiter, "198.51.100.8", " alice"));
            action.recordFailure(limiter, "198.51.100.8", " alice");
        }
        assertTrue(action.isThrottled(limiter, "198.51.100.8", "alice"));
        assertTrue(action.isThrottled(limiter, "198.51.100.8", "alice "));
        assertTrue(action.isThrottled(limiter, "198.51.100.8", "\tAlice\t"));
        // a blank inside the name is a different name
        assertFalse(action.isThrottled(limiter, "198.51.100.8", "al ice"));
    }

    @Test
    public void test_aCorrectLoginUnderTheLimitStillPasses() {
        assertFalse(action.isThrottled(limiter, "198.51.100.5", "alice"));
        action.forgiveAttempt(limiter, "198.51.100.5", "alice");
        assertFalse(action.isThrottled(limiter, "198.51.100.5", "alice"));
    }

    @Test
    public void test_changePassword_withoutTheOldPasswordInTheSessionIsAValidationError() throws Exception {
        // /login/ clears the old password that the forced password change keeps in the session, so a
        // POST to /login/changePassword after it arrives with no old password to look the user up by.
        suppressBindingOf(FessLoginAssist.class);
        suppressBindingOf(UserService.class);
        suppressBindingOf(PasskeyService.class);
        final LoginAction changeAction = new LoginAction() {
            {
                fessConfig = ComponentUtil.getFessConfig();
            }

            @Override
            protected OptionalThing<FessUserBean> getUserBean() {
                return OptionalThing.of(new FessUserBean(new FessUser() {
                    private static final long serialVersionUID = 1L;

                    @Override
                    public String getName() {
                        return "admin";
                    }

                    @Override
                    public String[] getRoleNames() {
                        return new String[0];
                    }

                    @Override
                    public String[] getGroupNames() {
                        return new String[0];
                    }

                    @Override
                    public String[] getPermissions() {
                        return new String[0];
                    }
                }));
            }
        };
        inject(changeAction);
        final java.lang.reflect.Field sysField = org.codelibs.fess.app.web.base.FessBaseAction.class.getDeclaredField("systemHelper");
        sysField.setAccessible(true);
        final SystemHelper systemHelper = new SystemHelper();
        sysField.set(changeAction, systemHelper);
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(new PasswordHashHelper(), "passwordHashHelper");
        final PasswordForm form = new PasswordForm();
        form.password = "Abcdefg1234";
        form.confirmPassword = "Abcdefg1234";

        mockTokenRequested(changeAction.getClass());
        assertValidationError(() -> changeAction.changePassword(form)).handle(data -> {
            data.requiredMessageOf("_global", "errors.no_user_for_changing_password");
        });
    }

    @Test
    public void test_changePassword_isRefusedWhileTheSettingsAreReadOnly() throws Exception {
        suppressBindingOf(FessLoginAssist.class);
        suppressBindingOf(UserService.class);
        suppressBindingOf(PasskeyService.class);
        final LoginAction changeAction = new LoginAction() {
            {
                fessConfig = ComponentUtil.getFessConfig();
            }

            @Override
            protected OptionalThing<FessUserBean> getUserBean() {
                return OptionalThing.of(new FessUserBean(new FessUser() {
                    private static final long serialVersionUID = 1L;

                    @Override
                    public String getName() {
                        return "admin";
                    }

                    @Override
                    public String[] getRoleNames() {
                        return new String[0];
                    }

                    @Override
                    public String[] getGroupNames() {
                        return new String[0];
                    }

                    @Override
                    public String[] getPermissions() {
                        return new String[0];
                    }
                }));
            }
        };
        inject(changeAction);
        final java.lang.reflect.Field sysField = org.codelibs.fess.app.web.base.FessBaseAction.class.getDeclaredField("systemHelper");
        sysField.setAccessible(true);
        final SystemHelper systemHelper = new SystemHelper();
        sysField.set(changeAction, systemHelper);
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(new PasswordHashHelper(), "passwordHashHelper");
        final PasswordForm form = new PasswordForm();
        form.password = "Abcdefg1234";
        form.confirmPassword = "Abcdefg1234";

        registerReadOnly(true);
        mockTokenRequested(changeAction.getClass());
        assertValidationError(() -> changeAction.changePassword(form)).handle(data -> {
            data.requiredMessageOf("_global", "errors.read_only_during_rebuild");
        });
    }

    private static void registerReadOnly(final boolean readOnly) {
        ComponentUtil.register(new MaintenanceHelper() {
            @Override
            public boolean isReadOnly() {
                return readOnly;
            }
        }, MaintenanceHelper.class.getCanonicalName());
    }

    /**
     * A user who is already signed in is not asked to sign in again: /login/ sends them where a login sends
     * them, a page their roles can open, and does not show the form.
     */
    @Test
    public void test_index_aSignedInUserIsSentWhereALoginSendsThem() {
        suppressBindingOf(FessLoginAssist.class);
        suppressBindingOf(UserService.class);
        suppressBindingOf(PasskeyService.class);
        final FessUserBean signedIn = new FessUserBean(new FessUser() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getName() {
                return "taro";
            }

            @Override
            public String[] getRoleNames() {
                return new String[0];
            }

            @Override
            public String[] getGroupNames() {
                return new String[0];
            }

            @Override
            public String[] getPermissions() {
                return new String[0];
            }
        });
        final java.util.List<FessUserBean> redirected = new java.util.ArrayList<>();
        final LoginAction signedInAction = new LoginAction() {
            {
                fessConfig = ComponentUtil.getFessConfig();
            }

            @Override
            protected OptionalThing<FessUserBean> getUserBean() {
                return OptionalThing.of(signedIn);
            }

            @Override
            protected org.lastaflute.web.response.HtmlResponse redirectByUser(final FessUserBean user) {
                redirected.add(user);
                return org.lastaflute.web.response.HtmlResponse.undefined();
            }
        };
        inject(signedInAction);

        signedInAction.index();

        assertEquals(1, redirected.size());
        assertSame(signedIn, redirected.get(0));
    }

    /** Registers a config with the given directory, the given name limit and the reserved name admin. */
    @SuppressWarnings("serial")
    private LoginAction actionWithDirectory(final String providerUrl, final int maxUsernameLength) {
        final FessConfig config = new FessConfig.SimpleImpl() {
            @Override
            public String getLdapProviderUrl() {
                return providerUrl;
            }

            @Override
            public Integer getLdapMaxUsernameLengthAsInteger() {
                return Integer.valueOf(maxUsernameLength);
            }

            @Override
            public String getAuthenticationAdminUsers() {
                return "admin";
            }

            @Override
            public String getAuthenticationAdminUsersIgnoreCase() {
                return "false";
            }

            @Override
            public Integer getThemeApiLoginRateLimitPerIpPerMinuteAsInteger() {
                return Integer.valueOf(1000);
            }

            @Override
            public Integer getThemeApiLoginRateLimitPerUserPerMinuteAsInteger() {
                return Integer.valueOf(3);
            }

            @Override
            public Integer getThemeApiLoginLockoutSecondsAsInteger() {
                return Integer.valueOf(60);
            }
        };
        ComponentUtil.setFessConfig(config);
        return new LoginAction() {
            {
                fessConfig = config;
            }
        };
    }

    /**
     * ldap.max.username.length makes the directory treat alice1, alice2 ... as alice, so the guesses at alice's password
     * must share one allowance. The v2 login must count them in the same bucket.
     */
    @Test
    public void test_theUserAllowanceFollowsTheNameTheDirectoryIsAsked() {
        final LoginAction ldapAction = actionWithDirectory("ldap://localhost:389", 5);
        final String ip = "198.51.100.20";
        final String[] spellings = { "alice1", "ALICE2", " alice3", "alice4 ", "alice" };
        for (int i = 0; i < 3; i++) {
            assertFalse(ldapAction.isThrottled(limiter, ip, spellings[i]));
            ldapAction.recordFailure(limiter, ip, spellings[i]);
        }
        for (final String spelling : spellings) {
            assertTrue(spelling, ldapAction.isThrottled(limiter, ip, spelling));
        }
        // another address and another name are not affected
        assertFalse(ldapAction.isThrottled(limiter, "198.51.100.21", "alice1"));
        assertFalse(ldapAction.isThrottled(limiter, ip, "bob1"));
        // only the part inside the limit is shared
        assertFalse(ldapAction.isThrottled(limiter, ip, "carol1"));
    }

    @Test
    public void test_theUserAllowanceKeepsWholeNamesWhenTheNameLimitIsOff() {
        final LoginAction ldapAction = actionWithDirectory("ldap://localhost:389", -1);
        final String ip = "198.51.100.22";
        for (int i = 0; i < 3; i++) {
            ldapAction.recordFailure(limiter, ip, "alice1");
        }
        assertTrue(ldapAction.isThrottled(limiter, ip, "alice1"));
        assertFalse(ldapAction.isThrottled(limiter, ip, "alice2"));
        assertFalse(ldapAction.isThrottled(limiter, ip, "alice"));
    }

    /** Without a directory nothing is cut, whatever the limit says: local users are told apart by their whole names. */
    @Test
    public void test_theUserAllowanceKeepsWholeNamesWithoutADirectory() {
        final LoginAction localAction = actionWithDirectory("", 5);
        final String ip = "198.51.100.23";
        for (int i = 0; i < 3; i++) {
            localAction.recordFailure(limiter, ip, "alice1");
        }
        assertTrue(localAction.isThrottled(limiter, ip, "alice1"));
        assertFalse(localAction.isThrottled(limiter, ip, "alice2"));
        assertFalse(localAction.isThrottled(limiter, ip, "alice"));
    }

    /** A reserved name never goes to the directory, so it is not cut: adminxyz is not admin's bucket. */
    @Test
    public void test_theUserAllowanceDoesNotCutAReservedName() {
        final LoginAction ldapAction = actionWithDirectory("ldap://localhost:389", 5);
        final String ip = "198.51.100.24";
        for (int i = 0; i < 3; i++) {
            ldapAction.recordFailure(limiter, ip, "admin");
        }
        assertTrue(ldapAction.isThrottled(limiter, ip, "admin"));
        assertTrue(ldapAction.isThrottled(limiter, ip, " admin "));
        assertFalse(ldapAction.isThrottled(limiter, ip, "adminxyz"));
        // and the other way round: a failure for adminxyz does not count for admin
        for (int i = 0; i < 3; i++) {
            ldapAction.recordFailure(limiter, "198.51.100.25", "adminxyz");
        }
        assertFalse(ldapAction.isThrottled(limiter, "198.51.100.25", "admin"));
    }

    /**
     * While the search engine is down the directory is still asked, and a right password still signs in: giving the
     * attempt back would let the form be used to guess directory passwords without limit.
     */
    @Test
    public void test_anAttemptTheDirectoryAnsweredKeepsItsAddressSlot() {
        final LoginAction ldapAction = actionWithDirectory("ldap://localhost:389", -1);
        final String ip = "198.51.100.30";
        int admitted = 0;
        for (int i = 0; i < 1500; i++) {
            if (!ldapAction.isThrottled(limiter, ip, "user" + i)) {
                admitted++;
                ldapAction.forgiveUncheckedAttempt(limiter, ip, "user" + i);
            }
        }
        assertEquals(1000, admitted);
    }

    /** Without a directory, and for a name reserved from it, nothing was checked: the slot is given back. */
    @Test
    public void test_anAttemptNobodyCheckedGivesItsAddressSlotBack() {
        final LoginAction localAction = actionWithDirectory("", -1);
        for (int i = 0; i < 1500; i++) {
            assertFalse(localAction.isThrottled(limiter, "198.51.100.31", "user" + i));
            localAction.forgiveUncheckedAttempt(limiter, "198.51.100.31", "user" + i);
        }
        final LoginAction ldapAction = actionWithDirectory("ldap://localhost:389", -1);
        for (int i = 0; i < 1500; i++) {
            assertFalse(ldapAction.isThrottled(limiter, "198.51.100.32", "admin"));
            ldapAction.forgiveUncheckedAttempt(limiter, "198.51.100.32", "admin");
        }
    }

    // -----------------------------------------------------------------------
    // Passkey button of the login page
    // -----------------------------------------------------------------------

    private PasskeyService passkeyService(final boolean enabled, final String rpId, final String origins) {
        return new PasskeyService() {
            {
                fessConfig = new FessConfig.SimpleImpl() {
                    private static final long serialVersionUID = 1L;

                    @Override
                    public boolean isPasskeyEnabled() {
                        return enabled;
                    }

                    @Override
                    public String getPasskeyRpId() {
                        return rpId;
                    }

                    @Override
                    public String getPasskeyOrigins() {
                        return origins;
                    }
                };
            }
        };
    }

    private LoginAction passkeyAction(final PasskeyService service, final String savedPath) {
        return new LoginAction() {
            {
                passkeyService = service;
                fessLoginAssist = new FessLoginAssist() {
                    @Override
                    public OptionalThing<LoginRedirectBean> getLoginRedirectBean() {
                        return OptionalThing.ofNullable(savedPath == null ? null : new LoginRedirectBean(savedPath), () -> {
                            throw new IllegalStateException("no saved path");
                        });
                    }
                };
            }
        };
    }

    private RenderData render(final LoginAction passkeyAction) {
        final RenderData data = new RenderData();
        passkeyAction.registerPasskeyLogin(data);
        return data;
    }

    @Test
    public void test_thePasskeyButtonIsOfferedWhenPasskeysAreEffectivelyEnabled() {
        final RenderData data = render(passkeyAction(passkeyService(true, "example.com", "https://example.com"), null));
        assertEquals(Boolean.TRUE, data.getDataMap().get("passkeyLogin"));
        assertFalse(data.getDataMap().containsKey("passkeyRedirectPath"));
    }

    @Test
    public void test_thePasskeyButtonIsNotOfferedWhenTheFeatureIsOff() {
        final RenderData data = render(passkeyAction(passkeyService(false, "example.com", "https://example.com"), "/admin/user/"));
        assertEquals(Boolean.FALSE, data.getDataMap().get("passkeyLogin"));
        assertFalse(data.getDataMap().containsKey("passkeyRedirectPath"));
    }

    /** The flag alone is not enough: a feature without its relying party id or origins is not available. */
    @Test
    public void test_thePasskeyButtonFollowsTheEffectiveStateNotTheRawFlag() {
        assertEquals(Boolean.FALSE,
                render(passkeyAction(passkeyService(true, "", "https://example.com"), null)).getDataMap().get("passkeyLogin"));
        assertEquals(Boolean.FALSE, render(passkeyAction(passkeyService(true, "example.com", " "), null)).getDataMap().get("passkeyLogin"));
    }

    @Test
    public void test_theSavedRequestPathIsHandedToThePage() {
        final RenderData data = render(passkeyAction(passkeyService(true, "example.com", "https://example.com"), "/admin/user/?q=a"));
        assertEquals("/admin/user/?q=a", data.getDataMap().get("passkeyRedirectPath"));
    }

    @Test
    public void test_pathsThatStayOnThisHostAreKept() {
        // the page prefixes its context path and the browser resolves the result on this origin: an
        // encoded slash is not a separator, and dot segments cannot climb above the host
        for (final String good : new String[] { "/%2f/evil.example", "/..//evil", "/admin/user/?q=a" }) {
            final RenderData data = render(passkeyAction(passkeyService(true, "example.com", "https://example.com"), good));
            assertEquals(good, data.getDataMap().get("passkeyRedirectPath"));
        }
    }

    @Test
    public void test_aSavedPathThatIsNotAPlainApplicationPathIsDropped() {
        for (final String bad : new String[] { "//evil.example/x", "/\\evil.example", "https://evil.example/", "admin/", "/a\nb",
                "/a\u0000b", "", "/\t/evil.example", " /x" }) {
            final RenderData data = render(passkeyAction(passkeyService(true, "example.com", "https://example.com"), bad));
            assertEquals(Boolean.TRUE, data.getDataMap().get("passkeyLogin"));
            assertFalse(data.getDataMap().containsKey("passkeyRedirectPath"), bad);
        }
    }

    // ===================================================================================
    //                                                          Token of the new-password page
    //                                                          ==============================
    private static final String OLD_PASSWORD_KEY = "LoginAction.invalidOldPassword";

    private static FessUserBean localUser() {
        final org.codelibs.fess.opensearch.user.exentity.User user = new org.codelibs.fess.opensearch.user.exentity.User();
        user.setName("admin");
        return new FessUserBean(user);
    }

    /** A login assist that finds the user for the password the session holds. */
    private static class FindingAssist extends FessLoginAssist {
        private static final long serialVersionUID = 1L;

        @Override
        public org.dbflute.optional.OptionalEntity<FessUser> findLoginUser(
                final org.lastaflute.web.login.credential.LoginCredential credential) {
            return org.dbflute.optional.OptionalEntity.of(localUser().getFessUser());
        }
    }

    /** Records what the login assist was asked to do for a session that must change its password. */
    private static class MarkAssist extends FindingAssist {
        private static final long serialVersionUID = 1L;

        int logouts;

        int accepted;

        @Override
        public void logout() {
            logouts++;
        }

        @Override
        public void acceptRequiredPasswordChange() {
            accepted++;
        }
    }

    private static FessUserBean markedUser() {
        final FessUserBean bean = localUser();
        bean.setPasswordChangeRequired(true);
        return bean;
    }

    /** An action of the given user that asks the given login assist, with no password held by the session. */
    private LoginAction assistedAction(final FessUserBean bean, final FessLoginAssist assist, final UserService userService,
            final java.util.List<FessUserBean> redirected) throws Exception {
        return assistedAction(() -> OptionalThing.of(bean), assist, userService, redirected);
    }

    private LoginAction assistedAction(final java.util.function.Supplier<OptionalThing<FessUserBean>> session, final FessLoginAssist assist,
            final UserService userService, final java.util.List<FessUserBean> redirected) throws Exception {
        suppressBindingOf(FessLoginAssist.class);
        suppressBindingOf(UserService.class);
        suppressBindingOf(PasskeyService.class);
        final LoginAction action = new LoginAction() {
            {
                fessConfig = ComponentUtil.getFessConfig();
            }

            @Override
            protected OptionalThing<FessUserBean> getUserBean() {
                return session.get();
            }

            @Override
            protected org.lastaflute.web.response.HtmlResponse redirectByUser(final FessUserBean user) {
                redirected.add(user);
                return org.lastaflute.web.response.HtmlResponse.undefined();
            }
        };
        inject(action);
        final java.lang.reflect.Field assistField = org.codelibs.fess.app.web.base.FessBaseAction.class.getDeclaredField("fessLoginAssist");
        assistField.setAccessible(true);
        assistField.set(action, assist);
        final java.lang.reflect.Field activityField =
                org.codelibs.fess.app.web.base.FessBaseAction.class.getDeclaredField("activityHelper");
        activityField.setAccessible(true);
        activityField.set(action, new org.codelibs.fess.helper.ActivityHelper() {
            @Override
            public void passwordChanged(final OptionalThing<FessUserBean> user, final String target) {
                // nothing to record
            }
        });
        final java.lang.reflect.Field serviceField = LoginAction.class.getDeclaredField("userService");
        serviceField.setAccessible(true);
        serviceField.set(action, userService);
        final java.lang.reflect.Field sysField = org.codelibs.fess.app.web.base.FessBaseAction.class.getDeclaredField("systemHelper");
        sysField.setAccessible(true);
        final SystemHelper systemHelper = new SystemHelper();
        sysField.set(action, systemHelper);
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(new PasswordHashHelper(), "passwordHashHelper");
        return action;
    }

    /** An action whose session holds the password it was opened with. */
    private LoginAction tokenAction(final FessUserBean bean, final UserService userService, final java.util.List<FessUserBean> redirected)
            throws Exception {
        final LoginAction tokenAction = assistedAction(bean, new FindingAssist(), userService, redirected);
        getMockRequest().getSession(true).setAttribute(OLD_PASSWORD_KEY, "admin");
        return tokenAction;
    }

    private static UserService recordingUserService(final java.util.List<String> changed) {
        return new UserService() {
            @Override
            public void changePassword(final String username, final String currentPassword, final String password) {
                changed.add(username);
            }
        };
    }

    private static PasswordForm passwordForm(final String password, final String confirmPassword) {
        final PasswordForm form = new PasswordForm();
        form.password = password;
        form.confirmPassword = confirmPassword;
        return form;
    }

    @Test
    public void test_changePassword_withTheTokenChangesThePassword() throws Exception {
        final java.util.List<String> changed = new java.util.ArrayList<>();
        final java.util.List<FessUserBean> redirected = new java.util.ArrayList<>();
        final LoginAction tokenAction = tokenAction(localUser(), recordingUserService(changed), redirected);

        mockTokenRequested(tokenAction.getClass());
        tokenAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg1234"));

        assertTokenVerified();
        assertEquals(java.util.List.of("admin"), changed);
        assertNull(getMockRequest().getSession(true).getAttribute(OLD_PASSWORD_KEY));
        assertEquals(1, redirected.size());
    }

    /**
     * The directory accepts the password and then fails the search for the user's groups: the session the login has
     * bound the user to is dropped, and the form says the login failed instead of answering HTTP 500.
     */
    @Test
    public void test_login_aDirectoryFailingAfterTheBindLeavesNobodySignedIn() throws Exception {
        final java.util.concurrent.atomic.AtomicInteger logouts = new java.util.concurrent.atomic.AtomicInteger();
        final LoginAction loginAction =
                tokenAction(localUser(), recordingUserService(new java.util.ArrayList<>()), new java.util.ArrayList<>());
        final java.lang.reflect.Field assistField = org.codelibs.fess.app.web.base.FessBaseAction.class.getDeclaredField("fessLoginAssist");
        assistField.setAccessible(true);
        assistField.set(loginAction, new FindingAssist() {
            @Override
            public org.lastaflute.web.response.HtmlResponse loginRedirect(
                    final org.lastaflute.web.login.credential.LoginCredential credential,
                    final org.lastaflute.web.login.option.LoginOpCall opLambda,
                    final org.lastaflute.web.login.redirect.LoginRedirectSuccessCall oneArgLambda) {
                throw new org.codelibs.fess.exception.LdapOperationException("Failed to search", new RuntimeException("size limit"));
            }

            @Override
            public void logout() {
                logouts.incrementAndGet();
            }
        });
        ComponentUtil.register(limiter, "loginRateLimiter");
        ComponentUtil.register(new org.codelibs.fess.helper.RateLimitHelper(), "rateLimitHelper");
        final LoginForm form = new LoginForm();
        form.username = "alice";
        form.password = "secret";

        // the rate limit is per client address: without one every attempt is refused before the directory is asked
        getMockRequest().setRemoteAddr("198.51.100.40");

        mockTokenRequested(loginAction.getClass());
        assertValidationError(() -> loginAction.login(form)).handle(data -> {
            data.requiredMessageOf("_global", "errors.login.failure");
        });
        assertEquals(1, logouts.get());
    }

    /**
     * A directory (LDAP) session sent to the new-password page while {@code ldap.admin.enabled} is off cannot change
     * its password, since Fess cannot change the directory: it is shown the change-failed error, and the local user
     * of the same name is left as it is.
     */
    @Test
    public void test_changePassword_directorySessionWithoutLdapAdminIsRefused() throws Exception {
        assertFalse(ComponentUtil.getFessConfig().isLdapAdminEnabled("alice"));
        final java.util.List<String> changed = new java.util.ArrayList<>();
        final FessUserBean directoryUser =
                new FessUserBean(new org.codelibs.fess.ldap.LdapUser("alice", false, new String[0], FessUser.PermissionState.RESOLVED));
        final LoginAction tokenAction = tokenAction(directoryUser, recordingUserService(changed), new java.util.ArrayList<>());

        mockTokenRequested(tokenAction.getClass());
        assertValidationError(() -> tokenAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg1234"))).handle(data -> {
            data.requiredMessageOf("_global", "errors.failed_to_change_password");
        });
        assertTrue(changed.isEmpty());
    }

    /** A form the page rejects is shown again with a fresh token, so the user can correct it and send it. */
    @Test
    public void test_changePassword_aRejectedFormShowsThePageWithAFreshToken() throws Exception {
        final java.util.List<String> changed = new java.util.ArrayList<>();
        final LoginAction tokenAction = tokenAction(localUser(), recordingUserService(changed), new java.util.ArrayList<>());

        mockTokenRequested(tokenAction.getClass());
        assertValidationError(() -> tokenAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg9999"))).handle(data -> {
            data.requiredMessageOf("_global", "errors.invalid_confirm_password");
            final org.lastaflute.web.response.HtmlResponse response = (org.lastaflute.web.response.HtmlResponse) data.hookError();
            assertEquals("/admin/login/newpassword.jsp", response.getRoutingPath());
        });
        assertTokenSaved(tokenAction.getClass());
        assertTrue(changed.isEmpty());
    }

    // ===================================================================================
    //                                     A session that must change its password first
    //                                     ==============================================

    /** A session sent here by the gate is asked for the new password, and keeps the password it was opened with. */
    @Test
    public void test_index_aSessionThatMustChangeItsPasswordIsAskedForIt() throws Exception {
        final MarkAssist assist = new MarkAssist();
        final java.util.List<FessUserBean> redirected = new java.util.ArrayList<>();
        final LoginAction markedAction = assistedAction(markedUser(), assist, null, redirected);
        getMockRequest().getSession(true).setAttribute(OLD_PASSWORD_KEY, "admin");

        final org.lastaflute.web.response.HtmlResponse response = markedAction.index();

        assertEquals("/admin/login/newpassword.jsp", response.getRoutingPath());
        // the form carries a transaction token, which changePassword verifies
        assertTokenSaved(markedAction.getClass());
        assertEquals("admin", getMockRequest().getSession(true).getAttribute(OLD_PASSWORD_KEY));
        assertEquals(0, assist.logouts);
        assertTrue(redirected.isEmpty());
    }

    /**
     * The password the session was opened with is kept by the node that opened it only. A session that
     * comes from another node, or whose stash was dropped by /login/, is asked for the new password all the same:
     * the change is checked against the passwords on the list, see
     * {@link #test_changePassword_withoutTheOldPasswordChecksTheListedPasswords}.
     */
    @Test
    public void test_index_aSessionThatMustChangeItsPasswordWithoutTheOldOneIsAskedForItToo() throws Exception {
        final MarkAssist assist = new MarkAssist();
        final java.util.List<FessUserBean> redirected = new java.util.ArrayList<>();
        final LoginAction markedAction = assistedAction(markedUser(), assist, null, redirected);

        final org.lastaflute.web.response.HtmlResponse response = markedAction.index();

        assertEquals("/admin/login/newpassword.jsp", response.getRoutingPath());
        assertTokenSaved(markedAction.getClass());
        assertEquals(0, assist.logouts);
        assertTrue(redirected.isEmpty());
    }

    /** A login assist that finds the user only for the passwords the stored hash would accept. */
    private static class StoredPasswordAssist extends MarkAssist {
        private static final long serialVersionUID = 1L;

        private final java.util.Set<String> stored;

        final java.util.List<String> asked = new java.util.ArrayList<>();

        StoredPasswordAssist(final String... stored) {
            this.stored = java.util.Set.of(stored);
        }

        /** The password typed at the login is checked as a login is, which asks the directory first. */
        @Override
        public org.dbflute.optional.OptionalEntity<FessUser> findLoginUser(
                final org.lastaflute.web.login.credential.LoginCredential credential) {
            final String password = ((org.codelibs.fess.app.web.base.login.LocalUserCredential) credential).getPassword();
            asked.add(password);
            return stored.contains(password) ? org.dbflute.optional.OptionalEntity.of(localUser().getFessUser())
                    : org.dbflute.optional.OptionalEntity.empty();
        }

        /** The listed passwords are compared with the stored one, and the directory is not asked. */
        @Override
        public boolean isStoredPassword(final String username, final String plainPassword) {
            asked.add(plainPassword);
            return stored.contains(plainPassword);
        }
    }

    /** A user service that records the password the change is made conditional on. */
    private static UserService conditionalUserService(final java.util.List<String> currentPasswords, final FessUserBean bean) {
        return new UserService() {
            @Override
            public void changePassword(final String username, final String currentPassword, final String password) {
                currentPasswords.add(String.valueOf(currentPassword));
                bean.setPasswordChangedAt(1000L);
            }
        };
    }

    /**
     * The session of another node does not hold the password it was opened with. The mark says that a local user
     * signed in with a password of the list, so the change is checked against the list: it goes through while the
     * stored password is one of them, and the write is made conditional on it.
     */
    @Test
    public void test_changePassword_withoutTheOldPasswordChecksTheListedPasswords() throws Exception {
        final StoredPasswordAssist assist = new StoredPasswordAssist("admin");
        final FessUserBean bean = markedUser();
        bean.setPasswordChangedAt(0L);
        final java.util.List<String> currentPasswords = new java.util.ArrayList<>();
        final java.util.List<FessUserBean> redirected = new java.util.ArrayList<>();
        final LoginAction markedAction = assistedAction(bean, assist, conditionalUserService(currentPasswords, bean), redirected);

        mockTokenRequested(markedAction.getClass());
        markedAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg1234"));

        assertEquals(java.util.List.of("admin"), currentPasswords);
        assertEquals(1, assist.accepted);
        assertEquals(0, assist.logouts);
        assertEquals(1, redirected.size());
    }

    /** Every password of the list is tried, not only the first; blank lines and the blanks around a value are ignored. */
    @Test
    public void test_changePassword_withoutTheOldPasswordTriesEveryListedPassword() throws Exception {
        final org.codelibs.fess.mylasta.direction.FessConfig previous = ComponentUtil.getFessConfig();
        ComponentUtil.setFessConfig(new org.codelibs.fess.mylasta.direction.FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getPasswordInvalidAdminPasswords() {
                return "admin\n  password1  \n\npassword2";
            }

            // the rules of the new password, which the form is checked with
            @Override
            public String getAppPasswordAlgorithm() {
                return "bcrypt";
            }

            @Override
            public Integer getPasswordMinLengthAsInteger() {
                return 8;
            }

            @Override
            public int getPasswordMaxLengthOrDefault() {
                return 100;
            }

            @Override
            public boolean isPasswordRequireUppercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireLowercase() {
                return false;
            }

            @Override
            public boolean isPasswordRequireDigit() {
                return false;
            }

            @Override
            public boolean isPasswordRequireSpecialChar() {
                return false;
            }
        });
        try {
            final StoredPasswordAssist assist = new StoredPasswordAssist("password2");
            final FessUserBean bean = markedUser();
            bean.setPasswordChangedAt(0L);
            final java.util.List<String> currentPasswords = new java.util.ArrayList<>();
            final LoginAction markedAction =
                    assistedAction(bean, assist, conditionalUserService(currentPasswords, bean), new java.util.ArrayList<>());

            mockTokenRequested(markedAction.getClass());
            markedAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg1234"));

            assertEquals(java.util.List.of("admin", "password1", "password2"), assist.asked);
            assertEquals(java.util.List.of("password2"), currentPasswords);
        } finally {
            ComponentUtil.setFessConfig(previous);
        }
    }

    /**
     * Once the stored password is not on the list (it was changed meanwhile, by another session), a session that
     * was opened with the old one has nothing left to change: the form is refused and nothing is written.
     */
    @Test
    public void test_changePassword_withoutTheOldPasswordIsRefusedWhenTheStoredPasswordIsNotListed() throws Exception {
        final StoredPasswordAssist assist = new StoredPasswordAssist("Another-1Password");
        final FessUserBean bean = markedUser();
        final java.util.List<String> currentPasswords = new java.util.ArrayList<>();
        final LoginAction markedAction =
                assistedAction(bean, assist, conditionalUserService(currentPasswords, bean), new java.util.ArrayList<>());

        mockTokenRequested(markedAction.getClass());
        assertValidationError(() -> markedAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg1234"))).handle(data -> {
            data.requiredMessageOf("_global", "errors.no_user_for_changing_password");
        });

        assertTrue(currentPasswords.isEmpty());
        assertEquals(0, assist.accepted);
        assertTrue(bean.isPasswordChangeRequired());
    }

    /** The password the session holds is used as before, and nothing of the list is asked. */
    @Test
    public void test_changePassword_withTheOldPasswordInTheSessionDoesNotAskTheList() throws Exception {
        final StoredPasswordAssist assist = new StoredPasswordAssist("typed-at-login");
        final FessUserBean bean = markedUser();
        bean.setPasswordChangedAt(0L);
        final java.util.List<String> currentPasswords = new java.util.ArrayList<>();
        final LoginAction markedAction =
                assistedAction(bean, assist, conditionalUserService(currentPasswords, bean), new java.util.ArrayList<>());
        getMockRequest().getSession(true).setAttribute(OLD_PASSWORD_KEY, "typed-at-login");

        mockTokenRequested(markedAction.getClass());
        markedAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg1234"));

        assertEquals(java.util.List.of("typed-at-login"), assist.asked);
        assertEquals(java.util.List.of("typed-at-login"), currentPasswords);
    }

    /** A session that is not marked has no list to fall back on: without the stash it is still refused. */
    @Test
    public void test_changePassword_anUnmarkedSessionWithoutTheOldPasswordIsRefused() throws Exception {
        final StoredPasswordAssist assist = new StoredPasswordAssist("admin");
        final FessUserBean bean = localUser();
        final java.util.List<String> currentPasswords = new java.util.ArrayList<>();
        final LoginAction plainAction =
                assistedAction(bean, assist, conditionalUserService(currentPasswords, bean), new java.util.ArrayList<>());

        mockTokenRequested(plainAction.getClass());
        assertValidationError(() -> plainAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg1234"))).handle(data -> {
            data.requiredMessageOf("_global", "errors.no_user_for_changing_password");
        });

        assertTrue(assist.asked.isEmpty());
        assertTrue(currentPasswords.isEmpty());
    }

    /**
     * LastaFlute answers HTTP 500 when an execute method whose form has validators returns without validate().
     * It checks that after the method has returned, so the same check is made here.
     */
    @Test
    public void test_changePassword_withoutTheOldPasswordValidatesTheForm() throws Exception {
        final java.util.List<String> changed = new java.util.ArrayList<>();
        final FessUserBean bean = markedUser();
        bean.setPasswordChangedAt(0L);
        final LoginAction markedAction = assistedAction(bean, new StoredPasswordAssist("admin"), new UserService() {
            @Override
            public void changePassword(final String username, final String currentPassword, final String password) {
                changed.add(username);
                bean.setPasswordChangedAt(1000L);
            }
        }, new java.util.ArrayList<>());
        final org.lastaflute.web.ruts.config.ActionExecute execute = registerChangePasswordExecute();
        mockTokenRequested(markedAction.getClass());

        markedAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg1234"));

        new org.lastaflute.web.ruts.RedCardableAssist(execute, null, markedAction).checkValidatorCalled();
        assertEquals(java.util.List.of("admin"), changed);
    }

    /** A form the validator rejects shows the new-password page again, as it does with the password in the session. */
    @Test
    public void test_changePassword_anEmptyFormWithoutTheOldPasswordShowsThePageAgain() throws Exception {
        final java.util.List<String> changed = new java.util.ArrayList<>();
        final LoginAction markedAction =
                assistedAction(markedUser(), new StoredPasswordAssist("admin"), recordingUserService(changed), new java.util.ArrayList<>());
        registerChangePasswordExecute();

        assertValidationError(() -> markedAction.changePassword(new PasswordForm())).handle(data -> {
            final org.lastaflute.web.response.HtmlResponse response = (org.lastaflute.web.response.HtmlResponse) data.hookError();
            assertEquals("/admin/login/newpassword.jsp", response.getRoutingPath());
        });
        assertTrue(changed.isEmpty());
    }

    /** Registers the execute method of the request, as the framework does, and returns it. */
    private static org.lastaflute.web.ruts.config.ActionExecute registerChangePasswordExecute() {
        final org.lastaflute.web.ruts.config.ActionExecute execute = new org.dbflute.utflute.lastaflute.mock.MockRomanticActionCustomizer()
                .createActionMapping(new org.lastaflute.di.core.meta.impl.ComponentDefImpl(LoginAction.class, "loginAction"))
                .searchByMethodName("changePassword")
                .get(0);
        org.lastaflute.web.util.LaActionExecuteUtil.setActionExecute(execute);
        return execute;
    }

    @Test
    public void test_changePassword_liftsTheMarkOfTheSession() throws Exception {
        final MarkAssist assist = new MarkAssist();
        final FessUserBean bean = markedUser();
        bean.setPasswordChangedAt(0L);
        final java.util.List<String> changed = new java.util.ArrayList<>();
        final UserService userService = new UserService() {
            @Override
            public void changePassword(final String username, final String currentPassword, final String password) {
                changed.add(username);
                // what FessLoginAssist#acceptPasswordChange does once the new hash is stored
                bean.setPasswordChangedAt(1000L);
            }
        };
        final java.util.List<FessUserBean> redirected = new java.util.ArrayList<>();
        final LoginAction markedAction = assistedAction(bean, assist, userService, redirected);
        getMockRequest().getSession(true).setAttribute(OLD_PASSWORD_KEY, "admin");

        mockTokenRequested(markedAction.getClass());
        markedAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg1234"));

        assertEquals(java.util.List.of("admin"), changed);
        assertEquals(1, assist.accepted);
        assertNull(getMockRequest().getSession(true).getAttribute(OLD_PASSWORD_KEY));
        assertEquals(1, redirected.size());
    }

    /** A session that was behind another change is not kept, and may end while its own change is handled. */
    @Test
    public void test_changePassword_whenTheSessionEndsMeanwhile_goesToTheLoginPage() throws Exception {
        final FessUserBean bean = markedUser();
        bean.setPasswordChangedAt(0L);
        final boolean[] ended = { false };
        final UserService userService = new UserService() {
            @Override
            public void changePassword(final String username, final String currentPassword, final String password) {
                ended[0] = true;
            }
        };
        final java.util.List<FessUserBean> redirected = new java.util.ArrayList<>();
        final LoginAction markedAction =
                assistedAction(() -> ended[0] ? OptionalThing.empty() : OptionalThing.of(bean), new MarkAssist(), userService, redirected);
        getMockRequest().getSession(true).setAttribute(OLD_PASSWORD_KEY, "admin");

        mockTokenRequested(markedAction.getClass());
        final org.lastaflute.web.response.HtmlResponse response = markedAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg1234"));

        assertTrue(response.isRedirectTo());
        assertEquals("/login/", response.getRoutingPath());
        assertTrue(redirected.isEmpty());
    }

    /** An authentication chain that leaves the stored password as it is (LDAP without sync) does not lift the mark, and the session ends. */
    @Test
    public void test_changePassword_endsTheSessionWhenTheStoredPasswordIsNotChanged() throws Exception {
        final MarkAssist assist = new MarkAssist();
        final FessUserBean bean = markedUser();
        bean.setPasswordChangedAt(0L);
        final UserService userService = new UserService() {
            @Override
            public void changePassword(final String username, final String currentPassword, final String password) {
                // "Password change not applied by authentication manager": nothing is stored
            }
        };
        final LoginAction markedAction = assistedAction(bean, assist, userService, new java.util.ArrayList<>());
        getMockRequest().getSession(true).setAttribute(OLD_PASSWORD_KEY, "admin");

        mockTokenRequested(markedAction.getClass());
        markedAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg1234"));

        assertEquals(0, assist.accepted);
        // the session stays marked, and a marked session that is asked again would send a password the list still
        // accepts, so it ends here: the user signs in with the new password, which the directory checks
        assertEquals(1, assist.logouts);
    }

    /**
     * A post without the transaction token of the new-password page is refused before anything is changed.
     */
    @Test
    public void test_changePassword_withoutTheTokenIsRefused() throws Exception {
        final MarkAssist assist = new MarkAssist();
        final FessUserBean bean = markedUser();
        final java.util.List<String> changed = new java.util.ArrayList<>();
        final LoginAction markedAction = assistedAction(bean, assist, recordingUserService(changed), new java.util.ArrayList<>());
        getMockRequest().getSession(true).setAttribute(OLD_PASSWORD_KEY, "admin");

        assertException(org.lastaflute.web.token.exception.DoubleSubmittedRequestException.class,
                () -> markedAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg1234")));

        assertTrue(changed.isEmpty());
        assertEquals(0, assist.accepted);
        assertTrue(bean.isPasswordChangeRequired());
        assertEquals("admin", getMockRequest().getSession(true).getAttribute(OLD_PASSWORD_KEY));
    }

    /**
     * LastaFlute refuses verifyToken() before validate() when the form of the execute method has validators
     * (PasswordForm has): every change would end in a 500. The check needs the execute method of the request,
     * which a request through the framework has, so it is registered here as the framework would.
     */
    @Test
    public void test_changePassword_verifiesTheTokenAfterTheValidation() throws Exception {
        final MarkAssist assist = new MarkAssist();
        final FessUserBean bean = markedUser();
        bean.setPasswordChangedAt(0L);
        final java.util.List<String> changed = new java.util.ArrayList<>();
        final UserService userService = new UserService() {
            @Override
            public void changePassword(final String username, final String currentPassword, final String password) {
                changed.add(username);
                bean.setPasswordChangedAt(1000L);
            }
        };
        final LoginAction markedAction = assistedAction(bean, assist, userService, new java.util.ArrayList<>());
        getMockRequest().getSession(true).setAttribute(OLD_PASSWORD_KEY, "admin");
        final org.lastaflute.web.ruts.config.ActionExecute execute = registerChangePasswordExecute();
        assertTrue(execute.getFormMeta().get().isValidatorAnnotated());
        mockTokenRequested(markedAction.getClass());

        markedAction.changePassword(passwordForm("Abcdefg1234", "Abcdefg1234"));

        assertTokenVerified();
        assertEquals(java.util.List.of("admin"), changed);
        assertEquals(1, assist.accepted);
    }
}
