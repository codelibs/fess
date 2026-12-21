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

import org.codelibs.fess.app.web.api.ApiResult.ApiErrorResponse;
import org.codelibs.fess.app.web.api.ApiResult.Status;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.lastaflute.core.message.UserMessages;
import org.lastaflute.web.response.ActionResponse;
import org.lastaflute.web.response.JsonResponse;
import org.lastaflute.web.servlet.request.RequestManager;
import org.lastaflute.web.servlet.session.SessionManager;
import org.lastaflute.web.validation.VaMessenger;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;

public class FessApiActionTest extends UnitFessTestCase {

    private static final String UNAUTHORIZED_MESSAGE = "Unauthorized request.";

    @Resource
    private RequestManager requestManager;

    @Resource
    private SessionManager sessionManager;

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        // the result bean stamps the product version through this helper
        ComponentUtil.register(new SystemHelper(), "systemHelper");
    }

    /**
     * Stands in for a concrete API action so that the prologue can be driven without a
     * container. The message lookup is stubbed out because the behaviour under test is
     * the response itself, not the wording of the message.
     */
    private static class TestApiAction extends FessApiAction {

        void wire(final RequestManager requestManager, final SessionManager sessionManager) {
            this.requestManager = requestManager;
            this.sessionManager = sessionManager;
        }

        void saveSuccessAndError() {
            saveInfo(messages -> messages.addSuccessCrudDeleteCrudTable(UserMessages.GLOBAL_PROPERTY_KEY));
            saveError(messages -> messages.addErrorsCrudCouldNotFindCrudTable(UserMessages.GLOBAL_PROPERTY_KEY, "x"));
        }

        @Override
        protected boolean isAccessAllowed() {
            return false;
        }

        @Override
        protected String getMessage(final VaMessenger<FessMessages> validationMessagesLambda) {
            return UNAUTHORIZED_MESSAGE;
        }
    }

    private ActionResponse prologueOfDeniedRequest() {
        return new TestApiAction().godHandPrologue(null);
    }

    /**
     * A denied request must carry 401. Leaving the status unset makes the container send
     * 200, so a client that only inspects the HTTP status cannot tell a rejected call
     * from a successful one.
     */
    @Test
    public void test_godHandPrologue_deniedUsesUnauthorizedStatus() {
        final ActionResponse response = prologueOfDeniedRequest();

        assertTrue(response instanceof JsonResponse);
        final JsonResponse<?> jsonResponse = (JsonResponse<?>) response;
        assertTrue(jsonResponse.getHttpStatus().isPresent());
        assertEquals(Integer.valueOf(HttpServletResponse.SC_UNAUTHORIZED), jsonResponse.getHttpStatus().get());
    }

    /**
     * The response body is the published part of the contract, so the status code change
     * must leave it alone. Clients reading response.status keep seeing UNAUTHORIZED.
     */
    @Test
    public void test_godHandPrologue_deniedKeepsResponseBody() {
        final Object bean = ((JsonResponse<?>) prologueOfDeniedRequest()).getJsonBean();

        assertTrue(bean instanceof ApiResult);
        final ApiResult result = (ApiResult) bean;
        assertEquals(Status.UNAUTHORIZED.getId(), result.response.status);
        assertTrue(result.response instanceof ApiErrorResponse);
        assertEquals(UNAUTHORIZED_MESSAGE, ((ApiErrorResponse) result.response).message);
    }

    /**
     * The message of a refused API call is looked up with the request locale. The bundles are named
     * by language and country (zh_CN, zh_TW), so a Chinese locale that names its script or only Hong
     * Kong is read as simplified or traditional Chinese instead of falling back to English.
     */
    @Test
    public void test_getMessage_readsAChineseScriptOrHongKongLocaleAsSimplifiedOrTraditional() {
        final FessApiAction action = new FessApiAction() {
            @Override
            protected boolean isAccessAllowed() {
                return false;
            }
        };
        action.messageManager = ComponentUtil.getMessageManager();
        action.request = getMockRequest();
        final VaMessenger<FessMessages> unauthorized =
                messages -> messages.addErrorsUnauthorizedRequest(org.lastaflute.core.message.UserMessages.GLOBAL_PROPERTY_KEY);

        // Tomcat's default Accept-Language parser gives zh-Hans as zh__HANS, Locale.forLanguageTag as zh__#Hans
        for (final java.util.Locale locale : new java.util.Locale[] { java.util.Locale.of("zh", "", "HANS"),
                java.util.Locale.forLanguageTag("zh-Hans"), java.util.Locale.SIMPLIFIED_CHINESE }) {
            getMockRequest().setLocale(locale);
            assertEquals(locale.toString(), "未经授权的请求。", action.getMessage(unauthorized));
        }
        for (final java.util.Locale locale : new java.util.Locale[] { java.util.Locale.of("zh", "", "HANT"),
                java.util.Locale.forLanguageTag("zh-Hant"), java.util.Locale.forLanguageTag("zh-HK"),
                java.util.Locale.forLanguageTag("zh-MO"), java.util.Locale.TRADITIONAL_CHINESE }) {
            getMockRequest().setLocale(locale);
            assertEquals(locale.toString(), "未經授權的請求。", action.getMessage(unauthorized));
        }
        // a bare zh and Singapore are read as simplified, as the bundled theme chooses its zh-CN bundle
        for (final java.util.Locale locale : new java.util.Locale[] { java.util.Locale.CHINESE,
                java.util.Locale.forLanguageTag("zh-SG") }) {
            getMockRequest().setLocale(locale);
            assertEquals(locale.toString(), "未经授权的请求。", action.getMessage(unauthorized));
        }
    }

    /**
     * A write call of the admin API saves its success message. The call is authenticated by its token and
     * has no session, so the message must stay on the request: saving it to the session created one, and a
     * Set-Cookie, for every successful create, update or delete.
     */
    @Test
    public void test_saveInfoAndSaveError_keepTheMessagesOffTheSession() {
        final TestApiAction action = new TestApiAction();
        action.wire(requestManager, sessionManager);
        assertNull(getMockRequest().getSession(false));

        action.saveSuccessAndError();

        assertNull(getMockRequest().getSession(false));
        assertTrue(requestManager.info().get().isPresent());
        assertTrue(requestManager.errors().get().isPresent());
    }
}
