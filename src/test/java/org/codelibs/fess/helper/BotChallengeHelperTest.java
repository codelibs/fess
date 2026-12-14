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

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

public class BotChallengeHelperTest extends UnitFessTestCase {

    private static final String BROWSER_UA =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/159.0.0.0 Safari/537.36";

    private static final String HEADLESS_UA =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 HeadlessChrome/159.0.0.0 Safari/537.36";

    private String secret = "test-secret";

    private int bits = 8;

    private long now = 1_800_000_000L;

    private boolean validToken;

    private BotChallengeHelper helper;

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isBotChallengeEnabled() {
                return true;
            }

            @Override
            public String getBotChallengeSecret() {
                return secret;
            }

            @Override
            public Integer getBotChallengePowDifficultyBitsAsInteger() {
                return bits;
            }

            @Override
            public Integer getBotChallengeTtlSecondsAsInteger() {
                return 1800;
            }

            @Override
            public String getBotChallengePaths() {
                return shippedPaths();
            }

            @Override
            public String getBotChallengeExemptIps() {
                return "127.0.0.1,::1";
            }

            @Override
            public String getBotChallengeExemptUserAgents() {
                return "Googlebot,bingbot";
            }

            @Override
            public String getRateLimitTrustedProxies() {
                return "127.0.0.1,::1";
            }
        });
        ComponentUtil.register(new RateLimitHelper(), "rateLimitHelper");
        helper = newHelper();
    }

    /** The value of {@code bot.challenge.paths} the distribution ships with. */
    private String shippedPaths() {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("fess_config.properties")) {
            final Properties properties = new Properties();
            properties.load(in);
            return properties.getProperty("bot.challenge.paths");
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private BotChallengeHelper newHelper() {
        return new BotChallengeHelper() {
            @Override
            protected long currentTimeSeconds() {
                return now;
            }

            @Override
            protected boolean hasValidAccessToken(final HttpServletRequest request) {
                return validToken;
            }
        };
    }

    /** A request that holds its own headers and cookies, as the one the test case hands out is shared by a test. */
    private static class FakeRequest extends HttpServletRequestWrapper {
        private final Map<String, String> headers = new HashMap<>();
        private final List<Cookie> cookies = new ArrayList<>();
        private String remoteAddr = "203.0.113.5";

        FakeRequest(final HttpServletRequest request) {
            super(request);
        }

        void addHeader(final String name, final String value) {
            headers.put(name.toLowerCase(Locale.ROOT), value);
        }

        void addCookie(final Cookie cookie) {
            cookies.add(cookie);
        }

        void setRemoteAddr(final String remoteAddr) {
            this.remoteAddr = remoteAddr;
        }

        @Override
        public String getHeader(final String name) {
            return headers.get(name.toLowerCase(Locale.ROOT));
        }

        @Override
        public String getRemoteAddr() {
            return remoteAddr;
        }

        @Override
        public Cookie[] getCookies() {
            return cookies.isEmpty() ? null : cookies.toArray(new Cookie[0]);
        }
    }

    private FakeRequest request(final String userAgent) {
        final FakeRequest request = new FakeRequest(getMockRequest());
        if (userAgent != null) {
            request.addHeader("User-Agent", userAgent);
        }
        return request;
    }

    /** Finds a nonce that solves the proof-of-work, as the script does. */
    private String solve(final String challenge, final int difficulty) throws Exception {
        for (long nonce = 0;; nonce++) {
            if (leadingZeroBits(challenge, nonce) >= difficulty) {
                return String.valueOf(nonce);
            }
        }
    }

    private int leadingZeroBits(final String challenge, final long nonce) throws Exception {
        return BotChallengeHelper
                .leadingZeroBits(MessageDigest.getInstance("SHA-256").digest((challenge + ":" + nonce).getBytes(StandardCharsets.UTF_8)));
    }

    // ===================================================================================
    //                                                                                Pass
    //                                                                                ====

    @Test
    public void test_pass_roundTrip() {
        final String pass = helper.createPass(BROWSER_UA);
        assertTrue(helper.verifyPass(pass, BROWSER_UA));
    }

    @Test
    public void test_pass_isBoundToTheUserAgent() {
        final String pass = helper.createPass(BROWSER_UA);
        assertFalse(helper.verifyPass(pass, "curl/8.0"));
        assertFalse(helper.verifyPass(pass, null));
    }

    @Test
    public void test_pass_expires() {
        final String pass = helper.createPass(BROWSER_UA);
        now += helper.getTtlSeconds() - 1;
        assertTrue(helper.verifyPass(pass, BROWSER_UA));
        now += 1;
        assertFalse(helper.verifyPass(pass, BROWSER_UA));
    }

    @Test
    public void test_pass_rejectsATamperedOrForgedValue() {
        final String pass = helper.createPass(BROWSER_UA);
        // a later expiry with the old signature
        final String[] parts = pass.split("\\.");
        assertFalse(helper.verifyPass(parts[0] + "." + (Long.parseLong(parts[1]) + 100000) + "." + parts[2] + "." + parts[3], BROWSER_UA));
        // the signature cut or replaced
        assertFalse(helper.verifyPass(pass.substring(0, pass.length() - 2), BROWSER_UA));
        assertFalse(helper.verifyPass(parts[0] + "." + parts[1] + "." + parts[2] + ".AAAA", BROWSER_UA));
        // what a script that writes the cookie itself would send
        assertFalse(helper.verifyPass("1", BROWSER_UA));
        assertFalse(helper.verifyPass("", BROWSER_UA));
        assertFalse(helper.verifyPass(null, BROWSER_UA));
        assertFalse(helper.verifyPass("v1.99999999999.0000000000000000.", BROWSER_UA));
    }

    @Test
    public void test_pass_isRefusedWhenTheSecretDiffers() {
        final String pass = helper.createPass(BROWSER_UA);
        secret = "another-secret";
        assertFalse(helper.verifyPass(pass, BROWSER_UA));
    }

    @Test
    public void test_pass_aChallengeIsNotAPass() {
        // both are signed strings of one secret, but each is accepted only as what it is
        assertFalse(helper.verifyPass(helper.createChallenge(BROWSER_UA), BROWSER_UA));
        assertNull(helper.verify(getMockRequest(), helper.createPass(BROWSER_UA), "1", "false"));
    }

    @Test
    public void test_pass_withoutASecretOneIsGeneratedPerHelper() {
        secret = "";
        final BotChallengeHelper first = newHelper();
        final BotChallengeHelper second = newHelper();
        final String pass = first.createPass(BROWSER_UA);
        assertTrue(first.verifyPass(pass, BROWSER_UA));
        assertFalse(second.verifyPass(pass, BROWSER_UA));
    }

    @Test
    public void test_hasValidPass_readsTheCookie() {
        final FakeRequest request = request(BROWSER_UA);
        assertFalse(helper.hasValidPass(request));
        request.addCookie(new Cookie(BotChallengeHelper.COOKIE_NAME, helper.createPass(BROWSER_UA)));
        assertTrue(helper.hasValidPass(request));
    }

    // ===================================================================================
    //                                                                              Verify
    //                                                                              ======

    @Test
    public void test_verify_issuesAPassForASolvedChallenge() throws Exception {
        final String challenge = helper.createChallenge(BROWSER_UA);
        final String pass = helper.verify(request(BROWSER_UA), challenge, solve(challenge, bits), "false");
        assertNotNull(pass);
        assertTrue(helper.verifyPass(pass, BROWSER_UA));
    }

    @Test
    public void test_verify_rejectsAnUnsolvedChallenge() throws Exception {
        final String challenge = helper.createChallenge(BROWSER_UA);
        long nonce = 0;
        while (leadingZeroBits(challenge, nonce) >= bits) {
            nonce++;
        }
        assertNull(helper.verify(request(BROWSER_UA), challenge, String.valueOf(nonce), "false"));
    }

    @Test
    public void test_verify_aHarderDifficultyNeedsMoreWork() throws Exception {
        final String challenge = helper.createChallenge(BROWSER_UA);
        final String nonce = solve(challenge, 8);
        // the nonce of 8 bits is only as good as 8 bits: the same answer fails once the difficulty is raised past what it has
        bits = leadingZeroBits(challenge, Long.parseLong(nonce)) + 1;
        assertNull(helper.verify(request(BROWSER_UA), challenge, nonce, "false"));
    }

    @Test
    public void test_verify_withoutProofOfWorkChecksOnlyWhatTheBrowserReports() {
        bits = 0;
        final String challenge = helper.createChallenge(BROWSER_UA);
        assertNotNull(helper.verify(request(BROWSER_UA), challenge, "0", "false"));
        assertNull(helper.verify(request(BROWSER_UA), challenge, "0", "true"));
    }

    @Test
    public void test_verify_rejectsABrowserThatReportsAutomation() throws Exception {
        final String challenge = helper.createChallenge(BROWSER_UA);
        final String nonce = solve(challenge, bits);
        assertNull(helper.verify(request(BROWSER_UA), challenge, nonce, "true"));
    }

    @Test
    public void test_verify_rejectsAHeadlessBrowserByItsHeaders() throws Exception {
        final String challenge = helper.createChallenge(HEADLESS_UA);
        final String nonce = solve(challenge, bits);
        assertNull(helper.verify(request(HEADLESS_UA), challenge, nonce, "false"));

        final String normal = helper.createChallenge(BROWSER_UA);
        final FakeRequest request = request(BROWSER_UA);
        request.addHeader("Sec-CH-UA", "\"HeadlessChrome\";v=\"159\", \"Not/A)Brand\";v=\"8\", \"Chromium\";v=\"159\"");
        assertNull(helper.verify(request, normal, solve(normal, bits), "false"));
    }

    @Test
    public void test_verify_rejectsAChallengeOfAnotherUserAgent() throws Exception {
        final String challenge = helper.createChallenge(BROWSER_UA);
        assertNull(helper.verify(request("curl/8.0"), challenge, solve(challenge, bits), "false"));
    }

    @Test
    public void test_verify_rejectsAnExpiredChallenge() throws Exception {
        final String challenge = helper.createChallenge(BROWSER_UA);
        final String nonce = solve(challenge, bits);
        now += 121;
        assertNull(helper.verify(request(BROWSER_UA), challenge, nonce, "false"));
    }

    @Test
    public void test_verify_rejectsAMalformedAnswer() {
        final String challenge = helper.createChallenge(BROWSER_UA);
        assertNull(helper.verify(request(BROWSER_UA), null, "1", "false"));
        assertNull(helper.verify(request(BROWSER_UA), "garbage", "1", "false"));
        assertNull(helper.verify(request(BROWSER_UA), challenge, null, "false"));
        assertNull(helper.verify(request(BROWSER_UA), challenge, "", "false"));
        assertNull(helper.verify(request(BROWSER_UA), challenge, "-1", "false"));
        assertNull(helper.verify(request(BROWSER_UA), challenge, "1e3", "false"));
        assertNull(helper.verify(request(BROWSER_UA), challenge, "1234567890123456", "false"));
    }

    // ===================================================================================
    //                                                                        Path and who
    //                                                                        ============

    @Test
    public void test_isGatedPath() {
        assertTrue(helper.isGatedPath("/search"));
        assertTrue(helper.isGatedPath("/search/"));
        assertTrue(helper.isGatedPath("/api/v2/search"));
        assertTrue(helper.isGatedPath("/api/v2/search/summary"));
        assertTrue(helper.isGatedPath("/api/v2/documents/export"));
        assertTrue(helper.isGatedPath("/json"));
        assertTrue(helper.isGatedPath("/chat"));
        assertTrue(helper.isGatedPath("/api/v2/related-content"));
        assertTrue(helper.isGatedPath("/api/v2/chat/stream"));
        assertFalse(helper.isGatedPath("/chatter"));
        assertFalse(helper.isGatedPath("/searchable"));
        assertFalse(helper.isGatedPath("/"));
        assertFalse(helper.isGatedPath("/admin/search"));
        assertFalse(helper.isGatedPath("/api/v2/health"));
        assertFalse(helper.isGatedPath("/js/bot-challenge.js"));
        assertFalse(helper.isGatedPath(null));
        assertFalse(helper.isGatedPath(""));
    }

    @Test
    public void test_isGatedPath_v1Api_exceptTheHealthCheck() {
        for (final String path : new String[] { "/api/v1", "/api/v1/", "/api/v1/documents", "/api/v1/Documents", "/api/v1/documents/all",
                "/api/v1/chat", "/api/v1/chat/stream", "/api/v1/labels", "/api/v1/popular-words", "/api/v1/suggest-words",
                "/api/v1/favorites", "/api/v1/health/documents", "/api/v1/healthx", "/suggest", "/suggest/" }) {
            assertTrue(path, helper.isGatedPath(path));
        }
        for (final String path : new String[] { "/api/v1/health", "/api/v1/health/", "/api/v1x", "/suggestion", "/mcp",
                "/api/v2/suggest-words", "/api/v2/popular-words", "/api/v2/labels" }) {
            assertFalse(path, helper.isGatedPath(path));
        }
    }

    @Test
    public void test_isExempt_clientIp() {
        assertFalse(helper.isExempt(request(BROWSER_UA), false));
        final FakeRequest local = request(BROWSER_UA);
        local.setRemoteAddr("127.0.0.1");
        assertTrue(helper.isExempt(local, false));
    }

    @Test
    public void test_isExempt_userAgent() {
        assertTrue(helper.isExempt(request("Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)"), false));
        assertTrue(helper.isExempt(request("something GOOGLEBOT something"), false));
        assertFalse(helper.isExempt(request(HEADLESS_UA), false));
        assertFalse(helper.isExempt(request(null), false));
    }

    @Test
    public void test_isExempt_accessToken_onlyForAnApiRequest() {
        assertFalse(helper.isExempt(request(BROWSER_UA), true));
        validToken = true;
        assertTrue(helper.isExempt(request(BROWSER_UA), true));
        // a page request is not exempted by a token
        assertFalse(helper.isExempt(request(BROWSER_UA), false));
    }
}
