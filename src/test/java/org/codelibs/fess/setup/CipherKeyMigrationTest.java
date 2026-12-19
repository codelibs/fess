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

import static org.codelibs.fess.setup.KeyConverterTest.NEW;
import static org.codelibs.fess.setup.KeyConverterTest.OLD;
import static org.codelibs.fess.setup.KeyConverterTest.stored;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.codelibs.core.security.MessageDigestUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class CipherKeyMigrationTest {

    private static final String URL = "https://example.com/a";

    @TempDir
    Path tempDir;

    private final MemoryEngine engine = new MemoryEngine();

    private Path systemProperties;

    private static String favoriteId(final String code, final String url) {
        return MessageDigestUtil.digest("SHA-256", code + "\n" + url);
    }

    @BeforeEach
    public void setUp() throws Exception {
        engine.put("fess_config.web_authentication", "w1",
                Map.of("username", "u", "password", "{cipher}" + stored(OLD, "web-pass"), "parameters", "a=1"));
        engine.put("fess_config.data_config", "d1", Map.of("handlerParameter",
                "url=x\napi.token={cipher}" + stored(OLD, "token") + "\nother={cipher}" + stored("fedcba9876543210", "lost")));
        engine.put("fess_log.user_info", stored(OLD, "taro"), Map.of("createdAt", "2026-01-01T00:00:00.000Z"));
        engine.put("fess_log.favorite_log", favoriteId(stored(OLD, "taro"), URL), Map.of("userInfoId", stored(OLD, "taro"), "url", URL));
        engine.put("fess_log.favorite_log", "guest-favorite", Map.of("userInfoId", "0123456789abcdef0123456789abcdef", "url", URL));
        systemProperties = tempDir.resolve("system.properties");
        Files.writeString(systemProperties,
                "#comment\nldap.admin.security.credentials={cipher}" + stored(OLD, "ldap-pass") + "\nother=1\n");
    }

    private CipherKeyMigration.Report run(final boolean apply) throws SetupException {
        final KeyConverter converter = new KeyConverter(new StoredValueCipher(OLD), new StoredValueCipher(NEW));
        return new CipherKeyMigration(engine, converter, "fess_config", "fess_log").run(systemProperties, apply);
    }

    @Test
    public void test_withoutApplyOnlyReports() throws Exception {
        final String before = engine.indices.toString();
        final String file = Files.readString(systemProperties);
        final CipherKeyMigration.Report report = run(false);
        assertEquals(before, engine.indices.toString());
        assertEquals(file, Files.readString(systemProperties));
        assertEquals(3, report.values());
        assertEquals(1, report.users());
        assertEquals(1, report.favorites());
    }

    @Test
    public void test_convertsConfigsSystemPropertiesAndFavorites() throws Exception {
        final CipherKeyMigration.Report report = run(true);
        assertEquals(3, report.values());
        assertEquals("{cipher}" + stored(NEW, "web-pass"), engine.source("fess_config.web_authentication", "w1").get("password"));
        assertEquals("a=1", engine.source("fess_config.web_authentication", "w1").get("parameters"));
        assertEquals("url=x\napi.token={cipher}" + stored(NEW, "token") + "\nother={cipher}" + stored("fedcba9876543210", "lost"),
                engine.source("fess_config.data_config", "d1").get("handlerParameter"));
        assertEquals("#comment\nldap.admin.security.credentials={cipher}" + stored(NEW, "ldap-pass") + "\nother=1\n",
                Files.readString(systemProperties));

        final String newCode = stored(NEW, "taro");
        assertEquals("2026-01-01T00:00:00.000Z", engine.source("fess_log.user_info", newCode).get("createdAt"));
        assertEquals(newCode, engine.source("fess_log.favorite_log", favoriteId(newCode, URL)).get("userInfoId"));
        assertFalse(engine.indices.get("fess_log.favorite_log").containsKey(favoriteId(stored(OLD, "taro"), URL)));
        assertTrue(engine.indices.get("fess_log.favorite_log").containsKey("guest-favorite"));
        assertEquals(List.of("fess_config.data_config id=d1 handlerParameter"), report.unreadable());
    }

    @Test
    public void test_aSecondRunChangesNothing() throws Exception {
        run(true);
        final String after = engine.indices.toString();
        final String file = Files.readString(systemProperties);
        final CipherKeyMigration.Report report = run(true);
        assertEquals(after, engine.indices.toString());
        assertEquals(file, Files.readString(systemProperties));
        assertEquals(0, report.values());
        assertEquals(0, report.users());
    }

    @Test
    public void test_whatExistsUnderTheNewCodeIsKept() throws Exception {
        final String newCode = stored(NEW, "taro");
        engine.put("fess_log.user_info", newCode, Map.of("createdAt", "2026-02-02T00:00:00.000Z"));
        engine.put("fess_log.favorite_log", favoriteId(newCode, URL), Map.of("userInfoId", newCode, "url", URL, "docId", "later"));
        run(true);
        assertEquals("2026-02-02T00:00:00.000Z", engine.source("fess_log.user_info", newCode).get("createdAt"));
        assertEquals("later", engine.source("fess_log.favorite_log", favoriteId(newCode, URL)).get("docId"));
        assertEquals(2, engine.indices.get("fess_log.favorite_log").size());
    }

    @Test
    public void test_noConfigIndexIsAnErrorAndNothingIsWritten() throws Exception {
        // another index prefix or another engine: "nothing to convert" would be a false success
        engine.indices.clear();
        final String file = Files.readString(systemProperties);
        final SetupException e = assertThrows(SetupException.class, () -> run(true));
        assertTrue(e.getMessage().contains("FESS_CONFIG_INDEX_CONFIG_INDEX"), e.getMessage());
        assertEquals(file, Files.readString(systemProperties));
    }

    @Test
    public void test_noLogIndexAndNoFileIsNothingToDoForThem() throws Exception {
        engine.indices.keySet().removeIf(index -> index.startsWith("fess_log."));
        Files.delete(systemProperties);
        final CipherKeyMigration.Report report = run(true);
        assertEquals(2, report.values());
        assertEquals(0, report.users());
        assertFalse(Files.exists(systemProperties));
    }

    static class MemoryEngine implements Engine {
        final Map<String, Map<String, Map<String, Object>>> indices = new LinkedHashMap<>();

        void put(final String index, final String id, final Map<String, Object> source) {
            indices.computeIfAbsent(index, k -> new LinkedHashMap<>()).put(id, new LinkedHashMap<>(source));
        }

        Map<String, Object> source(final String index, final String id) {
            return indices.get(index).get(id);
        }

        private Document document(final String index, final String id) {
            return new Document(id, "1", "1", new LinkedHashMap<>(source(index, id)));
        }

        @Override
        public boolean exists(final String index) {
            return indices.containsKey(index);
        }

        @Override
        public List<Document> documents(final String index) {
            final List<Document> list = new ArrayList<>();
            indices.getOrDefault(index, Map.of()).keySet().forEach(id -> list.add(document(index, id)));
            return list;
        }

        @Override
        public List<Document> documents(final String index, final String field, final String value) {
            return documents(index).stream().filter(d -> value.equals(d.source().get(field))).toList();
        }

        @Override
        public List<String> values(final String index, final String field) {
            return documents(index).stream().map(d -> (String) d.source().get(field)).distinct().toList();
        }

        @Override
        public Optional<Document> get(final String index, final String id) {
            return indices.getOrDefault(index, Map.of()).containsKey(id) ? Optional.of(document(index, id)) : Optional.empty();
        }

        @Override
        public boolean create(final String index, final String id, final Map<String, Object> source) {
            if (get(index, id).isPresent()) {
                return false;
            }
            put(index, id, source);
            return true;
        }

        @Override
        public boolean update(final String index, final Document document, final Map<String, Object> fields) {
            source(index, document.id()).putAll(fields);
            return true;
        }

        @Override
        public void delete(final String index, final String id) {
            indices.getOrDefault(index, new LinkedHashMap<>()).remove(id);
        }

        @Override
        public void refresh(final String index) {
            // nothing to do: every write is visible at once
        }
    }
}
