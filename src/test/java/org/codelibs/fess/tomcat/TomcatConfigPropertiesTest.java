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
package org.codelibs.fess.tomcat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

public class TomcatConfigPropertiesTest {

    private static final String KEY = "tomcat.sessionTimeout";

    @AfterEach
    public void tearDown() {
        System.clearProperty("fess." + KEY);
        System.clearProperty(KEY);
        System.clearProperty("fess.other.key");
    }

    private static TomcatConfigProperties config(final Map<String, String> env) {
        final Properties file = new Properties();
        file.setProperty(KEY, "10");
        file.setProperty("other.key", "file");
        return new TomcatConfigProperties(file, env::get);
    }

    @Test
    public void test_withoutOverride() {
        assertEquals("10", config(Map.of()).getProperty(KEY));
        assertNull(config(Map.of()).getProperty("tomcat.scheme"));
        assertEquals("http", config(Map.of()).getProperty("tomcat.scheme", "http"));
    }

    @Test
    public void test_environmentVariableWinsOverTheFile() {
        assertEquals("20", config(Map.of("FESS_TOMCAT_SESSIONTIMEOUT", "20")).getProperty(KEY));
    }

    @Test
    public void test_systemPropertyWinsOverTheEnvironmentVariable() {
        System.setProperty("fess." + KEY, "30");
        assertEquals("30", config(Map.of("FESS_TOMCAT_SESSIONTIMEOUT", "20")).getProperty(KEY));
    }

    @Test
    public void test_systemPropertyWithoutThePrefixIsNotRead() {
        System.setProperty(KEY, "30");
        assertEquals("10", config(Map.of()).getProperty(KEY));
    }

    @Test
    public void test_keyThatTheFileLacks() {
        final Map<String, String> env = Map.of("FESS_TOMCAT_URIENCODING", "UTF-8", "FESS_TOMCAT_COMPRESSION_MIME", "text/html");
        assertEquals("UTF-8", config(env).getProperty("tomcat.URIEncoding"));
        assertEquals("text/html", config(env).getProperty("tomcat.compression.mime", "x"));
    }

    @Test
    public void test_emptyValues() {
        // as fess.config.* does: an empty variable is unset, and an empty option does not hide the variable
        assertEquals("10", config(Map.of("FESS_TOMCAT_SESSIONTIMEOUT", "")).getProperty(KEY));
        System.setProperty("fess." + KEY, "");
        assertEquals("20", config(Map.of("FESS_TOMCAT_SESSIONTIMEOUT", "20")).getProperty(KEY));
        assertEquals("", config(Map.of()).getProperty(KEY));
    }

    @Test
    public void test_onlyTomcatKeysAreOverridden() {
        System.setProperty("fess.other.key", "option");
        assertEquals("file", config(Map.of("FESS_OTHER_KEY", "env")).getProperty("other.key"));
    }

    @Test
    public void test_withoutAFile() {
        assertEquals("20", new TomcatConfigProperties(null, Map.of("FESS_TOMCAT_SESSIONTIMEOUT", "20")::get).getProperty(KEY));
        assertNull(new TomcatConfigProperties(null, Map.<String, String> of()::get).getProperty(KEY));
    }
}
