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

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Moves stored values from one cipher key to another. Only a value the old key reads and the new
 * key does not is changed, so converting twice changes nothing.
 */
final class KeyConverter {

    private static final Pattern STORED = Pattern.compile("\\{cipher\\}([0-9a-f]+)");

    private final StoredValueCipher oldCipher;

    private final StoredValueCipher newCipher;

    /**
     * The result of converting a text.
     *
     * @param text the text, with the converted values replaced and everything else as it was
     * @param converted the number of values the old key had written
     * @param current the number of values the new key had already written
     * @param unreadable the number of values neither key, or both, could read; they are left alone
     */
    record Conversion(String text, int converted, int current, int unreadable) {
    }

    KeyConverter(final StoredValueCipher oldCipher, final StoredValueCipher newCipher) {
        this.oldCipher = oldCipher;
        this.newCipher = newCipher;
    }

    /**
     * Converts every {@code {cipher}} value in a text.
     *
     * @param text a field or a line that may hold such values
     * @return the result
     */
    Conversion convert(final String text) {
        final Matcher matcher = STORED.matcher(text);
        final StringBuilder result = new StringBuilder();
        int converted = 0;
        int current = 0;
        int unreadable = 0;
        while (matcher.find()) {
            final Optional<String> old = oldCipher.read(matcher.group(1));
            final boolean readByNew = newCipher.read(matcher.group(1)).isPresent();
            String replacement = matcher.group();
            if (old.isPresent() && !readByNew) {
                replacement = "{cipher}" + newCipher.encrypt(old.get());
                converted++;
            } else if (old.isEmpty() && readByNew) {
                current++;
            } else {
                unreadable++;
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return new Conversion(result.toString(), converted, current, unreadable);
    }

    /**
     * Converts the user code of a signed-in user, which is the encrypted user name. The code of a
     * guest is a random ID, which no key reads.
     *
     * @param code a user code
     * @return the code under the new key, or empty if the old key did not make this one
     */
    Optional<String> userCode(final String code) {
        if (newCipher.read(code).isPresent()) {
            return Optional.empty();
        }
        return oldCipher.read(code).filter(name -> !name.isEmpty()).map(newCipher::encrypt);
    }
}
