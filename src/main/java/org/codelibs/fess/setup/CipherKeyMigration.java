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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Converts everything Fess made with {@code app.cipher.key} to another key: the passwords and
 * parameters of the crawl settings, the values in {@code system.properties}, and the favorites of
 * signed-in users, whose user code is their encrypted name.
 */
final class CipherKeyMigration {

    /** The fields of each configuration index that can hold an encrypted value. */
    private static final Map<String, List<String>> CONFIG_FIELDS = new LinkedHashMap<>();

    static {
        CONFIG_FIELDS.put("web_authentication", List.of("password", "parameters"));
        CONFIG_FIELDS.put("file_authentication", List.of("password", "parameters"));
        CONFIG_FIELDS.put("web_config", List.of("configParameter"));
        CONFIG_FIELDS.put("file_config", List.of("configParameter"));
        CONFIG_FIELDS.put("data_config", List.of("handlerParameter", "handlerScript"));
    }

    private final Engine engine;

    private final KeyConverter converter;

    private final String configIndex;

    private final String logIndex;

    /**
     * What a run found, and with {@code apply} changed.
     *
     * @param places the number of values to convert, by index or file
     * @param current the number of values the new key had already written
     * @param unreadable the values that neither key reads, which are left alone
     * @param changed the documents that changed while they were being converted
     * @param users the signed-in users with favorites
     * @param favorites their favorites
     */
    record Report(Map<String, Integer> places, int current, List<String> unreadable, List<String> changed, int users, int favorites) {

        int values() {
            return places.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    /** The counts of one run while it is going. */
    private static final class Tally {
        private final Map<String, Integer> places = new LinkedHashMap<>();
        private final List<String> unreadable = new ArrayList<>();
        private final List<String> changed = new ArrayList<>();
        private int current;
        private int users;
        private int favorites;

        private String add(final String place, final String name, final KeyConverter.Conversion conversion) {
            if (conversion.converted() > 0) {
                places.merge(place, conversion.converted(), Integer::sum);
            }
            current += conversion.current();
            if (conversion.unreadable() > 0) {
                unreadable.add(name);
            }
            return conversion.text();
        }
    }

    CipherKeyMigration(final Engine engine, final KeyConverter converter, final String configIndex, final String logIndex) {
        this.engine = engine;
        this.converter = converter;
        this.configIndex = configIndex;
        this.logIndex = logIndex;
    }

    /**
     * Looks for values the old key wrote and, with {@code apply}, converts them.
     *
     * @param systemProperties the {@code system.properties} of this server; it may not exist
     * @param apply false to only report
     * @return what was found
     * @throws SetupException if the engine or the file cannot be used
     */
    Report run(final Path systemProperties, final boolean apply) throws SetupException {
        requireConfigIndices();
        final Tally tally = new Tally();
        for (final Map.Entry<String, List<String>> entry : CONFIG_FIELDS.entrySet()) {
            convertIndex(configIndex + "." + entry.getKey(), entry.getValue(), apply, tally);
        }
        convertFile(systemProperties, apply, tally);
        moveFavorites(apply, tally);
        return new Report(tally.places, tally.current, tally.unreadable, tally.changed, tally.users, tally.favorites);
    }

    /** An engine without them is not the one Fess uses, and would look like one with nothing to convert. */
    private void requireConfigIndices() throws SetupException {
        for (final String name : CONFIG_FIELDS.keySet()) {
            if (engine.exists(configIndex + "." + name)) {
                return;
            }
        }
        throw new SetupException("The search engine has no " + configIndex + ".* index. If Fess uses another engine or index prefix, give"
                + " --url or set " + RekeySettings.envName("index.config.index") + ".");
    }

    private void convertIndex(final String index, final List<String> fields, final boolean apply, final Tally tally) throws SetupException {
        boolean written = false;
        for (final Engine.Document document : engine.documents(index)) {
            final Map<String, Object> updates = new LinkedHashMap<>();
            for (final String field : fields) {
                if (document.source().get(field) instanceof final String value) {
                    final String converted = tally.add(index, index + " id=" + document.id() + " " + field, converter.convert(value));
                    if (!converted.equals(value)) {
                        updates.put(field, converted);
                    }
                }
            }
            if (apply && !updates.isEmpty()) {
                if (!engine.update(index, document, updates)) {
                    tally.changed.add(index + " id=" + document.id());
                }
                written = true;
            }
        }
        if (written) {
            engine.refresh(index);
        }
    }

    private void convertFile(final Path file, final boolean apply, final Tally tally) throws SetupException {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            // Fess writes the file with Properties.store, which is ISO-8859-1; every byte is kept
            final String text = Files.readString(file, StandardCharsets.ISO_8859_1);
            final StringBuilder result = new StringBuilder(text.length());
            for (final String line : text.split("(?<=\n)")) {
                final int separator = line.indexOf('=');
                final String name = file.getFileName() + " " + (separator < 0 ? line.strip() : line.substring(0, separator).strip());
                result.append(tally.add(file.getFileName().toString(), name, converter.convert(line)));
            }
            if (apply && !result.toString().equals(text)) {
                // writing over the file keeps its owner and permissions
                Files.writeString(file, result, StandardCharsets.ISO_8859_1);
            }
        } catch (final IOException e) {
            throw new SetupException("Failed to update " + file, e);
        }
    }

    private void moveFavorites(final boolean apply, final Tally tally) throws SetupException {
        final String users = logIndex + ".user_info";
        final String favorites = logIndex + ".favorite_log";
        for (final String code : engine.values(favorites, "userInfoId")) {
            final Optional<String> newCode = converter.userCode(code);
            if (newCode.isEmpty()) {
                continue;
            }
            final List<Engine.Document> documents = engine.documents(favorites, "userInfoId", code);
            tally.users++;
            tally.favorites += documents.size();
            if (!apply) {
                continue;
            }
            // The record under the old code stays: the search logs still refer to it.
            final Map<String, Object> user = engine.get(users, code).map(Engine.Document::source).orElseGet(Map::of);
            engine.create(users, newCode.get(), user);
            for (final Engine.Document document : documents) {
                if (document.source().get("url") instanceof final String url) {
                    final Map<String, Object> source = new LinkedHashMap<>(document.source());
                    source.put("userInfoId", newCode.get());
                    // the ID FavoriteLogService gives a favorite; one that is already there is kept
                    engine.create(favorites, sha256(newCode.get() + "\n" + url), source);
                    engine.delete(favorites, document.id());
                }
            }
        }
        if (apply && tally.users > 0) {
            engine.refresh(users);
            engine.refresh(favorites);
        }
    }

    private static String sha256(final String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
