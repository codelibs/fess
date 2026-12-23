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
package org.codelibs.fess.tomcat.session;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Set;
import java.util.function.Predicate;

import org.apache.tomcat.util.http.Rfc6265CookieProcessor;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * The cookie processor of Fess. It holds back the session cookie of a request that another site made a browser send
 * to write something, such as a form posted to Fess. Such a request arrives without the {@code SameSite=Lax} session
 * cookie, so it is given a new session, and the cookie of that session would replace the one of the user, signing them
 * out. The request itself is served as usual. A login made by such a request, as with the SAML HTTP-POST binding,
 * sets {@link #LOGIN_ATTRIBUTE} and keeps its cookie.
 * <p>
 * The session cookie is also held back from a request whose session could not be read from the session store
 * ({@link #setUnreadSession(Predicate)}): the client keeps its session ID and the stored session is used again if
 * the store can be read before long.
 */
public class SessionCookieProcessor extends Rfc6265CookieProcessor {

    /** The request attribute that says the request has logged a user in. */
    public static final String LOGIN_ATTRIBUTE = "fess.session.login";

    private static final String DEFAULT_SESSION_COOKIE_NAME = "JSESSIONID";

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    /** Tells whether the session of an ID could not be read in the current request. */
    private volatile Predicate<String> unreadSession = id -> false;

    /**
     * Creates the cookie processor.
     */
    public SessionCookieProcessor() {
        super();
    }

    /**
     * Sets how to tell that the session of an ID could not be read from the session store.
     *
     * @param unreadSession {@code true} for such an ID in the current request
     */
    public void setUnreadSession(final Predicate<String> unreadSession) {
        this.unreadSession = unreadSession;
    }

    @Override
    public String generateHeader(final Cookie cookie, final HttpServletRequest request) {
        if (request != null && isSessionCookie(cookie, request) && request.getAttribute(LOGIN_ATTRIBUTE) == null && isHeldBack(request)) {
            // Tomcat adds no header for null
            return null;
        }
        return super.generateHeader(cookie, request);
    }

    private boolean isHeldBack(final HttpServletRequest request) {
        // an ID from the URL is not the cookie of the client, which the browser may have held back
        return request.isRequestedSessionIdFromCookie() ? unreadSession.test(request.getRequestedSessionId()) : isCrossSiteWrite(request);
    }

    private static boolean isSessionCookie(final Cookie cookie, final HttpServletRequest request) {
        final String configured = request.getServletContext().getSessionCookieConfig().getName();
        return (configured != null ? configured : DEFAULT_SESSION_COOKIE_NAME).equals(cookie.getName());
    }

    /**
     * Tells whether another site made the browser send this request to change something. A browser says so with
     * {@code Sec-Fetch-Site} over HTTPS, and otherwise with an {@code Origin} of another host.
     *
     * @param request the request
     * @return {@code true} for a cross-site write
     */
    protected static boolean isCrossSiteWrite(final HttpServletRequest request) {
        if (SAFE_METHODS.contains(request.getMethod())) {
            return false;
        }
        final String site = request.getHeader("Sec-Fetch-Site");
        if (site != null) {
            return "cross-site".equalsIgnoreCase(site);
        }
        final String origin = request.getHeader("Origin");
        if (origin == null) {
            return false;
        }
        final String originHost = hostOf(origin);
        if (originHost == null) {
            return true;
        }
        if (originHost.equalsIgnoreCase(request.getServerName())) {
            return false;
        }
        final String forwardedHosts = request.getHeader("X-Forwarded-Host");
        if (forwardedHosts != null) {
            for (final String forwardedHost : forwardedHosts.split(",")) {
                if (originHost.equalsIgnoreCase(hostOf("http://" + forwardedHost.trim()))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static String hostOf(final String url) {
        try {
            return new URI(url).getHost();
        } catch (final URISyntaxException e) {
            return null;
        }
    }
}
