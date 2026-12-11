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
package org.codelibs.fess.api.v2.handlers;

import java.util.Locale;

/**
 * Static decision table for spec §7.3 CSRF rules.
 *
 * <p><strong>Default policy: CSRF token is REQUIRED for all POST/PUT/DELETE requests.</strong>
 * Exemptions must be explicitly listed in {@link #requiresCsrf}. This means that if a new
 * state-changing endpoint is added to {@code SearchApiV2Manager.process} and its sub-path is
 * not added to this class, it will inherit the safe default (CSRF required) rather than being
 * silently exempt.</p>
 *
 * <p>All GET/HEAD/OPTIONS requests are always exempt (idempotent methods carry no state change
 * risk from CSRF). {@code /auth/login} POST is additionally exempt because the client cannot
 * yet possess a token at the time of the initial login request.</p>
 *
 * <p>{@code /chat} POST and {@code /chat/stream} POST are CSRF-gated per spec §7.3.
 * GET requests on either path are exempt (the rule table only checks state-changing methods).</p>
 *
 * <p><strong>Maintenance contract:</strong> whenever a new endpoint is added to
 * {@code SearchApiV2Manager.process}, update this class with an explicit entry and extend
 * {@code CsrfRequirementCompleteCoverageTest} to pin the decision. Failing to do so is safe
 * (the new path is CSRF-required by default), but the coverage test will flag the omission.</p>
 */
public class CsrfRequirement {

    /**
     * Creates a CSRF requirement evaluator. Registered as the DI component
     * {@code v2CsrfRequirement} and obtained via
     * {@link org.codelibs.fess.util.ComponentUtil#getV2CsrfRequirement()}.
     */
    public CsrfRequirement() {
        // default constructor
    }

    /**
     * Returns whether the given v2 sub-path and HTTP method combination must
     * pass the CSRF token check.
     *
     * <p>Idempotent methods ({@code GET}, {@code HEAD}, {@code OPTIONS}) are
     * always exempt. {@code POST /auth/login} and the two passkey login
     * endpoints are exempt because the client cannot yet possess a token; all other state-changing endpoints listed in
     * the class Javadoc require a valid token. Unknown sub-paths fall through
     * to the secure default ({@code true}) — enforcement required — so that a
     * newly added endpoint is CSRF-gated by default rather than silently
     * exempt.</p>
     *
     * @param subPath the v2 sub-path (e.g. {@code /chat}, {@code /auth/login})
     * @param method the HTTP method (case-insensitive)
     * @return {@code true} if a valid CSRF token must accompany the request
     */
    public boolean requiresCsrf(final String subPath, final String method) {
        if (method == null) {
            return false;
        }
        final String m = method.toUpperCase(Locale.ROOT);
        if ("GET".equals(m) || "HEAD".equals(m) || "OPTIONS".equals(m) || (subPath == null)) {
            return false;
        }
        switch (subPath) {
        case "/auth/login", "/auth/passkey/login/options", "/auth/passkey/login/verify":
            return false;
        case "/auth/logout":
            return true;
        case "/auth/password":
            return true;
        case "/auth/passkey/register/options", "/auth/passkey/register/verify":
            return true;
        case "/click":
            return true;
        case null:
        default:
            break;
        }
        if (subPath.startsWith("/documents/") && subPath.endsWith("/favorite")) {
            return true;
        }
        if ("/chat".equals(subPath)) {
            return true;
        }
        if ("/chat/stream".equals(subPath)) {
            return true;
        }
        if ("/search/summary".equals(subPath)) {
            return true;
        }
        if (subPath.startsWith("/chat/sessions/")) {
            return true;
        }
        if (subPath.startsWith("/auth/passkey/")) {
            // DELETE /auth/passkey/{id}
            return true;
        }
        // Secure default: unknown state-changing sub-paths require a CSRF token.
        // If a new endpoint is added to SearchApiV2Manager.process and not listed here,
        // it inherits CSRF enforcement rather than being silently exempt.
        return true;
    }

    /**
     * Returns whether the given HTTP method is a state-changing ("unsafe") method
     * for the purposes of the baseline Origin check.
     *
     * <p>{@code GET}, {@code HEAD}, and {@code OPTIONS} are safe (idempotent, no
     * state change) and therefore not subject to the Origin check; every other
     * method ({@code POST}, {@code PUT}, {@code DELETE}, {@code PATCH}, …) is
     * unsafe. Unlike {@link #requiresCsrf}, this does NOT exempt
     * {@code /auth/login}: the Origin layer covers login CSRF as well (a missing
     * Origin still allows the request, preserving non-browser auto-login).</p>
     *
     * @param method the HTTP method (case-insensitive); {@code null} is treated as safe
     * @return {@code true} if the method is state-changing and must pass the Origin check
     */
    public static boolean isUnsafeMethod(final String method) {
        if (method == null) {
            return false;
        }
        final String m = method.toUpperCase(Locale.ROOT);
        return !"GET".equals(m) && !"HEAD".equals(m) && !"OPTIONS".equals(m);
    }
}
