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
import java.util.concurrent.ConcurrentHashMap;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.app.web.base.login.LocalUserCredential;
import org.codelibs.fess.entity.FessUser;
import org.codelibs.fess.helper.ActivityHelper;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalEntity;
import org.dbflute.optional.OptionalThing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.function.Executable;
import org.lastaflute.web.login.credential.LoginCredential;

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
 * Unit tests for {@link PasswordChangeHandler}.
 *
 * <p>Extends {@link UnitFessTestCase} so the DI container is available.
 * The default setUp registers an anonymous-stub {@link FessLoginAssist} that
 * returns {@code OptionalThing.empty()} from {@code getSavedUserBean()} so
 * unauthenticated-path tests receive the expected {@code 401 auth_required}
 * rather than a {@code 500 internal_error} from the M-17 session-manager
 * lookup (which throws in the unit harness when no HTTP context is bound).
 * Tests that need an authenticated or throwing stub call
 * {@link #registerStubLoginAssist} or register their own stub directly.</p>
 *
 * <p>The mismatch and blank tests use {@code application/json} bodies but —
 * importantly — also exit at the auth-required gate because no user is logged
 * in. They assert the auth-required behaviour rather than the validation
 * behaviour. A true validation-only test would need a faked user bean, which
 * is awkward in {@code UnitFessTestCase}. TODO: revisit when an integration
 * harness with a logged-in user is available.</p>
 */
public class PasswordChangeHandlerTest extends UnitFessTestCase {

    /** The LTSV audit records the handler wrote during the current test. */
    private final List<String> audit = new ArrayList<>();

    /**
     * Registers an anonymous-returning stub so that
     * {@code ComponentUtil.getComponent(FessLoginAssist.class)} succeeds and
     * {@code getSavedUserBean()} returns {@code OptionalThing.empty()}.
     *
     * <p>Without this stub the DI lookup either throws (no-component) or the
     * real {@link FessLoginAssist} calls {@code sessionManager.getAttribute()}
     * which throws in the unit harness when no HTTP session context is bound —
     * both would be caught by M-17 and produce a misleading 500 instead of 401.</p>
     */
    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        registerAnonymousLoginAssist();
        audit.clear();
        ComponentUtil.register(new ActivityHelper() {
            @Override
            protected void printByLtsv(final Map<String, String> valueMap) {
                valueMap.remove("time");
                valueMap.remove("ip");
                super.printByLtsv(valueMap);
            }

            @Override
            protected void printLog(final String message) {
                audit.add(message);
            }

            @Override
            protected String getClientIp() {
                return "";
            }
        }, "activityHelper");
    }

    /** Registers a stub that always reports "no user in session" (anonymous). */
    private static void registerAnonymousLoginAssist() {
        final FessLoginAssist anon = new FessLoginAssist() {
            private static final long serialVersionUID = 1L;

            @Override
            public OptionalThing<FessUserBean> getSavedUserBean() {
                return OptionalThing.empty();
            }
        };
        ComponentUtil.register(anon, "fessLoginAssist");
        ComponentUtil.setFessLoginAssist(anon);
    }

    @Test
    public void test_rejectsGet() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new PasswordChangeHandler().handle(new StubRequest("GET", "/api/v2/auth/password"), res);
        assertEquals(405, res.status);
        assertTrue(res.body().contains("\"code\":\"method_not_allowed\""), res.body());
    }

    @Test
    public void test_anonymousReturnsAuthRequired() throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new PasswordChangeHandler().handle(
                new StubRequest("POST", "/api/v2/auth/password").withJsonBody("{\"new_password\":\"a\",\"confirm_password\":\"a\"}"), res);
        assertEquals(401, res.status);
        assertTrue(res.body().contains("\"code\":\"auth_required\""), res.body());
    }

    @Test
    public void test_rejectsMismatchWhenAnonymous() throws Exception {
        // Anonymous request short-circuits at the auth gate; the handler returns 401 before
        // ever inspecting the body. We still assert the GET-vs-POST guard for the contract
        // shape — full mismatch validation lives behind a logged-in user (integration test).
        final CapturingResponse res = new CapturingResponse();
        new PasswordChangeHandler().handle(
                new StubRequest("POST", "/api/v2/auth/password").withJsonBody("{\"new_password\":\"a\",\"confirm_password\":\"b\"}"), res);
        assertEquals(401, res.status);
    }

    @Test
    public void test_rejectsBlankWhenAnonymous() throws Exception {
        // Same rationale as the mismatch test — the request exits at the auth gate.
        final CapturingResponse res = new CapturingResponse();
        new PasswordChangeHandler().handle(
                new StubRequest("POST", "/api/v2/auth/password").withJsonBody("{\"new_password\":\"\",\"confirm_password\":\"\"}"), res);
        assertEquals(401, res.status);
    }

    /**
     * Registers a stub {@link FessLoginAssist} that pretends a user named {@code alice} is
     * logged in. The current password check of the stub accepts only
     * {@code expectedCurrentPw}; with anything else
     * the handler must short-circuit to {@code AUTH_REQUIRED}. The registered stub is returned
     * so a caller can attach a verification-time hook.
     */
    private static StubFessLoginAssist registerStubLoginAssist(final String userId, final String expectedCurrentPw) {
        final StubFessLoginAssist stub = new StubFessLoginAssist(userId, expectedCurrentPw);
        ComponentUtil.register(stub, "fessLoginAssist");
        ComponentUtil.setFessLoginAssist(stub);
        return stub;
    }

    @Test
    public void passwordChange_rejectsWhenCurrentPasswordMissing() throws Exception {
        // A logged-in caller posts new_password but omits current_password — the handler
        // must respond 400/invalid_request before checking the current password.
        registerStubLoginAssist("alice", "secret-current");
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password")
                    .withJsonBody("{\"new_password\":\"NewPass1!\",\"confirm_password\":\"NewPass1!\"}"), res);
            assertEquals(400, res.status);
            assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
            assertTrue(res.body().contains("current_password"), res.body());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_rejectsBodyThatIsNotAnObject() throws Exception {
        registerStubLoginAssist("alice", "secret-current");
        try {
            for (final String json : new String[] { "null", "[]", "\"text\"", "12", "true" }) {
                final CapturingResponse res = new CapturingResponse();
                new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(json), res);
                assertEquals(400, res.status, json);
                assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
                assertTrue(res.body().contains("\"message\":\"request body must be a JSON object\""), res.body());
            }
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_rejectsWhenCurrentPasswordWrong() throws Exception {
        // The handler must respond 401/auth_required when current_password does not match —
        // matching the LoginHandler contract for wrong credentials.
        registerStubLoginAssist("alice", "secret-current");
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                    "{\"current_password\":\"WRONG\",\"new_password\":\"NewPass1!\",\"confirm_password\":\"NewPass1!\"}"), res);
            assertEquals(401, res.status);
            assertTrue(res.body().contains("\"code\":\"auth_required\""), res.body());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_successWritesAnAuditRecordWithoutThePassword() throws Exception {
        registerStubLoginAssist("alice", "secret-current");
        final boolean[] changedCalled = { false };
        final StubUserService stubSvc = new StubUserService(changedCalled);
        ComponentUtil.register(stubSvc, "userService");
        ComponentUtil.register(stubSvc, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withSession(new TrackingStubSession())
                    .withJsonBody(
                            "{\"current_password\":\"secret-current\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    res);

            org.junit.jupiter.api.Assertions.assertEquals(200, res.status, res.body());
            assertEquals(List.of("action:UPDATE_PASSWORD\tuser:alice\ttarget:alice"), audit);
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_weakPasswordWritesNoAuditRecord() throws Exception {
        registerStubLoginAssist("alice", "secret-current");
        final boolean[] changedCalled = { false };
        final StubUserService stubSvc = new StubUserService(changedCalled);
        ComponentUtil.register(stubSvc, "userService");
        ComponentUtil.register(stubSvc, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return "errors.password_length";
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(
                    new StubRequest("POST", "/api/v2/auth/password").withSession(new TrackingStubSession())
                            .withJsonBody("{\"current_password\":\"secret-current\",\"new_password\":\"x\",\"confirm_password\":\"x\"}"),
                    res);

            assertFalse(changedCalled[0]);
            assertTrue(audit.isEmpty(), audit.toString());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_successInvalidatesSession() throws Exception {
        // M-3: on a successful password change the handler MUST invalidate the current HTTP
        // session so any exfiltrated session token is immediately revoked. We verify this by
        // attaching a TrackingStubSession that records whether invalidate() was called.
        registerStubLoginAssist("alice", "secret-current");
        final boolean[] changedCalled = { false };
        final StubUserService stubSvc = new StubUserService(changedCalled);
        ComponentUtil.register(stubSvc, "userService");
        ComponentUtil.register(stubSvc, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final TrackingStubSession session = new TrackingStubSession();
            assertFalse(session.invalidateCalled, "invalidate must not have been called before the handler");

            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withSession(session)
                    .withJsonBody(
                            "{\"current_password\":\"secret-current\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    res);

            org.junit.jupiter.api.Assertions.assertEquals(200, res.status, res.body());
            assertTrue(res.body().contains("\"ok\":true"), res.body());
            assertTrue(changedCalled[0], "expected UserService.changePassword to be invoked");

            // M-3: session.invalidate() must have been called after the password was changed.
            assertTrue(session.invalidateCalled, "session.invalidate() must be called after a successful password change (M-3)");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_successDoesNotReturnCsrfToken() throws Exception {
        // M-3: because the session is destroyed on success, the response must NOT carry a
        // csrf_token field — the old token belongs to a dead session and the SPA must
        // obtain a fresh token after re-authenticating.
        registerStubLoginAssist("alice", "secret-current");
        final boolean[] changedCalled = { false };
        final StubUserService stubSvc = new StubUserService(changedCalled);
        ComponentUtil.register(stubSvc, "userService");
        ComponentUtil.register(stubSvc, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                    "{\"current_password\":\"secret-current\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    res);

            org.junit.jupiter.api.Assertions.assertEquals(200, res.status, res.body());
            assertTrue(res.body().contains("\"ok\":true"), res.body());
            assertFalse(res.body().contains("\"csrf_token\""),
                    "response must NOT contain csrf_token after session invalidation (M-3): " + res.body());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_failureDoesNotInvalidateSession() throws Exception {
        // M-3: when the current_password is wrong the session must NOT be invalidated —
        // only a verified, successful password change warrants session destruction.
        registerStubLoginAssist("alice", "secret-current");
        try {
            final TrackingStubSession session = new TrackingStubSession();

            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withSession(session)
                    .withJsonBody("{\"current_password\":\"WRONG\",\"new_password\":\"NewPass1!\",\"confirm_password\":\"NewPass1!\"}"),
                    res);

            org.junit.jupiter.api.Assertions.assertEquals(401, res.status, res.body());
            assertTrue(res.body().contains("\"code\":\"auth_required\""), res.body());
            assertFalse(session.invalidateCalled, "session.invalidate() must NOT be called when password change fails (M-3)");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_successResponse_containsReLoginRequired() throws Exception {
        // M-3 / MJ-7: successful password change response MUST include re_login_required:true
        // so the SPA knows to redirect to login. The current session IS invalidated server-side
        // (M-3); the SPA MUST redirect to the login page after receiving this flag.
        registerStubLoginAssist("alice", "secret-current");
        final boolean[] changedCalled = { false };
        final StubUserService stubSvc = new StubUserService(changedCalled);
        ComponentUtil.register(stubSvc, "userService");
        ComponentUtil.register(stubSvc, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                    "{\"current_password\":\"secret-current\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    res);
            org.junit.jupiter.api.Assertions.assertEquals(200, res.status, res.body());
            assertTrue(res.body().contains("\"ok\":true"), res.body());
            assertTrue(res.body().contains("\"re_login_required\":true"),
                    "response must contain re_login_required:true (MJ-7): " + res.body());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_success_liftsTheRequiredPasswordChange() throws Exception {
        // The session ends below the change, but only on a best-effort basis: the mark is lifted first.
        final int[] accepted = { 0 };
        final StubFessLoginAssist stub = new StubFessLoginAssist("alice", "secret-current") {
            private static final long serialVersionUID = 1L;

            @Override
            public void acceptRequiredPasswordChange() {
                accepted[0]++;
            }
        }.asLocalUser();
        ComponentUtil.register(stub, "fessLoginAssist");
        ComponentUtil.setFessLoginAssist(stub);
        final StubUserService stubSvc = new StubUserService(new boolean[1]);
        ComponentUtil.register(stubSvc, "userService");
        ComponentUtil.register(stubSvc, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                    "{\"current_password\":\"secret-current\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    res);
            org.junit.jupiter.api.Assertions.assertEquals(200, res.status, res.body());
            org.junit.jupiter.api.Assertions.assertEquals(1, accepted[0]);

            // a refused change leaves it
            final CapturingResponse refused = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                    "{\"current_password\":\"wrong\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    refused);
            org.junit.jupiter.api.Assertions.assertEquals(401, refused.status, refused.body());
            org.junit.jupiter.api.Assertions.assertEquals(1, accepted[0]);
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_rejectsMismatch_whenAuthenticated() throws Exception {
        // T-3 / MJ-29: an authenticated caller whose new_password != confirm_password
        // must receive 400/invalid_request. This test exercises the mismatch gate for
        // an actually-authenticated user (registerStubLoginAssist provides the session).
        registerStubLoginAssist("alice", "secret-current");
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                    "{\"current_password\":\"secret-current\",\"new_password\":\"Pass1\",\"confirm_password\":\"Pass2\"}"), res);
            org.junit.jupiter.api.Assertions.assertEquals(400, res.status,
                    "mismatch passwords for authenticated user must return 400: " + res.body());
            assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
            assertTrue(res.body().contains("do not match"), res.body());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_succeedsOnCorrectCurrentPassword() throws Exception {
        // Happy path: the stubbed login assist accepts the supplied current_password, and the
        // handler proceeds through the validation gate and delegates to a stub UserService.
        // We assert the wire envelope contains "ok":true and the call-tracker recorded the
        // change so we know the path executed end-to-end.
        registerStubLoginAssist("alice", "secret-current");
        final boolean[] changedCalled = { false };
        final StubUserService stubSvc = new StubUserService(changedCalled);
        ComponentUtil.register(stubSvc, "userService");
        ComponentUtil.register(stubSvc, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        // SystemHelper is not bound in test_app.xml; register a stub that always treats the
        // password as valid so the validation gate does not short-circuit before
        // changePassword is invoked.
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                    "{\"current_password\":\"secret-current\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    res);
            org.junit.jupiter.api.Assertions.assertEquals(200, res.status, res.body());
            assertTrue(res.body().contains("\"ok\":true"), res.body());
            assertTrue(changedCalled[0], "expected UserService.changePassword to be invoked");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_weakPassword_returnsReasonAndMinLength() throws Exception {
        // MJ-30 i18n contract: a password that violates the policy (here: too short) must
        // surface the SPECIFIC failure reason in error.details so the SPA can localize it.
        // The handler keeps the developer-facing English error.message AND adds a stable
        // reason token plus min_length (for errors.password_length). We register a
        // SystemHelper that reports errors.password_length and rely on the real FessConfig
        // default (password.min.length=8) for the min_length detail.
        registerStubLoginAssist("alice", "secret-current");
        final boolean[] changedCalled = { false };
        final StubUserService stubSvc = new StubUserService(changedCalled);
        ComponentUtil.register(stubSvc, "userService");
        ComponentUtil.register(stubSvc, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return "errors.password_length";
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                    "{\"current_password\":\"secret-current\",\"new_password\":\"short\",\"confirm_password\":\"short\"}"), res);
            org.junit.jupiter.api.Assertions.assertEquals(400, res.status, res.body());
            assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
            assertTrue(res.body().contains("\"reason\":\"errors.password_length\""), res.body());
            assertTrue(res.body().contains("\"min_length\""), res.body());
            assertFalse(changedCalled[0], "changePassword must NOT be invoked for a weak password");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_tooLongPassword_returnsReasonAndMaxBytes() throws Exception {
        // A password over the BCrypt limit gets its own reason, not the minimum-length one,
        // and carries the limit so the SPA can tell the user what to shorten it to. This also holds
        // for one over password.max.length (100), which the confirmation field repeats.
        registerStubLoginAssist("alice", "secret-current");
        final boolean[] changedCalled = { false };
        final StubUserService stubSvc = new StubUserService(changedCalled);
        ComponentUtil.register(stubSvc, "userService");
        ComponentUtil.register(stubSvc, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return "errors.password_too_long";
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        ComponentUtil.register(new org.codelibs.fess.helper.PasswordHashHelper(), "passwordHashHelper");
        try {
            final CapturingResponse res = new CapturingResponse();
            final String longPassword = "a".repeat(101);
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password")
                    .withJsonBody("{\"current_password\":\"secret-current\",\"new_password\":\"" + longPassword
                            + "\",\"confirm_password\":\"" + longPassword + "\"}"),
                    res);
            org.junit.jupiter.api.Assertions.assertEquals(400, res.status, res.body());
            assertTrue(res.body().contains("\"reason\":\"errors.password_too_long\""), res.body());
            assertTrue(res.body().contains("\"max_bytes\":72"), res.body());
            assertFalse(res.body().contains("\"min_length\""), res.body());
            assertFalse(changedCalled[0], "changePassword must NOT be invoked for a too long password");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_currentPasswordWrong_consumesRateLimit() throws Exception {
        // C-3: a wrong current_password must consume exactly one slot in the per-user
        // bucket. The handler reads the limit from FessConfig (default 5/min for the
        // unit harness). We pre-burn 4 of 5 directly via the limiter so the handler's
        // own slot-consume on the wrong-password path is the 5th — afterwards peek()
        // returns false, proving exactly one slot was taken.
        registerStubLoginAssist("alice", "secret-current");
        try {
            final LoginRateLimiter rl = new LoginRateLimiter();
            for (int i = 0; i < 4; i++) {
                rl.allow(LoginRateLimiter.Scope.USER, "alice", 5, 60);
            }
            assertTrue(rl.peek(LoginRateLimiter.Scope.USER, "alice", 5, 60), "one slot must remain before the wrong-pw call");

            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler(rl).handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                    "{\"current_password\":\"WRONG\",\"new_password\":\"NewPass1!\",\"confirm_password\":\"NewPass1!\"}"), res);

            assertEquals(401, res.status);
            assertTrue(res.body().contains("\"code\":\"auth_required\""), res.body());

            // The wrong-pw path must have consumed the final slot.
            assertFalse(rl.peek(LoginRateLimiter.Scope.USER, "alice", 5, 60),
                    "bucket must be exhausted after one wrong-pw call consumed the 5th slot");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_lockedOut_returns429() throws Exception {
        // C-3: when the per-user bucket is already exhausted before this request, the
        // handler must return 429 RATE_LIMITED with a Retry-After header — and crucially
        // it must NOT check the current password.
        registerStubLoginAssist("alice", "secret-current");
        try {
            final LoginRateLimiter rl = new LoginRateLimiter();
            // Pre-exhaust the bucket so peek() will fail immediately.
            for (int i = 0; i < 5; i++) {
                rl.allow(LoginRateLimiter.Scope.USER, "alice", 5, 60);
            }
            assertFalse(rl.peek(LoginRateLimiter.Scope.USER, "alice", 5, 60), "bucket must be exhausted");

            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler(rl).handle(
                    new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                            "{\"current_password\":\"secret-current\",\"new_password\":\"NewPass1!\",\"confirm_password\":\"NewPass1!\"}"),
                    res);

            assertEquals(429, res.status);
            assertTrue(res.body().contains("\"code\":\"rate_limited\""), res.body());
            assertNotNull(res.getHeader("Retry-After"), "Retry-After header must be set on 429");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_lockoutIsNotExtendedByRetriesDuringTheLockout() throws Exception {
        // Regression, driven through handle(): the C-3 gate calls lockOut() on EVERY refused
        // request while peek() keeps returning false for the whole lockout, so each retry used
        // to re-stamp the deadline from "now" — the advertised Retry-After was never honoured
        // and a client that kept polling stayed locked out forever.
        registerStubLoginAssist("alice", "secret-current");
        try {
            final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
            final int lockoutSec = ComponentUtil.getFessConfig().getThemeApiLoginLockoutSecondsAsInteger();
            final long lockoutMs = lockoutSec * 1_000L;
            final long[] now = { 1_000_000L };
            final long t0 = now[0];
            final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
            final PasswordChangeHandler handler = new PasswordChangeHandler(rl);
            for (int i = 0; i < userLimit; i++) {
                rl.allow(LoginRateLimiter.Scope.USER, "alice", userLimit, 60);
            }

            final CapturingResponse first = new CapturingResponse();
            handler.handle(passwordPost("secret-current"), first);
            assertEquals(429, first.status, first.body());
            org.junit.jupiter.api.Assertions.assertEquals(Integer.toString(lockoutSec), first.getHeader("Retry-After"),
                    "the 429 promises release after lockoutSeconds");

            for (int i = 1; i <= 3; i++) {
                now[0] = t0 + lockoutMs / 4 * i;
                final CapturingResponse retry = new CapturingResponse();
                handler.handle(passwordPost("secret-current"), retry);
                assertEquals(429, retry.status, "retry " + i + " inside the lockout must still be refused: " + retry.body());
            }

            // Past the advertised deadline the gate must open again. We deliberately send the
            // WRONG current password so the flow stops at the credential check (401) instead of
            // needing UserService/SystemHelper stubs — a 429 here would mean still locked out.
            now[0] = t0 + lockoutMs + 1_000L;
            final CapturingResponse after = new CapturingResponse();
            handler.handle(passwordPost("WRONG"), after);
            assertEquals(401, after.status, "the lockout must expire " + lockoutSec
                    + "s after it was applied, even though the client retried meanwhile: " + after.body());
            assertTrue(after.body().contains("\"code\":\"auth_required\""), after.body());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_lockoutWarnsOnceAndDebugsTheRetriesInsideTheWindow() throws Throwable {
        // Same no-flood contract as the login gates: the C-3 gate reaches its logging statement
        // on every refused request, so only the request that actually arms the lockout may be a
        // WARN. A stolen-session attacker who keeps hammering must not be able to pump the log.
        registerStubLoginAssist("alice", "secret-current");
        try {
            final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
            final int lockoutSec = ComponentUtil.getFessConfig().getThemeApiLoginLockoutSecondsAsInteger();
            final long lockoutMs = lockoutSec * 1_000L;
            final long[] now = { 1_000_000L };
            final long t0 = now[0];
            final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
            final PasswordChangeHandler handler = new PasswordChangeHandler(rl);
            for (int i = 0; i < userLimit; i++) {
                rl.allow(LoginRateLimiter.Scope.USER, "alice", userLimit, 60);
            }

            final List<LogEvent> events = captureLogEvents(PasswordChangeHandler.class.getName(), () -> {
                for (int i = 0; i < 4; i++) {
                    now[0] = t0 + lockoutMs / 8 * i;
                    final CapturingResponse res = new CapturingResponse();
                    handler.handle(passwordPost("secret-current"), res);
                    assertEquals(429, res.status, res.body());
                }
            });

            org.junit.jupiter.api.Assertions.assertEquals(1L, countEvents(events, Level.WARN, "alice"),
                    "exactly one WARN must be emitted per lockout, not one per refused request: " + formatEvents(events));
            org.junit.jupiter.api.Assertions.assertEquals(3L, countEvents(events, Level.DEBUG, "alice"),
                    "the three retries inside the lockout must be logged at DEBUG: " + formatEvents(events));
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    /**
     * Attaches a hook to the registered stub that plays a concurrent request while the handler
     * is inside the current password check: it drains the remaining USER slots on {@code rl} and,
     * when {@code armLockout} is set, stamps the lockout as well.
     *
     * <p>This is what makes the post-verification escalation reachable single-threaded. The
     * handler's {@code peek()} gate evaluates the same predicate over the same deque a few
     * lines earlier, so {@code allow()} can only refuse on the wrong-password path when another
     * request consumed the remaining slots in between.</p>
     */
    private static void attachConcurrentlyDrainingHook(final StubFessLoginAssist assist, final LoginRateLimiter rl, final String userId,
            final int userLimit, final int lockoutSec, final boolean armLockout) {
        assist.withConcurrentRequestDuringVerification(() -> {
            for (int i = 0; i < userLimit; i++) {
                rl.allow(LoginRateLimiter.Scope.USER, userId, userLimit, 60);
            }
            if (armLockout) {
                rl.lockOut(LoginRateLimiter.Scope.USER, userId, lockoutSec);
            }
        });
    }

    @Test
    public void passwordChange_wrongPasswordArmsTheLockoutWhenAConcurrentRequestDrainedTheBucket() throws Throwable {
        // The escalation on the wrong-password path is what turns a drained bucket into a 429
        // plus a lockout; nothing else in the handler reports that transition. Without this test
        // the branch — Retry-After, WARN and the lockOut() that keeps refusing after the sliding
        // window expires — was never executed by the suite at all.
        final StubFessLoginAssist assist = registerStubLoginAssist("alice", "secret-current");
        try {
            final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
            final int lockoutSec = ComponentUtil.getFessConfig().getThemeApiLoginLockoutSecondsAsInteger();
            final long[] now = { 1_000_000L };
            final LoginRateLimiter rl = new LoginRateLimiter(() -> now[0]);
            final PasswordChangeHandler handler = new PasswordChangeHandler(rl);
            attachConcurrentlyDrainingHook(assist, rl, "alice", userLimit, lockoutSec, false);

            final List<LogEvent> events = captureLogEvents(PasswordChangeHandler.class.getName(), () -> {
                final CapturingResponse res = new CapturingResponse();
                handler.handle(passwordPost("WRONG"), res);
                assertEquals(429, res.status, res.body());
                assertTrue(res.body().contains("\"code\":\"rate_limited\""), res.body());
                org.junit.jupiter.api.Assertions.assertEquals(Integer.toString(lockoutSec), res.getHeader("Retry-After"), res.body());
            });

            org.junit.jupiter.api.Assertions.assertEquals(1L, countEvents(events, Level.WARN, "exhausted"),
                    "the request that armed the lockout on the wrong-password path must log exactly one WARN: " + formatEvents(events));
            org.junit.jupiter.api.Assertions.assertEquals(0L, countEvents(events, Level.DEBUG, "alice"),
                    "nothing may be logged at DEBUG when this call armed the lockout: " + formatEvents(events));

            // Past the sliding window the frozen hits no longer count, so a bucket still
            // refusing here can only be refusing because the escalation stamped a lockout.
            now[0] += 61_000L;
            assertFalse(rl.peek(LoginRateLimiter.Scope.USER, "alice", userLimit, 60),
                    "the escalation must arm a lockout that outlives the sliding window");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_wrongPasswordDebugsWhenTheConcurrentRequestAlreadyArmedTheLockout() throws Throwable {
        // Companion of the WARN case: the concurrent request both drained the bucket and armed
        // the lockout, so this call's lockOut() is a no-op and the refusal has already been
        // reported. A stolen-session attacker hammering the endpoint must not be able to turn
        // one lockout into a stream of WARNs.
        final StubFessLoginAssist assist = registerStubLoginAssist("alice", "secret-current");
        try {
            final int userLimit = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
            final int lockoutSec = ComponentUtil.getFessConfig().getThemeApiLoginLockoutSecondsAsInteger();
            final LoginRateLimiter rl = new LoginRateLimiter();
            final PasswordChangeHandler handler = new PasswordChangeHandler(rl);
            attachConcurrentlyDrainingHook(assist, rl, "alice", userLimit, lockoutSec, true);

            final List<LogEvent> events = captureLogEvents(PasswordChangeHandler.class.getName(), () -> {
                final CapturingResponse res = new CapturingResponse();
                handler.handle(passwordPost("WRONG"), res);
                assertEquals(429, res.status, res.body());
            });

            org.junit.jupiter.api.Assertions.assertEquals(0L, countEvents(events, Level.WARN, "alice"),
                    "a lockout armed by the concurrent request must not be reported a second time: " + formatEvents(events));
            org.junit.jupiter.api.Assertions.assertEquals(1L, countEvents(events, Level.DEBUG, "alice"),
                    "the already-locked case must be visible at DEBUG: " + formatEvents(events));
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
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

    /** Builds a well-formed password-change POST carrying {@code currentPw}. */
    private static StubRequest passwordPost(final String currentPw) {
        return new StubRequest("POST", "/api/v2/auth/password").withJsonBody("{\"current_password\":\"" + currentPw
                + "\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}");
    }

    @Test
    public void passwordChange_successDoesNotConsumeSlot() throws Exception {
        // C-3: a successful change must NOT leave consumed slots behind — the clear()
        // call resets the bucket. We pre-burn 4 of 5 slots to prove the reset is real:
        // after the success, the bucket admits a fresh full 5 attempts again.
        registerStubLoginAssist("alice", "secret-current");
        final boolean[] changedCalled = { false };
        final StubUserService stubSvc = new StubUserService(changedCalled);
        ComponentUtil.register(stubSvc, "userService");
        ComponentUtil.register(stubSvc, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final LoginRateLimiter rl = new LoginRateLimiter();
            for (int i = 0; i < 4; i++) {
                rl.allow(LoginRateLimiter.Scope.USER, "alice", 5, 60);
            }
            assertTrue(rl.peek(LoginRateLimiter.Scope.USER, "alice", 5, 60), "one slot must remain before success");

            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler(rl).handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                    "{\"current_password\":\"secret-current\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    res);

            org.junit.jupiter.api.Assertions.assertEquals(200, res.status, res.body());
            assertTrue(changedCalled[0], "expected UserService.changePassword to be invoked");

            // After clear() the bucket must admit all 5 slots again.
            for (int i = 0; i < 5; i++) {
                assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "alice", 5, 60), "bucket must be fully reset after success");
            }
            assertFalse(rl.peek(LoginRateLimiter.Scope.USER, "alice", 5, 60), "bucket must now be exhausted on the 6th");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_directoryUser_withLdapAdmin_changesThePasswordOfTheSessionUser() throws Exception {
        // A directory (LDAP) login succeeds without consulting the local row of that name: the change is made for the
        // directory user of the session, and no current password is passed on to be compared with the local hash.
        registerStubLoginAssist("alice", "secret-current").asDirectoryUser();
        enableLdapAdmin();
        final List<String> changes = new ArrayList<>();
        final org.codelibs.fess.app.service.UserService service = new org.codelibs.fess.app.service.UserService() {
            @Override
            public void changeOwnPassword(final org.codelibs.fess.entity.FessUser user, final String currentPassword,
                    final String password) {
                changes.add(user.getClass().getSimpleName() + ":" + user.getName() + ":" + currentPassword + ":" + password);
            }
        };
        ComponentUtil.register(service, "userService");
        ComponentUtil.register(service, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                    "{\"current_password\":\"secret-current\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    res);

            assertEquals(200, res.status, res.body());
            assertEquals(List.of("LdapUser:alice:null:NewLongPass123!"), changes);
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_directorySessionWithoutLdapAdmin_isRefusedBeforeTheCurrentPasswordIsChecked() throws Exception {
        // Without ldap.admin.enabled Fess cannot change a directory password, and the local user of the same name is
        // not the directory session's to change: nothing may change, so the session is refused as an SSO session is,
        // instead of being told the password was changed.
        final StubFessLoginAssist stub = registerStubLoginAssist("alice", "secret-current").asDirectoryUser();
        final boolean[] changed = { false };
        final org.codelibs.fess.app.service.UserService service = new org.codelibs.fess.app.service.UserService() {
            @Override
            public void changeOwnPassword(final org.codelibs.fess.entity.FessUser user, final String currentPassword,
                    final String password) {
                changed[0] = true;
            }
        };
        ComponentUtil.register(service, "userService");
        ComponentUtil.register(service, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final int[] verifications = { 0 };
        stub.withConcurrentRequestDuringVerification(() -> verifications[0]++);
        final LoginRateLimiter rl = new LoginRateLimiter();
        try {
            assertFalse(ComponentUtil.getFessConfig().isLdapAdminEnabled("alice"), "the default must leave the directory alone");
            final CapturingResponse res = new CapturingResponse();
            final TrackingStubSession session = new TrackingStubSession();
            new PasswordChangeHandler(rl).handle(new StubRequest("POST", "/api/v2/auth/password").withSession(session)
                    .withJsonBody(
                            "{\"current_password\":\"secret-current\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    res);

            assertEquals(401, res.status, res.body());
            assertTrue(res.body().contains("\"code\":\"auth_required\""), res.body());
            assertFalse(res.body().contains("\"ok\":true"), res.body());
            assertFalse(changed[0], "no password may be changed");
            assertFalse(session.invalidateCalled, "a refused request must leave the session alone");
            assertEquals(0, verifications[0], "the current password must not even be checked");
            for (int i = 0; i < 5; i++) {
                assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "alice", 5, 60),
                        "a refused request must not take a slot of the user bucket");
            }
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    /**
     * Lets Fess change passwords in the directory ({@code ldap.admin.enabled}); every other setting is the one of the
     * test configuration. tearDown restores the configuration.
     */
    private static void enableLdapAdmin() {
        final org.codelibs.fess.mylasta.direction.FessConfig config = ComponentUtil.getFessConfig();
        ComponentUtil.setFessConfig((org.codelibs.fess.mylasta.direction.FessConfig) java.lang.reflect.Proxy.newProxyInstance(
                org.codelibs.fess.mylasta.direction.FessConfig.class.getClassLoader(),
                new Class<?>[] { org.codelibs.fess.mylasta.direction.FessConfig.class }, (proxy, method, args) -> {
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

    @Test
    public void passwordChange_ssoSessionOfALocalUsersName_isRefusedBeforeTheCurrentPasswordIsChecked() throws Exception {
        // An SSO session carries only a name. The local fess_user of that name is another account: the SSO user must
        // not be able to change its password by knowing it, so the session is answered as no session is, like the
        // passkey endpoints do, and no password is looked at.
        final StubFessLoginAssist stub = registerStubLoginAssist("alice", "secret-current").asSsoSession();
        final boolean[] changed = { false };
        final org.codelibs.fess.app.service.UserService service = new org.codelibs.fess.app.service.UserService() {
            @Override
            public void changePassword(final String username, final String currentPassword, final String password) {
                changed[0] = true;
            }
        };
        ComponentUtil.register(service, "userService");
        ComponentUtil.register(service, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        final int[] verifications = { 0 };
        stub.withConcurrentRequestDuringVerification(() -> verifications[0]++);
        final LoginRateLimiter rl = new LoginRateLimiter();
        try {
            for (final String currentPassword : new String[] { "secret-current", "WRONG" }) {
                final CapturingResponse res = new CapturingResponse();
                final TrackingStubSession session = new TrackingStubSession();
                new PasswordChangeHandler(
                        rl).handle(
                                new StubRequest("POST", "/api/v2/auth/password").withSession(session)
                                        .withJsonBody("{\"current_password\":\"" + currentPassword
                                                + "\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                                res);

                assertEquals(401, res.status, res.body());
                assertTrue(res.body().contains("\"code\":\"auth_required\""), res.body());
                assertFalse(res.body().contains("invalid_current_password"), res.body());
                assertFalse(changed[0], "the local password must not be changed");
                assertFalse(session.invalidateCalled, "a refused request must leave the session alone");
            }
            assertEquals(0, verifications[0], "the current password must not even be checked");
            for (int i = 0; i < 5; i++) {
                assertTrue(rl.allow(LoginRateLimiter.Scope.USER, "alice", 5, 60),
                        "a refused request must not take a slot of the user bucket");
            }
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_directorySessionVerifiedOnlyByTheLocalHash_isAWrongCurrentPassword() throws Exception {
        // A directory login (LDAP, SPNEGO) whose bind fails falls back to the local user of the same name, whose hash
        // then verifies. The directory session does not own that password: it is answered as a wrong current password.
        registerStubLoginAssist("alice", "secret-current").asDirectorySession();
        enableLdapAdmin();
        final boolean[] changed = { false };
        final org.codelibs.fess.app.service.UserService service = new org.codelibs.fess.app.service.UserService() {
            @Override
            public void changeOwnPassword(final org.codelibs.fess.entity.FessUser user, final String currentPassword,
                    final String password) {
                changed[0] = true;
            }
        };
        ComponentUtil.register(service, "userService");
        ComponentUtil.register(service, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final CapturingResponse res = new CapturingResponse();
            final TrackingStubSession session = new TrackingStubSession();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withSession(session)
                    .withJsonBody(
                            "{\"current_password\":\"secret-current\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    res);

            assertEquals(401, res.status, res.body());
            assertTrue(res.body().contains("\"reason\":\"invalid_current_password\""), res.body());
            assertFalse(changed[0], "the local password must not be changed");
            assertFalse(session.invalidateCalled, "a refused request must leave the session alone");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_concurrentUserChange_returns409() throws Exception {
        // changePassword gives up with UserConflictException when the user was changed by someone else on every
        // attempt. Nothing was written, so the client is told to retry (409), not that the server failed (500).
        registerStubLoginAssist("alice", "secret-current").asLocalUser();
        final String[] seenCurrent = { null };
        final org.codelibs.fess.app.service.UserService conflicting = new org.codelibs.fess.app.service.UserService() {
            @Override
            public void changePassword(final String username, final String currentPassword, final String password) {
                seenCurrent[0] = currentPassword;
                throw new org.codelibs.fess.exception.UserConflictException("changed concurrently");
            }
        };
        ComponentUtil.register(conflicting, "userService");
        ComponentUtil.register(conflicting, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                    "{\"current_password\":\"secret-current\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    res);

            assertEquals(409, res.status, res.body());
            assertTrue(res.body().contains("\"code\":\"conflict\""), res.body());
            // the verified current password goes to the service, which compares it with the stored one on every attempt
            assertEquals("secret-current", seenCurrent[0]);
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_nonStringCurrentPassword_returns400() throws Exception {
        // M-10: a numeric JSON value for current_password used to be silently stringified
        // by v.toString(). With the instanceof guard the value is treated as null, the
        // blank-check trips, and the client sees an invalid_request 400 rather than a
        // misleading auth_required 401 from a hash-compare against "12345".
        registerStubLoginAssist("alice", "secret-current");
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password")
                    .withJsonBody("{\"current_password\":12345,\"new_password\":\"NewPass1!\",\"confirm_password\":\"NewPass1!\"}"), res);
            org.junit.jupiter.api.Assertions.assertEquals(400, res.status, res.body());
            assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
            assertTrue(res.body().contains("current_password"), res.body());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_authLookupException_returns500NotAuthRequired() throws Exception {
        // M-17: when FessLoginAssist itself throws on the saved-user lookup, the response
        // must be INTERNAL_ERROR (500), not AUTH_REQUIRED (401). The latter would mislead
        // a logged-in user into thinking their session expired when DI is actually broken.
        final FessLoginAssist throwing = new FessLoginAssist() {
            private static final long serialVersionUID = 1L;

            @Override
            public OptionalThing<FessUserBean> getSavedUserBean() {
                throw new RuntimeException("forced DI lookup failure");
            }
        };
        ComponentUtil.register(throwing, "fessLoginAssist");
        ComponentUtil.setFessLoginAssist(throwing);
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password")
                    .withJsonBody("{\"current_password\":\"x\",\"new_password\":\"y\",\"confirm_password\":\"y\"}"), res);
            org.junit.jupiter.api.Assertions.assertEquals(500, res.status, res.body());
            assertTrue(res.body().contains("\"code\":\"internal_error\""), res.body());
            assertFalse(res.body().contains("\"code\":\"auth_required\""),
                    "lookup exception must not be misreported as auth_required: " + res.body());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_anonymousUser_returns401() throws Exception {
        // M-17 regression: a genuine anonymous caller (no user bean present) must still
        // get the AUTH_REQUIRED 401 — the M-17 fix only diverts on lookup exceptions,
        // not on empty results.
        final CapturingResponse res = new CapturingResponse();
        new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password")
                .withJsonBody("{\"current_password\":\"x\",\"new_password\":\"y\",\"confirm_password\":\"y\"}"), res);
        assertEquals(401, res.status);
        assertTrue(res.body().contains("\"code\":\"auth_required\""), res.body());
    }

    // ── MINOR-4: assist.logout() before session.invalidate() ──────────────────

    @Test
    public void passwordChange_success_callsAssistLogout() throws Exception {
        // MINOR-4: on a successful password change, assist.logout() must be called
        // BEFORE session.invalidate() so remember-me cookies are cleared and audit events
        // are recorded — matching the LogoutHandler contract.
        final TrackingStubLoginAssist trackingAssist = new TrackingStubLoginAssist("alice", "secret-current");
        ComponentUtil.register(trackingAssist, "fessLoginAssist");
        ComponentUtil.setFessLoginAssist(trackingAssist);
        final boolean[] changedCalled = { false };
        final StubUserService stubSvc = new StubUserService(changedCalled);
        ComponentUtil.register(stubSvc, "userService");
        ComponentUtil.register(stubSvc, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final TrackingStubSession session = new TrackingStubSession();
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withSession(session)
                    .withJsonBody(
                            "{\"current_password\":\"secret-current\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    res);

            org.junit.jupiter.api.Assertions.assertEquals(200, res.status, res.body());
            assertTrue(res.body().contains("\"ok\":true"), res.body());
            assertTrue(trackingAssist.logoutCalled, "assist.logout() must be called on the success path (MINOR-4)");
            assertTrue(session.invalidateCalled, "session.invalidate() must still be called after assist.logout()");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_success_sessionInvalidatedEvenWhenLogoutThrows() throws Exception {
        // MINOR-4: if assist.logout() throws, session.invalidate() must still run and
        // the response must still be the normal 200 ok — logout failure must be swallowed.
        final ThrowingLogoutStubLoginAssist throwingAssist = new ThrowingLogoutStubLoginAssist("alice", "secret-current");
        ComponentUtil.register(throwingAssist, "fessLoginAssist");
        ComponentUtil.setFessLoginAssist(throwingAssist);
        final boolean[] changedCalled = { false };
        final StubUserService stubSvc = new StubUserService(changedCalled);
        ComponentUtil.register(stubSvc, "userService");
        ComponentUtil.register(stubSvc, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        try {
            final TrackingStubSession session = new TrackingStubSession();
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withSession(session)
                    .withJsonBody(
                            "{\"current_password\":\"secret-current\",\"new_password\":\"NewLongPass123!\",\"confirm_password\":\"NewLongPass123!\"}"),
                    res);

            // Response must still be 200 ok even though logout() threw.
            org.junit.jupiter.api.Assertions.assertEquals(200, res.status, res.body());
            assertTrue(res.body().contains("\"ok\":true"), res.body());
            // session.invalidate() must still have been called.
            assertTrue(session.invalidateCalled, "session.invalidate() must be called even when assist.logout() throws (MINOR-4)");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_wrongPassword_doesNotCallAssistLogout() throws Exception {
        // MINOR-4: when the current_password is wrong the handler short-circuits before
        // reaching the logout/session-invalidation block. Neither assist.logout() nor
        // session.invalidate() should be called.
        final TrackingStubLoginAssist trackingAssist = new TrackingStubLoginAssist("alice", "secret-current");
        ComponentUtil.register(trackingAssist, "fessLoginAssist");
        ComponentUtil.setFessLoginAssist(trackingAssist);
        try {
            final TrackingStubSession session = new TrackingStubSession();
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withSession(session)
                    .withJsonBody("{\"current_password\":\"WRONG\",\"new_password\":\"NewPass1!\",\"confirm_password\":\"NewPass1!\"}"),
                    res);

            org.junit.jupiter.api.Assertions.assertEquals(401, res.status, res.body());
            assertFalse(trackingAssist.logoutCalled, "assist.logout() must NOT be called on the wrong-password path (MINOR-4)");
            assertFalse(session.invalidateCalled, "session.invalidate() must NOT be called on the wrong-password path");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void test_handle_payloadTooLarge_returns413() throws Exception {
        // A body exceeding MAX_BODY_BYTES (4 KiB) must return HTTP 413 with the
        // payload_too_large error code — not 400 invalid_request.
        // Set up an authenticated user so the handler proceeds past the auth gate to body parse.
        registerStubLoginAssist("alice", "secret-current");
        try {
            final String bigBody =
                    "{\"current_password\":\"" + "x".repeat(5 * 1024) + "\",\"new_password\":\"a\",\"confirm_password\":\"a\"}";
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(bigBody), res);
            assertEquals(413, res.status);
            assertTrue(res.body().contains("\"code\":\"payload_too_large\""), res.body());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void test_handle_unsupportedMediaType_returns415() throws Exception {
        // A POST with Content-Type text/plain must return HTTP 415 with the
        // unsupported_media_type error code — not 400 invalid_request.
        // Set up an authenticated user so the handler proceeds past the auth gate to body parse.
        registerStubLoginAssist("alice", "secret-current");
        try {
            final StubRequest req = new StubRequest("POST", "/api/v2/auth/password") {
                @Override
                public String getContentType() {
                    return "text/plain";
                }
            };
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(req, res);
            assertEquals(415, res.status);
            assertTrue(res.body().contains("\"code\":\"unsupported_media_type\""), res.body());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    /**
     * Guards that PasswordChangeHandler keeps using a bare {@code userId} key for its
     * {@code Scope.USER} rate-limit bucket, independent of LoginHandler's (clientIp, username)
     * composite keying. The two handlers share {@code Scope.USER} but must NOT share key shape.
     */
    @Test
    public void passwordChangeUserBucket_isKeyedByBareUserId_notCompositeWithIp() {
        final LoginRateLimiter rl = new LoginRateLimiter();
        final String userId = "alice";
        // Saturate the bare-userId bucket the way PasswordChangeHandler does.
        for (int i = 0; i < 5; i++) {
            assertTrue(rl.allow(LoginRateLimiter.Scope.USER, userId, 5, 60));
        }
        // The bare-userId bucket is exhausted...
        assertFalse(rl.peek(LoginRateLimiter.Scope.USER, userId, 5, 60));
        // ...while the LoginHandler-style composite key for the same user is a DIFFERENT bucket
        // and remains available. This proves the two key shapes do not collide.
        assertTrue(rl.peek(LoginRateLimiter.Scope.USER, new LoginHandler().userScopeKey("10.0.0.7", userId), 5, 60));
    }

    @Test
    public void passwordChange_currentPasswordExceedsMaxLength_returns400() throws Exception {
        // current_password over 100 chars must be rejected with 400 before auth lookup.
        registerStubLoginAssist("alice", "secret-current");
        try {
            final CapturingResponse res = new CapturingResponse();
            final String longPw = "a".repeat(101);
            new PasswordChangeHandler().handle(
                    new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                            "{\"current_password\":\"" + longPw + "\",\"new_password\":\"NewPass1!\",\"confirm_password\":\"NewPass1!\"}"),
                    res);
            assertEquals(400, res.status);
            assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_confirmPasswordExceedsMaxLength_returns400() throws Exception {
        // confirm_password over 100 chars must be rejected with 400.
        registerStubLoginAssist("alice", "secret-current");
        try {
            final CapturingResponse res = new CapturingResponse();
            final String longPw = "a".repeat(101);
            new PasswordChangeHandler().handle(new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                    "{\"current_password\":\"secret-current\",\"new_password\":\"NewPass1!\",\"confirm_password\":\"" + longPw + "\"}"),
                    res);
            assertEquals(400, res.status);
            assertTrue(res.body().contains("\"code\":\"invalid_request\""), res.body());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_searchEngineOutOfReach_returns503() throws Exception {
        final StubFessLoginAssist stub = new StubFessLoginAssist("alice", "secret-current") {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isStoredPassword(final String username, final String plainPassword) {
                throw new org.codelibs.curl.CurlException("Failed to access", new java.net.ConnectException("Connection refused"));
            }
        };
        ComponentUtil.register(stub, "fessLoginAssist");
        ComponentUtil.setFessLoginAssist(stub);
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(
                    new StubRequest("POST", "/api/v2/auth/password").withJsonBody(
                            "{\"current_password\":\"secret-current\",\"new_password\":\"NewPass1!\",\"confirm_password\":\"NewPass1!\"}"),
                    res);
            assertEquals(503, res.status);
            assertTrue(res.body().contains("\"code\":\"service_unavailable\""), res.body());
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_localSession_refusesAPasswordOnlyTheDirectoryAccepts() throws Exception {
        // The directory has an account of the same name with another password: that one is not the local user's.
        final StubFessLoginAssist stub = new StubFessLoginAssist("alice", "local-current") {
            private static final long serialVersionUID = 1L;

            @Override
            public OptionalEntity<FessUser> findLoginUser(final LoginCredential credential) {
                return OptionalEntity
                        .of(new org.codelibs.fess.ldap.LdapUser("alice", false, new String[0], FessUser.PermissionState.RESOLVED));
            }
        };
        ComponentUtil.register(stub, "fessLoginAssist");
        ComponentUtil.setFessLoginAssist(stub);
        final List<String> changes = registerRecordingUserService();
        final LoginRateLimiter rl = new LoginRateLimiter();
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler(rl).handle(passwordPost("directory-current"), res);

            assertEquals(401, res.status, res.body());
            assertTrue(res.body().contains("invalid_current_password"), res.body());
            assertEquals(List.of(), changes);
            assertFalse(rl.peek(LoginRateLimiter.Scope.USER, "alice", 1, 60), "the refusal must consume a slot");
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    @Test
    public void passwordChange_localSession_checksTheStoredPasswordWithoutAskingTheDirectory() throws Exception {
        final int[] logins = { 0 };
        final StubFessLoginAssist stub = new StubFessLoginAssist("alice", "local-current") {
            private static final long serialVersionUID = 1L;

            @Override
            public OptionalEntity<FessUser> findLoginUser(final LoginCredential credential) {
                logins[0]++;
                return super.findLoginUser(credential);
            }
        };
        ComponentUtil.register(stub, "fessLoginAssist");
        ComponentUtil.setFessLoginAssist(stub);
        final List<String> changes = registerRecordingUserService();
        try {
            final CapturingResponse res = new CapturingResponse();
            new PasswordChangeHandler().handle(passwordPost("local-current"), res);

            assertEquals(200, res.status, res.body());
            assertEquals(List.of("User:alice:local-current:NewLongPass123!"), changes);
            assertEquals(0, logins[0]);
        } finally {
            ComponentUtil.register(new FessLoginAssist(), "fessLoginAssist");
            ComponentUtil.setFessLoginAssist(new FessLoginAssist());
        }
    }

    /** Registers a UserService that records each password change instead of writing it, and accepts any new password. */
    private static List<String> registerRecordingUserService() {
        final List<String> changes = new ArrayList<>();
        final org.codelibs.fess.app.service.UserService service = new org.codelibs.fess.app.service.UserService() {
            @Override
            public void changeOwnPassword(final org.codelibs.fess.entity.FessUser user, final String currentPassword,
                    final String password) {
                changes.add(user.getClass().getSimpleName() + ":" + user.getName() + ":" + currentPassword + ":" + password);
            }
        };
        ComponentUtil.register(service, "userService");
        ComponentUtil.register(service, org.codelibs.fess.app.service.UserService.class.getCanonicalName());
        final org.codelibs.fess.helper.SystemHelper systemHelper = new org.codelibs.fess.helper.SystemHelper() {
            @Override
            public String validatePassword(final String password) {
                return null;
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");
        ComponentUtil.register(systemHelper, org.codelibs.fess.helper.SystemHelper.class.getCanonicalName());
        return changes;
    }

    /**
     * Stub FessLoginAssist that returns a populated entity only when the supplied
     * LocalUserCredential carries {@code expectedPw}. Used by the password-change
     * tests above to exercise the wrong/right current-password branches without
     * pulling in the full LDAP/DBFlute stack. The session is a local user's unless
     * a test picks another kind.
     */
    private static class StubFessLoginAssist extends FessLoginAssist {
        private static final long serialVersionUID = 1L;
        private final String userId;
        private final String expectedPw;
        private transient Runnable concurrentRequest = () -> {};
        private boolean localUser = true;
        private boolean localSession = true;
        private boolean ssoSession = false;

        StubFessLoginAssist(final String userId, final String expectedPw) {
            this.userId = userId;
            this.expectedPw = expectedPw;
        }

        /**
         * Runs {@code hook} at the start of the current password check ({@link #isStoredPassword} for a local session,
         * {@link #findLoginUser} for a directory one), i.e. while the handler is
         * between its {@code peek()} gate and the {@code allow()} call on the wrong-password
         * path. Tests use it to play the concurrent request that drains the bucket in that
         * window — the only way the post-verification escalation can be reached, and reachable
         * here without spawning a thread.
         *
         * @param hook action simulating a request that arrives during password verification
         * @return this stub (fluent)
         */
        /**
         * Makes the session a local user's and {@link #findLoginUser} answer with a local user ({@code fess_user} row),
         * as a login that was verified against the stored hash does. This is the default; a test that depends on it
         * says so by calling this. A test of a directory or SSO session calls {@link #asDirectoryUser()},
         * {@link #asDirectorySession()} or {@link #asSsoSession()} instead.
         *
         * @return this stub (fluent)
         */
        StubFessLoginAssist asLocalUser() {
            this.localUser = true;
            this.localSession = true;
            return this;
        }

        /**
         * Makes the session belong to a directory user, and {@link #findLoginUser} answer with a directory-style user,
         * as a directory login does when the directory verifies the password.
         *
         * @return this stub (fluent)
         */
        StubFessLoginAssist asDirectoryUser() {
            this.localUser = false;
            this.localSession = false;
            return this;
        }

        /**
         * Makes the session belong to a directory user while {@link #findLoginUser} still answers with a local user,
         * as a directory login does when the password verifies only against the stored hash of the local user of
         * that name. It sets both halves itself (the local user answered, a directory session), so that no other
         * method has to be called before it.
         *
         * @return this stub (fluent)
         */
        StubFessLoginAssist asDirectorySession() {
            this.localUser = true;
            this.localSession = false;
            return this;
        }

        /**
         * Makes the session belong to a user that SAML, OpenID Connect or Entra ID authenticated,
         * which is neither a local user nor a directory user, while {@link #findLoginUser} still answers with the
         * local user of the same name. It sets both halves itself, so that no other method has to be called before it.
         *
         * @return this stub (fluent)
         */
        StubFessLoginAssist asSsoSession() {
            this.localUser = true;
            this.ssoSession = true;
            return this;
        }

        StubFessLoginAssist withConcurrentRequestDuringVerification(final Runnable hook) {
            this.concurrentRequest = hook;
            return this;
        }

        @Override
        public OptionalThing<FessUserBean> getSavedUserBean() {
            // Pretend a user is logged in so the handler proceeds past the auth gate. The session is a
            // local user's unless the test says otherwise: only a local or a directory user may change a password.
            if (ssoSession) {
                return OptionalThing.of(new FessUserBean(new StubFessUser(userId)));
            }
            if (localSession) {
                final org.codelibs.fess.opensearch.user.exentity.User u = new org.codelibs.fess.opensearch.user.exentity.User();
                u.setName(userId);
                return OptionalThing.of(new FessUserBean(u));
            }
            return OptionalThing.of(
                    new FessUserBean(new org.codelibs.fess.ldap.LdapUser(userId, false, new String[0], FessUser.PermissionState.RESOLVED)));
        }

        @Override
        public boolean isStoredPassword(final String username, final String plainPassword) {
            concurrentRequest.run();
            return expectedPw.equals(plainPassword);
        }

        @Override
        public OptionalEntity<FessUser> findLoginUser(final LoginCredential credential) {
            concurrentRequest.run();
            // The handler always passes a LocalUserCredential; defensive-cast and check.
            if (credential instanceof final LocalUserCredential local && expectedPw.equals(local.getPassword())) {
                if (localUser) {
                    final org.codelibs.fess.opensearch.user.exentity.User u = new org.codelibs.fess.opensearch.user.exentity.User();
                    u.setName(local.getUserId());
                    return OptionalEntity.of(u);
                }
                return OptionalEntity.of(new StubFessUser(local.getUserId()));
            }
            return OptionalEntity.empty();
        }
    }

    /**
     * Extends {@link StubFessLoginAssist} to record whether {@link #logout()} was called.
     * Used by MINOR-4 tests to verify the logout path.
     */
    private static class TrackingStubLoginAssist extends StubFessLoginAssist {
        private static final long serialVersionUID = 1L;
        boolean logoutCalled = false;

        TrackingStubLoginAssist(final String userId, final String expectedPw) {
            super(userId, expectedPw);
        }

        @Override
        public void logout() {
            logoutCalled = true;
        }
    }

    /**
     * Extends {@link StubFessLoginAssist} so that {@link #logout()} throws a
     * {@link RuntimeException}. Used to verify that a logout failure does not
     * prevent session invalidation or alter the response status.
     */
    private static class ThrowingLogoutStubLoginAssist extends StubFessLoginAssist {
        private static final long serialVersionUID = 1L;

        ThrowingLogoutStubLoginAssist(final String userId, final String expectedPw) {
            super(userId, expectedPw);
        }

        @Override
        public void logout() {
            throw new RuntimeException("forced logout failure (test)");
        }
    }

    /** Minimal {@link FessUser} for stub use; the handler only reads getName() / getUserId(). */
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
     * Stub UserService that records when {@link #changePassword} is invoked. The lookup
     * methods are unused by the handler, so the parent implementations can stand.
     */
    private static class StubUserService extends org.codelibs.fess.app.service.UserService {
        private final boolean[] changedCalled;

        StubUserService(final boolean[] changedCalled) {
            this.changedCalled = changedCalled;
        }

        @Override
        public void changePassword(final String username, final String currentPassword, final String password) {
            changedCalled[0] = true;
        }
    }

    /** Minimal HttpServletResponse stub — captures status, content type and body. */
    private static class CapturingResponse implements HttpServletResponse {
        final StringWriter sw = new StringWriter();
        final PrintWriter writer = new PrintWriter(sw);
        int status = 200;
        String contentType;
        final java.util.Map<String, String> headers = new java.util.HashMap<>();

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
            return false;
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
        }

        @Override
        public void addIntHeader(final String name, final int value) {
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
     * Minimal HttpServletRequest stub. Supports {@code application/json} bodies via
     * {@link #withJsonBody}.
     */
    private static class StubRequest implements HttpServletRequest {
        private final String method;
        private final String uri;
        private final Map<String, Object> attrs = new HashMap<>();
        private byte[] body;
        private String contentType;
        private HttpSession session;

        StubRequest(final String method, final String uri) {
            this.method = method;
            this.uri = uri;
        }

        StubRequest withJsonBody(final String json) {
            this.body = json == null ? new byte[0] : json.getBytes(StandardCharsets.UTF_8);
            this.contentType = "application/json";
            return this;
        }

        StubRequest withSession(final HttpSession s) {
            this.session = s;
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
            return null;
        }

        @Override
        public Enumeration<String> getHeaders(final String name) {
            return Collections.emptyEnumeration();
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            return Collections.emptyEnumeration();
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
            return session;
        }

        @Override
        public HttpSession getSession() {
            return session;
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
            return "127.0.0.1";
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

    /**
     * Minimal {@link HttpSession} stub backed by a {@link ConcurrentHashMap}.
     * Only the attribute accessors and {@code getId()} are wired; everything
     * else throws {@link UnsupportedOperationException} to keep the surface
     * small and failures visible.
     */
    private static class StubSession implements HttpSession {
        private final ConcurrentHashMap<String, Object> attributes = new ConcurrentHashMap<>();

        @Override
        public Object getAttribute(final String name) {
            return attributes.get(name);
        }

        @Override
        public void setAttribute(final String name, final Object value) {
            if (value == null) {
                attributes.remove(name);
            } else {
                attributes.put(name, value);
            }
        }

        @Override
        public void removeAttribute(final String name) {
            attributes.remove(name);
        }

        @Override
        public Enumeration<String> getAttributeNames() {
            return Collections.enumeration(attributes.keySet());
        }

        @Override
        public String getId() {
            return "stub-session-id";
        }

        @Override
        public long getCreationTime() {
            return System.currentTimeMillis();
        }

        @Override
        public long getLastAccessedTime() {
            return System.currentTimeMillis();
        }

        @Override
        public jakarta.servlet.ServletContext getServletContext() {
            return null;
        }

        @Override
        public void setMaxInactiveInterval(final int interval) {
        }

        @Override
        public int getMaxInactiveInterval() {
            return -1;
        }

        @Override
        public void invalidate() {
            attributes.clear();
        }

        @Override
        public boolean isNew() {
            return false;
        }
    }

    /**
     * A {@link StubSession} extension that also tracks whether {@link #invalidate()}
     * was called. Used by M-3 tests to assert that session destruction occurs exactly
     * on the success path and never on failure paths.
     */
    private static class TrackingStubSession extends StubSession {
        boolean invalidateCalled = false;

        @Override
        public void invalidate() {
            invalidateCalled = true;
            super.invalidate();
        }
    }
}
