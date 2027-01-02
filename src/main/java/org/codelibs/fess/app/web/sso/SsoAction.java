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
package org.codelibs.fess.app.web.sso;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.fess.Constants;
import org.codelibs.fess.app.web.base.FessLoginAction;
import org.codelibs.fess.app.web.base.login.ActionResponseCredential;
import org.codelibs.fess.app.web.login.LoginAction;
import org.codelibs.fess.entity.RequestParameter;
import org.codelibs.fess.exception.LdapOperationException;
import org.codelibs.fess.exception.SsoLoginException;
import org.codelibs.fess.exception.SsoMessageException;
import org.codelibs.fess.exception.SsoStateException;
import org.codelibs.fess.sso.SsoManager;
import org.codelibs.fess.sso.SsoResponseType;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.web.Execute;
import org.lastaflute.web.login.credential.LoginCredential;
import org.lastaflute.web.login.exception.LoginFailureException;
import org.lastaflute.web.response.ActionResponse;
import org.lastaflute.web.response.HtmlResponse;

import jakarta.servlet.http.HttpServletResponse;

/**
 * SSO (Single Sign-On) action controller.
 *
 * This action handles SSO authentication flows including login, logout, and metadata
 * operations. It coordinates with the SsoManager to perform authentication using
 * configured SSO providers and handles various authentication scenarios including
 * successful login, authentication failures, and redirects.
 */
public class SsoAction extends FessLoginAction {
    // ===================================================================================
    //                                                                            Constant
    //
    private static final Logger logger = LogManager.getLogger(SsoAction.class);

    /**
     * Where a restored search lands. The theme serves it; the trailing slash is the URL the
     * JSP search action had, and the theme's router treats it as {@code /search}.
     */
    private static final String SEARCH_PATH = "/search/";

    /**
     * Constructs a new SSO action.
     */
    public SsoAction() {
        // do nothing
    }

    // ===================================================================================
    //                                                                       Login Execute
    //                                                                      ==============

