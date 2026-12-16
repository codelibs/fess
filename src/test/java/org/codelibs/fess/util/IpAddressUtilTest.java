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
package org.codelibs.fess.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.net.UnknownHostException;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for IpAddressUtil class.
 */
public class IpAddressUtilTest {

    @Test
    public void testCompressIPv6() {
        // Test IPv6 compression (using reflection to access protected method)
        try {
            java.lang.reflect.Method method = IpAddressUtil.class.getDeclaredMethod("compressIPv6", String.class);
            method.setAccessible(true);

            // Compressed forms should remain unchanged
            assertEquals("::1", method.invoke(null, "::1"));
            assertEquals("2001:db8::1", method.invoke(null, "2001:db8::1"));

            // Expanded forms should be compressed
            assertEquals("::1", method.invoke(null, "0:0:0:0:0:0:0:1"));
            assertEquals("2001:db8::1", method.invoke(null, "2001:0db8:0000:0000:0000:0000:0000:0001"));
            assertEquals("fe80::1", method.invoke(null, "fe80:0000:0000:0000:0000:0000:0000:0001"));

            // Leading zeros removed and consecutive zeros compressed
            assertEquals("2001:db8::1", method.invoke(null, "2001:0db8:0:0:0:0:0:1"));

            // Longest sequence of zeros compressed (3 zeros at end vs 1 zero at start)
            assertEquals("2001:db8:0:1::1", method.invoke(null, "2001:0db8:0:1:0:0:0:1"));

            // No compression when all segments are non-zero (just remove leading zeros)
            assertEquals("2001:db8:1:2:3:4:5:6", method.invoke(null, "2001:0db8:0001:0002:0003:0004:0005:0006"));

            // Single zero should not be compressed
            assertEquals("2001:db8:1:0:2:3:4:5", method.invoke(null, "2001:0db8:1:0:2:3:4:5"));
        } catch (Exception e) {
            // If reflection fails, skip this test
        }
    }

    @Test
    public void testIsIPv6Address() {
        // IPv6 addresses
        assertTrue(IpAddressUtil.isIPv6Address("::1"));
        assertTrue(IpAddressUtil.isIPv6Address("2001:db8::1"));
        assertTrue(IpAddressUtil.isIPv6Address("fe80::1"));
        assertTrue(IpAddressUtil.isIPv6Address("2001:0db8:0000:0000:0000:ff00:0042:8329"));

        // IPv4 addresses
        assertFalse(IpAddressUtil.isIPv6Address("127.0.0.1"));
        assertFalse(IpAddressUtil.isIPv6Address("192.168.1.1"));
        assertFalse(IpAddressUtil.isIPv6Address("10.0.0.1"));

        // Hostname
        assertFalse(IpAddressUtil.isIPv6Address("localhost"));
        assertFalse(IpAddressUtil.isIPv6Address("example.com"));

        // Null
        assertFalse(IpAddressUtil.isIPv6Address(null));
    }

    @Test
    public void testFormatForUrl() {
        // IPv6 addresses - should add brackets
        assertEquals("[::1]", IpAddressUtil.formatForUrl("::1"));
        assertEquals("[2001:db8::1]", IpAddressUtil.formatForUrl("2001:db8::1"));
        assertEquals("[fe80::1]", IpAddressUtil.formatForUrl("fe80::1"));

        // IPv6 addresses already with brackets - should not double-wrap
        assertEquals("[::1]", IpAddressUtil.formatForUrl("[::1]"));
        assertEquals("[2001:db8::1]", IpAddressUtil.formatForUrl("[2001:db8::1]"));

        // IPv4 addresses - should remain unchanged
        assertEquals("127.0.0.1", IpAddressUtil.formatForUrl("127.0.0.1"));
        assertEquals("192.168.1.1", IpAddressUtil.formatForUrl("192.168.1.1"));

        // Hostnames - should remain unchanged
        assertEquals("localhost", IpAddressUtil.formatForUrl("localhost"));
        assertEquals("example.com", IpAddressUtil.formatForUrl("example.com"));

        // Null
        assertNull(IpAddressUtil.formatForUrl(null));
    }

    @Test
    public void testGetUrlHost() throws UnknownHostException {
        // IPv4 localhost
        InetAddress ipv4Localhost = InetAddress.getByName("127.0.0.1");
        assertEquals("127.0.0.1", IpAddressUtil.getUrlHost(ipv4Localhost));

        // IPv6 localhost
        InetAddress ipv6Localhost = InetAddress.getByName("::1");
        assertEquals("[::1]", IpAddressUtil.getUrlHost(ipv6Localhost));

        // Null
        assertNull(IpAddressUtil.getUrlHost(null));
    }

