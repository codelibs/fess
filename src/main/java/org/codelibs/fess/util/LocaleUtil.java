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

import java.util.Locale;

/**
 * Utility methods for the locale of a request.
 */
public final class LocaleUtil {

    /** The Brazilian Portuguese locale, the one Portuguese message bundle ({@code fess_message_pt_BR}). */
    public static final Locale PORTUGUESE_BRAZIL = Locale.of("pt", "BR");

    private LocaleUtil() {
    }

    /**
     * Reads a locale as the locale of a message bundle. The bundles are named by language and country for the two
     * languages that come in more than one form ({@code fess_message_zh_CN}, {@code fess_message_zh_TW},
     * {@code fess_message_pt_BR}), and so are the locales of the label types, so a Portuguese or Chinese locale that is
     * not one of those names ({@code pt}, {@code pt-PT}, {@code zh-Hans}, {@code zh-Hant}, {@code zh-HK}, a bare
     * {@code zh} or {@code zh-SG}) would miss every bundle and fall back to English. This reads it as the bundled theme
     * chooses between its bundles, so a page and the messages the server writes for it are in the same language.
     *
     * <p>Portuguese: the only bundle is Brazilian ({@code pt_BR}), so any Portuguese locale is read as it.</p>
     *
     * <p>Chinese: the script decides when there is one: simplified is {@code zh_CN} and traditional is {@code zh_TW},
     * as {@code SystemHelper#normalizeLang} reads {@code zh-Hans} and {@code zh-Hant}. Without a script,
     * {@code zh-HK}, {@code zh-MO} and {@code zh-TW} are traditional, and any other Chinese locale is simplified
     * ({@code normalizeLang} reads these regions and {@code zh-SG} the same way, but leaves the rest as {@code zh}). The servlet container
     * may hand the script over as the variant ({@code zh-Hans} as {@code zh__HANS}, the form Tomcat's default
     * Accept-Language parser gives), so a variant that is {@code Hans} or {@code Hant} is read as the script when the
     * locale has none; any other variant is not.</p>
     *
     * <p>A locale of another language is returned as it is.</p>
     *
     * @param locale the locale of the request, may be null
     * @return {@link #PORTUGUESE_BRAZIL} for a Portuguese locale, {@link Locale#SIMPLIFIED_CHINESE} or
     *         {@link Locale#TRADITIONAL_CHINESE} for a Chinese locale, otherwise the given locale itself (null for null)
     */
    public static Locale toBundleLocale(final Locale locale) {
        if (locale == null) {
            return null;
        }
        switch (locale.getLanguage()) {
        case "pt":
            return PORTUGUESE_BRAZIL;
        case "zh":
            return toChineseBundleLocale(locale);
        default:
            return locale;
        }
    }

    /**
     * Reads a Chinese locale that names a script as the locale of that script, so that the script decides before
     * the region: {@code zh-Hans-HK} is simplified although Hong Kong writes traditional characters. The search
     * language is chosen from the result. A locale without a script, and a locale of another language, is returned
     * as it is.
     *
     * @param locale the locale of the request, may be null
     * @return {@link Locale#SIMPLIFIED_CHINESE} for Hans, {@link Locale#TRADITIONAL_CHINESE} for Hant, otherwise the
     *         given locale itself (null for null)
     */
    public static Locale toScriptLocale(final Locale locale) {
        if (locale == null || !"zh".equals(locale.getLanguage())) {
            return locale;
        }
        final String script = getChineseScript(locale);
        if ("Hans".equalsIgnoreCase(script)) {
            return Locale.SIMPLIFIED_CHINESE;
        }
        if ("Hant".equalsIgnoreCase(script)) {
            return Locale.TRADITIONAL_CHINESE;
        }
        return locale;
    }

    private static String getChineseScript(final Locale locale) {
        final String script = locale.getScript();
        if (script.isEmpty()) {
            final String variant = locale.getVariant();
            if ("Hans".equalsIgnoreCase(variant) || "Hant".equalsIgnoreCase(variant)) {
                return variant;
            }
        }
        return script;
    }

    private static Locale toChineseBundleLocale(final Locale locale) {
        final String script = getChineseScript(locale);
        final String country = locale.getCountry();
        // traditional: the script Hant, or no script and a region that writes it; everything else (Hans, zh, zh-SG, ...) is simplified
        if ("Hant".equalsIgnoreCase(script) || script.isEmpty() && ("HK".equals(country) || "MO".equals(country) || "TW".equals(country))) {
            return Locale.TRADITIONAL_CHINESE;
        }
        return Locale.SIMPLIFIED_CHINESE;
    }
}
