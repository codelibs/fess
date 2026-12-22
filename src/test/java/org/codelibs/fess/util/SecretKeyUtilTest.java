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
package org.codelibs.fess.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link SecretKeyUtil#isSecretEnvName}. Pure function; no container required.
 */
public class SecretKeyUtilTest {

    @Test
    public void test_isSecretEnvName_readsTheWordsOfTheName() {
        for (final String name : new String[] { "MY_SERVICE_TOKEN", "GITHUB_TOKEN", "AWS_SESSION_TOKEN", "TOKEN", "TOKEN_FILE", "my_token",
                "my.service.token", "my-service-token", "GITHUBTOKEN", "CSRFTOKEN", "DB_PASSWORD", "MYSQL_ROOT_PASSWORD", "DB_PASSWD",
                "DBPASSWORD", "POSTGRES_PASSWORD_FILE", "LDAP_PASSPHRASE", "GOOGLE_APPLICATION_CREDENTIALS", "AWS_CREDENTIAL_FILE",
                "OPENAI_API_KEY", "API_KEY", "ELASTIC_APIKEY", "MYAPIKEY", "api-key", "SERVICE_API_KEYS", "SSL_PRIVATE_KEY", "PRIVATE_KEY",
                "ADMIN_PRIVATEKEY", "AWS_SECRET_ACCESS_KEY", "AZURE_CLIENT_SECRET", "MySecret" }) {
            assertTrue(SecretKeyUtil.isSecretEnvName(name), name);
        }
    }

    @Test
    public void test_isSecretEnvName_doesNotReadAWordThatOnlyStartsWithOrCountsAsASecretWord() {
        for (final String name : new String[] { "TOKENIZER_MODE", "TOKENIZERS_PARALLELISM", "MAX_TOKENS", "LLM_MAX_TOKENS", "NUM_TOKENS",
                "PWD", "PATH", "HOME", "USER", "JAVA_OPTS", "FESS_JAVA_OPTS", "JAVA_TOOL_OPTIONS", "SSH_AUTH_SOCK", "KEY_FILE", "KEYBOARD",
                "SORT_KEY", "SSH_KEY_FILE", "AWS_ACCESS_KEY_ID", "AWS_REGION", "PASSTHROUGH", "SOAP_IKEY", "API_URL", "PRIVATE", "LANG",
                "" }) {
            assertFalse(SecretKeyUtil.isSecretEnvName(name), name);
        }
        assertFalse(SecretKeyUtil.isSecretEnvName(null));
    }
}
