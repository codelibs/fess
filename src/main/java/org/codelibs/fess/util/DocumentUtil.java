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

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.codelibs.fess.Constants;
import org.codelibs.fess.crawler.entity.ResponseData;
import org.codelibs.fess.crawler.util.CharUtil;
import org.codelibs.fess.taglib.FessFunctions;
import org.lastaflute.web.util.LaRequestUtil;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Utility class for document data manipulation and type conversion.
 * This class provides static methods for extracting typed values from document maps,
 * URL encoding, and other document-related operations. It's designed as a final
 * utility class with only static methods.
 *
 */
public final class DocumentUtil {

    /** Matches a leading "botname:" of a robots directive. */
    private static final Pattern ROBOTS_BOT_PREFIX_PATTERN = Pattern.compile("^\\s*([a-z0-9_-]+)\\s*:");

    /** Robots directives that take a value after a colon; the text before the colon is not a bot name. */
    private static final Set<String> ROBOTS_VALUE_DIRECTIVES =
            Set.of("max-snippet", "max-image-preview", "max-video-preview", "unavailable_after");

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private DocumentUtil() {
        // Utility class - no instantiation
    }

    /**
     * Gets the value of an HTTP response header, ignoring the case of the header name.
     * The crawler copies every response header into the meta data map of the response with the
     * name exactly as the server sent it (e.g. {@code ETag}, {@code Etag} or {@code etag}).
     *
     * @param responseData the response data whose meta data map holds the headers
     * @param name the header name to look up
     * @return the {@code toString()} of the header value, or null if the header is absent
     */
    public static String getHeaderValue(final ResponseData responseData, final String name) {
        if (responseData == null || name == null) {
            return null;
        }
        for (final Map.Entry<String, Object> entry : responseData.getMetaDataMap().entrySet()) {
            if (name.equalsIgnoreCase(entry.getKey())) {
                final Object value = entry.getValue();
                return value != null ? value.toString() : null;
            }
        }
        return null;
    }

    /**
     * Gets the robots directives that apply to every crawler from the value of a robots meta tag or an
     * X-Robots-Tag header, lower-cased. The value is a list of directives separated by commas or by whitespace.
     * A directive that takes a value after a colon ({@code max-image-preview:none}) is returned as a whole.
     * An entry that starts with the name of a crawler ({@code googlebot: noindex}) begins a rule for that
     * crawler, which covers it and the entries after it up to the next crawler name; Fess follows no
     * crawler-specific rule, so those entries are left out.
     * <p>
     * The crawler joins the lines of a repeated X-Robots-Tag header with ", " (HTTP intermediaries may do the
     * same), so {@code googlebot: noindex} followed by a line {@code noindex} cannot be told from a single line
     * {@code googlebot: noindex, noindex}. The rule of a crawler therefore runs to the next crawler name, as
     * Google documents that a user agent applies to the directives after it.
     * </p>
     *
     * @param value the robots meta tag content or X-Robots-Tag header value (may be null)
     * @return the directives that apply to every crawler, in order
     */
    public static List<String> getRobotsDirectives(final String value) {
        if (value == null) {
            return Collections.emptyList();
        }
        final List<String> directives = new ArrayList<>();
        String botName = null;
        for (final String entry : value.toLowerCase(Locale.ROOT).split(",")) {
            final String directive = entry.trim();
            final Matcher botPrefix = ROBOTS_BOT_PREFIX_PATTERN.matcher(directive);
            if (botPrefix.find() && !ROBOTS_VALUE_DIRECTIVES.contains(botPrefix.group(1))) {
                botName = botPrefix.group(1);
            }
            if (botName != null) {
                // a rule for another crawler
                continue;
            }
            // "max-image-preview:none" is one directive; "noindex nofollow" is accepted as two
            for (final String name : directive.contains(":") ? new String[] { directive } : directive.split("\\s+")) {
                if (!name.isEmpty()) {
                    directives.add(name);
                }
            }
        }
        return directives;
    }

    /**
     * Gets a typed value from a document map with a default value.
     *
     * @param <T> the type to convert the value to
     * @param doc the document map to extract the value from
     * @param key the key to look up in the document map
     * @param clazz the class type to convert the value to
     * @param defaultValue the default value to return if the key is not found or conversion fails
     * @return the converted value or the default value if not found
     */
    public static <T> T getValue(final Map<String, Object> doc, final String key, final Class<T> clazz, final T defaultValue) {
        final T value = getValue(doc, key, clazz);
        if (value == null) {
            return defaultValue;
        }
        return value;
    }

