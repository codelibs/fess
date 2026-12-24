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
package org.codelibs.fess.app.web.api.admin;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.codelibs.fess.app.web.api.ApiResult;
import org.codelibs.fess.app.web.api.ApiResult.Status;
import org.codelibs.fess.app.service.AccessTokenService;
import org.codelibs.fess.entity.FessUser;
import org.codelibs.fess.helper.ActivityHelper;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.helper.ViewHelper;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.creator.PagerCreator;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalThing;
import org.junit.jupiter.api.Test;
import org.lastaflute.web.response.ActionResponse;
import org.lastaflute.web.response.JsonResponse;
import org.lastaflute.web.ruts.process.ActionRuntime;
import org.lastaflute.web.validation.VaMessenger;

import jakarta.servlet.http.HttpServletRequest;

public class FessApiAdminActionTest extends UnitFessTestCase {

    @Test
    public void test_isStaleVersion() {
        assertTrue(FessApiAdminAction.isStaleVersion(4L, 3));
        assertTrue(FessApiAdminAction.isStaleVersion(4L, 5L));
        assertFalse(FessApiAdminAction.isStaleVersion(4L, 4));
        // a negative version_no in the request (the constant -1 the API returned until 15.9) is compared like any other
        assertTrue(FessApiAdminAction.isStaleVersion(4L, -1));
        assertTrue(FessApiAdminAction.isStaleVersion(0L, -1L));
        // a stored version that is not known cannot be compared
        assertFalse(FessApiAdminAction.isStaleVersion(-1L, 3));
        assertFalse(FessApiAdminAction.isStaleVersion(-1L, -1));
        assertFalse(FessApiAdminAction.isStaleVersion(null, 3));
        assertFalse(FessApiAdminAction.isStaleVersion(4L, null));
    }

    @Test
    public void test_hookBefore_recordsAccessForATokenRequest() {
        final List<Map<String, String>> capturedLogs = new ArrayList<>();
        final FessApiAdminAction action = createAction(capturedLogs, OptionalThing.empty(), true);

        action.hookBefore(new TestActionRuntime("/api/admin/labeltype/setting", "post$setting"));

        assertEquals(1, capturedLogs.size());
        assertEquals("-", capturedLogs.get(0).get("user"));
        assertEquals("/api/admin/labeltype/setting", capturedLogs.get(0).get("path"));
        assertEquals("post$setting", capturedLogs.get(0).get("execute"));
    }

    @Test
    public void test_hookBefore_recordsTheLoggedInUser() {
        final List<Map<String, String>> capturedLogs = new ArrayList<>();
        final FessApiAdminAction action = createAction(capturedLogs, OptionalThing.of(new FessUserBean(new TestUser("admin"))), true);

        action.hookBefore(new TestActionRuntime("/api/admin/user/setting", "put$setting"));

        assertEquals(1, capturedLogs.size());
        assertEquals("admin", capturedLogs.get(0).get("user"));
        assertEquals("/api/admin/user/setting", capturedLogs.get(0).get("path"));
        assertEquals("put$setting", capturedLogs.get(0).get("execute"));
    }

    @Test
    public void test_hookBefore_recordsTheNameOfTheAccessToken() {
        final List<Map<String, String>> capturedLogs = new ArrayList<>();
        final FessApiAdminAction action = createAction(capturedLogs, OptionalThing.empty(), true, OptionalThing.of("ops-token"));

        action.hookBefore(new TestActionRuntime("/api/admin/labeltype/setting", "post$setting"));

        assertEquals(1, capturedLogs.size());
        assertEquals("ops-token", capturedLogs.get(0).get("user"));
    }

    @Test
    public void test_hookBefore_theLoggedInUserWinsOverTheTokenName() {
        final List<Map<String, String>> capturedLogs = new ArrayList<>();
        final FessApiAdminAction action =
                createAction(capturedLogs, OptionalThing.of(new FessUserBean(new TestUser("admin"))), true, OptionalThing.of("ops-token"));

        action.hookBefore(new TestActionRuntime("/api/admin/user/setting", "put$setting"));

        assertEquals("admin", capturedLogs.get(0).get("user"));
    }

