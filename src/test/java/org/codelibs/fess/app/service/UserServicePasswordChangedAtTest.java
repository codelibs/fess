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
package org.codelibs.fess.app.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.logging.log4j.Level;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.auth.AuthenticationManager;
import org.codelibs.fess.entity.FessUser;
import org.codelibs.fess.exception.FessUserNotFoundException;
import org.codelibs.fess.exception.LdapOperationException;
import org.codelibs.fess.exception.UserConflictException;
import org.codelibs.fess.helper.PasswordHashHelper;
import org.codelibs.fess.ldap.LdapManager;
import org.codelibs.fess.ldap.LdapUser;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.user.allcommon.EsAbstractEntity.RequestOptionCall;
import org.codelibs.fess.opensearch.user.cbean.UserCB;
import org.codelibs.fess.opensearch.user.exbhv.UserBhv;
import org.codelibs.fess.opensearch.user.exentity.User;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fesen.opensearch.action.index.IndexRequestBuilder;
import org.dbflute.bhv.readable.CBCall;
import org.dbflute.optional.OptionalEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

/**
 * Tests that {@link UserService} records when the password of a local user was changed, and tells
 * the login assist so that the session that changed it is kept.
 */
public class UserServicePasswordChangedAtTest extends UnitFessTestCase {

    private UserService userService;

    private final List<User> written = new ArrayList<>();

    private final List<String> accepted = new ArrayList<>();

    private final List<Long> previousTimes = new ArrayList<>();

    private final List<String> ldapChanged = new ArrayList<>();

