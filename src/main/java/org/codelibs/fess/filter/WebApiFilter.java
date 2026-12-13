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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.fess.api.WebApiManager;
import org.codelibs.fess.api.WebApiManagerFactory;
import org.codelibs.fess.api.v2.V2ErrorCode;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Servlet filter for processing web API requests.
 * This filter intercepts HTTP requests and delegates processing to appropriate web API managers.
 */
public class WebApiFilter implements Filter {

    private static final Logger logger = LogManager.getLogger(WebApiFilter.class);

    /**
     * Default constructor.
     */
    public WebApiFilter() {
        // Default constructor
    }

    /**
     * Initializes the web API filter.
     *
     * @param filterConfig The filter configuration
     * @throws ServletException If initialization fails
     */
    @Override
    public void init(final FilterConfig filterConfig) throws ServletException {
        // nothing
    }

    /**
     * Destroys the web API filter and cleans up resources.
     */
    @Override
    public void destroy() {
        // nothing
    }

    /**
     * Filters HTTP requests and processes them through appropriate web API managers.
     *
     * <p>A manager that does not check by itself for a login session that must change its password
     * first (see {@link WebApiManager#isPasswordChangeRequirementHandled()}), such as one provided by
     * a plugin, is not called for such a session.</p>
     *
     * @param request The servlet request
     * @param response The servlet response
     * @param chain The filter chain
     * @throws IOException If an I/O error occurs
     * @throws ServletException If a servlet error occurs
     */
    @Override
    public void doFilter(final ServletRequest request, final ServletResponse response, final FilterChain chain)
            throws IOException, ServletException {
        final WebApiManagerFactory webApiManagerFactory = ComponentUtil.getWebApiManagerFactory();
        final WebApiManager webApiManager = webApiManagerFactory.get((HttpServletRequest) request);
        if (webApiManager == null) {
            chain.doFilter(request, response);
        } else if (webApiManager.isPasswordChangeRequirementHandled()
                || !refusePasswordChangeRequired((HttpServletRequest) request, (HttpServletResponse) response)) {
            webApiManager.process((HttpServletRequest) request, (HttpServletResponse) response, chain);
        }
    }

    /**
     * Refuses the request of a login session that must change its password first (see
     * {@link FessUserBean#isPasswordChangeRequired()}) with {@code 403 password_change_required}.
     *
     * <p>A failure to resolve the user of a session is answered as an internal error, not passed: the
     * session could be one that is held back.</p>
     *
     * @param request the incoming request; one without a session has no login to hold back
     * @param response the response to write the error envelope to
     * @return {@code true} when an error envelope was written and the request must not be processed
     * @throws IOException if the error envelope cannot be written
     */
    protected boolean refusePasswordChangeRequired(final HttpServletRequest request, final HttpServletResponse response)
            throws IOException {
        if (request.getSession(false) == null) {
            return false;
        }
        try {
            if (!ComponentUtil.getFessLoginAssist().getSavedUserBean().map(FessUserBean::isPasswordChangeRequired).orElse(false)) {
                return false;
            }
        } catch (final RuntimeException e) {
            ComponentUtil.getV2EnvelopeWriter()
                    .writeInternalError(response, e, logger,
                            LogUtil.sanitize(WebApiManagerFactory.abbreviateLongSegments(request.getServletPath())));
            return true;
        }
        ComponentUtil.getV2EnvelopeWriter()
                .writeError(response, V2ErrorCode.PASSWORD_CHANGE_REQUIRED, "the password must be changed before this session can be used");
        return true;
    }

}
