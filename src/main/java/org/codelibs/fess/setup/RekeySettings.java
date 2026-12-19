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

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import java.util.function.Function;

/**
 * The settings {@code rekey} needs, read the way Fess reads them: the environment variable of a
 * key overrides {@code fess_config.properties}. The options of a running JVM
 * ({@code -Dfess.config.*}) cannot be seen from here.
 *
 * @param key the value of {@code app.cipher.key}, the key to convert to
 * @param keyFromEnvironment whether the key came from the environment
 * @param algorithm the value of {@code app.cipher.algorithm}
 * @param engineUrl the engine URL, without a trailing slash
 * @param username the engine user, empty when there is none
 * @param password the password of that user
 * @param certificateAuthorities the PEM file to trust, or null
 * @param configIndex the prefix of the configuration indices
 * @param logIndex the prefix of the log indices
 */
record RekeySettings(String key, boolean keyFromEnvironment, String algorithm, String engineUrl, String username, String password,
        Path certificateAuthorities, String configIndex, String logIndex) {

    /**
     * @param key a key of {@code fess_config.properties}
     * @return the environment variable that overrides it
     */
    static String envName(final String key) {
        return "FESS_CONFIG_" + key.replaceAll("[^A-Za-z0-9]", "_").toUpperCase(Locale.ROOT);
    }

    /**
     * @param config the {@code fess_config.properties} to read
     * @param env the environment
     * @param url the engine URL given on the command line, or null
     * @return the settings
     * @throws SetupException if the file cannot be read
     */
    static RekeySettings resolve(final Path config, final Function<String, String> env, final String url) throws SetupException {
        if (!Files.isRegularFile(config)) {
            throw new SetupException(config + " was not found. Name the file with --config.");
        }
        final Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(config, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (final IOException | IllegalArgumentException e) {
            throw new SetupException(config + " cannot be read as Java properties: " + e.getMessage(), e);
        }
        final Function<String, String> setting = name -> {
            final String override = env.apply(envName(name));
            return override == null || override.isEmpty() ? properties.getProperty(name, "").trim() : override;
        };
        String engine = first(url, env.apply("SEARCH_ENGINE_HTTP_URL"), setting.apply("search_engine.http.url"), "http://localhost:9200");
        engine = engine.split(",")[0].trim();
        while (engine.endsWith("/")) {
            engine = engine.substring(0, engine.length() - 1);
        }
        final String certificates = setting.apply("search_engine.http.ssl.certificate_authorities");
        final String override = env.apply(envName("app.cipher.key"));
        return new RekeySettings(setting.apply("app.cipher.key"), override != null && !override.isEmpty(),
                first(setting.apply("app.cipher.algorithm"), "aes"), engine,
                first(env.apply(envName("search_engine.username")), env.apply("SEARCH_ENGINE_USERNAME"),
                        setting.apply("search_engine.username"), ""),
                first(env.apply(envName("search_engine.password")), env.apply("SEARCH_ENGINE_PASSWORD"),
                        setting.apply("search_engine.password"), ""),
                certificates.isEmpty() ? null : Path.of(certificates), first(setting.apply("index.config.index"), "fess_config"),
                first(setting.apply("index.log.index"), "fess_log"));
    }

    /** @return the first value that is neither null nor empty, or the last one */
    private static String first(final String... values) {
        for (final String value : values) {
            if (value != null && !value.isEmpty()) {
                return value;
            }
        }
        return values[values.length - 1];
    }
}
