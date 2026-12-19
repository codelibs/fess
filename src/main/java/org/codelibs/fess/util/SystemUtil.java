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

import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.codelibs.fess.Constants;
import org.codelibs.fess.mylasta.direction.FessConfig;

/**
 * This class provides system-related utility methods.
 * It extends {@link org.codelibs.core.lang.SystemUtil} and adds
 * methods specific to the Fess application.
 */
public class SystemUtil extends org.codelibs.core.lang.SystemUtil {

    private static final String DEFAULT_SENSITIVE_PATTERN = ".*password.*|.*secret.*|.*key.*|.*token.*|.*credential.*|.*auth.*|.*private.*";

    private static volatile Pattern sensitivePattern;

    /** The start of a {@code -D<name>=<value>} JVM option, with the quote that may open the whole option. */
    // the name is bounded so that a long line of "-D" without "=" costs linear time
    private static final Pattern JVM_PROPERTY_OPTION = Pattern.compile("([\"']?)-D([^=\\s]{1,256})=");

    /**
     * Private constructor to prevent instantiation.
     */
    private SystemUtil() {
    }

    /**
     * Gets the HTTP address of the search engine.
     *
     * @return The search engine HTTP address.
     */
    public static String getSearchEngineHttpAddress() {
        return System.getProperty(Constants.FESS_SEARCH_ENGINE_HTTP_ADDRESS);
    }

    /**
     * Determines whether this JVM is the crawler process.
     *
     * @return {@code true} when it was started to run a crawl
     */
    public static boolean isCrawlerProcess() {
        return Constants.TRUE.equalsIgnoreCase(System.getProperty("fess." + Constants.EXECUTE_TYPE_CRAWLER + ".process"));
    }

    /**
     * Determines whether this JVM is the main webapp process, as opposed to one of the short-lived
     * child processes (crawler, thumbnail, suggest and chunk) that also boot the same container to
     * run a single job and exit. Each child process is started with its own
     * {@code -Dfess.<type>.process=true} system property; the webapp process sets none of them.
     *
     * @return {@code true} when none of the job-process markers is set
     */
    public static boolean isWebappProcess() {
        return !Stream
                .of(Constants.EXECUTE_TYPE_CRAWLER, Constants.EXECUTE_TYPE_THUMBNAIL, Constants.EXECUTE_TYPE_SUGGEST,
                        Constants.EXECUTE_TYPE_CHUNK)
                .anyMatch(type -> Constants.TRUE.equalsIgnoreCase(System.getProperty("fess." + type + ".process")));
    }

    /**
     * Gets the compiled pattern for matching sensitive property/environment variable keys.
     * The pattern is read from the system property 'app.log.sensitive.property.pattern'.
     * If not set, a default pattern matching common sensitive key names is used.
     *
     * @return The compiled Pattern for sensitive key matching
     */
    private static Pattern getSensitivePattern() {
        if (sensitivePattern == null) {
            synchronized (SystemUtil.class) {
                if (sensitivePattern == null) {
                    final String patternStr = System.getProperty(FessConfig.APP_LOG_SENSITIVE_PROPERTY_PATTERN, DEFAULT_SENSITIVE_PATTERN);
                    sensitivePattern = Pattern.compile(patternStr, Pattern.CASE_INSENSITIVE);
                }
            }
        }
        return sensitivePattern;
    }

    /**
     * Masks sensitive values for logging purposes.
     * Keys matching the pattern defined in 'app.log.sensitive.property.pattern' system property
     * and keys of webhook URLs will have their values replaced with "********". Any other value keeps only the userinfo of the URLs
     * in it removed, as {@link CredentialUrlUtil#removeUserInfoInText(String)} does, since a URL setting such
     * as an {@code api.url} can carry a credential although its name is not sensitive.
     *
     * @param key The key name to check
     * @param value The value to potentially mask
     * @return The masked value if the key matches a sensitive pattern, otherwise the value without URL userinfo
     */
    public static String maskSensitiveValue(final String key, final String value) {
        if (key == null || value == null) {
            return value;
        }
        if (ConfigEnvUtil.isConfigEnvName(key) || isSensitiveName(key)) {
            return "********";
        }
        return CredentialUrlUtil.removeUserInfoInText(maskSensitiveJvmOptions(value));
    }

