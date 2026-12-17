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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.opensearch.config.exbhv.PathMappingBhv;
import org.codelibs.fess.opensearch.config.exentity.PathMapping;
import org.codelibs.fess.script.ScriptEngine;
import org.codelibs.fess.script.ScriptEngineFactory;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.CredentialUrlUtil;
import org.codelibs.fess.util.DocumentUtil;
import org.codelibs.fess.util.LogUtil;
import org.lastaflute.di.core.exception.ComponentNotFoundException;
import org.lastaflute.di.core.factory.SingletonLaContainerFactory;
import org.lastaflute.web.util.LaRequestUtil;

import jakarta.annotation.PostConstruct;

/**
 * Helper class for path mapping configuration.
 */
public class PathMappingHelper extends AbstractConfigHelper {

    /**
     * Default constructor.
     */
    public PathMappingHelper() {
    }

    private static final Logger logger = LogManager.getLogger(PathMappingHelper.class);

    /** Function matcher for encode URL. */
    protected static final String FUNCTION_ENCODEURL_MATCHER = "function:encodeUrl";

    /**
     * Replacement prefixes that name a script engine rather than a URL scheme.
     *
     * <p>Both are valid URI schemes, so the prefix alone cannot tell them apart. These are the
     * script types Fess itself records in settings, so a mapping using one of them and finding no
     * engine is a missing plugin worth reporting, while any other unregistered prefix -
     * <code>http:</code>, <code>https:</code>, <code>file:</code>, <code>ftp:</code>,
     * <code>smb:</code> and the rest - is an ordinary replacement and stays silent.</p>
     */
    protected static final Set<String> SCRIPT_ENGINE_NAMES = Set.of(Constants.DEFAULT_SCRIPT, Constants.LEGACY_SCRIPT);

    /** The most characters that one path mapping may read while it rewrites a text. */
    protected static final long MAX_CHARS_READ_BY_MAPPING = 100_000_000L;

    /** Map of path mappings by process type. */
    protected final Map<String, List<PathMapping>> pathMappingMap = new HashMap<>();

    /** Cached list of path mappings. */
    protected volatile List<PathMapping> cachedPathMappingList = null;

    /**
     * Initializes the path mapping helper.
     */
    @PostConstruct
    public void init() {
        if (logger.isDebugEnabled()) {
            logger.debug("Initializing {}", this.getClass().getSimpleName());
        }
        load();
    }