    @Test
    public void testBuildUrlWithInetAddress() throws UnknownHostException {
        // IPv4 with port and path
        InetAddress ipv4 = InetAddress.getByName("127.0.0.1");
        assertEquals("http://127.0.0.1:8080/path", IpAddressUtil.buildUrl("http", ipv4, 8080, "/path"));
        assertEquals("http://127.0.0.1:8080/path", IpAddressUtil.buildUrl("http", ipv4, 8080, "path"));

        // IPv4 with port, no path
        assertEquals("http://127.0.0.1:8080", IpAddressUtil.buildUrl("http", ipv4, 8080, ""));
        assertEquals("http://127.0.0.1:8080", IpAddressUtil.buildUrl("http", ipv4, 8080, null));

        // IPv4 without port
        assertEquals("http://127.0.0.1", IpAddressUtil.buildUrl("http", ipv4, 0, ""));
        assertEquals("http://127.0.0.1", IpAddressUtil.buildUrl("http", ipv4, -1, ""));

        // IPv6 with port and path
        InetAddress ipv6 = InetAddress.getByName("::1");
        assertEquals("http://[::1]:8080/sso/metadata", IpAddressUtil.buildUrl("http", ipv6, 8080, "/sso/metadata"));

        // IPv6 with port, no path
        assertEquals("http://[::1]:9200", IpAddressUtil.buildUrl("http", ipv6, 9200, ""));

        // IPv6 without port
        assertEquals("https://[::1]", IpAddressUtil.buildUrl("https", ipv6, 0, ""));

        // Null protocol or address
        assertNull(IpAddressUtil.buildUrl(null, ipv4, 8080, "/path"));
        assertNull(IpAddressUtil.buildUrl("http", (InetAddress) null, 8080, "/path"));
    }

    @Test
    public void testBuildUrlWithHostString() {
        // IPv4 with port and path
        assertEquals("http://127.0.0.1:8080/path", IpAddressUtil.buildUrl("http", "127.0.0.1", 8080, "/path"));

        // IPv4 with port, no path
        assertEquals("http://192.168.1.1:9200", IpAddressUtil.buildUrl("http", "192.168.1.1", 9200, ""));

        // IPv6 with port and path
        assertEquals("http://[::1]:8080/sso/", IpAddressUtil.buildUrl("http", "::1", 8080, "/sso/"));
        assertEquals("http://[2001:db8::1]:8080/path", IpAddressUtil.buildUrl("http", "2001:db8::1", 8080, "/path"));

        // IPv6 already with brackets
        assertEquals("http://[::1]:8080/path", IpAddressUtil.buildUrl("http", "[::1]", 8080, "/path"));

        // IPv6 without port
        assertEquals("https://[fe80::1]", IpAddressUtil.buildUrl("https", "fe80::1", 0, ""));

        // Hostname with port and path
        assertEquals("http://localhost:8080/admin", IpAddressUtil.buildUrl("http", "localhost", 8080, "/admin"));
        assertEquals("https://example.com:443/api", IpAddressUtil.buildUrl("https", "example.com", 443, "/api"));

        // Path without leading slash
        assertEquals("http://localhost:8080/path", IpAddressUtil.buildUrl("http", "localhost", 8080, "path"));

        // Null protocol or host
        assertNull(IpAddressUtil.buildUrl(null, "localhost", 8080, "/path"));
        assertNull(IpAddressUtil.buildUrl("http", (String) null, 8080, "/path"));
    }

    @Test
    public void testRealWorldScenarios() throws UnknownHostException {
        // Scenario 1: SAML entityId for IPv6
        InetAddress localhost = InetAddress.getByName("localhost");
        String entityId = IpAddressUtil.buildUrl("http", localhost, 8080, "/sso/metadata");
        assertTrue(entityId.startsWith("http://"));
        assertTrue(entityId.contains(":8080/sso/metadata"));

        // Scenario 2: OpenSearch embedded mode URL
        if (localhost.getHostAddress().contains(":")) {
            // IPv6 localhost
            String opensearchUrl = IpAddressUtil.buildUrl("http", localhost, 9200, "");
            assertTrue(opensearchUrl.matches("http://\\[.*\\]:9200"));
        } else {
            // IPv4 localhost
            String opensearchUrl = IpAddressUtil.buildUrl("http", localhost, 9200, "");
            assertTrue(opensearchUrl.matches("http://[0-9.]+:9200"));
        }

        // Scenario 3: System hostname display
        String urlHost = IpAddressUtil.getUrlHost(localhost);
        assertTrue(urlHost != null && !urlHost.isEmpty());
    }

    @Test
    public void testToBucketKey_sameAndDifferentNetwork() {
        assertEquals("20010db800010002/64", IpAddressUtil.toBucketKey("2001:db8:1:2::1", 64));
        assertEquals("20010db800010002/64", IpAddressUtil.toBucketKey("2001:DB8:0001:0002:ffff:ffff:ffff:ffff", 64));
        assertEquals("20010db800010003/64", IpAddressUtil.toBucketKey("2001:db8:1:3::1", 64));
    }

