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

import java.util.Locale;
import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.api.v2.V2EnvelopeWriter;
import org.codelibs.fess.api.v2.handlers.LoginHandler;
import org.codelibs.fess.api.v2.handlers.LoginRateLimiter;
import org.codelibs.fess.app.service.PasskeyService;
import org.codelibs.fess.app.service.UserService;
import org.codelibs.fess.app.web.base.FessLoginAction;
import org.codelibs.fess.app.web.base.login.LocalUserCredential;
import org.codelibs.fess.exception.LdapOperationException;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.codelibs.fess.util.RenderDataUtil;
import org.dbflute.optional.OptionalEntity;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.web.Execute;
import org.lastaflute.web.login.exception.LoginFailureException;
import org.lastaflute.web.login.redirect.LoginRedirectBean;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.response.render.RenderData;
import org.lastaflute.web.validation.VaErrorHook;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpSession;

/**
 * The login action.
 */
public class LoginAction extends FessLoginAction {

    /**
     * Default constructor.
     */
    public LoginAction() {
    }

    private static final Logger logger = LogManager.getLogger(LoginAction.class);

    private static final String INVALID_OLD_PASSWORD = "LoginAction.invalidOldPassword";

    /** Joins the address and the user name in a USER-scope key; the same separator as {@code LoginHandler}. */
    private static final String USER_SCOPE_KEY_SEP = "\u0000";

    // ===================================================================================
    // Attribute
    //
    @Resource
    private UserService userService;

    /** Tells whether passkey login is effectively available (enabled and configured). */
    @Resource
    protected PasskeyService passkeyService;

    // ===================================================================================
    //                                                                       Login Execute
    //                                                                      ==============

    /**
     * Displays the login page, or sends a user who is already signed in where a login would have sent them.
     *
     * <p>Asking a signed-in user to sign in again leaves them with a form that cannot do anything for
     * them, for example when a blocked cross-site logout or a bookmark leads here. The target is the
     * one {@link #redirectByUser} gives a user who has just logged in: it is a page the user's roles
     * can open, so it does not send the user back here.</p>
     *
     * <p>A session that must change its password first is sent here from every other page, and is
     * asked for the new password. The change is checked with the password typed at the login, which
     * only the session of the node that opened it holds (the session store never writes it); on another
     * node it is checked against the passwords of {@code password.invalid.admin.passwords}, see
     * {@link #changePassword(PasswordForm)}.</p>
     *
     * @return the HTML response for the login page, or the redirect for a signed-in user
     */
    @Execute
    public HtmlResponse index() {
        final OptionalThing<FessUserBean> user = getUserBean();
        if (user.isPresent() && user.get().isPasswordChangeRequired()) {
            return asNewPasswordPage();
        }
        getSession().ifPresent(session -> session.removeAttribute(INVALID_OLD_PASSWORD));
        if (user.isPresent()) {
            return redirectByUser(user.get());
        }
        return asIndexPage(null).useForm(LoginForm.class);
    }

    /**
     * Every page of this action is open to a session that must change its password first: it is
     * where the password is changed, or where the user logs in again.
     *
     * @return true
     */
    @Override
    protected boolean isAvailableBeforePasswordChange() {
        return true;
    }

    /**
     * Shows the new-password page with a transaction token, which {@link #changePassword(PasswordForm)}
     * verifies, as the login form does.
     *
     * @return the HTML response for the new-password page
     */
    private HtmlResponse asNewPasswordPage() {
        saveToken();
        return asHtml(path_AdminLogin_NewpasswordJsp).useForm(PasswordForm.class);
    }

    private HtmlResponse asIndexPage(final LoginForm form) {
        if (form != null) {
            form.clearSecurityInfo();
        }
        return asHtml(path_AdminLogin_IndexJsp).renderWith(data -> {
            saveToken();
            registerPasskeyLogin(data);
        });
    }

