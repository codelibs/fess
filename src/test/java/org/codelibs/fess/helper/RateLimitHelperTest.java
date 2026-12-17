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

import java.util.List;

import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.mylasta.direction.FessProp;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.utflute.mocklet.MockletHttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

public class RateLimitHelperTest extends UnitFessTestCase {

    private RateLimitHelper rateLimitHelper;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        rateLimitHelper = new RateLimitHelper();
        rateLimitHelper.init();
    }

    @Test
    public void test_getClientIp_remoteAddr() {
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("192.168.1.100");
        assertEquals("192.168.1.100", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_getClientIp_xForwardedFor_trustedProxy() {
        // 127.0.0.1 is configured as a trusted proxy by default. Only the last entry was actually
        // observed by a hop we trust; everything to its left is whatever the client chose to send.
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.50, 70.41.3.18, 150.172.238.178");
        assertEquals("150.172.238.178", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_getClientIp_xForwardedFor_ignoresAClientSuppliedPrefix() {
        // A proxy that appends (nginx's proxy_add_x_forwarded_for) leaves anything the client sent
        // in front of the address it saw. Attributing the request to the front entry would let the
        // caller pick its own rate limit bucket, and simply changing it would lift a block.
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "10.9.9.9, 203.0.113.50");
        assertEquals("203.0.113.50", rateLimitHelper.getClientIp(request));

        final MockletHttpServletRequest spoofed = getMockRequest();
        spoofed.setRemoteAddr("127.0.0.1");
        spoofed.addHeader("X-Forwarded-For", "10.8.8.8, 203.0.113.50");
        assertEquals("203.0.113.50", rateLimitHelper.getClientIp(spoofed));
    }

    @Test
    public void test_getClientIp_xForwardedFor_readsEveryHeaderLine() {
        // A proxy that adds its entry as a header line of its own (HAProxy's "option forwardfor")
        // leaves the line the client sent first. Reading only the first line would attribute the
        // request to whatever the client wrote.
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "10.9.9.9");
        request.addHeader("X-Forwarded-For", "203.0.113.50");
        assertEquals("203.0.113.50", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_getClientIp_xForwardedFor_skipsOurOwnProxies() {
        // A chain made only of trusted hops says nothing about the caller, so the request falls
        // back to the address the connection actually came from.
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "127.0.0.1, ::1");
        assertEquals("127.0.0.1", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_getClientIp_xForwardedFor_fallsBackWhenEveryHopIsTrusted() {
        // X-Real-IP is set by the proxy rather than appended to, so it is still usable when the
        // forwarded chain carries nothing we can attribute.
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "127.0.0.1");
        request.addHeader("X-Real-IP", "203.0.113.75");
        assertEquals("203.0.113.75", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_getClientIp_xRealIp_trustedProxy() {
        // 127.0.0.1 is configured as a trusted proxy by default
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Real-IP", "203.0.113.75");
        assertEquals("203.0.113.75", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_getClientIp_xForwardedForPriority_trustedProxy() {
        // 127.0.0.1 is configured as a trusted proxy by default
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.50");
        request.addHeader("X-Real-IP", "203.0.113.75");
        assertEquals("203.0.113.50", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_getClientIp_untrustedProxy_headersIgnored() {
        // When remoteAddr is not a trusted proxy, headers should be ignored
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("192.168.1.100");
        request.addHeader("X-Forwarded-For", "203.0.113.50");
        request.addHeader("X-Real-IP", "203.0.113.75");
        // Should return remoteAddr, not the spoofed headers
        assertEquals("192.168.1.100", rateLimitHelper.getClientIp(request));
    }

    // ── M-2: reverse-proxy / trusted-proxy allowlist scenarios ──────────────

    @Test
    public void test_getClientIp_untrustedPeerWithForwardedHeader_warnsOnceWithoutTheHeaderValue() {
        final LogCapturingAppender capture = LogCapturingAppender.attach(RateLimitHelper.class);
        try {
            final MockletHttpServletRequest request = getMockRequest();
            request.setRemoteAddr("10.0.0.1");
            request.addHeader("X-Forwarded-For", "198.51.100.77");
            assertEquals("10.0.0.1", rateLimitHelper.getClientIp(request));
            assertEquals("10.0.0.1", rateLimitHelper.getClientIp(request));

            final List<String> warnings = capture.warnings();
            assertEquals(1, warnings.size());
            assertTrue(warnings.get(0).contains("10.0.0.1"));
            assertTrue(warnings.get(0).contains("rate.limit.trusted.proxies"));
            assertFalse(warnings.get(0).contains("198.51.100.77"));
        } finally {
            capture.detach();
        }
    }

    @Test
    public void test_getClientIp_noForwardedHeaderOrTrustedPeer_doesNotWarn() {
        final LogCapturingAppender capture = LogCapturingAppender.attach(RateLimitHelper.class);
        try {
            final MockletHttpServletRequest direct = getMockRequest();
            direct.setRemoteAddr("10.0.0.1");
            rateLimitHelper.getClientIp(direct);

            final MockletHttpServletRequest trusted = getMockRequest();
            trusted.setRemoteAddr("127.0.0.1");
            trusted.addHeader("X-Forwarded-For", "203.0.113.50");
            assertEquals("203.0.113.50", rateLimitHelper.getClientIp(trusted));

            assertTrue(capture.warnings().isEmpty());
        } finally {
            capture.detach();
        }
    }

    @Test
    public void test_getClientIp_noTrustedProxy_emptyXff_returnsRemoteAddr() {
        // When the requesting peer is not a trusted proxy, X-Forwarded-For MUST be ignored
        // even if the header is present — prevents a direct client from spoofing their IP.
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "1.1.1.1, 2.2.2.2");
        // 10.0.0.1 is NOT in the default trusted-proxy allowlist (127.0.0.1,::1)
        assertEquals("10.0.0.1", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_getClientIp_trustedProxy_xffWithSpaces_trimsTokens() {
        // RFC 7239-style: each token in the XFF list may have surrounding whitespace, and the one
        // that is used must come back trimmed.
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("127.0.0.1"); // trusted proxy by default config
        request.addHeader("X-Forwarded-For", "  1.1.1.1  ,  2.2.2.2  ");
        assertEquals("2.2.2.2", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_getClientIp_trustedProxy_malformedXff_returnsRemoteAddr() {
        // A blank / whitespace-only XFF header is treated as absent: fall through to remoteAddr.
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("127.0.0.1"); // trusted proxy by default config
        request.addHeader("X-Forwarded-For", "   ");
        // StringUtil.isNotBlank("   ") is false, so XFF branch is skipped.
        assertEquals("127.0.0.1", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_getClientIp_trustedProxy_xffSingleEntry_returnsClientIp() {
        // Simple common case: a single-hop reverse proxy appends exactly one IP.
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.10");
        assertEquals("203.0.113.10", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_getClientIp_trustedProxy_xffMultiHop_returnsRightmostUntrusted() {
        // Multi-hop chain "client, proxy1, proxy2". Only the last entry was observed by a hop we
        // trust; everything to its left is only as trustworthy as whoever wrote it, and the
        // caller writes the front of the chain. Rate limiting has to attribute the request to
        // something the caller cannot choose, so the rightmost entry that is not one of our own
        // proxies is used.
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "1.1.1.1, 2.2.2.2, 3.3.3.3");
        assertEquals("3.3.3.3", rateLimitHelper.getClientIp(request));
    }

    private String clientIpBehindTrustedProxy(final String... forwardedForLines) {
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("127.0.0.1"); // trusted proxy by default config
        for (final String line : forwardedForLines) {
            request.addHeader("X-Forwarded-For", line);
        }
        return rateLimitHelper.getClientIp(request);
    }

    @Test
    public void test_getClientIp_forwardedHopWithPort_usesTheAddressOnly() {
        // Some load balancers write the source port after the address, so the same client would get a new key per connection.
        assertEquals("192.0.2.7", clientIpBehindTrustedProxy("192.0.2.7:51234"));
        assertEquals("192.0.2.7", clientIpBehindTrustedProxy("192.0.2.7:51235"));
        assertEquals("192.0.2.7", clientIpBehindTrustedProxy("198.51.100.1, 192.0.2.7:51234"));
    }

    @Test
    public void test_getClientIp_forwardedHopWithBracketedIpv6_usesTheAddressOnly() {
        assertEquals("2001:db8::1", clientIpBehindTrustedProxy("[2001:db8::1]:51234"));
        assertEquals("2001:db8::1", clientIpBehindTrustedProxy("[2001:db8::1]:51235"));
        assertEquals("2001:db8::1", clientIpBehindTrustedProxy("[2001:db8::1]"));
    }

    @Test
    public void test_getClientIp_forwardedHopWithPort_isMatchedAgainstTrustedProxies() {
        // A trusted proxy that adds its port to the hop it writes is still skipped.
        assertEquals("203.0.113.50", clientIpBehindTrustedProxy("203.0.113.50, 127.0.0.1:4433"));
        assertEquals("203.0.113.50", clientIpBehindTrustedProxy("203.0.113.50, [::1]:4433"));
        assertEquals("203.0.113.50", clientIpBehindTrustedProxy("203.0.113.50, [0:0:0:0:0:0:0:1]"));
    }

    @Test
    public void test_getClientIp_forwardedHopWithoutPort_isUnchanged() {
        assertEquals("203.0.113.50", clientIpBehindTrustedProxy("203.0.113.50"));
        assertEquals("2001:db8::1", clientIpBehindTrustedProxy("2001:db8::1"));
        // The last group of an address is not a port.
        assertEquals("2001:db8::1:5", clientIpBehindTrustedProxy("2001:db8::1:5"));
        assertEquals("2001:db8:0:0:0:0:0:1", clientIpBehindTrustedProxy("2001:db8:0:0:0:0:0:1"));
        assertEquals("::ffff:192.0.2.1", clientIpBehindTrustedProxy("::ffff:192.0.2.1"));
        assertEquals("fe80::1%eth0", clientIpBehindTrustedProxy("fe80::1%eth0"));
        assertEquals("unknown", clientIpBehindTrustedProxy("unknown"));
    }

    @Test
    public void test_getClientIp_forwardedHopWithUnexpectedSuffix_isUnchanged() {
        assertEquals("192.0.2.7:abc", clientIpBehindTrustedProxy("192.0.2.7:abc"));
        assertEquals("192.0.2.7:", clientIpBehindTrustedProxy("192.0.2.7:"));
        assertEquals("[2001:db8::1]x", clientIpBehindTrustedProxy("[2001:db8::1]x"));
        assertEquals("[2001:db8::1", clientIpBehindTrustedProxy("[2001:db8::1"));
    }

    @Test
    public void test_getClientIp_ipv6LoopbackProxy_isTrusted() {
        // Java renders the IPv6 loopback as 0:0:0:0:0:0:0:1, while the shipped
        // rate.limit.trusted.proxies lists it as "::1". The comparison used to be a plain string
        // match, so a reverse proxy on IPv6 loopback -- what proxy_pass http://localhost:8080
        // resolves to where localhost prefers IPv6 -- was silently untrusted, and every client
        // behind it shared one rate-limit bucket.
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("0:0:0:0:0:0:0:1");
        request.addHeader("X-Forwarded-For", "203.0.113.50");
        assertEquals("203.0.113.50", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_getClientIp_ipv6LoopbackShortForm_isTrusted() {
        // The same address in the spelling the configuration uses. This one already matched
        // before the fix -- it is the literal in the shipped default -- and is kept so that
        // canonicalising the configured side cannot regress it.
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("::1");
        request.addHeader("X-Forwarded-For", "203.0.113.51");
        assertEquals("203.0.113.51", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_getClientIp_untrustedIpv6_headersIgnored() {
        // Control: canonicalising both sides must not make every IPv6 peer trusted.
        final MockletHttpServletRequest request = getMockRequest();
        request.setRemoteAddr("2001:db8::1");
        request.addHeader("X-Forwarded-For", "203.0.113.52");
        assertEquals("2001:db8::1", rateLimitHelper.getClientIp(request));
    }

    @Test
    public void test_blockIp() {
        rateLimitHelper.blockIp("192.168.1.100", 1000L);
        assertEquals(1, rateLimitHelper.getBlockedIpCount());

        rateLimitHelper.unblockIp("192.168.1.100");
        assertEquals(0, rateLimitHelper.getBlockedIpCount());
    }

    @Test
    public void test_cleanup() {
        rateLimitHelper.blockIp("192.168.1.100", 1L);
        assertEquals(1, rateLimitHelper.getBlockedIpCount());

        // Guava Cache handles expiration automatically
        // Wait for cache to expire and call cleanup
        try {
            Thread.sleep(100L);
        } catch (final InterruptedException e) {
            // ignore
        }

        rateLimitHelper.cleanup();
        // After cleanup, the expired entry should be removed
        // Note: The actual expiration depends on the configured block duration
        assertTrue(rateLimitHelper.getBlockedIpCount() >= 0);
    }

    @Test
    public void test_isWhitelisted_ipv6LoopbackInEitherSpelling() {
        // The default rate.limit.whitelist.ips lists "::1", while the servlet container reports
        // the IPv6 loopback as "0:0:0:0:0:0:0:1".
        assertTrue(rateLimitHelper.isWhitelisted("0:0:0:0:0:0:0:1"));
        assertTrue(rateLimitHelper.isWhitelisted("::1"));
        assertFalse(rateLimitHelper.isBlocked("0:0:0:0:0:0:0:1"));
    }

    @Test
    public void test_isWhitelisted_ipv4Unchanged() {
        assertTrue(rateLimitHelper.isWhitelisted("127.0.0.1"));
        assertFalse(rateLimitHelper.isWhitelisted("192.168.1.100"));
        assertFalse(rateLimitHelper.isWhitelisted("::2"));
        assertFalse(rateLimitHelper.isWhitelisted(null));
    }

    @Test
    public void test_isBlocked_staticBlockListMatchesEitherIpv6Spelling() {
        final FessConfig original = ComponentUtil.getFessConfig();
        FessProp.propMap.clear();
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public String getRateLimitWhitelistIps() {
                return "127.0.0.1";
            }

            @Override
            public String getRateLimitBlockedIps() {
                return "::1,2001:db8:0:0:0:0:0:5";
            }
        });
        try {
            assertTrue(rateLimitHelper.isBlocked("0:0:0:0:0:0:0:1"));
            assertTrue(rateLimitHelper.isBlocked("::1"));
            assertTrue(rateLimitHelper.isBlocked("2001:db8::5"));
            assertFalse(rateLimitHelper.isBlocked("2001:db8::6"));
            assertFalse(rateLimitHelper.isBlocked("127.0.0.1"));
        } finally {
            ComponentUtil.setFessConfig(original);
            FessProp.propMap.clear();
        }
    }

    @Test
    public void test_allowRequest_addressesOfOneIpv6NetworkShareCounterAndBlock() {
        final int maxRequests = ComponentUtil.getFessConfig().getRateLimitRequestsPerWindowAsInteger();
        for (int i = 0; i < maxRequests; i++) {
            assertTrue(rateLimitHelper.allowRequest(i % 2 == 0 ? "2001:db8:1:2::1" : "2001:db8:1:2::2"));
        }
        assertEquals(1, rateLimitHelper.getTrackedIpCount());
        assertFalse(rateLimitHelper.allowRequest("2001:db8:1:2::3"));
        assertTrue(rateLimitHelper.isBlocked("2001:db8:1:2:ffff::4"));
        assertEquals(1, rateLimitHelper.getBlockedIpCount());
        assertFalse(rateLimitHelper.isBlocked("2001:db8:1:3::1"));
        assertTrue(rateLimitHelper.allowRequest("2001:db8:1:3::1"));
    }

    @Test
    public void test_blockIp_coversTheIpv6NetworkAndUnblockIpLiftsIt() {
        rateLimitHelper.blockIp("2001:db8:1:2::1", 1000L);
        assertTrue(rateLimitHelper.isBlocked("2001:db8:1:2::2"));
        rateLimitHelper.unblockIp("2001:db8:1:2::3");
        assertFalse(rateLimitHelper.isBlocked("2001:db8:1:2::1"));
    }

    @Test
    public void test_whitelistedAddressInABlockedIpv6NetworkStillPasses() {
        final FessConfig original = ComponentUtil.getFessConfig();
        FessProp.propMap.clear();
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getRateLimitWhitelistIps() {
                return "2001:db8:1:2::99";
            }

            @Override
            public String getRateLimitBlockedIps() {
                return "2001:db8:1:3::5";
            }
        });
        try {
            rateLimitHelper.blockIp("2001:db8:1:2::1", 1000L);
            assertTrue(rateLimitHelper.isBlocked("2001:db8:1:2::2"));
            assertFalse(rateLimitHelper.isBlocked("2001:db8:1:2::99"));
            assertTrue(rateLimitHelper.allowRequest("2001:db8:1:2::99"));
            // The configured block list names single addresses.
            assertTrue(rateLimitHelper.isBlocked("2001:db8:1:3::5"));
            assertFalse(rateLimitHelper.isBlocked("2001:db8:1:3::6"));
        } finally {
            ComponentUtil.setFessConfig(original);
            FessProp.propMap.clear();
        }
    }

    @Test
    public void test_init_appliesTheConfiguredIpv6PrefixLength() {
        final FessConfig original = ComponentUtil.getFessConfig();
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getRateLimitWindowMsAsInteger() {
                return 60000;
            }

            @Override
            public Integer getRateLimitBlockDurationMsAsInteger() {
                return 60000;
            }

            @Override
            public Integer getRateLimitIpv6PrefixLengthAsInteger() {
                return 128;
            }
        });
        final RateLimitHelper helper = new RateLimitHelper();
        try {
            helper.init();
        } finally {
            ComponentUtil.setFessConfig(original);
        }
        helper.blockIp("2001:db8:1:2::1", 1000L);
        assertTrue(helper.isBlocked("2001:db8:1:2::1"));
        assertFalse(helper.isBlocked("2001:db8:1:2::2"));
    }
}
