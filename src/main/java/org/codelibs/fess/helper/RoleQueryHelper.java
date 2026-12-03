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

import static org.codelibs.core.stream.StreamUtil.stream;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.crypto.CachedCipher;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.app.service.AccessTokenService;
import org.codelibs.fess.entity.FessUser;
import org.codelibs.fess.entity.SearchRequestParams.SearchRequestType;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.web.login.LoginManager;
import org.lastaflute.web.servlet.request.RequestManager;
import org.lastaflute.web.util.LaRequestUtil;

import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * This class returns a list of a role from a request parameter,
 * a request header and a cookie. The format of the default value
 * is "[\d]+\nrole1,role2,role3", which you can encrypt.
 *
 *
 */
public class RoleQueryHelper {

    /**
     * Constructor.
     */
    public RoleQueryHelper() {
    }

    private static final Logger logger = LogManager.getLogger(RoleQueryHelper.class);

    /**
     * The key for user roles in the request attribute.
     */
    protected static final String USER_ROLES = "userRoles";

    /** The request attribute that is set when the roles of the request were built from a user whose permissions are not all resolved yet. */
    protected static final String USER_ROLES_PENDING = "userRolesPending";

    /**
     * The cached cipher for encryption and decryption.
     */
    protected CachedCipher cipher;

    /**
     * The separator for values in the role string.
     */
    protected String valueSeparator = "\n";

    /**
     * The separator for roles in the role string.
     */
    protected String roleSeparator = ",";

    /**
     * The key for the request parameter that contains role information.
     */
    protected String parameterKey;

    /**
     * Whether the parameter value is encrypted.
     */
    protected boolean encryptedParameterValue = true;

    /**
     * The key for the request header that contains role information.
     */
    protected String headerKey;

    /**
     * Whether the header value is encrypted.
     */
    protected boolean encryptedHeaderValue = true;

    /**
     * The key for the cookie that stores role information.
     */
    protected String cookieKey;

    /**
     * Whether the cookie value is encrypted.
     */
    protected boolean encryptedCookieValue = true;

    /**
     * The maximum age of the role information in seconds.
     */
    protected long maxAge = 30 * 60; // sec

    /**
     * A map of cookie names to role names.
     */
    protected Map<String, String> cookieNameMap;

    /**
     * A list of default roles.
     */
    protected final List<String> defaultRoleList = new ArrayList<>();

    /**
     * Initializes the RoleQueryHelper.
     */
    @PostConstruct
    public void init() {
        if (logger.isDebugEnabled()) {
            logger.debug("Initializing {}", this.getClass().getSimpleName());
        }
        stream(ComponentUtil.getFessConfig().getSearchDefaultPermissionsAsArray()).of(stream -> stream.forEach(name -> {
            defaultRoleList.add(name);
        }));
    }

    /**
     * Builds a set of roles from the request.
     * @param searchRequestType The type of the search request.
     * @return A set of roles.
     */
    public Set<String> build(final SearchRequestType searchRequestType) {
        final HttpServletRequest request = LaRequestUtil.getOptionalRequest().orElse(null);
        if (request != null) {
            @SuppressWarnings("unchecked")
            final Set<String> list = (Set<String>) request.getAttribute(USER_ROLES);
            if (list != null) {
                return list;
            }
        }

        final Set<String> roleSet = resolveRoles(searchRequestType, request, true);

        if (request != null) {
            request.setAttribute(USER_ROLES, roleSet);
        }
        return roleSet;
    }

    /**
     * Builds the roles that decide what the caller may do, as opposed to which documents it may see.
     *
     * <p>They are the roles of {@link #build(SearchRequestType)} without the values of an access
     * token's request parameter: a token contributes only the permissions it was issued with. The
     * result is not cached, and the roles cached for searching are neither read nor replaced.</p>
     *
     * @param searchRequestType The type of the search request.
     * @return A set of roles.
     */
    public Set<String> buildForAccessCheck(final SearchRequestType searchRequestType) {
        return resolveRoles(searchRequestType, LaRequestUtil.getOptionalRequest().orElse(null), false);
    }

