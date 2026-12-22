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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.codelibs.fess.helper.BotChallengeHelper;
import org.codelibs.fess.helper.RateLimitHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.utflute.mocklet.MockletHttpServletRequest;
import org.dbflute.utflute.mocklet.MockletHttpServletResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

public class BotChallengeFilterTest extends UnitFessTestCase {

    private static final String BROWSER_UA =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/159.0.0.0 Safari/537.36";

    private boolean enabled = true;

    private boolean validToken;

    private BotChallengeFilter filter;

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isBotChallengeEnabled() {
                return enabled;
            }

            @Override
            public String getBotChallengeSecret() {
                return "test-secret";
            }

            @Override
            public Integer getBotChallengePowDifficultyBitsAsInteger() {
                return 8;
            }

            @Override
            public Integer getBotChallengeTtlSecondsAsInteger() {
                return 1800;
            }

            @Override
            public String getBotChallengePaths() {
                return "/search,/chat,/api/v2/search,/api/v2/chat,/api/v2/documents,/api/v2/related-content,/api/v2/related-queries,/api/v1,/json,/suggest";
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
        ComponentUtil.register(new BotChallengeHelper() {
            @Override
            protected boolean hasValidAccessToken(final HttpServletRequest request) {
                return validToken;
            }
        }, "botChallengeHelper");
        filter = new BotChallengeFilter() {
            @Override
            protected boolean isAvailable() {
                return true;
            }
        };
    }

    /** A request for {@code path}, with the cookie and the User-Agent given. */
    private HttpServletRequest request(final String path, final String method, final String userAgent, final Cookie cookie) {
        final MockletHttpServletRequest base = getMockRequest();
        base.setRemoteAddr("203.0.113.5");
        base.setMethod(method);
        if (userAgent != null) {
            base.addHeader("User-Agent", userAgent);
        }
        return new HttpServletRequestWrapper(base) {
            @Override
            public String getServletPath() {
                return path;
            }

            @Override
            public String getPathInfo() {
                return null;
            }

            @Override
            public String getContextPath() {
                return "";
            }

            @Override
            public Cookie[] getCookies() {
                return cookie == null ? null : new Cookie[] { cookie };
            }
        };
    }

    private boolean passesThrough(final HttpServletRequest request, final MockletHttpServletResponse response) throws Exception {
        final AtomicBoolean called = new AtomicBoolean();
        filter.doFilter(request, response, (req, res) -> called.set(true));
        return called.get();
    }

    private MockletHttpServletResponse response() {
        return (MockletHttpServletResponse) getMockResponse();
    }

    @Test
    public void test_disabled_passesEverythingThrough() throws Exception {
        enabled = false;
        final MockletHttpServletResponse response = response();
        assertTrue(passesThrough(request("/search", "GET", BROWSER_UA, null), response));
    }

    @Test
    public void test_ungatedPath_passesThrough() throws Exception {
        for (final String path : new String[] { "/", "/admin/", "/api/v1/health", "/api/v2/health", "/js/bot-challenge.js",
                "/searchable" }) {
            assertTrue(path, passesThrough(request(path, "GET", BROWSER_UA, null), response()));
        }
    }

    @Test
    public void test_searchPage_withoutAPass_getsTheChallengePage() throws Exception {
        final MockletHttpServletResponse response = response();
        assertFalse(passesThrough(request("/search", "GET", BROWSER_UA, null), response));

        assertEquals(403, response.getStatus());
        assertTrue(response.getContentType().startsWith("text/html"));
        assertEquals("no-store", response.getHeader("Cache-Control"));
        assertEquals("noindex, nofollow", response.getHeader("X-Robots-Tag"));
        assertTrue(response.getHeader("Content-Security-Policy").contains("script-src 'self'"));
        final String body = response.getResponseString();
        assertTrue(body, body.contains("data-challenge=\"c1."));
        assertTrue(body, body.contains("data-bits=\"8\""));
        assertTrue(body, body.contains("data-verify=\"/bot-challenge/verify\""));
        assertTrue(body, body.contains("<script src=\"/js/bot-challenge.js\"></script>"));
        assertTrue(body, body.contains("<noscript>"));
    }

    // ===================================================================================
    //                                                                       Page Language
    //                                                                       =============

