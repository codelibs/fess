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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Locale;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link LocaleUtil#toBundleLocale}. Pure function; no container required.
 */
public class LocaleUtilTest {

    @Test
    public void test_toBundleLocale_readsTheScript() {
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocaleUtil.toBundleLocale(Locale.forLanguageTag("zh-Hans")));
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocaleUtil.toBundleLocale(Locale.forLanguageTag("zh-Hans-CN")));
        // the script decides over the region
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocaleUtil.toBundleLocale(Locale.forLanguageTag("zh-Hans-HK")));
        assertEquals(Locale.TRADITIONAL_CHINESE, LocaleUtil.toBundleLocale(Locale.forLanguageTag("zh-Hant")));
        assertEquals(Locale.TRADITIONAL_CHINESE, LocaleUtil.toBundleLocale(Locale.forLanguageTag("zh-Hant-HK")));
        assertEquals(Locale.TRADITIONAL_CHINESE, LocaleUtil.toBundleLocale(Locale.forLanguageTag("zh-Hant-CN")));
    }

    @Test
    public void test_toBundleLocale_readsAScriptGivenAsTheVariant() {
        // Tomcat's default Accept-Language parser hands zh-Hans over as the variant (zh__HANS)
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocaleUtil.toBundleLocale(Locale.of("zh", "", "HANS")));
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocaleUtil.toBundleLocale(Locale.of("zh", "HK", "HANS")));
        assertEquals(Locale.TRADITIONAL_CHINESE, LocaleUtil.toBundleLocale(Locale.of("zh", "", "HANT")));
        assertEquals(Locale.TRADITIONAL_CHINESE, LocaleUtil.toBundleLocale(Locale.of("zh", "CN", "HANT")));
        assertEquals(Locale.TRADITIONAL_CHINESE, LocaleUtil.toBundleLocale(Locale.of("zh", "", "hant")));
    }

    @Test
    public void test_toBundleLocale_readsHongKongAndMacaoAsTraditional() {
        assertEquals(Locale.TRADITIONAL_CHINESE, LocaleUtil.toBundleLocale(Locale.forLanguageTag("zh-HK")));
        assertEquals(Locale.TRADITIONAL_CHINESE, LocaleUtil.toBundleLocale(Locale.forLanguageTag("zh-MO")));
        // a variant that is not a script is not read as one: Hong Kong and Macao still read as traditional
        assertEquals(Locale.TRADITIONAL_CHINESE, LocaleUtil.toBundleLocale(Locale.of("zh", "HK", "FOO")));
        assertEquals(Locale.TRADITIONAL_CHINESE, LocaleUtil.toBundleLocale(Locale.of("zh", "MO", "FOO")));
    }

    @Test
    public void test_toBundleLocale_readsABareZhAndOtherRegionsAsSimplified() {
        // the bundled theme chooses its zh-CN bundle for these, so the messages the server writes follow it
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocaleUtil.toBundleLocale(Locale.CHINESE));
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocaleUtil.toBundleLocale(Locale.forLanguageTag("zh-SG")));
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocaleUtil.toBundleLocale(Locale.forLanguageTag("zh-MY")));
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocaleUtil.toBundleLocale(Locale.of("zh", "", "FOO")));
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocaleUtil.toBundleLocale(Locale.SIMPLIFIED_CHINESE));
    }

    @Test
    public void test_toBundleLocale_readsTaiwanAsTraditional() {
        assertEquals(Locale.TRADITIONAL_CHINESE, LocaleUtil.toBundleLocale(Locale.TRADITIONAL_CHINESE));
        // a variant that is not a script does not change the region
        assertEquals(Locale.TRADITIONAL_CHINESE, LocaleUtil.toBundleLocale(Locale.of("zh", "TW", "FOO")));
    }

    @Test
    public void test_toBundleLocale_readsEveryPortugueseLocaleAsBrazilian() {
        // the only Portuguese bundle is pt_BR, as the bundled theme shows its pt-BR bundle to every Portuguese locale
        assertEquals(LocaleUtil.PORTUGUESE_BRAZIL, LocaleUtil.toBundleLocale(Locale.of("pt")));
        assertEquals(LocaleUtil.PORTUGUESE_BRAZIL, LocaleUtil.toBundleLocale(Locale.of("pt", "PT")));
        assertEquals(LocaleUtil.PORTUGUESE_BRAZIL, LocaleUtil.toBundleLocale(Locale.of("pt", "BR")));
        assertEquals(LocaleUtil.PORTUGUESE_BRAZIL, LocaleUtil.toBundleLocale(Locale.of("pt", "AO")));
        assertEquals(LocaleUtil.PORTUGUESE_BRAZIL, LocaleUtil.toBundleLocale(Locale.forLanguageTag("pt-PT")));
        assertEquals(LocaleUtil.PORTUGUESE_BRAZIL, LocaleUtil.toBundleLocale(Locale.forLanguageTag("pt-Latn-PT")));
        assertEquals(LocaleUtil.PORTUGUESE_BRAZIL, LocaleUtil.toBundleLocale(Locale.forLanguageTag("pt-BR-u-ca-gregory")));
        assertEquals("pt_BR", LocaleUtil.PORTUGUESE_BRAZIL.toString());
    }

    @Test
    public void test_toBundleLocale_doesNotReadAnotherLanguageAsPortuguese() {
        // Galician and Spanish are close to Portuguese but have their own (or no) bundle: left as they are
        assertEquals(Locale.of("gl"), LocaleUtil.toBundleLocale(Locale.of("gl")));
        assertEquals(Locale.of("es", "MX"), LocaleUtil.toBundleLocale(Locale.of("es", "MX")));
        assertEquals(Locale.of("es"), LocaleUtil.toBundleLocale(Locale.of("es")));
    }

    @Test
    public void test_toBundleLocale_leavesOtherLocalesAsTheyAre() {
        assertEquals(Locale.JAPANESE, LocaleUtil.toBundleLocale(Locale.JAPANESE));
        assertEquals(Locale.ENGLISH, LocaleUtil.toBundleLocale(Locale.ENGLISH));
        // a script of another language is not read
        assertEquals(Locale.forLanguageTag("sr-Latn"), LocaleUtil.toBundleLocale(Locale.forLanguageTag("sr-Latn")));
        assertEquals(Locale.ROOT, LocaleUtil.toBundleLocale(Locale.ROOT));
        assertNull(LocaleUtil.toBundleLocale(null));
    }
}