    /**
     * Resolves the roles of a request.
     *
     * @param searchRequestType The type of the search request.
     * @param request The HTTP request, or null if there is none.
     * @param withTokenParameter Whether to add the values of an access token's request parameter.
     * @return A set of roles.
     */
    protected Set<String> resolveRoles(final SearchRequestType searchRequestType, final HttpServletRequest request,
            final boolean withTokenParameter) {
        final Set<String> roleSet = new HashSet<>();
        final boolean[] loggedIn = { false };
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final boolean isApiRequest =
                !SearchRequestType.SEARCH.equals(searchRequestType) && !SearchRequestType.ADMIN_SEARCH.equals(searchRequestType);

        if (request != null) {
            // request parameter
            if (StringUtil.isNotBlank(parameterKey)) {
                processParameter(request, roleSet);
            }

            // request header
            if (StringUtil.isNotBlank(headerKey)) {
                processHeader(request, roleSet);
            }

            // cookie
            if (StringUtil.isNotBlank(cookieKey)) {
                processCookie(request, roleSet);
            }

            // cookie mapping
            if (cookieNameMap != null) {
                buildByCookieNameMapping(request, roleSet);
            }

            final boolean hasAccessToken = withTokenParameter ? processAccessToken(request, roleSet, isApiRequest)
                    : processIssuedAccessToken(request, roleSet, isApiRequest);

            final RequestManager requestManager = ComponentUtil.getRequestManager();
            try {
                findUserBean(requestManager).ifPresent(fessUserBean -> {
                    loggedIn[0] = true;
                    // Read before the permissions: a user that reports RESOLVED here has its whole set when
                    // getPermissions() is read next, and one that reports PENDING may not have it yet.
                    final FessUser fessUser = fessUserBean.getFessUser();
                    if (request != null && fessUser != null && fessUser.getPermissionState() == FessUser.PermissionState.PENDING) {
                        request.setAttribute(USER_ROLES_PENDING, Boolean.TRUE);
                    }
                    stream(fessUserBean.getPermissions()).of(stream -> stream.forEach(roleSet::add));
                }).orElse(() -> {
                    if (!hasAccessToken || roleSet.isEmpty()) {
                        roleSet.addAll(fessConfig.getSearchGuestRoleList());
                    }
                });
            } catch (final RuntimeException e) {
                try {
                    requestManager.findLoginManager(FessUserBean.class).ifPresent(LoginManager::logout);
                } catch (final Exception e1) {
                    // ignore
                }
                throw e;
            }

        }

        if (defaultRoleList != null) {
            roleSet.addAll(defaultRoleList);
        }

        // An empty set is read downstream as "role based search is not in use" and the role filter
        // is then not applied at all, so a user whose permissions resolved to nothing would be
        // answered from the whole index -- more than the anonymous visitor this same method gives
        // the guest roles to. Nothing in the permission resolution guarantees a non-empty result:
        // ldap.role.search.user.enabled withholds the user's own permission, and a member of no
        // group then contributes none at all.
        //
        // Checked after the default permissions above, so a deployment that configures them keeps
        // exactly what it configured and gains nothing here. Falling back to the guest roles keeps
        // the two ends consistent: this is what an anonymous caller is answered with, and a
        // logged-in one should never be answered with more.
        //
        // The guest roles are never empty -- getSearchGuestRoleList appends <user-prefix>guest
        // whatever role.search.guest.permissions says -- so this does apply the filter, including
        // in a deployment that indexes no permissions at all. There, a user who resolves none is
        // now answered with nothing rather than with everything. That is the point, but it is a
        // change of behaviour for such a deployment and belongs in the upgrade notes.
        if (loggedIn[0] && roleSet.isEmpty()) {
            if (logger.isDebugEnabled()) {
                logger.debug("No permission is resolved for the logged-in user. Falling back to the guest roles.");
            }
            roleSet.addAll(ComponentUtil.getFessConfig().getSearchGuestRoleList());
        }

        if (logger.isDebugEnabled()) {
            logger.debug("roleSet: {}", roleSet.stream().map(LogUtil::sanitize).toList());
        }

        return roleSet;
    }

    /**
     * Tells whether the roles built for the current request are those of a user whose groups are still being
     * resolved (for example the nested groups of a directory user, which are walked in the background after the
     * login). The roles of such a user can be missing a group that a document denies, and a denied group that is
     * missing from the roles lets that document through, so the role filter must not return a document that carries
     * a deny entry in that case.
     *
     * @return true if the roles of the current request were built while the permissions were not resolved
     */
    public boolean isPermissionPending() {
        return LaRequestUtil.getOptionalRequest().map(request -> request.getAttribute(USER_ROLES_PENDING) != null).orElse(false);
    }

