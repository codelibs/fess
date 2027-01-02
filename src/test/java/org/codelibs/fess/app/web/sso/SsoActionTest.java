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

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.codelibs.fess.app.web.base.login.ActionResponseCredential;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.app.web.login.LoginAction;
import org.codelibs.fess.entity.RequestParameter;
import org.codelibs.fess.helper.ActivityHelper;
import org.codelibs.fess.helper.SearchHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;

import org.apache.logging.log4j.Level;
import org.codelibs.fess.exception.SsoLoginException;
import org.codelibs.fess.exception.SsoMessageException;
import org.codelibs.fess.exception.SsoProcessException;
import org.codelibs.fess.exception.SsoStateException;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.sso.SsoManager;
import org.codelibs.fess.sso.SsoResponseType;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalThing;
import org.junit.jupiter.api.Test;
import org.lastaflute.core.message.UserMessages;
import org.lastaflute.web.UrlChain;
import org.lastaflute.web.login.credential.LoginCredential;
import org.lastaflute.web.login.exception.LoginFailureException;
import org.lastaflute.web.login.option.LoginOpCall;
import org.lastaflute.web.login.redirect.LoginRedirectSuccessCall;
import org.lastaflute.web.response.ActionResponse;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.validation.VaMessenger;

import jakarta.servlet.http.HttpServletResponse;

public class SsoActionTest extends UnitFessTestCase {

    /** Marker returned instead of the real redirect, which needs the action path resolver. */
    private static final HtmlResponse REDIRECT_TO_LOGIN = HtmlResponse.fromRedirectPathAsIs("/login/");

    /**
     * Registers an SsoManager whose responses always fail with the given exception, and returns
     * an action wired to it.
     */
    private TestableSsoAction createAction(final SsoMessageException failure) {
        ComponentUtil.register(new SsoManager() {
            @Override
            public ActionResponse getResponse(final SsoResponseType responseType) {
                throw failure;
            }
        }, "ssoManager");
        return new TestableSsoAction();
    }

    private static SsoMessageException messageException(final String msg, final Throwable cause) {
        return new SsoMessageException(messages -> messages.addErrorsFailedToProcessSsoRequest(UserMessages.GLOBAL_PROPERTY_KEY, msg),
                "Failed.", cause);
    }

    // ===================================================================================
    //                                                                            metadata
    //                                                                            ========

    @Test
    public void test_metadata_failureIsNotReportedAsAnHtmlLoginPage() throws Exception {
        // the IdP and automation fetch this endpoint; a redirect to the human login page would
        // report a misconfigured SP as 302 -> 200 text/html
        final TestableSsoAction action = createAction(messageException("sp_acs_not_found", new SsoProcessException("sp_acs_not_found")));

        final ActionResponse response = action.metadata();

        assertTrue("no HTTP status was set: " + response, response.getHttpStatus().isPresent());
        assertEquals(Integer.valueOf(HttpServletResponse.SC_INTERNAL_SERVER_ERROR), response.getHttpStatus().get());
        assertTrue(String.valueOf(response), response instanceof HtmlResponse);
        assertTrue(((HtmlResponse) response).isReturnAsEmptyBody());
        assertTrue(action.savedErrors + "/" + action.savedInfos, action.savedErrors.isEmpty() && action.savedInfos.isEmpty());
    }

    @Test
    public void test_metadata_settingsFailureIsAlsoReportedWithAStatus() throws Exception {
        // a server whose SAML settings are not valid fails every request to this anonymous endpoint
        final TestableSsoAction action = createAction(messageException("invalid settings", new SsoStateException("invalid settings")));

        final ActionResponse response = action.metadata();

        assertEquals(Integer.valueOf(HttpServletResponse.SC_INTERNAL_SERVER_ERROR), response.getHttpStatus().get());
    }

    @Test
    public void test_metadata_informationalMessageStillRedirects() throws Exception {
        // an SsoMessageException without a cause carries information for a human, not a failure
        final TestableSsoAction action = createAction(messageException("info", null));

        final ActionResponse response = action.metadata();

        assertSame(REDIRECT_TO_LOGIN, response);
        assertEquals(1, action.savedInfos.size());
        assertTrue(action.savedErrors.toString(), action.savedErrors.isEmpty());
    }

    // ===================================================================================
    //                                                                              logout
    //                                                                              ======

