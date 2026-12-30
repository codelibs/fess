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

import static org.codelibs.core.stream.StreamUtil.split;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.catalina.connector.ClientAbortException;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.StringEscapeUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.CoreLibConstants;
import org.codelibs.core.io.CloseableUtil;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.misc.DynamicProperties;
import org.codelibs.fess.Constants;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.crawler.builder.RequestDataBuilder;
import org.codelibs.fess.crawler.client.CrawlerClient;
import org.codelibs.fess.crawler.client.CrawlerClientFactory;
import org.codelibs.fess.crawler.entity.ResponseData;
import org.codelibs.fess.crawler.util.CharUtil;
import org.codelibs.fess.entity.FacetQueryView;
import org.codelibs.fess.entity.HighlightInfo;
import org.codelibs.fess.exception.ContentViewException;
import org.codelibs.fess.helper.UserAgentHelper.UserAgentType;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.DocumentUtil;
import org.codelibs.fess.util.LogUtil;
import org.codelibs.fess.util.LocaleUtil;
import org.codelibs.fess.util.ResourceUtil;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.taglib.function.LaFunctions;
import org.lastaflute.web.response.ActionResponse;
import org.lastaflute.web.response.StreamResponse;
import org.lastaflute.web.ruts.process.ActionRuntime;
import org.lastaflute.web.util.LaRequestUtil;
import org.codelibs.fesen.opensearch.core.common.text.Text;
import org.codelibs.fesen.opensearch.search.fetch.subphase.highlight.HighlightField;

import com.github.jknack.handlebars.Context;
import com.github.jknack.handlebars.Handlebars;
import com.github.jknack.handlebars.Template;
import com.github.jknack.handlebars.io.FileTemplateLoader;

import jakarta.annotation.PostConstruct;
import jakarta.servlet.ServletContext;
import jakarta.servlet.SessionCookieConfig;
import jakarta.servlet.SessionTrackingMode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * Helper class for handling view-related operations in the Fess search system.
 * This class provides utilities for content rendering, URL processing, highlighting,
 * caching, pagination, and user interface functionality.
 *
 */
public class ViewHelper {

    /**
     * Default constructor for ViewHelper.
     */
    public ViewHelper() {
        // Default constructor
    }

    private static final Logger logger = LogManager.getLogger(ViewHelper.class);

    /** Request attribute key for screen width */
    protected static final String SCREEN_WIDTH = "screen_width";

    /** Tablet width threshold for responsive design */
    protected static final int TABLET_WIDTH = 768;

    /** HTTP header name for content disposition */
    protected static final String CONTENT_DISPOSITION = "Content-Disposition";

    /** MIME types of scripts (the JavaScript MIME type list of the MIME Sniffing standard), which are sent as a binary stream by the content proxy. */
    protected static final Set<String> SCRIPT_MIME_TYPES = Set.of("application/ecmascript", "application/javascript",
            "application/x-ecmascript", "application/x-javascript", "text/ecmascript", "text/javascript", "text/javascript1.0",
            "text/javascript1.1", "text/javascript1.2", "text/javascript1.3", "text/javascript1.4", "text/javascript1.5", "text/jscript",
            "text/livescript", "text/x-ecmascript", "text/x-javascript");

    /** Cache key for highlighted cache content */
    protected static final String HL_CACHE = "hl_cache";

    /** Cache key for search queries */
    protected static final String QUERIES = "queries";

    /** Cache key for cache message */
    protected static final String CACHE_MSG = "cache_msg";

    /** A character reference of HTML, such as {@code &amp;} or {@code &#39;}. */
    private static final Pattern CHARACTER_REFERENCE_PATTERN = Pattern.compile("&(?:#[0-9]+|#[xX][0-9a-fA-F]+|[a-zA-Z][a-zA-Z0-9]*);");

    /** The characters a cookie name can have (a token of RFC 6265). */
    private static final Pattern COOKIE_NAME_PATTERN = Pattern.compile("[!#$%&'*+\\-.^_`|~0-9A-Za-z]+");

    /** Pattern for matching local file paths */
    protected static final Pattern LOCAL_PATH_PATTERN = Pattern.compile("^file:/+[a-zA-Z]:");

    /** Pattern for matching shared folder paths */
    protected static final Pattern SHARED_FOLDER_PATTERN = Pattern.compile("^file:/+[^/]\\.");

    /** Ellipsis string for text truncation */
    protected static final String ELLIPSIS = "...";

    /** Whether to encode URL links */
    protected boolean encodeUrlLink = false;

    /** Character encoding for URL links */
    protected String urlLinkEncoding = Constants.UTF_8;

    /** Fields that should be highlighted in search results */
    protected String[] highlightedFields;

    /** Original highlight tag prefix */
    protected String originalHighlightTagPre = "<em>";

    /** Original highlight tag suffix */
    protected String originalHighlightTagPost = "</em>";

    /** Configured highlight tag prefix */
    protected String highlightTagPre;

    /** Configured highlight tag suffix */
    protected String highlightTagPost;

    /** List of facet query views */
    protected final List<FacetQueryView> facetQueryViewList = new ArrayList<>();

    /** Template name for cache content */
    protected String cacheTemplateName = "cache";

    /** HTML-escaped highlight prefix */
    protected String escapedHighlightPre = null;

    /** HTML-escaped highlight suffix */
    protected String escapedHighlightPost = null;

    /** Set of terminal characters for highlighting */
    protected Set<Integer> highlightTerminalCharSet = new HashSet<>();

    /** Action hook for custom processing */
    protected ActionHook actionHook = new ActionHook();

    /** Set of MIME types that should be displayed inline */
    protected final Set<String> inlineMimeTypeSet = new HashSet<>();

    /** Length of text fragment prefix */
    protected int textFragmentPrefixLength;

    /** Length of text fragment suffix */
    protected int textFragmentSuffixLength;

    /** Size of text fragments */
    protected int textFragmentSize;

