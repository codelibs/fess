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
package org.codelibs.fess.helper;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.tika.language.detect.LanguageDetector;
import org.apache.tika.language.detect.LanguageResult;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.DocumentUtil;
import org.codelibs.fesen.opensearch.script.Script;

import jakarta.annotation.PostConstruct;

/**
 * Helper class for language detection.
 */
public class LanguageHelper {
    private static final Logger logger = LogManager.getLogger(LanguageHelper.class);

    /** An array of language fields. */
    protected String[] langFields;

    /** An array of supported languages. */
    protected String[] supportedLanguages;

    /** The language detector. */
    protected LanguageDetector detector;

    /** The maximum text length for language detection. */
    protected int maxTextLength;

    /** The share of kana among the kana and kanji of a text from which its kana are folded before detection. */
    protected double kanaFoldingRatio = 0.2d;

    /**
     * Default constructor.
     */
    public LanguageHelper() {
        // do nothing
    }

    /**
     * Initializes the helper.
     */
    @PostConstruct
    public void init() {
        if (logger.isDebugEnabled()) {
            logger.debug("Initializing {}", this.getClass().getSimpleName());
        }
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        langFields = fessConfig.getIndexerLanguageFieldsAsArray();
        supportedLanguages = fessConfig.getSupportedLanguagesAsArray();
        maxTextLength = fessConfig.getIndexerLanguageDetectLengthAsInteger();
    }

    /**
     * Updates a document with language information.
     *
     * @param doc The document to update.
     */
    public void updateDocument(final Map<String, Object> doc) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        String language = getSupportedLanguage(DocumentUtil.getValue(doc, fessConfig.getIndexFieldLang(), String.class));
        if (language == null) {
            for (final String f : langFields) {
                if (doc.containsKey(f)) {
                    language = detectLanguage(DocumentUtil.getValue(doc, f, String.class));
                    if (language != null) {
                        if (logger.isDebugEnabled()) {
                            logger.debug("set {} to lang field", language);
                        }
                        doc.put(fessConfig.getIndexFieldLang(), language);
                        break;
                    }
                }
            }
            if (language == null) {
                return;
            }
        } else {
            // A language the document brings with it -- <html lang="zh-CN">, a configured default lang --
            // is written the way supported.languages writes it, zh_CN. The text is copied below to the field
            // of the normalized tag, content_zh-cn, so lang carries that tag too, as it does for a detected
            // language; otherwise lang:zh-cn does not find the document.
            final Object value = doc.get(fessConfig.getIndexFieldLang());
            // "zh" says no script, and no analyzer is defined for content_zh: the text decides
            final String bareLanguage = language;
            if ("zh".equals(bareLanguage)) {
                language = detectChineseLanguage(doc);
            }
            if (value instanceof String) {
                doc.put(fessConfig.getIndexFieldLang(), language);
            } else if (value instanceof final List<?> values) {
                // lang is a list on a document saved from the admin screen or API (index.admin.array.fields)
                final String resolved = language;
                doc.put(fessConfig.getIndexFieldLang(), values.stream().map(v -> {
                    if (v instanceof final String s) {
                        final String supported = getSupportedLanguage(s);
                        if (supported != null) {
                            return supported.equals(bareLanguage) ? resolved : supported;
                        }
                    }
                    return v;
                }).collect(Collectors.toList()));
            }
        }