    private User stored;

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        userService = new UserService();
        // store() removes the passkeys a new user would inherit; there is no passkey index here
        userService.passkeyService = new PasskeyService() {
            @Override
            public void deleteByUserName(final String userName) {
            }

            @Override
            public boolean isEnabled() {
                return false;
            }
        };
        stored = new User();
        stored.setName("alice");
        stored.setPassword("{bcrypt}old");
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                return OptionalEntity.of(stored);
            }

            @Override
            public void insert(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                written.add(entity);
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                written.add(entity);
            }
        };
        ComponentUtil.register(new PasswordHashHelper() {
            @Override
            public String encode(final String rawPassword) {
                return "{bcrypt}" + rawPassword;
            }

            @Override
            public boolean matches(final String rawPassword, final String storedPassword) {
                // the hash format is not part of the comparison, as with the real helper
                return storedPassword != null && storedPassword.replaceFirst("^\\{[^}]*\\}", "").equals(rawPassword);
            }
        }, "passwordHashHelper");
        ComponentUtil.register(new AuthenticationManager() {
            @Override
            public void insert(final User user) {
            }

            @Override
            public boolean changePassword(final String username, final String password) {
                ldapChanged.add(username);
                return true;
            }
        }, "authenticationManager");
        ComponentUtil.setFessLoginAssist(new FessLoginAssist() {
            @Override
            public void acceptPasswordChange(final String username, final Long previousChangedAt, final long changedAt) {
                previousTimes.add(previousChangedAt);
                accepted.add(username + "@" + changedAt);
            }
        });
    }

    @Override
    protected void tearDown(final TestInfo testInfo) throws Exception {
        ComponentUtil.setFessLoginAssist(null);
        super.tearDown(testInfo);
    }

    @Test
    public void test_changePassword_recordsTheTime() {
        final long before = System.currentTimeMillis();
        userService.changePassword("alice", "new-password");
        final long after = System.currentTimeMillis();

        assertEquals(1, written.size());
        assertEquals("{bcrypt}new-password", written.get(0).getPassword());
        final long changedAt = written.get(0).getPasswordChangedAt();
        assertTrue(changedAt >= before && changedAt <= after);
        assertEquals(List.of("alice@" + changedAt), accepted);
    }

    @Test
    public void test_changePassword_tellsTheTimeThatWasStoredBefore() {
        stored.setPasswordChangedAt(5L);

        userService.changePassword("alice", "new-password");

        assertEquals(List.of(5L), previousTimes);
    }

    @Test
    public void test_endOtherSessions_tellsTheTimeThatWasStoredBefore() {
        stored.setPasswordChangedAt(5L);

        userService.endOtherSessions("alice");

        assertEquals(List.of(5L), previousTimes);
    }

    @Test
    public void test_endOtherSessions_recordsTheTimeAndKeepsThePassword() {
        final long before = System.currentTimeMillis();
        userService.endOtherSessions("alice");
        final long after = System.currentTimeMillis();

        assertEquals(1, written.size());
        assertEquals("{bcrypt}old", written.get(0).getPassword());
        final long changedAt = written.get(0).getPasswordChangedAt();
        assertTrue(changedAt >= before && changedAt <= after);
        assertEquals(List.of("alice@" + changedAt), accepted);
    }

    @Test
    public void test_endOtherSessions_retriesAfterAConcurrentChangeAndKeepsTheNewPassword() {
        final int[] updates = { 0 };
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                // the second read sees the password another request has just changed
                final User u = new User();
                u.setName("alice");
                u.setPassword(updates[0] == 0 ? "{bcrypt}old" : "{bcrypt}changed");
                return OptionalEntity.of(u);
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                if (updates[0]++ == 0) {
                    throw new RuntimeException("type=version_conflict_engine_exception");
                }
                written.add(entity);
            }
        };

        userService.endOtherSessions("alice");

        assertEquals(2, updates[0]);
        assertEquals(1, written.size());
        assertEquals("{bcrypt}changed", written.get(0).getPassword());
        assertEquals(1, accepted.size());
    }

    @Test
    public void test_endOtherSessions_givesUpAfterRepeatedConflicts() {
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                return OptionalEntity.of(stored);
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                throw new RuntimeException("type=version_conflict_engine_exception");
            }
        };

        try {
            userService.endOtherSessions("alice");
            fail();
        } catch (final UserConflictException e) {
            // expected
        }
        assertTrue(written.isEmpty());
        assertTrue(accepted.isEmpty());
    }

    private static User versioned(final String name, final String password) {
        final User u = new User();
        u.setName(name);
        u.setPassword(password);
        u.asDocMeta().seqNo(5L).primaryTerm(1L);
        return u;
    }

    @Test
    public void test_changePassword_retriesAfterAConcurrentChange() {
        final int[] updates = { 0 };
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                return OptionalEntity.of(versioned("alice", "{bcrypt}old"));
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                if (updates[0]++ == 0) {
                    throw new RuntimeException("type=version_conflict_engine_exception");
                }
                written.add(entity);
            }
        };

        userService.changePassword("alice", "new-password");

        assertEquals(2, updates[0]);
        assertEquals(1, written.size());
        assertEquals("{bcrypt}new-password", written.get(0).getPassword());
        assertEquals(1, accepted.size());
    }

    @Test
    public void test_changePassword_withCurrentPassword_changesWhenItStillMatches() {
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                return OptionalEntity.of(versioned("alice", "{bcrypt}old"));
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                written.add(entity);
            }
        };

        userService.changePassword("alice", "old", "new-password");

        assertEquals(List.of("alice"), ldapChanged);
        assertEquals(1, written.size());
        assertEquals("{bcrypt}new-password", written.get(0).getPassword());
        assertEquals(1, accepted.size());
    }

    @Test
    public void test_changePassword_withCurrentPassword_staleIsRefusedBeforeLdapAndNothingIsWritten() {
        // the stored password was changed after the caller verified "old"
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                return OptionalEntity.of(versioned("alice", "{bcrypt}changed"));
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                written.add(entity);
            }
        };

        try {
            userService.changePassword("alice", "old", "new-password");
            fail();
        } catch (final UserConflictException e) {
            assertFalse(e.getMessage().contains("old"), e.getMessage());
            assertFalse(e.getMessage().contains("new-password"), e.getMessage());
        }
        assertTrue(ldapChanged.isEmpty());
        assertTrue(written.isEmpty());
        assertTrue(accepted.isEmpty());
    }

    @Test
    public void test_changePassword_withCurrentPassword_staleFoundInTheLoopIsRefusedAndNothingIsWritten() {
        // another request changes the password after the first read (the one before the external change)
        // and the write of this request loses the race: the retry re-reads the changed user
        final int[] reads = { 0 };
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                return OptionalEntity.of(versioned("alice", reads[0]++ < 2 ? "{bcrypt}old" : "{bcrypt}changed"));
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                if (written.isEmpty() && reads[0] == 2) {
                    throw new RuntimeException("type=version_conflict_engine_exception");
                }
                written.add(entity);
            }
        };

        try {
            userService.changePassword("alice", "old", "new-password");
            fail();
        } catch (final UserConflictException e) {
            // expected
        }
        assertEquals(3, reads[0]);
        assertTrue(written.isEmpty());
        assertTrue(accepted.isEmpty());
        // the external change is not undone: that is the documented gap between the two writes
        assertEquals(List.of("alice"), ldapChanged);
    }

    @Test
    public void test_changePassword_withCurrentPassword_retryAfterAnUnrelatedChangeSucceeds() {
        // the document is bumped between the read and the write, but the password is still the one that was
        // verified (only its hash format differs): the change goes through
        final int[] reads = { 0 };
        final int[] updates = { 0 };
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                return OptionalEntity.of(versioned("alice", reads[0]++ < 2 ? "{bcrypt}old" : "{bcrypt-rehashed}old"));
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                if (updates[0]++ == 0) {
                    throw new RuntimeException("type=version_conflict_engine_exception");
                }
                written.add(entity);
            }
        };

        userService.changePassword("alice", "old", "new-password");

        assertEquals(2, updates[0]);
        assertEquals(1, written.size());
        assertEquals("{bcrypt}new-password", written.get(0).getPassword());
        assertEquals(1, accepted.size());
    }

    @Test
    public void test_changePassword_withCurrentPassword_userNotFound() {
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                return OptionalEntity.empty();
            }
        };

        try {
            userService.changePassword("alice", "old", "new-password");
            fail();
        } catch (final org.codelibs.fess.exception.FessUserNotFoundException e) {
            // expected
        }
        assertTrue(written.isEmpty());
    }

    @Test
    public void test_changePassword_givesUpAfterRepeatedConflicts() {
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                return OptionalEntity.of(versioned("alice", "{bcrypt}old"));
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                throw new RuntimeException("type=version_conflict_engine_exception");
            }
        };

        try {
            userService.changePassword("alice", "new-password");
            fail();
        } catch (final UserConflictException e) {
            // expected
        }
        assertTrue(written.isEmpty());
        assertTrue(accepted.isEmpty());
    }

    @Test
    public void test_store_ofAReadUser_isConditionalAndRefusedWhenTheUserChanged() {
        final List<String> calls = new ArrayList<>();
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectByPK(final String id) {
                return OptionalEntity.of(versioned("alice", "{bcrypt}old"));
            }

            @Override
            public void insert(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                calls.add("insert");
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                calls.add("update");
                throw new RuntimeException("type=version_conflict_engine_exception");
            }
        };
        final User edited = versioned("alice", "{bcrypt}old");
        edited.setId("YWxpY2U");

        try {
            userService.store(edited);
            fail();
        } catch (final UserConflictException e) {
            // expected
        }
        assertEquals(List.of("update"), calls);
        assertTrue(accepted.isEmpty());
    }

    @Test
    public void test_store_ofAReadUser_writesWithTheUpdate() {
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectByPK(final String id) {
                return OptionalEntity.of(versioned("alice", "{bcrypt}old"));
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                written.add(entity);
            }
        };
        final User edited = versioned("alice", "{bcrypt}old");
        edited.setId("YWxpY2U");

        userService.store(edited);

        assertEquals(1, written.size());
    }

    @Test
    public void test_store_ofANewUser_isNotConditional() {
        final List<String> calls = new ArrayList<>();
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectByPK(final String id) {
                return OptionalEntity.empty();
            }

            @Override
            public void insert(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                calls.add("insert");
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                calls.add("update");
            }
        };
        final User created = new User();
        created.setName("carol");
        created.setId("Y2Fyb2w");

        userService.store(created);

        assertEquals(List.of("insert"), calls);
    }

    @Test
    public void test_endOtherSessions_neverGoesBackwards() {
        final long future = System.currentTimeMillis() + 3_600_000L;
        stored.setPasswordChangedAt(future);

        userService.endOtherSessions("alice");

        assertEquals(Long.valueOf(future + 1), written.get(0).getPasswordChangedAt());
    }

    @Test
    public void test_endOtherSessions_unknownUser_changesNothing() {
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                return OptionalEntity.empty();
            }
        };

        userService.endOtherSessions("nobody");

        assertTrue(written.isEmpty());
        assertTrue(accepted.isEmpty());
    }

    @Test
    public void test_changePassword_neverGoesBackwards() {
        // a node whose clock is behind must still produce a time later than the one it replaces
        final long future = System.currentTimeMillis() + 3_600_000L;
        stored.setPasswordChangedAt(future);

        userService.changePassword("alice", "new-password");

        assertEquals(Long.valueOf(future + 1), written.get(0).getPasswordChangedAt());
    }

    @Test
    public void test_store_withNewPassword_recordsTheTime() {
        final User user = new User();
        user.setName("alice");
        user.setPassword("{bcrypt}typed");
        user.setOriginalPassword("typed");
        user.setPasswordChangedAt(5L);

        userService.store(user);

        assertEquals(1, written.size());
        final long changedAt = written.get(0).getPasswordChangedAt();
        assertTrue(changedAt > 5L);
        assertEquals(List.of("alice@" + changedAt), accepted);
    }

    private void installReadUserStore() {
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectByPK(final String id) {
                return OptionalEntity.of(versioned("alice", "{bcrypt}old"));
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                written.add(entity);
            }
        };
    }

    @Test
    public void test_changePassword_ofTheUserHimself_keepsThePasskeys() {
        final List<String> removed = new ArrayList<>();
        userService.passkeyService = new PasskeyService() {
            @Override
            public void deleteByUserName(final String userName) {
                removed.add(userName);
            }
        };

        userService.changePassword("alice", "new-password");
        userService.changePassword("alice", "new-password", "newer-password");

        assertEquals(2, written.size());
        assertTrue(removed.isEmpty());
    }

    @Test
    public void test_store_ofAReadUserWithNewPassword_removesThePasskeys() {
        final List<String> removed = new ArrayList<>();
        userService.passkeyService = new PasskeyService() {
            @Override
            public void deleteByUserName(final String userName) {
                removed.add(userName);
            }

            @Override
            public boolean isEnabled() {
                return false;
            }
        };
        final User user = versioned("alice", "{bcrypt}typed");
        user.setId("YWxpY2U");
        user.setOriginalPassword("typed");
        installReadUserStore();

        userService.store(user);

        assertEquals(List.of("alice"), removed);
        assertEquals(1, written.size());
    }

    @Test
    public void test_store_ofAReadUserWithoutNewPassword_keepsThePasskeys() {
        final List<String> removed = new ArrayList<>();
        userService.passkeyService = new PasskeyService() {
            @Override
            public void deleteByUserName(final String userName) {
                removed.add(userName);
            }
        };
        final User user = versioned("alice", "{bcrypt}old");
        user.setId("YWxpY2U");
        installReadUserStore();

        userService.store(user);

        assertEquals(1, written.size());
        assertTrue(removed.isEmpty());
    }

    @Test
    public void test_store_withoutNewPassword_keepsTheTime() {
        final User user = new User();
        user.setName("alice");
        user.setPassword("{bcrypt}old");
        user.setPasswordChangedAt(5L);

        userService.store(user);

        assertEquals(Long.valueOf(5L), written.get(0).getPasswordChangedAt());
        assertTrue(accepted.isEmpty());
    }

    /** Stores the user read as alice under the given name, and returns what was written. */
    private User storeReadUserAs(final String name, final String newPassword) {
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectByPK(final String id) {
                return OptionalEntity.of(versioned("alice", "{bcrypt}old"));
            }

            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                return OptionalEntity.empty(); // nobody holds the new name
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                written.add(entity);
            }
        };
        final User edited = versioned(name, "{bcrypt}old");
        edited.setId("YWxpY2U");
        edited.setPasswordChangedAt(5L);
        edited.setOriginalPassword(newPassword);

        userService.store(edited);

        assertEquals(1, written.size());
        return written.get(0);
    }

    @Test
    public void test_store_ofARenamedUser_movesTheTime() {
        final long before = System.currentTimeMillis();

        final User renamed = storeReadUserAs("alicia", null);

        assertTrue(renamed.getPasswordChangedAt() >= before);
        assertTrue(accepted.isEmpty()); // no login session is kept by a rename
    }

    @Test
    public void test_store_ofARenamedUserWithANewPassword_recordsALaterTime() {
        final User renamed = storeReadUserAs("alicia", "typed");

        assertEquals(List.of("alicia@" + renamed.getPasswordChangedAt()), accepted);
        assertEquals(List.of(5L), previousTimes);
        assertTrue(renamed.getPasswordChangedAt() > 5L);
    }

    @Test
    public void test_store_ofAReadUserThatKeepsItsName_keepsTheTime() {
        assertEquals(Long.valueOf(5L), storeReadUserAs("alice", null).getPasswordChangedAt());
    }

    /**
     * Sets a new password on the user read as alice, and returns what happened in order: each write with the
     * change time it carried, and the removal of the passkeys.
     */
    private List<String> resetPasswordOfReadUser(final boolean passkeysEnabled) {
        final List<String> events = new ArrayList<>();
        final Long[] storedTime = { null };
        userService.passkeyService = new PasskeyService() {
            @Override
            public void deleteByUserName(final String userName) {
                events.add("removePasskeys");
            }

            @Override
            public boolean isEnabled() {
                return passkeysEnabled;
            }
        };
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectByPK(final String id) {
                return OptionalEntity.of(versioned("alice", "{bcrypt}old"));
            }

            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                final User current = versioned("alice", "{bcrypt}typed");
                current.setPasswordChangedAt(storedTime[0]);
                return OptionalEntity.of(current);
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                storedTime[0] = entity.getPasswordChangedAt();
                events.add("write@" + storedTime[0]);
            }
        };
        final User edited = versioned("alice", "{bcrypt}typed");
        edited.setId("YWxpY2U");
        edited.setOriginalPassword("typed");

        userService.store(edited);

        return events;
    }

    @Test
    public void test_store_ofAPasswordReset_movesTheTimeAgainAfterRemovingThePasskeys() {
        final List<String> events = resetPasswordOfReadUser(true);

        assertEquals(3, events.size());
        assertEquals("removePasskeys", events.get(1));
        final long first = Long.parseLong(events.get(0).substring("write@".length()));
        final long second = Long.parseLong(events.get(2).substring("write@".length()));
        assertTrue(second > first);
        // the session that made the reset, when it is the user's own, stays
        assertEquals(List.of("alice@" + first, "alice@" + second), accepted);
        assertEquals(Arrays.asList(null, first), previousTimes);
    }

    @Test
    public void test_store_ofAPasswordReset_writesOnceWhenPasskeysAreDisabled() {
        final List<String> events = resetPasswordOfReadUser(false);

        assertEquals(2, events.size());
        assertEquals("removePasskeys", events.get(1));
    }

    @Test
    public void test_store_withoutNewPassword_onUserWithoutTime_stillHasNone() {
        final User user = new User();
        user.setName("alice");
        user.setPassword("{bcrypt}old");

        userService.store(user);

        assertNull(written.get(0).getPasswordChangedAt());
        assertTrue(accepted.isEmpty());
    }

    @Test
    public void test_updateStoredPasswordHash_keepsTheTime() {
        stored.setPasswordChangedAt(7L);
        stored.setPassword("{sha256}legacy");

        assertTrue(userService.updateStoredPasswordHash("alice", "{sha256}legacy", "{bcrypt}rehashed"));

        assertEquals(Long.valueOf(7L), written.get(0).getPasswordChangedAt());
        assertTrue(accepted.isEmpty());
    }

    @Test
    public void test_changePassword_outsideARequest_stillSucceeds() {
        final AtomicReference<RuntimeException> thrown = new AtomicReference<>();
        ComponentUtil.setFessLoginAssist(new FessLoginAssist() {
            @Override
            public void acceptPasswordChange(final String username, final Long previousChangedAt, final long changedAt) {
                final RuntimeException e = new IllegalStateException("no request");
                thrown.set(e);
                throw e;
            }
        });

        userService.changePassword("alice", "new-password");

        assertNotNull(thrown.get());
        assertEquals(1, written.size());
    }

    // ---- changeOwnPassword ----

    private List<String> registerDirectory(final boolean changes) {
        final List<String> directory = new ArrayList<>();
        ComponentUtil.register(new LdapManager() {
            @Override
            public boolean changePassword(final String username, final String password) {
                directory.add(username + ":" + password);
                return changes;
            }
        }, "ldapManager");
        return directory;
    }

    private static LdapUser directoryUser(final String name) {
        return new LdapUser(name, false, new String[0], FessUser.PermissionState.RESOLVED);
    }

    /** Lets Fess change passwords in the directory ({@code ldap.admin.enabled}); tearDown restores the configuration. */
    private static void enableLdapAdmin() {
        final FessConfig config = ComponentUtil.getFessConfig();
        ComponentUtil.setFessConfig((FessConfig) java.lang.reflect.Proxy.newProxyInstance(FessConfig.class.getClassLoader(),
                new Class<?>[] { FessConfig.class }, (proxy, method, args) -> {
                    if ("isLdapAdminEnabled".equals(method.getName())) {
                        return true;
                    }
                    try {
                        return method.invoke(config, args);
                    } catch (final java.lang.reflect.InvocationTargetException e) {
                        throw e.getCause();
                    }
                }));
    }

    private void removeLocalUser() {
        userService.userBhv = new UserBhv() {
            @Override
            public OptionalEntity<User> selectEntity(final CBCall<UserCB> cbLambda) {
                return OptionalEntity.empty();
            }

            @Override
            public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
                written.add(entity);
            }
        };
    }

    @Test
    public void test_changeOwnPassword_directoryUser_withoutLdapAdmin_isRefusedAndChangesNothing() {
        // ldap.admin.enabled off (the default): the directory cannot be changed, and the local alice is not the
        // directory session's to change, so nothing is
        assertFalse(ComponentUtil.getFessConfig().isLdapAdminEnabled("alice"));
        final List<String> directory = registerDirectory(true);

        try {
            userService.changeOwnPassword(directoryUser("alice"), null, "new-password");
            fail();
        } catch (final LdapOperationException e) {
            // expected
        }

        assertTrue(directory.isEmpty());
        assertTrue(ldapChanged.isEmpty());
        assertTrue(written.isEmpty());
        assertEquals("{bcrypt}old", stored.getPassword());
        assertTrue(accepted.isEmpty());
    }

    @Test
    public void test_changeOwnPassword_directoryUser_withLdapAdmin_goesThroughTheAuthenticationChain() {
        // the directory is changed by the chain, and the local user of the same name follows ldap.admin.sync.password
        // as it always has
        enableLdapAdmin();
        final List<String> directory = registerDirectory(true);

        userService.changeOwnPassword(directoryUser("alice"), null, "new-password");

        assertTrue(directory.isEmpty());
        assertEquals(List.of("alice"), ldapChanged);
        assertEquals(1, written.size());
        assertEquals("{bcrypt}new-password", written.get(0).getPassword());
    }

    @Test
    public void test_changeOwnPassword_directoryUserWithoutALocalUser_changesTheDirectory() {
        // no local user follows the directory: the change is not reported as a user that is not found
        enableLdapAdmin();
        removeLocalUser();
        final List<String> directory = registerDirectory(true);

        userService.changeOwnPassword(directoryUser("alice"), null, "new-password");

        assertEquals(List.of("alice:new-password"), directory);
        assertTrue(ldapChanged.isEmpty());
        assertTrue(written.isEmpty());
    }

    @Test
    public void test_changeOwnPassword_directoryUserWithoutALocalUser_whenTheDirectoryDoesNotChangeIt_fails() {
        enableLdapAdmin();
        removeLocalUser();
        final List<String> directory = registerDirectory(false);

        try {
            userService.changeOwnPassword(directoryUser("alice"), null, "new-password");
            fail();
        } catch (final LdapOperationException e) {
            // expected
        }

        assertEquals(1, directory.size());
        assertTrue(written.isEmpty());
    }

    @Test
    public void test_changeOwnPassword_localUser_changesTheStoredPassword() {
        final List<String> directory = registerDirectory(true);
        final User local = new User();
        local.setName("alice");

        userService.changeOwnPassword(local, "old", "new-password");

        assertTrue(directory.isEmpty());
        assertEquals(List.of("alice"), ldapChanged);
        assertEquals(1, written.size());
        assertEquals("{bcrypt}new-password", written.get(0).getPassword());
    }

    // ---- a name with a line break in logs and messages ----

    @Test
    public void test_changePassword_lineBreakInTheName_isReplacedInTheWarning() {
        ComponentUtil.register(new AuthenticationManager() {
            @Override
            public boolean changePassword(final String username, final String password) {
                ldapChanged.add(username);
                return false;
            }
        }, "authenticationManager");
        final LogCapturingAppender appender = LogCapturingAppender.attach(UserService.class);
        try {
            userService.changePassword("al\nice", "new-password");

            assertEquals(List.of("Password change not applied by authentication manager: username=al?ice"),
                    appender.eventsOnThisThreadAt(Level.WARN).stream().map(e -> e.getMessage().getFormattedMessage()).toList());
        } finally {
            appender.detach();
        }
        // the name itself is passed on as it is
        assertEquals(List.of("al\nice"), ldapChanged);
    }

    @Test
    public void test_changePassword_lineBreakInTheName_isReplacedInTheExceptionMessage() {
        removeLocalUser();

        try {
            userService.changePassword("al\nice", "new-password");
            fail();
        } catch (final FessUserNotFoundException e) {
            assertEquals("User is not found: al?ice", e.getMessage());
        }
    }
}