    /**
     * Tells the login page whether to offer the passkey button, and where the passkey login goes. The button
     * follows {@link PasskeyService#isEnabled()}, not the raw flag, so a half-configured feature shows nothing.
     * The target is the path the password login would redirect to, the one saved when a secured page sent the
     * user here, if there is a safe one; without it the page goes to the admin top.
     *
     * @param data the render data of the login page
     */
    protected void registerPasskeyLogin(final RenderData data) {
        final boolean enabled = passkeyService.isEnabled();
        data.register("passkeyLogin", enabled);
        if (enabled) {
            fessLoginAssist.getLoginRedirectBean()
                    .filter(LoginRedirectBean::hasRedirectPath)
                    .ifPresent(bean -> RenderDataUtil.register(data, "passkeyRedirectPath", toSafeRedirectPath(bean.getRedirectPath())));
        }
    }

    /**
     * Narrows a saved request path to what a browser may be sent to: a path of this application, starting with
     * a single slash. The saved path is relative to the context path, so a leading {@code //} or a backslash
     * would turn into another host once the page prefixes its context path.
     *
     * @param path the saved request path and query
     * @return the path, or {@code null} when it is not a plain application path
     */
    protected static String toSafeRedirectPath(final String path) {
        if (path == null || !path.startsWith("/") || path.startsWith("//") || path.indexOf('\\') >= 0) {
            return null;
        }
        for (int i = 0; i < path.length(); i++) {
            if (Character.isISOControl(path.charAt(i))) {
                return null;
            }
        }
        return path;
    }

    /**
     * Handles user login with the provided credentials.
     *
     * @param form the login form containing username and password
     * @return the HTML response after login attempt
     */
    @Execute
    public HtmlResponse login(final LoginForm form) {
        validate(form, messages -> {}, () -> asIndexPage(form));
        verifyToken(() -> asIndexPage(form));
        final String username = form.username;
        final String password = form.password;
        form.clearSecurityInfo();
        // The same per-address and per-user allowances as /api/v2/auth/login, on the same buckets: this form
        // checks the same credentials, so it must not be a way around the limit.
        final LoginRateLimiter limiter = ComponentUtil.getLoginRateLimiter();
        final String clientIp = ComponentUtil.getRateLimitHelper().getClientIp(request);
        if (isThrottled(limiter, clientIp, username)) {
            throwValidationError(messages -> messages.addErrorsLoginError(GLOBAL), () -> asIndexPage(form));
        }
        try {
            final HtmlResponse loginRedirect = fessLoginAssist.loginRedirect(new LocalUserCredential(username, password), op -> {}, () -> {
                activityHelper.login(getUserBean());
                userInfoHelper.deleteUserCodeFromCookie(request);
                return getHtmlResponse();
            });
            // Give back only what this attempt took: the user's own failures, and the one address slot it consumed.
            forgiveAttempt(limiter, clientIp, username);
            if (ComponentUtil.getFessConfig().isValidAdminPassword(password)) {
                return loginRedirect;
            }
            getSession().ifPresent(session -> session.setAttribute(INVALID_OLD_PASSWORD, password));
            // A local user can do nothing else until the password is changed (see FessBaseAction#godHandPrologue).
            fessLoginAssist.requirePasswordChangeIfListed(password);
            return asNewPasswordPage();
        } catch (final LoginFailureException lfe) {
            if (logger.isInfoEnabled()) {
                logger.info("Login failed for user: username={}, reason={}", LogUtil.sanitize(username),
                        LogUtil.sanitize(lfe.getMessage()));
            }
            activityHelper.loginFailure(OptionalThing.of(new LocalUserCredential(username, password)));
            recordFailure(limiter, clientIp, username);
            throwValidationError(messages -> messages.addErrorsLoginError(GLOBAL), () -> asIndexPage(form));
        } catch (final LdapOperationException e) {
            // The bind succeeded and the user is bound to the session already, but the directory could not tell what
            // the user may see: that is not a failed login, and the session must not be left half-made, as in
            // /api/v2/auth/login.
            logger.warn("[login] could not resolve the permissions of the user: username={}", LogUtil.sanitize(username), e);
            fessLoginAssist.logout();
            throwValidationError(messages -> messages.addErrorsLoginFailure(GLOBAL), () -> asIndexPage(form));
        } catch (final RuntimeException e) {
            if (!V2EnvelopeWriter.isSearchEngineUnavailable(e)) {
                throw e;
            }
            // The local users cannot be read: that is not a failed login, and not worth a stack trace either. Say so on
            // the form.
            logger.warn("[login] the search engine is unavailable: username={}, reason={}", LogUtil.sanitize(username),
                    LogUtil.sanitize(e.getMessage()));
            forgiveUncheckedAttempt(limiter, clientIp, username);
            throwValidationError(messages -> messages.addErrorsSearchEngineUnavailable(GLOBAL), () -> asIndexPage(form));
        }
        return redirect(getClass());
    }

