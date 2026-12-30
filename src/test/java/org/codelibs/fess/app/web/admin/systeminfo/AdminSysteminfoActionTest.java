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
package org.codelibs.fess.app.web.admin.systeminfo;

import java.util.List;
import java.util.Map;

import org.codelibs.fess.Constants;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.SecretKeyUtil;
import org.codelibs.fess.util.SystemUtil;
import org.junit.jupiter.api.Test;

public class AdminSysteminfoActionTest extends UnitFessTestCase {

    // Mirrors AdminSysteminfoAction.MASKED_VALUE, which is private to that class.
    private static final String MASKED_VALUE = "XXXXXXXX";

    /**
     * getBugReportItems reads back whatever this test writes into the shared system
     * properties, so this test needs its own container to keep those values from leaking
     * into other test classes.
     *
     * @return true to create the container for each test
     */
    @Override
    protected boolean isUseOneTimeContainer() {
        return true;
    }

    @Test
    public void test_isMaskedValue_masksPreExistingExactKeys() {
        // Regression guard: every key that was already masked before this change must
        // still be masked after adding the embedding-provider API key rule.
        assertTrue(AdminSysteminfoAction.isMaskedValue("http.proxy.password"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("ldap.admin.security.credentials"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("spnego.preauth.password"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("app.cipher.key"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("oic.client.id"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("oic.client.secret"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("content_chunker.embedding.opensearch.password"));
    }

    @Test
    public void test_isMaskedValue_masksNotificationWebhookUrls() {
        // A webhook URL carries its own credential in the path.
        assertTrue(AdminSysteminfoAction.isMaskedValue("slack.webhook.urls"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("google.chat.webhook.urls"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("slack.webhook.timeout"));
    }

    @Test
    public void test_isMaskedValue_masksEmbeddingProviderApiKeys() {
        assertTrue(AdminSysteminfoAction.isMaskedValue("content_chunker.embedding.openai.api.key"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("content_chunker.embedding.gemini.api.key"));
        // The rule matches on shape, not on a fixed provider list, so an as-yet-unknown
        // provider is masked by default too.
        assertTrue(AdminSysteminfoAction.isMaskedValue("content_chunker.embedding.anthropic.api.key"));
    }

    @Test
    public void test_isMaskedValue_masksLlmProviderApiKeys() {
        // The RAG chat API keys live in fess_config.properties, so the embedding-side rule -
        // anchored on the content_chunker.embedding. prefix - never matched them and every
        // fess-llm-* plugin's chat key was rendered in cleartext one section away from its
        // masked embedding counterpart.
        assertTrue(AdminSysteminfoAction.isMaskedValue("rag.llm.openai.api.key"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("rag.llm.gemini.api.key"));
        // Shape, not a fixed provider list, so a future provider is masked by default.
        assertTrue(AdminSysteminfoAction.isMaskedValue("rag.llm.ollama.api.key"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("rag.llm.anthropic.api.key"));
    }

    @Test
    public void test_isMaskedValue_masksSsoClientCredentials() {
        // Entra ID stores its client secret in conf/system.properties just like OpenID
        // Connect does, so it has to be masked on the same screens.
        assertTrue(AdminSysteminfoAction.isMaskedValue("entraid.client.id"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("entraid.client.secret"));
        // The legacy Azure AD keys are still read as a fallback by EntraIdAuthenticator,
        // so an upgraded installation can still hold values under these names.
        assertTrue(AdminSysteminfoAction.isMaskedValue("aad.client.id"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("aad.client.secret"));
        // The rule matches on shape, so an SSO provider added later is masked by default.
        assertTrue(AdminSysteminfoAction.isMaskedValue("okta.client.secret"));
    }

    @Test
    public void test_isMaskedValue_masksPrivateKeyMaterial() {
        // The SAML SP private key signs this SP's AuthnRequests and decrypts the assertions an
        // IdP encrypts for it. It lives in conf/system.properties next to saml.sp.x509cert and
        // was rendered in cleartext on the admin screen and in the bug report.
        assertTrue(AdminSysteminfoAction.isMaskedValue("saml.sp.privatekey"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("saml.keystore.key.password"));
        // The rule matches on shape, so a private key added under another name is masked too.
        assertTrue(AdminSysteminfoAction.isMaskedValue("something.else.privatekey"));
    }

    @Test
    public void test_isMaskedValue_masksStorageSecretKeyAndSecretNamedVariables() {
        // storage.secretkey is a fess_props item (General settings > Storage), and the S3 SDK
        // reads AWS_SECRET_ACCESS_KEY from the environment; neither is covered by a name above.
        assertTrue(AdminSysteminfoAction.isMaskedValue(Constants.STORAGE_SECRET_KEY));
        assertTrue(AdminSysteminfoAction.isMaskedValue("fess.system.storage.secretkey"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("AWS_SECRET_ACCESS_KEY"));
        // Any name that says it is a secret, whatever its spelling, which also covers the
        // variables other cloud SDKs read.
        assertTrue(AdminSysteminfoAction.isMaskedValue("AZURE_CLIENT_SECRET"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("my.app.Secret"));

        // The access key id and the other storage settings are not secrets.
        assertFalse(AdminSysteminfoAction.isMaskedValue(Constants.STORAGE_ACCESS_KEY));
        assertFalse(AdminSysteminfoAction.isMaskedValue(Constants.STORAGE_ENDPOINT));
        assertFalse(AdminSysteminfoAction.isMaskedValue(Constants.STORAGE_BUCKET));
        assertFalse(AdminSysteminfoAction.isMaskedValue("AWS_REGION"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("AWS_ACCESS_KEY_ID"));
    }

    @Test
    public void test_maskPropertyLines_masksSecretValuesAndKeepsTheRest() {
        assertEquals(
                "javax.net.ssl.trustStorePassword=XXXXXXXX\r\n fess.config.ldap.admin.security.credentials =XXXXXXXX\n"
                        + "foo.apikey=XXXXXXXX\nfoo.mode=a=b\nfoo.url=http://host/\nfoo.password=\nflag\n# x.secret=XXXXXXXX",
                AdminSysteminfoAction.maskPropertyLines("javax.net.ssl.trustStorePassword=pw$1\r\n"
                        + " fess.config.ldap.admin.security.credentials =pw2\nfoo.apikey={cipher}abc\nfoo.mode=a=b\n"
                        + "foo.url=http://user:pw@host/\nfoo.password=\nflag\n# x.secret=s3"));
        assertEquals("", AdminSysteminfoAction.maskPropertyLines(""));
        assertNull(AdminSysteminfoAction.maskPropertyLines(null));
    }

    @Test
    public void test_systemPropertyText_isMaskedPerLineInFessPropAndBugReportItems() {
        ComponentUtil.getSystemProperties().setProperty(Constants.APP_VALUE_PROPERTY, "foo.password=pw1\nfoo.mode=fast");
        try {
            final String expected = "foo.password=XXXXXXXX\nfoo.mode=fast";

            assertEquals(expected,
                    findValue(AdminSysteminfoAction.getFessPropItems(ComponentUtil.getFessConfig()), Constants.APP_VALUE_PROPERTY));
            assertEquals(expected, findValue(AdminSysteminfoAction.getBugReportItems(), Constants.APP_VALUE_PROPERTY));
        } finally {
            ComponentUtil.getSystemProperties().remove(Constants.APP_VALUE_PROPERTY);
        }
    }

    @Test
    public void test_getFessPropItems_masksTheStorageSecretKey() {
        ComponentUtil.getSystemProperties().setProperty(Constants.STORAGE_SECRET_KEY, "s3-secret-value");
        ComponentUtil.getSystemProperties().setProperty(Constants.STORAGE_BUCKET, "fess-bucket");

        final List<Map<String, String>> itemList = AdminSysteminfoAction.getFessPropItems(ComponentUtil.getFessConfig());

        assertEquals(MASKED_VALUE, findValue(itemList, Constants.STORAGE_SECRET_KEY));
        assertEquals("fess-bucket", findValue(itemList, Constants.STORAGE_BUCKET));
        itemList.forEach(item -> assertFalse(item.get(Constants.ITEM_VALUE).contains("s3-secret-value")));
    }

    @Test
    public void test_getEnvItems_masksAVariableWhoseNameSaysItHoldsASecret() {
        final Map<String, String> env = new java.util.LinkedHashMap<>();
        env.put("MY_SERVICE_TOKEN", "tok-1234");
        env.put("DB_PASSWORD", "pw-1234");
        env.put("OPENAI_API_KEY", "sk-1234");
        env.put("DB_PASS", "dbp-1234");
        env.put("MYSQL_PWD", "myp-1234");
        env.put("AWS_SECRET_ACCESS_KEY", "wJalr");
        env.put("FESS_CONFIG_APP_CIPHER_KEY", "cipher-1234");
        env.put("TOKENIZER_MODE", "fast");
        env.put("AWS_REGION", "us-east-1");
        env.put("AWS_WEB_IDENTITY_TOKEN_FILE", "/var/run/secrets/token");
        env.put("API_KEY_ID", "key-id-1");
        env.put("PWD", "/work");
        env.put("FESS_JAVA_OPTS", "-Dservice.api.token=opt-1234 -Xmx2g");
        final List<Map<String, String>> itemList = AdminSysteminfoAction.getEnvItems(env);
        assertEquals(env.size(), itemList.size());
        assertEquals(MASKED_VALUE, findValue(itemList, "MY_SERVICE_TOKEN"));
        assertEquals(MASKED_VALUE, findValue(itemList, "DB_PASSWORD"));
        assertEquals(MASKED_VALUE, findValue(itemList, "OPENAI_API_KEY"));
        assertEquals(MASKED_VALUE, findValue(itemList, "DB_PASS"));
        assertEquals(MASKED_VALUE, findValue(itemList, "MYSQL_PWD"));
        assertEquals(MASKED_VALUE, findValue(itemList, "AWS_SECRET_ACCESS_KEY"));
        assertEquals(MASKED_VALUE, findValue(itemList, "FESS_CONFIG_APP_CIPHER_KEY"));
        // a name that only starts with a secret word, and one that holds no secret, are shown
        assertEquals("fast", findValue(itemList, "TOKENIZER_MODE"));
        assertEquals("us-east-1", findValue(itemList, "AWS_REGION"));
        // the id, the path and the working directory of a variable that is not a secret
        assertEquals("key-id-1", findValue(itemList, "API_KEY_ID"));
        assertEquals("/var/run/secrets/token", findValue(itemList, "AWS_WEB_IDENTITY_TOKEN_FILE"));
        assertEquals("/work", findValue(itemList, "PWD"));
        // a -D option in a value that holds options is masked as before
        assertEquals("-Dservice.api.token=" + MASKED_VALUE + " -Xmx2g", findValue(itemList, "FESS_JAVA_OPTS"));
        itemList.forEach(item -> {
            for (final String secret : new String[] { "tok-1234", "pw-1234", "sk-1234", "dbp-1234", "myp-1234", "wJalr", "cipher-1234",
                    "opt-1234" }) {
                assertFalse(item.get(Constants.ITEM_VALUE).contains(secret), item.toString());
            }
        });
    }

    @Test
    public void test_createMaskedItem_masksASecretNamedVariableAndSecretOptions() {
        // getEnvItems builds its items with createMaskedItem, and System.getenv() cannot be set
        // from a test, so the shared path is checked here.
        assertEquals(MASKED_VALUE, AdminSysteminfoAction.createMaskedItem("AWS_SECRET_ACCESS_KEY", "wJalr").get(Constants.ITEM_VALUE));
        assertEquals("us-east-1", AdminSysteminfoAction.createMaskedItem("AWS_REGION", "us-east-1").get(Constants.ITEM_VALUE));
        assertEquals("-Dfess.system.storage.secretkey=" + MASKED_VALUE + " -Xmx2g",
                AdminSysteminfoAction.createMaskedItem("JAVA_TOOL_OPTIONS", "-Dfess.system.storage.secretkey=wJalr -Xmx2g")
                        .get(Constants.ITEM_VALUE));
    }

    @Test
    public void test_isMaskedValue_masksSearchEngineAndInitialUserPasswords() {
        // index.user.initial_password (default "admin") and search_engine.password are
        // fess_config.properties settings like http.proxy.password, and were listed in cleartext.
        assertTrue(AdminSysteminfoAction.isMaskedValue("index.user.initial_password"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("search_engine.password"));
        // The JVM argument spelling of the same settings.
        assertTrue(AdminSysteminfoAction.isMaskedValue("fess.config.index.user.initial_password"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("fess.system.index.user.initial_password"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("fess.config.search_engine.password"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("fess.system.search_engine.password"));
    }

    @Test
    public void test_isMaskedValue_keepsPasswordRelatedSettingsThatAreNotSecretsVisible() {
        // A user name is not a secret, as for content_chunker.embedding.opensearch.username.
        assertFalse(AdminSysteminfoAction.isMaskedValue("search_engine.username"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("http.proxy.username"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("index.user.index"));
        // Settings whose name merely contains "password" or "key" configure a rule or a flag.
        // The log pattern app.log.sensitive.property.pattern (.*password.*|.*key.*|...) would
        // hide all of these on the page an administrator reads to diagnose the configuration.
        assertFalse(AdminSysteminfoAction.isMaskedValue("password.min.length"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("password.require.digit"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("app.password.algorithm"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("ldap.admin.sync.password"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("cookie.search.parameter.keys"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("authentication.admin.roles"));
    }

    @Test
    public void test_getFessPropItems_masksTheInitialUserPassword() {
        ComponentUtil.getSystemProperties().setProperty("search_engine.password", "hunter2");

        final List<Map<String, String>> itemList = AdminSysteminfoAction.getFessPropItems(ComponentUtil.getFessConfig());

        // index.user.initial_password comes from fess_config.properties, where its value is "admin".
        assertEquals(MASKED_VALUE, findValue(itemList, "index.user.initial_password"));
        assertEquals(MASKED_VALUE, findValue(itemList, "search_engine.password"));
        assertEquals("8", findValue(itemList, "password.min.length"));
        itemList.forEach(item -> assertFalse(item.get(Constants.ITEM_VALUE).contains("hunter2")));
    }

    @Test
    public void test_isMaskedValue_doesNotMaskOrdinaryKeys() {
        // Other content_chunker.embedding.* keys are plain diagnostic config, not credentials,
        // and must stay visible on the admin screen.
        assertFalse(AdminSysteminfoAction.isMaskedValue("content_chunker.embedding.name"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("content_chunker.embedding.dimension"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("content_chunker.embedding.opensearch.api.url"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("content_chunker.embedding.opensearch.username"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("content_chunker.embedding.opensearch.model.id"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("content_chunker.enabled"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("some.unrelated.key"));
        // The rag.llm.* rule is likewise narrow: only the API key is a credential. Endpoint,
        // model and tuning knobs stay readable, and rag.llm.name selects the provider.
        assertFalse(AdminSysteminfoAction.isMaskedValue("rag.llm.name"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("rag.llm.openai.api.url"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("rag.llm.openai.model"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("rag.llm.openai.retry.max"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("rag.chat.enabled"));

        // Certificates are public by definition -- the IdP's is published in its metadata and
        // the SP's is published in /sso/metadata -- so masking them would only make the admin
        // screen less useful for diagnosing a trust problem.
        assertFalse(AdminSysteminfoAction.isMaskedValue("saml.idp.x509cert"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("saml.sp.x509cert"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("saml.sp.base.url"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("saml.keystore.alias"));

        // The rest of the Entra ID settings are plain configuration, not credentials.
        assertFalse(AdminSysteminfoAction.isMaskedValue("entraid.tenant"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("entraid.authority"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("entraid.reply.url"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("entraid.permission.fields"));
    }

    @Test
    public void test_isMaskedValue_masksJvmArgumentSpellingOfSensitiveKeys() {
        // -Dfess.system.<key> and -Dfess.config.<key> carry the value of <key>, so the JVM
        // property list has to mask them under the same rule as the setting itself.
        assertTrue(AdminSysteminfoAction.isMaskedValue("fess.system.content_chunker.embedding.opensearch.password"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("fess.system.content_chunker.embedding.openai.api.key"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("fess.system.oic.client.secret"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("fess.config.rag.llm.openai.api.key"));
        assertTrue(AdminSysteminfoAction.isMaskedValue("fess.config.app.cipher.key"));

        // The prefix alone does not make a key sensitive.
        assertFalse(AdminSysteminfoAction.isMaskedValue("fess.system.content_chunker.embedding.name"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("fess.config.rag.llm.name"));
        assertFalse(AdminSysteminfoAction.isMaskedValue("fess.system."));
        assertFalse(AdminSysteminfoAction.isMaskedValue("fess.home"));
    }

    @Test
    public void test_getPropItems_masksTheKeysOfTheEncryptPattern() {
        // the System Property text of the General page is applied as JVM properties, and the keys that
        // app.encrypt.property.pattern matches are the ones the page masks, so they are masked here too
        final String tokenKey = "test.api.token";
        final String apiKeyKey = "test.api.key";
        final String plainKey = "test.visible";
        System.setProperty(tokenKey, "tok-secret");
        System.setProperty(apiKeyKey, "key-secret");
        System.setProperty(plainKey, "shown");
        try {
            final List<Map<String, String>> itemList = AdminSysteminfoAction.getPropItems();
            assertEquals(MASKED_VALUE, findValue(itemList, tokenKey));
            assertEquals(MASKED_VALUE, findValue(itemList, apiKeyKey));
            assertEquals("shown", findValue(itemList, plainKey));
        } finally {
            System.clearProperty(tokenKey);
            System.clearProperty(apiKeyKey);
            System.clearProperty(plainKey);
        }
    }

    @Test
    public void test_getPropItems_masksSensitiveJvmArguments() {
        final String passwordKey = "fess.system.content_chunker.embedding.opensearch.password";
        final String apiKeyKey = "fess.config.rag.llm.openai.api.key";
        final String plainKey = "fess.system.content_chunker.embedding.dimension";
        System.setProperty(passwordKey, "hunter2");
        System.setProperty(apiKeyKey, "sk-chat-secret");
        System.setProperty(plainKey, "384");
        try {
            final List<Map<String, String>> itemList = AdminSysteminfoAction.getPropItems();

            // The key stays listed so an operator can see it is set, but not its value.
            assertEquals(MASKED_VALUE, findValue(itemList, passwordKey));
            assertEquals(MASKED_VALUE, findValue(itemList, apiKeyKey));
            // An ordinary diagnostic property is unaffected.
            assertEquals("384", findValue(itemList, plainKey));
            assertEquals(System.getProperty("java.vm.name"), findValue(itemList, "java.vm.name"));
            itemList.forEach(item -> {
                assertFalse(item.get(Constants.ITEM_VALUE).contains("hunter2"));
                assertFalse(item.get(Constants.ITEM_VALUE).contains("sk-chat-secret"));
            });
        } finally {
            System.clearProperty(passwordKey);
            System.clearProperty(apiKeyKey);
            System.clearProperty(plainKey);
        }
    }

    @Test
    public void test_createMaskedItem_masksTheWholeValueOnALineOfChildJvmOptions() {
        // a line of jvm.*.options is one argument of the command, so its value may hold spaces
        assertEquals("-Djavax.net.ssl.trustStorePassword=" + MASKED_VALUE + "\n-Dfile.encoding=UTF-8",
                AdminSysteminfoAction
                        .createMaskedItem("jvm.crawler.options", "-Djavax.net.ssl.trustStorePassword=my pass phrase\n-Dfile.encoding=UTF-8")
                        .get(Constants.ITEM_VALUE));
        assertEquals("-Dfess.config.app.cipher.key=" + MASKED_VALUE + "\n-Xmx2g",
                AdminSysteminfoAction.createMaskedItem("fess.config.jvm.suggest.options", "-Dfess.config.app.cipher.key=abc 123\n-Xmx2g")
                        .get(Constants.ITEM_VALUE));
        // a line may name the Java versions that it applies to
        assertEquals("21-:-Djavax.net.ssl.trustStorePassword=" + MASKED_VALUE,
                AdminSysteminfoAction.createMaskedItem("jvm.crawler.options", "21-:-Djavax.net.ssl.trustStorePassword=my pass phrase")
                        .get(Constants.ITEM_VALUE));
    }

    @Test
    public void test_createMaskedItem_masksSensitiveLabelsOnly() {
        // The environment variable list builds its items the same way as the JVM property list.
        final Map<String, String> secret = AdminSysteminfoAction.createMaskedItem("app.cipher.key", "hunter2");
        assertEquals("app.cipher.key", secret.get(Constants.ITEM_LABEL));
        assertEquals(MASKED_VALUE, secret.get(Constants.ITEM_VALUE));

        final Map<String, String> plain = AdminSysteminfoAction.createMaskedItem("PATH", "/usr/bin");
        assertEquals("PATH", plain.get(Constants.ITEM_LABEL));
        assertEquals("/usr/bin", plain.get(Constants.ITEM_VALUE));

        final Map<String, String> nullValue = AdminSysteminfoAction.createMaskedItem("PATH", null);
        assertEquals("", nullValue.get(Constants.ITEM_VALUE));
        assertEquals("", AdminSysteminfoAction.createMaskedItem(null, "x").get(Constants.ITEM_LABEL));
    }

    @Test
    public void test_maskJvmOptions_masksSensitiveOptionsAndKeepsTheRest() {
        // The value of an environment variable such as JAVA_TOOL_OPTIONS or FESS_JAVA_OPTS is an
        // option string, so a secret inside it is not covered by the variable name.
        assertEquals(
                "-Dfess.config.http.proxy.password=" + MASKED_VALUE + " -Dfess.system.content_chunker.embedding.openai.api.key="
                        + MASKED_VALUE + " -Dfess.config.rag.llm.openai.api.key=" + MASKED_VALUE + " -Xmx2g",
                AdminSysteminfoAction.maskJvmOptions("-Dfess.config.http.proxy.password=hunter2"
                        + " -Dfess.system.content_chunker.embedding.openai.api.key=sk-embed-secret"
                        + " -Dfess.config.rag.llm.openai.api.key=sk-chat-secret -Xmx2g"));

        // Options that are not sensitive keep their value, whether or not they carry a prefix.
        final String plain = "-Dfess.config.rag.llm.name=openai -Dfess.system.rag.chat.enabled=true -Dfile.encoding=UTF-8 -Xmx2g";
        assertEquals(plain, AdminSysteminfoAction.maskJvmOptions(plain));

        // Same rule as the property list: the options may also be spelled without the fess prefix.
        assertEquals("-Dhttp.proxy.password=" + MASKED_VALUE + " -Dhttp.proxy.user=alice",
                AdminSysteminfoAction.maskJvmOptions("-Dhttp.proxy.password=hunter2 -Dhttp.proxy.user=alice"));
    }

    @Test
    public void test_maskJvmOptions_handlesOptionsSeparatedByNewlinesAndTabs() {
        // jvm.*.options in fess_config.properties are newline separated.
        assertEquals(
                "-Xmx2g\n-Dfess.config.app.cipher.key=" + MASKED_VALUE + "\n-Dfoo=bar\t-Dfess.config.http.proxy.password=" + MASKED_VALUE,
                AdminSysteminfoAction.maskJvmOptions(
                        "-Xmx2g\n-Dfess.config.app.cipher.key=abc123\n-Dfoo=bar\t-Dfess.config.http.proxy.password=hunter2"));
    }

    @Test
    public void test_maskJvmOptions_emptyAndValuelessOptions() {
        // An empty value is masked like a set one, as in the property list.
        assertEquals("-Dfess.config.http.proxy.password=" + MASKED_VALUE + " -Xmx2g",
                AdminSysteminfoAction.maskJvmOptions("-Dfess.config.http.proxy.password= -Xmx2g"));
        assertEquals("-Dfess.config.http.proxy.password=" + MASKED_VALUE,
                AdminSysteminfoAction.maskJvmOptions("-Dfess.config.http.proxy.password="));
        // Without '=' there is no value to hide.
        assertEquals("-Dfess.config.http.proxy.password -Xmx2g",
                AdminSysteminfoAction.maskJvmOptions("-Dfess.config.http.proxy.password -Xmx2g"));
        assertEquals("-Dfoo", AdminSysteminfoAction.maskJvmOptions("-Dfoo"));
        assertEquals("-D= -D", AdminSysteminfoAction.maskJvmOptions("-D= -D"));
    }

    @Test
    public void test_maskJvmOptions_handlesQuotedValues() {
        // A quoted value may contain spaces; the whole quoted text is the value.
        assertEquals("-Dfess.config.http.proxy.password=" + MASKED_VALUE + " -Xmx2g",
                AdminSysteminfoAction.maskJvmOptions("-Dfess.config.http.proxy.password=\"hunter 2\" -Xmx2g"));
        assertEquals("-Dfess.config.http.proxy.password=" + MASKED_VALUE + " -Xmx2g",
                AdminSysteminfoAction.maskJvmOptions("-Dfess.config.http.proxy.password='hunter 2' -Xmx2g"));
        // The whole option may be quoted instead, as in a shell command line.
        assertEquals("\"-Dfess.config.http.proxy.password=" + MASKED_VALUE + "\" -Xmx2g",
                AdminSysteminfoAction.maskJvmOptions("\"-Dfess.config.http.proxy.password=hunter 2\" -Xmx2g"));
        assertEquals("'-Dfess.config.http.proxy.password=" + MASKED_VALUE + "' -Xmx2g",
                AdminSysteminfoAction.maskJvmOptions("'-Dfess.config.http.proxy.password=hunter 2' -Xmx2g"));
        // A quoted option that is not sensitive is left alone, including the options after it.
        assertEquals("-Dfoo=\"a b\" -Dfess.config.http.proxy.password=" + MASKED_VALUE,
                AdminSysteminfoAction.maskJvmOptions("-Dfoo=\"a b\" -Dfess.config.http.proxy.password=hunter2"));
        // An unterminated quote hides the rest of the string rather than leaking it.
        assertEquals("-Xmx2g -Dfess.config.http.proxy.password=" + MASKED_VALUE,
                AdminSysteminfoAction.maskJvmOptions("-Xmx2g -Dfess.config.http.proxy.password=\"hunter 2 -Xms1g"));
    }

    @Test
    public void test_maskJvmOptions_leavesOtherValuesUntouched() {
        assertNull(AdminSysteminfoAction.maskJvmOptions(null));
        assertEquals("", AdminSysteminfoAction.maskJvmOptions(""));
        assertEquals("/usr/local/bin:/usr/bin", AdminSysteminfoAction.maskJvmOptions("/usr/local/bin:/usr/bin"));
        // A -D inside a word is not an option.
        assertEquals("/opt/build-Dfess.config.http.proxy.password=x",
                AdminSysteminfoAction.maskJvmOptions("/opt/build-Dfess.config.http.proxy.password=x"));
        // Replacement text is literal; '$' and '\' in a secret must not break the masking.
        assertEquals("-Dfess.config.http.proxy.password=" + MASKED_VALUE + " -Dfoo=$1\\",
                AdminSysteminfoAction.maskJvmOptions("-Dfess.config.http.proxy.password=a$1\\b -Dfoo=$1\\"));
    }

    @Test
    public void test_maskJvmOptions_masksTheOptionsOfTheEncryptPattern() {
        // a -D option is a JVM property, so the keys that app.encrypt.property.pattern matches are masked as in the property list
        assertEquals("-Dtest.api.token=" + MASKED_VALUE + " -Dtest.visible=a -Dtest.api.key=" + MASKED_VALUE + " -Xmx2g",
                AdminSysteminfoAction.maskJvmOptions("-Dtest.api.token=abc -Dtest.visible=a -Dtest.api.key=\"d e\" -Xmx2g"));
        // the options of a child JVM, one per line, and a value that holds options
        assertEquals("-Dtest.api.token=" + MASKED_VALUE + "\n-Dtest.visible=a",
                AdminSysteminfoAction.createMaskedItem("jvm.crawler.options", "-Dtest.api.token=ab cd\n-Dtest.visible=a")
                        .get(Constants.ITEM_VALUE));
        assertEquals("-Dtest.api.token=" + MASKED_VALUE + " -Xmx2g",
                AdminSysteminfoAction.createMaskedItem("JAVA_TOOL_OPTIONS", "-Dtest.api.token=abc -Xmx2g").get(Constants.ITEM_VALUE));
        // a setting of Fess goes by its own rule, as for "password"
        assertEquals("-Dfess.config.ldap.admin.sync.password=true",
                AdminSysteminfoAction.maskJvmOptions("-Dfess.config.ldap.admin.sync.password=true"));
    }

    @Test
    public void test_createMaskedItem_masksSensitiveOptionsInsideTheValue() {
        final Map<String, String> item = AdminSysteminfoAction.createMaskedItem("JAVA_TOOL_OPTIONS",
                "-Dfess.config.http.proxy.password=hunter2 -Dfess.config.rag.llm.openai.api.key=sk-chat-secret -Xmx2g");
        assertEquals("JAVA_TOOL_OPTIONS", item.get(Constants.ITEM_LABEL));
        assertEquals(
                "-Dfess.config.http.proxy.password=" + MASKED_VALUE + " -Dfess.config.rag.llm.openai.api.key=" + MASKED_VALUE + " -Xmx2g",
                item.get(Constants.ITEM_VALUE));

        // The name based masking still applies to the whole value.
        assertEquals(MASKED_VALUE, AdminSysteminfoAction.createMaskedItem("app.cipher.key", "-Xmx2g").get(Constants.ITEM_VALUE));
        // Values that are not option strings, or not strings at all, pass through.
        assertEquals("/usr/bin", AdminSysteminfoAction.createMaskedItem("PATH", "/usr/bin").get(Constants.ITEM_VALUE));
        assertEquals("42", AdminSysteminfoAction.createMaskedItem("N", 42).get(Constants.ITEM_VALUE));
        assertEquals("", AdminSysteminfoAction.createMaskedItem("JAVA_TOOL_OPTIONS", null).get(Constants.ITEM_VALUE));
    }

    @Test
    public void test_getPropItems_masksSensitiveOptionsInsideAValue() {
        // getPropItems and getEnvItems build their items with the same createMaskedItem, and
        // System.getenv() cannot be set from a test, so the shared path is checked here.
        final String key = "test.jvm.options";
        System.setProperty(key, "-Dfess.config.http.proxy.password=hunter2 -Dfess.system.content_chunker.embedding.openai.api.key="
                + "sk-embed-secret -Xmx2g");
        try {
            final List<Map<String, String>> itemList = AdminSysteminfoAction.getPropItems();

            assertEquals("-Dfess.config.http.proxy.password=" + MASKED_VALUE + " -Dfess.system.content_chunker.embedding.openai.api.key="
                    + MASKED_VALUE + " -Xmx2g", findValue(itemList, key));
            itemList.forEach(item -> {
                assertFalse(item.get(Constants.ITEM_VALUE).contains("hunter2"));
                assertFalse(item.get(Constants.ITEM_VALUE).contains("sk-embed-secret"));
            });
        } finally {
            System.clearProperty(key);
        }
    }

    @Test
    public void test_getBugReportItems_masksSensitiveKeysInsteadOfLeakingCleartext() {
        ComponentUtil.getSystemProperties().setProperty("content_chunker.embedding.openai.api.key", "sk-super-secret");
        ComponentUtil.getSystemProperties().setProperty("content_chunker.embedding.gemini.api.key", "gm-super-secret");
        ComponentUtil.getSystemProperties().setProperty("content_chunker.embedding.opensearch.password", "hunter2");
        ComponentUtil.getSystemProperties().setProperty("rag.llm.openai.api.key", "sk-chat-secret");
        ComponentUtil.getSystemProperties().setProperty("entraid.client.secret", "entraid-super-secret");
        ComponentUtil.getSystemProperties().setProperty("entraid.tenant", "contoso.onmicrosoft.com");
        ComponentUtil.getSystemProperties().setProperty("saml.sp.privatekey", "MIIEvgIBADANBgkq-private-key");
        ComponentUtil.getSystemProperties().setProperty(Constants.STORAGE_SECRET_KEY, "s3-secret-value");
        ComponentUtil.getSystemProperties().setProperty("saml.sp.x509cert", "MIIDGTCCAgGg-public-cert");
        ComponentUtil.getSystemProperties().setProperty("content_chunker.embedding.dimension", "768");

        final List<Map<String, String>> itemList = AdminSysteminfoAction.getBugReportItems();

        // Sensitive keys still show up (so a bug report can confirm they are configured),
        // but with the same masked placeholder used on the admin screen, not their real value.
        assertEquals(MASKED_VALUE, findValue(itemList, "content_chunker.embedding.openai.api.key"));
        assertEquals(MASKED_VALUE, findValue(itemList, "content_chunker.embedding.gemini.api.key"));
        assertEquals(MASKED_VALUE, findValue(itemList, "content_chunker.embedding.opensearch.password"));
        assertEquals(MASKED_VALUE, findValue(itemList, "rag.llm.openai.api.key"));
        assertEquals(MASKED_VALUE, findValue(itemList, "entraid.client.secret"));
        assertEquals(MASKED_VALUE, findValue(itemList, "saml.sp.privatekey"));
        assertEquals(MASKED_VALUE, findValue(itemList, Constants.STORAGE_SECRET_KEY));

        // An ordinary diagnostic key is unaffected and keeps its real value.
        assertEquals("MIIDGTCCAgGg-public-cert", findValue(itemList, "saml.sp.x509cert"));
        assertEquals("768", findValue(itemList, "content_chunker.embedding.dimension"));
        assertEquals("contoso.onmicrosoft.com", findValue(itemList, "entraid.tenant"));
    }

    @Test
    public void test_getPropItems_removesUrlUserInfoFromAnOrdinaryValue() {
        final String key = "fess.system.content_chunker.embedding.opensearch.api.url";
        System.setProperty(key, "http://u:pw@host:9200");
        try {
            final List<Map<String, String>> itemList = AdminSysteminfoAction.getPropItems();

            assertEquals("http://host:9200", findValue(itemList, key));
            itemList.forEach(item -> assertFalse(item.get(Constants.ITEM_VALUE).contains("u:pw@")));
        } finally {
            System.clearProperty(key);
        }
    }

    @Test
    public void test_createMaskedItem_removesUrlUserInfoInsideAnOptionsValue() {
        // getEnvItems builds its items with createMaskedItem, and System.getenv() cannot be set from a test.
        assertEquals("-Dfess.system.content_chunker.embedding.opensearch.api.url=http://host:9200/ -Xmx2g",
                AdminSysteminfoAction
                        .createMaskedItem("FESS_JAVA_OPTS",
                                "-Dfess.system.content_chunker.embedding.opensearch.api.url=http://u:pw@host:9200/ -Xmx2g")
                        .get(Constants.ITEM_VALUE));
        assertEquals("http://localhost:9201",
                AdminSysteminfoAction.createMaskedItem("SEARCH_ENGINE_HTTP_URL", "http://localhost:9201").get(Constants.ITEM_VALUE));
    }

    @Test
    public void test_getFessPropItemsAndBugReportItems_removeUrlUserInfoFromAnOrdinaryValue() {
        final String key = "content_chunker.embedding.opensearch.api.url";
        ComponentUtil.getSystemProperties().setProperty(key, "http://u:pw@host:9200");
        try {
            final List<Map<String, String>> fessPropItems = AdminSysteminfoAction.getFessPropItems(ComponentUtil.getFessConfig());
            assertEquals("http://host:9200", findValue(fessPropItems, key));
            fessPropItems.forEach(item -> assertFalse(item.get(Constants.ITEM_VALUE).contains("u:pw@")));

            final List<Map<String, String>> bugReportItems = AdminSysteminfoAction.getBugReportItems();
            assertEquals("http://host:9200", findValue(bugReportItems, key));
            bugReportItems.forEach(item -> assertFalse(item.get(Constants.ITEM_VALUE).contains("u:pw@")));
        } finally {
            ComponentUtil.getSystemProperties().remove(key);
        }
    }

    private String findValue(final List<Map<String, String>> itemList, final String label) {
        return itemList.stream()
                .filter(item -> label.equals(item.get(Constants.ITEM_LABEL)))
                .map(item -> item.get(Constants.ITEM_VALUE))
                .findFirst()
                .orElse(null);
    }

    @Test
    public void test_getFessPropItemsAndBugReportItems_maskSensitiveOptionsInsideAValue() {
        final String key = "test.jvm.options";
        ComponentUtil.getSystemProperties().setProperty(key, "-Dfess.config.app.cipher.key=abc123 -Xmx2g");
        try {
            final String masked = "-Dfess.config.app.cipher.key=" + MASKED_VALUE + " -Xmx2g";
            assertEquals(masked, findValue(AdminSysteminfoAction.getFessPropItems(ComponentUtil.getFessConfig()), key));
            assertEquals(masked, findValue(AdminSysteminfoAction.getBugReportItems(), key));
        } finally {
            ComponentUtil.getSystemProperties().remove(key);
        }
    }

    @Test
    public void test_maskJvmOptions_handlesPartlyQuotedValues() {
        final String masked = "-Dfess.config.app.cipher.key=" + MASKED_VALUE + " -Xmx2g";
        assertEquals(masked, AdminSysteminfoAction.maskJvmOptions("-Dfess.config.app.cipher.key=ab\"c d\"e -Xmx2g"));
        assertEquals(masked, AdminSysteminfoAction.maskJvmOptions("-Dfess.config.app.cipher.key=\"a b\"c -Xmx2g"));
        assertEquals("\"" + "-Dfess.config.app.cipher.key=" + MASKED_VALUE + " -Xmx2g",
                AdminSysteminfoAction.maskJvmOptions("\"-Dfess.config.app.cipher.key=a b\"c -Xmx2g"));
    }

    @Test
    public void test_masksJvmPasswordProperties() {
        // a property of the JVM or a library whose name ends with "password"
        final String key = "test.ssl.trustStorePassword";
        System.setProperty(key, "abc123");
        try {
            assertEquals(MASKED_VALUE, findValue(AdminSysteminfoAction.getPropItems(), key));
        } finally {
            System.clearProperty(key);
        }
        assertEquals("-Djavax.net.ssl.trustStorePassword=" + MASKED_VALUE + " -Dhttp.proxyPassword=" + MASKED_VALUE + " -Xmx2g",
                AdminSysteminfoAction.maskJvmOptions("-Djavax.net.ssl.trustStorePassword=abc -Dhttp.proxyPassword=def -Xmx2g"));
        // a setting of Fess keeps its own rule
        assertEquals("-Dfess.config.ldap.admin.sync.password=true",
                AdminSysteminfoAction.maskJvmOptions("-Dfess.config.ldap.admin.sync.password=true"));
    }

    @Test
    public void test_keystorePasswordThatOverridesTomcatConfigIsMasked() {
        assertTrue(SecretKeyUtil.isSecretEnvName("FESS_TOMCAT_CERTIFICATEKEYSTOREPASSWORD"));
        assertEquals("********", SystemUtil.maskSensitiveValue("FESS_TOMCAT_CERTIFICATEKEYSTOREPASSWORD", "changeit"));
        assertEquals("-Dfess.tomcat.certificateKeystorePassword=********",
                SystemUtil.maskSensitiveJvmArgument("-Dfess.tomcat.certificateKeystorePassword=changeit"));
    }
}
