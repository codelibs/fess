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
package org.codelibs.fess.app.web.base.login;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;

import org.codelibs.fess.app.web.admin.user.AdminUserAction;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.dbflute.optional.OptionalThing;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.lastaflute.web.login.LoginHandlingResource;
import org.lastaflute.web.login.TypicalLoginAssist;
import org.lastaflute.web.login.exception.LoginRequiredException;
import org.lastaflute.web.servlet.session.SessionManager;

/**
 * Tests a request whose session a login or a logout of the same session ends while the request reads it. Tomcat
 * then throws {@link IllegalStateException} from the ended session.
 */
public class FessLoginAssistEndedSessionTest extends UnitFessTestCase {

    @Test
    public void test_getSavedUserBean_sessionEndedWhileItIsRead_isNobody() throws Exception {
        final FessLoginAssist assist = newAssistOfAnEndedSession();

        assertFalse(assist.getSavedUserBean().isPresent());
        assertFalse(assist.hasSession());
    }

    @Test
    public void test_getSavedUserBean_failureWithALiveSession_isNotSwallowed() throws Exception {
        final FessLoginAssist assist = newAssistOfAnEndedSession();
        getMockRequest().getSession(true);

        Assertions.assertThrows(IllegalStateException.class, () -> assist.getSavedUserBean());
    }

    @Test
    public void test_regenerateSessionId_sessionEndedMeanwhile_letsTheLoginGoOn() throws Exception {
        newAssistOfAnEndedSession().regenerateSessionId();
    }

    @Test
    public void test_regenerateSessionId_failureWithALiveSession_isNotSwallowed() throws Exception {
        final FessLoginAssist assist = newAssistOfAnEndedSession();
        getMockRequest().getSession(true);

        Assertions.assertThrows(IllegalStateException.class, () -> assist.regenerateSessionId());
    }

    @Test
    public void test_checkPermission_sessionEndedSinceTheLoginCheck_isRefused() {
        final FessLoginAssist assist = new FessLoginAssist() {
            private static final long serialVersionUID = 1L;

            @Override
            public OptionalThing<FessUserBean> getSavedUserBean() {
                return OptionalThing.empty();
            }
        };
        final LoginHandlingResource resource = new LoginHandlingResource(null) {
            @Override
            public Class<?> getActionClass() {
                return AdminUserAction.class;
            }
        };

        Assertions.assertThrows(LoginRequiredException.class, () -> assist.checkPermission(resource));
    }

    /** A login assist whose session is ended: every use of it fails the way Tomcat makes it fail. */
    private FessLoginAssist newAssistOfAnEndedSession() throws Exception {
        final SessionManager sessionManager = (SessionManager) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { SessionManager.class }, (proxy, method, args) -> {
                    throw new IllegalStateException(method.getName() + ": Session already invalidated");
                });
        final FessLoginAssist assist = new FessLoginAssist();
        final Field field = TypicalLoginAssist.class.getDeclaredField("sessionManager");
        field.setAccessible(true);
        field.set(assist, sessionManager);
        return assist;
    }
}
