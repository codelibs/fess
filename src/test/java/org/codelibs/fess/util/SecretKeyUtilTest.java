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
        for (final String name : new String[] { "MY_SERVICE_TOKEN", "GITHUB_TOKEN", "AWS_SESSION_TOKEN", "TOKEN", "my_token",
                "my.service.token", "my-service-token", "GITHUBTOKEN", "CSRFTOKEN", "DB_PASSWORD", "MYSQL_ROOT_PASSWORD", "PGPASSWORD",
                "DB_PASSWD", "DBPASSWORD", "ADMIN_PASSWORDS", "LDAP_PASSPHRASE", "GOOGLE_APPLICATION_CREDENTIALS", "AWS_CREDENTIAL",
                "OPENAI_API_KEY", "API_KEY", "ELASTIC_APIKEY", "MYAPIKEY", "api-key", "SERVICE_API_KEYS", "SSL_PRIVATE_KEY", "PRIVATE_KEY",
                "ADMIN_PRIVATEKEY", "AWS_SECRET_ACCESS_KEY", "AZURE_CLIENT_SECRET", "MySecret" }) {
            assertTrue(SecretKeyUtil.isSecretEnvName(name), name);
        }
    }

    @Test
    public void test_isSecretEnvName_readsAPassOrPwdAsTheLastWordOfAName() {
        for (final String name : new String[] { "DB_PASS", "KEYSTORE_PASS", "MYSQL_PWD", "DB_PWD", "db.pass", "ssl-pwd", "STOREPASS",
                "KEYPASS", "DBPASS", "TRUSTSTOREPASS", "SSL_KEYPASS" }) {
            assertTrue(SecretKeyUtil.isSecretEnvName(name), name);
        }
        // the bare words, a word that only starts with them or that holds them in the middle, and a helper program
        for (final String name : new String[] { "PWD", "OLDPWD", "_PWD", "PASSTHROUGH", "PASSIVE", "PASSENGER", "GIT_ASKPASS",
                "SSH_ASKPASS", "BYPASS", "PROXY_BYPASS", "COMPASS", "PASS_THROUGH_MODE", "PWD_FILE" }) {
            assertFalse(SecretKeyUtil.isSecretEnvName(name), name);
        }
    }

    @Test
    public void test_isSecretEnvName_aLastWordThatSaysIdPathPeriodOrFlagIsNotASecret() {
        // an id, a place, a period, a length or a flag: the last word comes before the secret word in front of it
        for (final String name : new String[] { "API_KEY_ID", "ACCESS_KEY_ID", "AWS_ACCESS_KEY_ID", "PRIVATE_KEY_PATH",
                "SSL_PRIVATE_KEY_FILE", "TOKEN_FILE", "AWS_WEB_IDENTITY_TOKEN_FILE", "GITHUB_TOKEN_FILE", "AUTH_TOKEN_TTL", "TOKEN_ID",
                "PASSWORD_MIN_LENGTH", "PASSWORD_MAX_LENGTH", "DB_PASSWORD_FILE", "POSTGRES_PASSWORD_FILE", "DB_PASS_FILE",
                "MYSQL_PWD_FILE", "CREDENTIALS_DIRECTORY", "AWS_CREDENTIAL_FILE", "CREDENTIALS_DIR", "PASSWORD_ENABLED", "TOKEN_NAME",
                "TOKEN_SIZE", "API_KEY_TYPE", "AUTH_TOKEN_MODE", "token.file", "api-key-id" }) {
            assertFalse(SecretKeyUtil.isSecretEnvName(name), name);
        }
        // the same words before the last word do not matter: the name says what it holds by its last word
        assertTrue(SecretKeyUtil.isSecretEnvName("FILE_TOKEN"));
        assertTrue(SecretKeyUtil.isSecretEnvName("ID_PASSWORD"));
        assertTrue(SecretKeyUtil.isSecretEnvName("PATH_API_KEY"));
    }

    @Test
    public void test_isSecretEnvName_theWordSecretKeepsItsOlderRule() {
        // isSecretName says that a name that contains "secret" is one, and System Info masks such a name whatever it ends with
        assertTrue(SecretKeyUtil.isSecretName("AZURE_CLIENT_SECRET_FILE"));
        assertTrue(SecretKeyUtil.isSecretEnvName("AZURE_CLIENT_SECRET_FILE"));
        assertTrue(SecretKeyUtil.isSecretEnvName("AZURE_CLIENT_SECRET_ID"));
    }

    @Test
    public void test_isSecretEnvName_doesNotReadAWordThatOnlyStartsWithOrCountsAsASecretWord() {
        for (final String name : new String[] { "TOKENIZER_MODE", "TOKENIZERS_PARALLELISM", "MAX_TOKENS", "LLM_MAX_TOKENS", "NUM_TOKENS",
                "PASSWORDLESS", "PASSWORDLESS_LOGIN", "PWD", "PATH", "HOME", "USER", "JAVA_OPTS", "FESS_JAVA_OPTS", "JAVA_TOOL_OPTIONS",
                "SSH_AUTH_SOCK", "KEY", "KEY_FILE", "KEYBOARD", "BUTTON", "SORT_KEY", "SSH_KEY_FILE", "AWS_REGION", "SOAP_IKEY", "API_URL",
                "PRIVATE", "LANG", "" }) {
            assertFalse(SecretKeyUtil.isSecretEnvName(name), name);
        }
        assertFalse(SecretKeyUtil.isSecretEnvName(null));
    }
}
