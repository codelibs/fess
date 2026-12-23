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
package org.codelibs.fess.filter;

import java.io.IOException;
import java.util.Locale;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.fess.api.v2.V2EnvelopeWriter;
import org.codelibs.fess.helper.BotChallengeHelper;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LocaleUtil;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Filter that asks a client for a pass before it may run a search (experimental, off by default).
 *
 * <p>A request for a path of {@code bot.challenge.paths} that carries no valid pass cookie is answered with 403: a challenge
 * page for a page request, or a JSON body for an API request. The challenge script reports its solution to
 * {@link BotChallengeHelper#VERIFY_PATH}, which sets the pass cookie. See {@link BotChallengeHelper}.</p>
 *
 * <p>It must be mapped before {@code staticThemeFilter}, which answers the search page of a static theme without calling
 * the rest of the chain.</p>
 */
public class BotChallengeFilter implements Filter {

    private static final Logger logger = LogManager.getLogger(BotChallengeFilter.class);

    /** A context path that is safe to write into HTML, JSON and a cookie path as it is. */
    private static final Pattern SAFE_CONTEXT_PATH = Pattern.compile("[A-Za-z0-9/_.~-]*");

    /**
     * Creates a new instance of BotChallengeFilter.
     */
    public BotChallengeFilter() {
        // Default constructor
    }

    @Override
    public void doFilter(final ServletRequest request, final ServletResponse response, final FilterChain chain)
            throws IOException, ServletException {
        if (!isAvailable()) {
            chain.doFilter(request, response);
            return;
        }
        final BotChallengeHelper helper = ComponentUtil.getBotChallengeHelper();
        if (!helper.isEnabled()) {
            chain.doFilter(request, response);
            return;
        }

        final HttpServletRequest httpRequest = (HttpServletRequest) request;
        final HttpServletResponse httpResponse = (HttpServletResponse) response;
        final String path = getPath(httpRequest);

        if (BotChallengeHelper.VERIFY_PATH.equals(path)) {
            handleVerify(helper, httpRequest, httpResponse);
            return;
        }
        final boolean apiRequest = isApiPath(path);
        if (!helper.isGatedPath(path) || helper.hasValidPass(httpRequest) || helper.isExempt(httpRequest, apiRequest)) {
            chain.doFilter(request, response);
            return;
        }

        if (logger.isDebugEnabled()) {
            logger.debug("Bot challenge required: path={}", path);
        }
        if (apiRequest) {
            sendJsonChallenge(httpRequest, httpResponse);
        } else {
            sendPageChallenge(helper, httpRequest, httpResponse);
        }
    }

    /**
     * Tells whether the application is up. A request that arrives before it is, or while it shuts down, is not checked.
     *
     * @return true when the components can be looked up
     */
    protected boolean isAvailable() {
        return ComponentUtil.available();
    }

    /**
     * Gets the path of the request without the context path, in the form the servlet container resolved it.
     *
     * @param request the request
     * @return the path
     */
    protected String getPath(final HttpServletRequest request) {
        final String servletPath = request.getServletPath() == null ? "" : request.getServletPath();
        final String pathInfo = request.getPathInfo() == null ? "" : request.getPathInfo();
        return servletPath + pathInfo;
    }

    /**
     * Tells whether a path is one of an API, which is answered with JSON and can be exempted by an access token. The
     * classic API plugin serves its search and suggest APIs outside {@code /api/}.
     *
     * @param path the path without the context path
     * @return true for an API path
     */
    protected boolean isApiPath(final String path) {
        return path.startsWith("/api/") || "/json".equals(path) || path.startsWith("/json/") || "/suggest".equals(path)
                || path.startsWith("/suggest/");
    }

    /**
     * Answers the report of the challenge script: sets the pass cookie when the answer holds.
     *
     * @param helper the helper
     * @param request the request
     * @param response the response
     * @throws IOException if the response cannot be written
     */
    protected void handleVerify(final BotChallengeHelper helper, final HttpServletRequest request, final HttpServletResponse response)
            throws IOException {
        setNoStore(response);
        if (!"POST".equals(request.getMethod())) {
            response.setHeader("Allow", "POST");
            writeJson(response, HttpServletResponse.SC_METHOD_NOT_ALLOWED, "{\"error\":\"method_not_allowed\"}");
            return;
        }
        final String pass =
                helper.verify(request, request.getParameter("challenge"), request.getParameter("nonce"), request.getParameter("webdriver"));
        if (pass == null) {
            writeJson(response, HttpServletResponse.SC_FORBIDDEN, "{\"error\":\"verification_failed\"}");
            return;
        }
        final StringBuilder cookie = new StringBuilder();
        cookie.append(BotChallengeHelper.COOKIE_NAME).append('=').append(pass);
        cookie.append("; Path=").append(getCookiePath(request));
        cookie.append("; Max-Age=").append(helper.getTtlSeconds());
        cookie.append("; HttpOnly; SameSite=Lax");
        // as for the other cookies of Fess: a proxy that ends TLS says so in X-Forwarded-Proto
        if (request.isSecure() || "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"))) {
            cookie.append("; Secure");
        }
        response.addHeader("Set-Cookie", cookie.toString());
        writeJson(response, HttpServletResponse.SC_OK, "{\"ok\":true}");
    }

    /**
     * Answers a request for a page with the challenge page. Its short texts (the one the script shows while it computes,
     * the one it shows when the check fails, and the one for a browser without JavaScript) are written in the language
     * of {@code Accept-Language}, as the messages of the other pages are, and English without it. The language bundle
     * that answers names its own language, so the page is not labelled with a language its texts are not in. Only the
     * first language of the header is read, and the language that the user chose in the console is not: by design.
     *
     * @param helper the helper
     * @param request the request
     * @param response the response
     * @throws IOException if the response cannot be written
     */
    protected void sendPageChallenge(final BotChallengeHelper helper, final HttpServletRequest request, final HttpServletResponse response)
            throws IOException {
        final String contextPath = getSafeContextPath(request);
        final String challenge = helper.createChallenge(request.getHeader("User-Agent"));
        final Locale locale = LocaleUtil.toBundleLocale(V2EnvelopeWriter.messageLocale(request));
        setNoStore(response);
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("text/html;charset=UTF-8");
        response.setHeader("X-Robots-Tag", "noindex, nofollow");
        response.setHeader("Content-Security-Policy", "default-src 'none'; script-src 'self'; connect-src 'self'");
        response.getWriter()
                .write("<!DOCTYPE html>\n<html lang=\"" + getPageText(locale, "labels.bot_challenge_lang")
                        + "\"><head><meta charset=\"utf-8\"><meta name=\"robots\" content=\"noindex,nofollow\">"
                        + "<title>Fess</title></head><body data-challenge=\"" + challenge + "\" data-bits=\"" + helper.getDifficultyBits()
                        + "\" data-verify=\"" + contextPath + BotChallengeHelper.VERIFY_PATH + "\" data-checking=\""
                        + getPageText(locale, "labels.bot_challenge_checking") + "\" data-failed=\""
                        + getPageText(locale, "labels.bot_challenge_failed") + "\"><noscript>"
                        + getPageText(locale, "labels.bot_challenge_noscript") + "</noscript><script src=\"" + contextPath
                        + BotChallengeHelper.SCRIPT_PATH + "\"></script></body></html>\n");
    }

    /**
     * Gets a text of the challenge page, escaped to be written as HTML text or as the value of an attribute.
     *
     * @param locale the locale to read the text in
     * @param key the key of the text
     * @return the escaped text
     */
    private String getPageText(final Locale locale, final String key) {
        return escapeHtml(getMessage(locale, key));
    }

    /**
     * Gets a text of the challenge page as the label bundles have it.
     *
     * @param locale the locale to read the text in
     * @param key the key of the text
     * @return the text
     */
    protected String getMessage(final Locale locale, final String key) {
        return ComponentUtil.getMessageManager().getMessage(locale, key);
    }

    /**
     * Escapes a text to be written as HTML text or as the value of a double-quoted or single-quoted attribute.
     *
     * @param text the text
     * @return the escaped text
     */
    protected String escapeHtml(final String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    /**
     * Answers a request for an API with a JSON body. The client sends the user to {@code challenge_url}, which is a page
     * that serves the challenge, and then retries.
     *
     * @param request the request
     * @param response the response
     * @throws IOException if the response cannot be written
     */
    protected void sendJsonChallenge(final HttpServletRequest request, final HttpServletResponse response) throws IOException {
        setNoStore(response);
        writeJson(response, HttpServletResponse.SC_FORBIDDEN, "{\"error\":\"challenge_required\",\"message\":\"Open challenge_url in a "
                + "browser to pass the check, then retry.\",\"challenge_url\":\"" + getSafeContextPath(request) + "/search\"}");
    }

    private void setNoStore(final HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
    }

    private void writeJson(final HttpServletResponse response, final int status, final String body) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(body);
    }

    private String getCookiePath(final HttpServletRequest request) {
        final String contextPath = getSafeContextPath(request);
        return contextPath.isEmpty() ? "/" : contextPath;
    }

    /**
     * Gets the context path when it can be written into HTML, JSON and a cookie path without escaping.
     *
     * @param request the request
     * @return the context path, or an empty string when it holds any other character
     */
    private String getSafeContextPath(final HttpServletRequest request) {
        final String contextPath = request.getContextPath();
        return contextPath != null && SAFE_CONTEXT_PATH.matcher(contextPath).matches() ? contextPath : "";
    }
}