    /** A request for the search page from a browser that sends this Accept-Language, read by the container as {@code locale}. */
    private HttpServletRequest requestInLanguage(final String acceptLanguage, final Locale locale) {
        final MockletHttpServletRequest base = getMockRequest();
        if (acceptLanguage != null) {
            base.addHeader("Accept-Language", acceptLanguage);
        }
        base.setLocale(locale);
        return request("/search", "GET", BROWSER_UA, null);
    }

    private String challengePage(final HttpServletRequest request) throws Exception {
        // a response of its own: the mock response of the test keeps what an earlier call wrote
        final MockletHttpServletResponse response = new org.dbflute.utflute.mocklet.MockletHttpServletResponseImpl(getMockRequest());
        assertFalse(passesThrough(request, response));
        assertEquals(403, response.getStatus());
        return response.getResponseString();
    }

    @Test
    public void test_challengePage_isInEnglish_andNamesIt_withoutAcceptLanguage() throws Exception {
        // without Accept-Language the container answers its own default locale, here Japanese: that is not the browser's language
        final String body = challengePage(requestInLanguage(null, Locale.JAPANESE));
        assertTrue(body, body.contains("<html lang=\"en\">"));
        assertTrue(body, body.contains("data-checking=\"Checking your browser...\""));
        assertTrue(body, body.contains("data-failed=\"Verification failed.\""));
        assertTrue(body, body.contains("<noscript>JavaScript is required to continue.</noscript>"));
    }

    @Test
    public void test_challengePage_isInTheLanguageOfTheBrowser() throws Exception {
        final String body = challengePage(requestInLanguage("ja-JP,ja;q=0.9", Locale.JAPAN));
        assertTrue(body, body.contains("<html lang=\"ja\">"));
        assertTrue(body, body.contains("data-checking=\"ブラウザを確認しています...\""));
        assertTrue(body, body.contains("data-failed=\"確認に失敗しました。\""));
        assertTrue(body, body.contains("<noscript>続行するには JavaScript が必要です。</noscript>"));
        // the rest of the page is what it was
        assertTrue(body, body.contains("data-challenge=\"c1."));
        assertTrue(body, body.contains("<script src=\"/js/bot-challenge.js\"></script>"));
    }

    @Test
    public void test_challengePage_hasATextInEachBundleLanguage() throws Exception {
        final String english = challengePage(requestInLanguage("en", Locale.ENGLISH));
        for (final String tag : new String[] { "de", "es", "fr", "hi", "id", "it", "ja", "ko", "nl", "pl", "pt-BR", "ru", "tr", "zh-CN",
                "zh-TW" }) {
            final String body = challengePage(requestInLanguage(tag, Locale.forLanguageTag(tag)));
            assertTrue(tag + " " + body, body.contains("<html lang=\"" + tag + "\">"));
            for (final String attribute : new String[] { "data-checking", "data-failed" }) {
                final String text = attributeOf(body, attribute);
                assertFalse(tag + " " + attribute, text.isEmpty());
                assertFalse(tag + " " + attribute + " is the English text", text.equals(attributeOf(english, attribute)));
            }
            assertFalse(tag, body.contains("<noscript>" + "JavaScript is required to continue.</noscript>"));
        }
    }

    @Test
    public void test_challengePage_readsAChineseBrowserAsSimplifiedOrTraditional() throws Exception {
        for (final String tag : new String[] { "zh-Hans", "zh-Hans-HK", "zh-CN" }) {
            final String body = challengePage(requestInLanguage(tag, Locale.forLanguageTag(tag)));
            assertTrue(tag + " " + body, body.contains("<html lang=\"zh-CN\">"));
            assertTrue(tag + " " + body, body.contains("data-failed=\"验证失败。\""));
        }
        for (final String tag : new String[] { "zh-Hant", "zh-HK", "zh-MO", "zh-TW" }) {
            final String body = challengePage(requestInLanguage(tag, Locale.forLanguageTag(tag)));
            assertTrue(tag + " " + body, body.contains("<html lang=\"zh-TW\">"));
            assertTrue(tag + " " + body, body.contains("data-failed=\"驗證失敗。\""));
        }
    }

    @Test
    public void test_challengePage_isEnglishAndNamesIt_forALanguageWithoutABundle() throws Exception {
        final String body = challengePage(requestInLanguage("sr", Locale.forLanguageTag("sr")));
        assertTrue(body, body.contains("<html lang=\"en\">"));
        assertTrue(body, body.contains("data-failed=\"Verification failed.\""));
    }

