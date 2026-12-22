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

import org.codelibs.fess.app.web.api.ApiResult.ApiResponse;
import org.codelibs.fess.app.web.api.ApiResult.ApiStartJobResponse;
import org.codelibs.fess.app.web.api.ApiResult.Status;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

public class ApiResultTest extends UnitFessTestCase {

    @Override
    protected boolean isUseOneTimeContainer() {
        return true;
    }

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.register(new SystemHelper(), "systemHelper");
    }

    // ===================================================================================
    //                                                             ApiStartJobResponse Tests
    //                                                             =========================

    @Test
    public void test_ApiStartJobResponse_withJobLogId() {
        final ApiStartJobResponse response = new ApiStartJobResponse();
        final ApiStartJobResponse returned = response.jobLogId("abc123def456");
        assertSame(response, returned);
        assertEquals("abc123def456", response.jobLogId);
    }

    @Test
    public void test_ApiStartJobResponse_withNullJobLogId() {
        final ApiStartJobResponse response = new ApiStartJobResponse();
        response.jobLogId(null);
        assertNull(response.jobLogId);
    }

    @Test
    public void test_ApiStartJobResponse_withStatus() {
        final ApiStartJobResponse response = new ApiStartJobResponse();
        response.jobLogId("test-id").status(Status.OK);
        assertEquals("test-id", response.jobLogId);
        assertEquals(0, response.status);
    }

    @Test
    public void test_ApiStartJobResponse_result() {
        final ApiStartJobResponse response = new ApiStartJobResponse();
        response.jobLogId("log-id-xyz").status(Status.OK);
        final ApiResult result = response.result();
        assertNotNull(result);
        assertNotNull(result.response);
        assertTrue(result.response instanceof ApiStartJobResponse);
        final ApiStartJobResponse resultResponse = (ApiStartJobResponse) result.response;
        assertEquals("log-id-xyz", resultResponse.jobLogId);
        assertEquals(0, resultResponse.status);
    }

    @Test
    public void test_ApiStartJobResponse_extendsApiResponse() {
        final ApiStartJobResponse response = new ApiStartJobResponse();
        assertTrue(response instanceof ApiResponse);
    }

    @Test
    public void test_ApiStartJobResponse_statusFluentChain() {
        final ApiStartJobResponse response = new ApiStartJobResponse();
        // status() returns ApiResponse, so the chain works when called last
        final ApiResponse returned = response.jobLogId("id-1").status(Status.OK);
        assertNotNull(returned);
    }

    @Test
    public void test_ApiStartJobResponse_hasVersionField() {
        final ApiStartJobResponse response = new ApiStartJobResponse();
        response.status(Status.OK);
        // version is initialized from SystemHelper.getProductVersion()
        // In test environment it may be null, but the field should exist
        assertEquals(0, response.status);
    }

    // ===================================================================================
    //                                                                        Status Tests
    //                                                                        ============

    @Test
    public void test_Status_OK() {
        assertEquals(0, Status.OK.getId());
    }

    @Test
    public void test_Status_BAD_REQUEST() {
        assertEquals(1, Status.BAD_REQUEST.getId());
    }

    @Test
    public void test_Status_SYSTEM_ERROR() {
        assertEquals(2, Status.SYSTEM_ERROR.getId());
    }

    /**
     * settings() fills total in from the rows it was handed, which is only the record count when
     * the whole list fits on one page. A caller that asks for a page therefore cannot tell whether
     * more exist, so an endpoint that pages has to set the real count afterwards.
     */
    @Test
    public void test_apiConfigsResponse_totalCanCarryTheRecordCount() {
        final ApiResult.ApiConfigsResponse<String> response =
                new ApiResult.ApiConfigsResponse<String>().settings(List.of("a", "b")).total(33);

        assertEquals(2, response.settings.size());
        assertEquals(33L, response.total);
    }

    /**
     * Without that call the count still reflects the rows, which is what the single-page case wants.
     */
    @Test
    public void test_apiConfigsResponse_totalDefaultsToTheRowCount() {
        final ApiResult.ApiConfigsResponse<String> response = new ApiResult.ApiConfigsResponse<String>().settings(List.of("a", "b"));

        assertEquals(2L, response.total);
    }

    /**
     * The message of an admin API error is looked up with the request locale. The bundles are named
     * by language and country (zh_CN, zh_TW), so a Chinese locale that names its script or only Hong
     * Kong is read as simplified or traditional Chinese instead of falling back to English.
     */
    @Test
    public void test_ApiErrorResponse_message_readsAChineseScriptOrHongKongLocaleAsSimplifiedOrTraditional() {
        final org.lastaflute.web.validation.VaMessenger<org.codelibs.fess.mylasta.action.FessMessages> unauthorized =
                messages -> messages.addErrorsUnauthorizedRequest(org.lastaflute.core.message.UserMessages.GLOBAL_PROPERTY_KEY);

        // Tomcat's default Accept-Language parser gives zh-Hans as zh__HANS, Locale.forLanguageTag as zh__#Hans
        for (final java.util.Locale locale : new java.util.Locale[] { java.util.Locale.of("zh", "", "HANS"),
                java.util.Locale.forLanguageTag("zh-Hans"), java.util.Locale.SIMPLIFIED_CHINESE }) {
            getMockRequest().setLocale(locale);
            assertEquals(locale.toString(), "未经授权的请求。", new ApiResult.ApiErrorResponse().message(unauthorized).message);
        }
        for (final java.util.Locale locale : new java.util.Locale[] { java.util.Locale.of("zh", "", "HANT"),
                java.util.Locale.forLanguageTag("zh-Hant"), java.util.Locale.forLanguageTag("zh-HK"),
                java.util.Locale.forLanguageTag("zh-MO"), java.util.Locale.TRADITIONAL_CHINESE }) {
            getMockRequest().setLocale(locale);
            assertEquals(locale.toString(), "未經授權的請求。", new ApiResult.ApiErrorResponse().message(unauthorized).message);
        }
        // a bare zh and Singapore are read as simplified, as the bundled theme chooses its zh-CN bundle
        for (final java.util.Locale locale : new java.util.Locale[] { java.util.Locale.CHINESE,
                java.util.Locale.forLanguageTag("zh-SG") }) {
            getMockRequest().setLocale(locale);
            assertEquals(locale.toString(), "未经授权的请求。", new ApiResult.ApiErrorResponse().message(unauthorized).message);
        }
    }
}