    /**
     * Gives back the address slot of an attempt that could not be finished because the users cannot be read, unless
     * the directory was asked about it. Same rule as the v2 login, see {@link LoginHandler#forgiveUncheckedAttempt}.
     *
     * @param limiter the limiter shared with the v2 login
     * @param clientIp the client address
     * @param username the submitted user name
     */
    protected void forgiveUncheckedAttempt(final LoginRateLimiter limiter, final String clientIp, final String username) {
        LoginHandler.forgiveUncheckedAttempt(limiter, fessConfig, clientIp, username);
    }

    /**
     * Takes the address slot of this attempt and checks the per-user allowance. The user slot is taken
     * only when the credentials are rejected (see {@link #recordFailure}).
     *
     * @param limiter the limiter shared with the v2 login
     * @param clientIp the client address
     * @param username the submitted user name
     * @return true if the attempt is refused
     */
    protected boolean isThrottled(final LoginRateLimiter limiter, final String clientIp, final String username) {
        final int ipLimit = fessConfig.getThemeApiLoginRateLimitPerIpPerMinuteAsInteger();
        final int userLimit = fessConfig.getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();
        final int lockoutSec = fessConfig.getThemeApiLoginLockoutSecondsAsInteger();
        if (!limiter.allow(LoginRateLimiter.Scope.IP, clientIp, ipLimit, 60)) {
            if (limiter.lockOut(LoginRateLimiter.Scope.IP, clientIp, lockoutSec)) {
                logger.warn("[login] ip rate limit exceeded; locking out for {}s: clientIp={}, limit={}/min", lockoutSec, clientIp,
                        ipLimit);
            }
            return true;
        }
        if (!limiter.peek(LoginRateLimiter.Scope.USER, userKey(clientIp, username), userLimit, 60)) {
            if (limiter.lockOut(LoginRateLimiter.Scope.USER, userKey(clientIp, username), lockoutSec)) {
                logger.warn("[login] user rate limit exceeded; locking out for {}s: username={}, clientIp={}, limit={}/min", lockoutSec,
                        LogUtil.sanitize(username), clientIp, userLimit);
            }
            return true;
        }
        return false;
    }

    /**
     * Counts a rejected credential against the user.
     *
     * @param limiter the limiter shared with the v2 login
     * @param clientIp the client address
     * @param username the submitted user name
     */
    protected void recordFailure(final LoginRateLimiter limiter, final String clientIp, final String username) {
        final String key = userKey(clientIp, username);
        if (!limiter.allow(LoginRateLimiter.Scope.USER, key, fessConfig.getThemeApiLoginRateLimitPerUserPerMinuteAsInteger(), 60)) {
            limiter.lockOut(LoginRateLimiter.Scope.USER, key, fessConfig.getThemeApiLoginLockoutSecondsAsInteger());
        }
    }

    /**
     * Gives back what a successful login took: the user's own failures and the one address slot the attempt
     * consumed. The address bucket is not cleared, because it also counts the guesses made at other users.
     *
     * @param limiter the limiter shared with the v2 login
     * @param clientIp the client address
     * @param username the submitted user name
     */
    protected void forgiveAttempt(final LoginRateLimiter limiter, final String clientIp, final String username) {
        limiter.clear(LoginRateLimiter.Scope.USER, userKey(clientIp, username));
        limiter.release(LoginRateLimiter.Scope.IP, clientIp);
    }

