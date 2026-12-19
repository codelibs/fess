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
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * Sets the two values of {@code fess_config.properties} that an installation should not keep at
 * the shipped defaults: the initial password of the {@code admin} user and the cipher key.
 *
 * <ul>
 * <li>{@code index.user.initial_password} is read when Fess creates the user index, which is its
 * first start. Setting it later changes nothing.</li>
 * <li>{@code app.cipher.key} encrypts the passwords kept in the crawl and data store
 * configurations. A value saved under one key cannot be read under another, so the key is
 * replaced only while it still has the shipped value, unless the caller forces it.</li>
 * </ul>
 */
public final class ConfigInitializer {

    /** The key of the initial password of the {@code admin} user. */
    static final String PASSWORD_KEY = "index.user.initial_password";

    /** The key of the cipher key. */
    static final String CIPHER_KEY = "app.cipher.key";

    /** The key of the cipher algorithm. */
    private static final String ALGORITHM_KEY = "app.cipher.algorithm";

    /** The key of the password hash algorithm. */
    private static final String PASSWORD_ALGORITHM_KEY = "app.password.algorithm";

    /** The password hash algorithm Fess ships with, and uses when the file names none. */
    private static final String BCRYPT = "bcrypt";

    /**
     * The longest password, in UTF-8 bytes, that BCrypt accepts. It is the value of
     * {@code BcryptPasswordEncoder.MAX_PASSWORD_BYTES}, which this jar cannot use: it runs with the JDK only.
     */
    static final int BCRYPT_MAX_PASSWORD_BYTES = 72;

    /** The cipher key shipped in {@code fess_config.properties}. */
    static final String DEFAULT_CIPHER_KEY = "___change__me___";

    /** The initial password shipped in {@code fess_config.properties}. */
    static final String DEFAULT_PASSWORD = "admin";

    /** The length of a generated cipher key. */
    private static final int GENERATED_KEY_LENGTH = 32;

    /** The length of a generated admin password. */
    private static final int GENERATED_PASSWORD_LENGTH = 16;

    private static final String KEY_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    private ConfigInitializer() {
    }

    /** Where an RPM or DEB package keeps {@code fess_config.properties}. */
    private static final Path PACKAGED_CONFIG = Path.of("/etc/fess/fess_config.properties");

    /**
     * Returns where a Fess installation keeps {@code fess_config.properties}.
     *
     * @param fessHome the Fess home directory
     * @return the file under the webapp of a ZIP or tar.gz installation, or the file in
     *         {@code /etc/fess} of an RPM or DEB package, which has none under the webapp
     */
    public static Path defaultConfig(final Path fessHome) {
        return defaultConfig(fessHome, PACKAGED_CONFIG);
    }

    static Path defaultConfig(final Path fessHome, final Path packaged) {
        final Path bundled = fessHome.resolve("app").resolve("WEB-INF").resolve("classes").resolve("fess_config.properties");
        return !Files.exists(bundled) && Files.exists(packaged) ? packaged : bundled;
    }

    /**
     * Generates a cipher key.
     *
     * @return a random key of the length AES-256 takes
     */
    public static String generateCipherKey() {
        return randomString(GENERATED_KEY_LENGTH);
    }

    /**
     * Generates an initial password for the {@code admin} user.
     *
     * @return a random alphanumeric password
     */
    public static String generatePassword() {
        return randomString(GENERATED_PASSWORD_LENGTH);
    }