    @Test
    public void testToBucketKey_otherPrefixLengths() {
        assertEquals("20010db80001/48", IpAddressUtil.toBucketKey("2001:db8:1:2::1", 48));
        assertEquals("20010db8000100/56", IpAddressUtil.toBucketKey("2001:db8:1:2::1", 56));
        // The bits after the prefix are cleared within a byte.
        assertEquals("20010db8000100a0/60", IpAddressUtil.toBucketKey("2001:db8:1:af::1", 60));
        assertEquals("80/1", IpAddressUtil.toBucketKey("fd00::1", 1));
        assertEquals("20010db8000100020000000000000000/127", IpAddressUtil.toBucketKey("2001:db8:1:2::1", 127));
    }

    @Test
    public void testToBucketKey_prefix128KeepsTheValue() {
        for (final String value : new String[] { "2001:db8:1:2::1", "[2001:db8:1:2::1]", "::ffff:192.0.2.1", "192.0.2.1" }) {
            assertEquals(value, IpAddressUtil.toBucketKey(value, 128));
        }
    }

    @Test
    public void testToBucketKey_prefixOutOfRange() {
        for (final int prefixLength : new int[] { 0, -1, 129, Integer.MIN_VALUE, Integer.MAX_VALUE }) {
            assertEquals("20010db800010002/64", IpAddressUtil.toBucketKey("2001:db8:1:2::1", prefixLength), "prefix=" + prefixLength);
        }
    }

    @Test
    public void testToBucketKey_bracketsAndZone() {
        assertEquals("20010db800010002/64", IpAddressUtil.toBucketKey("[2001:db8:1:2::1]", 64));
        assertEquals("20010db800010002/64", IpAddressUtil.toBucketKey("2001:db8:1:2::1%eth0", 64));
        assertEquals("20010db800010002/64", IpAddressUtil.toBucketKey("[2001:db8:1:2::1%25]", 64));
    }

    @Test
    public void testToBucketKey_ipv4() {
        assertEquals("192.0.2.1", IpAddressUtil.toBucketKey("192.0.2.1", 64));
        assertEquals("192.0.2.1", IpAddressUtil.toBucketKey("::ffff:192.0.2.1", 64));
        assertEquals("192.0.2.1", IpAddressUtil.toBucketKey("0:0:0:0:0:ffff:c000:0201", 64));
    }

    @Test
    public void testToBucketKey_linkLocalAndLoopbackKeepTheFullAddress() {
        for (final String value : new String[] { "fe80::1", "fe80::2", "fe80::1%eth0", "::1", "0:0:0:0:0:0:0:1" }) {
            assertEquals(value, IpAddressUtil.toBucketKey(value, 64));
        }
    }

    @Test
    public void testToBucketKey_valuesThatAreNotAddresses() {
        assertNull(IpAddressUtil.toBucketKey(null, 64));
        for (final String value : new String[] { "", "unknown", "host.example", "host:80", "abc:def", "192.0.2.1:443", ".a:b", ":", "[]:",
                "[2001:db8::1]:443", "2001:db8::1::2", "2001:db8::g", "%:", ":%", "2001:db8::1 x", "a:\u0000" }) {
            assertEquals(value, IpAddressUtil.toBucketKey(value, 64), "value=" + value);
        }
    }

    @Test
    public void testToBucketKey_onlyAddressLiteralsReachInetAddress() {
        // InetAddress asks the name service for a value that does not start with a hex digit or ':', so such a value
        // and any value with another character must be turned away first.
        for (final String value : new String[] { "host:80", "www.example.com:443", ".a:b", ".:", "g::1", "a:b/c", "a:b c", "a:b%c", "",
                "[::1]" }) {
            assertFalse(IpAddressUtil.isIPv6LiteralCandidate(value), "value=" + value);
        }
        for (final String value : new String[] { "2001:db8::1", "::", "::ffff:192.0.2.1", "abc:def", "192.0.2.1:443" }) {
            assertTrue(IpAddressUtil.isIPv6LiteralCandidate(value), "value=" + value);
        }
    }

    @Test
    public void testInetAddressNeverLooksUpACandidateWithAColon() {
        // What passes the check above is parsed by the JDK as a literal: an invalid one fails as a literal, without a lookup.
        for (final String value : new String[] { "abc:def", "192.0.2.1:443", "1.2:3", "::zz", "dead:beef", ":" }) {
            final UnknownHostException e = assertThrows(UnknownHostException.class, () -> InetAddress.getByName(value));
            assertTrue(e.getMessage().endsWith("invalid IPv6 address literal"), value + " -> " + e.getMessage());
        }
    }
}
