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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.lastaflute.core.security.InvertibleCryptographer;

public class KeyConverterTest {

    static final String OLD = "___change__me___";

    static final String NEW = "0123456789abcdef0123456789abcdef";

    static String stored(final String key, final String plain) {
        return InvertibleCryptographer.createAesCipher(key).encrypt(plain);
    }

    private static KeyConverter converter() throws SetupException {
        return new KeyConverter(new StoredValueCipher(OLD), new StoredValueCipher(NEW));
    }

    @Test
    public void test_readsAndWritesWhatFessDoes() throws Exception {
        for (final String plain : new String[] { "", "p", "s3cret pass", "パスワード", "x".repeat(100) }) {
            final StoredValueCipher cipher = new StoredValueCipher(NEW);
            assertEquals(stored(NEW, plain), cipher.encrypt(plain));
            assertEquals(Optional.of(plain), cipher.read(stored(NEW, plain)));
        }
    }

    @Test
    public void test_doesNotReadWhatAnotherKeyWrote() throws Exception {
        final StoredValueCipher cipher = new StoredValueCipher(NEW);
        for (int i = 0; i < 2000; i++) {
            assertEquals(Optional.empty(), cipher.read(stored(OLD, "password-" + i)));
        }
        assertEquals(Optional.empty(), cipher.read("zz"));
        assertEquals(Optional.empty(), cipher.read("abc"));
        assertEquals(Optional.empty(), cipher.read(""));
    }

    @Test
    public void test_aGuestUserCodeIsNotTakenForAUser() throws Exception {
        final KeyConverter converter = converter();
        final Random random = new Random(1);
        for (int i = 0; i < 100_000; i++) {
            final String guest = String.format("%016x%016x", random.nextLong(), random.nextLong());
            assertEquals(Optional.empty(), converter.userCode(guest));
        }
    }

    @Test
    public void test_userCodeOfAUserIsRecoded() throws Exception {
        assertEquals(Optional.of(stored(NEW, "taro")), converter().userCode(stored(OLD, "taro")));
        assertEquals(Optional.empty(), converter().userCode(stored(NEW, "taro")));
    }

    @Test
    public void test_convertsOnlyWhatTheOldKeyWrote() throws Exception {
        final String text = "username=a\n# comment\n\npassword={cipher}" + stored(OLD, "one") + "\r\ntoken={cipher}" + stored(NEW, "two")
                + "\nsecret={cipher}" + stored("fedcba9876543210", "three") + "\nplain.key=value\n";
        final KeyConverter.Conversion conversion = converter().convert(text);
        assertEquals(text.replace(stored(OLD, "one"), stored(NEW, "one")), conversion.text());
        assertEquals(1, conversion.converted());
        assertEquals(1, conversion.current());
        assertEquals(1, conversion.unreadable());

        final KeyConverter.Conversion again = converter().convert(conversion.text());
        assertEquals(conversion.text(), again.text());
        assertEquals(0, again.converted());
        assertEquals(2, again.current());
    }

    @Test
    public void test_rejectsAKeyAesDoesNotTake() {
        assertThrows(SetupException.class, () -> new StoredValueCipher("short"));
    }
}