    @Test
    public void test_challengePage_escapesTheTextsItWrites() throws Exception {
        filter = new BotChallengeFilter() {
            @Override
            protected boolean isAvailable() {
                return true;
            }

            @Override
            protected String getMessage(final Locale locale, final String key) {
                return "<b>\"x\" & 'y'";
            }
        };
        final String body = challengePage(requestInLanguage(null, Locale.ENGLISH));
        final String escaped = "&lt;b&gt;&quot;x&quot; &amp; &#39;y&#39;";
        assertTrue(body, body.contains("<html lang=\"" + escaped + "\">"));
        assertTrue(body, body.contains("data-checking=\"" + escaped + "\""));
        assertTrue(body, body.contains("data-failed=\"" + escaped + "\""));
        assertTrue(body, body.contains("<noscript>" + escaped + "</noscript>"));
        assertFalse(body, body.contains("<b>"));
    }

    @Test
    public void test_escapeHtml_makesATextSafeForTextAndForAttributes() {
        assertEquals("a &amp; b &lt;i&gt; &quot;q&quot; &#39;s&#39;", filter.escapeHtml("a & b <i> \"q\" 's'"));
    }

    private String attributeOf(final String body, final String name) {
        final Matcher matcher = Pattern.compile(name + "=\"([^\"]*)\"").matcher(body);
        assertTrue(name + " " + body, matcher.find());
        return matcher.group(1);
    }

    @Test
    public void test_api_withoutAPass_getsAJsonBody() throws Exception {
        for (final String path : new String[] { "/api/v2/search", "/api/v2/documents/export", "/api/v1", "/json", "/suggest",
                "/suggest/" }) {
            final MockletHttpServletResponse response = response();
            assertFalse(path, passesThrough(request(path, "GET", BROWSER_UA, null), response));
            assertEquals(403, response.getStatus());
            assertTrue(response.getContentType().startsWith("application/json"));
            assertEquals("no-store", response.getHeader("Cache-Control"));
            final String body = response.getResponseString();
            assertTrue(body, body.contains("\"error\":\"challenge_required\""));
            assertTrue(body, body.contains("\"challenge_url\":\"/search\""));
        }
    }

    @Test
    public void test_anAccessToken_exemptsAnApiButNotAPage() throws Exception {
        validToken = true;
        for (final String path : new String[] { "/api/v1", "/api/v2/search", "/json", "/suggest", "/suggest/" }) {
            assertTrue(path, passesThrough(request(path, "GET", BROWSER_UA, null), response()));
        }
        assertFalse(passesThrough(request("/search", "GET", BROWSER_UA, null), response()));
    }

    @Test
    public void test_aValidPass_passesThrough() throws Exception {
        final String pass = ComponentUtil.getBotChallengeHelper().createPass(BROWSER_UA);
        final Cookie cookie = new Cookie(BotChallengeHelper.COOKIE_NAME, pass);
        assertTrue(passesThrough(request("/search", "GET", BROWSER_UA, cookie), response()));
        assertTrue(passesThrough(request("/api/v2/search", "GET", BROWSER_UA, cookie), response()));
    }

    @Test
    public void test_aPassOfAnotherUserAgent_isNotAccepted() throws Exception {
        final String pass = ComponentUtil.getBotChallengeHelper().createPass(BROWSER_UA);
        final Cookie cookie = new Cookie(BotChallengeHelper.COOKIE_NAME, pass);
        assertFalse(passesThrough(request("/search", "GET", "curl/8.0", cookie), response()));
    }

    @Test
    public void test_aForgedCookie_isNotAccepted() throws Exception {
        final Cookie cookie = new Cookie(BotChallengeHelper.COOKIE_NAME, "1");
        assertFalse(passesThrough(request("/search", "GET", BROWSER_UA, cookie), response()));
    }

    @Test
    public void test_anExemptUserAgent_passesThrough() throws Exception {
        assertTrue(passesThrough(request("/search", "GET", "Mozilla/5.0 (compatible; Googlebot/2.1)", null), response()));
    }

    // ===================================================================================
    //                                                                              Verify
    //                                                                              ======

