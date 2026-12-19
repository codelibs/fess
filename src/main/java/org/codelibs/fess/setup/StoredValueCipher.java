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

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Optional;

import javax.crypto.BadPaddingException;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/**
 * Encrypts and reads values the way Fess stores them under one {@code app.cipher.key}: the AES
 * cipher of the JDK with its default mode and padding, written in lower-case hexadecimal. It is
 * what {@code InvertibleCryptographer} of LastaFlute does, which this jar cannot use.
 */
final class StoredValueCipher {

    private static final String ALGORITHM = "AES";

    /** An AES block is 16 bytes, so a value is a multiple of 32 hexadecimal characters. */
    private static final int BLOCK_CHARS = 32;

    private final SecretKeySpec key;

    /**
     * @param key the value of {@code app.cipher.key}
     * @throws SetupException if it is not 16, 24 or 32 bytes long
     */
    StoredValueCipher(final String key) throws SetupException {
        final byte[] bytes = key.getBytes(StandardCharsets.UTF_8);
        if (bytes.length != 16 && bytes.length != 24 && bytes.length != 32) {
            throw new SetupException("A cipher key must be 16, 24 or 32 bytes long.");
        }
        this.key = new SecretKeySpec(bytes, ALGORITHM);
    }

    /**
     * @param plain the text to encrypt
     * @return the stored form, without a prefix
     */
    String encrypt(final String plain) {
        try {
            return HexFormat.of().formatHex(cipher(Cipher.ENCRYPT_MODE).doFinal(plain.getBytes(StandardCharsets.UTF_8)));
        } catch (final GeneralSecurityException e) {
            throw new IllegalStateException("AES is not available", e);
        }
    }

    /**
     * Reads a stored value. A wrong key passes the padding check about once in 256 values, so the
     * result also has to be text: valid UTF-8 without control characters.
     *
     * @param stored the stored form, without a prefix
     * @return the text, or empty if this key did not write the value
     */
    Optional<String> read(final String stored) {
        if (stored.isEmpty() || stored.length() % BLOCK_CHARS != 0) {
            return Optional.empty();
        }
        try {
            final byte[] bytes = cipher(Cipher.DECRYPT_MODE).doFinal(HexFormat.of().parseHex(stored));
            final String plain = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
            if (plain.codePoints().anyMatch(c -> Character.isISOControl(c) && c != '\t' && c != '\r' && c != '\n')) {
                return Optional.empty();
            }
            return Optional.of(plain);
        } catch (final IllegalArgumentException | BadPaddingException | CharacterCodingException e) {
            return Optional.empty();
        } catch (final GeneralSecurityException e) {
            throw new IllegalStateException("AES is not available", e);
        }
    }

    private Cipher cipher(final int mode) throws GeneralSecurityException {
        final Cipher cipher = Cipher.getInstance(ALGORITHM);
        cipher.init(mode, key);
        return cipher;
    }
}
