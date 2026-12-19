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
package org.codelibs.fess.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.codelibs.fess.Constants;
import org.codelibs.fess.util.ConfigEnvUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class RekeyCommandTest {

    private static final String KEY = "0123456789abcdef0123456789abcdef";

    @TempDir
    Path tempDir;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int run(final String... args) {
        return FessSetup.run(args, new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    private Path config(final String content) throws Exception {
        final Path file = tempDir.resolve("fess_config.properties");
        Files.writeString(file, content);
        return file;
    }

    @Test
    public void test_refusesWhileTheKeyIsTheOldOne() throws Exception {
        final Path file = config("app.cipher.key=___change__me___\n");
        assertEquals(1, run("rekey", "--config", file.toString()));
        assertTrue(err.toString().contains("Set the new key first"), err.toString());
    }

    @Test
    public void test_refusesAnotherAlgorithm() throws Exception {
        final Path file = config("app.cipher.algorithm=blowfish\napp.cipher.key=" + KEY + "\n");
        assertEquals(1, run("rekey", "--config", file.toString()));
        assertTrue(err.toString().contains("aes only"), err.toString());
    }

    @Test
    public void test_usageErrors() {
        assertEquals(2, run("rekey", "--old-key"));
        assertEquals(2, run("rekey", "--unknown"));
    }

    @Test
    public void test_systemPropertiesOfEachLayout() {
        final Path override = tempDir.resolve("opt");
        final Path zip = tempDir.resolve("app/WEB-INF/classes/fess_config.properties");
        assertEquals(tempDir.resolve("app/WEB-INF/conf/system.properties"), FessSetup.systemProperties(zip, zip, name -> null, override));
        final Path packaged = tempDir.resolve("etc/fess/fess_config.properties");
        assertEquals(tempDir.resolve("etc/fess/system.properties"),
                FessSetup.systemProperties(packaged, packaged, Map.of("FESS_CONF_PATH", "")::get, override));
        assertEquals(Path.of("/conf/system.properties"),
                FessSetup.systemProperties(zip, zip, Map.of("FESS_CONF_PATH", "/conf")::get, override));
    }

    @Test
    public void test_theDockerImageReadsItsOverrideDirectoryFirst() throws Exception {
        final Path override = Files.createDirectory(tempDir.resolve("opt"));
        final Path packaged = tempDir.resolve("etc/fess/fess_config.properties");
        final Map<String, String> docker = Map.of("FESS_APP_TYPE", "docker");
        assertEquals(packaged, FessSetup.rekeyConfig(packaged, docker::get, override));

        final Path config = Files.createFile(override.resolve("fess_config.properties"));
        assertEquals(config, FessSetup.rekeyConfig(packaged, docker::get, override));
        // an override of fess_config.properties alone does not move system.properties
        assertEquals(tempDir.resolve("etc/fess/system.properties"), FessSetup.systemProperties(config, packaged, docker::get, override));

        final Path system = Files.createFile(override.resolve("system.properties"));
        assertEquals(system, FessSetup.systemProperties(packaged, packaged, docker::get, override));
        // outside the image the directory means nothing
        assertEquals(packaged, FessSetup.rekeyConfig(packaged, name -> null, override));
        assertEquals(tempDir.resolve("etc/fess/system.properties"), FessSetup.systemProperties(packaged, packaged, name -> null, override));
    }

    @Test
    public void test_environmentNamesAreTheOnesFessReads() {
        for (final String key : new String[] { "app.cipher.key", "search_engine.http.ssl.certificate_authorities", "index.log.index" }) {
            assertEquals(ConfigEnvUtil.toEnvName(Constants.FESS_CONFIG_PREFIX, key), RekeySettings.envName(key));
        }
    }

    @Test
    public void test_theEnvironmentOverridesTheFile() throws Exception {
        final Path file = config("app.cipher.key=___change__me___\nsearch_engine.http.url=http://file:9200\n"
                + "search_engine.username=fileuser\nindex.log.index=my_log\n");
        final Map<String, String> env = Map.of("FESS_CONFIG_APP_CIPHER_KEY", KEY, "SEARCH_ENGINE_HTTP_URL",
                "http://env:9200/,http://other:9200", "SEARCH_ENGINE_PASSWORD", "pw");
        final RekeySettings settings = RekeySettings.resolve(file, env::get, null);
        assertEquals(KEY, settings.key());
        assertTrue(settings.keyFromEnvironment());
        assertEquals("http://env:9200", settings.engineUrl());
        assertEquals("fileuser", settings.username());
        assertEquals("pw", settings.password());
        assertEquals("fess_config", settings.configIndex());
        assertEquals("my_log", settings.logIndex());
        assertEquals("http://arg:9200", RekeySettings.resolve(file, env::get, "http://arg:9200").engineUrl());
    }
}