    @Test
    public void test_hookBefore_aBlankTokenNameIsRecordedAsDash() {
        final List<Map<String, String>> capturedLogs = new ArrayList<>();
        final FessApiAdminAction action = createAction(capturedLogs, OptionalThing.empty(), true, OptionalThing.of(" "));

        action.hookBefore(new TestActionRuntime("/api/admin/labeltype/setting", "post$setting"));

        assertEquals("-", capturedLogs.get(0).get("user"));
    }

    @Test
    public void test_godHandPrologue_recordsTheTokenNameWhenTheTokenIsNotAdmin() {
        final List<Map<String, String>> capturedLogs = new ArrayList<>();
        ComponentUtil.register(new SystemHelper(), "systemHelper"); // ApiResult reads the product version
        final FessApiAdminAction action = createAction(capturedLogs, OptionalThing.empty(), false, OptionalThing.of("search-only"));

        action.godHandPrologue(new TestActionRuntime("/api/admin/labeltype/setting", "post$setting"));

        assertEquals("ACCESS_DENIED", capturedLogs.get(0).get("action"));
        assertEquals("search-only", capturedLogs.get(0).get("user"));
    }

    @Test
    public void test_godHandPrologue_recordsAccessDeniedForARejectedToken() {
        final List<Map<String, String>> capturedLogs = new ArrayList<>();
        ComponentUtil.register(new SystemHelper(), "systemHelper"); // ApiResult reads the product version
        final FessApiAdminAction action = createAction(capturedLogs, OptionalThing.empty(), false);

        final ActionResponse response = action.godHandPrologue(new TestActionRuntime("/api/admin/labeltype/setting", "post$setting"));

        assertEquals(Integer.valueOf(401), ((JsonResponse<?>) response).getHttpStatus().get());
        assertEquals(1, capturedLogs.size());
        assertEquals("ACCESS_DENIED", capturedLogs.get(0).get("action"));
        assertEquals("-", capturedLogs.get(0).get("user"));
        assertEquals("/api/admin/labeltype/setting", capturedLogs.get(0).get("path"));
    }

    @Test
    public void test_hookBefore_answersNotFoundForAnActionThatNeedsThePluginsWhenThereAreNone() throws Exception {
        for (final String type : new String[] { "vanilla", "aws", "cloud" }) {
            ComponentUtil.register(new SystemHelper(), "systemHelper"); // ApiResult reads the product version
            final List<Map<String, String>> capturedLogs = new ArrayList<>();
            final FessApiAdminAction action = createEngineAction(capturedLogs, type, true);

            final ActionResponse response = action.hookBefore(new TestActionRuntime("/api/admin/dict/synonym/settings", "post$setting"));

            assertTrue(type, response instanceof JsonResponse);
            final JsonResponse<?> jsonResponse = (JsonResponse<?>) response;
            assertEquals(type, Integer.valueOf(404), jsonResponse.getHttpStatus().get());
            final Object apiResponse = read(ApiResult.class, "response", jsonResponse.getJsonResult());
            assertEquals(type, Status.FAILED.getId(), read(ApiResult.ApiResponse.class, "status", apiResponse));
            assertTrue(type, ((String) read(ApiResult.ApiErrorResponse.class, "message", apiResponse)).contains("CodeLibs plugins"));
            // the request is audited before it is turned away
            assertEquals(type, 1, capturedLogs.size());
            assertEquals(type, "/api/admin/dict/synonym/settings", capturedLogs.get(0).get("path"));
        }
    }

    @Test
    public void test_hookBefore_runsAnActionThatNeedsThePluginsWhenTheyAreAvailable() {
        for (final String type : new String[] { "default", "opensearch", "" }) {
            final List<Map<String, String>> capturedLogs = new ArrayList<>();
            final FessApiAdminAction action = createEngineAction(capturedLogs, type, true);

            final ActionResponse response = action.hookBefore(new TestActionRuntime("/api/admin/dict/synonym/settings", "post$setting"));

            assertTrue(type, response.isUndefined());
            assertEquals(type, 1, capturedLogs.size());
        }
    }