    /**
     * Processes the access token.
     * @param request The HTTP request.
     * @param roleSet The set of roles.
     * @param isApiRequest Whether the request is an API request.
     * @return true if the access token is processed, false otherwise.
     */
    protected boolean processAccessToken(final HttpServletRequest request, final Set<String> roleSet, final boolean isApiRequest) {
        if (isApiRequest) {
            return ComponentUtil.getComponent(AccessTokenService.class).getPermissions(request).map(p -> {
                p.forEach(roleSet::add);
                return true;
            }).orElse(false);
        }
        return false;
    }

    /**
     * Processes the access token, taking only the permissions it was issued with.
     * @param request The HTTP request.
     * @param roleSet The set of roles.
     * @param isApiRequest Whether the request is an API request.
     * @return true if the access token is processed, false otherwise.
     */
    protected boolean processIssuedAccessToken(final HttpServletRequest request, final Set<String> roleSet, final boolean isApiRequest) {
        if (isApiRequest) {
            return ComponentUtil.getComponent(AccessTokenService.class).getTokenPermissions(request).map(p -> {
                p.forEach(roleSet::add);
                return true;
            }).orElse(false);
        }
        return false;
    }

    /**
     * Resolves the logged-in user bean for the current request. Exposed as a protected seam so unit
     * tests can substitute an empty result without driving the shared LastaFlute container to resolve
     * {@code FessLoginAssist} (and its OpenSearch-backed {@code UserBhv}), which is unavailable in the
     * unit test environment.
     * @param requestManager The request manager.
     * @return the optional user bean, empty when no user is logged in.
     */
    protected OptionalThing<FessUserBean> findUserBean(final RequestManager requestManager) {
        return requestManager.findUserBean(FessUserBean.class);
    }

    /**
     * Processes the request parameter.
     * @param request The HTTP request.
     * @param roleSet The set of roles.
     */
    protected void processParameter(final HttpServletRequest request, final Set<String> roleSet) {
        final String parameter = request.getParameter(parameterKey);
        if (logger.isDebugEnabled()) {
            logger.debug("{}:{}", parameterKey, LogUtil.sanitize(parameter));
        }
        if (StringUtil.isNotEmpty(parameter)) {
            parseRoleSet(parameter, encryptedParameterValue, roleSet);
        }

    }

    /**
     * Processes the request header.
     * @param request The HTTP request.
     * @param roleSet The set of roles.
     */
    protected void processHeader(final HttpServletRequest request, final Set<String> roleSet) {

        final String parameter = request.getHeader(headerKey);
        if (logger.isDebugEnabled()) {
            logger.debug("{}:{}", headerKey, LogUtil.sanitize(parameter));
        }
        if (StringUtil.isNotEmpty(parameter)) {
            parseRoleSet(parameter, encryptedHeaderValue, roleSet);
        }

    }