    @Test
    public void test_logout_rejectedRequestIsLoggedWithoutAStackTrace() throws Exception {
        // /sso/logout is anonymous, so a request that is not a logout callback must not cost a
        // stack trace: an unauthenticated client could otherwise fill the log at will
        final TestableSsoAction action =
                createAction(messageException("not a logout callback", new SsoStateException("not a logout callback")));
        final LogCapturingAppender appender = LogCapturingAppender.attach(SsoAction.class);
        try {
            final ActionResponse response = action.logout();

            assertSame(REDIRECT_TO_LOGIN, response);
            assertEquals(1, appender.eventsAt(Level.WARN).size());
            assertNull(appender.eventsAt(Level.WARN).get(0).getThrown(), "the rejected request must not be logged with a stack trace");
            assertTrue(appender.warnings().get(0), appender.warnings().get(0).contains("not a logout callback"));
            assertEquals(1, action.savedErrors.size());
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_logout_genuineFailureKeepsItsStackTrace() throws Exception {
        final TestableSsoAction action = createAction(messageException("boom", new SsoProcessException("boom")));
        final LogCapturingAppender appender = LogCapturingAppender.attach(SsoAction.class);
        try {
            final ActionResponse response = action.logout();

            assertSame(REDIRECT_TO_LOGIN, response);
            assertEquals(1, appender.eventsAt(Level.WARN).size());
            assertNotNull(appender.eventsAt(Level.WARN).get(0).getThrown(), "a genuine failure must keep its stack trace");
            assertEquals(1, action.savedErrors.size());
        } finally {
            appender.detach();
        }
    }

    /** What the SAML authenticator throws for a LogoutResponse of the IdP. */
    private static SsoMessageException logoutSuccess() {
        return new SsoMessageException(messages -> messages.addSuccessSsoLogout(UserMessages.GLOBAL_PROPERTY_KEY), "Logged out");
    }

    @Test
    public void test_logout_successOnAPostSavesTheMessageOnAGet() {
        // A LogoutResponse posted from another site gets no session cookie, so a message saved on it is lost
        // with its session.
        final TestableSsoAction action = createAction(logoutSuccess());
        action.post = true;

        final ActionResponse response = action.logout();

        assertSame(REDIRECT_TO_LOGIN, response);
        assertEquals(List.of(), action.savedInfos);
        assertEquals(List.of(), action.redirectTargets);
        assertEquals(List.of("SsoAction/loggedout"), action.redirectPaths);
    }

    @Test
    public void test_logout_successOnAGetSavesTheMessageAtOnce() {
        final TestableSsoAction action = createAction(logoutSuccess());

        action.logout();

        assertEquals(List.of("success.sso_logout"), action.savedInfoKeys);
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
        assertEquals(List.of(), action.redirectPaths);
    }

    @Test
    public void test_logout_failureOnAPostSavesTheErrorOnAGet() {
        // A LogoutResponse posted from another site gets no session cookie, so an error saved on it is lost with
        // its session. Nothing of the exception may go along in the URL. The log is the same as for a GET.
        for (final Exception cause : List.of(new SsoProcessException("boom"), new SsoStateException("boom"))) {
            final TestableSsoAction action = createAction(messageException("boom", cause));
            action.post = true;
            final LogCapturingAppender appender = LogCapturingAppender.attach(SsoAction.class);
            try {
                final ActionResponse response = action.logout();

                assertSame(REDIRECT_TO_LOGIN, response);
                assertEquals(List.of(), action.savedErrors);
                assertEquals(List.of(), action.redirectTargets);
                assertEquals(List.of("SsoAction/logoutfailure"), action.redirectPaths);
                assertEquals(1, appender.eventsAt(Level.WARN).size());
                assertEquals(cause instanceof SsoStateException, appender.eventsAt(Level.WARN).get(0).getThrown() == null);
            } finally {
                appender.detach();
            }
        }
    }

    @Test
    public void test_logout_failureOnAGetKeepsItsReason() {
        final TestableSsoAction action = createAction(messageException("boom", new SsoProcessException("boom")));

        action.logout();

        assertEquals(List.of("errors.failed_to_process_sso_request[boom]"), action.savedErrorMessages);
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
        assertEquals(List.of(), action.redirectPaths);
    }

    @Test
    public void test_logoutfailure_savesAFixedErrorAndShowsTheLoginPage() {
        registerSsoManagerReturning(null, true);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);

        action.logoutfailure();

        assertEquals(List.of("errors.sso_logout_error[]"), action.savedErrorMessages);
        assertEquals(List.of(), action.savedInfos);
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
    }

    @Test
    public void test_logoutfailure_savesNothingWithoutSso() {
        registerSsoManagerReturning(null, false);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);

        action.logoutfailure();

        assertEquals(List.of(), action.savedErrors);
        assertEquals(List.of(), action.savedInfos);
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
    }