    @Test
    public void test_hookBefore_runsAnActionThatDoesNotNeedThePluginsOnAnyEngine() {
        for (final String type : new String[] { "default", "vanilla", "aws", "cloud" }) {
            final FessApiAdminAction action = createEngineAction(new ArrayList<>(), type, false);

            assertTrue(type, action.hookBefore(new TestActionRuntime("/api/admin/general", "post$setting")).isUndefined());
        }
    }

    @Test
    public void test_requiresEnginePlugins_isFalseByDefault() {
        assertFalse(createAction(new ArrayList<>(), OptionalThing.empty(), true).requiresEnginePlugins());
    }

    @Test
    public void test_godHandPrologue_rejectsADeniedTokenBeforeTheEnginePluginGuard() {
        // the guard is in hookBefore, after the token check: a caller without access gets the 401
        // of the prologue whatever the engine is
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        final FessApiAdminAction action = createEngineAction(new ArrayList<>(), "vanilla", true);

        final ActionResponse response = action.godHandPrologue(new TestActionRuntime("/api/admin/dict/synonym/settings", "post$setting"));

        assertEquals(Integer.valueOf(401), ((JsonResponse<?>) response).getHttpStatus().get());
    }

    /**
     * PagerCreator registers every *Pager as a session-scoped component, so an action that has one injected creates
     * an HTTP session when it is created, and an access token call answers with a JSESSIONID. An API action builds
     * the pager it needs for the call instead.
     */
    @Test
    public void test_noAdminApiActionHasASessionScopedPagerInjected() throws Exception {
        final Path root = Path.of("src/main/java");
        final Path dir = root.resolve("org/codelibs/fess/app/web/api/admin");
        assertTrue(Files.isDirectory(dir), dir.toAbsolutePath() + " must exist");

        final List<Path> sources;
        try (Stream<Path> files = Files.walk(dir)) {
            sources = files.filter(path -> path.getFileName().toString().endsWith("Action.java")).sorted().toList();
        }
        assertFalse(sources.isEmpty(), "no actions found in " + dir.toAbsolutePath());

        final List<String> violations = new ArrayList<>();
        for (final Path source : sources) {
            final String className = root.relativize(source).toString().replace(File.separatorChar, '.').replaceAll("\\.java$", "");
            for (Class<?> type = Class.forName(className); type != null && type != Object.class; type = type.getSuperclass()) {
                for (final Field field : type.getDeclaredFields()) {
                    if (field.getType().getSimpleName().endsWith(PagerCreator.SUFFIX)) {
                        violations.add(className + "#" + field.getName());
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), "a session-scoped pager is injected into " + violations);
    }

    private static Object read(final Class<?> owner, final String name, final Object target) throws Exception {
        final Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private FessApiAdminAction createEngineAction(final List<Map<String, String>> capturedLogs, final String type,
            final boolean requiresEnginePlugins) {
        final ActivityHelper spyActivityHelper = new ActivityHelper() {
            @Override
            public void access(final String user, final String path, final String execute) {
                final Map<String, String> log = new LinkedHashMap<>();
                log.put("path", path);
                log.put("execute", execute);
                capturedLogs.add(log);
            }

            @Override
            public void accessDenied(final String user, final String path) {
                // not under test here
            }
        };
        return new FessApiAdminAction() {
            {
                activityHelper = spyActivityHelper;
                viewHelper = new ViewHelper();
                fessConfig = new FessConfig.SimpleImpl() {
                    private static final long serialVersionUID = 1L;

                    @Override
                    public String getSearchEngineType() {
                        return type;
                    }
                };
            }

            @Override
            protected boolean isAccessAllowed() {
                return false;
            }

            @Override
            protected boolean requiresEnginePlugins() {
                return requiresEnginePlugins;
            }

            @Override
            protected OptionalThing<FessUserBean> getUserBean() {
                return OptionalThing.empty();
            }

            @Override
            protected String getMessage(final VaMessenger<FessMessages> validationMessagesLambda) {
                return "unauthorized";
            }
        };
    }

    private FessApiAdminAction createAction(final List<Map<String, String>> capturedLogs, final OptionalThing<FessUserBean> userBean,
            final boolean accessAllowed) {
        return createAction(capturedLogs, userBean, accessAllowed, OptionalThing.empty());
    }

    private FessApiAdminAction createAction(final List<Map<String, String>> capturedLogs, final OptionalThing<FessUserBean> userBean,
            final boolean accessAllowed, final OptionalThing<String> tokenName) {
        final ActivityHelper spyActivityHelper = new ActivityHelper() {
            @Override
            public void access(final String user, final String path, final String execute) {
                final Map<String, String> log = new LinkedHashMap<>();
                log.put("user", user);
                log.put("path", path);
                log.put("execute", execute);
                capturedLogs.add(log);
            }

            @Override
            public void accessDenied(final String user, final String path) {
                final Map<String, String> log = new LinkedHashMap<>();
                log.put("action", "ACCESS_DENIED");
                log.put("user", user);
                log.put("path", path);
                capturedLogs.add(log);
            }
        };
        return new FessApiAdminAction() {
            {
                activityHelper = spyActivityHelper;
                viewHelper = new ViewHelper();
                accessTokenService = new AccessTokenService() {
                    @Override
                    public OptionalThing<String> getTokenName(final HttpServletRequest request) {
                        return tokenName;
                    }
                };
            }

            @Override
            protected boolean isAccessAllowed() {
                return accessAllowed;
            }

            @Override
            protected OptionalThing<FessUserBean> getUserBean() {
                return userBean;
            }

            @Override
            protected String getMessage(final VaMessenger<FessMessages> validationMessagesLambda) {
                return "unauthorized";
            }
        };
    }

    static class TestActionRuntime extends ActionRuntime {

        private final Method executeMethod;

        TestActionRuntime(final String requestPath, final String executeName) {
            super(requestPath, null, null);
            try {
                executeMethod = DummyAction.class.getMethod(executeName);
            } catch (final NoSuchMethodException e) {
                throw new IllegalArgumentException(executeName, e);
            }
        }

        @Override
        public Method getExecuteMethod() {
            return executeMethod;
        }
    }

    public static class DummyAction {
        public void post$setting() {
        }

        public void put$setting() {
        }

        public void delete$setting() {
        }

        public void get$settings() {
        }
    }

    static class TestUser implements FessUser {

        private static final long serialVersionUID = 1L;

        private final String name;

        TestUser(final String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String[] getRoleNames() {
            return new String[0];
        }

        @Override
        public String[] getGroupNames() {
            return new String[0];
        }

        @Override
        public String[] getPermissions() {
            return new String[0];
        }
    }

    @Test
    public void test_hookBefore_refusesAChangeWhileTheSettingsAreReadOnly() throws Exception {
        ComponentUtil.register(new SystemHelper(), "systemHelper"); // ApiResult reads the product version
        registerReadOnly(true);
        final FessApiAdminAction action = createAction(new ArrayList<>(), OptionalThing.empty(), true);

        for (final String execute : new String[] { "post$setting", "put$setting", "delete$setting" }) {
            final ActionResponse response = action.hookBefore(new TestActionRuntime("/api/admin/labeltype/setting", execute));

            assertTrue(execute, response instanceof JsonResponse);
            assertEquals(execute, Integer.valueOf(503), ((JsonResponse<?>) response).getHttpStatus().get());
        }
        assertTrue(action.hookBefore(new TestActionRuntime("/api/admin/labeltype/settings", "get$settings")).isUndefined());
    }

    @Test
    public void test_hookBefore_acceptsAChangeWhileTheSettingsAreWritable() {
        final FessApiAdminAction action = createAction(new ArrayList<>(), OptionalThing.empty(), true);

        assertTrue(action.hookBefore(new TestActionRuntime("/api/admin/labeltype/setting", "post$setting")).isUndefined());
    }

    private static void registerReadOnly(final boolean readOnly) {
        ComponentUtil.register(new MaintenanceHelper() {
            @Override
            public boolean isReadOnly() {
                return readOnly;
            }
        }, MaintenanceHelper.class.getCanonicalName());
    }
}
