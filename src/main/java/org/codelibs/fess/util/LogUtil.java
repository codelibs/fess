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

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.apache.logging.log4j.Logger;

/**
 * Helper for writing values that a client supplied into the application log, and for writing a
 * condition that recurs on every request only once.
 *
 * <p>The application log pattern is one event per line ({@code %msg%n}), so a line break inside a
 * logged value ends the event and lets the client start one of its own.</p>
 */
public final class LogUtil {

    /** The longest value logged as is; a longer one is cut and marked. */
    protected static final int MAX_LOGGED_LENGTH = 100;

    /** Control characters, and the Unicode line and paragraph separators that {@code \p{Cntrl}} does not cover. */
    private static final Pattern UNSAFE_PATTERN = Pattern.compile("[\\p{Cntrl}\\u0085\\u2028\\u2029]");

    /** The line separators that JSON leaves as they are, unlike CR and LF, which it writes as {@code \\r} and {@code \\n}. */
    private static final Pattern JSON_LINE_SEPARATOR_PATTERN = Pattern.compile("[\\u0085\\u2028\\u2029]");

    /** How many layers of backslash escapes {@link #queryText(Object)} takes out while it looks for a user name. */
    private static final int MAX_QUERY_UNESCAPES = 3;

    /** A backslash with the character it escapes in the query syntax. */
    private static final Pattern QUERY_ESCAPE_PATTERN = Pattern.compile("\\\\(.)", Pattern.DOTALL);

    /** The {@code logger name:key} pairs already reported by {@link #warnOnce}. */
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    /** The most values {@link #warnOncePerValue} remembers, and so reports, for one key. */
    protected static final int MAX_WARNED_VALUES = 16;

    /** The values already reported by {@link #warnOncePerValue}, per {@code logger name:key} pair. */
    private static final Map<String, Set<String>> WARNED_VALUES = new ConcurrentHashMap<>();

    private LogUtil() {
    }

    /**
     * Makes a client-supplied value safe to embed in a log message: its control characters are replaced by
     * {@code ?} and a value longer than {@value #MAX_LOGGED_LENGTH} characters is cut.
     *
     * @param value the client-supplied value (may be null)
     * @return the value to log, or null if the value is null
     */
    public static String sanitize(final String value) {
        if (value == null) {
            return null;
        }
        final String bounded = value.length() > MAX_LOGGED_LENGTH ? value.substring(0, MAX_LOGGED_LENGTH) + "..." : value;
        return UNSAFE_PATTERN.matcher(bounded).replaceAll("?");
    }

    /**
     * Makes a JSON text safe to write into the application log, where it must not start a line of
     * its own: NEL, LS and PS are replaced by their JSON escape sequences (a backslash, {@code u}
     * and four hex digits), which mean the same inside a JSON string. Unlike {@link #sanitize} the text is neither cut nor
     * otherwise changed, so a query dump stays complete.
     *
     * @param json the JSON text, or an object whose string form is JSON (may be null)
     * @return the text to log
     */
    public static String escapeJsonLineSeparators(final Object json) {
        return JSON_LINE_SEPARATOR_PATTERN.matcher(String.valueOf(json))
                .replaceAll(m -> String.format("\\\\u%04x", (int) m.group().charAt(0)));
    }

    /**
     * Writes a search query to the log without the user information of the URLs in it. A query on the
     * {@code url} field, or a bare URL, carries the URL as it was typed, and a URL can hold a user name and
     * a password ({@code http://user:password@host/}); a log is read by more people than the one who searched.
     *
     * <p>The query syntax escapes the colons and the slashes of a URL ({@code http\://u\:p@host}), which hides it from
     * a scan for {@code ://}, and a query that is escaped again for a retry carries the backslashes twice. A query
     * with a backslash is therefore scanned again with one more layer of escapes taken out, up to
     * {@value #MAX_QUERY_UNESCAPES} times, and is written that way when a user name is found, so only a query that
     * carried one is changed in that respect. See {@link CredentialUrlUtil#removeUserInfoInText(String)} for what is
     * removed.</p>
     *
     * @param query the query, or an object whose string form is the query (may be null)
     * @return the text to log; the query itself when it holds no user information
     */
    public static String queryText(final Object query) {
        final String text = String.valueOf(query);
        String current = text;
        for (int i = 0; i <= MAX_QUERY_UNESCAPES; i++) {
            final String cleaned = CredentialUrlUtil.removeUserInfoInText(current);
            if (cleaned != current) {
                return cleaned;
            }
            if (current.indexOf('\\') < 0) {
                break;
            }
            current = QUERY_ESCAPE_PATTERN.matcher(current).replaceAll("$1");
        }
        return text;
    }

    /**
     * Writes an exception that quotes a search query back to the log, as the parser and the invalid-query exception do
     * ({@code Cannot parse 'url:http://user:password@host/'}), without the user information of the URLs in it and without a
     * stack trace. What is written is the class and the message of the exception and of each cause, in one line.
     *
     * <p>A stack trace is of no use for a query that a user got wrong, and the text of a cause cannot be changed
     * where the trace is written, so the chain is written as text. Each message goes through
     * {@link #queryText(Object)} and then {@link #sanitize(String)}, so a line break in the query does not start a line
     * of its own.</p>
     *
     * @param e the exception (may be null)
     * @return the text to log
     */
    public static String errorText(final Throwable e) {
        if (e == null) {
            return "null";
        }
        final Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        final StringBuilder sb = new StringBuilder();
        for (Throwable t = e; t != null && seen.add(t); t = t.getCause()) {
            if (sb.length() > 0) {
                sb.append(" <- ");
            }
            sb.append(t.getClass().getName()).append(": ").append(sanitize(queryText(t.getMessage())));
        }
        return sb.toString();
    }

