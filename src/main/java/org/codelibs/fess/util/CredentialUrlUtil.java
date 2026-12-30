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

import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Credential handling for operator-configured endpoint URLs: whether one embeds a credential, how
 * to keep one out of a log, and how to report a URL that will not parse without quoting it back.
 *
 * <p>Every provider integration - the built-in OpenSearch embedding client and each external
 * {@code fess-llm-*} / embedding plugin - accepts a user-configured {@code api.url} that may point
 * at a proxy or gateway, and each logs it. This class is the single definition of those rules, so
 * a masking rule added for one provider reaches all of them.</p>
 *
 * <p>What stays with the caller is the <em>remedy</em>: which configuration key to fix and which
 * authentication mechanism to use instead are provider-specific, so the rejection message is built
 * by the provider, not here.</p>
 */
public final class CredentialUrlUtil {

    /** The separator, the name and the {@code =} of a credential-bearing query parameter. */
    private static final String QUERY_PARAM_NAME = "(?i)([?&](?:api[-_]?key|key|token|access[-_]?token)=)";

    /**
     * Matches a credential-bearing query parameter. Names cover the spellings the supported
     * providers document ({@code api_key}, {@code apikey}, {@code api-key}, {@code key},
     * {@code token}, {@code access_token}, {@code access-token}), case-insensitively.
     */
    private static final Pattern CREDENTIAL_QUERY_PARAM_PATTERN = Pattern.compile(QUERY_PARAM_NAME + "[^&]*");

    /**
     * The same parameters inside a free text, where a value also ends at {@code #}, a quote or whitespace, so
     * that a mask never runs on into the next word or line.
     */
    private static final Pattern CREDENTIAL_QUERY_PARAM_IN_TEXT_PATTERN = Pattern.compile(QUERY_PARAM_NAME + "[^&#\"'\\s]+");

    /**
     * Matches RFC 3986 userinfo in a URL authority ({@code scheme://user:pass@host}). Neither
     * userinfo component may contain {@code /}, {@code @}, or whitespace, so the pattern cannot run
     * past the authority into the path and cannot mistake a {@code host:port} authority (no
     * {@code @}) or a later {@code @} in the path for a credential.
     *
     * <p>Excluding whitespace also means this pattern does <em>not</em> match a credential
     * containing a space, which is exactly the shape a mistyped one tends to have. That is why
     * masking must never be the thing a URL's safety rests on - use {@link #hasUserInfo(String)} to
     * refuse the value up front, and treat masking as a backstop.</p>
     *
     * <p>The user part excludes {@code :} and both parts are possessive, so a match is decided in a
     * single pass; letting both parts take {@code :} backtracks quadratically on a long run of
     * colons. What is matched is the same either way: from {@code ://} to the first {@code @}.</p>
     */
    private static final Pattern CREDENTIAL_USER_INFO_PATTERN = Pattern.compile("(://)[^/@\\s:]*+:[^/@\\s]*+@");

    /** The schemes of the file servers, whose crawling paths are used without their userinfo. */
    private static final Pattern FILE_SERVER_SCHEME_PATTERN = Pattern.compile("(?i)(?:smb1?|ftp)");

    /** The userinfo of a crawling path of a file server. It ends at the last "@" of the authority. */
    private static final Pattern FILE_SERVER_USER_INFO_PATTERN = Pattern.compile(FILE_SERVER_SCHEME_PATTERN.pattern() + "://([^/?#]*)@");

    /** Separator between the scheme and the authority of an absolute URL. */
    private static final String SCHEME_SEPARATOR = "://";

    private CredentialUrlUtil() {
        // utility class
    }

    /**
     * Masks credentials embedded in a URL, in both forms one can appear: a credential-bearing query
     * parameter (value replaced with {@code ***}) and RFC 3986 userinfo (replaced with
     * {@code ***:***}).
     *
     * <p>The query-parameter rule covers a credential a <em>working</em> configuration can genuinely
     * carry - several providers document passing the API key as {@code ?key=...} - while the
     * userinfo rule is a backstop for a value that should have been refused by
     * {@link #hasUserInfo(String)} before any log statement rendered it. See
     * {@link #CREDENTIAL_USER_INFO_PATTERN} for why the backstop is not something to rely on.</p>
     *
     * @param url the URL to mask (may be {@code null})
     * @return the URL with credential values replaced by {@code ***}, or {@code null} when the
     *         input is {@code null}
     */
    public static String maskCredentialInUrl(final String url) {
        if (url == null) {
            return null;
        }
        final String withoutUserInfo = CREDENTIAL_USER_INFO_PATTERN.matcher(url).replaceAll("$1***:***@");
        return CREDENTIAL_QUERY_PARAM_PATTERN.matcher(withoutUserInfo).replaceAll("$1***");
    }