    private static String randomString(final int length) {
        final SecureRandom random = new SecureRandom();
        final StringBuilder value = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            value.append(KEY_CHARS.charAt(random.nextInt(KEY_CHARS.length())));
        }
        return value.toString();
    }

    /**
     * Writes the initial password and the cipher key to {@code fess_config.properties}, replacing
     * the line of each key or appending one when the file has none. The file is left as it is when
     * Fess, which reads it as Java properties, would not get both values from the result, for
     * example because a key is defined twice.
     *
     * @param config the {@code fess_config.properties} to change
     * @param adminPassword the initial password of the {@code admin} user
     * @param cipherKey the cipher key
     * @param force whether to replace a cipher key that is no longer the shipped value
     * @return true if a cipher key that was no longer the shipped value was replaced with another one
     * @throws SetupException if a value is not acceptable, the file cannot be used, or the cipher key was already changed
     */
    public static boolean initialize(final Path config, final String adminPassword, final String cipherKey, final boolean force)
            throws SetupException {
        checkPassword(adminPassword);
        checkCipherKey(cipherKey);
        if (!Files.isRegularFile(config)) {
            throw new SetupException(config + " was not found. Name the file with --config.");
        }
        try {
            final List<String> lines = new ArrayList<>(Files.readAllLines(config, StandardCharsets.UTF_8));
            final Properties properties = load(lines);
            final String algorithm = valueOf(properties, ALGORITHM_KEY);
            if (algorithm != null && !"aes".equalsIgnoreCase(algorithm)) {
                throw new SetupException(ALGORITHM_KEY + " is " + algorithm + ". init sets a key for aes only.");
            }
            checkPasswordBytes(adminPassword, valueOf(properties, PASSWORD_ALGORITHM_KEY));
            final String current = valueOf(properties, CIPHER_KEY);
            final boolean changed = current != null && !current.isEmpty() && !DEFAULT_CIPHER_KEY.equals(current);
            if (!force && changed) {
                throw new SetupException(CIPHER_KEY + " in " + config + " has already been changed. Values Fess saved with it could not"
                        + " be read under a new key. Pass --force to replace it anyway, then convert them with rekey --old-key.");
            }
            set(lines, PASSWORD_KEY, adminPassword, "Initial password of the admin user, read when Fess first starts.");
            set(lines, CIPHER_KEY, cipherKey, "Secret key for encryption.");
            final Properties updated = load(lines);
            checkWritten(config, updated, PASSWORD_KEY, adminPassword);
            checkWritten(config, updated, CIPHER_KEY, cipherKey);
            Files.write(config, lines, StandardCharsets.UTF_8);
            return changed && !current.equals(cipherKey);
        } catch (final IOException e) {
            throw new SetupException("Failed to update " + config, e);
        } catch (final IllegalArgumentException e) {
            // a malformed \\uxxxx escape, which Fess could not read either
            throw new SetupException(config + " cannot be read as Java properties: " + e.getMessage(), e);
        }
    }

    /**
     * Checks a password before it goes into a properties file.
     *
     * @param password the password
     * @throws SetupException if it is blank, has surrounding whitespace or a control character, or is the shipped one
     */
    static void checkPassword(final String password) throws SetupException {
        checkPropertyValue(PASSWORD_KEY, password);
        if (DEFAULT_PASSWORD.equals(password)) {
            throw new SetupException("The password must not be the shipped " + DEFAULT_PASSWORD + ".");
        }
    }

    /**
     * Checks that the password hash takes the whole password. Fess refuses to create the user index with an
     * initial password longer than its hash algorithm accepts, which is 72 UTF-8 bytes for BCrypt. The limit of
     * another algorithm, which a plugin supplies, is not known here, so such a password is not checked.
     *
     * @param password the password
     * @param algorithm the value of {@code app.password.algorithm} in the file, or null when it has none
     * @throws SetupException if the algorithm is BCrypt and the password is longer than it accepts
     */
    static void checkPasswordBytes(final String password, final String algorithm) throws SetupException {
        if (algorithm != null && !algorithm.isEmpty() && !BCRYPT.equalsIgnoreCase(algorithm)) {
            return;
        }
        final int length = password.getBytes(StandardCharsets.UTF_8).length;
        if (length > BCRYPT_MAX_PASSWORD_BYTES) {
            throw new SetupException(
                    "The password is " + length + " bytes long in UTF-8, but the password hash (" + BCRYPT + ") accepts at most "
                            + BCRYPT_MAX_PASSWORD_BYTES + " bytes. Fess would refuse it at its first start; use a shorter password.");
        }
    }

    /**
     * Checks a cipher key. AES takes a key of 16, 24 or 32 bytes.
     *
     * @param key the cipher key
     * @throws SetupException if it is not a printable ASCII string of that length, or is the shipped one
     */
    static void checkCipherKey(final String key) throws SetupException {
        checkPropertyValue(CIPHER_KEY, key);
        if (DEFAULT_CIPHER_KEY.equals(key)) {
            throw new SetupException("The cipher key must not be the shipped " + DEFAULT_CIPHER_KEY + ".");
        }
        if (!key.chars().allMatch(c -> c >= 0x21 && c <= 0x7e)) {
            throw new SetupException(CIPHER_KEY + " must be printable ASCII without spaces.");
        }
        if (key.length() != 16 && key.length() != 24 && key.length() != 32) {
            throw new SetupException(CIPHER_KEY + " must be 16, 24 or 32 characters for aes, not " + key.length() + ".");
        }
    }

    private static void checkPropertyValue(final String name, final String value) throws SetupException {
        if (value == null || value.isEmpty()) {
            throw new SetupException(name + " must not be empty.");
        }
        if (!value.equals(value.strip())) {
            throw new SetupException(name + " must not start or end with whitespace.");
        }
        if (value.chars().anyMatch(Character::isISOControl)) {
            throw new SetupException(name + " must not contain a control character.");
        }
    }

    private static Pattern linePattern(final String key) {
        return Pattern.compile("^\\s*" + Pattern.quote(key) + "\\s*[=:].*$");
    }

    private static Properties load(final List<String> lines) throws IOException {
        final Properties properties = new Properties();
        properties.load(new StringReader(String.join("\n", lines)));
        return properties;
    }

    /** The value Fess reads for a key, which it trims, or null when the file has none. */
    private static String valueOf(final Properties properties, final String key) {
        final String value = properties.getProperty(key);
        return value == null ? null : value.trim();
    }

    private static void checkWritten(final Path config, final Properties updated, final String key, final String value)
            throws SetupException {
        if (!value.equals(valueOf(updated, key))) {
            throw new SetupException(config + " defines " + key + " in a way init cannot replace, such as twice or in a continued"
                    + " line. Nothing was changed; edit the file by hand.");
        }
    }

    private static void set(final List<String> lines, final String key, final String value, final String comment) {
        final Pattern pattern = linePattern(key);
        final String setting = key + "=" + value.replace("\\", "\\\\");
        for (int i = 0; i < lines.size(); i++) {
            if (pattern.matcher(lines.get(i)).matches()) {
                lines.set(i, setting);
                return;
            }
        }
        lines.add("# Added by fess-setup: " + comment);
        lines.add(setting);
    }
}