    @Test
    public void test_verify_theChallengeSolvedByTheScript_setsThePassCookie() throws Exception {
        final MockletHttpServletResponse page = response();
        assertFalse(passesThrough(request("/search", "GET", BROWSER_UA, null), page));
        final Matcher matcher = Pattern.compile("data-challenge=\"([^\"]+)\"").matcher(page.getResponseString());
        assertTrue(matcher.find());
        final String challenge = matcher.group(1);
        final String nonce = solve(challenge, 8);

        final MockletHttpServletRequest base = getMockRequest();
        base.setParameter("challenge", challenge);
        base.setParameter("nonce", nonce);
        base.setParameter("webdriver", "false");
        final MockletHttpServletResponse verify = new org.dbflute.utflute.mocklet.MockletHttpServletResponseImpl(base);
        assertFalse(passesThrough(request(BotChallengeHelper.VERIFY_PATH, "POST", BROWSER_UA, null), verify));

        assertEquals(200, verify.getStatus());
        assertEquals("no-store", verify.getHeader("Cache-Control"));
        final String setCookie = verify.getHeader("Set-Cookie");
        assertNotNull(setCookie);
        assertTrue(setCookie, setCookie.startsWith(BotChallengeHelper.COOKIE_NAME + "="));
        assertTrue(setCookie, setCookie.contains("; Path=/"));
        assertTrue(setCookie, setCookie.contains("; Max-Age=1800"));
        assertTrue(setCookie, setCookie.contains("; HttpOnly"));
        assertTrue(setCookie, setCookie.contains("; SameSite=Lax"));
        assertFalse(setCookie, setCookie.contains("Secure"));

        // the cookie it set is accepted
        final String value = setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
        assertTrue(passesThrough(request("/search", "GET", BROWSER_UA, new Cookie(BotChallengeHelper.COOKIE_NAME, value)), response()));
    }

    @Test
    public void test_verify_behindAProxyThatEndsTls_marksThePassCookieSecure() throws Exception {
        final MockletHttpServletResponse page = response();
        assertFalse(passesThrough(request("/search", "GET", BROWSER_UA, null), page));
        final Matcher matcher = Pattern.compile("data-challenge=\"([^\"]+)\"").matcher(page.getResponseString());
        assertTrue(matcher.find());
        final String challenge = matcher.group(1);

        final MockletHttpServletRequest base = getMockRequest();
        base.setParameter("challenge", challenge);
        base.setParameter("nonce", solve(challenge, 8));
        base.setParameter("webdriver", "false");
        base.addHeader("X-Forwarded-Proto", "https");
        final MockletHttpServletResponse verify = new org.dbflute.utflute.mocklet.MockletHttpServletResponseImpl(base);
        assertFalse(passesThrough(request(BotChallengeHelper.VERIFY_PATH, "POST", BROWSER_UA, null), verify));

        assertEquals(200, verify.getStatus());
        final String setCookie = verify.getHeader("Set-Cookie");
        assertTrue(setCookie, setCookie.endsWith("; Secure"));
    }

    @Test
    public void test_verify_aWrongAnswer_setsNoCookie() throws Exception {
        final MockletHttpServletRequest base = getMockRequest();
        base.setParameter("challenge", "garbage");
        base.setParameter("nonce", "1");
        base.setParameter("webdriver", "false");
        final MockletHttpServletResponse verify = new org.dbflute.utflute.mocklet.MockletHttpServletResponseImpl(base);
        assertFalse(passesThrough(request(BotChallengeHelper.VERIFY_PATH, "POST", BROWSER_UA, null), verify));

        assertEquals(403, verify.getStatus());
        assertNull(verify.getHeader("Set-Cookie"));
        assertTrue(verify.getResponseString().contains("\"error\":\"verification_failed\""));
    }

    @Test
    public void test_verify_onlyPostIsAccepted() throws Exception {
        final MockletHttpServletResponse verify = response();
        assertFalse(passesThrough(request(BotChallengeHelper.VERIFY_PATH, "GET", BROWSER_UA, null), verify));

        assertEquals(405, verify.getStatus());
        assertEquals("POST", verify.getHeader("Allow"));
        assertNull(verify.getHeader("Set-Cookie"));
    }

    private String solve(final String challenge, final int bits) throws Exception {
        final MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (long nonce = 0;; nonce++) {
            final byte[] hash = digest.digest((challenge + ":" + nonce).getBytes(StandardCharsets.UTF_8));
            int zeros = 0;
            for (final byte b : hash) {
                if (b == 0) {
                    zeros += 8;
                    continue;
                }
                zeros += Integer.numberOfLeadingZeros(b & 0xff) - 24;
                break;
            }
            if (zeros >= bits) {
                return String.valueOf(nonce);
            }
        }
    }
}