    /**
     * Initializes the ViewHelper with configuration settings.
     * Sets up highlighting, caching, and other view-related configurations.
     */
    @PostConstruct
    public void init() {
        if (logger.isDebugEnabled()) {
            logger.debug("Initializing {}", this.getClass().getSimpleName());
        }
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        escapedHighlightPre = LaFunctions.h(originalHighlightTagPre);
        escapedHighlightPost = LaFunctions.h(originalHighlightTagPost);
        highlightTagPre = fessConfig.getQueryHighlightTagPre();
        highlightTagPost = fessConfig.getQueryHighlightTagPost();
        highlightedFields = fessConfig.getQueryHighlightContentDescriptionFieldsAsArray();
        for (final int v : fessConfig.getQueryHighlightTerminalCharsAsArray()) {
            highlightTerminalCharSet.add(v);
        }
        try {
            final ServletContext servletContext = ComponentUtil.getComponent(ServletContext.class);
            configureSessionCookie(servletContext, fessConfig);
        } catch (final Throwable t) {
            logger.warn("Failed to configure the session cookie.", t);
        }
        try {
            configureSessionTimeout(ComponentUtil.getComponent(ServletContext.class), fessConfig);
        } catch (final Throwable t) {
            logger.warn("Failed to configure the session timeout.", t);
        }

        split(fessConfig.getQueryFacetQueries(), "\n").of(stream -> stream.map(String::trim).filter(StringUtil::isNotEmpty).forEach(s -> {
            final String[] values = StringUtils.split(s, ":", 2);
            if (values.length != 2) {
                return;
            }
            final FacetQueryView facetQueryView = new FacetQueryView();
            facetQueryView.setTitle(values[0]);
            split(values[1], "\t").of(subStream -> subStream.map(String::trim).filter(StringUtil::isNotEmpty).forEach(v -> {
                final String[] facet = StringUtils.split(v, "=", 2);
                if (facet.length == 2) {
                    facetQueryView.addQuery(facet[0], facet[1]);
                }
            }));
            facetQueryView.init();
            facetQueryViewList.add(facetQueryView);
            if (logger.isDebugEnabled()) {
                logger.debug("loaded {}", facetQueryView);
            }
        }));

        textFragmentPrefixLength = fessConfig.getQueryHighlightTextFragmentPrefixLengthAsInteger();
        textFragmentSuffixLength = fessConfig.getQueryHighlightTextFragmentSuffixLengthAsInteger();
        textFragmentSize = fessConfig.getQueryHighlightTextFragmentSizeAsInteger();

        split(fessConfig.getResponseInlineMimetypes(), ",")
                .of(stream -> stream.map(String::trim).filter(StringUtil::isNotEmpty).forEach(inlineMimeTypeSet::add));
    }

    /**
     * Configures the session cookie ({@code JSESSIONID}) on the given servlet context.
     * Applies the configured session tracking modes and, when {@code session.cookie.secure}
     * is enabled, adds the {@code Secure} attribute (recommended for HTTPS deployments).
     * A {@code session.cookie.name} that is set replaces the name of the cookie.
     * Must be called while the servlet context is still starting (i.e. before it becomes
     * available), which is the only state in which {@link SessionCookieConfig} may be mutated.
     *
     * @param servletContext the servlet context to configure
     * @param fessConfig the configuration holding the session cookie settings
     */
    protected void configureSessionCookie(final ServletContext servletContext, final FessConfig fessConfig) {
        // first, so that a tracking mode that cannot be read does not leave the cookie without it
        if (fessConfig.isSessionCookieSecureEnabled()) {
            servletContext.getSessionCookieConfig().setSecure(true);
        }
        final String cookieName = fessConfig.getSessionCookieName();
        if (StringUtil.isNotBlank(cookieName)) {
            if (COOKIE_NAME_PATTERN.matcher(cookieName.trim()).matches()) {
                servletContext.getSessionCookieConfig().setName(cookieName.trim());
            } else {
                logger.warn("session.cookie.name is not a cookie name, so it is ignored. value={}", cookieName);
            }
        }
        servletContext.setSessionTrackingModes(
                fessConfig.getSessionTrackingModesAsSet().stream().map(SessionTrackingMode::valueOf).collect(Collectors.toSet()));
    }

    /**
     * Sets how long an HTTP session lasts without a request, from {@code session.timeout} in minutes.
     * A blank value leaves the servlet container's value. Like the session cookie, it must be set while
     * the servlet context is still starting.
     *
     * @param servletContext the servlet context to configure
     * @param fessConfig the configuration holding the session timeout
     */
    protected void configureSessionTimeout(final ServletContext servletContext, final FessConfig fessConfig) {
        final String value = fessConfig.getSessionTimeout();
        if (StringUtil.isBlank(value)) {
            return;
        }
        try {
            final int minutes = Integer.parseInt(value.trim());
            if (minutes > 0) {
                servletContext.setSessionTimeout(minutes);
                return;
            }
        } catch (final NumberFormatException e) {
            logger.debug("Failed to parse session.timeout. value={}", value, e);
        }
        logger.warn("session.timeout must be a positive number of minutes, so it is ignored. value={}", value);
    }