    /**
     * Main SSO authentication endpoint.
     *
     * This method handles the primary SSO authentication flow. It checks if a user
     * is already logged in, attempts SSO authentication, and handles various
     * authentication scenarios including success, failure, and challenge responses.
     *
     * @return ActionResponse directing to the appropriate page based on authentication result
     */
    @Execute
    public ActionResponse index() {
        if (fessLoginAssist.getSavedUserBean().isPresent()) {
            // Also the second leg of a login completed on a POST (see below), so land where that
            // login would have landed.
            return redirectToSearchPage().orElseGet(() -> {
                if (logger.isDebugEnabled()) {
                    logger.debug("User is already logged in, redirecting by user.");
                }
                return getHtmlResponse();
            });
        }
        if (searchHelper.hasRequiredSearchParameters()) {
            // The theme answers the search pages to everyone and sends the user here itself,
            // carrying the query it was showing (auth.js promptLogin). Keep it as
            // FessSearchAction#redirectToLogin did for the JSP pages, so that redirectToSearchPage
            // lands on it once the login succeeds, and run the login itself on the bare /sso/:
            // a browser repeats the URL with its Kerberos ticket in the Authorization header, and a
            // long query plus a large ticket exceeds the container's header limit, which answers
            // 400 and loses the login rather than the query.
            searchHelper.storeSearchParameters();
            return redirect(SsoAction.class);
        }
        final SsoManager ssoManager = ComponentUtil.getSsoManager();
        final LoginCredential loginCredential;
        try {
            loginCredential = ssoManager.getLoginCredential();
        } catch (final SsoLoginException e) {
            if (ssoManager.available()) {
                if (e instanceof SsoStateException) {
                    // The endpoint is anonymous, so a callback that matches no login this server
                    // started is a rejected request rather than a fault. A stack trace per attempt
                    // would let an unauthenticated client fill the log.
                    logger.warn("Failed to process SSO login: {}", e.getMessage());
                } else {
                    logger.warn("Failed to process SSO login.", e);
                }
                // No credential was resolved, so the record has no user. Nothing of the exception goes
                // into it: its message can carry text the caller sent, and the endpoint is anonymous.
                activityHelper.loginFailure(OptionalThing.empty());
                return redirectToLoginWithError();
            } else if (logger.isDebugEnabled()) {
                logger.debug("Failed to process SSO login.", e);
            }
            return redirect(LoginAction.class);
        }
        if (loginCredential == null) {
            if (ssoManager.available()) {
                if (logger.isDebugEnabled()) {
                    logger.debug("SSO is available but no user found.");
                }
                // The authenticators answer a response they refuse (a SAML response whose signature
                // does not verify, an ID token they reject) with null, and a first visit with an
                // ActionResponseCredential, so a null here is a failed login. Same record as for an
                // SsoLoginException above: no user, and nothing the anonymous caller sent.
                activityHelper.loginFailure(OptionalThing.empty());
                return redirectToLoginWithError();
            }
            if (logger.isDebugEnabled()) {
                logger.debug("Redirecting to login page.");
            }
            return redirect(LoginAction.class);
        }
        if (loginCredential instanceof ActionResponseCredential) {
            if (logger.isDebugEnabled()) {
                logger.debug("Login credential is an ActionResponseCredential, executing it.");
            }
            return ((ActionResponseCredential) loginCredential).execute();
        }
        try {
            return fessLoginAssist.loginRedirect(loginCredential, op -> {}, () -> {
                if (logger.isDebugEnabled()) {
                    logger.debug("Logging in user: {}", LogUtil.sanitize(String.valueOf(loginCredential)));
                }
                activityHelper.login(getUserBean());
                userInfoHelper.deleteUserCodeFromCookie(request);
                return redirectAfterLogin();
            });
        } catch (final LoginFailureException lfe) {
            activityHelper.loginFailure(OptionalThing.of(loginCredential));
            if (ssoManager.available()) {
                if (logger.isDebugEnabled()) {
                    logger.debug("SSO is available but login failed.", lfe);
                }
                return redirectToLoginWithError();
            }
            if (logger.isDebugEnabled()) {
                logger.debug("Redirecting to login page after failure.", lfe);
            }
            return redirect(LoginAction.class);
        } catch (final LdapOperationException e) {
            // The directory could not tell who the user is or what they may see: the credential was not refused, and
            // the session the login may already have bound the user to must not be left half-made.
            logger.warn("Failed to resolve the permissions of the SSO user.", e);
            fessLoginAssist.logout();
            return redirectToLoginWithError();
        }
    }

    /**
     * Shows the login page with the SSO login error. A login that failed on a POST ends here, see
     * {@link #redirectToLoginWithError()}. The request carries nothing, so it can show no other message.
     *
     * @return the redirect to the login page
     */
    @Execute
    public HtmlResponse failure() {
        // a signed-in user is not asked to log in, and the message would only turn up on a later page
        if (isSsoMessageShown()) {
            saveError(messages -> messages.addErrorsSsoLoginError(GLOBAL));
        }
        return redirect(LoginAction.class);
    }