    /**
     * Writes {@code message} at WARN the first time {@code key} is seen for {@code logger}, for a
     * condition that is hit on every request but needs to be said only once.
     *
     * <p>The typical case is an anonymous endpoint whose backing plugin is not installed: the same
     * miss recurs on every visit, so a line per request is a log an unauthenticated client can
     * fill, while no line at all leaves the operator with a bare 404 and nothing to explain it.</p>
     *
     * <p>What was reported is remembered for the life of the JVM and shared by every caller, so
     * the key is scoped by the logger name: two classes can use the same key without silencing
     * each other. A webapp redeploy reloads this class and starts over. There is no way to
     * report a key again, so a condition that recovers and comes back is not reported twice.</p>
     *
     * <p>The keys must come from a small fixed set, such as constants, plugin and type names, or
     * a configured value, and never from request data: the set only grows, so a key taken from
     * the request lets a client grow it without bound.</p>
     *
     * <p>The level is WARN and only WARN. ERROR is an operator-notification trigger in Fess, and
     * the conditions reported this way are an installation that is not finished or a setting that
     * is wrong, not a fault at run time. WARN being enabled is checked first, so a call made
     * while it is off does not use up the key: the log level can change at runtime, and the
     * condition should still be reported once WARN is switched on.</p>
     *
     * <p>As with {@link Logger#warn(String, Object...)}, a {@link Throwable} given as the last
     * of {@code params} after all the placeholders are filled is logged as the exception.</p>
     *
     * @param logger the logger to write to
     * @param key the identity of the condition within the logger, from a small fixed set and never request data
     * @param message the log4j message pattern
     * @param params the message parameters
     * @return true if the line was written, false if WARN is disabled or the key was reported before
     */
    public static boolean warnOnce(final Logger logger, final String key, final String message, final Object... params) {
        if (logger.isWarnEnabled() && WARNED.add(logger.getName() + ":" + key)) {
            logger.warn(message, params);
            return true;
        }
        return false;
    }

    /**
     * Writes {@code message} at WARN the first time {@code value} is seen for {@code key} of {@code logger}, for a
     * condition that recurs on every request and is worth saying once for each value it comes with, where the value
     * may come from the request.
     *
     * <p>Unlike the key of {@link #warnOnce}, the value may be client-supplied, so what is remembered is bounded: the
     * value is remembered as {@link #sanitize} makes it, and at most {@value #MAX_WARNED_VALUES} values are remembered
     * for a key. A client can therefore use up the values, but not make the log or the memory grow without bound, and
     * one value it sends does not keep a different one, sent later, from being reported, until the values are used
     * up. Once they are, one more line says so, followed by {@code message} for the first value not reported, so that it
     * still names the condition, and later values are not reported. Concurrent calls may remember a few
     * values more than the limit; that is harmless.</p>
     *
     * <p>The value is only what the line is told apart by; the message is written as given, so a client-supplied
     * value in {@code params} must be passed through {@link #sanitize} by the caller. As with {@link #warnOnce}, WARN
     * being enabled is checked first, so a call made while it is off does not use up a value.</p>
     *
     * @param logger the logger to write to
     * @param key the identity of the condition within the logger, from a small fixed set and never request data
     * @param value the value the condition is reported for once, which may be request data (may be null)
     * @param message the log4j message pattern
     * @param params the message parameters
     * @return true if the line was written, false if WARN is disabled, the value was reported before, or the values
     *         of the key are used up
     */
    public static boolean warnOncePerValue(final Logger logger, final String key, final String value, final String message,
            final Object... params) {
        if (!logger.isWarnEnabled()) {
            return false;
        }
        final Set<String> reported = WARNED_VALUES.computeIfAbsent(logger.getName() + ":" + key, k -> ConcurrentHashMap.newKeySet());
        final String remembered = String.valueOf(sanitize(value));
        if (reported.contains(remembered)) {
            return false;
        }
        if (reported.size() >= MAX_WARNED_VALUES) {
            // the line that ends the reporting carries the condition it is about, as the first value not reported
            final Object[] usedUpParams = new Object[params.length + 2];
            usedUpParams[0] = MAX_WARNED_VALUES;
            usedUpParams[1] = key;
            System.arraycopy(params, 0, usedUpParams, 2, params.length);
            warnOnce(logger, key + ":values_used_up",
                    "{} different values of {} have been logged; further values are not logged. " + message, usedUpParams);
            return false;
        }
        if (reported.add(remembered)) {
            logger.warn(message, params);
            return true;
        }
        return false;
    }

    /**
     * Forgets everything {@link #warnOnce} and {@link #warnOncePerValue} have reported, so that a test can start from a
     * clean state. Production code must not call this: a reported condition is meant to stay reported.
     */
    public static void resetWarnOnce() {
        WARNED.clear();
        WARNED_VALUES.clear();
    }
}
