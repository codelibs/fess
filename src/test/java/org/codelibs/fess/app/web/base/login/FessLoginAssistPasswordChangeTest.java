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
package org.codelibs.fess.app.web.base.login;

import java.util.Hashtable;
import java.util.OptionalLong;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.codelibs.fess.app.service.UserService;
import org.codelibs.fess.entity.FessUser;
import org.codelibs.fess.helper.RecordingActivityHelper;
import org.codelibs.fess.ldap.LdapUser;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.user.exentity.User;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalEntity;
import org.dbflute.optional.OptionalThing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

/**
 * Tests that a login session of a local user ends once the password of that user is changed, and
 * that no other kind of login session is looked at.
 */
public class FessLoginAssistPasswordChangeTest extends UnitFessTestCase {

    private TestConfig config;

    private StampService service;

    private SessionAssist assist;

    private RecordingActivityHelper audit;

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        config = new TestConfig();
        ComponentUtil.setFessConfig(config);
        service = new StampService();
        ComponentUtil.register(service, UserService.class.getCanonicalName());
        audit = new RecordingActivityHelper();
        ComponentUtil.register(audit, "activityHelper");
        assist = new SessionAssist();
    }

    @Override
    protected void tearDown(final TestInfo testInfo) throws Exception {
        ComponentUtil.setFessConfig(null);
        super.tearDown(testInfo);
    }

    // ---------------------------------------------------------------------
    // the session of the user whose password changed
    // ---------------------------------------------------------------------

    @Test
    public void test_otherSession_endsAfterPasswordChange() {
        assist.session = assist.createUserBean(localUser("alice", null));
        service.stamps.put("alice", 1000L);

        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(1, assist.logouts.get());
        assertEquals(1, audit.sessionEnds.size());
        assertEquals("alice:password_changed", audit.sessionEnds.get(0));
        assertNull(assist.session);
    }

    @Test
    public void test_session_endsAfterAnotherPasswordChange() {
        assist.session = assist.createUserBean(localUser("alice", 500L));
        service.stamps.put("alice", 1000L);

        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(1, assist.logouts.get());
        assertEquals(1, audit.sessionEnds.size());
        assertEquals("alice:password_changed", audit.sessionEnds.get(0));
    }

    @Test
    public void test_session_keptWhilePasswordUnchanged() {
        assist.session = assist.createUserBean(localUser("alice", 500L));
        service.stamps.put("alice", 500L);

        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(0, assist.logouts.get());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    @Test
    public void test_session_keptWhenUserWithoutFieldNeverChangedPassword() {
        assist.session = assist.createUserBean(localUser("alice", null));

        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(0, assist.logouts.get());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    @Test
    public void test_session_keptWhenDocumentLostTheField() {
        // e.g. the document was rewritten by a node that does not know the field
        assist.session = assist.createUserBean(localUser("alice", 500L));
        service.stamps.put("alice", 0L);

        assertTrue(assist.getSavedUserBean().isPresent());
    }

    @Test
    public void test_session_keptWhenLookupFails() {
        assist.session = assist.createUserBean(localUser("alice", null));
        service.failure = new IllegalStateException("search engine is down");

        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(0, assist.logouts.get());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    // ---------------------------------------------------------------------
    // the session of a user that was deleted
    // ---------------------------------------------------------------------

    @Test
    public void test_session_endsWhenTheLocalUserWasDeleted() {
        assist.session = assist.createUserBean(localUser("alice", 500L));
        service.deleted.add("alice");

        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(1, assist.logouts.get());
        assertEquals(1, audit.sessionEnds.size());
        assertEquals("alice:user_not_found", audit.sessionEnds.get(0));
        assertNull(assist.session);
    }

    @Test
    public void test_session_endsWhenTheLocalUserWithoutPasswordChangeWasDeleted() {
        assist.session = assist.createUserBean(localUser("alice", null));
        service.deleted.add("alice");

        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(1, assist.logouts.get());
        assertEquals(1, audit.sessionEnds.size());
    }

    @Test
    public void test_session_endsWhenTheConfiguredAdminUserWasDeleted() {
        assist.session = assist.createUserBean(localUser("admin", 500L));
        service.deleted.add("admin");

        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(1, assist.logouts.get());
        assertEquals(1, audit.sessionEnds.size());
        assertEquals("admin:user_not_found", audit.sessionEnds.get(0));
    }

    @Test
    public void test_sessionOpenedBeforeTheFieldExisted_endsWhenTheLocalUserWasDeleted() {
        assist.session = new FessUserBean(localUser("alice", null));
        assist.sessionCreated = 500L;
        service.deleted.add("alice");

        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(1, assist.logouts.get());
        assertEquals(1, audit.sessionEnds.size());
    }

    @Test
    public void test_session_ofOtherUserKeptWhenAnotherUserWasDeleted() {
        assist.session = assist.createUserBean(localUser("alice", 500L));
        service.deleted.add("bob");

        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(0, assist.logouts.get());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    @Test
    public void test_session_deletedUserIsNoticedAtTheNextLook() {
        config.interval = 10;
        assist.session = assist.createUserBean(localUser("alice", 500L));
        assertTrue(assist.getSavedUserBean().isPresent());
        service.deleted.add("alice");

        assertTrue(assist.getSavedUserBean().isPresent()); // within the interval
        assertEquals(1, service.reads.get());

        assist.now += 11_000L;
        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(2, service.reads.get());
    }

    @Test
    public void test_session_keptWhenLookupFailsForADeletedUser() {
        assist.session = assist.createUserBean(localUser("alice", 500L));
        service.deleted.add("alice");
        service.failure = new IllegalStateException("search engine is down");

        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(0, assist.logouts.get());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    @Test
    public void test_ldapSessionOpenedBeforeTheFieldExisted_keptWithoutLocalDocument() {
        assist.session = new FessUserBean(new LdapUser(new Hashtable<>(), "bob")); // nothing recorded
        assist.sessionCreated = 500L;
        service.deleted.add("bob");

        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(0, assist.logouts.get());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    // ---------------------------------------------------------------------
    // the session of a user whose roles or groups were changed
    // ---------------------------------------------------------------------

    private static User withRolesAndGroups(final String name, final String[] roles, final String[] groups) {
        final User user = localUser(name, 500L);
        user.setRoles(roles);
        user.setGroups(groups);
        return user;
    }

    @Test
    public void test_session_endsWhenARoleWasTakenAway() {
        assist.session = assist.createUserBean(withRolesAndGroups("alice", new String[] { "cm9sZTE", "cm9sZTI" }, new String[0]));
        service.stamps.put("alice", 500L);
        service.users.put("alice", withRolesAndGroups("alice", new String[] { "cm9sZTE" }, new String[0]));

        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(1, assist.logouts.get());
        assertEquals(List.of("alice:permissions_changed"), audit.sessionEnds);
    }

    @Test
    public void test_session_endsWhenARoleWasAdded() {
        assist.session = assist.createUserBean(withRolesAndGroups("alice", null, null));
        service.users.put("alice", withRolesAndGroups("alice", new String[] { "cm9sZTE" }, null));

        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(List.of("alice:permissions_changed"), audit.sessionEnds);
    }

    @Test
    public void test_session_endsWhenAGroupWasChanged() {
        assist.session = assist.createUserBean(withRolesAndGroups("alice", new String[0], new String[] { "Z3JvdXAx" }));
        service.users.put("alice", withRolesAndGroups("alice", new String[0], new String[] { "Z3JvdXAy" }));

        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(List.of("alice:permissions_changed"), audit.sessionEnds);
    }

    @Test
    public void test_session_keptWhenTheRolesOnlyChangedOrder() {
        assist.session =
                assist.createUserBean(withRolesAndGroups("alice", new String[] { "cm9sZTE", "cm9sZTI" }, new String[] { "Z3JvdXAx" }));
        service.users.put("alice", withRolesAndGroups("alice", new String[] { "cm9sZTI", "cm9sZTE" }, new String[] { "Z3JvdXAx" }));

        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(0, assist.logouts.get());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    @Test
    public void test_session_keptWhenNoRoleAndAnEmptyListAreTheSame() {
        assist.session = assist.createUserBean(withRolesAndGroups("alice", null, null));
        service.users.put("alice", withRolesAndGroups("alice", new String[0], new String[0]));

        assertTrue(assist.getSavedUserBean().isPresent());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    @Test
    public void test_session_keptWhenTheStoredDocumentHasNoPasswordChangeTime() {
        assist.session = assist.createUserBean(withRolesAndGroups("alice", new String[] { "cm9sZTE" }, null));
        service.users.put("alice", withRolesAndGroups("alice", new String[] { "cm9sZTE" }, null));
        service.users.get("alice").setPasswordChangedAt(null);

        assertTrue(assist.getSavedUserBean().isPresent());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    @Test
    public void test_session_passwordChangeIsTheReasonWhenTheRolesChangedToo() {
        assist.session = assist.createUserBean(withRolesAndGroups("alice", new String[] { "cm9sZTE" }, null));
        service.stamps.put("alice", 1000L);
        service.users.put("alice", withRolesAndGroups("alice", null, null));

        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(List.of("alice:password_changed"), audit.sessionEnds);
    }

    @Test
    public void test_session_rolesAreLookedAtOnlyWhenTheCheckIsDue() {
        config.interval = 10;
        assist.session = assist.createUserBean(withRolesAndGroups("alice", new String[] { "cm9sZTE" }, null));
        service.users.put("alice", withRolesAndGroups("alice", new String[] { "cm9sZTE" }, null));
        assertTrue(assist.getSavedUserBean().isPresent());
        service.users.put("alice", withRolesAndGroups("alice", null, null));

        assertTrue(assist.getSavedUserBean().isPresent()); // within the interval
        assertEquals(1, service.reads.get());

        assist.now += 11_000L;
        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(List.of("alice:permissions_changed"), audit.sessionEnds);
        assertEquals(2, service.reads.get()); // one read of the user document per due check, for the password and the roles together
    }

    @Test
    public void test_session_keptWhenTheRolesCannotBeRead() {
        assist.session = assist.createUserBean(withRolesAndGroups("alice", new String[] { "cm9sZTE" }, null));
        service.users.put("alice", withRolesAndGroups("alice", null, null));
        service.failure = new IllegalStateException("search engine is down");

        assertTrue(assist.getSavedUserBean().isPresent());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    @Test
    public void test_ldapSession_keptWhateverTheLocalDocumentSays() {
        assist.session = new FessUserBean(new LdapUser(new Hashtable<>(), "bob"));
        assist.session.setPasswordChangedAt(0L);
        service.stamps.put("bob", 0L);
        service.users.put("bob", withRolesAndGroups("bob", new String[] { "cm9sZTE" }, null));

        assertTrue(assist.getSavedUserBean().isPresent());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    // ---------------------------------------------------------------------
    // sessions that are not looked at
    // ---------------------------------------------------------------------

    @Test
    public void test_sessionOpenedBeforeTheFieldExisted_endsWhenThePasswordChangedAfterTheSessionWasCreated() {
        final FessUserBean bean = new FessUserBean(localUser("alice", null)); // nothing recorded: a pre-upgrade session
        assertNull(bean.getPasswordChangedAt());
        assertNull(bean.getLoginTime());
        assist.session = bean;
        assist.sessionCreated = 500L;
        service.stamps.put("alice", 1000L);

        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(1, assist.logouts.get());
        assertEquals(1, audit.sessionEnds.size());
    }

    @Test
    public void test_sessionOpenedBeforeTheFieldExisted_keptWhenThePasswordChangedBeforeTheSessionWasCreated() {
        assist.session = new FessUserBean(localUser("alice", null));
        assist.sessionCreated = 1500L;
        service.stamps.put("alice", 1000L);

        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(0, assist.logouts.get());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    @Test
    public void test_sessionOpenedBeforeTheFieldExisted_keptWhenThePasswordWasNeverChanged() {
        assist.session = new FessUserBean(localUser("alice", null));
        assist.sessionCreated = 500L;

        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(0, assist.logouts.get());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    @Test
    public void test_ldapUser_notChecked() {
        assist.session = assist.createUserBean(new LdapUser(new Hashtable<>(), "bob"));
        service.stamps.put("bob", 1000L);

        assertNull(assist.session.getPasswordChangedAt());
        assertNotNull(assist.session.getLoginTime());
        assist.sessionCreated = 1L;
        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(0, service.reads.get());
    }

    @Test
    public void test_ssoUser_notChecked() {
        assist.session = assist.createUserBean(new SsoUser("carol"));
        service.stamps.put("carol", 1000L);

        assertNull(assist.session.getPasswordChangedAt());
        assertNotNull(assist.session.getLoginTime());
        assist.sessionCreated = 1L;
        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(0, service.reads.get());
    }

    @Test
    public void test_noSession_returnsEmptyWithoutLookup() {
        assertFalse(assist.getSavedUserBean().isPresent());
        assertEquals(0, service.reads.get());
        assertEquals(0, assist.logouts.get());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    // ---------------------------------------------------------------------
    // what the session remembers
    // ---------------------------------------------------------------------

    @Test
    public void test_createUserBean_localUser_remembersTheTimeOfTheDocument() {
        assertEquals(Long.valueOf(700L), assist.createUserBean(localUser("alice", 700L)).getPasswordChangedAt());
    }

    @Test
    public void test_createUserBean_localUserWithoutField_remembersZero() {
        assertEquals(Long.valueOf(0L), assist.createUserBean(localUser("alice", null)).getPasswordChangedAt());
    }

    @Test
    public void test_createUserBean_configuredAdminUser_isCheckedLikeAnyLocalUser() {
        // the admin account is a document of the user index and logs in with its password
        assertEquals(Long.valueOf(0L), assist.createUserBean(localUser("admin", null)).getPasswordChangedAt());
    }

    // ---------------------------------------------------------------------
    // how often the user index is asked
    // ---------------------------------------------------------------------

    @Test
    public void test_lookup_onceAnInterval_perSession() {
        config.interval = 10;
        assist.session = assist.createUserBean(localUser("alice", null));

        assertTrue(assist.getSavedUserBean().isPresent());
        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(1, service.reads.get());

        assist.now += 9_000L;
        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(1, service.reads.get());

        assist.now += 2_000L;
        service.stamps.put("alice", 1000L);
        assertFalse(assist.getSavedUserBean().isPresent()); // the change shows at the next look
        assertEquals(2, service.reads.get());
    }

    @Test
    public void test_lookup_everyRequestWhenTheIntervalIsZero() {
        config.interval = 0;
        assist.session = assist.createUserBean(localUser("alice", null));

        assertTrue(assist.getSavedUserBean().isPresent());
        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(2, service.reads.get());
    }

    @Test
    public void test_lookup_eachSessionKeepsItsOwnTime() {
        assist.session = assist.createUserBean(localUser("alice", null));
        assertTrue(assist.getSavedUserBean().isPresent());
        assist.session = assist.createUserBean(localUser("alice", null));
        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(2, service.reads.get());
    }

    // ---------------------------------------------------------------------
    // acceptPasswordChange
    // ---------------------------------------------------------------------

    @Test
    public void test_acceptPasswordChange_keepsTheSessionThatChangedIt() {
        assist.session = assist.createUserBean(localUser("alice", null));
        assertTrue(assist.getSavedUserBean().isPresent());
        service.stamps.put("alice", 2000L);

        assist.acceptPasswordChange("alice", null, 2000L);

        assertEquals(Long.valueOf(2000L), assist.session.getPasswordChangedAt());
        assertEquals(1, assist.saved.get()); // stored again, so a replicated session notices
        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(0, assist.logouts.get());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    @Test
    public void test_acceptPasswordChange_leavesOtherSessionsToTheirNextLook() {
        // an administrator changes the password of bob; bob's session is not the one of the request
        assist.session = assist.createUserBean(localUser("admin", null));
        assist.acceptPasswordChange("bob", null, 3000L);
        assertEquals(Long.valueOf(0L), assist.session.getPasswordChangedAt()); // not the session of bob
        assertEquals(0, assist.saved.get());

        service.stamps.put("bob", 3000L);
        assist.session = assist.createUserBean(localUser("bob", null));
        assertFalse(assist.getSavedUserBean().isPresent());
    }

    @Test
    public void test_acceptPasswordChange_keepsAPreUpgradeSessionThatChangedIt() {
        assist.session = new FessUserBean(localUser("alice", null));
        assist.sessionCreated = 500L;
        service.stamps.put("alice", 2000L);

        assist.acceptPasswordChange("alice", null, 2000L);

        assertEquals(Long.valueOf(2000L), assist.session.getPasswordChangedAt());
        assertTrue(assist.getSavedUserBean().isPresent());
        assertEquals(0, assist.logouts.get());
        assertTrue(audit.sessionEnds.isEmpty());
    }

    @Test
    public void test_acceptPasswordChange_keepsAnUpToDateSessionThatChangedItAgain() {
        assist.session = assist.createUserBean(localUser("alice", 1000L));
        service.stamps.put("alice", 3000L);

        assist.acceptPasswordChange("alice", 1000L, 3000L);

        assertEquals(Long.valueOf(3000L), assist.session.getPasswordChangedAt());
        assertTrue(assist.getSavedUserBean().isPresent());
    }

    @Test
    public void test_acceptPasswordChange_doesNotKeepASessionThatWasAlreadyBehind() {
        // another change (2000) was made after this session was opened, and the session has not looked since
        assist.session = assist.createUserBean(localUser("alice", 1000L));
        service.stamps.put("alice", 3000L);

        assist.acceptPasswordChange("alice", 2000L, 3000L);

        assertEquals(Long.valueOf(1000L), assist.session.getPasswordChangedAt());
        assertEquals(0, assist.saved.get());
        assertFalse(assist.getSavedUserBean().isPresent());
    }

    @Test
    public void test_acceptPasswordChange_doesNotKeepABehindSessionOfAUserThatHadNoTime() {
        assist.session = assist.createUserBean(localUser("alice", null));
        service.stamps.put("alice", 3000L);

        assist.acceptPasswordChange("alice", 2000L, 3000L);

        assertEquals(Long.valueOf(0L), assist.session.getPasswordChangedAt());
        assertFalse(assist.getSavedUserBean().isPresent());
    }

    @Test
    public void test_acceptPasswordChange_withoutSession_doesNotFail() {
        assist.acceptPasswordChange("alice", null, 2000L);
        assertEquals(0, assist.saved.get());
    }

    // ---------------------------------------------------------------------
    // one record for one ended session, however many requests see it
    // ---------------------------------------------------------------------

    @Test
    public void test_endSession_secondRequestWithThePreLogoutBeanWritesNoRecord() {
        final FessUserBean bean = assist.createUserBean(localUser("alice", 500L));
        assist.session = bean;

        assist.endSession(bean, "password_changed");
        assist.endSession(bean, "password_changed"); // another request that read the bean before the logout

        assertEquals(1, assist.logouts.get());
        assertEquals(1, audit.sessionEnds.size());
    }

    @Test
    public void test_endSession_parallelRequestsWriteOneRecord() throws Exception {
        final FessUserBean bean = assist.createUserBean(localUser("alice", 500L));
        assist.session = bean;
        final int threads = 8;
        final java.util.concurrent.CyclicBarrier start = new java.util.concurrent.CyclicBarrier(threads);
        final java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(threads);
        try {
            final java.util.List<java.util.concurrent.Future<?>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    assist.endSession(bean, "password_changed");
                    return null;
                }));
            }
            for (final java.util.concurrent.Future<?> future : futures) {
                future.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, assist.logouts.get());
        assertEquals(1, audit.sessionEnds.size());
    }

    // ---------------------------------------------------------------------
    // a session opened with a password on password.invalid.admin.passwords
    // ---------------------------------------------------------------------

    @Test
    public void test_requirePasswordChange_marksTheSessionOfALocalUserWithAListedPassword() {
        assist.session = assist.createUserBean(localUser("admin", 500L));

        assertTrue(assist.requirePasswordChangeIfListed("admin"));

        assertTrue(assist.session.isPasswordChangeRequired());
        // stored again, so that the session store learns of it
        assertEquals(1, assist.saved.get());
    }

    @Test
    public void test_requirePasswordChange_leavesAPasswordThatIsNotListed() {
        assist.session = assist.createUserBean(localUser("admin", 500L));

        assertFalse(assist.requirePasswordChangeIfListed("Secret-1234"));

        assertFalse(assist.session.isPasswordChangeRequired());
        assertEquals(0, assist.saved.get());
    }

    @Test
    public void test_requirePasswordChange_isOffWhenNothingIsListed() {
        config.invalidAdminPasswords = "";
        assist.session = assist.createUserBean(localUser("admin", 500L));

        assertFalse(assist.requirePasswordChangeIfListed("admin"));

        assertFalse(assist.session.isPasswordChangeRequired());
    }

    @Test
    public void test_requirePasswordChange_leavesADirectoryOrSsoUser() {
        // the password the user logged in with is not the one Fess stores, so the change would not change it
        assist.session = assist.createUserBean(new LdapUser(new Hashtable<>(), "admin"));
        assertFalse(assist.requirePasswordChangeIfListed("admin"));
        assertFalse(assist.session.isPasswordChangeRequired());

        assist.session = assist.createUserBean(new SsoUser("admin"));
        assertFalse(assist.requirePasswordChangeIfListed("admin"));
        assertFalse(assist.session.isPasswordChangeRequired());
        assertEquals(0, assist.saved.get());
    }

    @Test
    public void test_requirePasswordChange_withoutASession() {
        assertFalse(assist.requirePasswordChangeIfListed("admin"));
    }

    @Test
    public void test_acceptRequiredPasswordChange_liftsTheMark() {
        assist.session = assist.createUserBean(localUser("admin", 500L));
        assist.session.setPasswordChangeRequired(true);

        assist.acceptRequiredPasswordChange();

        assertFalse(assist.session.isPasswordChangeRequired());
        assertEquals(1, assist.saved.get());
    }

    @Test
    public void test_acceptRequiredPasswordChange_leavesAnUnmarkedSession() {
        assist.session = assist.createUserBean(localUser("admin", 500L));

        assist.acceptRequiredPasswordChange();

        assertFalse(assist.session.isPasswordChangeRequired());
        assertEquals(0, assist.saved.get());
    }

    // ---------------------------------------------------------------------
    // Fakes
    // ---------------------------------------------------------------------

    private static User localUser(final String name, final Long passwordChangedAt) {
        final User user = new User();
        user.setName(name);
        user.setPasswordChangedAt(passwordChangedAt);
        return user;
    }

    private static class SsoUser implements FessUser {
        private static final long serialVersionUID = 1L;

        private final String name;

        SsoUser(final String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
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
    }

    /** A login assist whose session is a field, so that it needs no servlet container. */
    private static class SessionAssist extends FessLoginAssist {
        FessUserBean session;
        /** The creation time of the HTTP session, 0 when the test does not care. */
        long sessionCreated = 0L;
        final AtomicInteger logouts = new AtomicInteger();
        final AtomicInteger saved = new AtomicInteger();
        /** The clock of the assist, in epoch milliseconds. */
        long now = 1_000_000L;

        @Override
        protected OptionalThing<FessUserBean> getSessionUserBeanUnchecked() {
            return OptionalThing.ofNullable(session, () -> {
                throw new IllegalStateException("no session");
            });
        }

        @Override
        protected OptionalLong getSessionCreationTime() {
            return OptionalLong.of(sessionCreated);
        }

        @Override
        protected void saveSessionUserBean(final FessUserBean userBean) {
            saved.incrementAndGet();
        }

        @Override
        public void logout() {
            logouts.incrementAndGet();
            session = null;
        }

        @Override
        protected long currentTimeMillis() {
            return now;
        }

        @Override
        public FessUserBean createUserBean(final FessUser user) {
            return super.createUserBean(user);
        }
    }

    private static class StampService extends UserService {
        /** The time of the last password change that is stored now, by name; a user without an entry has 0. */
        final Map<String, Long> stamps = new HashMap<>();
        /** The names of the users whose document is gone. */
        final Set<String> deleted = new HashSet<>();
        /** The number of reads of a user document, which is one per due check. */
        final AtomicInteger reads = new AtomicInteger();
        RuntimeException failure;

        /** The roles and the groups of the documents that are stored now, by name (a user without an entry has none). */
        final Map<String, User> users = new HashMap<>();

        @Override
        public OptionalEntity<User> getUserByName(final String username) {
            reads.incrementAndGet();
            if (failure != null) {
                throw failure;
            }
            if (deleted.contains(username)) {
                return OptionalEntity.empty();
            }
            final boolean listed = users.containsKey(username);
            final User stored = listed ? users.get(username) : new User();
            stored.setName(username);
            if (stamps.containsKey(username)) {
                stored.setPasswordChangedAt(stamps.get(username));
            } else if (!listed) {
                stored.setPasswordChangedAt(0L);
            }
            return OptionalEntity.of(stored);
        }
    }

    private static class TestConfig extends FessConfig.SimpleImpl {
        private static final long serialVersionUID = 1L;

        int interval = 10;

        String invalidAdminPasswords = "admin";

        @Override
        public String getPasswordInvalidAdminPasswords() {
            return invalidAdminPasswords;
        }

        @Override
        public Integer getPasswordChangedCheckIntervalAsInteger() {
            return Integer.valueOf(interval);
        }
    }
}