    /**
     * Gets the display title for a document.
     * Falls back to filename or URL if title is not available.
     * Applies highlighting if enabled.
     *
     * @param document the document data map
     * @return the content title with optional highlighting
     */
    public String getContentTitle(final Map<String, Object> document) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        String title = DocumentUtil.getValue(document, fessConfig.getIndexFieldTitle(), String.class);
        if (StringUtil.isBlank(title)) {
            title = DocumentUtil.getValue(document, fessConfig.getIndexFieldFilename(), String.class);
            if (StringUtil.isBlank(title)) {
                title = DocumentUtil.getValue(document, fessConfig.getIndexFieldUrl(), String.class);
            }
        }
        final int size = fessConfig.getResponseMaxTitleLengthAsInteger();
        if (size > -1) {
            title = StringUtils.abbreviate(title, size);
        }
        final String value = LaFunctions.h(title);
        if (!fessConfig.isResponseHighlightContentTitleEnabled()) {
            return value;
        }
        return getQuerySet().map(querySet -> {
            final String pattern = querySet.stream().map(LaFunctions::h).map(Pattern::quote).collect(Collectors.joining("|"));
            if (StringUtil.isBlank(pattern)) {
                return null;
            }
            final Matcher matcher = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(value);
            final StringBuffer buf = new StringBuffer(value.length() + 100);
            while (matcher.find()) {
                matcher.appendReplacement(buf, Matcher.quoteReplacement(highlightTagPre + matcher.group(0) + highlightTagPost));
            }
            matcher.appendTail(buf);
            return buf.toString();
        }).orElse(value);
    }

    /**
     * Gets the set of highlight queries from the current request.
     *
     * @return OptionalThing containing the query set
     */
    protected OptionalThing<Set<String>> getQuerySet() {
        return LaRequestUtil.getOptionalRequest()
                .map(req -> ((Set<String>) req.getAttribute(Constants.HIGHLIGHT_QUERIES)))
                .filter(s -> s != null);
    }

    /**
     * Gets the content description from highlighted fields.
     * Returns the first non-blank highlighted field content.
     *
     * @param document the document data map
     * @return the content description with highlighting
     */
    public String getContentDescription(final Map<String, Object> document) {
        for (final String field : highlightedFields) {
            final String text = DocumentUtil.getValue(document, field, String.class);
            if (StringUtil.isNotBlank(text)) {
                return escapeHighlight(text);
            }
        }

        return StringUtil.EMPTY;
    }

    /**
     * Escapes HTML and applies highlighting to text.
     * Handles boundary position detection if enabled.
     *
     * @param text the text to process
     * @return the escaped and highlighted text
     */
    protected String escapeHighlight(final String text) {
        final String escaped = LaFunctions.h(text);
        final String value;
        if (ComponentUtil.getFessConfig().isQueryHighlightBoundaryPositionDetect()) {
            int pos = escaped.indexOf(escapedHighlightPre);
            while (pos >= 0) {
                final int c = escaped.codePointAt(pos);
                if (Character.isISOControl(c) || highlightTerminalCharSet.contains(c)) {
                    break;
                }
                pos--;
            }

            value = escaped.substring(pos + 1);
        } else {
            value = escaped;
        }
        return value.replaceAll(escapedHighlightPre, highlightTagPre).replaceAll(escapedHighlightPost, highlightTagPost);
    }

    /**
     * Removes highlight tags from a string.
     *
     * @param str the string containing highlight tags
     * @return the string with highlight tags removed
     */
    protected String removeHighlightTag(final String str) {
        return str.replaceAll(originalHighlightTagPre, StringUtil.EMPTY).replaceAll(originalHighlightTagPost, StringUtil.EMPTY);
    }

    /**
     * Creates highlight information based on screen width.
     * Adjusts fragment size for mobile devices.
     *
     * @return the highlight information
     */
    public HighlightInfo createHighlightInfo() {
        return LaRequestUtil.getOptionalRequest().map(req -> {
            final HighlightInfo highlightInfo = new HighlightInfo();
            final Integer requestedWidth = parseScreenWidth(req.getParameter(SCREEN_WIDTH));
            if (requestedWidth != null) {
                final int width = requestedWidth;
                updateHighlightInfo(highlightInfo, width);
                final HttpSession session = req.getSession(false);
                if (session != null) {
                    session.setAttribute(SCREEN_WIDTH, width);
                }
            } else {
                final HttpSession session = req.getSession(false);
                if (session != null) {
                    final Integer width = (Integer) session.getAttribute(SCREEN_WIDTH);
                    if (width != null) {
                        updateHighlightInfo(highlightInfo, width);
                    }
                }
            }
            return highlightInfo;
        }).orElse(new HighlightInfo());
    }

    /**
     * Parses the screen width request parameter. A value that is not a number is ignored rather than
     * failing the search.
     *
     * @param value the parameter value (may be null)
     * @return the screen width, or null if there is no usable value
     */
    private Integer parseScreenWidth(final String value) {
        if (StringUtil.isBlank(value)) {
            return null;
        }
        try {
            return Integer.valueOf(value);
        } catch (final NumberFormatException e) {
            // the exception message quotes the value as it was sent
            logger.debug("Ignoring a screen width that is not a number: {}", LogUtil.sanitize(value));
            return null;
        }
    }

    /**
     * Updates highlight information based on screen width.
     * Reduces fragment size for smaller screens.
     *
     * @param highlightInfo the highlight info to update
     * @param width the screen width
     */
    protected void updateHighlightInfo(final HighlightInfo highlightInfo, final int width) {
        if (width < TABLET_WIDTH) {
            float ratio = (float) width / (float) TABLET_WIDTH;
            if (ratio < 0.5) {
                ratio = 0.5f;
            }
            highlightInfo.fragmentSize((int) (highlightInfo.getFragmentSize() * ratio));
        }
    }

    /**
     * Gets the URL link for a document with proper protocol handling.
     * Handles file, SMB, FTP, and HTTP protocols.
     *
     * @param document the document data map
     * @return the processed URL link
     */
    public String getUrlLink(final Map<String, Object> document) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        String url = DocumentUtil.getValue(document, fessConfig.getIndexFieldUrl(), String.class);

        if (StringUtil.isBlank(url)) {
            return "#not-found-" + DocumentUtil.getValue(document, fessConfig.getIndexFieldDocId(), String.class);
        }

        final boolean isSmbUrl = url.startsWith("smb:") || url.startsWith("smb1:");
        final boolean isFtpUrl = url.startsWith("ftp:");
        final boolean isSmbOrFtpUrl = isSmbUrl || isFtpUrl;

        // replacing url with mapping data
        url = ComponentUtil.getPathMappingHelper().replaceUrl(url);

        final boolean isHttpUrl = url.startsWith("http:") || url.startsWith("https:");

        if (isSmbUrl) {
            url = url.replace("smb:", "file:");
            url = url.replace("smb1:", "file:");
        }

        if (isHttpUrl && isSmbOrFtpUrl) {
            //  smb/ftp->http
            // encode
            final StringBuilder buf = new StringBuilder(url.length() + 100);
            for (int i = 0; i < url.length(); i++) {
                final char c = url.charAt(i);
                if (CharUtil.isUrlChar(c)) {
                    buf.append(c);
                } else {
                    // both halves of a surrogate pair are encoded together
                    final String s = Character.toString(url.codePointAt(i));
                    i += s.length() - 1;
                    try {
                        buf.append(URLEncoder.encode(s, urlLinkEncoding));
                    } catch (final UnsupportedEncodingException e) {
                        buf.append(s);
                    }
                }
            }
            url = buf.toString();
        } else if (url.startsWith("file:")) {
            // file, smb/ftp->http
            url = updateFileProtocol(url);

            if (encodeUrlLink) {
                return appendQueryParameter(document, url);
            }

            // decode
            if (!isSmbOrFtpUrl) {
                // file
                try {
                    url = URLDecoder.decode(url.replace("+", "%2B"), urlLinkEncoding);
                } catch (final Exception e) {
                    if (logger.isDebugEnabled()) {
                        logger.warn("Failed to decode url: url={}", url, e);
                    }
                }
            }
        }
        // http, ftp
        // nothing

        return appendQueryParameter(document, url);
    }

    /**
     * Updates file protocol based on user agent type.
     * Handles different browser-specific file protocol formats.
     *
     * @param url the file URL to update
     * @return the updated URL with appropriate file protocol
     */
    protected String updateFileProtocol(String url) {
        final int pos = url.indexOf(':', 5);
        final boolean isLocalFile = pos > 0 && pos < 12;

        final UserAgentType ua = ComponentUtil.getUserAgentHelper().getUserAgentType();
        final DynamicProperties systemProperties = ComponentUtil.getSystemProperties();
        switch (ua) {
        case IE:
            if (isLocalFile) {
                url = url.replaceFirst("file:/+", systemProperties.getProperty("file.protocol.winlocal.ie", "file://"));
            } else {
                url = url.replaceFirst("file:/+", systemProperties.getProperty("file.protocol.ie", "file://"));
            }
            break;
        case FIREFOX:
            if (isLocalFile) {
                url = url.replaceFirst("file:/+", systemProperties.getProperty("file.protocol.winlocal.firefox", "file://"));
            } else {
                url = url.replaceFirst("file:/+", systemProperties.getProperty("file.protocol.firefox", "file://///"));
            }
            break;
        case CHROME:
            if (isLocalFile) {
                url = url.replaceFirst("file:/+", systemProperties.getProperty("file.protocol.winlocal.chrome", "file://"));
            } else {
                url = url.replaceFirst("file:/+", systemProperties.getProperty("file.protocol.chrome", "file://"));
            }
            break;
        case SAFARI:
            if (isLocalFile) {
                url = url.replaceFirst("file:/+", systemProperties.getProperty("file.protocol.winlocal.safari", "file://"));
            } else {
                url = url.replaceFirst("file:/+", systemProperties.getProperty("file.protocol.safari", "file:////"));
            }
            break;
        case OPERA:
            if (isLocalFile) {
                url = url.replaceFirst("file:/+", systemProperties.getProperty("file.protocol.winlocal.opera", "file://"));
            } else {
                url = url.replaceFirst("file:/+", systemProperties.getProperty("file.protocol.opera", "file://"));
            }
            break;
        default:
            if (isLocalFile) {
                url = url.replaceFirst("file:/+", systemProperties.getProperty("file.protocol.winlocal.other", "file://"));
            } else {
                url = url.replaceFirst("file:/+", systemProperties.getProperty("file.protocol.other", "file://"));
            }
            break;
        }
        return url;
    }

    /**
     * Appends query parameters to URLs based on document type.
     * Adds search highlighting for HTML and PDF documents.
     *
     * @param document the document data map
     * @param url the base URL
     * @return the URL with appended query parameters
     */
    protected String appendQueryParameter(final Map<String, Object> document, final String url) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        if (fessConfig.isAppendQueryParameter()) {
            if (url.indexOf('#') >= 0) {
                return url;
            }

            final String mimetype = DocumentUtil.getValue(document, fessConfig.getIndexFieldMimetype(), String.class);
            if (StringUtil.isNotBlank(mimetype)) {
                switch (mimetype) {
                case "text/html":
                    return appendHTMLSearchWord(document, url);
                case "application/pdf":
                    return appendPDFSearchWord(document, url);
                default:
                    break;
                }
            }
        }
        return url;
    }

    /**
     * Appends text fragment parameters to HTML URLs for highlighting.
     *
     * @param document the document data map
     * @param url the HTML URL
     * @return the URL with text fragment parameters
     */
    protected String appendHTMLSearchWord(final Map<String, Object> document, final String url) {
        final TextFragment[] textFragments = (TextFragment[]) document.get(Constants.TEXT_FRAGMENTS);
        if (textFragments != null) {
            final StringBuilder buf = new StringBuilder(1000);
            buf.append(url).append("#:~:");
            for (int i = 0; i < textFragmentSize && i < textFragments.length; i++) {
                buf.append(textFragments[i].toURLString()).append('&');
            }
            return buf.toString();
        }
        return url;
    }

    /**
     * Appends search parameters to PDF URLs for highlighting.
     *
     * @param document the document data map
     * @param url the PDF URL
     * @return the URL with search parameters
     */
    protected String appendPDFSearchWord(final Map<String, Object> document, final String url) {
        return LaRequestUtil.getOptionalRequest().map(req -> (String) req.getAttribute(Constants.REQUEST_QUERIES)).map(queries -> {
            try {
                final StringBuilder buf = new StringBuilder(url.length() + 100);
                buf.append(url).append("#search=%22");
                buf.append(URLEncoder.encode(queries.trim(), Constants.UTF_8));
                buf.append("%22");
                return buf.toString();
            } catch (final UnsupportedEncodingException e) {
                logger.warn("Unsupported encoding.", e);
            }
            return null;
        }).filter(StringUtil::isNotBlank).orElse(url);
    }

    /**
     * Gives the locale the message of a cached page is looked up with. It is read by
     * {@link LocaleUtil#toBundleLocale(Locale)}, so that a Chinese or Portuguese locale that names no country
     * of a bundle ({@code zh-Hans}, {@code zh-Hant}, {@code zh-HK}, a bare {@code zh}, {@code pt}, {@code pt-PT}) finds
     * the message of that language instead of the English one. The user locale is already read so when it comes from the request, but a locale kept in the
     * session (such as one given by the {@code browser_lang} parameter to {@code /api/v2/ui/config}) is not.
     *
     * @param userLocale the locale of the user, may be null
     * @return the locale to look the messages up with; English when there is none
     */
    protected Locale getCacheMessageLocale(final Locale userLocale) {
        return userLocale == null ? Locale.ENGLISH : LocaleUtil.toBundleLocale(userLocale);
    }

    /**
     * Gives the address the message of a cached page names. The crawled address may be an internal one,
     * so path mapping is applied to it as it is to the links of the search results.
     *
     * @param doc the document data map
     * @param locale the locale of the message
     * @return the address to show, or the "unknown" label when the document has none
     */
    protected String getCacheMessageUrl(final Map<String, Object> doc, final Locale locale) {
        final String url = DocumentUtil.getValue(doc, ComponentUtil.getFessConfig().getIndexFieldUrl(), String.class);
        if (url == null) {
            return ComponentUtil.getMessageManager().getMessage(locale, "labels.search_unknown");
        }
        return ComponentUtil.getPathMappingHelper().replaceUrl(url);
    }

    /**
     * Creates cached content with highlighting for a document.
     * Uses Handlebars templates to render the cached content.
     *
     * @param doc the document data map
     * @param queries the search queries for highlighting
     * @return the rendered cache content
     */
    public String createCacheContent(final Map<String, Object> doc, final String[] queries) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final FileTemplateLoader loader = new FileTemplateLoader(ResourceUtil.getViewTemplatePath().toFile());
        final Handlebars handlebars = new Handlebars(loader);

        final Locale locale = getCacheMessageLocale(ComponentUtil.getRequestManager().getUserLocale());
        final String url = getCacheMessageUrl(doc, locale);
        doc.put(fessConfig.getResponseFieldUrlLink(), getUrlLink(doc));
        String createdStr;
        final Date created = DocumentUtil.getValue(doc, fessConfig.getIndexFieldCreated(), Date.class);
        if (created != null) {
            final SimpleDateFormat sdf = new SimpleDateFormat(CoreLibConstants.DATE_FORMAT_ISO_8601_EXTEND);
            createdStr = sdf.format(created);
        } else {
            createdStr = ComponentUtil.getMessageManager().getMessage(locale, "labels.search_unknown");
        }
        doc.put(CACHE_MSG, ComponentUtil.getMessageManager().getMessage(locale, "labels.search_cache_msg", url, createdStr));

        doc.put(QUERIES, queries);

        String cache = DocumentUtil.getValue(doc, fessConfig.getIndexFieldCache(), String.class);
        if (cache != null) {
            final String mimetype = DocumentUtil.getValue(doc, fessConfig.getIndexFieldMimetype(), String.class);
            if (!ComponentUtil.getFessConfig().isHtmlMimetypeForCache(mimetype)) {
                cache = StringEscapeUtils.escapeHtml4(cache);
            }
            cache = ComponentUtil.getPathMappingHelper().replaceUrls(cache);
            if (queries != null && queries.length > 0) {
                doc.put(HL_CACHE, replaceHighlightQueries(cache, queries));
            } else {
                doc.put(HL_CACHE, cache);
            }
        } else {
            doc.put(fessConfig.getIndexFieldCache(), StringUtil.EMPTY);
            doc.put(HL_CACHE, StringUtil.EMPTY);
        }

        try {
            final Template template = handlebars.compile(cacheTemplateName);
            final Context hbsContext = Context.newContext(doc);
            return template.apply(hbsContext);
        } catch (final Exception e) {
            logger.warn("Failed to create a cache response.", e);
        }

        return null;
    }

    /**
     * Replaces search queries with highlighted versions in cached content.
     * Preserves HTML tags while highlighting text content.
     *
     * @param cache the cached content
     * @param queries the search queries to highlight
     * @return the content with highlighted queries
     */
    protected String replaceHighlightQueries(final String cache, final String[] queries) {
        // blank values are dropped and case-insensitive duplicates are merged, so that the work
        // done does not depend on how many values the request repeats
        final Map<String, String> queryMap = new LinkedHashMap<>();
        for (final String query : queries) {
            if (StringUtil.isNotBlank(query)) {
                queryMap.putIfAbsent(foldAsciiCase(query), query);
            }
        }
        if (queryMap.isEmpty()) {
            return cache;
        }
        // longer values first so that they win over their own prefixes in the alternation
        final String regex = queryMap.values()
                .stream()
                .sorted((s1, s2) -> Integer.compare(s2.length(), s1.length()))
                .map(Pattern::quote)
                .collect(Collectors.joining("|"));
        final Pattern queryPattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);

        final StringBuffer buf = new StringBuffer(cache.length() + 100);
        final StringBuffer segBuf = new StringBuffer(1000);
        final Pattern p = Pattern.compile("<[^>]+>");
        final Matcher m = p.matcher(cache);
        // no tag ends after the last '>': searching only up to it keeps each unclosed '<' from being
        // scanned to the end of the content. appendTail() still appends the rest.
        m.region(0, cache.lastIndexOf('>') + 1);
        while (m.find()) {
            segBuf.setLength(0);
            m.appendReplacement(segBuf, StringUtil.EMPTY);
            buf.append(highlightSegment(queryPattern, queryMap, segBuf.toString()));
            buf.append(m.group(0));
        }
        segBuf.setLength(0);
        m.appendTail(segBuf);
        buf.append(highlightSegment(queryPattern, queryMap, segBuf.toString()));
        return buf.toString();
    }

    // the same case folding as Pattern.CASE_INSENSITIVE, which is ASCII only
    private static String foldAsciiCase(final String value) {
        final StringBuilder buf = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            final char c = value.charAt(i);
            buf.append(c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c);
        }
        return buf.toString();
    }

    private String highlightSegment(final Pattern queryPattern, final Map<String, String> queryMap, final String segment) {
        // only the text between character references: a term such as "lt" or "amp" must not split "&lt;" or "&amp;"
        final StringBuilder buf = new StringBuilder(segment.length());
        final Matcher m = CHARACTER_REFERENCE_PATTERN.matcher(segment);
        int start = 0;
        while (m.find()) {
            buf.append(highlightText(queryPattern, queryMap, segment.substring(start, m.start()))).append(m.group());
            start = m.end();
        }
        return buf.append(highlightText(queryPattern, queryMap, segment.substring(start))).toString();
    }

    private String highlightText(final Pattern queryPattern, final Map<String, String> queryMap, final String text) {
        // a single pass, so that the highlight tags inserted here are never scanned again
        return queryPattern.matcher(text).replaceAll(r -> {
            final String matched = r.group();
            final String query = queryMap.getOrDefault(foldAsciiCase(matched), matched);
            return Matcher.quoteReplacement(highlightTagPre + query + highlightTagPost);
        });
    }

    /**
     * Gets the site path for display purposes.
     * Extracts and formats the site path from document URL.
     *
     * @param docMap the document data map
     * @return the formatted site path
     */
    public Object getSitePath(final Map<String, Object> docMap) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final Object siteValue = docMap.get(fessConfig.getIndexFieldSite());
        if (siteValue != null) {
            final String site = siteValue.toString();
            final int size = fessConfig.getResponseMaxSitePathLengthAsInteger();
            if (size > 3) {
                return StringUtils.abbreviate(site, size);
            }
            if (size >= 0) {
                return site;
            }
        }
        final Object urlLink = docMap.get(fessConfig.getResponseFieldUrlLink());
        if (urlLink != null) {
            final String returnUrl;
            final String url = urlLink.toString();
            if (LOCAL_PATH_PATTERN.matcher(url).find() || SHARED_FOLDER_PATTERN.matcher(url).find()) {
                returnUrl = url.replaceFirst("^file:/+", "");
            } else if (url.startsWith("file:")) {
                returnUrl = url.replaceFirst("^file:/+", "/");
            } else {
                returnUrl = url.replaceFirst("^[a-zA-Z0-9]*:/+", "");
            }
            final int size = fessConfig.getResponseMaxSitePathLengthAsInteger();
            if (size > 3) {
                return StringUtils.abbreviate(returnUrl, size);
            }
            return returnUrl;
        }
        return null;
    }

    /**
     * Creates a stream response for document content delivery.
     * Handles content retrieval and streaming to the client.
     *
     * @param doc the document data map
     * @return the stream response containing document content
     * @throws ContentViewException if content cannot be retrieved
     */
    public StreamResponse asContentResponse(final Map<String, Object> doc) {
        if (logger.isDebugEnabled()) {
            logger.debug("writing the content of: {}", doc);
        }
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final CrawlingConfigHelper crawlingConfigHelper = ComponentUtil.getCrawlingConfigHelper();
        final String configId = DocumentUtil.getValue(doc, fessConfig.getIndexFieldConfigId(), String.class);
        if (configId == null) {
            final String docId = DocumentUtil.getValue(doc, fessConfig.getIndexFieldId(), String.class);
            throw new ContentViewException("configId is null in document. docId: " + docId);
        }
        if (configId.length() < 2) {
            throw new ContentViewException("Invalid configId length: " + configId + ". ConfigId must be at least 2 characters long.");
        }
        final CrawlingConfig config = crawlingConfigHelper.getCrawlingConfig(configId);
        if (config == null) {
            throw new ContentViewException("No crawlingConfig: " + configId);
        }
        final String url = DocumentUtil.getValue(doc, fessConfig.getIndexFieldUrl(), String.class);
        final CrawlerClientFactory crawlerClientFactory =
                config.initializeClientFactory(() -> ComponentUtil.getComponent(CrawlerClientFactory.class));
        final CrawlerClient client = crawlerClientFactory.getClient(url);
        if (client == null) {
            throw new ContentViewException("No CrawlerClient: " + configId + ", url: " + url);
        }
        return writeContent(configId, url, client);
    }

    /**
     * Writes content from a crawler client to a stream response.
     *
     * @param configId the configuration ID
     * @param url the document URL
     * @param client the crawler client
     * @return the stream response with document content
     */
    protected StreamResponse writeContent(final String configId, final String url, final CrawlerClient client) {
        final StreamResponse response = new StreamResponse(StringUtil.EMPTY);
        final ResponseData responseData = client.execute(RequestDataBuilder.newRequestData().get().url(url).build());
        if (responseData.getHttpStatusCode() == 404) {
            response.httpStatus(responseData.getHttpStatusCode());
            CloseableUtil.closeQuietly(responseData);
            return response;
        }
        writeFileName(response, responseData);
        writeContentType(response, responseData);
        writeNoCache(response, responseData);
        response.stream(out -> {
            try (final InputStream is = new BufferedInputStream(responseData.getResponseBody())) {
                out.write(is);
            } catch (final IOException e) {
                if (!(e.getCause() instanceof ClientAbortException)) {
                    throw new ContentViewException("Failed to write a content. configId: " + configId + ", url: " + url, e);
                }
            } finally {
                CloseableUtil.closeQuietly(responseData);
            }
            if (logger.isDebugEnabled()) {
                logger.debug("Finished to write {}", url);
            }
        });
        return response;
    }

    /**
     * Writes no-cache headers to the response.
     *
     * @param response the stream response
     * @param responseData the response data
     */
    protected void writeNoCache(final StreamResponse response, final ResponseData responseData) {
        response.header("Pragma", "no-cache");
        response.header("Cache-Control", "no-cache");
        response.header("Expires", "Thu, 01 Dec 1994 16:00:00 GMT");
    }

    /**
     * Writes content disposition header with filename.
     *
     * @param response the stream response
     * @param responseData the response data
     */
    protected void writeFileName(final StreamResponse response, final ResponseData responseData) {
        String charset = responseData.getCharSet();
        if (charset == null) {
            charset = Constants.UTF_8;
        }
        final String url = responseData.getUrl();
        final int pos = url.lastIndexOf('/');
        try {
            final String name;
            if (StringUtil.isNotBlank(responseData.getFileName())) {
                name = responseData.getFileName();
            } else if (pos >= 0 && pos + 1 < url.length()) {
                name = URLDecoder.decode(url.substring(pos + 1), charset);
            } else {
                name = URLDecoder.decode(url, charset);
            }

            final String contentDispositionType;
            if (inlineMimeTypeSet.contains(responseData.getMimeType())) {
                contentDispositionType = "inline";
            } else {
                contentDispositionType = "attachment";
            }

            final String encodedName = URLEncoder.encode(name, Constants.UTF_8).replace("+", "%20");
            final String contentDispositionValue;
            if (name.equals(encodedName)) {
                contentDispositionValue = contentDispositionType + "; filename=\"" + name + "\"";
            } else {
                contentDispositionValue = contentDispositionType + "; filename*=utf-8''" + encodedName;
            }
            if (logger.isDebugEnabled()) {
                logger.debug("ResponseHeader: {}: {}", CONTENT_DISPOSITION, contentDispositionValue);
            }
            response.header(CONTENT_DISPOSITION, contentDispositionValue);
        } catch (final Exception e) {
            logger.warn("Failed to write a filename: {}", responseData, e);
        }
    }

    /**
     * Writes content type header to the response.
     *
     * @param response the stream response
     * @param responseData the response data
     */
    protected void writeContentType(final StreamResponse response, final ResponseData responseData) {
        final String mimeType = responseData.getMimeType();
        if (logger.isDebugEnabled()) {
            logger.debug("mimeType: {}", mimeType);
        }
        if (mimeType == null) {
            response.contentTypeOctetStream();
            return;
        }
        if (isScriptMimeType(mimeType)) {
            response.contentTypeOctetStream();
            return;
        }
        if (mimeType.startsWith("text/")) {
            final String charset = responseData.getCharSet();
            if (charset != null) {
                response.contentType(mimeType + "; charset=" + charset);
                return;
            }
        }
        response.contentType(mimeType);
    }

    /**
     * Checks whether the MIME type is a script type, ignoring case and parameters.
     * Script content is sent as a binary stream so that it is not run from the Fess origin.
     *
     * @param mimeType the MIME type
     * @return true if the MIME type is a script type
     */
    protected boolean isScriptMimeType(final String mimeType) {
        final int index = mimeType.indexOf(';');
        final String type = (index >= 0 ? mimeType.substring(0, index) : mimeType).trim().toLowerCase(Locale.ROOT);
        return SCRIPT_MIME_TYPES.contains(type);
    }

    /**
     * Gets the client IP address from the request.
     * The forwarding headers are honored only when the request comes from a trusted proxy
     * ({@code rate.limit.trusted.proxies}), the same rule the rate limiter uses, so a caller cannot
     * choose the address that is written to the audit and search logs.
     *
     * @param request the HTTP servlet request
     * @return the client IP address
     */
    public String getClientIp(final HttpServletRequest request) {
        return ComponentUtil.getRateLimitHelper().getClientIp(request);
    }

    /**
     * Creates highlighted text from highlight field fragments.
     *
     * @param highlightField the highlight field containing fragments
     * @return the combined highlighted text
     */
    public String createHighlightText(final HighlightField highlightField) {
        final Text[] fragments = highlightField.fragments();
        if (fragments != null && fragments.length != 0) {
            final String[] texts = new String[fragments.length];
            for (int i = 0; i < fragments.length; i++) {
                texts[i] = fragments[i].string();
            }
            final String value = StringUtils.join(texts, ELLIPSIS);
            if (StringUtil.isNotBlank(value) && !ComponentUtil.getFessConfig().endsWithFullstop(value)) {
                return value + ELLIPSIS;
            }
            return value;
        }
        return null;
    }

    /**
     * Creates text fragments from highlight fields for URL fragment navigation.
     *
     * @param fields the highlight fields
     * @return array of text fragments
     */
    public TextFragment[] createTextFragmentsByHighlight(final HighlightField[] fields) {
        final List<TextFragment> list = new ArrayList<>();
        for (final HighlightField field : fields) {
            final Text[] fragments = field.fragments();
            if (fragments != null) {
                for (final Text fragment : fragments) {
                    final String text = fragment.string();
                    if (text.length() > textFragmentPrefixLength + textFragmentSuffixLength) {
                        final String target =
                                text.replace(originalHighlightTagPre, StringUtil.EMPTY).replace(originalHighlightTagPost, StringUtil.EMPTY);
                        if (target.length() > textFragmentPrefixLength + textFragmentSuffixLength) {
                            list.add(new TextFragment(null, target.substring(0, textFragmentPrefixLength),
                                    target.substring(target.length() - textFragmentSuffixLength), null));
                        }
                    }
                }
            }
        }
        return list.toArray(n -> new TextFragment[n]);
    }

    /**
     * Creates text fragments from search queries.
     *
     * @return array of text fragments based on current queries
     */
    public TextFragment[] createTextFragmentsByQuery() {
        return LaRequestUtil.getOptionalRequest().map(req -> {
            @SuppressWarnings("unchecked")
            final Set<String> querySet = (Set<String>) req.getAttribute(Constants.HIGHLIGHT_QUERIES);
            if (querySet != null) {
                return querySet.stream().map(s -> new TextFragment(null, s, null, null)).toArray(n -> new TextFragment[n]);
            }
            return new TextFragment[0];
        }).orElse(new TextFragment[0]);
    }

    /**
     * Adds a facet query view to the list.
     *
     * @param facetQueryView the facet query view to add
     */
    public void addFacetQueryView(final FacetQueryView facetQueryView) {
        facetQueryViewList.add(facetQueryView);
    }

    /**
     * Gets the list of facet query views.
     *
     * @return the list of facet query views
     */
    public List<FacetQueryView> getFacetQueryViewList() {
        return facetQueryViewList;
    }

    /**
     * Adds a MIME type to the inline display set.
     *
     * @param mimeType the MIME type to display inline
     */
    public void addInlineMimeType(final String mimeType) {
        inlineMimeTypeSet.add(mimeType);
    }

    /**
     * Gets the action hook for custom processing.
     *
     * @return the action hook
     */
    public ActionHook getActionHook() {
        return actionHook;
    }

    /**
     * Sets the action hook for custom processing.
     *
     * @param actionHook the action hook to set
     */
    public void setActionHook(final ActionHook actionHook) {
        this.actionHook = actionHook;
    }

    /**
     * Sets whether to encode URL links.
     *
     * @param encodeUrlLink true to encode URL links, false otherwise
     */
    public void setEncodeUrlLink(final boolean encodeUrlLink) {
        this.encodeUrlLink = encodeUrlLink;
    }

    /**
     * Sets the character encoding for URL links.
     *
     * @param urlLinkEncoding the character encoding to use
     */
    public void setUrlLinkEncoding(final String urlLinkEncoding) {
        this.urlLinkEncoding = urlLinkEncoding;
    }

    /**
     * Sets the original highlight tag prefix.
     *
     * @param originalHighlightTagPre the highlight tag prefix
     */
    public void setOriginalHighlightTagPre(final String originalHighlightTagPre) {
        this.originalHighlightTagPre = originalHighlightTagPre;
    }

    /**
     * Sets the original highlight tag suffix.
     *
     * @param originalHighlightTagPost the highlight tag suffix
     */
    public void setOriginalHighlightTagPost(final String originalHighlightTagPost) {
        this.originalHighlightTagPost = originalHighlightTagPost;
    }

    /**
     * Sets the cache template name.
     *
     * @param cacheTemplateName the template name for cache content
     */
    public void setCacheTemplateName(final String cacheTemplateName) {
        this.cacheTemplateName = cacheTemplateName;
    }

    /**
     * Hook class for customizing action processing.
     * Provides extension points for action lifecycle management.
     */
    public static class ActionHook {

        /**
         * Default constructor for ActionHook.
         */
        public ActionHook() {
            // Default constructor
        }

        /**
         * Prologue hook for action processing.
         *
         * @param runtime the action runtime
         * @param func the function to execute
         * @return the action response
         */
        public ActionResponse godHandPrologue(final ActionRuntime runtime, final Function<ActionRuntime, ActionResponse> func) {
            return func.apply(runtime);
        }

        /**
         * Monologue hook for action processing.
         *
         * @param runtime the action runtime
         * @param func the function to execute
         * @return the action response
         */
        public ActionResponse godHandMonologue(final ActionRuntime runtime, final Function<ActionRuntime, ActionResponse> func) {
            return func.apply(runtime);
        }

        /**
         * Epilogue hook for action processing.
         *
         * @param runtime the action runtime
         * @param consumer the consumer to execute
         */
        public void godHandEpilogue(final ActionRuntime runtime, final Consumer<ActionRuntime> consumer) {
            consumer.accept(runtime);
        }

        /**
         * Before hook for action processing.
         *
         * @param runtime the action runtime
         * @param func the function to execute
         * @return the action response
         */
        public ActionResponse hookBefore(final ActionRuntime runtime, final Function<ActionRuntime, ActionResponse> func) {
            return func.apply(runtime);
        }

        /**
         * Finally hook for action processing.
         *
         * @param runtime the action runtime
         * @param consumer the consumer to execute
         */
        public void hookFinally(final ActionRuntime runtime, final Consumer<ActionRuntime> consumer) {
            consumer.accept(runtime);
        }
    }

    /**
     * Represents a text fragment for URL-based text highlighting.
     * Used for creating browser text fragment URLs (#:~:text=...).
     */
    public static class TextFragment {
        /** Optional prefix text before the target */
        private final String prefix;
        /** Start of the target text */
        private final String textStart;
        /** Optional end of the target text */
        private final String textEnd;
        /** Optional suffix text after the target */
        private final String suffix;

        /**
         * Constructs a new TextFragment.
         *
         * @param prefix optional prefix text
         * @param textStart start of the target text
         * @param textEnd optional end of the target text
         * @param suffix optional suffix text
         */
        TextFragment(final String prefix, final String textStart, final String textEnd, final String suffix) {
            this.prefix = prefix;
            this.textStart = textStart == null ? StringUtil.EMPTY : textStart;
            this.textEnd = textEnd;
            this.suffix = suffix;
        }

        /**
         * Converts this text fragment to a URL string parameter.
         *
         * @return the URL-encoded text fragment parameter
         */
        public String toURLString() {
            final StringBuilder buf = new StringBuilder();
            buf.append("text=");
            if (StringUtil.isNotBlank(prefix)) {
                buf.append(encodeToString(prefix)).append("-,");
            }
            buf.append(encodeToString(textStart));
            if (StringUtil.isNotBlank(textEnd)) {
                buf.append(',').append(encodeToString(textEnd));
            }
            if (StringUtil.isNotBlank(suffix)) {
                buf.append(",-").append(encodeToString(suffix));
            }
            return buf.toString();
        }

        /**
         * URL-encodes text for use in text fragment parameters.
         *
         * @param text the text to encode
         * @return the URL-encoded text
         */
        private String encodeToString(final String text) {
            return URLEncoder.encode(text, Constants.CHARSET_UTF_8);
        }
    }
}