    /**
     * Processes the cookie.
     * @param request The HTTP request.
     * @param roleSet The set of roles.
     */
    protected void processCookie(final HttpServletRequest request, final Set<String> roleSet) {

        final Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (final Cookie cookie : cookies) {
                if (cookieKey.equals(cookie.getName())) {
                    final String value = cookie.getValue();
                    if (logger.isDebugEnabled()) {
                        logger.debug("{}:{}", cookieKey, LogUtil.sanitize(value));
                    }
                    if (StringUtil.isNotEmpty(value)) {
                        parseRoleSet(value, encryptedCookieValue, roleSet);
                    }
                }
            }
        }

    }

    /**
     * Builds roles from the cookie name mapping.
     * @param request The HTTP request.
     * @param roleSet The set of roles.
     */
    protected void buildByCookieNameMapping(final HttpServletRequest request, final Set<String> roleSet) {
        final Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (final Cookie cookie : cookies) {
                addRoleFromCookieMapping(roleSet, cookie);
            }
        }

    }

    /**
     * Adds a role from the cookie mapping.
     * @param roleNameList The list of role names.
     * @param cookie The cookie.
     */
    protected void addRoleFromCookieMapping(final Set<String> roleNameList, final Cookie cookie) {
        final String roleName = cookieNameMap.get(cookie.getName());
        if (StringUtil.isNotBlank(roleName)) {
            roleNameList.add(roleName);
        }
    }

    /**
     * Parses the role set from a string.
     * @param value The string to parse.
     * @param encrypted Whether the string is encrypted.
     * @param roleSet The set of roles.
     */
    protected void parseRoleSet(final String value, final boolean encrypted, final Set<String> roleSet) {
        String rolesStr = value;
        if (encrypted) {
            if (cipher == null) {
                // Without a cipher the value cannot be told from one a client made up, so it is not read.
                LogUtil.warnOnce(logger, "cipher-missing",
                        "Ignoring role info from the request: it is configured as encrypted but no cipher is set. "
                                + "Set a cipher, or set the encrypted flag to false for a value that is not encrypted.");
                return;
            }
            try {
                rolesStr = cipher.decryptoText(rolesStr);
            } catch (final Exception e) {
                if (logger.isDebugEnabled()) {
                    logger.debug("Failed to decrypt {}", LogUtil.sanitize(rolesStr), e);
                }
                return;
            }
        }

        if (logger.isDebugEnabled()) {
            logger.debug("role: original: {}, decrypto: {}", LogUtil.sanitize(value), LogUtil.sanitize(rolesStr));
        }

        if (valueSeparator.length() > 0) {
            final String[] values = rolesStr.split(valueSeparator);
            if (maxAge > 0) {
                try {
                    final long time = getCurrentTime() / 1000 - Long.parseLong(values[0]);
                    if (time > maxAge || time < 0) {
                        if (logger.isDebugEnabled()) {
                            logger.debug("role info is expired: {} > {}", time, maxAge);
                        }
                        return;
                    }
                } catch (final NumberFormatException e) {
                    logger.warn("Invalid role info: failed to parse timestamp from '{}'", LogUtil.sanitize(rolesStr));
                    return;
                }
            }
            if (values.length > 1) {
                final String[] roles = values[1].split(roleSeparator);
                for (final String role : roles) {
                    if (StringUtil.isNotEmpty(role)) {
                        roleSet.add(role);
                    }
                }
            }
        } else {
            final String[] roles = rolesStr.split(roleSeparator);
            for (final String role : roles) {
                if (StringUtil.isNotEmpty(role)) {
                    roleSet.add(role);
                }
            }
        }
    }

    /**
     * Gets the current time in milliseconds.
     * @return The current time in milliseconds.
     */
    protected long getCurrentTime() {
        return ComponentUtil.getSystemHelper().getCurrentTimeAsLong();
    }

    /**
     * Adds a cookie name mapping.
     * @param cookieName The name of the cookie.
     * @param roleName The name of the role.
     */
    public void addCookieNameMapping(final String cookieName, final String roleName) {
        if (cookieNameMap == null) {
            cookieNameMap = new HashMap<>();
        }
        cookieNameMap.put(cookieName, roleName);
    }

    /**
     * Sets the cached cipher.
     * @param cipher The cached cipher.
     */
    public void setCipher(final CachedCipher cipher) {
        this.cipher = cipher;
    }

    /**
     * Sets the value separator.
     * @param valueSeparator The value separator.
     */
    public void setValueSeparator(final String valueSeparator) {
        this.valueSeparator = valueSeparator;
    }

    /**
     * Sets the role separator.
     * @param roleSeparator The role separator.
     */
    public void setRoleSeparator(final String roleSeparator) {
        this.roleSeparator = roleSeparator;
    }

    /**
     * Sets the parameter key.
     * @param parameterKey The parameter key.
     */
    public void setParameterKey(final String parameterKey) {
        this.parameterKey = parameterKey;
    }

    /**
     * Sets whether the parameter value is encrypted.
     * @param encryptedParameterValue Whether the parameter value is encrypted.
     */
    public void setEncryptedParameterValue(final boolean encryptedParameterValue) {
        this.encryptedParameterValue = encryptedParameterValue;
    }

    /**
     * Sets the header key.
     * @param headerKey The header key.
     */
    public void setHeaderKey(final String headerKey) {
        this.headerKey = headerKey;
    }

    /**
     * Sets whether the header value is encrypted.
     * @param encryptedHeaderValue Whether the header value is encrypted.
     */
    public void setEncryptedHeaderValue(final boolean encryptedHeaderValue) {
        this.encryptedHeaderValue = encryptedHeaderValue;
    }

    /**
     * Sets the cookie key.
     * @param cookieKey The cookie key.
     */
    public void setCookieKey(final String cookieKey) {
        this.cookieKey = cookieKey;
    }

    /**
     * Sets whether the cookie value is encrypted.
     * @param encryptedCookieValue Whether the cookie value is encrypted.
     */
    public void setEncryptedCookieValue(final boolean encryptedCookieValue) {
        this.encryptedCookieValue = encryptedCookieValue;
    }

    /**
     * Sets the maximum age of the role information in seconds.
     * @param maxAge The maximum age of the role information in seconds.
     */
    public void setMaxAge(final long maxAge) {
        this.maxAge = maxAge;
    }

}