    @Test
    public void test_logoutfailure_savesNothingForASignedInUser() {
        final TestableSsoAction action = new TestableSsoAction();
        action.loggedIn();

        action.logoutfailure();

        assertEquals(List.of(), action.savedErrors);
        assertEquals(List.of(), action.savedInfos);
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
    }

    @Test
    public void test_logoutErrorMessage_isTranslatedInEveryBundle() throws Exception {
        final String key = "errors.sso_logout_error";
        final String english = loadMessages("").getProperty(key);
        assertNotNull(english);
        assertEquals(english, loadMessages("_en").getProperty(key));
        for (final String locale : List.of("_de", "_es", "_fr", "_hi", "_id", "_it", "_ja", "_ko", "_nl", "_pl", "_pt_BR", "_ru", "_tr",
                "_zh_CN", "_zh_TW")) {
            final String message = loadMessages(locale).getProperty(key);
            assertNotNull(message, locale);
            assertFalse(locale, english.equals(message));
        }
    }

    private Properties loadMessages(final String locale) throws Exception {
        final Properties properties = new Properties();
        try (Reader reader = new InputStreamReader(getClass().getClassLoader().getResourceAsStream("fess_message" + locale + ".properties"),
                StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }

    @Test
    public void test_loggedout_savesTheLogoutMessageAndShowsTheLoginPage() {
        registerSsoManagerReturning(null, true);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);

        action.loggedout();

        assertEquals(List.of("success.sso_logout"), action.savedInfoKeys);
        assertEquals(List.of(), action.savedErrors);
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
    }

    @Test
    public void test_loggedout_savesNothingWithoutSso() {
        registerSsoManagerReturning(null, false);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);

        action.loggedout();

        assertEquals(List.of(), action.savedErrors);
        assertEquals(List.of(), action.savedInfos);
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
    }

    @Test
    public void test_loggedout_savesNothingForASignedInUser() {
        final TestableSsoAction action = new TestableSsoAction();
        action.loggedIn();

        action.loggedout();

        assertEquals(List.of(), action.savedInfos);
        assertEquals(List.of(), action.savedErrors);
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
    }

    // ===================================================================================
    //                                                       Restoring the stored search query
    //                                                       =================================

    /**
     * Builds an action whose stored search parameters are exactly the given ones.
     */
    private TestableSsoAction actionWithStoredParameters(final RequestParameter... parameters) {
        return actionWithStoredParameters(4096, parameters);
    }

    // ===================================================================================
    //                                                                               index
    //                                                                               =====

    @Test
    public void test_index_keepsTheSearchAndRestartsOnTheBareEndpoint() {
        final List<String> calls = new CopyOnWriteArrayList<>();
        registerSsoManagerRecording(calls);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(calls, true);

        action.index();

        assertEquals("the handshake must not start on a URL carrying the query", List.of("store"), calls);
        assertEquals(List.of(SsoAction.class), action.redirectTargets);
    }

    @Test
    public void test_index_withoutASearchStartsTheHandshake() {
        final List<String> calls = new CopyOnWriteArrayList<>();
        registerSsoManagerRecording(calls);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(calls, false);

        action.index();

        assertEquals(List.of("credential"), calls);
    }

    @Test
    public void test_index_loggedInWithNothingStoredLandsWhereALoginWould() {
        final TestableSsoAction action = actionWithStoredParameters();
        action.loggedIn();

        action.index();

        assertEquals(1, action.landingPages, "the second leg of a POST login must land as the login would");
        assertEquals(List.of(), action.redirectTargets);
    }

    @Test
    public void test_index_loggedInRestoresTheStoredSearch() {
        final TestableSsoAction action = actionWithStoredParameters(new RequestParameter("q", new String[] { "saml" }));
        action.loggedIn();

        final ActionResponse response = action.index();

        assertEquals("/search/?q=saml", ((HtmlResponse) response).getRoutingPath());
        assertEquals(0, action.landingPages);
    }

