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
package org.codelibs.fess.api.v2.handlers;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.apache.logging.log4j.Level;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class LoginRateLimiterTest extends UnitFessTestCase {

    // ── lockOut() reports whether it armed a NEW lockout ────────────────────────

    @Test
    public void test_lockOut_returnsTrueOnlyWhenArmingANewLockout() {
        // Callers invoke lockOut() on EVERY refused request, so they need a way to tell the
        // moment a lockout is armed from the stream of refusals that follow it — otherwise a
        // per-refusal WARN lets a client locked out of the endpoint generate unbounded log
        // volume. The decision is taken inside the same synchronized block that stamps the
        // deadline, so it cannot race.
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);

        assertTrue(rl.lockOut(LoginRateLimiter.Scope.IP, "198.51.100.1", 900), "the first call must arm a new lockout");
        assertFalse(rl.lockOut(LoginRateLimiter.Scope.IP, "198.51.100.1", 900), "a call during an active lockout must be a no-op");

        // Still inside the window: every retry is a no-op, never a fresh lockout.
        now[0] += 450_000L;
        assertFalse(rl.lockOut(LoginRateLimiter.Scope.IP, "198.51.100.1", 900), "a mid-window retry must not arm a lockout");

        // Past the deadline the bucket is free again, so the next call arms a genuinely new one.
        now[0] += 451_000L;
        assertTrue(rl.lockOut(LoginRateLimiter.Scope.IP, "198.51.100.1", 900), "a lockout armed after the previous one elapsed is new");
    }

    @Test
    public void test_lockOut_returnsFalseWhenTheCallIsIgnored() {
        // The guard clauses make lockOut() a no-op; they must report "nothing armed" rather
        // than claiming a lockout the limiter never stamped.
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        assertFalse(rl.lockOut(LoginRateLimiter.Scope.USER, "alice", 0), "lockoutSeconds=0 disables the lockout");
        assertFalse(rl.lockOut(LoginRateLimiter.Scope.USER, "alice", -1), "a negative lockoutSeconds disables the lockout");
        assertFalse(rl.lockOut(LoginRateLimiter.Scope.USER, null, 900), "a null key cannot be locked out");
        assertFalse(rl.lockOut(LoginRateLimiter.Scope.USER, "", 900), "an empty key cannot be locked out");
        // None of the above may have armed anything.
        assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "alice", 5, 60), "no lockout must have been stamped for alice");
    }

    // ── MJ-4 / M-4: memory cap ──────────────────────────────────────────────────

    @Test
    public void test_memoryCap_evictsIdleEntries() {
        // Eviction policy picks an idle entry (no recent hits, no active lockout). The
        // implementation uses DEFAULT_IDLE_WINDOW_SECONDS (300s = 5min) as the idle threshold,
        // so we advance the clock past that bound before the cap-triggering insert.
        final long[] now = { 1_000_000L };
        final int cap = 100;
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0], cap);
        for (int i = 0; i < cap; i++) {
            rl.allow(LoginRateLimiter.Scope.USER, "user" + i, 5, 60);
        }
        // Age all entries past the 5-minute idle bound so they are evictable.
        now[0] += 6L * 60L * 1_000L;
        // Add one more entry beyond cap — an idle entry must be evicted.
        rl.allow(LoginRateLimiter.Scope.USER, "extra", 5, 60);
        // The first-inserted key (user0, oldest) should have been evicted. Re-inserting it
        // creates a fresh bucket; subsequent allow() against the recycled key must succeed.
        assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "user0", 5, 60),
                "after idle-eviction, a fresh insert under a recycled key must succeed");
    }

    @Test
    public void test_memoryCap_doesNotEvictLockedOutEntries() {
        // M-4: an attacker MUST NOT be able to pump bogus usernames to overflow the map
        // and silently release a victim's lockout. Fill the map with locked-out entries
        // up to cap, then try to add one more — assert no locked entry is released.
        final long[] now = { 1_000_000L };
        final int cap = 50;
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0], cap);
        // Lock out cap distinct victim users.
        for (int i = 0; i < cap; i++) {
            rl.lockOut(LoginRateLimiter.Scope.USER, "victim" + i, 900);
        }
        // Verify all are locked.
        for (int i = 0; i < cap; i++) {
            assertFalse(rl.allow(LoginRateLimiter.Scope.USER, "victim" + i, 5, 60), "victim" + i + " should be locked out");
        }
        // Attacker triggers a new entry insertion (lockOut() also inserts). The map may grow
        // by one (best-effort cap) but NO locked-out entry may be evicted.
        rl.lockOut(LoginRateLimiter.Scope.USER, "attacker_noise", 900);
        for (int i = 0; i < cap; i++) {
            assertFalse(rl.allow(LoginRateLimiter.Scope.USER, "victim" + i, 5, 60),
                    "victim" + i + " lockout must be preserved across cap-pressure inserts");
        }
    }

    @Test
    public void test_memoryCap_examinesABoundedNumberOfEntriesPerInsert() throws Exception {
        // One more busy entry than an insert examines, followed by an idle one.
        final int busy = LoginRateLimiter.EVICTION_SCAN_LIMIT + 1;
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L, busy + 1);
        for (int i = 0; i < busy; i++) {
            rl.allow(LoginRateLimiter.Scope.USER, "busy" + i, 1, 60);
        }
        rl.allow(LoginRateLimiter.Scope.USER, "idle", 1, 60);
        rl.release(LoginRateLimiter.Scope.USER, "idle");

        rl.allow(LoginRateLimiter.Scope.USER, "new1", 1, 60);
        assertTrue(hasEntry(rl, "USER:idle"), "the first insert must stop before it reaches the idle entry");
        assertEquals(busy + 2, entryCount(rl));

        rl.allow(LoginRateLimiter.Scope.USER, "new2", 1, 60);
        assertFalse(hasEntry(rl, "USER:idle"), "the next insert must continue behind the entries examined before");
        assertEquals(busy + 2, entryCount(rl));

        for (int i = 0; i < busy; i++) {
            assertFalse(rl.allow(LoginRateLimiter.Scope.USER, "busy" + i, 1, 60), "busy" + i + " must keep its earlier hit");
        }
    }

    @Test
    public void test_memoryCap_keepsLockoutsOfEntriesExaminedMoreThanOnce() throws Exception {
        final int cap = LoginRateLimiter.EVICTION_SCAN_LIMIT * 2;
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L, cap);
        for (int i = 0; i < cap; i++) {
            rl.lockOut(LoginRateLimiter.Scope.USER, "locked" + i, 900);
        }
        for (int i = 0; i < 5; i++) {
            rl.allow(LoginRateLimiter.Scope.USER, "new" + i, 5, 60);
        }

        assertEquals(cap + 5, entryCount(rl));
        for (int i = 0; i < cap; i++) {
            assertFalse(rl.allow(LoginRateLimiter.Scope.USER, "locked" + i, 5, 60), "locked" + i + " must stay locked out");
        }
    }

    @Test
    public void test_memoryCap_warnsAgainOnceTheSweepHasShrunkTheMap() {
        final long[] now = { 1_000_000L };
        final int cap = 10;
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0], cap);
        final LogCapturingAppender capture = LogCapturingAppender.attach(LoginRateLimiter.class);
        try {
            for (int i = 0; i < cap + 2; i++) {
                rl.allow(LoginRateLimiter.Scope.USER, "first" + i, 5, 60);
            }
            rl.sweep(); // removes nothing: every entry has a recent hit
            rl.allow(LoginRateLimiter.Scope.USER, "still-full", 5, 60);
            assertEquals(1, capture.messagesOnThisThreadAt(Level.WARN).size(), "one WARN while the map stays full");

            now[0] += 6L * 60L * 1_000L;
            rl.sweep();
            for (int i = 0; i < cap + 2; i++) {
                rl.allow(LoginRateLimiter.Scope.USER, "second" + i, 5, 60);
            }
            assertEquals(2, capture.messagesOnThisThreadAt(Level.WARN).size(), "the next time the cap is reached must be reported");
        } finally {
            capture.detach();
        }
    }

    private static boolean hasEntry(final LoginRateLimiter rl, final String mapKey) throws Exception {
        final java.lang.reflect.Field field = LoginRateLimiter.class.getDeclaredField("entries");
        field.setAccessible(true);
        final java.util.Map<?, ?> entries = (java.util.Map<?, ?>) field.get(rl);
        synchronized (entries) {
            return entries.containsKey(mapKey);
        }
    }

    // ── sweep() reclaims entries that were used once and abandoned ──────────────

    @SuppressWarnings("unchecked")
    private static int entryCount(final LoginRateLimiter rl) throws Exception {
        final java.lang.reflect.Field field = LoginRateLimiter.class.getDeclaredField("entries");
        field.setAccessible(true);
        final java.util.Map<String, ?> entries = (java.util.Map<String, ?>) field.get(rl);
        synchronized (entries) {
            return entries.size();
        }
    }

    @Test
    public void test_sweep_removesEntriesWhoseHitsAreAllStale() throws Exception {
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        for (int i = 0; i < 10; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "user" + i, 5, 60));
        }
        assertEquals(10, entryCount(rl));

        now[0] += 6L * 60L * 1_000L;
        rl.sweep();

        assertEquals(0, entryCount(rl));
    }

    @Test
    public void test_sweep_keepsLockedOutEntries() throws Exception {
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        rl.allow(LoginRateLimiter.Scope.USER, "locked", 5, 60);
        rl.lockOut(LoginRateLimiter.Scope.USER, "locked", 900);
        rl.allow(LoginRateLimiter.Scope.USER, "idle", 5, 60);

        now[0] += 6L * 60L * 1_000L;
        rl.sweep();

        assertEquals(1, entryCount(rl));
        assertFalse(rl.allow(LoginRateLimiter.Scope.USER, "locked", 5, 60), "the lockout must survive the sweep");
    }

    @Test
    public void test_sweep_keepsEntriesWithARecentHit() throws Exception {
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        for (int i = 0; i < 10; i++) {
            rl.allow(LoginRateLimiter.Scope.USER, "user" + i, 5, 60);
        }

        now[0] += 30_000L;
        rl.sweep();

        assertEquals(10, entryCount(rl));
        // the recorded hit is still counted
        for (int i = 0; i < 4; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "user0", 5, 60));
        }
        assertFalse(rl.allow(LoginRateLimiter.Scope.USER, "user0", 5, 60));
    }

    // ── sweep interval and idle window come from the configuration ──────────────

    private static LoginRateLimiter initWith(final long[] now, final Supplier<Integer> idleWindowSeconds,
            final Integer sweepIntervalSeconds) {
        final FessConfig original = ComponentUtil.getFessConfig();
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getThemeApiLoginRateLimitMaxEntriesAsInteger() {
                return 100;
            }

            @Override
            public Integer getThemeApiLoginRateLimitSweepIntervalSecondsAsInteger() {
                return sweepIntervalSeconds;
            }

            @Override
            public Integer getThemeApiLoginRateLimitIdleWindowSecondsAsInteger() {
                return idleWindowSeconds.get();
            }
        });
        try {
            final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
            rl.init();
            rl.destroy();
            return rl;
        } finally {
            ComponentUtil.setFessConfig(original);
        }
    }

    private int entriesAfterSweep(final Integer idleWindowSeconds, final long ageSeconds) throws Exception {
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = initWith(now, () -> idleWindowSeconds, 3600);
        rl.allow(LoginRateLimiter.Scope.USER, "user", 5, 60);
        now[0] += ageSeconds * 1_000L;
        rl.sweep();
        return entryCount(rl);
    }

    private static int sweepIntervalSeconds(final LoginRateLimiter rl) throws Exception {
        final java.lang.reflect.Field field = LoginRateLimiter.class.getDeclaredField("sweepIntervalSeconds");
        field.setAccessible(true);
        return field.getInt(rl);
    }

    @Test
    public void test_init_appliesTheConfiguredSweepInterval() throws Exception {
        final long[] now = { 1_000_000L };
        assertEquals(3600, sweepIntervalSeconds(initWith(now, () -> 300, 3600)));
        for (final Integer value : new Integer[] { null, 0, -1 }) {
            assertEquals(300, sweepIntervalSeconds(initWith(now, () -> 300, value)), "value=" + value);
        }
    }

    @Test
    public void test_init_keepsAValidSettingWhenTheOtherIsNotANumber() throws Exception {
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = initWith(now, () -> Integer.valueOf("abc"), 3600);
        assertEquals(3600, sweepIntervalSeconds(rl));
    }

    @Test
    public void test_init_appliesTheConfiguredIdleWindow() throws Exception {
        assertEquals(1, entriesAfterSweep(600, 599));
        assertEquals(0, entriesAfterSweep(600, 601));
    }

    @Test
    public void test_init_doesNotLetTheIdleWindowDropBelowTheLimitWindow() throws Exception {
        assertEquals(1, entriesAfterSweep(1, 59));
        assertEquals(0, entriesAfterSweep(1, 61));
    }

    @Test
    public void test_init_keepsTheDefaultIdleWindowForAnUnusableValue() throws Exception {
        for (final Integer value : new Integer[] { null, 0, -1 }) {
            assertEquals(1, entriesAfterSweep(value, 299), "value=" + value);
            assertEquals(0, entriesAfterSweep(value, 301), "value=" + value);
        }
    }

    // ── MJ-5: clear() removes the bucket ────────────────────────────────────────

    @Test
    public void test_clear_resetsLockedOutBucket() {
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        // Saturate and lock the USER bucket.
        for (int i = 0; i < 5; i++) {
            rl.allow(LoginRateLimiter.Scope.USER, "alice", 5, 60);
        }
        rl.lockOut(LoginRateLimiter.Scope.USER, "alice", 900);
        assertFalse(rl.allow(LoginRateLimiter.Scope.USER, "alice", 5, 60), "should be locked out");

        // clear() removes the entry — the next allow() should succeed.
        rl.clear(LoginRateLimiter.Scope.USER, "alice");
        assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "alice", 5, 60), "after clear(), next allow() must succeed (lockout cleared)");
    }

    @Test
    public void test_clear_onEmptyKey_isNoop() {
        // clear() with null/empty key must not throw.
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        rl.clear(LoginRateLimiter.Scope.USER, null);
        rl.clear(LoginRateLimiter.Scope.USER, "");
        // no exception = pass
    }

    // ── release(): gives back exactly the caller's own slot ─────────────────────

    @Test
    public void test_release_freesExactlyOneSlot() {
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        for (int i = 0; i < 5; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "198.51.100.1", 5, 60));
        }
        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, "198.51.100.1", 5, 60), "the bucket is full");

        rl.release(LoginRateLimiter.Scope.IP, "198.51.100.1");

        assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "198.51.100.1", 5, 60), "one slot must have been given back");
        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, "198.51.100.1", 5, 60),
                "release() must free ONE slot only, unlike clear() which empties the bucket");
    }

    @Test
    public void test_release_doesNotLiftALockout() {
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        for (int i = 0; i < 5; i++) {
            rl.allow(LoginRateLimiter.Scope.IP, "198.51.100.2", 5, 60);
        }
        rl.lockOut(LoginRateLimiter.Scope.IP, "198.51.100.2", 900);

        rl.release(LoginRateLimiter.Scope.IP, "198.51.100.2");

        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, "198.51.100.2", 5, 60), "release() must keep the lockout");
        assertFalse(rl.peek(LoginRateLimiter.Scope.IP, "198.51.100.2", 5, 60), "release() must keep the lockout");
        assertFalse(rl.lockOut(LoginRateLimiter.Scope.IP, "198.51.100.2", 900), "the lockout must still be the original, active one");
    }

    @Test
    public void test_release_onUnknownOrEmptyKey_isNoop() {
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        rl.release(LoginRateLimiter.Scope.IP, null);
        rl.release(LoginRateLimiter.Scope.IP, "");
        rl.release(LoginRateLimiter.Scope.IP, "198.51.100.3");
        // The unknown key must not have been materialised as a bucket with a spare slot.
        for (int i = 0; i < 2; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "198.51.100.3", 2, 60));
        }
        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, "198.51.100.3", 2, 60));
    }

    @Test
    public void test_release_isScopedToTheGivenBucket() {
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "alice", 1, 60));
        assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "alice", 1, 60));

        rl.release(LoginRateLimiter.Scope.USER, "alice");

        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, "alice", 1, 60), "the same key in another scope must be untouched");
        assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "alice", 1, 60));
    }

    // ── MJ-6: empty key returns false ───────────────────────────────────────────

    @Test
    public void test_peek_emptyKeyReturnsFalse() {
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        assertFalse(rl.peek(LoginRateLimiter.Scope.IP, null, 10, 60), "null key must return false (deny)");
        assertFalse(rl.peek(LoginRateLimiter.Scope.IP, "", 10, 60), "empty key must return false (deny)");
    }

    @Test
    public void test_allow_emptyKeyReturnsFalse() {
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, null, 10, 60), "null key must return false (deny)");
        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, "", 10, 60), "empty key must return false (deny)");
    }

    // ── m-21: a second call never moves the deadline of an active lockout ───────

    @Test
    public void test_lockOut_shorterCallDoesNotShrinkAnActiveLockout() {
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        // Apply a 900-second lockout.
        rl.lockOut(LoginRateLimiter.Scope.USER, "carol", 900);
        // Apply a shorter 60-second lockout — must NOT shrink the existing window.
        rl.lockOut(LoginRateLimiter.Scope.USER, "carol", 60);
        // Advance 61 seconds (past the short window, still inside the long one).
        now[0] += 61_000L;
        assertFalse(rl.allow(LoginRateLimiter.Scope.USER, "carol", 5, 60),
                "a shorter lockOut call must not shrink the lockout that is already running");
    }

    @Test
    public void test_lockOut_longerCallDoesNotExtendAnActiveLockout() {
        // The guard is "first deadline wins", not "stricter deadline wins": while a lockout is
        // running the incoming lockoutSeconds is not consulted at all, so a LONGER value is
        // ignored just like a shorter one. This is the direction the sibling shorter-call test
        // cannot observe, and it is what keeps a raised theme.api.login.lockout.seconds from
        // silently pushing out a lockout that is already counting down — callers re-read the
        // duration from configuration on every refused request.
        final long[] now = { 1_000_000L };
        final long t0 = now[0];
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);

        assertTrue(rl.lockOut(LoginRateLimiter.Scope.USER, "frank", 60), "the first call arms a 60-second lockout");

        // Mid-lockout, a caller asks for a much longer one; the call must be a no-op.
        now[0] = t0 + 30_000L;
        assertFalse(rl.allow(LoginRateLimiter.Scope.USER, "frank", 5, 60), "still locked 30s into a 60s lockout");
        assertFalse(rl.lockOut(LoginRateLimiter.Scope.USER, "frank", 3600), "a call during an active lockout must be a no-op");

        // Past the ORIGINAL 60-second deadline the bucket must be released: had the 3600-second
        // value applied, the key would stay locked for another hour.
        now[0] = t0 + 61_000L;
        assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "frank", 5, 60),
                "a longer lockoutSeconds supplied mid-lockout must not push the original deadline out");
    }

    // ── Self-extending lockout: an active lockout must never be pushed forward ──

    @Test
    public void test_lockOut_doesNotExtendAnActiveLockout() {
        // Regression: every call site (LoginHandler IP gate, LoginHandler USER gate,
        // PasswordChangeHandler) re-invokes lockOut() on each refused request, and
        // allow()/peek() keep returning false for the whole lockout. Re-stamping the
        // deadline from the CURRENT time therefore pushed the release point forward on
        // every retry, so a client that kept polling was never released — even though the
        // response advertised "Retry-After: <lockoutSeconds>".
        final long[] now = { 1_000_000L };
        final long t0 = now[0];
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);

        rl.lockOut(LoginRateLimiter.Scope.IP, "1.2.3.4", 900);

        // A retry arrives while the lockout is still active; the caller stamps it again.
        now[0] = t0 + 800_000L;
        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, "1.2.3.4", 10, 60), "still locked 800s into a 900s lockout");
        rl.lockOut(LoginRateLimiter.Scope.IP, "1.2.3.4", 900);

        // Past the ORIGINAL deadline (t0 + 900s): the mid-lockout retry must not have moved it.
        now[0] = t0 + 901_000L;
        assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "1.2.3.4", 10, 60),
                "lockOut() during an active lockout must not extend it beyond the advertised Retry-After");
    }

    @Test
    public void test_lockOut_reArmsAfterThePreviousLockoutExpired() {
        // The no-extend guard must not turn lockOut() into a one-shot: once the previous
        // lockout has elapsed, a fresh lockOut() must arm a new window from "now".
        final long[] now = { 1_000_000L };
        final long t0 = now[0];
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);

        rl.lockOut(LoginRateLimiter.Scope.USER, "dave", 900);
        now[0] = t0 + 901_000L;
        assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "dave", 10, 60), "the first lockout must have expired");

        // A new abuse burst locks the key again, armed from the current time.
        rl.lockOut(LoginRateLimiter.Scope.USER, "dave", 900);
        assertFalse(rl.allow(LoginRateLimiter.Scope.USER, "dave", 10, 60), "a fresh lockout must arm after the previous one expired");
        now[0] += 901_000L;
        assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "dave", 10, 60), "the second lockout must expire on schedule as well");
    }

    // ── Sweep schedule: verify the periodic task wires correctly ────────────────

    @Test
    public void test_sweep_scheduledViaInit() throws Exception {
        // Verify that init() registers a TimeoutManager task without throwing.
        // In the unit test harness, TimeoutManager is available (it's a static singleton).
        // We call init() directly (mimicking DI post-construct) and then verify sweep()
        // runs without error. The exact scheduling is exercised by the existing
        // test_sweep_does_not_lose_hits_under_contention test.
        final LoginRateLimiter rl = new LoginRateLimiter();
        try {
            rl.init();
            // If init() did not throw, the sweep task registration succeeded.
        } finally {
            rl.destroy(); // stop the background task
        }
    }

    @Test
    public void test_allowsUpToLimitThenBlocks_perIp() {
        final LoginRateLimiter rl = new LoginRateLimiter(/* clock */ () -> 1_000_000L);
        for (int i = 0; i < 10; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "1.2.3.4", 10, 60));
        }
        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, "1.2.3.4", 10, 60));
    }

    @Test
    public void test_separateKeysHaveSeparateBuckets() {
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        for (int i = 0; i < 5; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "alice", 5, 60));
        }
        assertFalse(rl.allow(LoginRateLimiter.Scope.USER, "alice", 5, 60));
        assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "bob", 5, 60));
    }

    @Test
    public void test_windowSlidesAfterDuration() {
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        for (int i = 0; i < 10; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "1.2.3.4", 10, 60));
        }
        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, "1.2.3.4", 10, 60));
        now[0] += 61_000L;
        assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "1.2.3.4", 10, 60));
    }

    @Test
    public void test_lockoutPreventsAttemptsEvenAfterWindowExpires() {
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        for (int i = 0; i < 10; i++) {
            rl.allow(LoginRateLimiter.Scope.IP, "1.2.3.4", 10, 60);
        }
        rl.lockOut(LoginRateLimiter.Scope.IP, "1.2.3.4", 900);
        now[0] += 61_000L;
        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, "1.2.3.4", 10, 60));
        now[0] += 900_000L;
        assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "1.2.3.4", 10, 60));
    }

    @Test
    public void test_zeroThresholdDisablesLimit() {
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        for (int i = 0; i < 1000; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "1.2.3.4", 0, 60));
        }
    }

    @Test
    public void test_sweep_does_not_lose_hits_under_contention() throws Exception {
        // Use a moving clock so hits stay within window for the duration of the test.
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        final int threadCount = 8;
        final int attemptsPerThread = 200;
        // Large window and limit so every allow() succeeds during the test window.
        final int maxPerWindow = threadCount * attemptsPerThread + 1000;
        final int windowSeconds = 3600;

        final CountDownLatch start = new CountDownLatch(1);
        final AtomicInteger admitted = new AtomicInteger(0);
        final ExecutorService exec = Executors.newFixedThreadPool(threadCount + 1);
        final List<Future<?>> futures = new ArrayList<>();

        // Threads calling allow() concurrently.
        for (int t = 0; t < threadCount; t++) {
            futures.add(exec.submit(() -> {
                try {
                    start.await();
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                for (int i = 0; i < attemptsPerThread; i++) {
                    if (rl.allow(LoginRateLimiter.Scope.IP, "10.0.0.1", maxPerWindow, windowSeconds)) {
                        admitted.incrementAndGet();
                    }
                }
                return null;
            }));
        }

        // One thread spins sweep().
        final AtomicInteger sweepCount = new AtomicInteger(0);
        futures.add(exec.submit(() -> {
            try {
                start.await();
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            for (int i = 0; i < 500; i++) {
                rl.sweep();
                sweepCount.incrementAndGet();
            }
            return null;
        }));

        start.countDown();
        exec.shutdown();
        assertTrue(exec.awaitTermination(30, TimeUnit.SECONDS), "test timed out");

        // All admits should equal the total attempts because the window is large enough.
        // We accept a tolerance of 0 here because the limit is set much higher than the
        // number of attempts (no false rejections from bucket exhaustion).
        final int expected = threadCount * attemptsPerThread;
        assertEquals("expected all " + expected + " attempts to be admitted; got " + admitted.get() + " sweeps=" + sweepCount.get(),
                expected, admitted.get());
    }

    @Test
    public void test_allow_atomicity_under_contention() throws Exception {
        // 20 threads all call allow() with limit=10. The total true results must be exactly 10.
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        final int limit = 10;
        final int threads = 20;

        final CountDownLatch start = new CountDownLatch(1);
        final AtomicInteger admitted = new AtomicInteger(0);
        final ExecutorService exec = Executors.newFixedThreadPool(threads);
        final List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(exec.submit(() -> {
                try {
                    start.await();
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                if (rl.allow(LoginRateLimiter.Scope.USER, "testuser", limit, 60)) {
                    admitted.incrementAndGet();
                }
                return null;
            }));
        }
        start.countDown();
        exec.shutdown();
        assertTrue(exec.awaitTermination(10, TimeUnit.SECONDS));

        assertEquals("expected exactly " + limit + " admissions under contention, got " + admitted.get(), limit, admitted.get());
    }

    // ── tryEnter() / leave(): requests running at the same time ─────────────────

    @Test
    public void test_tryEnter_refusesAtMaxUntilASlotIsLeft() {
        final LoginRateLimiter rl = new LoginRateLimiter();
        assertTrue(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", 2));
        assertTrue(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", 2));
        assertFalse(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", 2), "the third request must be refused");
        rl.leave(LoginRateLimiter.Scope.CHAT, "u:alice");
        assertTrue(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", 2), "a left slot must be free again");
        assertFalse(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", 2), "a refused request must not take a slot");
    }

    @Test
    public void test_tryEnter_disabledWhenMaxIsNotPositive() {
        final LoginRateLimiter rl = new LoginRateLimiter();
        for (int i = 0; i < 10; i++) {
            assertTrue(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", 0));
            assertTrue(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", -1));
        }
        assertEquals(0, rl.runningKeyCount());
    }

    @Test
    public void test_tryEnter_deniesEmptyKey() {
        final LoginRateLimiter rl = new LoginRateLimiter();
        assertFalse(rl.tryEnter(LoginRateLimiter.Scope.CHAT, null, 1));
        assertFalse(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "", 1));
        rl.leave(LoginRateLimiter.Scope.CHAT, null);
        rl.leave(LoginRateLimiter.Scope.CHAT, "");
        assertEquals(0, rl.runningKeyCount());
    }

    @Test
    public void test_tryEnter_countsEachScopeAndKeySeparately() {
        final LoginRateLimiter rl = new LoginRateLimiter();
        assertTrue(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", 1));
        assertTrue(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:bob", 1));
        assertTrue(rl.tryEnter(LoginRateLimiter.Scope.SUMMARY, "u:alice", 1));
        assertFalse(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", 1));
    }

    @Test
    public void test_leave_removesTheEntryAtZeroAndNeverGoesNegative() {
        final LoginRateLimiter rl = new LoginRateLimiter();
        rl.leave(LoginRateLimiter.Scope.CHAT, "u:alice");
        assertTrue(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", 2));
        assertTrue(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", 2));
        assertEquals(1, rl.runningKeyCount());
        rl.leave(LoginRateLimiter.Scope.CHAT, "u:alice");
        assertEquals(1, rl.runningKeyCount());
        rl.leave(LoginRateLimiter.Scope.CHAT, "u:alice");
        assertEquals(0, rl.runningKeyCount());
        rl.leave(LoginRateLimiter.Scope.CHAT, "u:alice");
        assertTrue(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", 1));
        assertFalse(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", 1), "an extra leave must not add a slot");
    }

    @Test
    public void test_tryEnter_concurrentThreadsNeverExceedMax() throws Exception {
        final LoginRateLimiter rl = new LoginRateLimiter();
        final int max = 3;
        final int threads = 16;
        final AtomicInteger running = new AtomicInteger();
        final AtomicInteger peak = new AtomicInteger();
        final AtomicInteger admitted = new AtomicInteger();
        final CountDownLatch start = new CountDownLatch(1);
        final ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            final List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    for (int j = 0; j < 500; j++) {
                        if (rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", max)) {
                            admitted.incrementAndGet();
                            peak.accumulateAndGet(running.incrementAndGet(), Math::max);
                            Thread.yield();
                            running.decrementAndGet();
                            rl.leave(LoginRateLimiter.Scope.CHAT, "u:alice");
                        }
                    }
                    return null;
                }));
            }
            start.countDown();
            for (final Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }
        assertTrue(admitted.get() > 0);
        assertTrue(peak.get() <= max, "peak=" + peak.get());
        assertEquals(0, rl.runningKeyCount(), "every slot must have been left");
        for (int i = 0; i < max; i++) {
            assertTrue(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", max));
        }
        assertFalse(rl.tryEnter(LoginRateLimiter.Scope.CHAT, "u:alice", max));
    }

    // ── per-address buckets of one IPv6 network are one bucket ──────────────────

    @Test
    public void test_ipScope_addressesOfOneIpv6NetworkShareABucket() {
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "2001:db8:1:2::1", 2, 60));
        assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "2001:db8:1:2::2", 2, 60));
        assertFalse(rl.peek(LoginRateLimiter.Scope.IP, "2001:db8:1:2::3", 2, 60));
        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, "2001:db8:1:2::3", 2, 60));
        assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "2001:db8:1:3::1", 2, 60));

        assertTrue(rl.lockOut(LoginRateLimiter.Scope.IP, "2001:db8:1:2::4", 900));
        assertFalse(rl.lockOut(LoginRateLimiter.Scope.IP, "2001:db8:1:2::5", 900));
        assertFalse(rl.peek(LoginRateLimiter.Scope.IP, "2001:db8:1:2::6", 100, 60));
        assertTrue(rl.peek(LoginRateLimiter.Scope.IP, "2001:db8:1:3::1", 100, 60));
    }

    @Test
    public void test_ipScope_releaseAndClearFromAnotherAddressOfTheNetwork() {
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "2001:db8:1:2::1", 1, 60));
        rl.release(LoginRateLimiter.Scope.IP, "2001:db8:1:2::2");
        assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "2001:db8:1:2::3", 1, 60));
        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, "2001:db8:1:2::1", 1, 60));
        rl.clear(LoginRateLimiter.Scope.IP, "2001:db8:1:2::4");
        assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "2001:db8:1:2::1", 1, 60));
    }

    @Test
    public void test_otherScopes_keepTheirKeysAsGiven() {
        // The login handlers key a user by the full address followed by the user name.
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        for (final LoginRateLimiter.Scope scope : LoginRateLimiter.Scope.values()) {
            if (scope == LoginRateLimiter.Scope.IP) {
                continue;
            }
            assertTrue(rl.allow(scope, "2001:db8:1:2::1|alice", 1, 60), scope.name());
            assertTrue(rl.allow(scope, "2001:db8:1:2::2|alice", 1, 60), scope.name());
            assertTrue(rl.allow(scope, "2001:db8:1:2::1", 1, 60), scope.name());
            assertTrue(rl.allow(scope, "2001:db8:1:2::2", 1, 60), scope.name());
            rl.clear(scope, "2001:db8:1:2::3");
            assertFalse(rl.allow(scope, "2001:db8:1:2::1", 1, 60), scope.name());
        }
    }

    @Test
    public void test_init_appliesTheConfiguredIpv6PrefixLength() {
        final FessConfig original = ComponentUtil.getFessConfig();
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getRateLimitIpv6PrefixLengthAsInteger() {
                return 128;
            }
        });
        final LoginRateLimiter rl = new LoginRateLimiter(() -> 1_000_000L);
        try {
            rl.init();
            rl.destroy();
        } finally {
            ComponentUtil.setFessConfig(original);
        }
        assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "2001:db8:1:2::1", 1, 60));
        assertTrue(rl.allow(LoginRateLimiter.Scope.IP, "2001:db8:1:2::2", 1, 60));
    }
}
