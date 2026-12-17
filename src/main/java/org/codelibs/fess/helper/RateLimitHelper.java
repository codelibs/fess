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

import java.util.Collections;
import java.util.Enumeration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.mylasta.direction.FessProp;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.IpAddressUtil;
import org.codelibs.fess.util.LogUtil;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;

import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Helper class for rate limiting functionality.
 * Implements a sliding window algorithm for request counting
 * and manages IP-based blocking using Guava Cache for automatic expiration.
 * Counters and dynamic blocks are keyed by {@link IpAddressUtil#toBucketKey}, so the IPv6 addresses of one
 * {@code rate.limit.ipv6.prefix.length} prefix share them; the configured address lists are matched against
 * the full address.
 */
public class RateLimitHelper {

    private static final Logger logger = LogManager.getLogger(RateLimitHelper.class);

    /** A bracketed IPv6 address with an optional port, as {@code [2001:db8::1]:443}. */
    private static final Pattern BRACKETED_ADDRESS_PATTERN = Pattern.compile("\\[([0-9A-Fa-f:.]+(?:%[\\w.-]+)?)\\](?::\\d{1,5})?");

    /** An IPv4 address with a port, as {@code 192.0.2.7:443}. */
    private static final Pattern IPV4_WITH_PORT_PATTERN = Pattern.compile("(" + FessProp.IPV4_LITERAL_PATTERN.pattern() + "):\\d{1,5}");

    /** Prefix length of the IPv6 addresses that share a counter and a dynamic block. */
    private int ipv6PrefixLength = IpAddressUtil.DEFAULT_IPV6_PREFIX_LENGTH;

    /**
     * Request counters per IP address.
     * Entries automatically expire after the configured window period.
     */
    protected Cache<String, AtomicLong> requestCounters;

    /**
     * Blocked IPs with automatic expiration.
     * Entries automatically expire after the configured block duration.
     */
    protected Cache<String, Boolean> blockedIps;

    /**
     * Default constructor.
     */
    public RateLimitHelper() {
        // nothing
    }

    /**
     * Initialize caches with configuration values.
     */
    @PostConstruct
    public void init() {
        if (logger.isDebugEnabled()) {
            logger.debug("Initializing {}", this.getClass().getSimpleName());
        }

        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final long windowMs = fessConfig.getRateLimitWindowMsAsInteger().longValue();
        final long blockDurationMs = fessConfig.getRateLimitBlockDurationMsAsInteger().longValue();
        ipv6PrefixLength = fessConfig.getRateLimitIpv6PrefixLengthAsInteger().intValue();

        requestCounters = CacheBuilder.newBuilder().expireAfterWrite(windowMs, TimeUnit.MILLISECONDS).maximumSize(10000).build();

        blockedIps = CacheBuilder.newBuilder().expireAfterWrite(blockDurationMs, TimeUnit.MILLISECONDS).maximumSize(10000).build();

        if (logger.isInfoEnabled()) {
            logger.info("RateLimitHelper initialized: windowMs={}, blockDurationMs={}, ipv6PrefixLength={}", windowMs, blockDurationMs,
                    ipv6PrefixLength);
        }
    }

    /**
     * Check if rate limiting is enabled.
     * @return true if rate limiting is enabled
     */
    public boolean isEnabled() {
        return ComponentUtil.getFessConfig().isRateLimitEnabled();
    }

    /**
     * Get the client IP address from the request, considering proxy headers.
     * Only trusts X-Forwarded-For/X-Real-IP headers when the request comes from a trusted proxy.
     * @param request the HTTP request
     * @return the client IP address
     */
    public String getClientIp(final HttpServletRequest request) {
        final String remoteAddr = request.getRemoteAddr();

        // Only trust proxy headers if the request comes from a trusted proxy
        if (isTrustedProxy(remoteAddr)) {
            final String xForwardedFor = joinForwardedFor(request);
            if (StringUtil.isNotBlank(xForwardedFor)) {
                final String clientIp = clientIpFromForwardedFor(xForwardedFor);
                if (clientIp != null) {
                    if (logger.isDebugEnabled()) {
                        logger.debug("Client IP from X-Forwarded-For: clientIp={}, remoteAddr={}", clientIp, remoteAddr);
                    }
                    return clientIp;
                }
            }
            final String xRealIp = request.getHeader("X-Real-IP");
            if (StringUtil.isNotBlank(xRealIp)) {
                final String clientIp = xRealIp.trim();
                if (logger.isDebugEnabled()) {
                    logger.debug("Client IP from X-Real-IP: clientIp={}, remoteAddr={}", clientIp, remoteAddr);
                }
                return clientIp;
            }
        } else if (request.getHeader("X-Forwarded-For") != null || request.getHeader("X-Real-IP") != null) {
            // The key is fixed: it must not come from the request, because the set of reported keys only grows.
            LogUtil.warnOnce(logger, "untrusted-forwarded-header",
                    "A request from {} carried X-Forwarded-For or X-Real-IP, but that address is not in rate.limit.trusted.proxies. "
                            + "The header is ignored and every client behind that address is counted as one in the rate limits, "
                            + "including the login limit. If it is a reverse proxy, add its address to rate.limit.trusted.proxies.",
                    remoteAddr);
        }

        if (logger.isDebugEnabled()) {
            logger.debug("Client IP from remoteAddr: ip={}", remoteAddr);
        }
        return remoteAddr;
    }

    /**
     * Joins every X-Forwarded-For header line of the request, in the order received.
     *
     * <p>A proxy may add its entry as a header line of its own instead of appending to an existing one
     * (HAProxy's {@code option forwardfor} does), and the same field sent on several lines is one
     * comma-separated list. {@link HttpServletRequest#getHeader} returns only the first line, which is
     * the one the client sent, so the chain has to be read from all of them.</p>
     *
     * @param request the HTTP request
     * @return the lines joined by a comma, or null when the header is absent
     */
    protected String joinForwardedFor(final HttpServletRequest request) {
        final Enumeration<String> lines = request.getHeaders("X-Forwarded-For");
        if (lines == null || !lines.hasMoreElements()) {
            return null;
        }
        return String.join(",", Collections.list(lines));
    }

    /**
     * Picks the address to attribute a request to out of an X-Forwarded-For chain.
     *
     * <p>Each proxy appends the address it received the request from, so the leftmost entry is the
     * one furthest from us and, unless every hop in front is trusted, it is whatever the client
     * chose to send. A client that sends its own header therefore decides which bucket it is
     * counted in, and the limit stops holding. The chain is walked from the right instead, and the
     * first entry that is not one of our own proxies is used: that is the last address a trusted
     * hop actually observed.</p>
     *
     * @param xForwardedFor the raw header value
     * @return the address to attribute the request to, or null when every entry is a trusted proxy
     */
    protected String clientIpFromForwardedFor(final String xForwardedFor) {
        final String[] hops = xForwardedFor.split(",");
        for (int i = hops.length - 1; i >= 0; i--) {
            final String hop = stripPort(hops[i].trim());
            if (StringUtil.isNotBlank(hop) && !isTrustedProxy(hop)) {
                return hop;
            }
        }
        return null;
    }

    /**
     * Removes the port, and the brackets of an IPv6 address, from an entry of an X-Forwarded-For chain.
     *
     * <p>Some load balancers write the source port after the address ({@code 192.0.2.7:51234},
     * {@code [2001:db8::1]:51234}). Left in place, the entry would differ with every connection of the same
     * client and would never match an address in {@code rate.limit.trusted.proxies}. Only these two shapes
     * are rewritten; any other value, including an IPv6 address without brackets such as
     * {@code 2001:db8::1:5}, is returned as it is.</p>
     *
     * @param hop one trimmed entry of the chain
     * @return the address of the entry, without port
     */
    protected static String stripPort(final String hop) {
        final Matcher bracketed = BRACKETED_ADDRESS_PATTERN.matcher(hop);
        if (bracketed.matches()) {
            return bracketed.group(1);
        }
        final Matcher withPort = IPV4_WITH_PORT_PATTERN.matcher(hop);
        if (withPort.matches()) {
            return withPort.group(1);
        }
        return hop;
    }

    /**
     * Check if the IP is a trusted proxy.
     * @param ip the IP address to check
     * @return true if the IP is a trusted proxy
     */
    protected boolean isTrustedProxy(final String ip) {
        final boolean trusted = ComponentUtil.getFessConfig().isRateLimitTrustedProxy(ip);
        if (logger.isDebugEnabled() && trusted) {
            logger.debug("Trusted proxy detected: ip={}", ip);
        }
        return trusted;
    }

    /**
     * Check if the IP is in the whitelist.
     * @param ip the IP address to check
     * @return true if whitelisted
     */
    public boolean isWhitelisted(final String ip) {
        final boolean whitelisted = ComponentUtil.getFessConfig().isRateLimitWhitelisted(ip);
        if (logger.isDebugEnabled() && whitelisted) {
            logger.debug("Whitelisted IP: ip={}", ip);
        }
        return whitelisted;
    }

    /**
     * Check if the IP is blocked.
     * @param ip the IP address to check
     * @return true if blocked
     */
    public boolean isBlocked(final String ip) {
        if (isWhitelisted(ip)) {
            return false;
        }

        // Check statically configured blocked IPs
        if (ComponentUtil.getFessConfig().isRateLimitBlockedIp(ip)) {
            if (logger.isDebugEnabled()) {
                logger.debug("IP in static block list: ip={}", ip);
            }
            return true;
        }

        // Check dynamically blocked IPs (Cache handles expiration automatically)
        final Boolean blocked = blockedIps.getIfPresent(toBucketKey(ip));
        if (blocked != null) {
            if (logger.isDebugEnabled()) {
                logger.debug("IP dynamically blocked: ip={}", ip);
            }
            return true;
        }

        return false;
    }

    private String toBucketKey(final String ip) {
        return IpAddressUtil.toBucketKey(ip, ipv6PrefixLength);
    }

    /**
     * Check if the request is allowed under rate limiting rules.
     * @param ip the client IP address
     * @return true if the request is allowed
     */
    public boolean allowRequest(final String ip) {
        if (isWhitelisted(ip)) {
            return true;
        }

        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final int maxRequests = fessConfig.getRateLimitRequestsPerWindowAsInteger();

        final String key = toBucketKey(ip);
        AtomicLong counter = requestCounters.getIfPresent(key);
        if (counter == null) {
            counter = new AtomicLong(0);
            requestCounters.put(key, counter);
        }

        final long count = counter.incrementAndGet();

        if (logger.isDebugEnabled()) {
            logger.debug("Request count: ip={}, count={}, max={}", ip, count, maxRequests);
        }

        if (count > maxRequests) {
            blockedIps.put(key, Boolean.TRUE);
            logger.info("Rate limit exceeded, IP blocked: ip={}, requestCount={}", ip, count);
            return false;
        }

        return true;
    }

    /**
     * Get the Retry-After header value in seconds.
     * @return the retry after seconds
     */
    public int getRetryAfterSeconds() {
        return ComponentUtil.getFessConfig().getRateLimitRetryAfterSecondsAsInteger();
    }

    /**
     * Block an IP address for the specified duration.
     * Note: The duration is ignored as the cache uses the configured block duration.
     * @param ip the IP address to block
     * @param durationMs the duration in milliseconds (ignored, uses configured value)
     */
    public void blockIp(final String ip, final long durationMs) {
        blockedIps.put(toBucketKey(ip), Boolean.TRUE);
        logger.info("IP manually blocked: ip={}", ip);
    }

    /**
     * Unblock an IP address.
     * @param ip the IP address to unblock
     */
    public void unblockIp(final String ip) {
        blockedIps.invalidate(toBucketKey(ip));
        logger.info("IP unblocked: ip={}", ip);
    }

    /**
     * Get the number of currently blocked IPs.
     * Note: This may include expired entries not yet evicted.
     * @return the count of blocked IPs
     */
    public int getBlockedIpCount() {
        blockedIps.cleanUp();
        return (int) blockedIps.size();
    }

    /**
     * Get the number of tracked IP counters.
     * Note: This may include expired entries not yet evicted.
     * @return the count of tracked IPs
     */
    public int getTrackedIpCount() {
        requestCounters.cleanUp();
        return (int) requestCounters.size();
    }

    /**
     * Clean up expired entries.
     * Note: Guava Cache handles expiration automatically, but this method
     * can be called to force immediate cleanup.
     */
    public void cleanup() {
        requestCounters.cleanUp();
        blockedIps.cleanUp();
        if (logger.isDebugEnabled()) {
            logger.debug("Cache cleanup completed: trackedIps={}, blockedIps={}", requestCounters.size(), blockedIps.size());
        }
    }
}
