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
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.api.v2.V2ErrorCode;
import org.codelibs.fess.app.service.UserService;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.app.web.base.login.LocalUserCredential;
import org.codelibs.fess.entity.FessUser;
import org.codelibs.fess.exception.UserConflictException;
import org.codelibs.fess.ldap.LdapUser;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.user.exentity.User;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.dbflute.optional.OptionalEntity;
import org.dbflute.optional.OptionalThing;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Handles {@code POST /api/v2/auth/password}.
 *
 * <p>Changes the current user's password. The handler requires an active
 * session ({@code 401 auth_required} otherwise) and the caller's
 * {@code current_password} — when blank the response is
 * {@code 400 invalid_request}, when wrong the response is
 * {@code 401 auth_required}. The new password is validated against the
 * system's password policy ({@code SystemHelper#validatePassword}), and the
 * actual store is delegated to {@link UserService#changePassword(String, String, String)}, which
 * writes only while the stored password is still the verified {@code current_password}: when
 * another request has changed it in between, the response is {@code 409 conflict}. That applies to a
 * local {@link User}; for a directory (LDAP) login no stored password is compared, so two simultaneous
 * changes may both succeed.
 * Confirm-password mismatch and a blank new password both yield
 * {@code 400 invalid_request}.</p>
 *
 * <p>Only the session of a local user or of a directory user may change a password. The session of a user that
 * SAML, OpenID Connect or Entra ID authenticated carries only a name, which may also be the name of a local
 * user, so it is answered {@code 401 auth_required} as no session is, before any password is looked at; the
 * passkey endpoints answer such a session the same way. A directory session (an LDAP login, or SPNEGO, which
 * looks the user up in the directory) changes the password in the directory, but the stored hash of a
 * local user of the same name is not its to change: when {@code current_password} verifies only against that
 * hash, it is answered as a wrong {@code current_password}. When {@code ldap.admin.enabled} does not let Fess change
 * the directory, a directory session cannot change any password, and is answered {@code 401 auth_required} as an SSO
 * session is (see {@link UserService#changeOwnPassword}).</p>
 *
 * <p>Request body shape:</p>
 * <pre>{@code
 * { "current_password": "...", "new_password": "...", "confirm_password": "..." }
 * }</pre>
 *
 * <p>All three fields are required. A local session verifies {@code current_password}
 * against the stored password of its own account only
 * ({@link FessLoginAssist#isStoredPassword}); a directory session verifies it as a login
 * does ({@link FessLoginAssist#findLoginUser}).</p>
 *
 * <p>C-3: although the caller is already authenticated, a stolen-session attacker
 * could otherwise brute-force {@code current_password} unbounded. The handler
 * therefore consults the {@link LoginRateLimiter} per-user bucket (same
 * configuration as {@code /api/v2/auth/login}): a {@link LoginRateLimiter#peek}
 * gates entry, an {@link LoginRateLimiter#allow} consumes a slot on wrong-password,
 * and {@link LoginRateLimiter#clear} resets the bucket on success — mirroring
 * {@link LoginHandler}. When the user bucket is exhausted, the handler returns
 * {@code 429 rate_limited} with a {@code Retry-After} header.</p>
 *
 * <p>M-3 session contract: After a successful password change the current HTTP session
 * is invalidated ({@link HttpSession#invalidate()}) so any session token that was
 * exfiltrated before the change cannot be reused. The response includes
 * {@code re_login_required: true} so the SPA can redirect to the login page.
 * Note that {@code csrf_token} is NOT returned in the success response because the
 * session that held the old token has already been destroyed; the SPA must obtain a
 * fresh token after re-authenticating. The other concurrent sessions of the same user end
 * on their next request: {@link UserService#changePassword} records the time of the change
 * in the user document, and {@link FessLoginAssist#getSavedUserBean()} ends a session that was
 * opened before it.</p>
 *
 * <p>MJ-30 i18n contract: {@code error.message} values in this handler are
 * developer-facing English strings. Clients MUST use {@code error.code}
 * (the V2ErrorCode token) for user-facing i18n. Handlers also emit a stable
 * {@code error.details.reason} token (and {@code min_length} for
 * {@code errors.password_length}, {@code max_bytes} for {@code errors.password_too_long})
 * so clients can localize the specific failure.</p>
 */
public class PasswordChangeHandler {

    private static final Logger logger = LogManager.getLogger(PasswordChangeHandler.class);

    private static final int MAX_BODY_BYTES = 4 * 1024;

    private final LoginRateLimiter limiter;

    /**
     * Default constructor used by the DI container. The handler resolves the
     * shared {@link LoginRateLimiter} lazily so DI bootstrap order is not
     * constrained. The handler holds no per-request state and is safe to share
     * across concurrent requests.
     */
    public PasswordChangeHandler() {
        this(null);
    }

    /**
     * Test-friendly constructor allowing the caller to inject a specific
     * {@link LoginRateLimiter} instance. Passing {@code null} causes the
     * handler to resolve the DI-managed singleton via
     * {@link ComponentUtil#getLoginRateLimiter()} on first use, with a
     * graceful fallback (no-op limiter) when the component is not registered
     * — e.g. in slim test harnesses.
     *
     * @param limiter the rate limiter to use, or {@code null} to resolve via DI
     */
    PasswordChangeHandler(final LoginRateLimiter limiter) {
        this.limiter = limiter;
    }

    private LoginRateLimiter limiter() {
        if (limiter != null) {
            return limiter;
        }
        try {
            return ComponentUtil.getLoginRateLimiter();
        } catch (final RuntimeException e) {
            // Slim test harness without the limiter registered: degrade to a
            // no-op limiter so the password-change flow itself stays testable.
            return null;
        }
    }

    /**
     * Processes one {@code POST /api/v2/auth/password} request.
     *
     * <p>Requires an authenticated session, then re-verifies the supplied
     * {@code current_password} (see the class description) before
     * updating the stored hash. On success the current HTTP session is invalidated
     * (M-3) and the response includes {@code re_login_required: true}. Because
     * the session is destroyed the response does not carry a rotated CSRF token;
     * the SPA must obtain a fresh token after re-authenticating.</p>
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
        // M-17: split DI-binding/lookup failure from "no user bean present". A genuine
        // anonymous caller still produces AUTH_REQUIRED (401); a system-level lookup
        // failure produces INTERNAL_ERROR (500) so the user does not see a misleading
        // "please log in again" when the real issue is server-side.
        final FessLoginAssist assist;
        try {
            assist = ComponentUtil.getFessLoginAssist();
        } catch (final RuntimeException e) {
            logger.warn("/api/v2/auth/password: could not acquire FessLoginAssist", e);
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.INTERNAL_ERROR, "internal error");
            return;
        }
        final OptionalThing<FessUserBean> userBean;
        try {
            userBean = assist.getSavedUserBean();
        } catch (final RuntimeException e) {
            logger.warn("/api/v2/auth/password: getSavedUserBean failed", e);
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.INTERNAL_ERROR, "internal error");
            return;
        }
        if (!userBean.isPresent()) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.AUTH_REQUIRED, "login required");
            return;
        }
        // The password that current_password is checked against is the one of the local user (or the directory user)
        // of that name, not of whoever the session belongs to: the session of SAML, OpenID Connect or Entra ID of the
        // same name must not be able to change it.
        final FessUser sessionUser = userBean.get().getFessUser();
        if (!(sessionUser instanceof User || sessionUser instanceof LdapUser)) {
            if (logger.isDebugEnabled()) {
                logger.debug("/api/v2/auth/password: refused: userId={}, reason=not_a_local_or_directory_user", userBean.get().getUserId());
            }
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.AUTH_REQUIRED, "login required");
            return;
        }
        // A directory session changes the password in the directory, which ldap.admin.enabled must allow: without it nothing
        // would change but the local user of the same name, which is not the session's, so it is refused the same way.
        if (sessionUser instanceof LdapUser && !ComponentUtil.getFessConfig().isLdapAdminEnabled(userBean.get().getUserId())) {
            if (logger.isDebugEnabled()) {
                logger.debug("/api/v2/auth/password: refused: userId={}, reason=directory_password_not_managed",
                        userBean.get().getUserId());
            }
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.AUTH_REQUIRED, "login required");
            return;
        }
        final Map<String, Object> body;
        try {
            body = ComponentUtil.getV2JsonBody().read(req, MAX_BODY_BYTES);
        } catch (final V2JsonBody.PayloadTooLargeException e) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.PAYLOAD_TOO_LARGE, e.getMessage());
            return;
        } catch (final V2JsonBody.UnsupportedMediaTypeException e) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.UNSUPPORTED_MEDIA_TYPE, e.getMessage());
            return;
        } catch (final V2JsonBody.MalformedJsonException e) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.INVALID_REQUEST, e.getMessage());
            return;
        }
        final String currentPw = stringOrNull(body.get("current_password"));
        final String newPw = stringOrNull(body.get("new_password"));
        final String confirm = stringOrNull(body.get("confirm_password"));
        if (StringUtil.isBlank(currentPw)) {
            ComponentUtil.getV2EnvelopeWriter()
                    .writeErrorWithDetails(res, V2ErrorCode.INVALID_REQUEST, "current_password is required",
                            Map.of("reason", "current_password_required"));
            return;
        }
        try {
            final int maxPwLen = ComponentUtil.getFessConfig().getPasswordMaxLengthOrDefault();
            if (currentPw.length() > maxPwLen) {
                throw new InvalidRequestParameterException("current_password exceeds the maximum length of " + maxPwLen);
            }
            if (confirm != null && confirm.length() > maxPwLen) {
                throw new InvalidRequestParameterException("confirm_password exceeds the maximum length of " + maxPwLen);
            }
        } catch (final InvalidRequestParameterException e) {
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.INVALID_REQUEST, e.getMessage());
            return;
        }
        if (newPw == null || newPw.isBlank()) {
            ComponentUtil.getV2EnvelopeWriter()
                    .writeErrorWithDetails(res, V2ErrorCode.INVALID_REQUEST, "new_password is required",
                            Map.of("reason", "new_password_required"));
            return;
        }
        if (!newPw.equals(confirm)) {
            ComponentUtil.getV2EnvelopeWriter()
                    .writeErrorWithDetails(res, V2ErrorCode.INVALID_REQUEST, "passwords do not match",
                            Map.of("reason", "password_mismatch"));
            return;
        }
        final String userId = userBean.get().getUserId();

        // C-3: rate-limit the current_password verification on a per-user bucket. We use the
        // same FessConfig thresholds as /api/v2/auth/login so an operator can tune one set
        // of knobs. peek() short-circuits when the bucket is already exhausted; allow() is
        // called only on the failure path so a system error does not count against the
        // legitimate user's quota.
        final LoginRateLimiter rate = limiter();
        int userLimit = 0;
        int lockoutSec = 0;
        if (rate != null) {
            try {
                final FessConfig fessConfig = ComponentUtil.getFessConfig();
                userLimit = fessConfig.getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
                lockoutSec = fessConfig.getThemeApiLoginLockoutSecondsAsInteger();
            } catch (final RuntimeException e) {
                // FessConfig unavailable in a slim test harness: keep sentinels (0,0) which
                // makes the limiter calls below into no-ops rather than blocking the flow.
                logger.warn("/api/v2/auth/password: could not read rate-limit config; gate disabled", e);
            }
        }
        if (rate != null && userLimit > 0 && !rate.peek(LoginRateLimiter.Scope.USER, userId, userLimit, 60)) {
            // Only the request that arms the lockout is a new security event; every later
            // request during the same lockout reaches this branch too, so logging them all at
            // WARN would let a stolen-session attacker pump the log without bound.
            if (rate.lockOut(LoginRateLimiter.Scope.USER, userId, lockoutSec)) {
                logger.warn("/api/v2/auth/password: rate limit exceeded; locking out for {}s: userId={}, limit={}/min", lockoutSec,
                        LogUtil.sanitize(userId), userLimit);
            } else if (logger.isDebugEnabled()) {
                logger.debug("/api/v2/auth/password: refused a retry during the active lockout: userId={}", userId);
            }
            res.setHeader("Retry-After", Integer.toString(Math.max(lockoutSec, 1)));
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.RATE_LIMITED, "too many password-change attempts");
            return;
        }

        // Re-authenticate the current user with the supplied current_password. A local session is checked against the
        // stored password of its own account, with the hash compare and timing padding of the login flow: findLoginUser
        // asks the directory first, which may hold another password for that name.
        final boolean verified;
        try {
            if (sessionUser instanceof User) {
                verified = assist.isStoredPassword(userId, currentPw);
            } else {
                // A directory login falls back to the local user of the same name, and verifies the local hash. That is not
                // the password the directory session owns, so it counts as wrong.
                final OptionalEntity<? extends FessUser> found = assist.findLoginUser(new LocalUserCredential(userId, currentPw));
                verified = found != null && found.isPresent() && !(found.get() instanceof User);
            }
        } catch (final RuntimeException e) {
            ComponentUtil.getV2EnvelopeWriter().writeInternalError(res, e, logger, "/api/v2/auth/password verification");
            return;
        }
        if (!verified) {
            // Wrong current_password: consume one user-bucket slot. If the bucket has just
            // been exhausted, escalate to 429 with Retry-After (same pattern as LoginHandler).
            if (rate != null && userLimit > 0 && !rate.allow(LoginRateLimiter.Scope.USER, userId, userLimit, 60)) {
                if (rate.lockOut(LoginRateLimiter.Scope.USER, userId, lockoutSec)) {
                    logger.warn("/api/v2/auth/password: rate limit exhausted; locking out for {}s: userId={}, limit={}/min", lockoutSec,
                            LogUtil.sanitize(userId), userLimit);
                } else if (logger.isDebugEnabled()) {
                    // The peek() gate above admitted this request, so an active lockout here
                    // means a concurrent request armed it in between — already reported.
                    logger.debug("/api/v2/auth/password: bucket exhausted while a lockout was already active: userId={}", userId);
                }
                res.setHeader("Retry-After", Integer.toString(Math.max(lockoutSec, 1)));
                ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.RATE_LIMITED, "too many password-change attempts");
                return;
            }
            ComponentUtil.getV2EnvelopeWriter()
                    .writeErrorWithDetails(res, V2ErrorCode.AUTH_REQUIRED, "invalid current password",
                            Map.of("reason", "invalid_current_password"));
            return;
        }
        final String validationError = ComponentUtil.getSystemHelper().validatePassword(newPw);
        if (StringUtil.isNotBlank(validationError)) {
            final Map<String, Object> details = new LinkedHashMap<>();
            details.put("reason", validationError);
            if ("errors.password_length".equals(validationError)) {
                final Integer minLength = ComponentUtil.getFessConfig().getPasswordMinLengthAsInteger();
                if (minLength != null) {
                    details.put("min_length", minLength);
                }
            } else if ("errors.password_too_long".equals(validationError)) {
                details.put("max_bytes", ComponentUtil.getPasswordHashHelper().getMaxPasswordBytes());
            }
            ComponentUtil.getV2EnvelopeWriter()
                    .writeErrorWithDetails(res, V2ErrorCode.INVALID_REQUEST, "weak password: " + validationError, details);
            return;
        }
        try {
            // Only a local user has a stored hash that current_password was verified against. A directory
            // (LDAP) login succeeds without consulting it, and the local row of that name may hold another hash.
            final String verifiedLocalPassword = sessionUser instanceof User ? currentPw : null;
            ComponentUtil.getComponent(UserService.class).changeOwnPassword(sessionUser, verifiedLocalPassword, newPw);
        } catch (final UserConflictException e) {
            // the stored password is no longer current_password (another request changed it), or the user was changed by someone
            // else on each of the attempts of changePassword: the local hash was not written
            logger.warn("[v2/password] the user was changed concurrently: userId={}", LogUtil.sanitize(userId));
            ComponentUtil.getV2EnvelopeWriter()
                    .writeError(res, V2ErrorCode.CONFLICT,
                            "the password or the user was changed concurrently; check the current password and retry");
            return;
        } catch (final Exception e) {
            ComponentUtil.getV2EnvelopeWriter().writeInternalError(res, e, logger, "/api/v2/auth/password changePassword");
            return;
        }
        // The session ends below, but that is best effort: whatever survives of it must not stay held back.
        try {
            assist.acceptRequiredPasswordChange();
        } catch (final RuntimeException e) {
            logger.debug("/api/v2/auth/password: could not lift the required password change for userId={}", userId, e);
        }
        ComponentUtil.getActivityHelper().passwordChanged(userBean, userId);
        // C-3: successful change resets the per-user bucket so any earlier failed attempts
        // in the same window are forgiven — mirrors LoginHandler's MJ-5 reset.
        if (rate != null) {
            rate.clear(LoginRateLimiter.Scope.USER, userId);
        }
        // M-3: invalidate the current session so any exfiltrated session token is
        // immediately revoked. This must happen BEFORE writing the response because the
        // servlet container may flush cookie-clearing headers together with the response.
        // We do NOT rotate-and-return a CSRF token here: the session is destroyed, so any
        // token would belong to a non-existent session and be useless to the SPA.
        //
        // re_login_required:true signals the SPA that the password has changed and it
        // must redirect to the login page to obtain a fresh session and CSRF token.
        // The other concurrent sessions of the same user end on their next request, see
        // FessLoginAssist#getSavedUserBean().
        //
        // MINOR-4: call assist.logout() first so that remember-me cookies are cleared —
        // matching the LogoutHandler pattern. Failures are swallowed so that
        // session.invalidate() still runs regardless. Note that assist.logout() writes no
        // audit record of its own: the LOGOUT activity is emitted by the caller (LogoutAction
        // in the classic flow, LogoutHandler on the v2 path), and a password change is not a
        // logout event, so none is written here.
        try {
            assist.logout();
        } catch (final Exception e) {
            // logout is best-effort: unavailable session manager or already-logged-out state
            // must not prevent the session invalidation that follows.
            logger.debug("/api/v2/auth/password: assist.logout() failed for userId={}; continuing session invalidation", userId);
        }
        boolean sessionInvalidated = false;
        final HttpSession session = req.getSession(false);
        if (session != null) {
            try {
                session.invalidate();
                sessionInvalidated = true;
            } catch (final IllegalStateException e) {
                // Already invalidated by another thread, the container, or assist.logout() — safe to ignore.
                logger.debug("/api/v2/auth/password: session was already invalidated for userId={}", userId);
                sessionInvalidated = true;
            }
        }
        logger.info("/api/v2/auth/password: password changed; userId={}, sessionInvalidated={}", LogUtil.sanitize(userId),
                sessionInvalidated);
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ok", true);
        payload.put("re_login_required", true);
        ComponentUtil.getV2EnvelopeWriter().writeSuccess(res, payload);
    }

    /**
     * M-10: coerce a JSON value to a String only when it actually is a String. A
     * numeric {@code current_password} (e.g. {@code 12345}) would have been silently
     * stringified by {@code v.toString()} and could mask bugs in callers; treat any
     * non-string value as missing instead.
     */
    private String stringOrNull(final Object v) {
        return v instanceof final String s ? s : null;
    }
}