    @Test
    public void test_redirectAfterLogin_postWithNothingStoredFinishesOnAGet() {
        // The SAML HTTP-POST binding: the IdP posts cross-site, so the SameSite=Lax cookie holding
        // the search is not on this request even when it exists.
        final TestableSsoAction action = actionWithStoredParameters();
        action.post = true;

        action.redirectAfterLogin();

        assertEquals(List.of(SsoAction.class), action.redirectTargets);
        assertEquals(0, action.landingPages);
    }

    @Test
    public void test_redirectAfterLogin_getWithNothingStoredLandsByUser() {
        // A login completed on a GET (SPNEGO, an OpenID Connect callback) already carried the
        // cookie, so there is nothing more to wait for.
        final TestableSsoAction action = actionWithStoredParameters();

        action.redirectAfterLogin();

        assertEquals(List.of(), action.redirectTargets);
        assertEquals(1, action.landingPages);
    }

    @Test
    public void test_redirectAfterLogin_postThatCarriesTheSearchRestoresItAtOnce() {
        final TestableSsoAction action = actionWithStoredParameters(new RequestParameter("q", new String[] { "saml" }));
        action.post = true;

        final HtmlResponse response = action.redirectAfterLogin();

        assertEquals("/search/?q=saml", response.getRoutingPath());
        assertEquals(List.of(), action.redirectTargets);
    }

    // ===================================================================================
    //                                                                        failed login
    //                                                                        ============

    @Test
    public void test_index_failedPostLoginSavesTheErrorOnAGet() {
        // A cross-site POST gets no session cookie, so a message saved on it is lost with its session.
        final List<Consumer<TestableSsoAction>> failures =
                List.of(action -> registerSsoManagerFailing(new SsoStateException("no such request"), true),
                        action -> registerSsoManagerReturning(null, true), action -> {
                            registerSsoManagerReturning(new TestCredential(), true);
                            action.loginRedirectFails = true;
                        }, action -> {
                            registerSsoManagerReturning(new TestCredential(), true);
                            action.loginRedirectLosesDirectory = true;
                        });
        for (int i = 0; i < failures.size(); i++) {
            final TestableSsoAction action = new TestableSsoAction();
            action.anonymous(new CopyOnWriteArrayList<>(), false);
            action.audit(new CopyOnWriteArrayList<>());
            action.post = true;
            failures.get(i).accept(action);

            action.index();

            assertEquals("failure " + i, List.of(), action.savedErrors);
            assertEquals("failure " + i, List.of(), action.redirectTargets);
            assertEquals("failure " + i, List.of("SsoAction/failure"), action.redirectPaths);
        }
    }

    @Test
    public void test_index_failedGetLoginSavesTheErrorAtOnce() {
        registerSsoManagerReturning(null, true);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);
        action.audit(new CopyOnWriteArrayList<>());

        action.index();