    /**
     * Must stay the key of {@code LoginHandler#userScopeKey}: both logins share one limiter. The name is the
     * one the directory is asked about ({@code FessProp#getLoginAttemptName}): the blanks around it do not
     * count, and neither does what {@code ldap.max.username.length} cuts off.
     */
    private static String userKey(final String clientIp, final String username) {
        return clientIp + USER_SCOPE_KEY_SEP + ComponentUtil.getFessConfig().getLoginAttemptName(username).toLowerCase(Locale.ROOT);
    }

    /**
     * Handles password change for the current user.
     *
     * <p>When the authentication chain changes the password only in LDAP ({@code ldap.admin.enabled} without
     * {@code ldap.admin.sync-password}), the stored hash and the {@code passwordChangedAt} of the session stay
     * as they were, so a session that must change its password keeps the mark and ends here. The
     * user signs in again with the new password, which LDAP checks, and that session is not marked.</p>
     *
     * <p>The password of the session is checked first, with the one typed at the login when this node holds it. A
     * session that must change its password may come from another node, which does not hold it: the mark says that
     * a local user signed in with a password of {@code password.invalid.admin.passwords}, so the change goes through
     * while the stored password is still one of them, and the write is made on the condition that it is that one. It
     * is refused once the password was changed meanwhile.</p>
     *
     * @param form the password form containing new password and confirmation
     * @return the HTML response after password change attempt
     */
    @Execute
    public HtmlResponse changePassword(final PasswordForm form) {
        final VaErrorHook toIndexPage = () -> {
            form.clearSecurityInfo();
            return getUserBean().map(u -> asNewPasswordPage()).orElseGet(() -> redirect(LoginAction.class));
        };
        final String verifiedPassword = validatePasswordForm(form, toIndexPage);
        if (!getUserBean().isPresent()) {
            logger.warn("User session not found during password change - potential session timeout or security issue");
            return redirect(LoginAction.class);
        }
        final String username = getUserBean().get().getUserId();
        final Long changedAt = getUserBean().get().getPasswordChangedAt();
        // A marked session is a local user's: the password it was verified with is the stored one, so the write may
        // depend on it. Another session's change in between then makes this one fail instead of overwriting it.
        final String currentPassword = getUserBean().get().isPasswordChangeRequired() ? verifiedPassword : null;
        try {
            // A directory (LDAP) session is refused when Fess cannot change the directory.
            userService.changeOwnPassword(getUserBean().get().getFessUser(), currentPassword, form.password);
            // An authentication chain may leave the stored password as it is (LDAP without
            // ldap.admin.sync-password); only a stored one moves the change time of the session. A session
            // that was behind another change is not moved either, and ends at its next look.
            if (!Objects.equals(changedAt, getUserBean().map(FessUserBean::getPasswordChangedAt).orElse(null))) {
                fessLoginAssist.acceptRequiredPasswordChange();
            } else if (getUserBean().map(FessUserBean::isPasswordChangeRequired).orElse(false)) {
                // The stored password is as it was (the directory holds the new one, or the session was behind another
                // change). A marked session that stayed would be asked again and would send a password the list still
                // accepts, so it ends here; the user signs in again with the new password.
                fessLoginAssist.logout();
            }
            activityHelper.passwordChanged(getUserBean(), username);
            saveInfo(messages -> messages.addSuccessChangedPassword(GLOBAL));
        } catch (final Exception e) {
            logger.warn("Failed to change password for user: username={}, error={}", LogUtil.sanitize(username), e.getMessage(), e);
            throwValidationError(messages -> messages.addErrorsFailedToChangePassword(GLOBAL), toIndexPage);
        }
        getSession().ifPresent(session -> session.removeAttribute(INVALID_OLD_PASSWORD));
        // The JSP profile page this used to land on is gone: go where a login lands instead.
        // The session may have ended at one of the looks above.
        return getUserBean().map(this::redirectByUser).orElseGet(() -> redirect(LoginAction.class));
    }

