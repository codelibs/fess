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
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalThing;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Handles {@code POST /api/v2/auth/logout}.
 *
 * <p>The endpoint is idempotent — calling it without a session still returns
 * {@code {"ok": true}} so SPAs can fire-and-forget on tab close. When a session
 * does exist it is invalidated; the CSRF token need not be rotated explicitly
 * because {@code session.invalidate()} discards the entire session including all
 * CSRF state.</p>
 *
 * <p>{@link IllegalStateException} from {@code session.invalidate()} is silently
 * swallowed: {@link FessLoginAssist#logout()} may already have invalidated the
 * session internally, and the contract is "idempotent ok".</p>
 */
public class LogoutHandler {

    private static final Logger logger = LogManager.getLogger(LogoutHandler.class);

    /**
     * Default constructor. The handler is stateless and intended to be
     * instantiated once by the API manager and shared across concurrent requests.
     */
    public LogoutHandler() {
        // no-op
    }

    /**
     * Processes one {@code /api/v2/auth/logout} POST request.
     *
     * <p>Runs the SSO logout for the bound user, invokes
     * {@link FessLoginAssist#logout()} (swallowing failures so the call remains
     * idempotent) and then invalidates the underlying {@link HttpSession} when
     * one exists. Rejects non-{@code POST} methods with
     * {@link V2ErrorCode#METHOD_NOT_ALLOWED}; otherwise always writes a success
     * envelope of {@code {"ok": true}}, plus {@code redirect_url} when the SSO provider names a
     * single-logout URL.</p>
     *
     * @param req the incoming HTTP request
     * @param res the HTTP response to write to
     * @throws IOException if writing the envelope fails
     */
    public void handle(final HttpServletRequest req, final HttpServletResponse res) throws IOException {
        if (!"POST".equalsIgnoreCase(req.getMethod())) {
            res.setHeader("Allow", "POST");
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.METHOD_NOT_ALLOWED, "method not allowed");
            return;
        }
        String redirectUrl = null;
        try {
            final FessLoginAssist assist = ComponentUtil.getFessLoginAssist();
            // Mirror LogoutAction.index(): the LOGOUT record must be written BEFORE logout()
            // drops the user bean, otherwise the audit line degrades to "user:-".
            recordLogoutActivity(assist);
            redirectUrl = runSsoLogout(assist);
            assist.logout();
        } catch (final Exception e) {
            // logout is idempotent — no session or unavailable login subsystem; log WARN for
            // actual logout failures but still respond 200 ok (caller's intent is satisfied).
            logger.warn("[v2/logout] logout call failed", e);
        }
        final HttpSession session = req.getSession(false);
        if (session != null) {
            try {
                session.invalidate();
            } catch (final IllegalStateException ignore) {
                // FessLoginAssist.logout() may have already invalidated the session.
            }
        }
        // As LogoutAction does: the cookie of the user code must not stay in the browser after the login ended.
        ComponentUtil.getUserInfoHelper().deleteUserCodeFromCookie(req);
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ok", true);
        if (StringUtil.isNotBlank(redirectUrl)) {
            payload.put("redirect_url", redirectUrl);
        }
        ComponentUtil.getV2EnvelopeWriter().writeSuccess(res, payload);
    }

    /**
     * Writes the {@code LOGOUT} activity record, mirroring {@code LogoutAction.index()} so the
     * v2 endpoint produces the same audit.log line as the classic flow. Nothing is written when
     * no user is bound: a logout that ended no session is not an event, and a line naming nobody
     * only dilutes the log an operator reads to find out who did what.
     *
     * <p>Audit-sink failures are logged and swallowed so the actual logout still runs and the
     * endpoint stays idempotent.</p>
     *
     * @param assist the login assist still holding the user bean to be logged out
     */
    private void recordLogoutActivity(final FessLoginAssist assist) {
        try {
            assist.getSavedUserBean().ifPresent(user -> ComponentUtil.getActivityHelper().logout(assist.getSavedUserBean()));
        } catch (final RuntimeException e) {
            logger.warn("[v2/logout] failed to write the LOGOUT audit record", e);
        }
    }

    /**
     * Runs the SSO logout for the bound user, mirroring {@code LogoutAction.index()} so a session
     * ended through the v2 API is torn down at the identity provider as well as locally.
     *
     * <p>For Entra ID this is the only thing that evicts the user's tokens from the MSAL4J token
     * cache shared by the whole application ({@code EntraIdAuthenticator.logout()} calls
     * {@code removeAccount}). That cache expires nothing by itself, so skipping this call leaves
     * the tokens of everyone who logs out through the v2 API resident for the life of the JVM.</p>
     *
     * <p>{@code SsoManager.logout} answers with the provider's single-logout URL, which
     * {@code LogoutAction} redirects to. The v2 API writes a JSON envelope instead, so the URL is
     * returned for the envelope and the client navigates there. Like the audit write, failures are
     * logged and swallowed: the local logout must still happen and the endpoint must stay
     * idempotent. An absent user bean is simply skipped.</p>
     *
     * @param assist the login assist still holding the user bean to be logged out
     * @return the single-logout URL, or null when there is none
     */
    private String runSsoLogout(final FessLoginAssist assist) {
        try {
            final OptionalThing<FessUserBean> user = assist.getSavedUserBean();
            return user.isPresent() ? ComponentUtil.getSsoManager().logout(user.get()) : null;
        } catch (final RuntimeException e) {
            logger.warn("[v2/logout] failed to run the SSO logout", e);
            return null;
        }
    }
}