        assertEquals(1, action.savedErrors.size());
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
        assertEquals(List.of(), action.redirectPaths);
    }

    @Test
    public void test_index_postWithoutSsoShowsNoError() {
        registerSsoManagerReturning(null, false);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);
        action.post = true;

        action.index();

        assertEquals(List.of(), action.savedErrors);
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
        assertEquals(List.of(), action.redirectPaths);
    }

    @Test
    public void test_failure_savesTheErrorAndShowsTheLoginPage() {
        registerSsoManagerReturning(null, true);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);

        action.failure();

        assertEquals(1, action.savedErrors.size());
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
    }

    @Test
    public void test_failure_savesNothingWithoutSso() {
        registerSsoManagerReturning(null, false);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);

        action.failure();

        assertEquals(List.of(), action.savedErrors);
        assertEquals(List.of(), action.savedInfos);
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
    }

    @Test
    public void test_failure_savesNothingForASignedInUser() {
        final TestableSsoAction action = new TestableSsoAction();
        action.loggedIn();

        action.failure();

        assertEquals(List.of(), action.savedErrors);
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
    }

    // ===================================================================================
    //                                                                        audit record
    //                                                                        ============

    @Test
    public void test_index_rejectedLoginWritesOneAuditRecordWithoutAnythingTheCallerSent() {
        for (final SsoLoginException failure : List.of(new SsoStateException("realm=EVIL\naction:LOGIN\tuser:admin"),
                new SsoLoginException("token from attacker\naction:LOGIN"))) {
            final List<String> audit = new CopyOnWriteArrayList<>();
            registerSsoManagerFailing(failure, true);
            final TestableSsoAction action = new TestableSsoAction();
            action.anonymous(new CopyOnWriteArrayList<>(), false);
            action.audit(audit);

            action.index();

            assertEquals(failure.getClass().getSimpleName(), List.of("action:LOGIN_FAILURE"), audit);
            assertEquals(List.of(LoginAction.class), action.redirectTargets);
        }
    }

    @Test
    public void test_index_noAuditRecordWhenSsoIsNotAvailable() {
        final List<String> audit = new CopyOnWriteArrayList<>();
        registerSsoManagerFailing(new SsoStateException("not configured"), false);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);
        action.audit(audit);

        action.index();

        assertEquals(List.of(), audit);
    }

    @Test
    public void test_index_noAuditRecordForAChallenge() {
        // The first leg of a handshake that is still running (a SPNEGO 401, the redirect to the
        // IdP) is not a rejection, so it must not read as a failed login.
        final List<String> audit = new CopyOnWriteArrayList<>();
        registerSsoManagerReturning(new ActionResponseCredential(() -> REDIRECT_TO_LOGIN), true);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);
        action.audit(audit);

        action.index();

        assertEquals(List.of(), audit);
    }

    @Test
    public void test_index_refusedCredentialWritesOneAuditRecordWithoutAnythingTheCallerSent() {
        // The authenticators answer a SAML response with a bad signature or an ID token they
        // reject with null, not with an exception. The login error is shown for it, so the audit
        // record has to be written under the same condition. The endpoint is anonymous: the record
        // carries no user and nothing of the request.
        final List<String> audit = new CopyOnWriteArrayList<>();
        registerSsoManagerReturning(null, true);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);
        action.audit(audit);

        action.index();

        assertEquals(List.of("action:LOGIN_FAILURE"), audit);
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
        assertEquals(1, action.savedErrors.size());
    }

    @Test
    public void test_index_noAuditRecordForANullCredentialWhenSsoIsNotAvailable() {
        // The login error is not shown here either: there is no SSO login to have failed.
        final List<String> audit = new CopyOnWriteArrayList<>();
        registerSsoManagerReturning(null, false);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);
        action.audit(audit);

        action.index();

        assertEquals(List.of(), audit);
        assertEquals(List.of(), action.savedErrors);
    }

    @Test
    public void test_index_loginRefusedByTheLoginAssistWritesOneAuditRecordForTheCredential() {
        final List<String> audit = new CopyOnWriteArrayList<>();
        registerSsoManagerReturning(new TestCredential(), true);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);
        action.audit(audit);
        action.loginRedirectFails = true;

        action.index();

        assertEquals(1, audit.size());
        assertTrue(audit.toString(), audit.get(0).contains("action:LOGIN_FAILURE"));
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
    }

    @Test
    public void test_index_aDirectoryFailingDuringTheLoginLeavesNobodySignedIn() {
        final List<String> audit = new CopyOnWriteArrayList<>();
        registerSsoManagerReturning(new TestCredential(), true);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);
        action.audit(audit);
        action.loginRedirectLosesDirectory = true;

        action.index();

        assertEquals(1, action.logouts);
        assertEquals(1, action.savedErrors.size());
        assertEquals(List.of(LoginAction.class), action.redirectTargets);
        // the credential was not refused, so there is no failure record
        assertEquals(List.of(), audit);
    }

    @Test
    public void test_index_successfulLoginWritesNoFailureRecord() {
        final List<String> audit = new CopyOnWriteArrayList<>();
        registerSsoManagerReturning(new TestCredential(), true);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);
        action.audit(audit);

        action.index();

        assertEquals(List.of(), audit);
        assertEquals(List.of(), action.redirectTargets);
    }

    @Test
    public void test_index_debugLogOfTheLoggedInUserDoesNotStartALine() {
        final LoginCredential credential = new LoginCredential() {
            @Override
            public String toString() {
                return "{victim@example.com\n2026-01-01 00:00:00,000 [forged] ERROR org.codelibs.fess.FORGED}";
            }
        };
        registerSsoManagerReturning(credential, true);
        final TestableSsoAction action = new TestableSsoAction();
        action.anonymous(new CopyOnWriteArrayList<>(), false);
        action.runSuccessCall = true;
        final LogCapturingAppender appender = LogCapturingAppender.attach(SsoAction.class.getName(), Level.DEBUG);
        try {
            action.index();

            final List<String> logged = appender.messagesAt(Level.DEBUG).stream().filter(m -> m.startsWith("Logging in user")).toList();
            assertEquals(1, logged.size());
            assertTrue(logged.toString(), logged.get(0).contains("victim@example.com"));
            assertFalse(logged.toString(), logged.get(0).contains("\n"));
            assertFalse(logged.toString(), logged.get(0).contains("\r"));
        } finally {
            appender.detach();
        }
    }

    private static class TestCredential implements LoginCredential {
    }

    private static void registerSsoManagerReturning(final LoginCredential credential, final boolean available) {
        ComponentUtil.register(new SsoManager() {
            @Override
            public LoginCredential getLoginCredential() {
                return credential;
            }

            @Override
            public boolean available() {
                return available;
            }
        }, "ssoManager");
    }

    private static void registerSsoManagerFailing(final SsoLoginException failure, final boolean available) {
        ComponentUtil.register(new SsoManager() {
            @Override
            public LoginCredential getLoginCredential() {
                throw failure;
            }

            @Override
            public boolean available() {
                return available;
            }
        }, "ssoManager");
    }

    private static void registerSsoManagerRecording(final List<String> calls) {
        ComponentUtil.register(new SsoManager() {
            @Override
            public LoginCredential getLoginCredential() {
                calls.add("credential");
                return null;
            }

            @Override
            public boolean available() {
                return false;
            }
        }, "ssoManager");
    }

    /** @param maxRestoredLength the value of cookie.search.parameter.max.restored.length */
    private TestableSsoAction actionWithStoredParameters(final int maxRestoredLength, final RequestParameter... parameters) {
        final TestableSsoAction action = new TestableSsoAction();
        action.storeParameters(maxRestoredLength, parameters);
        return action;
    }

    @Test
    public void test_redirectToSearchPage_restoresAQueryThatFits() {
        final TestableSsoAction action = actionWithStoredParameters(new RequestParameter("q", new String[] { "kerberos" }));

        assertEquals("/search/?q=kerberos", action.redirectToSearchPage().get().getRoutingPath());
    }

    @Test
    public void test_redirectToSearchPage_dropsAQueryTooLongToRedirectWith() {
        // cookie.search.parameter.max.length bounds the COMPRESSED cookie, so it is no bound at
        // all on the URL built from it: percent-encoding a CJK query multiplies its length by
        // nine. A query the search page accepts can therefore produce a Location header the
        // container refuses to write, and the login answers 500 instead of succeeding.
        final StringBuilder cjk = new StringBuilder();
        while (cjk.length() < 850) {
            cjk.append('\u691c');
        }
        final TestableSsoAction action = actionWithStoredParameters(new RequestParameter("q", new String[] { cjk.toString() }));

        assertFalse(action.redirectToSearchPage().isPresent(), "the login must not be lost to the query it was going to restore");
    }

    @Test
    public void test_redirectToSearchPage_dropsTheWholeRestoreRatherThanHalfOfIt() {
        // A partial restore would run a DIFFERENT search from the one the user asked for -- the
        // paging and sorting parameters would be gone while q stayed. Nothing is restored.
        final StringBuilder cjk = new StringBuilder();
        while (cjk.length() < 850) {
            cjk.append('\u691c');
        }
        final TestableSsoAction action = actionWithStoredParameters(new RequestParameter("q", new String[] { cjk.toString() }),
                new RequestParameter("num", new String[] { "20" }));

        assertFalse(action.redirectToSearchPage().isPresent());
    }

    @Test
    public void test_redirectToSearchPage_honoursTheConfiguredBound() {
        // The bound is a configuration key because the container bound it protects against is one
        // too (tomcat.maxHttpHeaderSize). A deployment that raised that has to be able to raise
        // this, or the query it can now carry is still dropped.
        final StringBuilder cjk = new StringBuilder();
        while (cjk.length() < 850) {
            cjk.append('\u691c');
        }
        final RequestParameter q = new RequestParameter("q", new String[] { cjk.toString() });

        assertFalse(actionWithStoredParameters(4096, q).redirectToSearchPage().isPresent(), "the shipped bound drops it");
        assertTrue(actionWithStoredParameters(65536, q).redirectToSearchPage().isPresent(), "a raised bound restores it");
    }

    @Test
    public void test_redirectToSearchPage_fallsBackWhenTheBoundIsBlank() {
        // getAsInteger answers null for a blank value, and this is read on the login path: a blank
        // key must fall back to the shipped default, not throw.
        final TestableSsoAction action = new TestableSsoAction();
        action.storeParametersWithNoConfiguredBound(new RequestParameter("q", new String[] { "kerberos" }));

        assertTrue(action.redirectToSearchPage().isPresent());
    }

    @Test
    public void test_redirectToSearchPage_encodesTheNameAsWellAsTheValue() {
        // Both halves reach this point from a client-supplied cookie. Encoding only the value
        // leaves an '&' in the name splitting into a query parameter of its own once the redirect
        // URL is assembled.
        final TestableSsoAction action = actionWithStoredParameters(new RequestParameter("q&injected=1&x", new String[] { "ok" }));

        assertEquals("/search/?q%26injected%3D1%26x=ok", action.redirectToSearchPage().get().getRoutingPath());
    }

    @Test
    public void test_redirectToSearchPage_leavesAnOrdinaryNameReadable() {
        // The falsification: encoding must not disturb the names the mechanism actually stores.
        final TestableSsoAction action = actionWithStoredParameters(new RequestParameter("num", new String[] { "20" }));

        assertEquals("/search/?num=20", action.redirectToSearchPage().get().getRoutingPath());
    }

    @Test
    public void test_redirectToSearchPage_keepsEveryValueInOrder() {
        // The theme restores filters from repeated parameters, so a multi-valued one must
        // come back as repeated name=value pairs in the order they were stored.
        final TestableSsoAction action = actionWithStoredParameters(new RequestParameter("q", new String[] { "a b" }),
                new RequestParameter("ex_q", new String[] { "label:x", "label:y" }));

        assertEquals("/search/?q=a+b&ex_q=label%3Ax&ex_q=label%3Ay", action.redirectToSearchPage().get().getRoutingPath());
    }

    @Test
    public void test_redirectToSearchPage_isARedirectBelowTheContextPath() {
        final TestableSsoAction action = actionWithStoredParameters(new RequestParameter("q", new String[] { "saml" }));

        final HtmlResponse response = action.redirectToSearchPage().get();

        // fromRedirectPath, not fromRedirectPathAsIs: LastaFlute prefixes the context path.
        assertTrue(response.isRedirectTo());
        assertFalse(response.isAsIs());
    }

    @Test
    public void test_redirectToSearchPage_withNothingStored() {
        assertFalse(actionWithStoredParameters().redirectToSearchPage().isPresent());
    }

    /**
     * SsoAction with the seams that need the DI container replaced: the message stores and the
     * action path resolver are not available to a plain unit test.
     */
    private static class TestableSsoAction extends SsoAction {
        final List<String> savedErrors = new CopyOnWriteArrayList<>();
        final List<String> savedInfos = new CopyOnWriteArrayList<>();

        /** searchHelper and fessConfig are protected in another package, so they are set here. */
        void storeParameters(final int maxRestoredLength, final RequestParameter... parameters) {
            searchHelper = new SearchHelper() {
                @Override
                public RequestParameter[] getSearchParameters() {
                    return parameters;
                }
            };
            fessConfig = new FessConfig.SimpleImpl() {
                private static final long serialVersionUID = 1L;

                @Override
                public Integer getCookieSearchParameterMaxRestoredLengthAsInteger() {
                    return maxRestoredLength;
                }
            };
        }

        /** The same seams, with the bound left blank so the fallback is what answers. */
        void storeParametersWithNoConfiguredBound(final RequestParameter... parameters) {
            storeParameters(4096, parameters);
            fessConfig = new FessConfig.SimpleImpl() {
                private static final long serialVersionUID = 1L;

                @Override
                public Integer getCookieSearchParameterMaxRestoredLengthAsInteger() {
                    return null;
                }
            };
        }

        /** Each saved error as its key and arguments. */
        final List<String> savedErrorMessages = new CopyOnWriteArrayList<>();

        @Override
        protected void saveError(final VaMessenger<FessMessages> validationMessagesLambda) {
            savedErrors.add(String.valueOf(validationMessagesLambda));
            final FessMessages messages = new FessMessages();
            validationMessagesLambda.message(messages);
            messages.silentAccessByFlatIterator()
                    .forEachRemaining(message -> savedErrorMessages.add(message.getMessageKey() + Arrays.toString(message.getValues())));
        }

        final List<String> savedInfoKeys = new CopyOnWriteArrayList<>();

        @Override
        protected void saveInfo(final VaMessenger<FessMessages> validationMessagesLambda) {
            savedInfos.add(String.valueOf(validationMessagesLambda));
            final FessMessages messages = new FessMessages();
            validationMessagesLambda.message(messages);
            messages.silentAccessByFlatIterator().forEachRemaining(message -> savedInfoKeys.add(message.getMessageKey()));
        }

        final List<Class<?>> redirectTargets = new CopyOnWriteArrayList<>();

        @Override
        protected HtmlResponse redirect(final Class<?> actionType) {
            redirectTargets.add(actionType);
            return REDIRECT_TO_LOGIN;
        }

        final List<String> redirectPaths = new CopyOnWriteArrayList<>();

        @Override
        protected HtmlResponse redirectWith(final Class<?> actionType, final UrlChain moreUrl) {
            for (final Object urlPart : moreUrl.getUrlParts()) {
                redirectPaths.add(actionType.getSimpleName() + "/" + urlPart);
            }
            if (moreUrl.getParamsOnGet() != null) {
                for (final Object param : moreUrl.getParamsOnGet()) {
                    redirectPaths.add("param:" + param);
                }
            }
            if (moreUrl.getHashOnUrl() != null) {
                redirectPaths.add("hash:" + moreUrl.getHashOnUrl());
            }
            return REDIRECT_TO_LOGIN;
        }

        boolean post;

        boolean loginRedirectFails;

        boolean loginRedirectLosesDirectory;

        int logouts;

        /** Runs the success callback of the login, as the real login assist does after it has logged the user in. */
        boolean runSuccessCall;

        int landingPages;

        @Override
        protected boolean isPostRequest() {
            return post;
        }

        @Override
        protected HtmlResponse getHtmlResponse() {
            landingPages++;
            return REDIRECT_TO_LOGIN;
        }

        /** A saved user; what it is does not matter to where it lands here. */
        void loggedIn() {
            fessLoginAssist = new FessLoginAssist() {
                @Override
                public OptionalThing<FessUserBean> getSavedUserBean() {
                    return OptionalThing.of(new FessUserBean(null));
                }
            };
        }

        /** The real audit formatting, with the lines it prints collected instead of logged. */
        void audit(final List<String> lines) {
            activityHelper = new ActivityHelper() {
                @Override
                protected void printByLtsv(final java.util.Map<String, String> valueMap) {
                    valueMap.remove("time");
                    valueMap.remove("ip");
                    super.printByLtsv(valueMap);
                }

                @Override
                protected String getClientIp() {
                    return "-";
                }

                @Override
                protected void printLog(final String message) {
                    lines.add(message);
                }
            };
        }

        /** No saved user, and a search helper that records when the query is stored. */
        void anonymous(final List<String> calls, final boolean carriesSearch) {
            fessLoginAssist = new FessLoginAssist() {
                @Override
                public void logout() {
                    logouts++;
                }

                @Override
                public OptionalThing<FessUserBean> getSavedUserBean() {
                    return OptionalThing.empty();
                }

                @Override
                public HtmlResponse loginRedirect(final LoginCredential credential, final LoginOpCall option,
                        final LoginRedirectSuccessCall redirectCall) throws LoginFailureException {
                    if (loginRedirectFails) {
                        throw new LoginFailureException("refused");
                    }
                    if (loginRedirectLosesDirectory) {
                        throw new org.codelibs.fess.exception.LdapOperationException("Failed to search", new RuntimeException());
                    }
                    if (runSuccessCall) {
                        try {
                            redirectCall.success();
                        } catch (final RuntimeException e) {
                            // what follows the log line needs a logged-in session that this test does not have
                        }
                    }
                    return REDIRECT_TO_LOGIN;
                }
            };
            searchHelper = new SearchHelper() {
                @Override
                public boolean hasRequiredSearchParameters() {
                    return carriesSearch;
                }

                @Override
                public void storeSearchParameters() {
                    calls.add("store");
                }
            };
        }
    }
}
