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
package org.codelibs.fess.filter;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;

import org.codelibs.fess.api.BaseApiManager;
import org.codelibs.fess.api.WebApiManager;
import org.codelibs.fess.api.WebApiManagerFactory;
import org.codelibs.fess.api.engine.SearchEngineApiManager;
import org.codelibs.fess.api.v2.SearchApiV2Manager;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.opensearch.user.exentity.User;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalThing;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Pins the gate of {@code WebApiFilter} for a login session that must change its password first: a web
 * API manager that does not enforce this itself, such as one provided by a plugin, is not called, and
 * the request is answered {@code 403 password_change_required}.
 */
public class WebApiFilterPasswordChangeTest extends UnitFessTestCase {

    private FessUserBean userBean;

    private boolean hasSession;

    private RuntimeException lookupFailure;

    private int lookups;

    private final AtomicBoolean processed = new AtomicBoolean();

    private int status;

    private final StringWriter body = new StringWriter();

    @BeforeEach
    public void registerComponents() {
        final FessLoginAssist assist = new FessLoginAssist() {
            private static final long serialVersionUID = 1L;

            @Override
            public OptionalThing<FessUserBean> getSavedUserBean() {
                lookups++;
                if (lookupFailure != null) {
                    throw lookupFailure;
                }
                return OptionalThing.ofNullable(userBean, () -> {
                    throw new IllegalStateException("no user");
                });
            }
        };
        ComponentUtil.register(assist, "fessLoginAssist");
        ComponentUtil.setFessLoginAssist(assist);
        final User user = new User();
        user.setName("admin");
        userBean = new FessUserBean(user);
        userBean.setPasswordChangeRequired(true);
        hasSession = true;
        lookupFailure = null;
        lookups = 0;
        processed.set(false);
        status = 200;
        body.getBuffer().setLength(0);
    }

    @Test
    public void test_aHeldSession_isRefused() throws Exception {
        dispatch(new PluginApiManager());
        assertFalse(processed.get());
        assertEquals(403, status);
        assertTrue(body.toString().contains("\"code\":\"password_change_required\""), body.toString());
    }

    @Test
    public void test_aSessionWithoutTheMark_isServed() throws Exception {
        userBean.setPasswordChangeRequired(false);
        dispatch(new PluginApiManager());
        assertTrue(processed.get());
        assertEquals("", body.toString());
    }

    @Test
    public void test_anAnonymousSession_isServed() throws Exception {
        userBean = null;
        dispatch(new PluginApiManager());
        assertTrue(processed.get());
    }

    @Test
    public void test_aRequestWithoutASession_isServedWithoutALookup() throws Exception {
        hasSession = false;
        dispatch(new PluginApiManager());
        assertTrue(processed.get());
        assertEquals(0, lookups);
    }

    @Test
    public void test_aCallerThatCannotBeResolved_isAnInternalError() throws Exception {
        lookupFailure = new IllegalStateException("broken");
        dispatch(new PluginApiManager());
        assertFalse(processed.get());
        assertEquals(500, status);
    }

    @Test
    public void test_aManagerThatChecksTheSessionItself_isServed() throws Exception {
        dispatch(new PluginApiManager() {
            @Override
            public boolean isPasswordChangeRequirementHandled() {
                return true;
            }
        });
        assertTrue(processed.get());
        assertEquals(0, lookups);
    }

    @Test
    public void test_onlyTheCoreManagersCheckTheSessionThemselves() {
        assertTrue(new SearchApiV2Manager().isPasswordChangeRequirementHandled());
        assertTrue(new SearchEngineApiManager().isPasswordChangeRequirementHandled());
        // every plugin manager extending the base class stays behind the gate
        assertFalse(new BaseApiManager() {
            @Override
            public boolean matches(final HttpServletRequest request) {
                return false;
            }

            @Override
            public void process(final HttpServletRequest request, final HttpServletResponse response, final FilterChain chain) {
            }

            @Override
            protected void writeHeaders(final HttpServletResponse response) {
            }
        }.isPasswordChangeRequirementHandled());
    }

    // ---------------------------------------------------------------------
    // Fakes
    // ---------------------------------------------------------------------

    /** A manager as a plugin built before the gate existed implements it. */
    private class PluginApiManager implements WebApiManager {
        @Override
        public boolean matches(final HttpServletRequest request) {
            return true;
        }

        @Override
        public void process(final HttpServletRequest request, final HttpServletResponse response, final FilterChain chain) {
            processed.set(true);
        }
    }

    private void dispatch(final WebApiManager manager) throws Exception {
        final WebApiManagerFactory factory = new WebApiManagerFactory();
        factory.add(manager);
        ComponentUtil.register(factory, "webApiManagerFactory");
        new WebApiFilter().doFilter(request(), response(), (req, res) -> fail("the chain must not be reached"));
    }

    private HttpServletRequest request() {
        final HttpSession session = stub(HttpSession.class, (method, args) -> null);
        return stub(HttpServletRequest.class, (method, args) -> switch (method) {
        case "getServletPath" -> "/plugin-api";
        case "getSession" -> {
            // a request without a session must not get one
            assertTrue(hasSession || args != null && Boolean.FALSE.equals(args[0]), "a session was created");
            yield hasSession ? session : null;
        }
        default -> null;
        });
    }

    private HttpServletResponse response() {
        final PrintWriter writer = new PrintWriter(body, true);
        return stub(HttpServletResponse.class, (method, args) -> switch (method) {
        case "setStatus", "sendError" -> status = (Integer) args[0];
        case "getWriter" -> writer;
        case "isCommitted" -> Boolean.FALSE;
        default -> null;
        });
    }

    private interface Answer {
        Object to(String method, Object[] args);
    }

    private <T> T stub(final Class<T> type, final Answer answer) {
        return type.cast(Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
            final Object result = answer.to(method.getName(), args);
            if (method.getReturnType() == void.class) {
                return null;
            }
            if (result == null && method.getReturnType() == boolean.class) {
                return Boolean.FALSE;
            }
            return result;
        }));
    }
}
