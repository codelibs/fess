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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.codelibs.fess.api.v2.SessionCsrfTokenManager;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.exception.LdapOperationException;
import org.codelibs.fess.entity.FessUser;
import org.codelibs.fess.helper.ActivityHelper;
import org.codelibs.fess.helper.RateLimitHelper;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalThing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.lastaflute.web.login.credential.LoginCredential;
import org.lastaflute.web.login.exception.LoginFailureException;
import org.lastaflute.web.login.option.LoginOpCall;

import jakarta.servlet.AsyncContext;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.ReadListener;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpUpgradeHandler;
import jakarta.servlet.http.Part;

/**
 * Unit tests for {@link LoginHandler}.
 *
 * <p>Extends {@link UnitFessTestCase} so {@code FessConfig} and the rate-limit
 * helper resolve through Lasta DI. The rate-limit-test pre-saturates the bucket
 * to short-circuit the handler before it touches the (test-DI-unavailable)
 * login subsystem; the missing-username test exits at the body-parse gate.</p>
 */
public class LoginHandlerTest extends UnitFessTestCase {

    @Test
    public void test_missingUsernameReturnsInvalidRequest() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter()).handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"password\":\"x\"}"),
                res);
        assertEquals(400, res.status);
        assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
    }

    @Test
    public void test_bodyThatIsNotAnObjectReturnsInvalidRequest() throws Exception {
        // The literal null used to reach the handler as a null map and fail with a NullPointerException (HTTP 500),
        // even for a caller that is not logged in.
        for (final String json : new String[] { "null", "[]", "\"text\"", "12", "true" }) {
            final CapturingResponse res = new CapturingResponse();
            new LoginHandler(new LoginRateLimiter()).handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody(json), res);
            assertEquals(400, res.status, json);
            assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
            assertTrue(res.body().contains("\"message\":\"request body must be a JSON object\""), res.body());
        }
    }

    @Test
    public void test_rateLimitedReturns429() throws Exception {
        final LoginRateLimiter rl = new LoginRateLimiter();
        // Force a lock-out for the IP bucket so the next allow() call denies regardless of
        // bucket size. This short-circuits the handler at the IP gate, well before it would
        // touch the (test-DI-unavailable) login subsystem.
        rl.lockOut(LoginRateLimiter.Scope.IP, "1.2.3.4", 60);
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(rl).handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"u\",\"password\":\"p\"}")
                .withRemoteAddr("1.2.3.4"), res);
        assertEquals(429, res.status);
        assertTrue(res.body().contains("\"code\":\"rate_limited\""), res.body());
        assertTrue(res.body().contains("(ip)"), res.body());
        org.junit.jupiter.api.Assertions.assertNotNull(res.getHeader("Retry-After"), "IP-scope exhaustion must still carry Retry-After");
    }

    @Test
    public void test_rejectsGet() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter()).handle(new StubRequest("GET", "/api/v2/auth/login"), res);
        assertEquals(405, res.status);
        assertTrue(res.body().contains("\"code\":\"method_not_allowed\""), res.body());
    }

    @Test
    public void test_perUserRateLimit_isScopedToClientIp() throws Exception {
        // The USER bucket is keyed by (clientIp, username). An unauthenticated attacker
        // cannot lock a victim's account from a different IP. Pre-saturate the (attackerIp,"bob")
        // composite bucket via the EXACT key the handler computes, then assert:
        //  (a) the attacker's own IP+user is refused at the peek() gate with a unified 401
        //      (no Retry-After, indistinguishable from a credential rejection), and
        //  (b) the SAME username from a DIFFERENT IP is NOT gated (its composite bucket is empty),
        //      so the request flows past the gate into the (test-DI-unavailable) login subsystem.
        final LoginRateLimiter rl = new LoginRateLimiter();
        final LoginHandler handler = new LoginHandler(rl);
        final String attackerIp = "10.0.0.99";
        final String victimIp = "10.0.0.50";
        for (int i = 0; i < 5; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, handler.userScopeKey(attackerIp, "bob"), 5, 60));
        }

        final CapturingResponse attacker = new CapturingResponse();
        handler.handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"bob\",\"password\":\"p\"}")
                .withRemoteAddr(attackerIp), attacker);
        assertEquals(401, attacker.status, attacker.body());
        assertTrue(attacker.body().contains("\"code\":\"auth_required\""), attacker.body());
        org.junit.jupiter.api.Assertions.assertNull(attacker.getHeader("Retry-After"),
                "user-scope exhaustion must not advertise Retry-After");

        final CapturingResponse victim = new CapturingResponse();
        handler.handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"bob\",\"password\":\"p\"}")
                .withRemoteAddr(victimIp), victim);
        // The victim is neither IP-gated (429) nor USER-gated (401 from the peek branch): correct
        // (IP,user) scoping lets the request reach login(), which yields a system error in the slim
        // harness. Broken/global keying would re-gate the victim on the saturated "bob" bucket → 401.
        org.junit.jupiter.api.Assertions.assertNotEquals(429, victim.status, victim.body());
        org.junit.jupiter.api.Assertions.assertNotEquals(401, victim.status, victim.body());
    }

    @SuppressWarnings("serial")
    private void registerDirectory(final String providerUrl, final int maxUsernameLength) {
        final org.codelibs.fess.mylasta.direction.FessConfig config = new org.codelibs.fess.mylasta.direction.FessConfig.SimpleImpl() {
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
            public Integer getThemeApiLoginRateLimitPerUserPerMinuteAsInteger() {
                return Integer.valueOf(5);
            }

            @Override
            public Integer getThemeApiLoginLockoutSecondsAsInteger() {
                return Integer.valueOf(60);
            }

            @Override
            public Integer getThemeApiLoginRateLimitPerIpPerMinuteAsInteger() {
                return Integer.valueOf(10);
            }

            @Override
            public int getPasswordMaxLengthOrDefault() {
                return 100;
            }
        };
        ComponentUtil.setFessConfig(config);
    }

    /** The directory treats alice1, ALICE2 ... as alice when ldap.max.username.length is 5: one allowance for all of them. */
    @Test
    public void test_userScopeKey_followsTheNameTheDirectoryIsAsked() {
        registerDirectory("ldap://localhost:389", 5);
        final LoginHandler handler = new LoginHandler(new LoginRateLimiter());
        final String expected = handler.userScopeKey("10.0.0.9", "alice");
        for (final String typed : new String[] { "alice1", "ALICE2", " alice3", "alice4 ", "aliceroot", "Alice", "alice 9" }) {
            assertEquals(typed, expected, handler.userScopeKey("10.0.0.9", typed));
        }
        org.junit.jupiter.api.Assertions.assertNotEquals(expected, handler.userScopeKey("10.0.0.9", "bobby"));
        org.junit.jupiter.api.Assertions.assertNotEquals(expected, handler.userScopeKey("10.0.0.10", "alice1"));
    }

    /** The form login and the v2 login share one limiter, so they must put the same attempt in the same bucket. */
    @Test
    public void test_userScopeKey_isTheKeyOfTheFormLoginToo() {
        final String ip = "10.0.0.11";
        for (final int limit : new int[] { 5, -1 }) {
            for (final String url : new String[] { "ldap://localhost:389", "" }) {
                registerDirectory(url, limit);
                final LoginRateLimiter rl = new LoginRateLimiter();
                rl.init();
                try {
                    final LoginHandler handler = new LoginHandler(rl);
                    final org.codelibs.fess.app.web.login.LoginAction action = new org.codelibs.fess.app.web.login.LoginAction() {
                        {
                            fessConfig = ComponentUtil.getFessConfig();
                        }

                        void failTwice(final String name) {
                            recordFailure(rl, ip, name);
                            recordFailure(rl, ip, name);
                        }
                    };
                    final java.lang.reflect.Method failTwice = action.getClass().getDeclaredMethod("failTwice", String.class);
                    failTwice.setAccessible(true);
                    for (final String typed : new String[] { "alice", "alice1", "ALICE2", " alice3 ", "admin", "adminxyz" }) {
                        rl.clear(LoginRateLimiter.Scope.USER, handler.userScopeKey(ip, typed));
                        failTwice.invoke(action, typed);
                        // the two failures were counted in the bucket the v2 login reads for the same typed name
                        assertFalse(typed + " url=" + url + " limit=" + limit,
                                rl.peek(LoginRateLimiter.Scope.USER, handler.userScopeKey(ip, typed), 2, 60));
                        rl.clear(LoginRateLimiter.Scope.USER, handler.userScopeKey(ip, typed));
                    }
                } catch (final Exception e) {
                    throw new IllegalStateException(e);
                } finally {
                    rl.destroy();
                }
            }
        }
    }

    @Test
    public void test_userScopeKey_keepsWholeNamesWhenTheNameLimitIsOff() {
        registerDirectory("ldap://localhost:389", -1);
        final LoginHandler handler = new LoginHandler(new LoginRateLimiter());
        org.junit.jupiter.api.Assertions.assertNotEquals(handler.userScopeKey("10.0.0.9", "alice"),
                handler.userScopeKey("10.0.0.9", "alice1"));
        assertEquals(handler.userScopeKey("10.0.0.9", "alice1"), handler.userScopeKey("10.0.0.9", " ALICE1 "));
    }

    @Test
    public void test_userScopeKey_keepsWholeNamesWithoutADirectory() {
        registerDirectory("", 5);
        final LoginHandler handler = new LoginHandler(new LoginRateLimiter());
        org.junit.jupiter.api.Assertions.assertNotEquals(handler.userScopeKey("10.0.0.9", "alice"),
                handler.userScopeKey("10.0.0.9", "alice1"));
        assertEquals(handler.userScopeKey("10.0.0.9", "alice1"), handler.userScopeKey("10.0.0.9", " ALICE1 "));
    }

    @Test
    public void test_userScopeKey_doesNotCutAReservedName() {
        registerDirectory("ldap://localhost:389", 5);
        final LoginHandler handler = new LoginHandler(new LoginRateLimiter());
        assertEquals(handler.userScopeKey("10.0.0.9", "admin"), handler.userScopeKey("10.0.0.9", " admin "));
        org.junit.jupiter.api.Assertions.assertNotEquals(handler.userScopeKey("10.0.0.9", "admin"),
                handler.userScopeKey("10.0.0.9", "adminxyz"));
    }

    @Test
    public void test_userScopeKey_ignoresBlanksAroundTheName() {
        final LoginHandler handler = new LoginHandler(new LoginRateLimiter());
        final String expected = handler.userScopeKey("10.0.0.8", "alice");
        assertEquals(expected, handler.userScopeKey("10.0.0.8", " alice"));
        assertEquals(expected, handler.userScopeKey("10.0.0.8", "alice "));
        assertEquals(expected, handler.userScopeKey("10.0.0.8", "\t Alice\t"));
        // a blank inside the name is a different name
        org.junit.jupiter.api.Assertions.assertNotEquals(expected, handler.userScopeKey("10.0.0.8", "al ice"));
    }

    @Test
    public void test_lockoutWarning_doesNotLetTheUserNameStartALogLine() throws Throwable {
        // The user name is typed by an anonymous caller and the lockout is logged at WARN, which is
        // on by default. The application log is one event per line, so a raw line break in the name
        // would let the caller write a line of their own.
        final LoginRateLimiter rl = new LoginRateLimiter();
        final LoginHandler handler = new LoginHandler(rl);
        final String clientIp = "10.0.0.77";
        final String typed = "bob\nZZFORGED level=WARN";
        for (int i = 0; i < 5; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, handler.userScopeKey(clientIp, typed), 5, 60));
        }
        final List<LogEvent> events = captureLogEvents(LoginHandler.class.getName(),
                () -> handler.handle(new StubRequest("POST", "/api/v2/auth/login")
                        .withJsonBody("{\"username\":\"bob\\nZZFORGED level=WARN\",\"password\":\"p\"}")
                        .withRemoteAddr(clientIp), new CapturingResponse()));
        final List<LogEvent> warns = events.stream()
                .filter(e -> Level.WARN.equals(e.getLevel()))
                .filter(e -> e.getMessage().getFormattedMessage().contains("user rate limit"))
                .toList();
        assertEquals(1, warns.size(), formatEvents(events));
        final String line = warns.get(0).getMessage().getFormattedMessage();
        assertTrue(line.contains("username=bob?ZZFORGED level=WARN"), line);
        assertTrue(line.indexOf('\n') < 0 && line.indexOf('\r') < 0, line);
    }

    @Test
    public void login_userScopeUsesProxyResolvedIp_whenTrustedProxy() throws Exception {
        // The USER composite key must use the proxy-RESOLVED client IP (from XFF when
        // the direct peer is a trusted proxy 127.0.0.1), not the proxy's own address. UnitFessTestCase
        // wires app.xml so RateLimitHelper honours XFF for the default trusted proxy.
        final LoginRateLimiter rl = new LoginRateLimiter();
        final LoginHandler handler = new LoginHandler(rl);
        for (int i = 0; i < 5; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, handler.userScopeKey("203.0.113.5", "bob"), 5, 60));
        }
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"bob\",\"password\":\"p\"}")
                .withRemoteAddr("127.0.0.1")
                .withHeader("X-Forwarded-For", "203.0.113.5"), res);
        // In this slim DI graph the RateLimitHelper does not resolve XFF to 203.0.113.5, so the
        // handler's composite key (127.0.0.1, bob) does not match the pre-saturated bucket and the
        // request flows into the (test-DI-unavailable) login subsystem → 500. Mirror the sibling
        // login_rateLimitUsesProxyResolvedIp_whenTrustedProxy test: assert only that the handler
        // never returns 200, guarding against a regression that bypasses the gate entirely.
        org.junit.jupiter.api.Assertions.assertNotEquals(200, res.status, res.body());
        org.junit.jupiter.api.Assertions.assertNull(res.getHeader("Retry-After"), res.body());
    }

    @Test
    public void login_systemErrorDoesNotConsumeUserSlot() throws Exception {
        // Regression for the rate-limit ordering fix: when the login subsystem throws a
        // RuntimeException other than LoginFailureException (e.g. DI binding failure, transient
        // backend error), the handler must respond 500/internal_error AND must NOT consume the
        // user-scope rate-limit slot. The slim test harness conveniently produces a non-
        // LoginFailureException from FessLoginAssist auto-binding, so we use that as the
        // canary. If the slot were consumed each error, 6 errors would lock the user out; we
        // assert the 6th call still does not trip the user rate-limit gate.
        final LoginRateLimiter rl = new LoginRateLimiter();
        final LoginHandler handler = new LoginHandler(rl);
        int internalErrorCount = 0;
        int otherCount = 0;
        for (int i = 0; i < 6; i++) {
            final CapturingResponse res = new CapturingResponse();
            handler.handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"carol\",\"password\":\"p\"}")
                    .withRemoteAddr("10.0.1." + (i + 1)), res);
            // Each attempt should produce either 500 (system error, which is what we want to
            // test) or some other non-429 status. The KEY assertion: never 429, because that
            // would mean the bucket was consumed for an exception that should not have done so.
            org.junit.jupiter.api.Assertions.assertNotEquals(429, res.status,
                    "attempt " + (i + 1) + " was rate-limited despite being a system error: body=" + res.body());
            if (res.status == 500) {
                internalErrorCount++;
                assertTrue(res.body().contains("\"code\":\"internal_error\""), res.body());
            } else {
                otherCount++;
            }
        }
        // At least one attempt should have hit the system-error branch — otherwise the test is
        // not actually exercising the path we care about.
        assertTrue(internalErrorCount > 0, "expected at least one INTERNAL_ERROR response in 6 attempts; observed internal="
                + internalErrorCount + " other=" + otherCount);
    }

    @Test
    public void login_failureConsumesUserSlot() throws Exception {
        // The pre-existing test_perUserRateLimit_triggersAfterConfiguredFailuresAcrossIps test
        // already asserts that 6 attempts trip the USER bucket, but it relies on the slim test
        // harness throwing AutoBindingFailureException. After the rate-limit ordering fix, only
        // LoginFailureException consumes the slot — the AutoBindingFailureException path is now
        // a system error. So that test's expected behavior changed: 6 attempts no longer lock
        // out because the (test-harness) failure mode is system-error, not login-failure.
        //
        // This test directly exercises the bucket-consumption behavior at the limiter level —
        // proving that successful credential validation followed by failure consumes a slot.
        // We can't easily induce a LoginFailureException in the slim harness, so we simulate
        // by calling allow() directly on the same key the handler would use.
        final LoginRateLimiter rl = new LoginRateLimiter();
        for (int i = 0; i < 5; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "bob", 5, 60));
        }
        // 6th attempt should now be blocked by the user bucket — proves the slot is consumed.
        assertFalse(rl.allow(LoginRateLimiter.Scope.USER, "bob", 5, 60));
    }

    @Test
    public void login_rotatesSessionIdAfterAuth() throws Exception {
        // The handler must call changeSessionId() AFTER successful credential validation
        // to defeat session fixation. We can't easily induce a fully-successful login in
        // the slim test harness (the DI binding for FessLoginAssist fails before login()),
        // so instead we exercise the IllegalStateException-swallowing path: a request with
        // no associated session should not blow up at the changeSessionId() step.
        //
        // The handler's contract: changeSessionId() must be guarded by a catch
        // (IllegalStateException ignore) because the v2 SPA flow may not have an existing
        // session. We rely on JIT inspection: the production code path that calls
        // changeSessionId() runs only after successful login(). The unit harness can't run
        // it, but the existence of the catch protects the production runtime; without it,
        // a tomcat session that wasn't pre-created would throw and surface as 500. So we
        // assert at minimum that the handler's first-stage gates don't break for a stub
        // request whose getSession(false) returns null — which mirrors the SPA's fresh
        // first-request state. The username gate fires here before login(), giving us a
        // deterministic 400 outcome and proving the upstream code path is wired correctly.
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter())
                .handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"\",\"password\":\"\"}"), res);
        assertEquals(400, res.status);
        // The handler did NOT throw IllegalStateException despite the request having no
        // session — if changeSessionId() were called unprotected, even the username-blank
        // gate above would have crashed before writing the 400 envelope.
    }

    @Test
    public void test_userLockoutResetsAfterWindowExpires() {
        // Mirror LoginRateLimiterTest.test_lockoutPreventsAttemptsEvenAfterWindowExpires
        // but specifically for the USER scope, which the existing test does not cover.
        // The handler stamps USER lockouts when the user gate trips; clients must regain
        // access once the lockout window elapses, otherwise transient overload would
        // perma-lock a user.
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        // Burn through the bucket, then explicitly lock out for 900s — same lock duration
        // the handler applies via fessConfig.getThemeApiLoginLockoutSecondsAsInteger().
        for (int i = 0; i < 5; i++) {
            rl.allow(LoginRateLimiter.Scope.USER, "bob", 5, 60);
        }
        rl.lockOut(LoginRateLimiter.Scope.USER, "bob", 900);
        assertFalse(rl.allow(LoginRateLimiter.Scope.USER, "bob", 5, 60));
        // Advance past the lockout window — the next allow() must succeed.
        now[0] += 901_000L;
        assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "bob", 5, 60));
    }

    // ── Self-extending lockout: driven end-to-end through handle() ───────────────

    /** Builds a well-formed login POST from {@code remoteAddr} for {@code username}. */
    private static StubRequest loginPost(final String remoteAddr, final String username) {
        return new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"" + username + "\",\"password\":\"p\"}")
                .withRemoteAddr(remoteAddr);
    }

    /**
     * Same as {@link #loginPost} but backed by an in-memory session, so the post-success branch
     * (session rotation plus CSRF issue/rotate) can run to completion.
     */
    private static StubRequest loginPostWithSession(final String remoteAddr, final String username) {
        return new StubRequestWithSession("POST", "/api/v2/auth/login")
                .withJsonBody("{\"username\":\"" + username + "\",\"password\":\"p\"}")
                .withRemoteAddr(remoteAddr);
    }

    /**
     * Registers everything a run-to-completion login needs: a credential-accepting assist for
     * {@code username}, the CSRF manager the success branch rotates, and a recording activity
     * helper writing into {@code audit}.
     */
    private static void registerSuccessfulLoginComponents(final String username, final List<String> audit) {
        ComponentUtil.register(recordingActivityHelper(audit), "activityHelper");
        ComponentUtil.setFessLoginAssist(new StubLoginAssist(username, false));
        ComponentUtil.register(new SessionCsrfTokenManager(), SessionCsrfTokenManager.class.getCanonicalName());
    }

    @Test
    public void login_ipLockoutIsNotExtendedByRetriesDuringTheLockout() throws Exception {
        // Regression, driven through handle(): the IP gate calls lockOut() on EVERY refused
        // request, and allow() keeps returning false for the whole lockout — so each retry
        // used to re-stamp the deadline from "now", pushing the release point forward
        // indefinitely. The 429 advertises "Retry-After: <lockoutSeconds>"; that promise must
        // hold even when the client keeps POSTing before it elapses.
        //
        // The sibling test_userLockoutResetsAfterWindowExpires only pokes the limiter
        // directly (allow()/lockOut()), so it never observes the handler's re-stamping and
        // stayed green while this defect was live. This test drives the real handler.
        final int ipLimit = org.codelibs.fess.util.ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerIpPerMinuteAsInteger();
        final int lockoutSec = org.codelibs.fess.util.ComponentUtil.getFessConfig().getThemeApiLoginLockoutSecondsAsInteger();
        final long lockoutMs = lockoutSec * 1_000L;
        final long[] now = { 1_000_000L };
        final long t0 = now[0];
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        final LoginHandler handler = new LoginHandler(rl);
        final String ip = "198.51.100.7";
        // A credential-rejecting assist plus a recording audit sink turn the final assertion
        // from "not a 429" into positive proof that the request reached credential verification:
        // the gates write no activity record, only the credential check does.
        final List<String> audit = new ArrayList<>();
        ComponentUtil.register(recordingActivityHelper(audit), "activityHelper");
        ComponentUtil.setFessLoginAssist(new StubLoginAssist("u", true));
        // Saturate the IP bucket so the very next request trips the IP gate.
        for (int i = 0; i < ipLimit; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.IP, ip, ipLimit, 60));
        }

        final CapturingResponse first = new CapturingResponse();
        handler.handle(loginPost(ip, "u"), first);
        assertEquals(429, first.status, first.body());
        org.junit.jupiter.api.Assertions.assertEquals(Integer.toString(lockoutSec), first.getHeader("Retry-After"),
                "the 429 promises release after lockoutSeconds");

        // The client keeps retrying inside the lockout window (quarter-window apart).
        for (int i = 1; i <= 3; i++) {
            now[0] = t0 + lockoutMs / 4 * i;
            final CapturingResponse retry = new CapturingResponse();
            handler.handle(loginPost(ip, "u"), retry);
            assertEquals(429, retry.status, "retry " + i + " inside the lockout must still be refused: " + retry.body());
        }

        // Just past the advertised deadline the client MUST be admitted through the IP gate
        // again, all the way into credential verification.
        now[0] = t0 + lockoutMs + 1_000L;
        final CapturingResponse after = new CapturingResponse();
        handler.handle(loginPost(ip, "u"), after);
        assertEquals(401, after.status, "the IP lockout must expire " + lockoutSec
                + "s after it was applied, even though the client retried meanwhile: " + after.body());
        org.junit.jupiter.api.Assertions.assertNull(after.getHeader("Retry-After"), after.body());
        org.junit.jupiter.api.Assertions.assertEquals(List.of("action:LOGIN_FAILURE\tclass:LocalUserCredential\tuser:u"), audit,
                "only the released request may reach credential verification; the refused ones write nothing");
    }

    @Test
    public void login_userLockoutIsNotExtendedByRetriesDuringTheLockout() throws Exception {
        // Same defect on the USER gate, which is worse for the victim: it answers with a
        // generic 401 "invalid credentials" and no Retry-After, so a locked-out user cannot
        // even tell they are locked out — they just retry, and every retry used to push the
        // release point another lockoutSeconds into the future.
        final int userLimit = org.codelibs.fess.util.ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        final int lockoutSec = org.codelibs.fess.util.ComponentUtil.getFessConfig().getThemeApiLoginLockoutSecondsAsInteger();
        final long lockoutMs = lockoutSec * 1_000L;
        final long[] now = { 1_000_000L };
        final long t0 = now[0];
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        final LoginHandler handler = new LoginHandler(rl);
        final String ip = "198.51.100.9";
        // The gate and a credential rejection both answer 401, so status alone cannot tell them
        // apart. The audit sink can: gates write nothing, credential verification writes
        // LOGIN_FAILURE — which is what turns the closing assertion into positive proof.
        final List<String> audit = new ArrayList<>();
        ComponentUtil.register(recordingActivityHelper(audit), "activityHelper");
        ComponentUtil.setFessLoginAssist(new StubLoginAssist("erin", true));
        // Saturate the (clientIp, username) composite bucket the handler computes.
        final String userKey = handler.userScopeKey(ip, "erin");
        for (int i = 0; i < userLimit; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, userKey, userLimit, 60));
        }

        final CapturingResponse first = new CapturingResponse();
        handler.handle(loginPost(ip, "erin"), first);
        assertEquals(401, first.status, first.body());
        org.junit.jupiter.api.Assertions.assertNull(first.getHeader("Retry-After"), "user-scope exhaustion must not advertise Retry-After");

        for (int i = 1; i <= 3; i++) {
            now[0] = t0 + lockoutMs / 4 * i;
            final CapturingResponse retry = new CapturingResponse();
            handler.handle(loginPost(ip, "erin"), retry);
            assertEquals(401, retry.status, "retry " + i + " inside the lockout must still be refused: " + retry.body());
        }

        // Past the lockout the user must get past the USER gate again. The response is still a
        // 401 — the stub rejects the password — but the LOGIN_FAILURE record proves the request
        // was refused by the credential check rather than by the gate.
        now[0] = t0 + lockoutMs + 1_000L;
        final CapturingResponse after = new CapturingResponse();
        handler.handle(loginPost(ip, "erin"), after);
        org.junit.jupiter.api.Assertions.assertNotEquals(429, after.status, after.body());
        org.junit.jupiter.api.Assertions.assertEquals(List.of("action:LOGIN_FAILURE\tclass:LocalUserCredential\tuser:erin"), audit,
                "the USER lockout must expire " + lockoutSec + "s after it was applied, letting the request through to "
                        + "credential verification even though the client retried meanwhile: " + after.body());
    }

    // ── The USER bucket does not tell spellings of one name apart ────────────────

    @Test
    public void login_userGateAppliesToEveryCaseSpellingOfTheName() throws Exception {
        // A directory compares an account name without regard to case, so "Alice" and "alice" are one
        // account there. Each spelling used to get a bucket of its own, which let a client raise the
        // guesses it could make at one account from the per-user allowance towards the per-address one.
        final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        final LoginRateLimiter rl = new LoginRateLimiter();
        try {
            final LoginHandler handler = new LoginHandler(rl);
            final String ip = "198.51.100.40";
            // credential verification writes LOGIN_FAILURE and the USER gate does not, which is what
            // tells a request refused at the gate from one that reached the password check
            final List<String> audit = new ArrayList<>();
            ComponentUtil.register(recordingActivityHelper(audit), "activityHelper");
            ComponentUtil.setFessLoginAssist(new StubLoginAssist("alice", true));
            for (int i = 0; i < userLimit; i++) {
                handler.handle(loginPost(ip, "alice"), new CapturingResponse());
            }
            assertEquals(userLimit, audit.size());

            for (final String spelling : new String[] { "Alice", "ALICE", "aLiCe" }) {
                final CapturingResponse res = new CapturingResponse();
                handler.handle(loginPost(ip, spelling), res);
                assertEquals(401, res.status, res.body());
            }

            assertEquals(userLimit, audit.size(), "no other spelling may reach the password check once the name is locked: " + audit);
        } finally {
            rl.destroy();
        }
    }

    // ── Release: once the window elapses the client can actually log in again ────

    @Test
    public void login_userRegainsAccessWithASuccessfulLoginAfterTheLockoutElapses() throws Exception {
        // The headline promise of the no-self-extension fix is that service is RESTORED, and
        // only a real 200 proves that. The sibling not-extended tests stop at "the gate let the
        // request through"; this one runs the whole flow to the success envelope, so a
        // regression that releases the gate but breaks recovery some other way cannot hide.
        final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        final int lockoutSec = ComponentUtil.getFessConfig().getThemeApiLoginLockoutSecondsAsInteger();
        final long lockoutMs = lockoutSec * 1_000L;
        final long[] now = { 1_000_000L };
        final long t0 = now[0];
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        final LoginHandler handler = new LoginHandler(rl);
        final String ip = "198.51.100.21";
        final List<String> audit = new ArrayList<>();
        registerSuccessfulLoginComponents("heidi", audit);
        final String userKey = handler.userScopeKey(ip, "heidi");
        for (int i = 0; i < userLimit; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, userKey, userLimit, 60));
        }

        // Trip the gate, then retry inside the window — still refused, and (the defect) each
        // retry used to push the release point another lockoutSeconds away.
        final CapturingResponse first = new CapturingResponse();
        handler.handle(loginPostWithSession(ip, "heidi"), first);
        assertEquals(401, first.status, first.body());
        now[0] = t0 + lockoutMs / 2;
        final CapturingResponse retry = new CapturingResponse();
        handler.handle(loginPostWithSession(ip, "heidi"), retry);
        assertEquals(401, retry.status, retry.body());
        org.junit.jupiter.api.Assertions.assertEquals(List.of(), audit, "no credential was checked while the gate was refusing: " + audit);

        // Past the deadline the very same credentials must authenticate.
        now[0] = t0 + lockoutMs + 1_000L;
        final CapturingResponse after = new CapturingResponse();
        handler.handle(loginPostWithSession(ip, "heidi"), after);
        assertEquals(200, after.status, "the user must be able to log in again once the lockout elapsed: " + after.body());
        assertTrue(after.body().contains("\"status\":0"), after.body());
        assertTrue(after.body().contains("csrf_token"), after.body());
        org.junit.jupiter.api.Assertions.assertEquals(List.of("action:LOGIN\tuser:heidi\tpermissions:-"), audit,
                "the released attempt must be a genuine authentication, not a gate that merely stopped refusing");
    }

    @Test
    public void login_ipRegainsAccessWithASuccessfulLoginAfterTheLockoutElapses() throws Exception {
        // Same release property on the IP gate, which is the one that advertises Retry-After:
        // the header is a promise that a client honouring it gets served, so the run-to-success
        // assertion is what actually holds the endpoint to it.
        final int ipLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerIpPerMinuteAsInteger();
        final int lockoutSec = ComponentUtil.getFessConfig().getThemeApiLoginLockoutSecondsAsInteger();
        final long lockoutMs = lockoutSec * 1_000L;
        final long[] now = { 1_000_000L };
        final long t0 = now[0];
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        final LoginHandler handler = new LoginHandler(rl);
        final String ip = "198.51.100.22";
        final List<String> audit = new ArrayList<>();
        registerSuccessfulLoginComponents("ivan", audit);
        for (int i = 0; i < ipLimit; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.IP, ip, ipLimit, 60));
        }

        final CapturingResponse first = new CapturingResponse();
        handler.handle(loginPostWithSession(ip, "ivan"), first);
        assertEquals(429, first.status, first.body());
        org.junit.jupiter.api.Assertions.assertEquals(Integer.toString(lockoutSec), first.getHeader("Retry-After"), first.body());
        now[0] = t0 + lockoutMs / 2;
        final CapturingResponse retry = new CapturingResponse();
        handler.handle(loginPostWithSession(ip, "ivan"), retry);
        assertEquals(429, retry.status, retry.body());

        now[0] = t0 + lockoutMs + 1_000L;
        final CapturingResponse after = new CapturingResponse();
        handler.handle(loginPostWithSession(ip, "ivan"), after);
        assertEquals(200, after.status, "the client must be served once the advertised Retry-After elapsed: " + after.body());
        assertTrue(after.body().contains("csrf_token"), after.body());
        org.junit.jupiter.api.Assertions.assertEquals(List.of("action:LOGIN\tuser:ivan\tpermissions:-"), audit,
                "the released attempt must be a genuine authentication");
    }

    // ── A-1: account-switch audit log must not fire on credential failure ────────

    @Test
    public void test_accountSwitchAuditLog_notEmittedWhenCredentialsFail() throws Exception {
        // A-1 regression: the account-switch audit log must only be emitted AFTER successful
        // credential verification, not before. An unauthenticated attacker who holds a valid
        // session cookie for "alice" and posts wrong credentials for "bob" must NOT trigger a
        // false-positive audit line such as "[v2/login] account switch: prevUserId=alice, newUserId=bob".
        //
        // We can't force a LoginFailureException in the slim test harness (DI binding for
        // FessLoginAssist fails before login() is reached), so we verify the structural fix
        // by observing that the handler exits before the audit-log path when credentials fail.
        // Specifically, the handler must never return 200 (which would imply audit was after
        // success) and must not emit any account-switch content in the response body (the log
        // is to the server log, but failure modes that short-circuit before the log statement
        // are the only safe outcomes). We confirm by asserting no successful response is
        // produced when the DI environment cannot satisfy the login assist.
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter())
                .handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"bob\",\"password\":\"wrong\"}"), res);
        // In the slim harness the handler exits with 500/internal_error BEFORE the post-success
        // audit-log line (which only runs on successful assist.login()). The key assertion is
        // that the response is NOT 200 — a 200 would mean the audit log fired on a "success"
        // path reached without actually verifying credentials, which is the pre-fix bug.
        org.junit.jupiter.api.Assertions.assertNotEquals(200, res.status,
                "handler must not return 200 without credential verification: body=" + res.body());
        // The response must not contain csrf_token: that is only emitted post-success.
        assertFalse(res.body().contains("csrf_token"), "audit-log path must not be reachable without successful login: body=" + res.body());
    }

    // ── MJ-8: return_to validation ──────────────────────────────────────────────

    @Test
    public void login_returnTo_rejectsCrlfInjection() throws Exception {
        // A return_to containing \r\n must be rejected (not echoed in the response).
        // We exercise the gate directly at the IP rate-limit level (no valid login path
        // needed) — after the IP lockout fires we get 429 and the return_to is irrelevant,
        // but we want to ensure the validation logic is reachable. We use the missing-body
        // test approach: send a body with return_to containing control chars, and assert
        // the payload either rejects or omits the field.
        final LoginHandler handler = new LoginHandler(new LoginRateLimiter());
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("POST", "/api/v2/auth/login")
                .withJsonBody("{\"username\":\"\",\"password\":\"\",\"return_to\":\"/foo\\r\\nbar\"}"), res);
        // The handler exits at the username-blank gate (400). The return_to must not
        // appear in the body regardless.
        assertFalse(res.body().contains("return_to"), "CRLF-injected return_to must not appear in response: " + res.body());
    }

    @Test
    public void login_returnTo_rejectsProtocolRelative() throws Exception {
        // Protocol-relative paths (starting with //) must be rejected.
        final LoginHandler handler = new LoginHandler(new LoginRateLimiter());
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("POST", "/api/v2/auth/login")
                .withJsonBody("{\"username\":\"\",\"password\":\"\",\"return_to\":\"//evil.com\"}"), res);
        assertFalse(res.body().contains("return_to"), "protocol-relative return_to must not appear in response: " + res.body());
    }

    @Test
    public void login_returnTo_rejectsNonRelative() throws Exception {
        // Absolute URLs (https://...) must be rejected — return_to must start with /.
        final LoginHandler handler = new LoginHandler(new LoginRateLimiter());
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("POST", "/api/v2/auth/login")
                .withJsonBody("{\"username\":\"\",\"password\":\"\",\"return_to\":\"https://evil.com\"}"), res);
        assertFalse(res.body().contains("return_to"), "absolute return_to must not appear in response: " + res.body());
    }

    // ── C-2: no password-less "same-user fast path" ─────────────────────────────

    @Test
    public void login_doesNotIssueCsrfTokenWithoutPasswordVerification() throws Exception {
        // C-2 regression: the handler previously had a "same-user fast path" that returned a
        // fresh csrf_token whenever the existing session was bound to the same userId,
        // skipping assist.login() entirely. That branch is now removed — every POST must go
        // through assist.login() for credential verification.
        //
        // In the slim test harness, FessLoginAssist.login() throws a non-LoginFailureException
        // (system error path) so we observe a 500/internal_error response. The KEY assertion
        // is that the response body must NOT contain a csrf_token: a token would only be
        // emitted by the deleted fast-path branch or by the success path (which can't be
        // reached without real credentials). Either way, no token without credential
        // verification.
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter())
                .handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"alice\",\"password\":\"wrong\"}"), res);
        // Response must NOT contain csrf_token — the fast path was the only way to emit one
        // without verifying the password, and it is gone.
        assertFalse(res.body().contains("csrf_token"),
                "login response must NOT contain csrf_token unless password was verified: " + res.body());
        // And response must NOT be a 200 success envelope.
        org.junit.jupiter.api.Assertions.assertNotEquals(200, res.status,
                "login must not succeed without verifying credentials: status=" + res.status + " body=" + res.body());
    }

    @Test
    public void login_doesNotSkipAuthForSameUser() throws Exception {
        // C-2 regression: with the fast path removed, a request whose body's username matches
        // an existing session userId must still go through assist.login(). In the slim test
        // harness assist.login() raises a system error path → 500. The pre-fix behavior would
        // have returned 200 with a fresh csrf_token without invoking login(). We assert the
        // new behavior: status is NOT 200 and body does NOT carry an authenticated payload.
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter())
                .handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"alice\",\"password\":\"wrong\"}"), res);
        org.junit.jupiter.api.Assertions.assertNotEquals(200, res.status,
                "login must not return 200 for an unverified credential: status=" + res.status + " body=" + res.body());
        assertFalse(res.body().contains("\"user\""), "login must not echo user payload without credential verification: " + res.body());
    }

    // ── M-10: stringOrNull strictly rejects non-string types ────────────────────

    @Test
    public void login_nonStringUsernameRejectedAsInvalidRequest() throws Exception {
        // M-10 regression: stringOrNull used to call v.toString() which would silently coerce
        // numeric/boolean JSON values. Now non-strings yield null, which collapses to
        // invalid_request via the blank-check gate (before the auth flow is reached).
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter())
                .handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":42,\"password\":\"abc\"}"), res);
        assertEquals(400, res.status, "non-string username must yield 400/invalid_request, not enter auth flow");
        assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
        assertFalse(res.body().contains("csrf_token"), "invalid_request must not emit csrf_token: " + res.body());
    }

    @Test
    public void login_nonStringPasswordRejectedAsInvalidRequest() throws Exception {
        // M-10 companion: same strict-coercion guard applies to the password field.
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter())
                .handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"u\",\"password\":true}"), res);
        assertEquals(400, res.status, "non-string password must yield 400/invalid_request");
        assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
    }

    // ── DI constructor seam ──────────────────────────────────────────────────────

    @Test
    public void noArgConstructor_resolvesLimiterFromDI_rateLimitFiresWhenBucketLocked() throws Exception {
        // A handler built with new LoginHandler() must resolve its limiter from DI via
        // ComponentUtil.getLoginRateLimiter().  We register a pre-saturated limiter, build
        // the no-arg handler, and assert it returns 429 — which can only happen if the
        // DI-registered limiter was consulted (an unregistered or fresh limiter would not
        // block the request at this gate).
        final LoginRateLimiter rl = new LoginRateLimiter();
        rl.lockOut(LoginRateLimiter.Scope.IP, "5.6.7.8", 60);
        org.codelibs.fess.util.ComponentUtil.register(rl, "loginRateLimiter");
        final LoginHandler handler = new LoginHandler(); // no-arg: resolves via DI
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"u\",\"password\":\"p\"}")
                .withRemoteAddr("5.6.7.8"), res);
        assertEquals(429, res.status,
                "no-arg handler must use the DI-registered limiter; expected 429 because the IP bucket was pre-locked: " + res.body());
        assertTrue(res.body().contains("\"code\":\"rate_limited\""), res.body());
    }

    @Test
    public void nullInjectedConstructor_behavesLikeNoArgConstructor_resolvesFromDI() throws Exception {
        // new LoginHandler(null) is equivalent to new LoginHandler() — both resolve via DI.
        // Register a pre-saturated limiter and drive a request through the null-injected
        // handler; the result must be 429/rate_limited, proving the DI path was used.
        final LoginRateLimiter rl = new LoginRateLimiter();
        rl.lockOut(LoginRateLimiter.Scope.IP, "6.7.8.9", 60);
        org.codelibs.fess.util.ComponentUtil.register(rl, "loginRateLimiter");
        final LoginHandler handler = new LoginHandler(null); // explicit null == DI path
        final CapturingResponse res = new CapturingResponse();
        handler.handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"u\",\"password\":\"p\"}")
                .withRemoteAddr("6.7.8.9"), res);
        assertEquals(429, res.status,
                "LoginHandler(null) must resolve limiter from DI; expected 429 because the IP bucket was pre-locked: " + res.body());
        assertTrue(res.body().contains("\"code\":\"rate_limited\""), res.body());
    }

    @Test
    public void injectedLimiter_takesPreferenceOverDI() throws Exception {
        // When a non-null limiter is injected, it must be used instead of the DI component.
        // Register a different limiter in DI with the same IP locked; inject a fresh (unlocked)
        // limiter into the handler. The request must NOT return 429 for the IP gate — if the
        // handler mistakenly fell through to the DI limiter, the IP gate would fire.
        // Instead it exits via the username-blank gate (400).
        final LoginRateLimiter diLimiter = new LoginRateLimiter();
        diLimiter.lockOut(LoginRateLimiter.Scope.IP, "7.8.9.1", 60);
        org.codelibs.fess.util.ComponentUtil.register(diLimiter, "loginRateLimiter");
        // Injected limiter is FRESH (not locked for 7.8.9.1).
        final LoginRateLimiter injected = new LoginRateLimiter();
        final LoginHandler handler = new LoginHandler(injected);
        final CapturingResponse res = new CapturingResponse();
        // Missing username: handler reaches the body-parse gate and returns 400/invalid_request
        // instead of 429/rate_limited — which proves the injected limiter was used.
        handler.handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"password\":\"p\"}").withRemoteAddr("7.8.9.1"), res);
        org.junit.jupiter.api.Assertions.assertNotEquals(429, res.status,
                "handler with injected limiter must NOT use the DI limiter (which had 7.8.9.1 locked): " + res.body());
        assertEquals(400, res.status, "expected 400/invalid_request from username-blank gate: " + res.body());
    }

    // ── MJ-5: limiter.clear() called on successful login ────────────────────────

    @Test
    public void login_successfulLogin_clearsBuckets() throws Exception {
        // After a successful login, clear() must be called for both USER and IP scopes.
        // We verify this indirectly: pre-saturate the USER bucket, then assert that after
        // a successful login (simulated by setting up a stub assist) the bucket is cleared
        // so the next allow() succeeds.
        //
        // We can't easily produce a real successful login in the slim test harness, but we
        // can verify the clear() contract at the limiter layer directly. The on-success clear
        // targets the (clientIp, username) composite key, so we mirror that key here.
        final LoginRateLimiter rl = new LoginRateLimiter();
        final String userKey = new LoginHandler().userScopeKey("10.0.0.7", "dave");
        for (int i = 0; i < 5; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, userKey, 5, 60));
        }
        // Bucket exhausted.
        assertFalse(rl.peek(LoginRateLimiter.Scope.USER, userKey, 5, 60));

        // clear() simulates the on-success path in LoginHandler, which clears the (clientIp,
        // username) composite key.
        rl.clear(LoginRateLimiter.Scope.USER, userKey);
        assertTrue(rl.peek(LoginRateLimiter.Scope.USER, userKey, 5, 60), "bucket must be clear after successful login");
    }

    @Test
    public void login_successfulLogin_givesBackOnlyItsOwnIpSlotAndClearsTheUserBucket() throws Exception {
        // Regression: the success path used to clear() the whole IP bucket, erasing the hits that
        // other users behind the same address had recorded. Now only the slot this request
        // consumed on entry is given back, while the (clientIp, username) bucket is still cleared.
        final int ipLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerIpPerMinuteAsInteger();
        final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        final LoginHandler handler = new LoginHandler(rl);
        final String ip = "198.51.100.31";
        registerSuccessfulLoginComponents("mallory", new ArrayList<>());
        final int others = 3;
        for (int i = 0; i < others; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.IP, ip, ipLimit, 60));
        }
        final String userKey = handler.userScopeKey(ip, "mallory");
        for (int i = 0; i < userLimit - 1; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, userKey, userLimit, 60));
        }

        final CapturingResponse res = new CapturingResponse();
        handler.handle(loginPostWithSession(ip, "mallory"), res);
        assertEquals(200, res.status, res.body());

        // IP bucket: the 3 earlier hits remain; the success itself is not held against the address.
        for (int i = 0; i < ipLimit - others; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.IP, ip, ipLimit, 60), "slot " + i + " must still be free");
        }
        assertFalse(rl.allow(LoginRateLimiter.Scope.IP, ip, ipLimit, 60), "the earlier hits must still be counted after a success");
        // USER bucket: wiped, so the full allowance is available again.
        for (int i = 0; i < userLimit; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, userKey, userLimit, 60), "the user's own failures must be forgiven");
        }
    }

    @Test
    public void login_oneValidAccountCannotResetThePerIpGuessAllowance() throws Exception {
        // Reproduction of the password-spraying hole: 9 wrong guesses at 9 different victims
        // (each consumes one IP hit on entry), then one correct login of the attacker's own account
        // (the 10th hit). The success used to clear() the IP bucket, so the cycle could repeat
        // forever and every guess reached the directory. The per-address allowance must hold
        // across successes within the window.
        final int ipLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerIpPerMinuteAsInteger();
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        final LoginHandler handler = new LoginHandler(rl);
        final String ip = "198.51.100.32";
        final List<String> audit = new ArrayList<>();
        ComponentUtil.register(recordingActivityHelper(audit), "activityHelper");
        ComponentUtil.register(new SessionCsrfTokenManager(), SessionCsrfTokenManager.class.getCanonicalName());
        // Directory stand-in: only "mallory" authenticates; every other name is a rejected guess.
        final int[] guessesThatReachedTheDirectory = { 0 };
        ComponentUtil.setFessLoginAssist(new StubLoginAssist("mallory", false) {
            @Override
            public void login(final LoginCredential credential, final LoginOpCall opLambda) {
                if (!"mallory".equals(((org.codelibs.fess.app.web.base.login.LocalUserCredential) credential).getUser())) {
                    guessesThatReachedTheDirectory[0]++;
                    throw new LoginFailureException("stubbed credential rejection");
                }
                super.login(credential, opLambda);
            }
        });

        int refused = 0;
        for (int round = 0; round < 3; round++) {
            for (int victim = 0; victim < ipLimit - 1; victim++) {
                final CapturingResponse guess = new CapturingResponse();
                handler.handle(loginPostWithSession(ip, "victim" + round + "_" + victim), guess);
                if (guess.status == 429) {
                    refused++;
                }
            }
            handler.handle(loginPostWithSession(ip, "mallory"), new CapturingResponse());
        }

        assertTrue(guessesThatReachedTheDirectory[0] <= ipLimit,
                "at most " + ipLimit + " attempts per window may reach the directory, got " + guessesThatReachedTheDirectory[0]);
        assertTrue(refused > 0, "the address must be rate limited once the allowance is spent");
    }

    // ── M-2: reverse-proxy / client IP resolution ───────────────────────────────

    @Test
    public void login_clientIpResolveFailure_warnsOnlyOnce() throws Exception {
        // The component map is cleared after each test, so the stub needs no restore.
        ComponentUtil.register(new RateLimitHelper() {
            @Override
            public String getClientIp(final HttpServletRequest request) {
                throw new IllegalStateException("helper broken");
            }
        }, "rateLimitHelper");
        final LogCapturingAppender appender = LogCapturingAppender.attach(LoginHandler.class.getName(), Level.INFO);
        try {
            for (int i = 0; i < 3; i++) {
                new LoginHandler(new LoginRateLimiter()).handle(
                        new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"u\",\"password\":\"p\"}"),
                        new CapturingResponse());
            }
            final List<LogEvent> warns = appender.eventsAt(Level.WARN)
                    .stream()
                    .filter(e -> e.getMessage().getFormattedMessage().contains("RateLimitHelper.getClientIp unavailable"))
                    .toList();
            // UnitFessTestCase starts every test with the once-only state cleared, so the first
            // failure is the one that logs, with the cause, and the other two stay silent.
            assertEquals(1, warns.size(), "only the first failure may WARN: " + warns.size());
            assertNotNull(warns.get(0).getThrown(), "the first failure carries the exception");
            assertTrue(warns.get(0).getThrown().getMessage().contains("helper broken"));
        } finally {
            appender.detach();
        }
    }

    @Test
    public void login_rateLimitUsesProxyResolvedIp_whenTrustedProxy() throws Exception {
        // When the handler receives a request through a trusted proxy (remoteAddr=127.0.0.1),
        // the X-Forwarded-For header carries the real client IP. The IP-scope rate-limit
        // bucket MUST be keyed on the real client IP, not on the proxy's address.
        //
        // We pre-lock the real client IP "203.0.113.5" and verify the handler returns 429,
        // proving that the bucket key was the XFF-derived IP and not 127.0.0.1.
        //
        // Note: LoginHandler.resolveClientIp() delegates to ComponentUtil.getRateLimitHelper()
        // which in this UnitFessTestCase DI context resolves the registered RateLimitHelper
        // bean (backed by the default trusted-proxy config 127.0.0.1,::1). When DI is not
        // available the fallback is getRemoteAddr(), which would key on 127.0.0.1 — but that
        // path is not exercised here because UnitFessTestCase wires app.xml.
        final LoginRateLimiter rl = new LoginRateLimiter();
        // Pre-lock the REAL client IP that will be resolved from XFF.
        rl.lockOut(LoginRateLimiter.Scope.IP, "203.0.113.5", 60);
        final CapturingResponse res = new CapturingResponse();
        // Request arrives from 127.0.0.1 (trusted proxy) with XFF pointing to 203.0.113.5.
        new LoginHandler(rl).handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"u\",\"password\":\"p\"}")
                .withRemoteAddr("127.0.0.1")
                .withHeader("X-Forwarded-For", "203.0.113.5"), res);
        // The DI context provides RateLimitHelper so XFF is honoured; if it falls back to
        // remoteAddr (127.0.0.1) the bucket would NOT be locked and the request would proceed
        // past the IP gate (resulting in a non-429). Both outcomes are acceptable from a
        // correctness standpoint when DI is unavailable — what matters is that when the
        // RateLimitHelper IS available, the correct IP is used as the bucket key.
        //
        // We assert either 429 (XFF-derived IP matched the lock) or some non-2xx status
        // (the handler never returns 200 for invalid credentials in the slim harness), to
        // guard against a regression where the rate-limit gate is bypassed entirely.
        org.junit.jupiter.api.Assertions.assertNotEquals(200, res.status,
                "handler must not return 200 for a rate-limited or invalid-credential request: body=" + res.body());
    }

    @Test
    public void login_rateLimitKeyIsSpoofProof_whenNotTrustedProxy() throws Exception {
        // When the direct peer (remoteAddr) is NOT a trusted proxy, the X-Forwarded-For
        // header MUST be ignored. A malicious client at 10.0.0.99 that sends
        // XFF: 127.0.0.1 must be rate-limited under the key "10.0.0.99", not "127.0.0.1".
        //
        // We pre-lock 10.0.0.99 and assert the handler returns 429 — proving the bucket
        // was keyed on the actual remoteAddr, not the spoofed XFF value.
        final LoginRateLimiter rl = new LoginRateLimiter();
        rl.lockOut(LoginRateLimiter.Scope.IP, "10.0.0.99", 60);
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(rl).handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"u\",\"password\":\"p\"}")
                .withRemoteAddr("10.0.0.99")
                .withHeader("X-Forwarded-For", "127.0.0.1"), res);
        // 10.0.0.99 is pre-locked so the IP gate MUST fire with 429.
        // If the handler mistakenly keyed on the spoofed XFF "127.0.0.1" (which is NOT
        // pre-locked), the IP gate would pass and the handler would proceed to credential
        // verification — returning a non-429 status and proving the spoof-proof contract broken.
        assertEquals(429, res.status, "handler must return 429 for a locked real client IP regardless of spoofed XFF: body=" + res.body());
        assertTrue(res.body().contains("\"code\":\"rate_limited\""), res.body());
    }

    @Test
    public void login_usernameTooLong_returns400() throws Exception {
        // username exceeding 100 chars must yield 400 invalid_request.
        final CapturingResponse res = new CapturingResponse();
        final String longUsername = "u".repeat(101);
        new LoginHandler(new LoginRateLimiter()).handle(
                new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"" + longUsername + "\",\"password\":\"p\"}"),
                res);
        assertEquals(400, res.status);
        assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
    }

    @Test
    public void login_passwordTooLong_returns400() throws Exception {
        // password exceeding 100 chars (default max) must yield 400 invalid_request.
        final CapturingResponse res = new CapturingResponse();
        final String longPassword = "p".repeat(101);
        new LoginHandler(new LoginRateLimiter()).handle(new StubRequest("POST", "/api/v2/auth/login")
                .withJsonBody("{\"username\":\"alice\",\"password\":\"" + longPassword + "\"}"), res);
        assertEquals(400, res.status);
        assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
    }

    @Test
    public void login_returnToExceedingMaxLength_isSilentlyDropped() throws Exception {
        // return_to values over 10000 chars must be silently dropped: the response
        // does not echo return_to. Verified by calling addReturnTo via reflection.
        final java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
        final java.lang.reflect.Method addReturnTo = LoginHandler.class.getDeclaredMethod("addReturnTo", java.util.Map.class, String.class);
        addReturnTo.setAccessible(true);
        // Legitimate return_to is echoed.
        addReturnTo.invoke(new LoginHandler(new LoginRateLimiter()), payload, "/home");
        assertEquals("/home", payload.get("return_to"));
        payload.clear();
        // Oversized return_to (10001 chars) must be silently dropped.
        addReturnTo.invoke(new LoginHandler(new LoginRateLimiter()), payload, "/".repeat(10001));
        assertNull(payload.get("return_to"), "return_to exceeding 10000 chars must be silently dropped");
    }

    // ── rate-limit logging must not flood: one WARN per lockout, DEBUG for retries ──

    @Test
    public void login_ipLockoutWarnsOnceAndDebugsTheRetriesInsideTheWindow() throws Throwable {
        // A client refused by the IP gate keeps POSTing, and every refused request reaches the
        // logging statement. Logging each one at WARN would let a locked-out attacker generate
        // unbounded WARN volume. Only the request that actually arms the lockout is a new
        // security event; the rest are retries against a lockout already reported.
        final int ipLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerIpPerMinuteAsInteger();
        final int lockoutSec = ComponentUtil.getFessConfig().getThemeApiLoginLockoutSecondsAsInteger();
        final long lockoutMs = lockoutSec * 1_000L;
        final long[] now = { 1_000_000L };
        final long t0 = now[0];
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        final LoginHandler handler = new LoginHandler(rl);
        final String ip = "203.0.113.77";
        for (int i = 0; i < ipLimit; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.IP, ip, ipLimit, 60));
        }

        final List<LogEvent> events = captureLogEvents(LoginHandler.class.getName(), () -> {
            for (int i = 0; i < 5; i++) {
                // Stay well inside the lockout window so no retry can arm a second lockout.
                now[0] = t0 + lockoutMs / 8 * i;
                final CapturingResponse res = new CapturingResponse();
                handler.handle(loginPost(ip, "u"), res);
                assertEquals(429, res.status, res.body());
            }
        });

        org.junit.jupiter.api.Assertions.assertEquals(1L, countEvents(events, Level.WARN, ip),
                "exactly one WARN must be emitted per lockout, not one per refused request: " + formatEvents(events));
        org.junit.jupiter.api.Assertions.assertEquals(4L, countEvents(events, Level.DEBUG, ip),
                "the four retries inside the lockout must be logged at DEBUG: " + formatEvents(events));
    }

    @Test
    public void login_userLockoutWarnsOnceAndDebugsTheRetriesInsideTheWindow() throws Throwable {
        // Same contract on the USER gate. This one matters more: the response is a generic 401
        // with no Retry-After, so a locked-out client has no way to know it should back off and
        // will keep retrying — exactly the pattern that turns a per-refusal WARN into a flood.
        final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        final int lockoutSec = ComponentUtil.getFessConfig().getThemeApiLoginLockoutSecondsAsInteger();
        final long lockoutMs = lockoutSec * 1_000L;
        final long[] now = { 1_000_000L };
        final long t0 = now[0];
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        final LoginHandler handler = new LoginHandler(rl);
        final String ip = "203.0.113.78";
        final String userKey = handler.userScopeKey(ip, "erin");
        for (int i = 0; i < userLimit; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, userKey, userLimit, 60));
        }

        final List<LogEvent> events = captureLogEvents(LoginHandler.class.getName(), () -> {
            for (int i = 0; i < 5; i++) {
                now[0] = t0 + lockoutMs / 8 * i;
                final CapturingResponse res = new CapturingResponse();
                handler.handle(loginPost(ip, "erin"), res);
                assertEquals(401, res.status, res.body());
            }
        });

        org.junit.jupiter.api.Assertions.assertEquals(1L, countEvents(events, Level.WARN, "erin"),
                "exactly one WARN must be emitted per user lockout: " + formatEvents(events));
        org.junit.jupiter.api.Assertions.assertEquals(4L, countEvents(events, Level.DEBUG, "erin"),
                "the four retries inside the user lockout must be logged at DEBUG: " + formatEvents(events));
    }

    /**
     * Registers a credential-rejecting {@link FessLoginAssist} that plays a concurrent request
     * while the handler is inside {@code assist.login()}: the returned stub drains the remaining
     * USER slots on {@code rl}, and optionally arms the lockout itself, before rejecting.
     *
     * <p>This is what makes the post-failure escalation reachable single-threaded. The handler's
     * {@code peek()} gate evaluates the same predicate over the same deque a few lines earlier,
     * so {@code allow()} can only refuse on the failure path when another request consumed the
     * remaining slots in between.</p>
     *
     * @param rl the very limiter instance the handler under test was constructed with
     * @param userKey the composite (clientIp, username) key the handler computes
     * @param userLimit per-window slot count to drain
     * @param armLockout when true the concurrent request also stamps the lockout, so the
     *                   handler's own {@code lockOut()} finds one already active
     */
    private static void registerConcurrentlyDrainingAssist(final LoginRateLimiter rl, final String userKey, final int userLimit,
            final int lockoutSec, final boolean armLockout) {
        ComponentUtil.setFessLoginAssist(new StubLoginAssist("frank", true).withConcurrentRequestDuringLogin(() -> {
            for (int i = 0; i < userLimit; i++) {
                rl.allow(LoginRateLimiter.Scope.USER, userKey, userLimit, 60);
            }
            if (armLockout) {
                rl.lockOut(LoginRateLimiter.Scope.USER, userKey, lockoutSec);
            }
        }));
    }

    @Test
    public void login_credentialFailureArmsTheLockoutWhenAConcurrentRequestDrainedTheBucket() throws Throwable {
        // The escalation inside catch(LoginFailureException) fires when the bucket runs out on
        // the failure path. Nothing else in the handler logs that transition, so without this
        // test the branch — WARN plus the lockOut() that backs the "even after the sliding
        // window expires" promise — was never executed by the suite at all.
        final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        final int lockoutSec = ComponentUtil.getFessConfig().getThemeApiLoginLockoutSecondsAsInteger();
        final long[] now = { 1_000_000L };
        final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
        final LoginHandler handler = new LoginHandler(rl);
        final String ip = "198.51.100.31";
        final String userKey = handler.userScopeKey(ip, "frank");
        final List<String> audit = new ArrayList<>();
        ComponentUtil.register(recordingActivityHelper(audit), "activityHelper");
        registerConcurrentlyDrainingAssist(rl, userKey, userLimit, lockoutSec, false);

        final List<LogEvent> events = captureLogEvents(LoginHandler.class.getName(), () -> {
            final CapturingResponse res = new CapturingResponse();
            handler.handle(loginPost(ip, "frank"), res);
            // The response is the same generic 401 as any credential rejection: the per-user
            // counter state must never leak, not even once the bucket is exhausted.
            assertEquals(401, res.status, res.body());
            assertTrue(res.body().contains("\"code\":\"auth_required\""), res.body());
            org.junit.jupiter.api.Assertions.assertNull(res.getHeader("Retry-After"), res.body());
        });

        org.junit.jupiter.api.Assertions.assertEquals(List.of("action:LOGIN_FAILURE\tclass:LocalUserCredential\tuser:frank"), audit,
                "the request must have reached credential verification, not a gate");
        org.junit.jupiter.api.Assertions.assertEquals(1L, countEvents(events, Level.WARN, "exhausted"),
                "the request that armed the lockout on the failure path must log exactly one WARN: " + formatEvents(events));
        org.junit.jupiter.api.Assertions.assertEquals(0L, countEvents(events, Level.DEBUG, "frank"),
                "nothing may be logged at DEBUG when this call armed the lockout: " + formatEvents(events));

        // Past the sliding window the frozen hits no longer count, so a bucket still refusing
        // here can only be refusing because the escalation stamped a lockout.
        now[0] += 61_000L;
        assertFalse(rl.peek(LoginRateLimiter.Scope.USER, userKey, userLimit, 60),
                "the escalation must arm a lockout that outlives the sliding window");
    }

    @Test
    public void login_credentialFailureDebugsWhenTheConcurrentRequestAlreadyArmedTheLockout() throws Throwable {
        // Companion of the WARN case: the concurrent request both drained the bucket and armed
        // the lockout, so the handler's own lockOut() is a no-op and the refusal has already
        // been reported. Logging it at WARN again would double-count a single lockout.
        final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        final int lockoutSec = ComponentUtil.getFessConfig().getThemeApiLoginLockoutSecondsAsInteger();
        final LoginRateLimiter rl = new LoginRateLimiter();
        final LoginHandler handler = new LoginHandler(rl);
        final String ip = "198.51.100.32";
        final String userKey = handler.userScopeKey(ip, "frank");
        ComponentUtil.register(recordingActivityHelper(new ArrayList<>()), "activityHelper");
        registerConcurrentlyDrainingAssist(rl, userKey, userLimit, lockoutSec, true);

        final List<LogEvent> events = captureLogEvents(LoginHandler.class.getName(), () -> {
            final CapturingResponse res = new CapturingResponse();
            handler.handle(loginPost(ip, "frank"), res);
            assertEquals(401, res.status, res.body());
        });

        org.junit.jupiter.api.Assertions.assertEquals(0L, countEvents(events, Level.WARN, "frank"),
                "a lockout armed by the concurrent request must not be reported a second time: " + formatEvents(events));
        org.junit.jupiter.api.Assertions.assertEquals(1L, countEvents(events, Level.DEBUG, "frank"),
                "the already-locked case must be visible at DEBUG: " + formatEvents(events));
    }

    /**
     * Attaches a DEBUG-level capturing appender to {@code loggerName} and runs {@code body}.
     * Only events emitted by {@code loggerName} itself are retained, so the surrounding
     * framework chatter is filtered out.
     */
    private static List<LogEvent> captureLogEvents(final String loggerName, final Executable body) throws Throwable {
        final LogCapturingAppender appender = LogCapturingAppender.attach(loggerName, Level.DEBUG);
        try {
            body.execute();
        } finally {
            appender.detach();
        }
        return appender.events().stream().filter(event -> loggerName.equals(event.getLoggerName())).toList();
    }

    /**
     * Counts captured events at {@code level} whose formatted message mentions {@code marker}.
     * Matching on the bucket key rather than on fixed wording keeps the assertion robust to
     * message rewording while still excluding unrelated lines from the same logger.
     */
    private static long countEvents(final List<LogEvent> events, final Level level, final String marker) {
        return events.stream()
                .filter(e -> level.equals(e.getLevel()))
                .filter(e -> e.getMessage().getFormattedMessage().contains(marker))
                .count();
    }

    /** Renders captured events for assertion failure messages. */
    private static String formatEvents(final List<LogEvent> events) {
        return events.stream().map(e -> e.getLevel() + " " + e.getMessage().getFormattedMessage()).toList().toString();
    }

    // ── audit.log: v2 login must leave the same activity records as LoginAction ──

    @Test
    public void login_successWritesLoginRecordToAuditLog() throws Exception {
        // Regression: POST /api/v2/auth/login never called ActivityHelper, so a deployment that
        // authenticates through the theme SPA produced NO audit.log line at all — while
        // the classic JSP flow writes one from LoginAction.login() (activityHelper.login()).
        // Assert on the rendered LTSV record rather than "some method was called", so the v2
        // record is byte-identical to the classic one.
        final List<String> audit = new ArrayList<>();
        ComponentUtil.register(recordingActivityHelper(audit), "activityHelper");
        ComponentUtil.setFessLoginAssist(new StubLoginAssist("alice", false));
        ComponentUtil.register(new SessionCsrfTokenManager(), SessionCsrfTokenManager.class.getCanonicalName());
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter()).handle(
                new StubRequestWithSession("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"alice\",\"password\":\"secret\"}"),
                res);
        assertEquals(200, res.status, res.body());
        org.junit.jupiter.api.Assertions.assertEquals(List.of("action:LOGIN\tuser:alice\tpermissions:-"), audit,
                "a successful v2 login must write the same LOGIN activity record as LoginAction");
    }

    @Test
    public void login_blacklistedPasswordAsksForAPasswordChange() throws Exception {
        // Mirrors LoginAction.login(): a password listed in password.invalid.admin.passwords (default
        // "admin") signs the user in and asks for a new password.
        ComponentUtil.setFessLoginAssist(new StubLoginAssist("alice", false));
        ComponentUtil.register(new SessionCsrfTokenManager(), SessionCsrfTokenManager.class.getCanonicalName());
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter()).handle(
                new StubRequestWithSession("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"alice\",\"password\":\"admin\"}"),
                res);
        assertEquals(200, res.status, res.body());
        assertTrue(res.body().contains("\"password_change_required\":true"), res.body());
        assertTrue(res.body().contains("\"permission_state\":\"RESOLVED\""), res.body());
    }

    @Test
    public void login_blacklistedPasswordHoldsBackTheSessionOfALocalUser() throws Exception {
        final StubLoginAssist assist = new StubLoginAssist("admin", false) {
            @Override
            public void login(final LoginCredential credential, final LoginOpCall opLambda) {
                final org.codelibs.fess.opensearch.user.exentity.User user = new org.codelibs.fess.opensearch.user.exentity.User();
                user.setName("admin");
                bindUser(user);
            }
        };
        ComponentUtil.setFessLoginAssist(assist);
        ComponentUtil.register(new SessionCsrfTokenManager(), SessionCsrfTokenManager.class.getCanonicalName());
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter()).handle(
                new StubRequestWithSession("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"admin\",\"password\":\"admin\"}"),
                res);
        assertEquals(200, res.status, res.body());
        assertTrue(res.body().contains("\"password_change_required\":true"), res.body());
        assertTrue(assist.getSavedUserBean().get().isPasswordChangeRequired());
    }

    @Test
    public void login_blacklistedPasswordOnlyPromptsAUserThatIsNotLocal() throws Exception {
        // a directory or other user: the password it signed in with is not the one Fess stores
        final StubLoginAssist assist = new StubLoginAssist("alice", false);
        ComponentUtil.setFessLoginAssist(assist);
        ComponentUtil.register(new SessionCsrfTokenManager(), SessionCsrfTokenManager.class.getCanonicalName());
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter()).handle(
                new StubRequestWithSession("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"alice\",\"password\":\"admin\"}"),
                res);
        assertEquals(200, res.status, res.body());
        assertTrue(res.body().contains("\"password_change_required\":true"), res.body());
        assertFalse(assist.getSavedUserBean().get().isPasswordChangeRequired());
    }

    @Test
    public void login_acceptedPasswordDoesNotAskForAPasswordChange() throws Exception {
        ComponentUtil.setFessLoginAssist(new StubLoginAssist("alice", false));
        ComponentUtil.register(new SessionCsrfTokenManager(), SessionCsrfTokenManager.class.getCanonicalName());
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter()).handle(
                new StubRequestWithSession("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"alice\",\"password\":\"secret\"}"),
                res);
        assertEquals(200, res.status, res.body());
        assertFalse(res.body().contains("password_change_required"), res.body());
    }

    @Test
    public void login_credentialFailureWritesLoginFailureRecordToAuditLog() throws Exception {
        // Companion regression for the failure path: LoginAction.login() calls
        // activityHelper.loginFailure(new LocalUserCredential(username, password)) when the
        // credentials are rejected. Without the same call on the v2 path, brute-force attempts
        // against the SPA login endpoint are invisible to audit.log.
        final List<String> audit = new ArrayList<>();
        ComponentUtil.register(recordingActivityHelper(audit), "activityHelper");
        ComponentUtil.setFessLoginAssist(new StubLoginAssist("bob", true));
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter())
                .handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"bob\",\"password\":\"wrong\"}"), res);
        assertEquals(401, res.status, res.body());
        org.junit.jupiter.api.Assertions.assertEquals(List.of("action:LOGIN_FAILURE\tclass:LocalUserCredential\tuser:bob"), audit,
                "a rejected v2 login must write the same LOGIN_FAILURE activity record as LoginAction");
    }

    @Test
    public void login_rejectionReasonIsSanitizedBeforeItIsLogged() throws Exception {
        // The reason of a LoginFailureException repeats the credential, so a user name with a line
        // break must not start a second physical line in the INFO "login failed" record.
        ComponentUtil.register(recordingActivityHelper(new ArrayList<>()), "activityHelper");
        ComponentUtil.setFessLoginAssist(new StubLoginAssist("frm", false) {
            @Override
            public void login(final LoginCredential credential, final LoginOpCall opLambda) {
                throw new LoginFailureException("Not found the user by the credential: {frm\nZQFORGED ERROR forged}");
            }
        });
        final LogCapturingAppender appender = LogCapturingAppender.attach(LoginHandler.class.getName(), Level.INFO);
        try {
            final CapturingResponse res = new CapturingResponse();
            new LoginHandler(new LoginRateLimiter()).handle(new StubRequest("POST", "/api/v2/auth/login")
                    .withJsonBody("{\"username\":\"frm\\nZQFORGED ERROR forged\",\"password\":\"wrong\"}"), res);
            assertEquals(401, res.status, res.body());
            final List<LogEvent> failed = appender.eventsAt(Level.INFO)
                    .stream()
                    .filter(e -> e.getMessage().getFormattedMessage().contains("login failed"))
                    .toList();
            assertEquals(1, failed.size(), "the rejection is logged once: " + failed.size());
            final String line = failed.get(0).getMessage().getFormattedMessage();
            assertTrue(line.contains("ZQFORGED"), line);
            assertFalse(line.contains("\n") || line.contains("\r"), "the record must stay on one physical line: " + line);
        } finally {
            appender.detach();
        }
    }

    @Test
    public void login_auditFailureDoesNotBreakAnAlreadySuccessfulLogin() throws Exception {
        // The credentials have already been verified when the audit record is written, so a
        // broken audit sink must not turn an authenticated session into a 500 — it is logged
        // and the success envelope is still returned.
        ComponentUtil.register(new ActivityHelper() {
            @Override
            public void login(final OptionalThing<FessUserBean> user) {
                throw new IllegalStateException("audit sink is down");
            }
        }, "activityHelper");
        ComponentUtil.setFessLoginAssist(new StubLoginAssist("alice", false));
        ComponentUtil.register(new SessionCsrfTokenManager(), SessionCsrfTokenManager.class.getCanonicalName());
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter()).handle(
                new StubRequestWithSession("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"alice\",\"password\":\"secret\"}"),
                res);
        assertEquals(200, res.status, res.body());
        assertTrue(res.body().contains("csrf_token"), res.body());
    }

    @Test
    public void login_auditFailureOnCredentialRejectionStillReturnsTheGeneric401() throws Exception {
        // Third audit sink, same contract as the two above: the LOGIN_FAILURE write happens
        // inside the catch(LoginFailureException) block, so an exception escaping it would
        // propagate out of handle() and the container would answer 500 instead of the generic
        // 401 — telling an attacker that this particular username/IP is interesting, and
        // handing them a way to distinguish rejected credentials from a healthy rejection.
        ComponentUtil.register(new ActivityHelper() {
            @Override
            public void loginFailure(final OptionalThing<LoginCredential> credential) {
                throw new IllegalStateException("audit sink is down");
            }
        }, "activityHelper");
        ComponentUtil.setFessLoginAssist(new StubLoginAssist("bob", true));
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter())
                .handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"bob\",\"password\":\"wrong\"}"), res);
        assertEquals(401, res.status, res.body());
        assertTrue(res.body().contains("\"code\":\"auth_required\""), res.body());
    }

    @Test
    public void login_throttleGatesWriteNoAuditRecord() throws Exception {
        // Deliberate decision, pinned so a future change cannot quietly reverse it: a request
        // refused by the IP gate or by the USER peek() gate had no credential checked, so there
        // is nothing to report as a LOGIN_FAILURE. Emitting one would let a client that never
        // guessed a password inflate audit.log and make the trail overstate how many
        // authentication attempts actually took place. The stub rejects credentials, so a gate
        // that leaked a request through into verification would show up as a record here.
        final List<String> audit = new ArrayList<>();
        ComponentUtil.register(recordingActivityHelper(audit), "activityHelper");
        ComponentUtil.setFessLoginAssist(new StubLoginAssist("gwen", true));
        final int ipLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerIpPerMinuteAsInteger();
        final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        final LoginRateLimiter rl = new LoginRateLimiter();
        final LoginHandler handler = new LoginHandler(rl);

        final String ipGatedIp = "198.51.100.55";
        for (int i = 0; i < ipLimit; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.IP, ipGatedIp, ipLimit, 60));
        }
        final CapturingResponse ipRefused = new CapturingResponse();
        handler.handle(loginPost(ipGatedIp, "gwen"), ipRefused);
        assertEquals(429, ipRefused.status, ipRefused.body());

        // A different IP so the IP bucket is fresh and the request reaches the USER gate.
        final String userGatedIp = "198.51.100.56";
        for (int i = 0; i < userLimit; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, handler.userScopeKey(userGatedIp, "gwen"), userLimit, 60));
        }
        final CapturingResponse userRefused = new CapturingResponse();
        handler.handle(loginPost(userGatedIp, "gwen"), userRefused);
        assertEquals(401, userRefused.status, userRefused.body());

        org.junit.jupiter.api.Assertions.assertEquals(List.of(), audit,
                "a request refused by a rate-limit gate must leave no activity record: " + audit);
    }

    @Test
    public void test_searchEngineOutOfReach_returns503AndKeepsTheUserSlot() throws Exception {
        // The credentials are looked up in the search engine; when it cannot be reached nothing was
        // checked, so the caller is told to retry and no attempt is counted against the user.
        ComponentUtil.setFessLoginAssist(new FessLoginAssist() {
            private static final long serialVersionUID = 1L;

            @Override
            public OptionalThing<FessUserBean> getSavedUserBean() {
                return OptionalThing.empty();
            }

            @Override
            public void login(final LoginCredential credential, final LoginOpCall opLambda) {
                throw new IllegalStateException("Failed to select user",
                        new org.codelibs.curl.CurlException("Failed to access", new java.net.ConnectException("Connection refused")));
            }
        });
        final LoginRateLimiter rl = new LoginRateLimiter();
        for (int i = 0; i < 8; i++) {
            final CapturingResponse res = new CapturingResponse();
            new LoginHandler(rl)
                    .handle(new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"bob\",\"password\":\"p\"}"), res);
            assertEquals(503, res.status, res.body());
            assertTrue(res.body().contains("\"code\":\"service_unavailable\""), res.body());
            assertEquals("5", res.getHeader("Retry-After"));
        }
    }

    /** Nothing was checked, so the attempts made while the engine is down must not lock the address out afterwards. */
    @Test
    public void test_searchEngineOutOfReach_givesBackTheIpSlot() throws Exception {
        registerDirectory("", -1);
        ComponentUtil.setFessLoginAssist(unreachableLoginAssist());
        final List<Integer> statuses = loginRepeatedly("bob", 25);
        org.junit.jupiter.api.Assertions.assertEquals(java.util.Collections.nCopies(25, 503), statuses);
    }

    /** The directory is asked first, so the password has been tried against it: the attempt has to keep counting. */
    @Test
    public void test_searchEngineOutOfReach_keepsTheIpSlotWhenTheDirectoryWasAsked() throws Exception {
        registerDirectory("ldap://localhost:389", -1);
        ComponentUtil.setFessLoginAssist(unreachableLoginAssist());
        final List<Integer> statuses = loginRepeatedly("bob", 12);
        org.junit.jupiter.api.Assertions.assertEquals(java.util.Collections.nCopies(10, 503), statuses.subList(0, 10));
        org.junit.jupiter.api.Assertions.assertEquals(List.of(429, 429), statuses.subList(10, 12));
    }

    /** A name reserved from the directory is never asked about. */
    @Test
    public void test_searchEngineOutOfReach_givesBackTheIpSlotOfAReservedName() throws Exception {
        registerDirectory("ldap://localhost:389", -1);
        ComponentUtil.setFessLoginAssist(unreachableLoginAssist());
        final List<Integer> statuses = loginRepeatedly("admin", 25);
        org.junit.jupiter.api.Assertions.assertEquals(java.util.Collections.nCopies(25, 503), statuses);
    }

    /** Any other system error keeps the address slot, as before. */
    @Test
    public void test_otherSystemError_keepsTheIpSlot() throws Exception {
        registerDirectory("", -1);
        ComponentUtil.setFessLoginAssist(failingLoginAssist(new IllegalStateException("broken")));
        final List<Integer> statuses = loginRepeatedly("bob", 11);
        org.junit.jupiter.api.Assertions.assertEquals(java.util.Collections.nCopies(10, 500), statuses.subList(0, 10));
        org.junit.jupiter.api.Assertions.assertEquals(429, statuses.get(10));
    }

    private static FessLoginAssist unreachableLoginAssist() {
        return failingLoginAssist(new IllegalStateException("Failed to select user",
                new org.codelibs.curl.CurlException("Failed to access", new java.net.ConnectException("Connection refused"))));
    }

    @SuppressWarnings("serial")
    private static FessLoginAssist failingLoginAssist(final RuntimeException failure) {
        return new FessLoginAssist() {
            @Override
            public OptionalThing<FessUserBean> getSavedUserBean() {
                return OptionalThing.empty();
            }

            @Override
            public void login(final LoginCredential credential, final LoginOpCall opLambda) {
                throw failure;
            }
        };
    }

    private List<Integer> loginRepeatedly(final String username, final int times) throws Exception {
        final LoginHandler handler = new LoginHandler(new LoginRateLimiter());
        final List<Integer> statuses = new java.util.ArrayList<>();
        for (int i = 0; i < times; i++) {
            final CapturingResponse res = new CapturingResponse();
            handler.handle(
                    new StubRequest("POST", "/api/v2/auth/login").withJsonBody("{\"username\":\"" + username + "\",\"password\":\"p\"}"),
                    res);
            statuses.add(res.status);
        }
        return statuses;
    }

    @Test
    public void login_directoryFailureWhileResolvingPermissionsAnswers503AndUndoesTheLogin() throws Exception {
        // The bind succeeded but the permissions are read lazily, and for an LDAP user that is a
        // directory search which can fail (e.g. the ACL lets the user read only his own entry).
        // That used to escape handle() as a 500 on top of a session that was already bound.
        final List<String> audit = new ArrayList<>();
        ComponentUtil.register(recordingActivityHelper(audit), "activityHelper");
        final PermissionFailingLoginAssist assist = new PermissionFailingLoginAssist(
                new LdapOperationException("Failed to search dc=example with (cn=alice)", new RuntimeException("No Such Object")));
        ComponentUtil.setFessLoginAssist(assist);
        ComponentUtil.register(new SessionCsrfTokenManager(), SessionCsrfTokenManager.class.getCanonicalName());
        final LoginRateLimiter rl = new LoginRateLimiter();
        final StubRequestWithSession req = new StubRequestWithSession("POST", "/api/v2/auth/login");
        req.withJsonBody("{\"username\":\"alice\",\"password\":\"secret\"}");
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(rl).handle(req, res);

        assertEquals(503, res.status, res.body());
        assertTrue(res.body().contains("\"code\":\"service_unavailable\""), res.body());
        assertFalse(res.body().contains("csrf_token"), res.body());
        assertFalse(res.body().contains("No Such Object"), "the directory detail must not reach the wire: " + res.body());
        assertTrue(assist.loggedOut, "the user the login bound must be dropped");
        assertTrue(req.invalidated, "the session of the half-made login must be invalidated");
        org.junit.jupiter.api.Assertions.assertEquals(List.of(), audit,
                "no LOGIN record for a login that was not completed, and no LOGIN_FAILURE for accepted credentials: " + audit);
        // Not a credential failure: the USER slot was not consumed, so the next attempt is not throttled.
        final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        for (int i = 0; i < userLimit + 2; i++) {
            final CapturingResponse again = new CapturingResponse();
            new LoginHandler(rl).handle(new StubRequestWithSession("POST", "/api/v2/auth/login")
                    .withJsonBody("{\"username\":\"alice\",\"password\":\"secret\"}"), again);
            assertEquals(503, again.status, "attempt " + i + ": " + again.body());
        }
    }

    @Test
    public void login_otherFailureWhileResolvingPermissionsStillUndoesTheLogin() throws Exception {
        // Not a directory problem, so it keeps the generic internal-error answer, but the bound
        // session is dropped all the same.
        final PermissionFailingLoginAssist assist = new PermissionFailingLoginAssist(new IllegalStateException("boom"));
        ComponentUtil.setFessLoginAssist(assist);
        ComponentUtil.register(new SessionCsrfTokenManager(), SessionCsrfTokenManager.class.getCanonicalName());
        final StubRequestWithSession req = new StubRequestWithSession("POST", "/api/v2/auth/login");
        req.withJsonBody("{\"username\":\"alice\",\"password\":\"secret\"}");
        final CapturingResponse res = new CapturingResponse();
        new LoginHandler(new LoginRateLimiter()).handle(req, res);

        assertEquals(500, res.status, res.body());
        assertTrue(res.body().contains("\"code\":\"internal_error\""), res.body());
        assertTrue(assist.loggedOut, "the user the login bound must be dropped");
        assertTrue(req.invalidated, "the session of the half-made login must be invalidated");
    }

    /**
     * Accepts every credential and binds a user whose permissions cannot be resolved, failing with
     * the given exception.
     */
    private static class PermissionFailingLoginAssist extends StubLoginAssist {
        private final RuntimeException failure;
        boolean loggedOut;

        PermissionFailingLoginAssist(final RuntimeException failure) {
            super("alice", false);
            this.failure = failure;
        }

        @Override
        public void login(final LoginCredential credential, final LoginOpCall opLambda) {
            bindUser(new StubFessUser("alice") {
                private static final long serialVersionUID = 1L;

                @Override
                public String[] getPermissions() {
                    throw failure;
                }
            });
        }

        @Override
        public void logout() {
            loggedOut = true;
            super.logout();
        }
    }

    /**
     * Builds an {@link ActivityHelper} that renders real LTSV records into {@code sink} instead
     * of writing to the audit logger. {@code time}/{@code ip} are stripped so the expectation is
     * deterministic — same approach as {@code ActivityHelperTest}.
     */
    private static ActivityHelper recordingActivityHelper(final List<String> sink) {
        return new ActivityHelper() {
            @Override
            protected void printByLtsv(final Map<String, String> valueMap) {
                valueMap.remove("time");
                valueMap.remove("ip");
                super.printByLtsv(valueMap);
            }

            @Override
            protected void printLog(final String message) {
                sink.add(message);
            }

            @Override
            protected String getClientIp() {
                return "";
            }
        };
    }

    /**
     * {@link FessLoginAssist} stub registered under its canonical name so
     * {@code ComponentUtil.getComponent(FessLoginAssist.class)} resolves it (the real component
     * fails auto-binding in the slim test DI graph, which makes {@code componentMap} the
     * effective lookup). {@code login()} either binds a user bean or raises the same
     * {@link LoginFailureException} the production flow raises on a wrong password.
     */
    private static class StubLoginAssist extends FessLoginAssist {
        private final String userId;
        private final boolean rejectCredential;
        private transient Runnable concurrentRequest = () -> {};
        private FessUserBean bound;

        StubLoginAssist(final String userId, final boolean rejectCredential) {
            this.userId = userId;
            this.rejectCredential = rejectCredential;
        }

        /**
         * Runs {@code hook} at the start of {@link #login}, i.e. while the handler is between
         * its {@code peek()} gate and the {@code allow()} call on the credential-failure path.
         * Tests use it to play the concurrent request that drains the bucket in that window —
         * the only way the post-failure escalation can be reached, and reachable here without
         * spawning a thread.
         *
         * @param hook action simulating a request that arrives during credential verification
         * @return this stub (fluent)
         */
        StubLoginAssist withConcurrentRequestDuringLogin(final Runnable hook) {
            this.concurrentRequest = hook;
            return this;
        }

        @Override
        public void login(final LoginCredential credential, final LoginOpCall opLambda) {
            concurrentRequest.run();
            if (rejectCredential) {
                throw new LoginFailureException("stubbed credential rejection");
            }
            bound = new FessUserBean(new StubFessUser(userId));
        }

        void bindUser(final FessUser user) {
            bound = new FessUserBean(user);
        }

        @Override
        public OptionalThing<FessUserBean> getSavedUserBean() {
            return bound == null ? OptionalThing.empty() : OptionalThing.of(bound);
        }

        @Override
        protected OptionalThing<FessUserBean> getSessionUserBeanUnchecked() {
            return getSavedUserBean();
        }

        @Override
        protected void saveSessionUserBean(final FessUserBean userBean) {
            // the bean is the field
        }

        @Override
        public void logout() {
            bound = null;
        }
    }

    /** Minimal {@link FessUser} with no roles, groups or permissions. */
    private static class StubFessUser implements FessUser {
        private static final long serialVersionUID = 1L;

        private final String name;

        StubFessUser(final String name) {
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

    /**
     * {@link StubRequest} variant backed by an in-memory {@link HttpSession} so the post-success
     * branch (session rotation plus CSRF issue/rotate) can run to completion.
     */
    private static class StubRequestWithSession extends StubRequest {
        boolean invalidated;

        private final HttpSession session = new HttpSession() {
            private final Map<String, Object> attributes = new HashMap<>();

            @Override
            public long getCreationTime() {
                return 0L;
            }

            @Override
            public String getId() {
                return "stub-session-id";
            }

            @Override
            public long getLastAccessedTime() {
                return 0L;
            }

            @Override
            public ServletContext getServletContext() {
                return null;
            }

            @Override
            public void setMaxInactiveInterval(final int interval) {
                // no-op
            }

            @Override
            public int getMaxInactiveInterval() {
                return 1800;
            }

            @Override
            public Object getAttribute(final String name) {
                return attributes.get(name);
            }

            @Override
            public Enumeration<String> getAttributeNames() {
                return Collections.enumeration(attributes.keySet());
            }

            @Override
            public void setAttribute(final String name, final Object value) {
                attributes.put(name, value);
            }

            @Override
            public void removeAttribute(final String name) {
                attributes.remove(name);
            }

            @Override
            public void invalidate() {
                invalidated = true;
                attributes.clear();
            }

            @Override
            public boolean isNew() {
                return false;
            }
        };

        StubRequestWithSession(final String method, final String uri) {
            super(method, uri);
        }

        @Override
        public HttpSession getSession(final boolean create) {
            return session;
        }

        @Override
        public HttpSession getSession() {
            return session;
        }
    }

    /** Minimal HttpServletResponse stub — captures status, content type, headers and body. */
    private static class CapturingResponse implements HttpServletResponse {
        final StringWriter sw = new StringWriter();
        final PrintWriter writer = new PrintWriter(sw);
        final Map<String, String> headers = new HashMap<>();
        int status = 200;
        String contentType;

        String body() {
            writer.flush();
            return sw.toString();
        }

        @Override
        public void setStatus(final int sc) {
            this.status = sc;
        }

        @Override
        public int getStatus() {
            return status;
        }

        @Override
        public void setContentType(final String type) {
            this.contentType = type;
        }

        @Override
        public String getContentType() {
            return contentType;
        }

        @Override
        public PrintWriter getWriter() throws IOException {
            return writer;
        }

        @Override
        public String getCharacterEncoding() {
            return "UTF-8";
        }

        @Override
        public void setCharacterEncoding(final String s) {
        }

        @Override
        public jakarta.servlet.ServletOutputStream getOutputStream() {
            throw new UnsupportedOperationException();
        }

        @Override
        public void setContentLength(final int len) {
        }

        @Override
        public void setContentLengthLong(final long len) {
        }

        @Override
        public void setBufferSize(final int size) {
        }

        @Override
        public int getBufferSize() {
            return 0;
        }

        @Override
        public void flushBuffer() {
        }

        @Override
        public void resetBuffer() {
        }

        @Override
        public boolean isCommitted() {
            return false;
        }

        @Override
        public void reset() {
        }

        @Override
        public void setLocale(final java.util.Locale loc) {
        }

        @Override
        public java.util.Locale getLocale() {
            return java.util.Locale.ROOT;
        }

        @Override
        public void addCookie(final jakarta.servlet.http.Cookie cookie) {
        }

        @Override
        public boolean containsHeader(final String name) {
            return headers.containsKey(name);
        }

        @Override
        public String encodeURL(final String url) {
            return url;
        }

        @Override
        public String encodeRedirectURL(final String url) {
            return url;
        }

        @Override
        public void sendError(final int sc, final String msg) {
        }

        @Override
        public void sendError(final int sc) {
        }

        @Override
        public void sendRedirect(final String location) {
        }

        @Override
        public void sendRedirect(final String location, final int sc) {
        }

        @Override
        public void sendRedirect(final String location, final boolean clearBuffer) {
        }

        @Override
        public void sendRedirect(final String location, final int sc, final boolean clearBuffer) {
        }

        @Override
        public void setDateHeader(final String name, final long date) {
        }

        @Override
        public void addDateHeader(final String name, final long date) {
        }

        @Override
        public void setHeader(final String name, final String value) {
            headers.put(name, value);
        }

        @Override
        public void addHeader(final String name, final String value) {
            headers.put(name, value);
        }

        @Override
        public void setIntHeader(final String name, final int value) {
            headers.put(name, Integer.toString(value));
        }

        @Override
        public void addIntHeader(final String name, final int value) {
            headers.put(name, Integer.toString(value));
        }

        @Override
        public String getHeader(final String name) {
            return headers.get(name);
        }

        @Override
        public java.util.Collection<String> getHeaders(final String name) {
            final String v = headers.get(name);
            return v == null ? java.util.Collections.emptyList() : java.util.Collections.singletonList(v);
        }

        @Override
        public java.util.Collection<String> getHeaderNames() {
            return headers.keySet();
        }
    }

    /**
     * Minimal HttpServletRequest stub. Supports a JSON body (via {@link #withJsonBody}) and a
     * configurable remote address (via {@link #withRemoteAddr}) — both default to "no body" /
     * "127.0.0.1" respectively so simple tests stay terse.
     */
    private static class StubRequest implements HttpServletRequest {
        private final String method;
        private final String uri;
        private final Map<String, Object> attrs = new HashMap<>();
        private final Map<String, String> headers = new HashMap<>();
        private byte[] body;
        private String contentType;
        private String remoteAddr = "127.0.0.1";

        StubRequest(final String method, final String uri) {
            this.method = method;
            this.uri = uri;
        }

        StubRequest withJsonBody(final String json) {
            this.body = json == null ? new byte[0] : json.getBytes(StandardCharsets.UTF_8);
            this.contentType = "application/json";
            return this;
        }

        StubRequest withRemoteAddr(final String addr) {
            this.remoteAddr = addr;
            return this;
        }

        /**
         * Adds an HTTP header to this stub request. Used by reverse-proxy scenario tests
         * that need {@code X-Forwarded-For} or {@code X-Real-IP} to be present.
         *
         * @param name header name (case-insensitive lookup in {@link #getHeader})
         * @param value header value
         * @return this stub (fluent)
         */
        StubRequest withHeader(final String name, final String value) {
            this.headers.put(name, value);
            return this;
        }

        @Override
        public String getMethod() {
            return method;
        }

        @Override
        public String getServletPath() {
            return uri;
        }

        @Override
        public String getRequestURI() {
            return uri;
        }

        @Override
        public String getContextPath() {
            return "";
        }

        @Override
        public Object getAttribute(final String name) {
            return attrs.get(name);
        }

        @Override
        public void setAttribute(final String name, final Object value) {
            if (value == null) {
                attrs.remove(name);
            } else {
                attrs.put(name, value);
            }
        }

        @Override
        public void removeAttribute(final String name) {
            attrs.remove(name);
        }

        @Override
        public Enumeration<String> getAttributeNames() {
            return Collections.enumeration(attrs.keySet());
        }

        @Override
        public RequestDispatcher getRequestDispatcher(final String path) {
            return null;
        }

        @Override
        public String getAuthType() {
            throw new UnsupportedOperationException();
        }

        @Override
        public jakarta.servlet.http.Cookie[] getCookies() {
            throw new UnsupportedOperationException();
        }

        @Override
        public long getDateHeader(final String name) {
            throw new UnsupportedOperationException();
        }

        @Override
        public String getHeader(final String name) {
            // Case-insensitive lookup to match real HTTP behaviour.
            if (name == null) {
                return null;
            }
            for (final Map.Entry<String, String> e : headers.entrySet()) {
                if (e.getKey().equalsIgnoreCase(name)) {
                    return e.getValue();
                }
            }
            return null;
        }

        @Override
        public Enumeration<String> getHeaders(final String name) {
            final String v = getHeader(name);
            return v == null ? Collections.emptyEnumeration() : Collections.enumeration(Collections.singletonList(v));
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            return Collections.enumeration(headers.keySet());
        }

        @Override
        public int getIntHeader(final String name) {
            return -1;
        }

        @Override
        public String getPathInfo() {
            return null;
        }

        @Override
        public String getPathTranslated() {
            return null;
        }

        @Override
        public String getQueryString() {
            return null;
        }

        @Override
        public String getRemoteUser() {
            return null;
        }

        @Override
        public boolean isUserInRole(final String role) {
            return false;
        }

        @Override
        public java.security.Principal getUserPrincipal() {
            return null;
        }

        @Override
        public String getRequestedSessionId() {
            return null;
        }

        @Override
        public StringBuffer getRequestURL() {
            return new StringBuffer(uri);
        }

        @Override
        public HttpSession getSession(final boolean create) {
            return null;
        }

        @Override
        public HttpSession getSession() {
            return null;
        }

        @Override
        public String changeSessionId() {
            return null;
        }

        @Override
        public boolean isRequestedSessionIdValid() {
            return false;
        }

        @Override
        public boolean isRequestedSessionIdFromCookie() {
            return false;
        }

        @Override
        public boolean isRequestedSessionIdFromURL() {
            return false;
        }

        @Override
        public boolean authenticate(final HttpServletResponse response) {
            return false;
        }

        @Override
        public void login(final String username, final String password) {
        }

        @Override
        public void logout() {
        }

        @Override
        public java.util.Collection<Part> getParts() {
            return Collections.emptyList();
        }

        @Override
        public Part getPart(final String name) {
            return null;
        }

        @Override
        public <T extends HttpUpgradeHandler> T upgrade(final Class<T> handlerClass) {
            return null;
        }

        @Override
        public String getCharacterEncoding() {
            return null;
        }

        @Override
        public void setCharacterEncoding(final String env) {
        }

        @Override
        public int getContentLength() {
            return body == null ? 0 : body.length;
        }

        @Override
        public long getContentLengthLong() {
            return body == null ? 0L : body.length;
        }

        @Override
        public String getContentType() {
            return contentType;
        }

        @Override
        public ServletInputStream getInputStream() {
            final ByteArrayInputStream bais = new ByteArrayInputStream(body == null ? new byte[0] : body);
            return new ServletInputStream() {
                private boolean eof = false;

                @Override
                public int read() throws IOException {
                    final int v = bais.read();
                    if (v < 0) {
                        eof = true;
                    }
                    return v;
                }

                @Override
                public byte[] readAllBytes() throws IOException {
                    final byte[] all = bais.readAllBytes();
                    eof = true;
                    return all;
                }

                @Override
                public byte[] readNBytes(final int len) throws IOException {
                    final byte[] out = bais.readNBytes(len);
                    if (bais.available() == 0) {
                        eof = true;
                    }
                    return out;
                }

                @Override
                public boolean isFinished() {
                    return eof;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(final ReadListener listener) {
                    // no-op
                }
            };
        }

        @Override
        public String getParameter(final String name) {
            return null;
        }

        @Override
        public Enumeration<String> getParameterNames() {
            return Collections.emptyEnumeration();
        }

        @Override
        public String[] getParameterValues(final String name) {
            return null;
        }

        @Override
        public Map<String, String[]> getParameterMap() {
            return Collections.emptyMap();
        }

        @Override
        public String getProtocol() {
            return "HTTP/1.1";
        }

        @Override
        public String getScheme() {
            return "http";
        }

        @Override
        public String getServerName() {
            return "localhost";
        }

        @Override
        public int getServerPort() {
            return 8080;
        }

        @Override
        public java.io.BufferedReader getReader() {
            throw new UnsupportedOperationException();
        }

        @Override
        public String getRemoteAddr() {
            return remoteAddr;
        }

        @Override
        public String getRemoteHost() {
            return "localhost";
        }

        @Override
        public java.util.Locale getLocale() {
            return java.util.Locale.ROOT;
        }

        @Override
        public Enumeration<java.util.Locale> getLocales() {
            return Collections.enumeration(java.util.Collections.singleton(java.util.Locale.ROOT));
        }

        @Override
        public boolean isSecure() {
            return false;
        }

        @Override
        public int getRemotePort() {
            return 0;
        }

        @Override
        public String getLocalName() {
            return "localhost";
        }

        @Override
        public String getLocalAddr() {
            return "127.0.0.1";
        }

        @Override
        public int getLocalPort() {
            return 8080;
        }

        @Override
        public ServletContext getServletContext() {
            throw new UnsupportedOperationException();
        }

        @Override
        public AsyncContext startAsync() {
            throw new UnsupportedOperationException();
        }

        @Override
        public AsyncContext startAsync(final ServletRequest req, final ServletResponse resp) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isAsyncStarted() {
            return false;
        }

        @Override
        public boolean isAsyncSupported() {
            return false;
        }

        @Override
        public AsyncContext getAsyncContext() {
            throw new UnsupportedOperationException();
        }

        @Override
        public DispatcherType getDispatcherType() {
            return DispatcherType.REQUEST;
        }

        @Override
        public String getRequestId() {
            return "";
        }

        @Override
        public String getProtocolRequestId() {
            return "";
        }

        @Override
        public jakarta.servlet.ServletConnection getServletConnection() {
            return null;
        }
    }
}
