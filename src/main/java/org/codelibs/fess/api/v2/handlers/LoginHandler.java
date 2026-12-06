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

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.api.v2.SessionCsrfTokenManager;
import org.codelibs.fess.api.v2.V2EnvelopeWriter;
import org.codelibs.fess.api.v2.V2ErrorCode;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.app.web.base.login.LocalUserCredential;
import org.codelibs.fess.exception.LdapOperationException;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.web.login.exception.LoginFailureException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Handles {@code POST /api/v2/auth/login}.
 *
 * <p>Authentication entry point for the theme SPA. Performs a tiered set
 * of cheap-first gates: IP rate-limit, body parsing, presence checks,
 * per-user rate-limit, then finally credential verification via
 * {@link FessLoginAssist}. On success the response carries the freshly issued
 * CSRF token and an echo of {@code return_to} (only when it is a relative
 * path — protocol-relative URLs are rejected to prevent open-redirect).</p>
 *
 * <p>Constructor-injected {@link LoginRateLimiter} keeps the handler easy to
 * test: production wires the DI-managed singleton via
 * {@link ComponentUtil#getLoginRateLimiter()}, tests pass a fresh instance.</p>
 *
 * <p>MJ-30 i18n contract: {@code error.message} values in this handler are
 * developer-facing English strings. Clients MUST use {@code error.code}
 * (the V2ErrorCode token) for user-facing i18n. This is intentional — the
 * v2 wire spec explicitly separates machine-readable codes from human messages.</p>
 */
public class LoginHandler {

    private static final Logger logger = LogManager.getLogger(LoginHandler.class);

    private static final int MAX_BODY_BYTES = 4 * 1024;

    /**
     * MJ-8: Allowlist pattern for return_to values.
     * Accepts only relative paths (starts with '/') containing URL-safe characters.
     * Rejects protocol-relative URLs (//), backslashes, NUL bytes, and any
     * ASCII control character (0x00–0x1F, 0x7F).
     */
    private static final Pattern SAFE_RETURN_TO = Pattern.compile("^/[A-Za-z0-9_\\-/.?&=%:@+~#*!,;]*$");

    private final LoginRateLimiter injectedLimiter;

    /**
     * Default constructor used by the DI container. The handler resolves the
     * shared {@link LoginRateLimiter} lazily via {@link #limiter()} so DI
     * bootstrap order is not constrained. The handler holds no per-request
     * state and is safe to share across concurrent requests.
     */
    public LoginHandler() {
        this(null);
    }

    /**
     * Test-friendly constructor allowing the caller to inject a specific
     * {@link LoginRateLimiter} instance (e.g. with a controllable clock).
     * Passing {@code null} causes the handler to resolve the DI-managed
     * singleton via {@link ComponentUtil#getLoginRateLimiter()} on first use.
     *
     * @param limiter the rate limiter to use, or {@code null} to resolve via DI
     */
    public LoginHandler(final LoginRateLimiter limiter) {
        this.injectedLimiter = limiter;
    }

    /**
     * Resolves the rate limiter: the constructor-injected instance when present
     * (tests), otherwise the DI-managed singleton. Login rate limiting is
     * security-critical, so an unavailable limiter is surfaced (not silently
     * skipped) by {@link ComponentUtil#getLoginRateLimiter()}.
     *
     * @return the rate limiter to use for this request
     */
    private LoginRateLimiter limiter() {
        return injectedLimiter != null ? injectedLimiter : ComponentUtil.getLoginRateLimiter();
    }

    /**
     * Processes one {@code POST /api/v2/auth/login} request.
     *
     * <p>Applies a tiered set of cheap-first gates (IP rate-limit, body parse,
     * presence checks, per-user rate-limit) before invoking
     * {@link FessLoginAssist} for credential verification. On success the
     * response carries the freshly issued CSRF token and an echo of the safe
     * {@code return_to} value; failures map to v2 error codes
     * ({@link V2ErrorCode#RATE_LIMITED}, {@link V2ErrorCode#INVALID_REQUEST},
     * {@link V2ErrorCode#AUTH_REQUIRED}, {@link V2ErrorCode#SERVICE_UNAVAILABLE},
     * {@link V2ErrorCode#INTERNAL_ERROR}).</p>
     *
     * @param req the incoming HTTP request
     * @param res the HTTP response to write to
     * @throws IOException if writing the envelope or reading the body fails
     */
    public void handle(final HttpServletRequest req, final HttpServletResponse res) throws IOException {
        if (!"POST".equalsIgnoreCase(req.getMethod())) {
            res.setHeader("Allow", "POST");
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.METHOD_NOT_ALLOWED, "method not allowed");
            return;
        }
        final LoginRateLimiter limiter = limiter();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final int userLimit = fessConfig.getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        final int lockoutSec = fessConfig.getThemeApiLoginLockoutSecondsAsInteger();
        final String clientIp = resolveClientIp(req);

        if (!takeIpSlot(limiter, clientIp, res)) {
            return;
        }

        final Map<String, Object> body;
        try {
            body = ComponentUtil.getV2JsonBody().read(req, MAX_BODY_BYTES);
        } catch (final V2JsonBody.PayloadTooLargeException e) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.INVALID_REQUEST, "payload too large");
            return;
        } catch (final V2JsonBody.MalformedJsonException | V2JsonBody.UnsupportedMediaTypeException e) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.INVALID_REQUEST, e.getMessage());
            return;
        }
        final String username = stringOrNull(body.get("username"));
        final String password = stringOrNull(body.get("password"));
        final String returnTo = stringOrNull(body.get("return_to"));
        if (StringUtil.isBlank(username) || StringUtil.isBlank(password)) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.INVALID_REQUEST, "username and password are required");
            return;
        }
        try {
            if (username.length() > 100) {
                throw new InvalidRequestParameterException("username exceeds the maximum length of 100");
            }
            if (password.length() > fessConfig.getPasswordMaxLengthOrDefault()) {
                throw new InvalidRequestParameterException("password exceeds the maximum length");
            }
        } catch (final InvalidRequestParameterException e) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.INVALID_REQUEST, e.getMessage());
            return;
        }
        final String userKey = userScopeKey(clientIp, username);
        // The name is whatever the caller typed, and the lockout lines below are written to the application log
        // at WARN: a line break in it would let an anonymous caller start a log line of their own.
        final String loggedName = LogUtil.sanitize(username);

        // USER-scope pre-validation uses peek() so the bucket is NOT consumed yet. The slot is
        // taken only on credential failure below, so a system-error path (e.g. login subsystem
        // down) does not count against the legitimate user's bucket. The USER bucket is keyed by
        // (clientIp, username) so an attacker cannot lock a victim's account from a different IP.
        if (!limiter.peek(LoginRateLimiter.Scope.USER, userKey, userLimit, 60)) {
            // Keep stamping the lockout internally (protects this (IP,user) pair), but do
            // NOT disclose the per-user rate-limit state. Return a generic 401 identical to a
            // credential rejection, with no Retry-After, so the response cannot be used to probe
            // a per-user counter. The IP-scope gate above still returns 429 + Retry-After.
            // The response is deliberately indistinguishable from a credential rejection, so the
            // server log is the only place the throttling is visible. No LOGIN_FAILURE audit
            // record is written here: no credential was actually checked. As with the ip gate,
            // only the request that arms the lockout is logged at WARN — and this gate needs
            // that guard the most, because the client is told nothing about the throttling and
            // therefore has no reason to back off.
            if (limiter.lockOut(LoginRateLimiter.Scope.USER, userKey, lockoutSec)) {
                logger.warn("[v2/login] user rate limit exceeded; locking out for {}s: username={}, clientIp={}, limit={}/min", lockoutSec,
                        loggedName, clientIp, userLimit);
            } else if (logger.isDebugEnabled()) {
                logger.debug("[v2/login] refused a retry during the active user lockout: username={}, clientIp={}", loggedName, clientIp);
            }
            writeInvalidCredentials(res);
            return;
        }

        // Acquire the login assist component INSIDE the try so an early DI binding failure
        // (which only happens in slim test harnesses, but defense in depth) is treated as a
        // system error rather than a credential failure — the user bucket must not be
        // consumed for DI breakage.
        final FessLoginAssist assist;
        try {
            assist = ComponentUtil.getFessLoginAssist();
        } catch (final RuntimeException e) {
            logger.warn("login failed unexpectedly: could not acquire FessLoginAssist", e);
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.INTERNAL_ERROR, "internal error");
            return;
        }

        // C-2: POST /auth/login MUST always verify the supplied password. We previously had a
        // "same-user fast path" that returned a fresh CSRF token when the existing session was
        // already bound to the same userId — that branch skipped credential verification AND
        // rate-limiting AND session-id rotation, letting any holder of a valid session cookie
        // confirm session validity and rotate CSRF tokens without proving the password. The
        // intended "refresh CSRF token while keeping session" use case belongs to
        // GET /api/v2/ui/config, not the login endpoint. So we always go through assist.login()
        // regardless of existing session state; the post-success changeSessionId() handles
        // session fixation, and an account-switch is just the natural outcome of a fresh login.
        // Capture the previous user ID BEFORE authentication so it is available for the
        // post-success audit log, without logging anything here (A-1: avoid false-positive
        // audit lines when credentials are subsequently rejected).
        final String prevUserId;
        try {
            final OptionalThing<FessUserBean> existingBean = assist.getSavedUserBean();
            prevUserId = existingBean.isPresent() ? existingBean.get().getUserId() : null;
        } catch (final RuntimeException e) {
            logger.warn("login: could not check existing session state", e);
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.INTERNAL_ERROR, "internal error");
            return;
        }

        try {
            assist.login(new LocalUserCredential(username, password), op -> {});
        } catch (final LoginFailureException e) {
            // Mirror LoginAction.login(): log the rejection and write the LOGIN_FAILURE record to
            // audit.log. Without this the v2 endpoint left no trace of failed authentication at
            // all, so brute-force attempts against the SPA login form were undetectable.
            if (logger.isInfoEnabled()) {
                logger.info("[v2/login] login failed: username={}, reason={}", loggedName, LogUtil.sanitize(e.getMessage()));
            }
            recordLoginFailureActivity(username, password);
            // Credential rejection consumes the USER slot exactly once, on the failure path
            // (keyed by (clientIp, username)). When the window is exhausted we also stamp a
            // lockUntil so subsequent requests from this (IP,user) are refused even after the
            // sliding window expires. The response is a generic 401 in BOTH cases (exhausted
            // or not), with no Retry-After, so the per-user counter state never leaks.
            if (!limiter.allow(LoginRateLimiter.Scope.USER, userKey, userLimit, 60)) {
                if (limiter.lockOut(LoginRateLimiter.Scope.USER, userKey, lockoutSec)) {
                    logger.warn("[v2/login] user rate limit exhausted; locking out for {}s: username={}, clientIp={}, limit={}/min",
                            lockoutSec, loggedName, clientIp, userLimit);
                } else if (logger.isDebugEnabled()) {
                    // The peek() gate above admitted this request, so an active lockout here
                    // means a concurrent request armed it in between — already reported.
                    logger.debug("[v2/login] user bucket exhausted while a lockout was already active: username={}, clientIp={}",
                            loggedName, clientIp);
                }
            }
            writeInvalidCredentials(res);
            return;
        } catch (final RuntimeException e) {
            // Anything else (DI binding failure, transient lookup error, etc.) is a system
            // error and must NOT count against the user bucket — otherwise a misconfigured
            // server would lock real users out. We surface INTERNAL_ERROR with a generic
            // message; the exception detail goes to the log only. A search engine that is out of
            // reach is told apart there and answered 503, and such an attempt may give its address
            // slot back: otherwise retries during an outage lock the address out beyond its end.
            if (V2EnvelopeWriter.isSearchEngineUnavailable(e)) {
                forgiveUncheckedAttempt(limiter, fessConfig, clientIp, username);
            }
            ComponentUtil.getV2EnvelopeWriter().writeInternalError(res, e, logger, "/api/v2/auth/login");
            return;
        }

        // MJ-5: clear the USER rate-limit bucket on successful login so that a legitimate user
        // who exhausted the window (e.g. typo run) is not penalized on their next attempt after
        // providing the correct credentials. The USER bucket is the (clientIp, username)
        // composite, so only this user's own failures are forgiven.
        // The IP bucket is NOT cleared: it also counts the guesses other users made from the same
        // address, and wiping it would let anyone holding one valid account reset the per-address
        // allowance with each success and spray passwords without limit. Only the slot this
        // very request consumed on entry is given back.
        final Map<String, Object> payload = completeLogin(req, res, assist, username, prevUserId, returnTo, () -> {
            limiter.clear(LoginRateLimiter.Scope.USER, userKey);
            limiter.release(LoginRateLimiter.Scope.IP, clientIp);
        });
        if (payload == null) {
            return;
        }
        if (!fessConfig.isValidAdminPassword(password)) {
            // Mirrors LoginAction.login(): a password on password.invalid.admin.passwords signs the
            // user in and asks for a new one. The session of a local user can do nothing else until
            // then (SearchApiV2Manager answers password_change_required); a directory user only gets
            // the prompt, since the password it signed in with is not the one Fess stores.
            assist.requirePasswordChangeIfListed(password);
            payload.put("password_change_required", true);
        }
        ComponentUtil.getV2EnvelopeWriter().writeSuccess(res, payload);
    }

    /**
     * Completes a login whose credential {@link FessLoginAssist#login} has just accepted. Shared by
     * this handler and {@link PasskeyLoginHandler}, so both ways of signing in end the same way:
     * the permissions of the user are resolved (the login is undone if that fails), the
     * {@code LOGIN} activity is recorded, the session id is rotated, the CSRF token is rotated and
     * re-issued, and the success payload is built.
     *
     * @param req the incoming HTTP request
     * @param res the HTTP response, written to only when the login cannot be completed
     * @param assist the login assist holding the freshly bound user bean
     * @param userId the id of the user who has just signed in
     * @param prevUserId the id of the user the session was bound to before the login, or {@code null}
     * @param returnTo the requested {@code return_to}, echoed only when it is a safe relative path
     * @param onSessionStarted the rate-limit bookkeeping of a successful login, run after the CSRF
     *        token is issued and before the payload is built
     * @return the success payload, mutable, or {@code null} when an error response has been written
     * @throws IOException if writing the error envelope fails
     */
    static Map<String, Object> completeLogin(final HttpServletRequest req, final HttpServletResponse res, final FessLoginAssist assist,
            final String userId, final String prevUserId, final String returnTo, final Runnable onSessionStarted) throws IOException {
        final String loggedName = LogUtil.sanitize(userId);
        // Resolve the permissions of the bound user while a failure can still be answered. The
        // user bean reads them lazily, and for an LDAP user that is a directory search that can
        // fail even though the bind just succeeded, e.g. when the directory ACL lets the user read
        // nothing but his own entry. Left to the audit write below, the failure is swallowed
        // there and surfaces again while the payload is built, as a 500 on a session that is
        // already bound. The result is cached by the user, so the later reads cost nothing.
        try {
            assist.getSavedUserBean().ifPresent(FessUserBean::getPermissions);
        } catch (final RuntimeException e) {
            // The credentials were accepted, so this is not a credential failure: the USER slot is
            // not consumed, and no LOGIN_FAILURE record is written. The session the login bound
            // is dropped, otherwise the caller keeps a cookie for a half-made login.
            abandonLogin(req, assist);
            if (e instanceof LdapOperationException) {
                logger.warn("[v2/login] could not resolve the permissions of the user: username={}", loggedName, e);
                ComponentUtil.getV2EnvelopeWriter()
                        .writeError(res, V2ErrorCode.SERVICE_UNAVAILABLE, "directory service is unable to process the request");
            } else {
                ComponentUtil.getV2EnvelopeWriter().writeInternalError(res, e, logger, "/api/v2/auth/login");
            }
            return null;
        }

        // Mirror LoginAction.login(): write the LOGIN record to audit.log as soon as the
        // credentials are verified — before the session/CSRF work below — so the record survives
        // a later failure in that machinery.
        recordLoginActivity(assist);

        // A-1: emit account-switch audit log AFTER successful credential verification so
        // that an unauthenticated attacker with a stolen session cookie cannot trigger a
        // false-positive audit line by posting bad credentials for a different username.
        if (prevUserId != null && !userId.equals(prevUserId)) {
            logger.info("[v2/login] account switch: prevUserId={}, newUserId={}", prevUserId, loggedName);
        }

        // Successful login — rotate the session id to defeat session fixation, then issue
        // a fresh CSRF token. changeSessionId() throws IllegalStateException if no session
        // exists yet; for the v2 API path that can happen when the SPA POSTs without first
        // making a GET — the catch swallows it because the subsequent getSession(true) will
        // create a fresh session anyway.
        try {
            req.changeSessionId();
        } catch (final IllegalStateException ignore) {
            // no session was associated with the request yet — getSession(true) below
            // will create a new one, which is itself unfixable from the outside.
        }
        final HttpSession session = req.getSession(true);
        final SessionCsrfTokenManager csrf = ComponentUtil.getComponent(SessionCsrfTokenManager.class);
        csrf.rotate(session);
        final String token = csrf.issue(session);

        onSessionStarted.run();

        final OptionalThing<FessUserBean> userBean = assist.getSavedUserBean();
        final Map<String, Object> payload;
        if (userBean.isPresent()) {
            payload = buildUserPayload(userBean.get(), token, returnTo);
        } else {
            payload = new LinkedHashMap<>();
            payload.put("csrf_token", token);
            addReturnTo(payload, returnTo);
        }
        return payload;
    }

    /**
     * Takes one slot of the {@link LoginRateLimiter.Scope#IP} bucket for a login attempt, or answers
     * {@code 429 rate_limited} with {@code Retry-After} when the bucket is exhausted or locked out.
     * The slot is kept by a failed attempt and given back by a successful one, so it is what counts
     * the failures from one address. Shared with {@link PasskeyLoginHandler}, which uses the same
     * {@code theme.api.login.*} limits.
     *
     * @param limiter the rate limiter
     * @param clientIp the resolved client IP (see {@link #resolveClientIp})
     * @param res the HTTP response, written to only when the attempt is refused
     * @return {@code true} if the attempt may proceed
     * @throws IOException if writing the error envelope fails
     */
    static boolean takeIpSlot(final LoginRateLimiter limiter, final String clientIp, final HttpServletResponse res) throws IOException {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final int ipLimit = fessConfig.getThemeApiLoginRateLimitPerIpPerMinuteAsInteger();
        final int lockoutSec = fessConfig.getThemeApiLoginLockoutSecondsAsInteger();
        if (limiter.allow(LoginRateLimiter.Scope.IP, clientIp, ipLimit, 60)) {
            return true;
        }
        // The rate-limit gates used to be completely silent, so an operator investigating
        // "login stopped working" had nothing in fess.log to go on. ActivityHelper has no
        // activity type for a throttled attempt and inventing one would change the audit
        // schema, so the record goes to the ordinary log instead.
        //
        // Only the request that actually arms the lockout is a new security event. Every
        // later request during the same lockout also reaches this branch, so logging them
        // all at WARN would let a client that keeps retrying pump the log without bound.
        if (limiter.lockOut(LoginRateLimiter.Scope.IP, clientIp, lockoutSec)) {
            logger.warn("[v2/login] ip rate limit exceeded; locking out for {}s: clientIp={}, limit={}/min", lockoutSec, clientIp, ipLimit);
        } else if (logger.isDebugEnabled()) {
            logger.debug("[v2/login] refused a retry during the active ip lockout: clientIp={}", clientIp);
        }
        res.setHeader("Retry-After", Integer.toString(lockoutSec));
        ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.RATE_LIMITED, "too many login attempts (ip)");
        return false;
    }

    /**
     * Gives back the address slot of an attempt that could not be finished because the users cannot be read, unless
     * the directory was asked about it. The directory is asked first, so with one configured the password has been
     * tried against it, and a right one signs in: giving the slot back would leave guessing at directory passwords
     * unlimited for as long as the search engine is down. A name reserved from the directory is never asked about.
     * Shared with the form login.
     *
     * @param limiter the limiter shared with the form login
     * @param fessConfig the configuration naming the directory and the reserved names
     * @param clientIp the client address
     * @param username the submitted user name
     */
    public static void forgiveUncheckedAttempt(final LoginRateLimiter limiter, final FessConfig fessConfig, final String clientIp,
            final String username) {
        if (StringUtil.isBlank(fessConfig.getLdapProviderUrl()) || fessConfig.isReservedLoginName(username)) {
            limiter.release(LoginRateLimiter.Scope.IP, clientIp);
        }
    }

    /**
     * Writes the generic {@code 401 auth_required} answer of a rejected login. Every login failure
     * a client can see, password or passkey, is this one response, so the reason never leaks.
     *
     * @param res the HTTP response to write to
     * @throws IOException if writing the error envelope fails
     */
    static void writeInvalidCredentials(final HttpServletResponse res) throws IOException {
        ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.AUTH_REQUIRED, "invalid credentials");
    }

    /**
     * Undoes a login that was accepted but cannot be completed: drops the user bean the login
     * bound and invalidates the session, the same way {@link LogoutHandler} ends one. Failures are
     * logged and swallowed so the caller still gets the answer that explains the refusal.
     *
     * @param req the incoming HTTP request
     * @param assist the login assist holding the freshly bound user bean
     */
    private static void abandonLogin(final HttpServletRequest req, final FessLoginAssist assist) {
        try {
            assist.logout();
        } catch (final RuntimeException e) {
            logger.warn("[v2/login] failed to drop the user of a login that could not be completed", e);
        }
        final HttpSession session = req.getSession(false);
        if (session != null) {
            try {
                session.invalidate();
            } catch (final IllegalStateException ignore) {
                // FessLoginAssist.logout() may have already invalidated the session.
            }
        }
    }

    /**
     * Writes the {@code LOGIN} activity record for a just-authenticated user, mirroring
     * {@code LoginAction.login()} so the v2 endpoint produces the same audit.log line as the
     * classic flow.
     *
     * <p>Audit-sink failures are logged and swallowed: the credentials have already been
     * verified at this point, so turning a broken audit sink into a {@code 500} would revoke an
     * authentication that actually succeeded.</p>
     *
     * @param assist the login assist holding the freshly bound user bean
     */
    private static void recordLoginActivity(final FessLoginAssist assist) {
        try {
            ComponentUtil.getActivityHelper().login(assist.getSavedUserBean());
        } catch (final RuntimeException e) {
            logger.warn("[v2/login] failed to write the LOGIN audit record", e);
        }
    }

    /**
     * Writes the {@code LOGIN_FAILURE} activity record for a rejected credential, mirroring
     * {@code LoginAction.login()}. Only the credential class and the user id reach the log —
     * {@code ActivityHelper} never reads the password out of the credential.
     *
     * <p>Audit-sink failures are logged and swallowed so the caller still receives the generic
     * {@code 401} rather than a {@code 500} that would disclose an internal fault.</p>
     *
     * @param username the submitted user name
     * @param password the submitted password (never written to the audit record)
     */
    private void recordLoginFailureActivity(final String username, final String password) {
        try {
            ComponentUtil.getActivityHelper().loginFailure(OptionalThing.of(new LocalUserCredential(username, password)));
        } catch (final RuntimeException e) {
            logger.warn("[v2/login] failed to write the LOGIN_FAILURE audit record", e);
        }
    }

    /**
     * Builds the standard success payload for a logged-in user.
     * Uses {@link UserPayloads#toJson(FessUserBean)} to guarantee shape parity
     * with MeHandler (MJ-28).
     */
    private static Map<String, Object> buildUserPayload(final FessUserBean u, final String token, final String returnTo) {
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("user", ComponentUtil.getV2UserPayloads().toJson(u));
        payload.put("csrf_token", token);
        addReturnTo(payload, returnTo);
        return payload;
    }

    /**
     * MJ-8: Validates and adds return_to to the payload only when it passes the
     * allowlist pattern. Rejects protocol-relative URLs, backslashes, NUL, and
     * any ASCII control character. The pattern requires a leading '/' so relative
     * paths below the app root are always safe.
     */
    private static void addReturnTo(final Map<String, Object> payload, final String returnTo) {
        // Silent-drop oversized return_to values before any further validation.
        if ((returnTo == null) || (returnTo.length() > 10000)) {
            return;
        }
        // Reject if it contains any ASCII control character (includes \r, \n, \t, NUL).
        for (int i = 0; i < returnTo.length(); i++) {
            final char c = returnTo.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                return;
            }
        }
        // Reject protocol-relative (//) and non-relative paths; apply character allowlist.
        if (!returnTo.startsWith("/") || returnTo.startsWith("//") || !SAFE_RETURN_TO.matcher(returnTo).matches()) {
            return;
        }
        payload.put("return_to", returnTo);
    }

    /**
     * Strictly coerces a JSON value to {@code String}. Non-string types (numbers,
     * booleans, arrays, objects, null) all return {@code null} — matching the
     * pattern used by other v2 handlers (e.g. ClickHandler). Calling
     * {@code Object.toString()} here would silently accept e.g. {@code 42} as a
     * username and let the auth flow proceed with a stringified non-string, which
     * is not what the wire contract intends.
     */
    private String stringOrNull(final Object v) {
        return v instanceof final String s ? s : null;
    }

    /** Separator for USER-scope composite keys. NUL cannot appear in a resolved IP. */
    static final String USER_SCOPE_KEY_SEP = "\u0000";

    /**
     * Builds the USER-scope rate-limit key scoped to the originating client IP so that an
     * unauthenticated attacker cannot lock a victim's account by name from a different IP.
     * The limiter treats the key as opaque, so the (IP,user) scoping lives entirely
     * here in the handler — {@code LoginRateLimiter.Scope.USER} keeps its plain-key contract
     * (also used by PasswordChangeHandler with a bare userId).
     *
     *
     * <p>The name is lower-cased, and only here: a directory compares an account name without regard
     * to case, so a client that varies the case of one name would otherwise get a bucket per spelling.
     * The name is the one the directory is asked about ({@code FessProp#getLoginAttemptName}): the
     * blanks around it are dropped, because a directory ignores them when it compares a uid, so " alice"
     * signs in as alice, and so is what {@code ldap.max.username.length} cuts off, so with a limit of 5
     * "alice1" and "alice2" are guesses at one account. A name that never goes to the directory is kept
     * whole. The name in the lockout log line is still the name as typed. {@code LoginAction} builds the
     * same key.</p>
     *
     * @param clientIp resolved client IP (see {@link #resolveClientIp})
     * @param username submitted username
     * @return composite key {@code clientIp + NUL + lower-cased username}
     */
    String userScopeKey(final String clientIp, final String username) {
        return clientIp + USER_SCOPE_KEY_SEP + ComponentUtil.getFessConfig().getLoginAttemptName(username).toLowerCase(Locale.ROOT);
    }

    /**
     * Resolves the client IP via {@code RateLimitHelper} (honours proxy headers),
     * falling back to {@link HttpServletRequest#getRemoteAddr()} when the helper
     * is not available — e.g. in slim test DI graphs.
     */
    static String resolveClientIp(final HttpServletRequest req) {
        try {
            return ComponentUtil.getRateLimitHelper().getClientIp(req);
        } catch (final RuntimeException e) {
            // Only the first failure per JVM is logged: the login endpoint is anonymous and reached on
            // every attempt, so a line per attempt would be a log a client can fill.
            LogUtil.warnOnce(logger, "rateLimitHelper", "RateLimitHelper.getClientIp unavailable; falling back to getRemoteAddr", e);
            return req.getRemoteAddr();
        }
    }

}
