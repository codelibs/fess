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
package org.codelibs.fess.app.web.admin.general;

import java.lang.reflect.Method;
import org.lastaflute.web.ruts.process.populate.FormSimpleTextParameterMeta;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.response.pushed.PushedFormOption;
import org.lastaflute.web.ruts.process.populate.FormSimpleTextParameterFilter;
import org.codelibs.fess.mylasta.direction.sponsor.FessActionAdjustmentProvider;
import java.util.stream.Collectors;
import java.util.HashMap;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.function.UnaryOperator;

import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.misc.DynamicProperties;
import org.codelibs.fess.Constants;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.ldap.LdapManager;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.ConfigEnvUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

public class AdminGeneralActionTest extends UnitFessTestCase {

    /**
     * updateConfig writes every general setting to the shared system properties, so this test
     * needs its own container to keep those values from leaking into other test classes.
     *
     * @return true to create the container for each test
     */
    @Override
    protected boolean isUseOneTimeContainer() {
        return true;
    }

    @Override
    public void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.register(new LdapManager(), "ldapManager");
        // updateConfig re-reads app values, which are unrelated to the stored properties under
        // test and pull in further components.
        ComponentUtil.register(new SystemHelper() {
            @Override
            public void updateSystemProperties() {
                // nothing
            }
        }, "systemHelper");
    }

    @Test
    public void test_isLlmUsed_byEitherFeature() {
        for (final boolean chat : new boolean[] { true, false }) {
            for (final boolean summary : new boolean[] { true, false }) {
                final FessConfig config = new FessConfig.SimpleImpl() {
                    private static final long serialVersionUID = 1L;

                    @Override
                    public boolean isRagChatEnabled() {
                        return chat;
                    }

                    @Override
                    public boolean isRagSummaryEnabled() {
                        return summary;
                    }
                };
                assertTrue((chat || summary) == AdminGeneralAction.isLlmUsed(config), "chat=" + chat + ", summary=" + summary);
            }
        }
    }

    @Test
    public void test_updateConfig_resultCollapsed_pluginless_keepsStoredMinhashWhenAbsent() {
        for (final String type : new String[] { Constants.FESEN_TYPE_CLOUD, Constants.FESEN_TYPE_VANILLA, Constants.FESEN_TYPE_AWS }) {
            assertResultCollapsedAfterUpdate(type, "minhash", null, "minhash");
        }
    }

    @Test
    public void test_updateConfig_resultCollapsed_pluginless_keepsStoredMinhashWhenNone() {
        // the none that the form shows for a stored minhash, which the engine cannot apply
        assertResultCollapsedAfterUpdate(Constants.FESEN_TYPE_VANILLA, "minhash", "none", "minhash");
        assertResultCollapsedAfterUpdate(Constants.FESEN_TYPE_CLOUD, Constants.TRUE, Constants.FALSE, Constants.TRUE);
    }

    @Test
    public void test_updateConfig_resultCollapsed_pluginless_doesNotStoreMinhash() {
        assertResultCollapsedAfterUpdate(Constants.FESEN_TYPE_VANILLA, "host", "minhash", "host");
        assertResultCollapsedAfterUpdate(Constants.FESEN_TYPE_AWS, "none", Constants.TRUE, "none");
    }

    @Test
    public void test_updateConfig_resultCollapsed_pluginless_appliesHost() {
        assertResultCollapsedAfterUpdate(Constants.FESEN_TYPE_VANILLA, "none", "host", "host");
        assertResultCollapsedAfterUpdate(Constants.FESEN_TYPE_CLOUD, "minhash", "host", "host");
        assertResultCollapsedAfterUpdate(Constants.FESEN_TYPE_AWS, "host", "none", "none");
    }

    @Test
    public void test_updateConfig_resultCollapsed_default_appliesTheSubmittedType() {
        for (final String type : new String[] { "default", "opensearch", "unknown" }) {
            assertResultCollapsedAfterUpdate(type, "none", "minhash", "minhash");
            assertResultCollapsedAfterUpdate(type, "minhash", "host", "host");
            assertResultCollapsedAfterUpdate(type, "host", "none", "none");
        }
    }

    @Test
    public void test_updateConfig_resultCollapsed_default_readsTheSwitchItReplaced() {
        assertResultCollapsedAfterUpdate("default", "none", Constants.TRUE, "minhash");
        assertResultCollapsedAfterUpdate("default", "host", Constants.FALSE, "none");
        // an unchecked switch was not submitted at all
        assertResultCollapsedAfterUpdate("default", "minhash", null, "none");
    }

    @Test
    public void test_updateForm_resultCollapsed_showsTheTypeThatApplies() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        try {
            ComponentUtil.getSystemProperties().setProperty(Constants.RESULT_COLLAPSED_PROPERTY, Constants.TRUE);
            final EditForm form = new EditForm();
            AdminGeneralAction.updateForm(fessConfig, form);
            assertEquals("minhash", form.resultCollapsed);

            ComponentUtil.getSystemProperties().setProperty(Constants.RESULT_COLLAPSED_PROPERTY, "host");
            AdminGeneralAction.updateForm(fessConfig, form);
            assertEquals("host", form.resultCollapsed);

            // a type that is not offered any more reads as none
            ComponentUtil.getSystemProperties().setProperty(Constants.RESULT_COLLAPSED_PROPERTY, "site");
            AdminGeneralAction.updateForm(fessConfig, form);
            assertEquals("none", form.resultCollapsed);
        } finally {
            ComponentUtil.getSystemProperties().remove(Constants.RESULT_COLLAPSED_PROPERTY);
        }
    }

    @Test
    public void test_editForm_resultCollapsed_acceptsOnlyTheTypesAndTheSwitch() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            final Validator validator = factory.getValidator();
            for (final String value : new String[] { "", "none", "minhash", "host", "HOST", "true", "false", "on" }) {
                assertTrue(value, validator.validateValue(EditForm.class, "resultCollapsed", value).isEmpty());
            }
            for (final String value : new String[] { "site", "path" }) {
                assertFalse(value, validator.validateValue(EditForm.class, "resultCollapsed", value).isEmpty());
            }
        }
    }

    private static final String SLACK_URL = "https://slack.example.test/hook/slack-path";
    private static final String GOOGLE_CHAT_URL = "https://chat.example.test/hook?key=chat-query";

    @Test
    public void test_asIndexHtml_webhookUrls_maskedForViewer() throws Exception {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        fessConfig.setSlackWebhookUrls(SLACK_URL);
        fessConfig.setGoogleChatWebhookUrls(GOOGLE_CHAT_URL);

        final EditForm form = renderIndexForm(false);

        assertEquals("**********", form.slackWebhookUrls);
        assertEquals("**********", form.googleChatWebhookUrls);
    }

    @Test
    public void test_asIndexHtml_webhookUrls_blankStaysBlankForViewer() throws Exception {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        fessConfig.setSlackWebhookUrls(StringUtil.EMPTY);
        fessConfig.setGoogleChatWebhookUrls(StringUtil.EMPTY);

        final EditForm form = renderIndexForm(false);

        assertEquals("", form.slackWebhookUrls);
        assertEquals("", form.googleChatWebhookUrls);
    }

    @Test
    public void test_asIndexHtml_webhookUrls_shownToEditor() throws Exception {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        fessConfig.setSlackWebhookUrls(SLACK_URL);
        fessConfig.setGoogleChatWebhookUrls(GOOGLE_CHAT_URL);

        final EditForm form = renderIndexForm(true);

        assertEquals(SLACK_URL, form.slackWebhookUrls);
        assertEquals(GOOGLE_CHAT_URL, form.googleChatWebhookUrls);
    }

    @SuppressWarnings("unchecked")
    @Test
    public void test_asIndexHtml_appValue_secretValuesMaskedForViewer() throws Exception {
        ComponentUtil.getFessConfig().setAppValue("http.proxyPassword=pw1\nfoo.token=tk1\nfoo.mode=fast");

        assertEquals("http.proxyPassword=XXXXXXXX\nfoo.token=XXXXXXXX\nfoo.mode=fast", renderIndexForm(false).appValue);
    }

    @Test
    public void test_asIndexHtml_appValue_shownToEditor() throws Exception {
        final String appValue = "http.proxyPassword=pw1\nfoo.mode=fast";
        ComponentUtil.getFessConfig().setAppValue(appValue);

        assertEquals(appValue, renderIndexForm(true).appValue);
    }

    private EditForm renderIndexForm(final boolean editable) throws Exception {
        suppressBindingOf(org.codelibs.fess.app.web.base.login.FessLoginAssist.class);
        final AdminGeneralAction action = new AdminGeneralAction() {
            @Override
            protected boolean isEditable() {
                return editable;
            }
        };
        inject(action);
        final HtmlResponse response = action.asIndexHtml();
        final PushedFormOption<EditForm> option = (PushedFormOption<EditForm>) response.getPushedFormInfo().get().getFormOption().get();
        final EditForm form = new EditForm();
        option.getFormSetupper().accept(form);
        return form;
    }

    @Test
    public void test_updateForm_ldapPasswordStoredWithAnotherCipherKey() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        // a stored value the current app.cipher.key cannot read, as after the key was changed or lost
        ComponentUtil.getSystemProperties()
                .setProperty(Constants.LDAP_ADMIN_SECURITY_CREDENTIALS, Constants.CIPHER_PREFIX + "00000000000000000000000000000000");

        // the screen and the admin API still open, so that the password can be entered again
        final EditForm form = createEditForm();
        AdminGeneralAction.updateForm(fessConfig, form);
        assertEquals("**********", form.ldapAdminSecurityCredentials);

        // saving the mask keeps the stored value
        AdminGeneralAction.updateConfig(fessConfig, form);
        assertEquals(Constants.CIPHER_PREFIX + "00000000000000000000000000000000",
                ComponentUtil.getSystemProperties().getProperty(Constants.LDAP_ADMIN_SECURITY_CREDENTIALS));

        // entering the password again replaces it with a value the current key reads
        form.ldapAdminSecurityCredentials = "entered-again";
        AdminGeneralAction.updateConfig(fessConfig, form);
        assertEquals("entered-again", fessConfig.getLdapAdminSecurityCredentials());
    }

    @Test
    public void test_updateConfig_spnegoAllowedRealms_roundTrip() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();

        final EditForm form = createEditForm();
        form.spnegoAllowedRealms = "TRUSTED.EXAMPLE,PARTNER.EXAMPLE";
        AdminGeneralAction.updateConfig(fessConfig, form);
        assertEquals("TRUSTED.EXAMPLE,PARTNER.EXAMPLE", ComponentUtil.getSystemProperties().getProperty("spnego.allowed.realms"));

        // The value must come back into the form, otherwise the next save would silently clear it.
        final EditForm reloaded = new EditForm();
        AdminGeneralAction.updateForm(fessConfig, reloaded);
        assertEquals("TRUSTED.EXAMPLE,PARTNER.EXAMPLE", reloaded.spnegoAllowedRealms);
    }

    @Test
    public void test_updateConfig_ragChatSettings_roundTripNormalized() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        try {
            final EditForm form = createEditForm();
            form.ragChatPermissions = " {role}rag-user , {group}sales,,{role}rag-user ";
            form.ragChatLabels = "public, faq ,";
            AdminGeneralAction.updateConfig(fessConfig, form);
            assertEquals("{role}rag-user,{group}sales", ComponentUtil.getSystemProperties().getProperty(Constants.RAG_CHAT_PERMISSIONS));
            assertEquals("public,faq", ComponentUtil.getSystemProperties().getProperty(Constants.RAG_CHAT_LABELS));
            assertEquals(java.util.List.of("public", "faq"), fessConfig.getRagChatLabelValueList());

            final EditForm reloaded = new EditForm();
            AdminGeneralAction.updateForm(fessConfig, reloaded);
            assertEquals("{role}rag-user,{group}sales", reloaded.ragChatPermissions);
            assertEquals("public,faq", reloaded.ragChatLabels);

            // An empty value lifts the restriction.
            reloaded.ragChatLabels = "";
            AdminGeneralAction.updateConfig(fessConfig, reloaded);
            assertEquals("", ComponentUtil.getSystemProperties().getProperty(Constants.RAG_CHAT_LABELS));
            assertTrue(fessConfig.getRagChatLabelValueList().isEmpty());
        } finally {
            fessConfig.setRagChatPermissions("");
            fessConfig.setRagChatLabels("");
        }
    }

    @Test
    public void test_updateConfig_ragChatSettings_keptWhenAbsent() {
        // The RAG section is not rendered while RAG chat is off, so the fields arrive as null
        // (and the admin API may omit them); the stored restriction must survive the save.
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        try {
            fessConfig.setRagChatPermissions("{role}rag-user");
            fessConfig.setRagChatLabels("public");
            final EditForm form = createEditForm();
            form.ragChatPermissions = null;
            form.ragChatLabels = null;
            AdminGeneralAction.updateConfig(fessConfig, form);
            assertEquals("{role}rag-user", fessConfig.getRagChatPermissions());
            assertEquals("public", fessConfig.getRagChatLabels());
        } finally {
            fessConfig.setRagChatPermissions("");
            fessConfig.setRagChatLabels("");
        }
    }

    @Test
    public void test_submittedValue() {
        // submitted empty: cleared
        assertEquals("", AdminGeneralAction.submittedValue(null, ""));
        // not on the screen: kept
        assertNull(AdminGeneralAction.submittedValue(null, null));
        assertEquals("{role}a", AdminGeneralAction.submittedValue("{role}a", "{role}a"));
    }

    @Test
    public void test_updateConfig_valueFromEnvironmentIsNotStored() throws Exception {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final DynamicProperties systemProperties = ComponentUtil.getSystemProperties();
        try {
            setEnv(Map.of(ConfigEnvUtil.toEnvName(Constants.SYSTEM_PROP_PREFIX, Constants.CRAWLING_USER_AGENT_PROPERTY), "EnvAgent/1.0",
                    ConfigEnvUtil.toEnvName(Constants.SYSTEM_PROP_PREFIX, Constants.LOGIN_REQUIRED_PROPERTY), "TRUE",
                    ConfigEnvUtil.toEnvName(Constants.SYSTEM_PROP_PREFIX, Constants.DAY_FOR_CLEANUP_PROPERTY), "05"));
            assertNull(systemProperties.getProperty(Constants.CRAWLING_USER_AGENT_PROPERTY));

            // The screen and the API show the effective value and send it back unchanged.
            final EditForm form = new EditForm();
            AdminGeneralAction.updateForm(fessConfig, form);
            assertEquals("EnvAgent/1.0", form.crawlingUserAgent);
            assertEquals(Constants.TRUE, form.loginRequired);
            assertEquals(Integer.valueOf(5), form.dayForCleanup);
            AdminGeneralAction.updateConfig(fessConfig, form);
            assertNull(systemProperties.getProperty(Constants.CRAWLING_USER_AGENT_PROPERTY));
            assertNull(systemProperties.getProperty(Constants.LOGIN_REQUIRED_PROPERTY));
            assertNull(systemProperties.getProperty(Constants.DAY_FOR_CLEANUP_PROPERTY));

            // So a later change of the variable takes effect.
            setEnv(Map.of(ConfigEnvUtil.toEnvName(Constants.SYSTEM_PROP_PREFIX, Constants.CRAWLING_USER_AGENT_PROPERTY), "EnvAgent/2.0"));
            assertEquals("EnvAgent/2.0", fessConfig.getUserAgentName());
            assertFalse(fessConfig.isLoginRequired());

            // A different value is stored, and a stored value wins over the variable.
            form.crawlingUserAgent = "AdminAgent/1.0";
            AdminGeneralAction.updateConfig(fessConfig, form);
            assertEquals("AdminAgent/1.0", systemProperties.getProperty(Constants.CRAWLING_USER_AGENT_PROPERTY));
            assertEquals("AdminAgent/1.0", fessConfig.getUserAgentName());
        } finally {
            setEnv(null);
            systemProperties.remove(Constants.CRAWLING_USER_AGENT_PROPERTY);
            systemProperties.remove(Constants.LOGIN_REQUIRED_PROPERTY);
            systemProperties.remove(Constants.DAY_FOR_CLEANUP_PROPERTY);
        }
    }

    @Test
    public void test_updateConfig_textFromEnvironmentIsNotStoredWhenSentBackByTheScreen() throws Exception {
        // The form mapping trims a text field and turns CRLF and CR into LF, so the screen does not send back the
        // very text of a variable that ends with a line break, holds CRLF or has outer blanks.
        final Map<String, String> values = Map.of(//
                "saml.idp.x509cert", "-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----\n", //
                "saml.idp.entityid", " https://idp.example.com/metadata", //
                "saml.sp.entityid", "https://sp.example.com\t", //
                Constants.APP_VALUE_PROPERTY, "a=1\r\nb=2", //
                Constants.NOTIFICATION_LOGIN, "first\rsecond\r\n", //
                Constants.SLACK_WEBHOOK_URLS_PROPERTY, "https://hooks.example.com/a\n");
        assertKeptOutOfSystemProperties(values);
    }

    @Test
    public void test_updateConfig_textFromOptionIsNotStoredWhenSentBackByTheScreen() throws Exception {
        final String option = Constants.SYSTEM_PROP_PREFIX + "saml.idp.x509cert";
        System.setProperty(option, "-----BEGIN CERTIFICATE-----\r\nAAAA\r\n-----END CERTIFICATE-----\r\n");
        try {
            final FessConfig fessConfig = ComponentUtil.getFessConfig();
            final EditForm form = new EditForm();
            AdminGeneralAction.updateForm(fessConfig, form);
            submitAsScreen(form);
            AdminGeneralAction.updateConfig(fessConfig, form);
            assertNull(ComponentUtil.getSystemProperties().getProperty("saml.idp.x509cert"));
        } finally {
            System.clearProperty(option);
            ComponentUtil.getSystemProperties().remove("saml.idp.x509cert");
        }
    }

    @Test
    public void test_updateConfig_booleanFromEnvironmentIsNotStored() throws Exception {
        assertKeptOutOfSystemProperties(Map.of(//
                "spnego.allow.basic", "TRUE", //
                "spnego.allow.unsecure.basic", "False", //
                "spnego.prompt.ntlm", "FALSE", //
                "spnego.allow.localhost", "True", //
                "spnego.allow.delegation", "no", //
                "entraid.use.ds", "TRUE"));
    }

    @Test
    public void test_updateConfig_reformattedValueFromEnvironmentIsNotStored() throws Exception {
        assertKeptOutOfSystemProperties(Map.of(//
                Constants.THEME_SETTINGS_PROPERTY, "a = 1\r\n\r\nb=2\r\n", //
                Constants.RAG_CHAT_PERMISSIONS, "{role}a, {role}b\n", //
                Constants.RAG_CHAT_LABELS, " one,,two "));
    }

    @Test
    public void test_updateConfig_editedValueIsStoredOverEnvironment() throws Exception {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final DynamicProperties systemProperties = ComponentUtil.getSystemProperties();
        final String[] keys = { "saml.idp.x509cert", "saml.idp.entityid", Constants.THEME_SETTINGS_PROPERTY, Constants.RAG_CHAT_PERMISSIONS,
                "spnego.allow.basic" };
        try {
            setEnv(toEnv(Map.of("saml.idp.x509cert", "AAAA\n", "saml.idp.entityid", "https://idp.example.com\n",
                    Constants.THEME_SETTINGS_PROPERTY, "a=1\n", Constants.RAG_CHAT_PERMISSIONS, "{role}a, {role}b", "spnego.allow.basic",
                    "TRUE")));
            final EditForm form = new EditForm();
            AdminGeneralAction.updateForm(fessConfig, form);
            form.samlIdpX509cert = "BBBB";
            form.samlIdpEntityid = "";
            form.themeSettings = "a=2";
            form.ragChatPermissions = "{role}a";
            form.spnegoAllowBasic = Constants.FALSE;
            submitAsScreen(form);
            AdminGeneralAction.updateConfig(fessConfig, form);
            assertEquals("BBBB", systemProperties.getProperty("saml.idp.x509cert"));
            assertEquals("", systemProperties.getProperty("saml.idp.entityid"));
            assertEquals("a=2", systemProperties.getProperty(Constants.THEME_SETTINGS_PROPERTY));
            assertEquals("{role}a", systemProperties.getProperty(Constants.RAG_CHAT_PERMISSIONS));
            assertEquals(Constants.FALSE, systemProperties.getProperty("spnego.allow.basic"));

            // A key that is already stored is written as it is sent, even when it becomes the text of the variable.
            form.samlIdpX509cert = "AAAA";
            AdminGeneralAction.updateConfig(fessConfig, form);
            assertEquals("AAAA", systemProperties.getProperty("saml.idp.x509cert"));
        } finally {
            setEnv(null);
            for (final String key : keys) {
                systemProperties.remove(key);
            }
        }
    }

    @Test
    public void test_updateConfig_typedSecretIsStoredOverEnvironmentWithOuterBlanks() throws Exception {
        // A secret is never shown, so what arrives was typed: retyping it without the stray line break must be kept.
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final DynamicProperties systemProperties = ComponentUtil.getSystemProperties();
        final String[] keys = { "oic.client.id", "oic.client.secret", "entraid.client.secret", "spnego.preauth.password",
                Constants.STORAGE_ACCESS_KEY, Constants.STORAGE_SECRET_KEY };
        try {
            final Map<String, String> values = new HashMap<>();
            for (final String key : keys) {
                values.put(key, "typed\n");
            }
            setEnv(toEnv(values));
            final EditForm form = new EditForm();
            AdminGeneralAction.updateForm(fessConfig, form);
            form.oicClientId = "typed";
            form.oicClientSecret = "typed";
            form.entraidClientSecret = "typed";
            form.spnegoPreauthPassword = "typed";
            form.storageAccessKey = "typed";
            form.storageSecretKey = "typed";
            AdminGeneralAction.updateConfig(fessConfig, form);
            for (final String key : keys) {
                assertEquals(key, "typed", systemProperties.getProperty(key));
            }
        } finally {
            setEnv(null);
            for (final String key : keys) {
                systemProperties.remove(key);
            }
        }
    }

    @Test
    public void test_updateConfig_choiceIsStoredOverEnvironmentWithOuterBlanks() throws Exception {
        // A value with a line break matches no choice of a list and is not read as the number or flag it looks like,
        // so choosing it on the screen is an edit.
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final DynamicProperties systemProperties = ComponentUtil.getSystemProperties();
        final Map<String, String> values = Map.of(Constants.SSO_TYPE_PROPERTY, "saml", Constants.STORAGE_TYPE, "s3", Constants.RAG_LLM_NAME,
                "openai", "entraid.response.mode", "form_post", Constants.LOG_NOTIFICATION_LEVEL_PROPERTY, "WARN",
                Constants.LOGIN_REQUIRED_PROPERTY, "true", Constants.DAY_FOR_CLEANUP_PROPERTY, "30");
        try {
            setEnv(toEnv(values.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue() + "\n"))));
            final EditForm form = createEditForm();
            form.ssoType = "saml";
            form.storageType = "s3";
            form.entraidResponseMode = "form_post";
            form.logNotificationLevel = "WARN";
            form.loginRequired = Constants.TRUE;
            form.dayForCleanup = 30;
            AdminGeneralAction.updateConfig(fessConfig, form);
            fessConfig.setRagLlmName("openai");
            for (final Map.Entry<String, String> entry : values.entrySet()) {
                assertEquals(entry.getKey(), entry.getValue(), systemProperties.getProperty(entry.getKey()));
            }
        } finally {
            setEnv(null);
            for (final String key : values.keySet()) {
                systemProperties.remove(key);
            }
        }
    }

    private void assertKeptOutOfSystemProperties(final Map<String, String> values) throws Exception {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final DynamicProperties systemProperties = ComponentUtil.getSystemProperties();
        try {
            setEnv(toEnv(values));
            // the screen
            final EditForm form = new EditForm();
            AdminGeneralAction.updateForm(fessConfig, form);
            submitAsScreen(form);
            AdminGeneralAction.updateConfig(fessConfig, form);
            for (final String key : values.keySet()) {
                assertNull(systemProperties.getProperty(key), key);
            }
            // the admin API, which sends the shown text back as it is
            final EditForm body = new EditForm();
            AdminGeneralAction.updateForm(fessConfig, body);
            AdminGeneralAction.updateConfig(fessConfig, body);
            for (final String key : values.keySet()) {
                assertNull(systemProperties.getProperty(key), key);
            }
        } finally {
            setEnv(null);
            for (final String key : values.keySet()) {
                systemProperties.remove(key);
            }
        }
    }

    // What a browser and the form mapping of Fess do to the shown values: a text area is sent with CRLF line breaks.
    private static void submitAsScreen(final EditForm form) throws Exception {
        final FormSimpleTextParameterFilter filter =
                new FessActionAdjustmentProvider(ComponentUtil.getFessConfig()).adjustFormMapping().getSimpleTextParameterFilter().get();
        for (final Field field : EditForm.class.getFields()) {
            if (field.getType() == String.class && field.get(form) != null) {
                final String sent = ((String) field.get(form)).replace("\r\n", "\n").replace('\r', '\n').replace("\n", "\r\n");
                field.set(form, filter.filter(sent, new FormSimpleTextParameterMeta(field.getName(), String.class)));
            }
        }
    }

    private static Map<String, String> toEnv(final Map<String, String> values) {
        return values.entrySet()
                .stream()
                .collect(Collectors.toMap(e -> ConfigEnvUtil.toEnvName(Constants.SYSTEM_PROP_PREFIX, e.getKey()), Map.Entry::getValue));
    }

    private static void setEnv(final Map<String, String> env) throws Exception {
        final Method method = ConfigEnvUtil.class.getDeclaredMethod("setEnvReader", UnaryOperator.class);
        method.setAccessible(true);
        method.invoke(null, env != null ? (UnaryOperator<String>) env::get : null);
    }

    @Test
    public void test_normalizeCommaSeparatedValue() {
        assertEquals("", AdminGeneralAction.normalizeCommaSeparatedValue(""));
        assertEquals("", AdminGeneralAction.normalizeCommaSeparatedValue(" , ,"));
        assertEquals("a,b", AdminGeneralAction.normalizeCommaSeparatedValue(" a ,b,a,"));
    }

    @Test
    public void test_updateConfig_spnegoPreauthPassword_canBeCleared() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();

        final EditForm form = createEditForm();
        form.spnegoPreauthPassword = "secret";
        AdminGeneralAction.updateConfig(fessConfig, form);
        assertEquals("secret", ComponentUtil.getSystemProperties().getProperty("spnego.preauth.password"));

        // Clearing the field must remove the key. The SPNEGO library only uses a keytab when both
        // the pre-authentication user name and password are empty, so a password that cannot be
        // cleared leaves a keytab configuration unreachable from this screen.
        form.spnegoPreauthPassword = null;
        AdminGeneralAction.updateConfig(fessConfig, form);
        assertNull(ComponentUtil.getSystemProperties().getProperty("spnego.preauth.password"));

        // An empty string reaches updateConfig through the API, which does not map "" to null.
        form.spnegoPreauthPassword = "secret";
        AdminGeneralAction.updateConfig(fessConfig, form);
        form.spnegoPreauthPassword = "";
        AdminGeneralAction.updateConfig(fessConfig, form);
        assertNull(ComponentUtil.getSystemProperties().getProperty("spnego.preauth.password"));
    }

    @Test
    public void test_updateConfig_spnegoPreauthPassword_maskKeepsStoredValue() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();

        final EditForm form = createEditForm();
        form.spnegoPreauthPassword = "secret";
        AdminGeneralAction.updateConfig(fessConfig, form);

        // updateForm renders a mask instead of the stored password, and submitting it back must
        // leave the stored value alone rather than overwrite it with the mask.
        final EditForm reloaded = createEditForm();
        AdminGeneralAction.updateForm(fessConfig, reloaded);
        AdminGeneralAction.updateConfig(fessConfig, reloaded);
        assertEquals("secret", ComponentUtil.getSystemProperties().getProperty("spnego.preauth.password"));
    }

    @Test
    public void test_updateForm_legacyEntraIdSettingsSurviveAnUpdate() {
        // A deployment configured only through the legacy aad.* keys still works: both
        // EntraIdAuthenticator and FessProp fall back to them and no migration exists. updateForm
        // read only the entraid.* keys, so it rendered the shipped defaults for the four settings
        // that have a non-empty one, and updateConfig then wrote those defaults to the entraid.*
        // keys -- which every getter prefers. Opening this screen for an unrelated change and
        // pressing Update therefore moved a sovereign-cloud tenant onto the commercial cloud,
        // reset a tuned state TTL, put the permission field back to mail and re-enabled domain
        // services, all without a log line.
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        fessConfig.setSystemProperty("aad.authority", "https://login.microsoftonline.us/");
        fessConfig.setSystemProperty("aad.state.ttl", "600");
        fessConfig.setSystemProperty("aad.permission.fields", "userPrincipalName");
        fessConfig.setSystemProperty("aad.use.ds", Constants.FALSE);
        fessConfig.setSystemProperty("aad.tenant", "legacy-tenant");
        fessConfig.setSystemProperty("aad.client.id", "legacy-client-id");
        fessConfig.setSystemProperty("aad.client.secret", "legacy-client-secret");

        final EditForm form = createEditForm();
        AdminGeneralAction.updateForm(fessConfig, form);

        // The screen must show what is actually in effect, not the shipped default.
        assertEquals("https://login.microsoftonline.us/", form.entraidAuthority);
        assertEquals("600", form.entraidStateTtl);
        assertEquals("userPrincipalName", form.entraidPermissionFields);
        assertEquals(Constants.FALSE, form.entraidUseDs);
        assertEquals("legacy-tenant", form.entraidTenant);
        // A legacy-only deployment does have credentials; an empty box would say otherwise.
        assertTrue("entraidClientId was rendered empty", StringUtil.isNotBlank(form.entraidClientId));
        assertTrue("entraidClientSecret was rendered empty", StringUtil.isNotBlank(form.entraidClientSecret));

        AdminGeneralAction.updateConfig(fessConfig, form);

        // Saving is now a migration of the legacy values into the new keys, not a clobber.
        assertEquals("https://login.microsoftonline.us/", ComponentUtil.getSystemProperties().getProperty("entraid.authority"));
        assertEquals("600", ComponentUtil.getSystemProperties().getProperty("entraid.state.ttl"));
        assertEquals("userPrincipalName", ComponentUtil.getSystemProperties().getProperty("entraid.permission.fields"));
        assertEquals(Constants.FALSE, ComponentUtil.getSystemProperties().getProperty("entraid.use.ds"));

        // What the consumers see is unchanged by the round trip.
        assertEquals("userPrincipalName", fessConfig.getEntraIdPermissionFields()[0]);
        assertFalse(fessConfig.isEntraIdUseDomainServices());

        // The masked credential fields go back as the mask, which updateConfig skips, so the
        // legacy secrets stay where they are instead of being replaced by "**********".
        assertEquals("legacy-client-id", ComponentUtil.getSystemProperties().getProperty("aad.client.id"));
        assertEquals("legacy-client-secret", ComponentUtil.getSystemProperties().getProperty("aad.client.secret"));
        assertNull(ComponentUtil.getSystemProperties().getProperty("entraid.client.id"));
        assertNull(ComponentUtil.getSystemProperties().getProperty("entraid.client.secret"));
    }

    @Test
    public void test_updateForm_entraidResponseMode() {
        // 15.7 always asked for form_post; 15.8 made the mode configurable and defaults it to
        // query. A deployment that relies on form_post -- the mode that keeps the authorization
        // code out of the callback URL, and therefore out of browser history and any front-end
        // proxy log -- has to be able to select it on this screen, and a legacy aad.response.mode
        // has to survive a save the same way the other Entra ID settings do.
        final FessConfig fessConfig = ComponentUtil.getFessConfig();

        // Nothing configured: the screen must show what EntraIdAuthenticator.getResponseMode()
        // actually uses, not an empty box.
        final EditForm form = createEditForm();
        AdminGeneralAction.updateForm(fessConfig, form);
        assertEquals("query", form.entraidResponseMode);

        // Legacy key only: the screen shows it, and saving migrates it into the new key instead
        // of writing the default over a working form_post deployment.
        fessConfig.setSystemProperty("aad.response.mode", "form_post");
        final EditForm legacyForm = createEditForm();
        AdminGeneralAction.updateForm(fessConfig, legacyForm);
        assertEquals("form_post", legacyForm.entraidResponseMode);

        AdminGeneralAction.updateConfig(fessConfig, legacyForm);
        assertEquals("form_post", ComponentUtil.getSystemProperties().getProperty("entraid.response.mode"));

        // The new key wins over the legacy one, as it does in getResponseMode().
        fessConfig.setSystemProperty("entraid.response.mode", "query");
        final EditForm reloaded = createEditForm();
        AdminGeneralAction.updateForm(fessConfig, reloaded);
        assertEquals("query", reloaded.entraidResponseMode);
    }

    @Test
    public void test_isSpnegoNtlmPromptUnsupported_spnego_rejectsNtlmPromptWithoutBasic() {
        // The library requires Basic auth to be available before it can downgrade an NTLM token.
        assertTrue(AdminGeneralAction.isSpnegoNtlmPromptUnsupported(createSpnegoForm("spnego", Constants.FALSE, Constants.TRUE)));
    }

    @Test
    public void test_isSpnegoNtlmPromptUnsupported_spnego_allowsNtlmPromptWithBasic() {
        assertFalse(AdminGeneralAction.isSpnegoNtlmPromptUnsupported(createSpnegoForm("spnego", Constants.TRUE, Constants.TRUE)));
    }

    @Test
    public void test_isSpnegoNtlmPromptUnsupported_spnego_allowsNtlmPromptDisabled() {
        assertFalse(AdminGeneralAction.isSpnegoNtlmPromptUnsupported(createSpnegoForm("spnego", Constants.FALSE, Constants.FALSE)));
    }

    @Test
    public void test_isSpnegoNtlmPromptUnsupported_otherSsoType_leavesDormantSettingsAlone() {
        // sso.type=none is the default, so a stored combination that no authenticator ever reads
        // must not block saving an unrelated setting on this screen.
        assertFalse(AdminGeneralAction.isSpnegoNtlmPromptUnsupported(createSpnegoForm(Constants.NONE, Constants.FALSE, Constants.TRUE)));
        assertFalse(AdminGeneralAction.isSpnegoNtlmPromptUnsupported(createSpnegoForm("saml", Constants.FALSE, Constants.TRUE)));
    }

    @Test
    public void test_isSpnegoNtlmPromptUnsupported_missingSsoType_isNotSpnego() {
        assertFalse(AdminGeneralAction.isSpnegoNtlmPromptUnsupported(createSpnegoForm(null, Constants.FALSE, Constants.TRUE)));
        assertFalse(AdminGeneralAction.isSpnegoNtlmPromptUnsupported(createSpnegoForm(StringUtil.EMPTY, Constants.FALSE, Constants.TRUE)));
        assertFalse(AdminGeneralAction.isSpnegoNtlmPromptUnsupported(createSpnegoForm(" ", Constants.FALSE, Constants.TRUE)));
    }

    @Test
    public void test_isSpnegoNtlmPromptUnsupported_switchingToSpnegoIsStillRejected() {
        // The gate reads the submitted type, so turning SPNEGO on while the stored checkboxes hold
        // the unsupported combination is rejected instead of being saved into a broken login.
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final EditForm stored = createEditForm();
        stored.ssoType = Constants.NONE;
        stored.spnegoAllowBasic = Constants.FALSE;
        stored.spnegoPromptNtlm = Constants.TRUE;
        AdminGeneralAction.updateConfig(fessConfig, stored);

        final EditForm form = createEditForm();
        AdminGeneralAction.updateForm(fessConfig, form);
        assertFalse(AdminGeneralAction.isSpnegoNtlmPromptUnsupported(form));

        form.ssoType = "spnego";
        assertTrue(AdminGeneralAction.isSpnegoNtlmPromptUnsupported(form));
    }

    /**
     * Runs updateConfig for the given search engine type and asserts the stored property value.
     * The stored property is read back directly because isResultCollapsed() forces false for
     * the plugin-less types (vanilla, aws and the deprecated cloud) and therefore cannot observe
     * what was actually written.
     *
     * @param fesenType the search engine type
     * @param storedValue the property value before updateConfig
     * @param formValue the resultCollapsed request parameter (null when absent)
     * @param expectedValue the expected property value after updateConfig
     */
    private void assertResultCollapsedAfterUpdate(final String fesenType, final String storedValue, final String formValue,
            final String expectedValue) {
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSearchEngineType() {
                return fesenType;
            }
        };
        ComponentUtil.getSystemProperties().setProperty(Constants.RESULT_COLLAPSED_PROPERTY, storedValue);

        final EditForm form = createEditForm();
        form.resultCollapsed = formValue;
        AdminGeneralAction.updateConfig(fessConfig, form);

        assertEquals("fesenType=" + fesenType + ", resultCollapsed=" + formValue, expectedValue,
                ComponentUtil.getSystemProperties().getProperty(Constants.RESULT_COLLAPSED_PROPERTY));
    }

    /**
     * Creates a form carrying the three fields the SPNEGO NTLM prompt rule correlates. The
     * checkbox fields are always set explicitly, because isCheckboxEnabled reads an absent field
     * as disabled and a fixture that leaves one out could not tell the two apart.
     *
     * @param ssoType the submitted sso.type value
     * @param spnegoAllowBasic the submitted spnegoAllowBasic checkbox value
     * @param spnegoPromptNtlm the submitted spnegoPromptNtlm checkbox value
     * @return the form to pass to isSpnegoNtlmPromptUnsupported
     */
    private EditForm createSpnegoForm(final String ssoType, final String spnegoAllowBasic, final String spnegoPromptNtlm) {
        final EditForm form = createEditForm();
        form.ssoType = ssoType;
        form.spnegoAllowBasic = spnegoAllowBasic;
        form.spnegoPromptNtlm = spnegoPromptNtlm;
        return form;
    }

    /**
     * Creates a form with the numeric fields filled in, since updateConfig unboxes them.
     *
     * @return the form to pass to updateConfig
     */
    private EditForm createEditForm() {
        final EditForm form = new EditForm();
        form.dayForCleanup = 0;
        form.crawlingThreadCount = 1;
        form.failureCountThreshold = 0;
        form.purgeSearchLogDay = 0;
        form.purgeJobLogDay = 0;
        form.purgeUserInfoDay = 0;
        form.purgeSuggestSearchLogDay = 0;
        return form;
    }

    @Test
    public void test_updateConfig_themeSettings_normalizedAndBlankRemovesTheProperty() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final EditForm form = createEditForm();
        form.themeSettings = SP + "a" + SP + EQ + SP + "1" + SP + LF + "b" + EQ + "x" + LF + "a" + EQ + "2" + LF;
        AdminGeneralAction.updateConfig(fessConfig, form);
        assertEquals("a" + EQ + "2" + LF + "b" + EQ + "x",
                ComponentUtil.getSystemProperties().getProperty(Constants.THEME_SETTINGS_PROPERTY));
        assertEquals("2", fessConfig.getThemeSettingsMap().get("a"));
        final EditForm reloaded = new EditForm();
        AdminGeneralAction.updateForm(fessConfig, reloaded);
        assertEquals("a" + EQ + "2" + LF + "b" + EQ + "x", reloaded.themeSettings);
        // A blank text field arrives as null, which removes the property instead of storing an empty value.
        reloaded.themeSettings = null;
        AdminGeneralAction.updateConfig(fessConfig, reloaded);
        assertNull(ComponentUtil.getSystemProperties().getProperty(Constants.THEME_SETTINGS_PROPERTY));
        assertTrue(fessConfig.getThemeSettingsMap().isEmpty());
    }

    @Test
    public void test_isThemeSettingsInvalid() {
        assertFalse(AdminGeneralAction.isThemeSettingsInvalid(createEditForm()));
        assertFalse(invalidSettings(LF));
        assertFalse(invalidSettings("a" + EQ + "1" + LF + "flag" + EQ));
        assertTrue(invalidSettings("no separator"));
        assertTrue(invalidSettings("constructor" + EQ + "x"));
        assertTrue(invalidSettings("a" + EQ + "1" + LF + "bad key" + EQ + "2"));
        assertTrue(invalidSettings(lines(101)));
        assertFalse(invalidSettings(lines(100)));
    }

    private static final String LF = String.valueOf((char) 10);

    private static final String SP = String.valueOf((char) 32);

    private static final String EQ = String.valueOf((char) 61);

    private boolean invalidSettings(final String value) {
        final EditForm form = createEditForm();
        form.themeSettings = value;
        return AdminGeneralAction.isThemeSettingsInvalid(form);
    }

    private static String lines(final int count) {
        return java.util.stream.IntStream.range(0, count)
                .mapToObj(i -> "k" + i + EQ + "v")
                .collect(java.util.stream.Collectors.joining(LF));
    }

    /**
     * A GET or POST that carries no transaction token must not send a mail or change the notification
     * recipient: the button of the general screen submits the token like the update button does.
     */
    @Test
    public void test_sendmail_withoutToken_isRefusedBeforeAnythingIsSent() throws Exception {
        suppressBindingOf(org.codelibs.fess.app.web.base.login.FessLoginAssist.class);
        final AdminGeneralAction action = new AdminGeneralAction();
        inject(action);
        final java.lang.reflect.Field sysField = org.codelibs.fess.app.web.base.FessBaseAction.class.getDeclaredField("systemHelper");
        sysField.setAccessible(true);
        if (sysField.get(action) == null) {
            sysField.set(action, new SystemHelper());
        }
        final MailForm form = new MailForm();
        form.notificationTo = "someone@example.com";

        assertException(org.lastaflute.web.token.exception.DoubleSubmittedRequestException.class, () -> action.sendmail(form));
        assertNull(ComponentUtil.getSystemProperties().getProperty(Constants.NOTIFICATION_TO_PROPERTY));
    }

    /**
     * The general page needs the edit form. A refused test mail (no token, an empty address) shows the page
     * again, and a page that is forwarded to without the form stops half way (a 500 or a cut-off page).
     * The action needs a session and a search engine, so the check reads the source.
     */
    @Test
    public void test_sendmail_showsThePageAgainWithTheEditForm() throws Exception {
        final String source = java.nio.file.Files.readString(
                java.nio.file.Paths.get("src/main/java/org/codelibs/fess/app/web/admin/general/AdminGeneralAction.java"),
                java.nio.charset.StandardCharsets.UTF_8);
        final int start = source.indexOf("public HtmlResponse sendmail(");
        final int end = source.indexOf("\n    }\n", start);
        final String body = source.substring(start, end);
        assertTrue(body.contains("validate(form, messages -> {}, this::asIndexHtml);"));
        assertTrue(body.contains("verifyToken(this::asIndexHtml);"));
        assertFalse(body.contains("asHtml(path_AdminGeneral_AdminGeneralJsp)"));
    }
}
