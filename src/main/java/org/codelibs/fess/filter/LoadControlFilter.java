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
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.fess.exception.FessConfigurationException;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Filter for CPU load-based request control.
 * Returns HTTP 429 (Too Many Requests) when CPU usage exceeds configurable thresholds.
 * Web and API requests have independent threshold settings.
 */
public class LoadControlFilter implements Filter {

    private static final Logger logger = LogManager.getLogger(LoadControlFilter.class);

    private static final int RETRY_AFTER_SECONDS = 60;

    private static final Set<String> STATIC_EXTENSIONS =
            Arrays.stream(new String[] { ".css", ".js", ".png", ".jpg", ".gif", ".ico", ".svg", ".woff", ".woff2", ".ttf", ".eot" })
                    .collect(Collectors.toSet());

    private static final Set<String> HEALTH_PATHS = Set.of("/api/v1/health", "/api/v1/health/", "/api/v2/health", "/api/v2/health/");

    private static final String ROBOTS_PATH = "/robots.txt";

    private static final String THEME_ASSET_PREFIX = "/themes/";

    /**
     * Creates a new instance of LoadControlFilter.
     */
    public LoadControlFilter() {
        // Default constructor
    }

    @Override
    public void doFilter(final ServletRequest request, final ServletResponse response, final FilterChain chain)
            throws IOException, ServletException {
        if (!isAvailable()) {
            chain.doFilter(request, response);
            return;
        }

        final HttpServletRequest httpRequest = (HttpServletRequest) request;
        final HttpServletResponse httpResponse = (HttpServletResponse) response;
        final String path = getPath(httpRequest);

        if (isExcludedPath(path)) {
            chain.doFilter(request, response);
            return;
        }

        final boolean isApiPath = path.startsWith("/api/");
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final int threshold = getThreshold(fessConfig, isApiPath);

        if (threshold >= 100) {
            chain.doFilter(request, response);
            return;
        }

        final short cpuPercent = ComponentUtil.getSystemHelper().getSearchEngineCpuPercent();

        if (cpuPercent < threshold) {
            chain.doFilter(request, response);
            return;
        }

        if (logger.isInfoEnabled()) {
            logger.info("Rejecting request due to high CPU load: path={}, cpu={}%, threshold={}%", path, cpuPercent, threshold);
        }

        if (isApiPath) {
            sendApiResponse(httpResponse);
        } else {
            httpResponse.sendError(429);
        }
    }

    /**
     * Tells whether the components the filter depends on are available.
     *
     * @return true if load control can be applied
     */
    protected boolean isAvailable() {
        return ComponentUtil.available();
    }

    /**
     * Gets the path of the request without the context path, in the form the servlet container resolved it.
     * The raw request URI is not used because it can name the same resource as another path
     * (for example {@code /themes/../api/v2/search} or {@code /search;x.png}). Falls back to the raw
     * request URI when the container reports no servlet path.
     *
     * @param request the request
     * @return the path
     */
    protected String getPath(final HttpServletRequest request) {
        final String servletPath = request.getServletPath() == null ? "" : request.getServletPath();
        final String pathInfo = request.getPathInfo() == null ? "" : request.getPathInfo();
        final String path = servletPath + pathInfo;
        if (!path.isEmpty()) {
            return path;
        }
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    /**
     * Gets the CPU threshold that applies to the request.
     *
     * <p>A value that is not a number still fails the request, as before, but the exception now names
     * the setting that is wrong instead of only the rejected string.</p>
     *
     * @param fessConfig the Fess configuration
     * @param isApiPath true for an API request, false for a web request
     * @return the threshold in percent; 100 or more disables load control
     * @throws FessConfigurationException if the setting is not an integer
     */
    protected int getThreshold(final FessConfig fessConfig, final boolean isApiPath) {
        final String key = isApiPath ? FessConfig.API_LOAD_CONTROL : FessConfig.WEB_LOAD_CONTROL;
        try {
            return isApiPath ? fessConfig.getApiLoadControlAsInteger() : fessConfig.getWebLoadControlAsInteger();
        } catch (final NumberFormatException e) {
            throw new FessConfigurationException("The setting must be an integer: key=" + key + ", value="
                    + (isApiPath ? fessConfig.getApiLoadControl() : fessConfig.getWebLoadControl()), e);
        }
    }

    /**
     * Checks if the given path should be excluded from load control.
     *
     * <p>The health endpoints are excluded because container supervisors (e.g. the Docker image's
     * run.sh) restart Fess when the health probe fails, so answering it with 429 under load would
     * kill the running crawler with it.</p>
     *
     * <p>{@code /robots.txt} is excluded because a crawler that gets 429 for it treats the whole host as
     * unavailable and stops crawling it. Theme files are excluded because a page's own scripts, styles,
     * images and message bundles (the {@code .json} files under {@code /themes/}) are not covered by the
     * extension list: with them rejected, the 429 error page cannot show its text.</p>
     *
     * @param path the request path
     * @return true if the path should be excluded
     */
    protected boolean isExcludedPath(final String path) {
        if (path.startsWith("/admin") || path.startsWith("/error") || path.startsWith("/login")) {
            return true;
        }
        if (HEALTH_PATHS.contains(path) || ROBOTS_PATH.equals(path) || path.startsWith(THEME_ASSET_PREFIX)) {
            return true;
        }
        final int dotIndex = path.lastIndexOf('.');
        if (dotIndex >= 0) {
            final String extension = path.substring(dotIndex);
            return STATIC_EXTENSIONS.contains(extension);
        }
        return false;
    }

    /**
     * Sends a 429 JSON response for API requests.
     * @param response the HTTP response
     * @throws IOException if an I/O error occurs
     */
    protected void sendApiResponse(final HttpServletResponse response) throws IOException {
        response.setStatus(429);
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Retry-After", String.valueOf(RETRY_AFTER_SECONDS));
        response.getWriter()
                .write("{\"response\":{\"status\":9,\"message\":\"Server is busy. Please retry after " + RETRY_AFTER_SECONDS
                        + " seconds.\",\"retry_after\":" + RETRY_AFTER_SECONDS + "}}");
    }
}