    @Override
    public int load() {
        final List<String> ptList = getProcessTypeList();

        try {
            final PathMappingBhv pathMappingBhv = ComponentUtil.getComponent(PathMappingBhv.class);
            cachedPathMappingList = pathMappingBhv.selectList(cb -> {
                cb.query().addOrderBy_SortOrder_Asc();
                cb.query().setProcessType_InScope(ptList);
                cb.fetchFirst(ComponentUtil.getFessConfig().getPagePathMappingMaxFetchSizeAsInteger());
            });
            if (logger.isDebugEnabled()) {
                cachedPathMappingList.forEach(e -> {
                    logger.debug("path mapping: {}: {} -> {}", e.getId(), e.getRegex(), e.getReplacement());
                });
            }
            return cachedPathMappingList.size();
        } catch (final ComponentNotFoundException e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Failed to load path mappings.", e);
            }
            cachedPathMappingList = new ArrayList<>();
        } catch (final Exception e) {
            logger.warn("Failed to load path mappings.", e);
        }
        return 0;
    }

    /**
     * Gets the list of process types.
     *
     * @return the list of process types
     */
    protected List<String> getProcessTypeList() {
        final List<String> ptList = new ArrayList<>();
        final String executeType = System.getProperty("lasta.env");
        if (Constants.EXECUTE_TYPE_CRAWLER.equalsIgnoreCase(executeType)) {
            ptList.add(Constants.PROCESS_TYPE_REPLACE);
        } else {
            ptList.add(Constants.PROCESS_TYPE_DISPLAYING);
            ptList.add(Constants.PROCESS_TYPE_BOTH);
        }
        return ptList;
    }

    /**
     * Sets the path mapping list for a session.
     *
     * @param sessionId the session ID
     * @param pathMappingList the path mapping list
     */
    public void setPathMappingList(final String sessionId, final List<PathMapping> pathMappingList) {
        if (sessionId != null) {
            if (pathMappingList != null) {
                pathMappingMap.put(sessionId, pathMappingList);
            } else {
                removePathMappingList(sessionId);
            }
        }
    }

    /**
     * Removes the path mapping list for a session.
     *
     * @param sessionId the session ID
     */
    public void removePathMappingList(final String sessionId) {
        pathMappingMap.remove(sessionId);
    }

    /**
     * Gets the path mapping list for a session.
     *
     * @param sessionId the session ID
     * @return the path mapping list
     */
    public List<PathMapping> getPathMappingList(final String sessionId) {
        if (sessionId == null) {
            return null;
        }
        return pathMappingMap.get(sessionId);
    }

    /**
     * Replaces URL for crawling.
     *
     * @param sessionId the session ID
     * @param url the URL to replace
     * @return the replaced URL
     */
    public String replaceUrl(final String sessionId, final String url) { // for crawling
        final List<PathMapping> pathMappingList = getPathMappingList(sessionId);
        if (pathMappingList == null) {
            return url;
        }
        return replaceUrl(pathMappingList, url);
    }

    /**
     * Replaces URLs in the quoted parts of a text, such as the attribute values of a cached HTML document.
     *
     * @param text the text containing URLs
     * @return the text with replaced URLs
     */
    public String replaceUrls(final String text) {
        if (cachedPathMappingList == null) {
            synchronized (this) {
                if (cachedPathMappingList == null) {
                    init();
                }
            }
        }
        String result = text;
        for (final PathMapping pathMapping : cachedPathMappingList) {
            if (matchUserAgent(pathMapping)) {
                String replacement = pathMapping.getReplacement();
                if (replacement == null) {
                    replacement = StringUtil.EMPTY;
                }
                result = replaceQuotedParts(result, pathMapping.getRegex(), replacement);
            }
        }
        return result;
    }

    /**
     * Applies a path mapping to each part of a text that has a quote on both sides. The part that
     * follows a rewritten one, such as the text of a link, is left as it is.
     *
     * <p>The text is a crawled document of any size, and some regular expressions backtrack over a
     * long part of it for minutes, so the number of characters one mapping may read is limited.</p>
     *
     * @param text the text to rewrite
     * @param regex the regular expression of the path mapping
     * @param replacement the replacement of the path mapping
     * @return the rewritten text, or the given text if the path mapping cannot be applied to it
     */
    protected String replaceQuotedParts(final String text, final String regex, final String replacement) {
        final String[] parts = text.split("\"", -1);
        try {
            final Matcher matcher = Pattern.compile(regex).matcher(StringUtil.EMPTY);
            final long[] remaining = { MAX_CHARS_READ_BY_MAPPING };
            for (int i = 1; i < parts.length - 1; i++) {
                matcher.reset(new LimitedCharSequence(parts[i], remaining));
                if (matcher.find()) {
                    parts[i] = matcher.replaceAll(replacement);
                    i++; // the next part is outside the quotes that were just rewritten
                }
            }
        } catch (final Exception e) {
            LogUtil.warnOnce(logger, "pathMapping:" + regex, "Failed to apply the path mapping \"{}\" to a text: {}", regex,
                    e.getMessage());
            return text;
        }
        return String.join("\"", parts);
    }

    /**
     * Replaces URL for display or URL converter.
     *
     * @param url the URL to replace
     * @return the replaced URL
     */
    public String replaceUrl(final String url) { // for display or url converer
        if (cachedPathMappingList == null) {
            synchronized (this) {
                if (cachedPathMappingList == null) {
                    init();
                }
            }
        }
        return replaceUrl(cachedPathMappingList, url);
    }

    /**
     * Creates a path matcher function for path mapping.
     *
     * @param matcher the regex matcher
     * @param replacement the replacement string
     * @return the path matcher function
     */
    public BiFunction<String, Matcher, String> createPathMatcher(final Matcher matcher, final String replacement) { // for PathMapping
        if (FUNCTION_ENCODEURL_MATCHER.equals(replacement)) {
            return (u, m) -> DocumentUtil.encodeUrl(u);
        }
        final int separatorIndex = replacement.indexOf(':');
        if (separatorIndex <= 0) {
            return (u, m) -> m.replaceAll(replacement);
        }
        final String engineName = replacement.substring(0, separatorIndex);
        final String template = replacement.substring(separatorIndex + 1);
        // The engine is looked up on the first evaluation, not here: engines register during DI
        // post-construction, after these functions are built, so a decision made now would depend
        // on registration order. The decision is then kept, because the registered set no longer
        // changes once startup is over.
        final AtomicReference<BiFunction<String, Matcher, String>> resolvedRef = new AtomicReference<>();
        return (u, m) -> {
            BiFunction<String, Matcher, String> resolved = resolvedRef.get();
            if (resolved == null) {
                resolved = resolveEngineMatcher(engineName, template, replacement);
                resolvedRef.set(resolved);
            }
            return resolved.apply(u, m);
        };
    }

    /**
     * Resolves the engine named by a replacement prefix, falling back to a plain replacement.
     *
     * <p>A replacement containing a colon is far more often an ordinary path mapping such as
     * <code>file:</code> than a script, so every way of failing to reach an engine has to end in
     * the plain replacement, with <code>$1</code> group references as before. Throwing here would
     * leave {@code PathMapping#process} logging a warning and returning the raw URL, which indexes
     * the wrong URL for a mapping that never wanted an engine in the first place.</p>
     *
     * <p>A prefix in {@link #SCRIPT_ENGINE_NAMES} is the exception: that replacement is a script,
     * typically a Groovy one saved before its engine became a plugin. Read as a regular-expression
     * replacement, its <code>${...}</code> is a group reference that does not exist and every URL
     * throws; read literally, every matching URL becomes the script text, which a crawl-time
     * mapping would index. Neither is a mapping anyone wrote, so the URL is left unchanged and the
     * missing engine is reported once, when the mapping is first used.</p>
     *
     * @param engineName the prefix before the first colon
     * @param template the script text after the first colon
     * @param replacement the whole replacement, used when falling back
     * @return the matcher function to use for every evaluation of this replacement
     */
    protected BiFunction<String, Matcher, String> resolveEngineMatcher(final String engineName, final String template,
            final String replacement) {
        ScriptEngine scriptEngine = null;
        try {
            final ScriptEngineFactory scriptEngineFactory = ComponentUtil.getScriptEngineFactory();
            if (scriptEngineFactory.hasScriptEngine(engineName)) {
                scriptEngine = scriptEngineFactory.getScriptEngine(engineName);
            }
        } catch (final Exception e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Failed to load a script engine for {}.", replacement, e);
            }
        }
        if (scriptEngine == null) {
            if (SCRIPT_ENGINE_NAMES.contains(engineName.toLowerCase(Locale.ROOT))) {
                logger.warn("No script engine is registered for {}, so the path mapping \"{}\" is not applied and URLs are left unchanged."
                        + " Install the plugin providing it, such as fess-script-groovy for groovy.", engineName, replacement);
                return (u, m) -> u;
            }
            return (u, m) -> m.replaceAll(replacement);
        }
        final ScriptEngine engine = scriptEngine;
        return (u, m) -> {
            final Map<String, Object> paramMap = new HashMap<>();
            paramMap.put("url", u);
            paramMap.put("matcher", m);
            final Object value = engine.evaluate(template, paramMap);
            if (value == null) {
                return u;
            }
            return value.toString();
        };
    }

    /**
     * Replaces URL using the given path mapping list.
     *
     * @param pathMappingList the path mapping list
     * @param url the URL to replace
     * @return the replaced URL
     */
    protected String replaceUrl(final List<PathMapping> pathMappingList, final String url) {
        String newUrl = url;
        for (final PathMapping pathMapping : pathMappingList) {
            if (matchUserAgent(pathMapping)) {
                newUrl = pathMapping.process(this, newUrl);
            }
        }
        if (logger.isDebugEnabled() && !StringUtil.equals(url, newUrl)) {
            logger.debug("replace: {} -> {}", CredentialUrlUtil.removeUserInfo(url), CredentialUrlUtil.removeUserInfo(newUrl));
        }
        return newUrl;
    }

    /**
     * Checks if the user agent matches the path mapping.
     *
     * @param pathMapping the path mapping
     * @return true if the user agent matches
     */
    protected boolean matchUserAgent(final PathMapping pathMapping) {
        if (!pathMapping.hasUAMathcer()) {
            return true;
        }

        if (SingletonLaContainerFactory.getExternalContext().getRequest() != null) {
            return LaRequestUtil.getOptionalRequest().map(request -> {
                final String userAgent = request.getHeader("user-agent");
                if (StringUtil.isBlank(userAgent)) {
                    return false;
                }

                final Matcher uaMatcher = pathMapping.getUAMatcher(userAgent);
                return uaMatcher != null && uaMatcher.find();
            }).orElse(false);
        }
        return false;
    }

    // counts what a regular expression reads, which is the only way to stop it while it backtracks
    private static final class LimitedCharSequence implements CharSequence {

        private final String value;

        private final long[] remaining;

        private LimitedCharSequence(final String value, final long[] remaining) {
            this.value = value;
            this.remaining = remaining;
        }

        @Override
        public char charAt(final int index) {
            if (--remaining[0] < 0) {
                throw new IllegalStateException("The regular expression takes too long on this text.");
            }
            return value.charAt(index);
        }

        @Override
        public int length() {
            return value.length();
        }

        @Override
        public CharSequence subSequence(final int start, final int end) {
            return value.substring(start, end);
        }

        @Override
        public String toString() {
            return value;
        }
    }
}