    /**
     * Gets a typed value from a document map.
     * Supports conversion to String, Date, Long, Integer, Double, Float, Boolean,
     * List, and String array types. Handles both single values and arrays/lists.
     *
     * @param <T> the type to convert the value to
     * @param doc the document map to extract the value from
     * @param key the key to look up in the document map
     * @param clazz the class type to convert the value to
     * @return the converted value or null if not found or conversion fails
     */
    @SuppressWarnings("unchecked")
    public static <T> T getValue(final Map<String, Object> doc, final String key, final Class<T> clazz) {
        if (doc == null || key == null) {
            return null;
        }

        final Object value = doc.get(key);
        if (value == null) {
            return null;
        }

        if (value instanceof List) {
            if (clazz.isAssignableFrom(List.class)) {
                return (T) value;
            }
            if (clazz.isAssignableFrom(String[].class)) {
                return (T) ((List<?>) value).stream().filter(s -> s != null).map(Object::toString).toArray(n -> new String[n]);
            }

            if (((List<?>) value).isEmpty()) {
                return null;
            }

            return convertObj(((List<?>) value).get(0), clazz);
        }
        if (value instanceof String[]) {
            if (clazz.isAssignableFrom(String[].class)) {
                return (T) value;
            }
            if (clazz.isAssignableFrom(List.class)) {
                final List<String> list = new ArrayList<>();
                Collections.addAll(list, (String[]) value);
                return (T) list;
            }

            if (((String[]) value).length == 0) {
                return null;
            }

            return convertObj(((String[]) value)[0], clazz);
        }

        return convertObj(value, clazz);
    }

    /**
     * Converts an object to the specified type.
     * Supports conversion to String, Date, Long, Integer, Double, Float, and Boolean types.
     *
     * @param <T> the type to convert the value to
     * @param value the value to convert
     * @param clazz the target class type
     * @return the converted value or null if conversion is not supported
     */
    @SuppressWarnings("unchecked")
    private static <T> T convertObj(final Object value, final Class<T> clazz) {
        if (value == null) {
            return null;
        }

        if (clazz.isAssignableFrom(String.class)) {
            return (T) value.toString();
        }
        if (clazz.isAssignableFrom(Date.class)) {
            if (value instanceof Date) {
                return (T) value;
            }
            return (T) FessFunctions.parseDate(value.toString());
        }
        if (clazz.isAssignableFrom(Long.class)) {
            if (value instanceof Long) {
                return (T) value;
            }
            return (T) Long.valueOf(value.toString());
        }
        if (clazz.isAssignableFrom(Integer.class)) {
            if (value instanceof Integer) {
                return (T) value;
            }
            return (T) Integer.valueOf(value.toString());
        }
        if (clazz.isAssignableFrom(Double.class)) {
            if (value instanceof Double) {
                return (T) value;
            }
            return (T) Double.valueOf(value.toString());
        }
        if (clazz.isAssignableFrom(Float.class)) {
            if (value instanceof Float) {
                return (T) value;
            }
            return (T) Float.valueOf(value.toString());
        }
        if (clazz.isAssignableFrom(Boolean.class)) {
            if (value instanceof Boolean) {
                return (T) value;
            }
            return (T) Boolean.valueOf(value.toString());
        }
        return null;
    }

    /**
     * Encodes a URL by encoding non-URL-safe characters.
     * Uses the request's character encoding if available, otherwise defaults to UTF-8.
     * Only encodes characters that are not considered URL-safe according to CharUtil.
     * A "%" that is not followed by two hex digits is not a percent escape, so it is written as "%25";
     * a "%" that starts an escape is left as it is, so an already encoded URL is not encoded twice.
     *
     * @param url the URL to encode
     * @return the encoded URL with non-URL-safe characters properly encoded
     */
    public static String encodeUrl(final String url) {
        final String enc = LaRequestUtil.getOptionalRequest()
                .filter(req -> req.getCharacterEncoding() != null)
                .map(HttpServletRequest::getCharacterEncoding)
                .orElse(Constants.UTF_8);
        final StringBuilder buf = new StringBuilder(url.length() + 100);
        final char[] chars = url.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            final char c = chars[i];
            if (c == '%' && !isPercentEscape(chars, i)) {
                // a "%" that does not start an escape is invalid in a URL, so it is a literal percent sign
                buf.append("%25");
            } else if (CharUtil.isUrlChar(c)) {
                buf.append(c);
            } else {
                try {
                    // URLEncoder writes a space as "+", which a path treats as a literal plus sign
                    buf.append(URLEncoder.encode(String.valueOf(c), enc).replace("+", "%20"));
                } catch (final UnsupportedEncodingException e) {
                    buf.append(c);
                }
            }
        }
        return buf.toString();
    }

    /**
     * Checks whether the "%" at the given position starts a percent escape, that is, is followed by two hex digits.
     *
     * @param chars the characters of the URL
     * @param index the position of the "%"
     * @return true if the "%" is followed by two hex digits
     */
    private static boolean isPercentEscape(final char[] chars, final int index) {
        return index + 2 < chars.length && isHexDigit(chars[index + 1]) && isHexDigit(chars[index + 2]);
    }

    private static boolean isHexDigit(final char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }
}