    /**
     * Checks the form, the token and the password the session is changing.
     *
     * @return the current password of the user, as verified here
     */
    private String validatePasswordForm(final PasswordForm form, final VaErrorHook validationErrorLambda) {
        validate(form, messages -> {}, validationErrorLambda);
        // the password is not changed while the user index is rebuilt; the token stays unused for a retry
        if (ComponentUtil.getComponent(MaintenanceHelper.class).isReadOnly()) {
            throwValidationError(messages -> messages.addErrorsReadOnlyDuringRebuild(GLOBAL), validationErrorLambda);
        }
        // After validate(), which LastaFlute requires of a form with validators, and before the old password is
        // checked or anything changed. Its error hook shows the page with a fresh token.
        verifyToken(validationErrorLambda::hook);

        if (!form.password.equals(form.confirmPassword)) {
            throwValidationError(messages -> {
                messages.addErrorsInvalidConfirmPassword(GLOBAL);
            }, validationErrorLambda);
        }

        final String validationError = ComponentUtil.getSystemHelper().validatePassword(form.password);
        if (StringUtil.isNotBlank(validationError)) {
            throwValidationError(messages -> {
                addPasswordValidationError(messages, validationError);
            }, validationErrorLambda);
        }

        final String[] verified = { null };
        getUserBean().ifPresent(user -> {
            verified[0] = findCurrentPassword(user);
            if (verified[0] == null) {
                throwValidationError(messages -> {
                    messages.addErrorsNoUserForChangingPassword(GLOBAL);
                }, validationErrorLambda);
            }
        }).orElse(() -> {
            throwValidationError(messages -> {
                messages.addErrorsLoginError(GLOBAL);
            }, validationErrorLambda);
        });
        return verified[0];
    }

    /**
     * Finds the password the user is changing: the one the session was opened with when this node holds it, and for
     * a session that must change its password, the first password of {@code password.invalid.admin.passwords} that
     * the stored password still is (the stored hash is compared, the directory is not asked). A directory user's
     * session has neither and is refused, as is one the list no longer fits.
     *
     * @param user the user of the session
     * @return the password that logs the user in, or null when there is none
     */
    private String findCurrentPassword(final FessUserBean user) {
        final String userId = user.getUserId();
        // GET /login/ drops the old password, and a credential cannot be built without one.
        final String held = getSession().map(session -> (String) session.getAttribute(INVALID_OLD_PASSWORD)).orElse(StringUtil.EMPTY);
        if (StringUtil.isNotEmpty(held)) {
            return fessLoginAssist.findLoginUser(new LocalUserCredential(userId, held)).isPresent() ? held : null;
        }
        if (!user.isPasswordChangeRequired()) {
            return null;
        }
        return ComponentUtil.getFessConfig()
                .getPasswordInvalidAdminPasswordList()
                .stream()
                .filter(listed -> fessLoginAssist.isStoredPassword(userId, listed))
                .findFirst()
                .orElse(null);
    }

    /**
     * Adds a password validation error message to the messages object based on the error key.
     *
     * @param messages the FessMessages object to add the error to
     * @param errorKey the error key identifying the type of password validation error
     */
    protected void addPasswordValidationError(final FessMessages messages, final String errorKey) {
        switch (errorKey) {
        case "errors.password_length" -> messages.addErrorsPasswordLength(GLOBAL,
                String.valueOf(ComponentUtil.getFessConfig().getPasswordMinLengthAsInteger()));
        case "errors.password_too_long" -> messages.addErrorsPasswordTooLong(GLOBAL,
                String.valueOf(ComponentUtil.getPasswordHashHelper().getMaxPasswordBytes()));
        case "errors.password_no_uppercase" -> messages.addErrorsPasswordNoUppercase(GLOBAL);
        case "errors.password_no_lowercase" -> messages.addErrorsPasswordNoLowercase(GLOBAL);
        case "errors.password_no_digit" -> messages.addErrorsPasswordNoDigit(GLOBAL);
        case "errors.password_no_special_char" -> messages.addErrorsPasswordNoSpecialChar(GLOBAL);
        case "errors.password_is_blacklisted" -> messages.addErrorsPasswordIsBlacklisted(GLOBAL);
        default -> messages.addErrorsBlankPassword(GLOBAL);
        }
    }

    private OptionalThing<HttpSession> getSession() {
        final HttpSession session = request.getSession(false);
        if (session != null) {
            return OptionalEntity.of(session);
        }
        return OptionalEntity.empty();
    }
}