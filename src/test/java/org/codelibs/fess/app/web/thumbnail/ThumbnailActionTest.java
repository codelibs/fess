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
package org.codelibs.fess.app.web.thumbnail;

import java.io.File;
import java.util.Map;

import org.codelibs.fess.helper.SearchHelper;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.query.QueryFieldConfig;
import org.codelibs.fess.thumbnail.ThumbnailManager;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalEntity;
import org.dbflute.optional.OptionalThing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.lastaflute.web.response.StreamResponse;
import org.lastaflute.web.servlet.filter.RequestLoggingFilter.RequestClientErrorException;
import org.lastaflute.web.servlet.request.ResponseManager;
import org.lastaflute.web.validation.VaErrorHook;
import org.lastaflute.web.validation.VaMore;
import org.lastaflute.web.validation.ValidationSuccess;

/**
 * Task 7 closes the {@code ThumbnailAction} form-validation branch: it used to
 * {@code saveError(...)} and redirect to {@code ErrorAction} (a 302 followed by a 200 page at a
 * different URL); it now reports the real 400 at the real URL, matching {@code GoAction}'s sibling
 * change. The other two branches ({@code thumbnail missing} / {@code under generating}) already
 * threw {@code responseManager.new404(...)} before this task and are unchanged, so they are not
 * retested here.
 */
public class ThumbnailActionTest extends UnitFessTestCase {

    private TestableThumbnailAction action;

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        action = new TestableThumbnailAction();
        action.setResponseManager(ComponentUtil.getComponent(ResponseManager.class));
    }

    // Test class exposing a validate() seam so the production error hook can be exercised
    // without driving real Bean Validation, which would need requestManager wired up to reach --
    // the same seam GoActionTest and SearchActionTest use.
    private static class TestableThumbnailAction extends ThumbnailAction {

        void setResponseManager(final ResponseManager responseManager) {
            this.responseManager = responseManager;
        }

        boolean failValidation;

        void serve(final File thumbnailFile) {
            fessConfig = ComponentUtil.getFessConfig();
            thumbnailSupport = true;
            searchHelper = new SearchHelper() {
                @Override
                public OptionalEntity<Map<String, Object>> getDocumentByDocId(final String docId, final String[] fields,
                        final OptionalThing<FessUserBean> userBean) {
                    return OptionalEntity
                            .of(Map.of("doc_id", docId, ComponentUtil.getFessConfig().getIndexFieldThumbnail(), "file:/a.png"));
                }
            };
            queryFieldConfig = new QueryFieldConfig() {
                @Override
                public String[] getResponseFields() {
                    return new String[0];
                }
            };
            thumbnailManager = new ThumbnailManager() {
                @Override
                public File getThumbnailFile(final Map<String, Object> docMap) {
                    return thumbnailFile;
                }
            };
        }

        @Override
        protected boolean isLoginRequired() {
            return false;
        }

        @Override
        protected OptionalThing<FessUserBean> getUserBean() {
            return OptionalThing.empty();
        }

        @Override
        public ValidationSuccess validate(final Object form, final VaMore<FessMessages> moreValidationLambda,
                final VaErrorHook validationErrorLambda) {
            if (failValidation) {
                // The production hook's body always throws; it never returns a value.
                validationErrorLambda.hook();
                throw new IllegalStateException("validationErrorLambda should have thrown");
            }
            return new ValidationSuccess(new FessMessages());
        }
    }

    /**
     * A thumbnail is shown only to the users who may see its document. A stored copy would be shown
     * to the next user of the same browser without asking the server, so none must be kept.
     */
    @Test
    public void test_index_thumbnailIsNotStored() {
        action.serve(new File("thumbnail.png"));
        final ThumbnailForm form = new ThumbnailForm();
        form.docId = "doc1";
        form.queryId = "query1";

        final StreamResponse response = (StreamResponse) action.index(form);

        assertEquals("image/png", response.getContentType());
        assertEquals("no-store", response.getHeaderMap().get("Cache-Control")[0]);
    }

    @Test
    public void test_index_validationFailure_is400() {
        action.failValidation = true;
        try {
            action.index(new ThumbnailForm());
            fail("expected a 400");
        } catch (final Exception e) {
            // The exception type and its getErrorStatus() are asserted directly, not the class
            // name: a class name merely containing "400" would also accept an unrelated class.
            assertTrue(e instanceof RequestClientErrorException, "expected a 400 RequestClientErrorException, got " + e.getClass());
            assertEquals(400, ((RequestClientErrorException) e).getErrorStatus());
        }
    }
}