        copyLanguageFields(doc, language);
    }

    /**
     * Returns the Chinese language of a document that is only tagged as "zh". Simplified Chinese is assumed
     * when the text is not recognized as Chinese.
     *
     * @param doc The document.
     * @return zh-cn or zh-tw, or zh when supported.languages has no Chinese of that form.
     */
    protected String detectChineseLanguage(final Map<String, Object> doc) {
        for (final String f : langFields) {
            if (doc.containsKey(f)) {
                final String language = detectLanguage(DocumentUtil.getValue(doc, f, String.class));
                if (language != null && language.startsWith("zh-")) {
                    return language;
                }
            }
        }
        return Objects.requireNonNullElse(getSupportedLanguage("zh_CN"), "zh");
    }

    /**
     * Puts back the language fields of a document read from the index, before it is written to the
     * index again as a whole.
     * <p>
     * The fields such as {@code content_ja} are left out of {@code _source} by the index mapping, so a
     * document read from the index does not have them, and storing it as it is drops them from the
     * index. They are copied again from the language the document holds; no language is detected,
     * because the document keeps the language it was indexed with.
     * </p>
     *
     * @param doc The document read from the index.
     */
    public void restoreLanguageFields(final Map<String, Object> doc) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final String language = getSupportedLanguage(DocumentUtil.getValue(doc, fessConfig.getIndexFieldLang(), String.class));
        if (language != null) {
            copyLanguageFields(doc, language);
        }
    }

    /**
     * Copies the language fields of a document into the fields of the given language, leaving a field
     * the document already has.
     *
     * @param doc The document.
     * @param language The normalized tag of a supported language.
     */
    protected void copyLanguageFields(final Map<String, Object> doc, final String language) {
        for (final String f : langFields) {
            final String lf = f + "_" + language;
            if (doc.containsKey(f) && !doc.containsKey(lf)) {
                doc.put(lf, doc.get(f));
                if (logger.isDebugEnabled()) {
                    logger.debug("add {} field", lf);
                }
            }
        }
    }

    /**
     * Detects the language of a text.
     *
     * @param text The text to detect the language from.
     * @return The detected language.
     */
    public String detectLanguage(final String text) {
        if (StringUtil.isBlank(text)) {
            return null;
        }
        final String target = getDetectText(text);
        final LanguageResult result;
        // the detector keeps the text it is given until the result is read, and the crawler threads share it
        synchronized (detector) {
            result = detector.detect(target);
        }
        if (logger.isDebugEnabled()) {
            logger.debug("detected lang:{}({}) from {}", result, result.getRawScore(), target);
        }
        return getSupportedLanguage(result.getLanguage());
    }

    /**
     * Returns the text to be used for language detection.
     *
     * @param text The original text.
     * @return The text for language detection.
     */
    protected String getDetectText(final String text) {
        final String result;
        if (text.length() <= maxTextLength) {
            result = text;
        } else {
            result = text.substring(0, maxTextLength);
        }
        return foldKana(result.replaceAll("\\s+", " "));
    }

    /**
     * Folds the kana of a Japanese text the way the language profiles of the bundled detector were built.
     * <p>
     * The Optimaize profiles were generated from text in which every character of the hiragana block was
     * written as U+3042 and every character of the katakana block as U+30A2, but the detector takes its
     * n-grams from the text as it is given. Unfolded kana match no profile, so a Japanese text was
     * classified by its kanji alone, which the zh-CN and zh-TW profiles cover better, or by the Latin
     * words in it.
     * </p>
     * <p>
     * A text is folded only when kana make up at least {@code kanaFoldingRatio} of its kana and kanji,
     * so that Chinese quoting a Japanese title or brand name is detected as it was.
     * </p>
     *
     * @param text The text for language detection.
     * @return The text with its kana folded, or the text itself.
     */
    protected String foldKana(final String text) {
        int kana = 0;
        int han = 0;
        for (int i = 0; i < text.length(); i++) {
            final Character.UnicodeScript script = Character.UnicodeScript.of(text.charAt(i));
            if (script == Character.UnicodeScript.HIRAGANA || script == Character.UnicodeScript.KATAKANA) {
                kana++;
            } else if (script == Character.UnicodeScript.HAN) {
                han++;
            }
        }
        if (kana == 0 || kana < (kana + han) * kanaFoldingRatio) {
            return text;
        }
        final StringBuilder buf = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            final char c = text.charAt(i);
            final Character.UnicodeBlock block = Character.UnicodeBlock.of(c);
            if (block == Character.UnicodeBlock.HIRAGANA) {
                buf.append('あ');
            } else if (block == Character.UnicodeBlock.KATAKANA) {
                buf.append('ア');
            } else {
                buf.append(c);
            }
        }
        return buf.toString();
    }

    /**
     * Returns the supported language for a given language.
     * <p>
     * The same language reaches this method written more than one way: the detector reports
     * zh-CN, a document may carry zh_CN of its own, and supported.languages is written in the
     * java locale form because it also names the languages the user interface offers. So the tag
     * is matched without regard to case or to the separator before the region.
     * </p>
     * <p>
     * What comes back is the normalized tag, not the configured spelling: the index declares
     * content_zh-cn, and query.language.mapping resolves a request locale to the same value.
     * Copying the content into content_zh_CN would put it in a field nothing searches.
     * </p>
     *
     * @param lang The language to check.
     * @return The supported language, or null if not supported.
     */
    protected String getSupportedLanguage(final String lang) {
        if (StringUtil.isBlank(lang)) {
            return null;
        }
        final String normalized = normalizeLanguageTag(lang);
        for (final String l : supportedLanguages) {
            if (normalizeLanguageTag(l).equals(normalized)) {
                return normalizeLanguageTag(l);
            }
        }
        return null;
    }

    /**
     * Reduces a language tag to the form the comparison is made on: lower case, and hyphen as the
     * separator before the region.
     *
     * @param lang The language tag.
     * @return The normalized tag.
     */
    protected String normalizeLanguageTag(final String lang) {
        return lang.toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * Sets the language detector.
     *
     * @param detector The language detector.
     */
    public void setDetector(final LanguageDetector detector) {
        this.detector = detector;
    }

    /**
     * Creates a script for updating a document, followed by the statements that keep its language
     * fields. See {@link #appendReindexScript(String)}.
     *
     * @param doc The document. Not used: the language is read from the indexed document by the
     *            script, so that a language changed since the document was read is honored.
     * @param code The script code.
     * @return The script.
     */
    public Script createScript(final Map<String, Object> doc, final String code) {
        return new Script(appendReindexScript(code));
    }

    /**
     * Appends the statements of {@link #getReindexScriptSource()} to the code of an update script.
     * <p>
     * An update rebuilds the document from {@code _source}, which does not hold the language fields
     * such as {@code content_ja}, so every update script has to copy them again; without them the
     * document is no longer found through the analyzer of its language.
     * </p>
     * <p>
     * The statements are joined with a semicolon unless the code already ends with one or with a
     * closing brace: painless rejects an empty statement.
     * </p>
     *
     * @param code The script code.
     * @return The code followed by the statements that copy the language fields.
     */
    public String appendReindexScript(final String code) {
        final String statements = buildLanguageFieldScript();
        final String body = code == null ? StringUtil.EMPTY : code.strip();
        final String script;
        if (statements == null) {
            script = body;
        } else if (body.isEmpty() || body.endsWith(";") || endsWithBlock(body)) {
            script = body + statements;
        } else {
            script = body + ";" + statements;
        }
        if (logger.isDebugEnabled()) {
            logger.debug("update script: {}", script);
        }
        return script;
    }

    /**
     * Tells whether the code ends with the closing brace of a block ({@code if(x){y}}), after which painless
     * takes the next statement as it is. A brace that closes an array initializer
     * ({@code ctx._source.label=new String[]{"a"}}) ends an expression: a statement must follow a semicolon.
     * Braces inside a string literal are ignored.
     *
     * @param code The script code, stripped.
     * @return true if the code ends with the closing brace of a block.
     */
    protected boolean endsWithBlock(final String code) {
        if (!code.endsWith("}")) {
            return false;
        }
        // Braces inside a string literal do not count. The stack keeps, for each open brace, whether it opens an array initializer.
        final ArrayDeque<Boolean> openers = new ArrayDeque<>();
        char quote = 0;
        char prev = 0; // the last significant char outside a literal
        boolean lastWasInitializer = false;
        for (int i = 0; i < code.length(); i++) {
            final char c = code.charAt(i);
            if (quote != 0) {
                if (c == '\\') {
                    i++;
                } else if (c == quote) {
                    quote = 0;
                }
                continue;
            }
            if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '{') {
                openers.push(prev == ']');
            } else if (c == '}') {
                lastWasInitializer = !openers.isEmpty() && openers.pop();
            }
            if (!Character.isWhitespace(c)) {
                prev = c;
            }
        }
        return !lastWasInitializer;
    }

    /**
     * Returns the script statements that copy the language fields of a document into the fields of its
     * language, for a reindex or an update.
     * <p>
     * The language is taken from the document the way {@link #restoreLanguageFields(Map)} takes it: the
     * first value of a list, matched as {@link #getSupportedLanguage(String)} matches it. A document
     * indexed before the language tag was normalized holds {@code zh_CN}, and its text belongs in
     * {@code content_zh-cn}, which the analyzer of the language is mapped to. A language that is not
     * supported gets no field, as at indexing time.
     * </p>
     *
     * @return The reindex script source.
     */
    public String getReindexScriptSource() {
        final String statements = buildLanguageFieldScript();
        // nothing to copy; a declaration is a statement painless accepts on its own and after others
        return statements != null ? statements : "def docLang=null";
    }

    /**
     * Builds the statements of {@link #getReindexScriptSource()}. The script holds no double quote or
     * backslash, because the reindex request is built by putting it into a JSON string as it is.
     *
     * @return The statements, or null if there is no language field or no supported language.
     */
    protected String buildLanguageFieldScript() {
        if (langFields == null || supportedLanguages == null) {
            return null;
        }
        final String languages = Arrays.stream(supportedLanguages)
                .filter(StringUtil::isNotBlank)
                .map(this::normalizeLanguageTag)
                .filter(l -> l.matches("[a-z0-9-]+"))
                .distinct()
                .map(l -> "'" + l + "'")
                .collect(Collectors.joining(","));
        if (langFields.length == 0 || languages.isEmpty()) {
            return null;
        }
        final String langField = ComponentUtil.getFessConfig().getIndexFieldLang();
        final String code = Arrays.stream(langFields)
                .map(f -> "ctx._source['" + f + "_'+docLang]=ctx._source['" + f + "']")
                .collect(Collectors.joining(";"));
        // lang is a list on a document saved on the search list screen (index.admin.array.fields), and
        // its first value is the language, as DocumentUtil#getValue takes it
        final String script =
                "def docLang=ctx._source['" + langField + "'];" + "if(docLang instanceof List){docLang=docLang.isEmpty()?null:docLang[0]}"
                        + "if(docLang instanceof String){docLang=docLang.toLowerCase(Locale.ROOT).replace('_','-');" + "if([" + languages
                        + "].contains(docLang)){" + code + "}}";
        if (logger.isDebugEnabled()) {
            logger.debug("reindex script: {}", script);
        }
        return script;
    }

}
