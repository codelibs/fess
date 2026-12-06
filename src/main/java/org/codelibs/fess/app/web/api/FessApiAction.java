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
package org.codelibs.fess.app.web.api;

import java.util.Locale;
import java.util.stream.Collectors;

import org.codelibs.fess.app.service.AccessTokenService;
import org.codelibs.fess.app.web.api.ApiResult.ApiErrorResponse;
import org.codelibs.fess.app.web.api.ApiResult.Status;
import org.codelibs.fess.app.web.base.FessBaseAction;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.util.LocaleUtil;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.core.message.MessageManager;
import org.lastaflute.web.login.LoginManager;
import org.lastaflute.web.response.ActionResponse;
import org.lastaflute.web.ruts.process.ActionRuntime;
import org.lastaflute.web.validation.VaMessenger;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Abstract base class for Fess API actions that provides common functionality
 * for API endpoints including authentication, message handling, and access control.
 *
 * This class extends FessBaseAction and provides specialized behavior for API requests,
 * including token-based authentication and JSON response handling.
 */
public abstract class FessApiAction extends FessBaseAction {

    /**
     * Default constructor.
     */
    public FessApiAction() {
    }

    /**
     * Message manager for handling internationalized messages and validation errors.
     * Used to convert validation messages to localized text for API responses.
     */
    @Resource
    protected MessageManager messageManager;

    /**
     * Service for managing API access tokens including validation and authentication.
     * Used to verify token-based authentication for API requests.
     */
    @Resource
    protected AccessTokenService accessTokenService;

    /**
     * HTTP servlet request object providing access to request parameters, headers,
     * and other request-specific information needed for API processing.
     */
    @Resource
    protected HttpServletRequest request;

    /**
     * Returns an empty OptionalThing for login manager since API actions
     * use token-based authentication instead of traditional session-based login.
     *
     * @return empty OptionalThing indicating no login manager is used
     */
    @Override
    protected OptionalThing<LoginManager> myLoginManager() {
        return OptionalThing.empty();
    }

    /**
     * Pre-processes API requests by checking access authorization before executing the action.
     * If access is not allowed, returns an unauthorized error response with HTTP 401 so that
     * a rejected call is distinguishable from a successful one by status alone.
     *
     * @param runtime the action runtime context containing request information
     * @return ActionResponse with unauthorized error if access denied, otherwise delegates to parent
     */
    @Override
    public ActionResponse godHandPrologue(final ActionRuntime runtime) {
        if (!isAccessAllowed()) {
            onAccessDenied(runtime);
            return asJson(new ApiErrorResponse().message(getMessage(messages -> messages.addErrorsUnauthorizedRequest(GLOBAL)))
                    .status(Status.UNAUTHORIZED)
                    .result()).httpStatus(HttpServletResponse.SC_UNAUTHORIZED);
        }
        return super.godHandPrologue(runtime);
    }

    /**
     * An API action is authorized by its access token, not by the login session, so a session that must
     * change its password first does not hold it back.
     *
     * @return true
     */
    @Override
    protected boolean isAvailableBeforePasswordChange() {
        return true;
    }

    /**
     * Called when {@link #isAccessAllowed()} rejects a request, before the HTTP 401 is answered.
     * Does nothing by default; an API that keeps an audit trail of rejected calls overrides it.
     *
     * @param runtime the action runtime context of the rejected request
     */
    protected void onAccessDenied(final ActionRuntime runtime) {
        // nothing to do by default
    }

    /**
     * Converts validation messages to a localized string representation for API responses.
     * Uses the request locale if available, otherwise defaults to English. A Chinese locale that names its
     * script or only Hong Kong or Macao is read as simplified or traditional Chinese
     * ({@link LocaleUtil#toChineseRegionLocale(Locale)}).
     *
     * @param validationMessagesLambda lambda function that adds validation messages
     * @return concatenated string of localized validation messages separated by spaces
     */
    protected String getMessage(final VaMessenger<FessMessages> validationMessagesLambda) {
        final FessMessages messages = new FessMessages();
        validationMessagesLambda.message(messages);
        final Locale locale = request.getLocale();
        return messageManager.toMessageList(locale == null ? Locale.ENGLISH : LocaleUtil.toChineseRegionLocale(locale), messages)
                .stream()
                .collect(Collectors.joining(" "));
    }

    /**
     * Keeps the messages on the request instead of the HTTP session. An API call is authenticated by its access
     * token and answers with JSON, so nothing shows a message saved for the next page, and saving it to the
     * session made a new session, and a {@code Set-Cookie}, for every successful write call.
     *
     * @param validationMessagesLambda a lambda function to configure the messages
     */
    @Override
    protected void saveInfo(final VaMessenger<FessMessages> validationMessagesLambda) {
        final FessMessages messages = createMessages();
        validationMessagesLambda.message(messages);
        requestManager.info().saveMessages(messages);
    }

    /**
     * Keeps the error messages on the request instead of the HTTP session, for the reason given in
     * {@link #saveInfo(VaMessenger)}.
     *
     * @param validationMessagesLambda a lambda function to configure the error messages
     */
    @Override
    protected void saveError(final VaMessenger<FessMessages> validationMessagesLambda) {
        final FessMessages messages = createMessages();
        validationMessagesLambda.message(messages);
        requestManager.errors().saveMessages(messages);
    }

    /**
     * Determines whether the current request is authorized to access the API endpoint.
     * This default implementation returns false, requiring subclasses to override
     * and implement proper access control logic.
     *
     * @return true if access is allowed, false otherwise
     */
    protected boolean isAccessAllowed() {
        return false;
    }
}