    /**
     * SSO metadata endpoint.
     *
     * This method handles requests for SSO metadata, typically used by SAML or
     * other SSO protocols that require metadata exchange. The actual metadata
     * content is generated by the configured SSO authenticator.
     *
     * @return ActionResponse containing the SSO metadata, or an error status
     */
    @Execute
    public ActionResponse metadata() {
        final SsoManager ssoManager = ComponentUtil.getSsoManager();
        try {
            final ActionResponse actionResponse = ssoManager.getResponse(SsoResponseType.METADATA);
            if (actionResponse == null) {
                throw responseManager.new400("Unsupported request type.");
            }
            return actionResponse;
        } catch (final SsoMessageException e) {
            if (e.getCause() == null) {
                if (logger.isDebugEnabled()) {
                    logger.debug("Metadata response.", e);
                }
                saveInfo(e.getMessageCode());
                return redirect(LoginAction.class);
            }
            if (e.getCause() instanceof SsoStateException) {
                // the endpoint is anonymous, so a server whose settings are not valid is reported once per request
                // and not with a stack trace per request
                logger.warn("Failed to process metadata: {}", e.getCause().getMessage());
            } else {
                logger.warn("Failed to process metadata.", e);
            }
            // this endpoint is fetched by the IdP or by automation, not by a browser. Redirecting
            // to the login page would report a misconfigured SP as 200 text/html, so the failure
            // is signalled with a status instead.
            return HtmlResponse.asEmptyBody().httpStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * Chooses where a login that has just succeeded lands: the stored search when this request
     * carries it, otherwise the landing page for the user.
     *
     * @return the response to answer the login with
     */
    protected HtmlResponse redirectAfterLogin() {
        return redirectToSearchPage().orElseGet(() -> {
            if (isPostRequest()) {
                // A login that ends on a POST, such as the SAML HTTP-POST binding, arrives
                // cross-site, and the browser withholds the SameSite=Lax cookie holding the
                // stored search. Finish on a GET of this endpoint, a top-level navigation that
                // does carry it, and restore the search there.
                if (logger.isDebugEnabled()) {
                    logger.debug("Login completed on a POST, restoring the search on a GET.");
                }
                return redirect(SsoAction.class);
            }
            if (logger.isDebugEnabled()) {
                logger.debug("No search parameters found, redirecting by user.");
            }
            return getHtmlResponse();
        });
    }

    /**
     * Sends a failed login to the login page with the SSO login error.
     *
     * @return the response to answer the failed login with
     */
    protected HtmlResponse redirectToLoginWithError() {
        if (isPostRequest()) {
            // A login posted from another site, such as the SAML HTTP-POST binding, gets no session cookie
            // (SessionCookieProcessor), so a message saved now would be lost with its session. Save it on a GET.
            return redirectWith(SsoAction.class, moreUrl("failure"));
        }
        saveError(messages -> messages.addErrorsSsoLoginError(GLOBAL));
        return redirect(LoginAction.class);
    }

    /**
     * Whether {@link #failure()}, {@link #loggedout()} and {@link #logoutfailure()} have a message to show. They are
     * open to anyone, and without SSO no login or logout ends on them.
     *
     * @return true when SSO is configured and no user is signed in
     */
    protected boolean isSsoMessageShown() {
        return !fessLoginAssist.getSavedUserBean().isPresent() && ComponentUtil.getSsoManager().available();
    }

    /**
     * Whether the current request is a POST.
     *
     * @return true for a POST
     */
    protected boolean isPostRequest() {
        return "POST".equalsIgnoreCase(request.getMethod());
    }

    /**
     * Resolves how long a query string {@link #redirectToSearchPage()} may build.
     *
     * <p>The bound exists because the container has one: a longer {@code Location} cannot be
     * written and the login fails with an empty 500. It is configurable because the container's
     * bound is configurable too -- {@code tomcat.maxHttpHeaderSize} in
     * {@code tomcat_config.properties}, which the SPNEGO documentation asks deployments with large
     * Kerberos tickets to raise. Raise the two together.</p>
     *
     * <p>The generated accessor answers null for a <em>blank</em> value, and this is read on the
     * login path, so a blank one falls back to the shipped default rather than throwing.</p>
     *
     * @return the maximum encoded query-string length to build
     */
    protected int getMaxRestoredQueryLength() {
        final Integer value = fessConfig.getCookieSearchParameterMaxRestoredLengthAsInteger();
        return value != null ? value : 4096;
    }

    /**
     * Attempts to redirect to the search page with preserved search parameters.
     *
     * This method checks if there are saved search parameters from a previous
     * session and redirects the user to the search page with those parameters
     * restored. This provides a seamless user experience after authentication.
     *
     * @return Optional HtmlResponse containing the redirect to search page with parameters,
     *         or empty if no search parameters were found
     */
    protected OptionalThing<HtmlResponse> redirectToSearchPage() {
        final RequestParameter[] searchParameters = searchHelper.getSearchParameters();
        if (searchParameters.length > 0) {
            final List<String> paramList = new ArrayList<>();
            final int maxLength = getMaxRestoredQueryLength();
            int length = 0;
            for (final RequestParameter param : searchParameters) {
                for (final String value : param.getValues()) {
                    // The name is encoded for the same reason the value is: both reach this point
                    // from a client-supplied cookie, and an unencoded '&' or '=' in a name splits
                    // into query parameters of its own once the redirect URL is assembled.
                    final String encodedName = URLEncoder.encode(param.getName(), Constants.CHARSET_UTF_8);
                    final String encoded = URLEncoder.encode(value, Constants.CHARSET_UTF_8);
                    // Restoring the query is a convenience; the login is not. cookie.search.
                    // parameter.max.length bounds the COMPRESSED cookie and is therefore no bound
                    // at all on the URL built from it -- percent-encoding a CJK query multiplies
                    // its length by nine, so a query well inside query.max.length can produce a
                    // Location header the container refuses to write, and the login that would
                    // otherwise have succeeded answers 500 instead. Dropping the restore leaves
                    // the user logged in on the search top page. The bound is configurable because
                    // the container bound it protects against is: see tomcat.maxHttpHeaderSize.
                    length += encodedName.length() + encoded.length() + 2;
                    if (length > maxLength) {
                        logger.warn("Stored search parameters exceed {} characters once encoded; " + "logging in without restoring them.",
                                maxLength);
                        return OptionalThing.empty();
                    }
                    paramList.add(encodedName + "=" + encoded);
                }
            }
            if (logger.isDebugEnabled()) {
                logger.debug("Redirecting to the search page with parameters: {}", paramList);
            }
            return OptionalThing.of(newHtmlResponseAsRedirect(SEARCH_PATH + "?" + String.join("&", paramList)));
        }
        return OptionalThing.empty();
    }

    /**
     * SSO logout endpoint.
     *
     * This method handles SSO logout requests, coordinating with the SSO provider
     * to properly terminate the user's SSO session. It may involve redirecting
     * to the SSO provider's logout endpoint or performing local logout operations.
     *
     * @return ActionResponse directing to the logout page or SSO provider logout endpoint
     */
    @Execute
    public ActionResponse logout() {
        final SsoManager ssoManager = ComponentUtil.getSsoManager();
        try {
            final ActionResponse actionResponse = ssoManager.getResponse(SsoResponseType.LOGOUT);
            if (actionResponse == null) {
                throw responseManager.new400("Unsupported request type.");
            }
            return actionResponse;
        } catch (final SsoMessageException e) {
            if (e.getCause() == null) {
                if (logger.isDebugEnabled()) {
                    logger.debug("Logout response.", e);
                }
                if (isPostRequest()) {
                    // A LogoutResponse posted from another site gets no session cookie
                    // (SessionCookieProcessor), so a message saved now would be lost with its session.
                    // Save it on a GET.
                    return redirectWith(SsoAction.class, moreUrl("loggedout"));
                }
                saveInfo(e.getMessageCode());
            } else {
                if (e.getCause() instanceof SsoStateException) {
                    // The endpoint is anonymous, so a request that is not a logout callback the IdP
                    // sent is a rejected request rather than a fault. A stack trace per attempt would
                    // let an unauthenticated client fill the log.
                    logger.warn("Failed to process SSO logout: {}", e.getCause().getMessage());
                } else {
                    logger.warn("Failed to log out.", e);
                }
                if (isPostRequest()) {
                    // As for a success, an error saved now would be lost with its session. The reason stays in the
                    // log: it must not travel in a URL.
                    return redirectWith(SsoAction.class, moreUrl("logoutfailure"));
                }
                saveError(e.getMessageCode());
            }
            return redirect(LoginAction.class);
        }
    }

    /**
     * Shows the login page with the SSO logout message. A logout that succeeded on a POST ends here, see
     * {@link #logout()}. The request carries nothing, so it can show no other message.
     *
     * @return the redirect to the login page
     */
    @Execute
    public HtmlResponse loggedout() {
        // a signed-in user has not been logged out, and the message would only turn up on a later page
        if (isSsoMessageShown()) {
            saveInfo(messages -> messages.addSuccessSsoLogout(GLOBAL));
        }
        return redirect(LoginAction.class);
    }

    /**
     * Shows the login page with the SSO logout error. A logout that failed on a POST ends here, see
     * {@link #logout()}. The request carries nothing, so it can show no other message.
     *
     * @return the redirect to the login page
     */
    @Execute
    public HtmlResponse logoutfailure() {
        // a signed-in user is not shown the login page, and the message would only turn up on a later page
        if (isSsoMessageShown()) {
            saveError(messages -> messages.addErrorsSsoLogoutError(GLOBAL));
        }
        return redirect(LoginAction.class);
    }
}