    /**
     * Replaces the value of every credential-bearing query parameter in a free text, such as the value of a
     * setting, which can hold several lines. The parameter names are those of
     * {@link #maskCredentialInUrl(String)}. Unlike that method, which takes a single URL, a value ends at
     * {@code &}, {@code #}, a quote or whitespace, and the userinfo of a URL is left as it is (see
     * {@link #removeUserInfoInText(String)}). An empty value stays empty.
     *
     * @param text the text (may be {@code null})
     * @param mask the text that replaces a value
     * @return the text with those values replaced, or {@code null} for {@code null}
     */
    public static String maskCredentialQueryInText(final String text, final String mask) {
        if (text == null) {
            return null;
        }
        return CREDENTIAL_QUERY_PARAM_IN_TEXT_PATTERN.matcher(text).replaceAll("$1" + Matcher.quoteReplacement(mask));
    }

    /**
     * Determines whether {@code url}'s authority carries an RFC 3986 userinfo component, i.e.
     * whether the URL embeds a credential as {@code scheme://user:password@host}.
     *
     * <p>Detection is structural rather than pattern-based, and deliberately not a
     * {@link java.net.URI} parse. The values most worth catching are the ones a parser rejects
     * outright - a raw space in the password, say - and rejecting them yields a
     * {@link URISyntaxException} whose message quotes the credential straight back. A textual scan
     * answers the question for any input at all.</p>
     *
     * <p>The authority is located by delimiter position: it begins after {@code "://"} when what
     * precedes that could be a scheme, after a leading {@code "//"} for a protocol-relative
     * reference, and otherwise at the start of the string; it ends at the first {@code /},
     * {@code ?} or {@code #}. Userinfo is present exactly when that span contains an {@code @}.</p>
     *
     * <p>Each clause exists because a narrower rule missed a real case:</p>
     * <ul>
     * <li>The <em>scheme guard</em> keeps a {@code "://"} that appears after a path character from
     * being read as a scheme delimiter, which would make the text after it look like an
     * authority.</li>
     * <li>The <em>protocol-relative</em> clause catches {@code //user:pw@host}, which a rule
     * requiring {@code "://"} misses entirely.</li>
     * <li>The <em>scheme-less</em> fallback catches a bare {@code user:pw@host}. That is not a
     * valid absolute URI, but it is a credential an operator typed into a URL setting, and the
     * useful answer is to refuse it rather than hand it to the HTTP client - which fails anyway,
     * with the credential in the message.</li>
     * </ul>
     *
     * <p>A plain {@code host:port} carries no {@code @}, and an {@code @} in a path, query or
     * fragment falls outside the authority, so neither is a false positive.</p>
     *
     * @param url the configured URL (may be {@code null})
     * @return {@code true} when the URL has an authority containing a userinfo component
     */
    public static boolean hasUserInfo(final String url) {
        if (url == null) {
            return false;
        }
        final String trimmed = url.trim();
        final int authorityStart;
        final int schemeEnd = trimmed.indexOf(SCHEME_SEPARATOR);
        if (schemeEnd >= 0 && couldBeScheme(trimmed, schemeEnd)) {
            authorityStart = schemeEnd + SCHEME_SEPARATOR.length();
        } else if (trimmed.startsWith("//")) {
            authorityStart = 2;
        } else {
            authorityStart = 0;
        }
        int authorityEnd = trimmed.length();
        for (int i = authorityStart; i < trimmed.length(); i++) {
            final char c = trimmed.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                authorityEnd = i;
                break;
            }
        }
        return authorityStart < authorityEnd && trimmed.lastIndexOf('@', authorityEnd - 1) >= authorityStart;
    }

    /**
     * Removes the userinfo (user:password@ or user@) from the authority of an absolute URL of the
     * form scheme://userinfo@host..., and returns everything else unchanged. For a report that is
     * passed around, such as a CSV download, where {@link #maskCredentialInUrl(String)} is the wrong
     * tool: it leaves a userinfo without a colon, and it rewrites credential-looking query
     * parameters too.
     *
     * <p>Only a URL with a real scheme followed by "://" is touched. A value without one (a data
     * store's configId:name, a bare path, a protocol-relative reference) is returned as it is, as is
     * a URL whose only at sign is in the path, query or fragment. The scan is a single pass over
     * delimiters, with no backtracking, so a very long value costs time linear in its length.</p>
     *
     * @param url the URL (may be {@code null})
     * @return the URL without the userinfo, the URL itself when it has none, or {@code null} for
     *         {@code null}
     */
    public static String removeUserInfo(final String url) {
        if (url == null) {
            return null;
        }
        final int schemeEnd = url.indexOf(SCHEME_SEPARATOR);
        if (schemeEnd <= 0 || !isScheme(url, schemeEnd)) {
            return url;
        }
        final int authorityStart = schemeEnd + SCHEME_SEPARATOR.length();
        int authorityEnd = url.length();
        for (int i = authorityStart; i < authorityEnd; i++) {
            final char c = url.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                authorityEnd = i;
                break;
            }
        }
        final int at = url.lastIndexOf('@', authorityEnd - 1);
        if (at < authorityStart) {
            return url;
        }
        return url.substring(0, authorityStart) + url.substring(at + 1);
    }

    /**
     * Removes the userinfo from every absolute URL in a free text, such as a stack trace, where a
     * URL that failed is quoted back in an exception message. Each {@code scheme://authority} found
     * loses its userinfo by the same rule as {@link #removeUserInfo(String)}, applied in place: the
     * text is copied only when a userinfo is removed, and is returned as it is otherwise.
     *
     * <p>The authority of a URL in a text ends at the first {@code /}, {@code ?}, {@code #} or line
     * break, so a password that holds a space (which no delimiter can bound) is still removed. A
     * line that quotes an authority without a path and then holds an at sign later on loses the text
     * up to that sign; hiding a credential is preferred to keeping such a line intact. The scan is
     * linear in the length of the text.</p>
     *
     * @param text the text (may be {@code null})
     * @return the text without the userinfo of the URLs in it, the text itself when it has none, or
     *         {@code null} for {@code null}
     */
    public static String removeUserInfoInText(final String text) {
        return removeUserInfoInText(text, scheme -> true);
    }

    /**
     * Removes the userinfo from the {@code smb:}, {@code smb1:} and {@code ftp:} URLs in a text, such as a
     * crawling path of a file crawl configuration, and leaves every other URL as it is. The scheme is matched
     * ignoring case; otherwise the rules are those of {@link #removeUserInfoInText(String)}. For a regular
     * expression, use {@link #removeFileServerUserInfo(String, String)}.
     *
     * @param text the text (may be {@code null})
     * @return the text without the userinfo of those URLs, the text itself when it has none, or {@code null} for
     *         {@code null}
     */
    public static String removeFileServerUserInfo(final String text) {
        return removeUserInfoInText(text, scheme -> FILE_SERVER_SCHEME_PATTERN.matcher(scheme).matches());
    }

    /**
     * Removes from the path patterns of a file crawl configuration the userinfo that its {@code smb:},
     * {@code smb1:} and {@code ftp:} crawling paths have, so that they match the URLs that are crawled without it.
     *
     * <p>Where a userinfo is cannot be told from a regular expression: the {@code @} of
     * {@code smb://.*@eaDir.*} is a part of a file name. So only a userinfo that one of the paths has is removed,
     * where a pattern writes it between {@code ://} (or {@code :\/\/}) and {@code @}, each character escaped or
     * not. A userinfo that a pattern writes as a regular expression of its own stays.</p>
     *
     * @param patterns the patterns, one per line (may be {@code null})
     * @param paths the crawling paths, one per line, where a line that starts with {@code #} is a comment (may be
     *            {@code null})
     * @return the patterns without those userinfos, the patterns themselves when the paths have none, or
     *         {@code null} for {@code null}
     */
    public static String removeFileServerUserInfo(final String patterns, final String paths) {
        if (patterns == null || paths == null) {
            return patterns;
        }
        // the longest first: of "u:p" and "u:p@ss", the former would take only a part of the latter
        final String userInfos = Arrays.stream(paths.split("[\r\n]"))
                .map(line -> FILE_SERVER_USER_INFO_PATTERN.matcher(line.trim()))
                .filter(Matcher::lookingAt)
                .map(matcher -> matcher.group(1))
                .sorted(Comparator.comparingInt(String::length).reversed())
                .map(CredentialUrlUtil::toEscapableRegex)
                .collect(Collectors.joining("|"));
        if (userInfos.isEmpty()) {
            return patterns;
        }
        return Pattern.compile("(?<=://|:\\\\/\\\\/)(?:" + userInfos + ")@").matcher(patterns).replaceAll("");
    }

    /** A regular expression of the text in which each character may be written with a backslash before it. */
    private static String toEscapableRegex(final String text) {
        return text.codePoints().mapToObj(c -> "\\\\?" + Pattern.quote(Character.toString(c))).collect(Collectors.joining());
    }

    private static String removeUserInfoInText(final String text, final Predicate<String> schemeFilter) {
        if (text == null) {
            return null;
        }
        int separator = text.indexOf(SCHEME_SEPARATOR);
        if (separator < 0) {
            return text;
        }
        final int length = text.length();
        StringBuilder sb = null;
        int copied = 0;
        int scanned = 0;
        while (separator >= 0) {
            int schemeStart = separator;
            while (schemeStart > scanned && isSchemeChar(text.charAt(schemeStart - 1))) {
                schemeStart--;
            }
            while (schemeStart < separator && !isAsciiLetter(text.charAt(schemeStart))) {
                schemeStart++;
            }
            final int authorityStart = separator + SCHEME_SEPARATOR.length();
            int authorityEnd = authorityStart;
            int at = -1;
            while (authorityEnd < length) {
                final char c = text.charAt(authorityEnd);
                if (c == '/' || c == '?' || c == '#' || c == '\r' || c == '\n') {
                    break;
                }
                if (c == ':' && text.startsWith("//", authorityEnd + 1)) {
                    // a URL without a path that is followed by another URL ("robots.txt of http://host is unavailable: http://user:pw@host/a"):
                    // this authority ends before the scheme of the next one, which is then stripped in its turn
                    while (authorityEnd > authorityStart && isSchemeChar(text.charAt(authorityEnd - 1))) {
                        authorityEnd--;
                    }
                    break;
                }
                if (c == '@') {
                    at = authorityEnd;
                }
                authorityEnd++;
            }
            // the same rule as removeUserInfo: a scheme before "://" and an at sign in the authority
            if (at >= 0 && schemeStart < separator && schemeFilter.test(text.substring(schemeStart, separator))) {
                if (sb == null) {
                    sb = new StringBuilder(length);
                }
                sb.append(text, copied, authorityStart);
                copied = at + 1;
            }
            scanned = authorityEnd;
            separator = text.indexOf(SCHEME_SEPARATOR, authorityEnd);
        }
        if (sb == null) {
            return text;
        }
        return sb.append(text, copied, length).toString();
    }

    private static boolean isAsciiLetter(final char c) {
        return c < 128 && Character.isLetter(c);
    }

    private static boolean isSchemeChar(final char c) {
        return c < 128 && Character.isLetterOrDigit(c) || c == '+' || c == '-' || c == '.';
    }

    private static boolean isScheme(final String url, final int end) {
        if (!Character.isLetter(url.charAt(0)) || url.charAt(0) > 127) {
            return false;
        }
        for (int i = 1; i < end; i++) {
            final char c = url.charAt(i);
            final boolean letterOrDigit = c < 128 && Character.isLetterOrDigit(c);
            if (!letterOrDigit && c != '+' && c != '-' && c != '.') {
                return false;
            }
        }
        return true;
    }

    /**
     * Returns whether {@code [0, end)} of {@code url} could be a URI scheme, i.e. holds no
     * character that would place it in a path, query or fragment instead.
     *
     * <p>Deliberately permissive rather than the exact RFC 3986 scheme grammar: a value that only
     * <em>nearly</em> looks like a scheme should still have the text after {@code "://"} treated as
     * an authority and scanned for a credential. Being wrong in that direction costs a refused
     * configuration that could never have worked; being wrong the other way leaks one.</p>
     *
     * @param url the URL being inspected
     * @param end exclusive end index of the candidate scheme
     * @return true when nothing in the span rules out a scheme
     */
    private static boolean couldBeScheme(final String url, final int end) {
        for (int i = 0; i < end; i++) {
            final char c = url.charAt(i);
            if (c == '/' || c == '?' || c == '#' || c == '@') {
                return false;
            }
        }
        return true;
    }

    /**
     * Builds the replacement for an {@link IllegalArgumentException} raised while a request URI is
     * being constructed from a configured URL.
     *
     * <p>That exception quotes the offending URI verbatim and carries a {@link URISyntaxException}
     * that quotes it again, so it leaks a configured credential through every channel at once: the
     * message, the throwable attached to a log statement, and the cause chain every upstream handler
     * renders.</p>
     *
     * <p>The replacement carries no part of the URL, not even a masked one:
     * {@link #maskCredentialInUrl(String)} is at its least reliable here, because a URL reaches this
     * path only by containing a character the patterns exclude. What is left is the name of the
     * setting to look at plus the parser's own reason and index, which {@link URISyntaxException}
     * keeps separate from the offending input. There is no cause, so nothing downstream can recover
     * the raw URI.</p>
     *
     * @param configKey the configuration property the URL was read from, named so an operator knows
     *            what to inspect
     * @param e the exception raised while constructing the request URI (may be {@code null})
     * @return the replacement exception to throw in place of {@code e}
     */
    public static IllegalArgumentException invalidUrlException(final String configKey, final IllegalArgumentException e) {
        final StringBuilder buf = new StringBuilder("Invalid URL configured in ").append(configKey);
        if (e != null && e.getCause() instanceof final URISyntaxException syntaxException) {
            if (syntaxException.getReason() != null) {
                buf.append(": ").append(syntaxException.getReason());
            }
            if (syntaxException.getIndex() >= 0) {
                buf.append(" at index ").append(syntaxException.getIndex());
            }
        }
        return new IllegalArgumentException(buf.toString());
    }
}
