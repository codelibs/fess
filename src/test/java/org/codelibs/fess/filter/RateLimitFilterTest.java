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

import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

/**
 * Tests the path that the DEBUG line of {@link RateLimitFilter} prints.
 */
public class RateLimitFilterTest extends UnitFessTestCase {

    /**
     * The credential id of {@code DELETE /api/v2/auth/passkey/{id}} is a segment of the path: only its first 8
     * characters are logged, as the WebApiManagerFactory DEBUG lines and PasskeyService log it.
     */
    @Test
    public void test_toLoggablePath_abbreviatesTheCredentialIdOfAPasskeyPath() {
        final RateLimitFilter filter = new RateLimitFilter();
        final String credentialId = "0DOZNx_pXr3hJ8mQ2bYvKfWqL7sTuEaC5gHnPdRzO1k";

        assertEquals("/api/v2/auth/passkey/0DOZNx_p...", filter.toLoggablePath("/api/v2/auth/passkey/" + credentialId));
        // with a context path, a trailing slash or a segment after the id
        assertEquals("/fess/api/v2/auth/passkey/0DOZNx_p.../", filter.toLoggablePath("/fess/api/v2/auth/passkey/" + credentialId + "/"));
        assertEquals("/api/v2/auth/passkey/0DOZNx_p.../x", filter.toLoggablePath("/api/v2/auth/passkey/" + credentialId + "/x"));
    }

    @Test
    public void test_toLoggablePath_keepsAShortPath() {
        final RateLimitFilter filter = new RateLimitFilter();

        assertNull(filter.toLoggablePath(null));
        assertEquals("/", filter.toLoggablePath("/"));
        assertEquals("/api/v2/search", filter.toLoggablePath("/api/v2/search"));
        assertEquals("/api/v2/auth/passkey/register/options", filter.toLoggablePath("/api/v2/auth/passkey/register/options"));
    }

    /** The path is the client's: a line break in it cannot start a log line of its own. */
    @Test
    public void test_toLoggablePath_sanitizesThePath() {
        final RateLimitFilter filter = new RateLimitFilter();

        assertEquals("/api/v2/a??b", filter.toLoggablePath("/api/v2/a\r\nb"));
    }
}