    /**
     * Masks the value of one JVM argument when it is a sensitive {@code -D<name>=<value>} option: everything
     * after the first {@code =} is replaced, so a value that holds spaces is masked whole. An option is
     * sensitive when its name is one that {@link #maskSensitiveValue(String, String)} masks.
     * <p>Any other argument keeps only the userinfo of the URLs in it removed, as
     * {@link CredentialUrlUtil#removeUserInfoInText(String)} does.</p>
     *
     * @param arg one JVM argument, as {@code RuntimeMXBean#getInputArguments()} returns it, may be {@code null}
     * @return the argument with the value replaced with "********" when the option is sensitive and not empty,
     *         otherwise the argument without URL userinfo
     */
    public static String maskSensitiveJvmArgument(final String arg) {
        if (arg == null || !arg.startsWith("-D")) {
            return CredentialUrlUtil.removeUserInfoInText(arg);
        }
        final int pos = arg.indexOf('=');
        if (pos < 0 || pos == arg.length() - 1) {
            return arg;
        }
        final String name = arg.substring(2, pos);
        if (!isSensitiveName(name)) {
            return CredentialUrlUtil.removeUserInfoInText(arg);
        }
        return "-D" + name + "=********";
    }

    /**
     * Masks the values of the sensitive {@code -D<name>=<value>} options in a value that carries JVM options,
     * such as the environment variable {@code FESS_JAVA_OPTS}, or in a line a child process prints. An option is
     * sensitive when its name is one that {@link #maskSensitiveValue(String, String)} masks. A value ends as
     * {@link #replaceJvmOptionValues(String, Pattern, Predicate, UnaryOperator)} describes.
     * The DEBUG dump of a child process prints its environment; without this a secret given as
     * {@code -Dfess.config.<key>} is printed there although its property line is masked.
     *
     * @param text a value holding JVM options, may be {@code null}
     * @return the text with the value of every sensitive option replaced with "********"
     */
    public static String maskSensitiveJvmOptions(final String text) {
        return replaceJvmOptionValues(text, JVM_PROPERTY_OPTION, SystemUtil::isSensitiveName,
                value -> value.isEmpty() ? value : "********");
    }

    /**
     * Replaces the values of the sensitive {@code -D<name>=<value>} options in a text. A value ends at the next
     * ASCII white space outside quotes, so a value quoted in whole or in part is replaced whole, and the quote that
     * closes a whole quoted option is kept. This is not a shell parser: an unterminated quote takes the rest of
     * the text.
     *
     * @param text a text holding JVM options, may be {@code null}
     * @param optionStart matches {@code -D<name>=}, with the quote that may open the whole option as the first
     *        group and the name as the second
     * @param isSensitive tells by its name whether the value of an option is replaced
     * @param mask gives the replacement of a value
     * @return the text with the values replaced
     */
    public static String replaceJvmOptionValues(final String text, final Pattern optionStart, final Predicate<String> isSensitive,
            final UnaryOperator<String> mask) {
        if (text == null || !text.contains("-D")) {
            return text;
        }
        final Matcher matcher = optionStart.matcher(text);
        final StringBuilder buf = new StringBuilder(text.length());
        int copied = 0;
        int from = 0;
        while (matcher.find(from)) {
            final int valueStart = matcher.end();
            if (isSensitive.test(matcher.group(2))) {
                final int valueEnd = findOptionValueEnd(text, valueStart, matcher.group(1));
                buf.append(text, copied, valueStart).append(mask.apply(text.substring(valueStart, valueEnd)));
                copied = valueEnd;
                from = valueEnd;
            } else {
                from = valueStart;
            }
        }
        return buf.append(text, copied, text.length()).toString();
    }

    private static int findOptionValueEnd(final String text, final int valueStart, final String optionQuote) {
        // the quote that is open at the current position, or 0
        char quote = optionQuote.isEmpty() ? 0 : optionQuote.charAt(0);
        int end = valueStart;
        for (; end < text.length(); end++) {
            final char c = text.charAt(end);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                }
            } else if (c == ' ' || c >= '\t' && c <= '\r') {
                // the ASCII white space that the JVM and the shell split options at
                break;
            } else if (c == '"' || c == '\'') {
                quote = c;
            }
        }
        // "-D<name>=<value>": keep the quote that closes the whole option
        final boolean closesOption =
                !optionQuote.isEmpty() && quote == 0 && end > valueStart && text.charAt(end - 1) == optionQuote.charAt(0);
        return closesOption ? end - 1 : end;
    }

    private static boolean isSensitiveName(final String name) {
        // a webhook URL holds its credential in its path, which the name pattern does not tell
        return getSensitivePattern().matcher(name).matches() || SecretKeyUtil.isWebhookUrls(name);
    }
}
