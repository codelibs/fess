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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.app.service.AccessTokenService;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.mylasta.direction.FessProp;
import org.codelibs.fess.util.ComponentUtil;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Issues and verifies the pass of the bot challenge (experimental).
 *
 * <p>A request for a path listed in {@code bot.challenge.paths} needs a pass cookie. A client without one is sent a
 * challenge page whose script solves a small proof-of-work (a SHA-256 hash with a number of leading zero bits) and
 * reports whether the browser says it is driven by automation. {@link #verify} checks both and returns a pass.</p>
 *
 * <p>Nothing is kept on the server: the challenge and the pass are strings signed with HMAC-SHA256 and carry their own
 * expiry, so every node of a cluster that shares {@code bot.challenge.secret} accepts what another node issued. A pass
 * is bound to the User-Agent that earned it, not to an IP address, because the address of a person changes with a NAT or
 * a mobile network.</p>
 *
 * <p>The check deters clients that run with their defaults and clients that run no script at all. A client that drives a
 * real browser, hides the automation flag and keeps its pass is not stopped; it pays the proof-of-work once per pass.</p>
 */
public class BotChallengeHelper {

    private static final Logger logger = LogManager.getLogger(BotChallengeHelper.class);

    /** The name of the pass cookie. */
    public static final String COOKIE_NAME = "fess_bot_pass";

    /** The path, without the context path, the challenge script reports its solution to. */
    public static final String VERIFY_PATH = "/bot-challenge/verify";

    /** The path, without the context path, of the challenge script. */
    public static final String SCRIPT_PATH = "/js/bot-challenge.js";

    /** How long (seconds) a challenge can be answered after it was issued. */
    protected static final long CHALLENGE_TTL_SECONDS = 120L;

    /** The string an automated headless Chromium puts in its User-Agent and Sec-CH-UA header. */
    protected static final String HEADLESS_MARK = "headlesschrome";

    /** The health checks of the APIs, which monitoring calls without a pass, whatever {@code bot.challenge.paths} lists. */
    private static final Set<String> HEALTH_PATHS = Set.of("/api/v1/health", "/api/v1/health/", "/api/v2/health", "/api/v2/health/");

    private static final String PASS_VERSION = "v1";

    private static final String CHALLENGE_VERSION = "c1";

    private static final Pattern NONCE_PATTERN = Pattern.compile("\\d{1,15}");

    private static final int SECRET_LENGTH = 32;

    private final SecureRandom random = new SecureRandom();

    private volatile byte[] generatedSecret;

    /**
     * Creates the helper.
     */
    public BotChallengeHelper() {
        // nothing
    }

    /**
     * Tells whether the bot challenge is enabled.
     *
     * @return true when {@code bot.challenge.enabled} is true
     */
    public boolean isEnabled() {
        return ComponentUtil.getFessConfig().isBotChallengeEnabled();
    }

    /**
     * Tells whether a request path needs the pass cookie.
     *
     * @param path the path without the context path, may be null
     * @return true when the path is one of the prefixes of {@code bot.challenge.paths}, or below one, and is not a health check
     */
    public boolean isGatedPath(final String path) {
        if (StringUtil.isBlank(path) || HEALTH_PATHS.contains(path)) {
            return false;
        }
        return split(ComponentUtil.getFessConfig().getBotChallengePaths()).anyMatch(prefix -> {
            final String base = prefix.endsWith("/") ? prefix.substring(0, prefix.length() - 1) : prefix;
            return path.equals(base) || path.startsWith(base + "/");
        });
    }

    /**
     * Tells whether a request skips the challenge: a listed client IP, a listed User-Agent, or, for an API request, a valid
     * access token. A page request is not exempted by a token, which a browser does not send.
     *
     * @param request the request
     * @param apiRequest whether the request is for an API
     * @return true when the request needs no pass
     */
    public boolean isExempt(final HttpServletRequest request, final boolean apiRequest) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final String ip = ComponentUtil.getRateLimitHelper().getClientIp(request);
        if (StringUtil.isNotBlank(ip) && split(fessConfig.getBotChallengeExemptIps())
                .anyMatch(v -> FessProp.normalizeIpAddress(v).equals(FessProp.normalizeIpAddress(ip)))) {
            return true;
        }
        final String userAgent = request.getHeader("User-Agent");
        if (StringUtil.isNotBlank(userAgent)) {
            final String lower = userAgent.toLowerCase(Locale.ROOT);
            if (split(fessConfig.getBotChallengeExemptUserAgents()).anyMatch(v -> lower.contains(v.toLowerCase(Locale.ROOT)))) {
                return true;
            }
        }
        return apiRequest && hasValidAccessToken(request);
    }

    /**
     * Tells whether the request carries an access token that is registered in Fess and has not expired. An unregistered,
     * expired or malformed one does not count, so a header with any value cannot lift the challenge.
     *
     * @param request the request
     * @return true when the token is valid
     */
    protected boolean hasValidAccessToken(final HttpServletRequest request) {
        try {
            return ComponentUtil.getComponent(AccessTokenService.class).getTokenPermissions(request).isPresent();
        } catch (final RuntimeException e) {
            if (logger.isDebugEnabled()) {
                logger.debug("The access token of the request is not usable: {}", e.getMessage());
            }
            return false;
        }
    }

    /**
     * Tells whether the request carries a valid pass cookie.
     *
     * @param request the request
     * @return true when the cookie is signed by this secret, unexpired and issued to this User-Agent
     */
    public boolean hasValidPass(final HttpServletRequest request) {
        final Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return false;
        }
        final String userAgent = request.getHeader("User-Agent");
        for (final Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName()) && verifyPass(cookie.getValue(), userAgent)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Creates a pass.
     *
     * @param userAgent the User-Agent the pass is bound to, may be null
     * @return the pass, to be sent as the value of the pass cookie
     */
    public String createPass(final String userAgent) {
        final long expires = currentTimeSeconds() + getTtlSeconds();
        return sign(PASS_VERSION + "." + expires + "." + hashUserAgent(userAgent));
    }

    /**
     * Verifies a pass.
     *
     * @param pass the value of the pass cookie
     * @param userAgent the User-Agent of the request, may be null
     * @return true when the pass is signed by this secret, unexpired and issued to this User-Agent
     */
    public boolean verifyPass(final String pass, final String userAgent) {
        final String[] parts = verifySignature(pass, PASS_VERSION, 3);
        if (parts == null) {
            return false;
        }
        return parseLong(parts[1]) > currentTimeSeconds() && hashUserAgent(userAgent).equals(parts[2]);
    }

    /**
     * Creates a challenge for a client.
     *
     * @param userAgent the User-Agent the challenge is bound to, may be null
     * @return the challenge, a string the script hashes together with its nonce
     */
    public String createChallenge(final String userAgent) {
        final byte[] nonce = new byte[8];
        random.nextBytes(nonce);
        final long expires = currentTimeSeconds() + CHALLENGE_TTL_SECONDS;
        return sign(CHALLENGE_VERSION + "." + expires + "." + HexFormat.of().formatHex(nonce) + "." + hashUserAgent(userAgent));
    }

    /**
     * Checks the answer to a challenge and, when it holds, issues a pass.
     *
     * <p>The answer holds when the challenge is ours, unexpired and issued to this User-Agent, the nonce solves the
     * proof-of-work, and neither the script ({@code webdriver}) nor the headers say the browser is automated.</p>
     *
     * @param request the request that carries the answer
     * @param challenge the challenge the script was given
     * @param nonce the decimal number the script found
     * @param webdriver the value of {@code navigator.webdriver} as the script read it
     * @return the pass, or null when the answer does not hold
     */
    public String verify(final HttpServletRequest request, final String challenge, final String nonce, final String webdriver) {
        final String userAgent = request.getHeader("User-Agent");
        final String[] parts = verifySignature(challenge, CHALLENGE_VERSION, 4);
        if (parts == null || parseLong(parts[1]) <= currentTimeSeconds() || !hashUserAgent(userAgent).equals(parts[3])) {
            return reject("challenge", userAgent);
        }
        if (nonce == null || !NONCE_PATTERN.matcher(nonce).matches()) {
            return reject("nonce", userAgent);
        }
        if (Boolean.parseBoolean(webdriver)) {
            return reject("webdriver", userAgent);
        }
        if (containsHeadlessMark(userAgent) || containsHeadlessMark(request.getHeader("Sec-CH-UA"))) {
            return reject("headless", userAgent);
        }
        final int bits = getDifficultyBits();
        if (bits > 0 && leadingZeroBits(sha256((challenge + ":" + nonce).getBytes(StandardCharsets.UTF_8))) < bits) {
            return reject("proof-of-work", userAgent);
        }
        return createPass(userAgent);
    }

    /**
     * Gets the number of leading zero bits the proof-of-work needs.
     *
     * @return the number of bits, 0 or more
     */
    public int getDifficultyBits() {
        return Math.max(0, ComponentUtil.getFessConfig().getBotChallengePowDifficultyBitsAsInteger());
    }

    /**
     * Gets how long (seconds) a pass is valid.
     *
     * @return the validity period
     */
    public long getTtlSeconds() {
        return Math.max(1, ComponentUtil.getFessConfig().getBotChallengeTtlSecondsAsInteger());
    }

    /**
     * Counts the zero bits an array starts with.
     *
     * @param bytes the bytes
     * @return the number of leading zero bits
     */
    protected static int leadingZeroBits(final byte[] bytes) {
        int count = 0;
        for (final byte b : bytes) {
            if (b == 0) {
                count += 8;
                continue;
            }
            count += Integer.numberOfLeadingZeros(b & 0xff) - 24;
            break;
        }
        return count;
    }

    private String reject(final String reason, final String userAgent) {
        if (logger.isDebugEnabled()) {
            logger.debug("The bot challenge answer was rejected: reason={}, userAgent={}", reason,
                    userAgent == null ? null : userAgent.replaceAll("[\\r\\n]", "?"));
        }
        return null;
    }

    private boolean containsHeadlessMark(final String value) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(HEADLESS_MARK);
    }

    private Stream<String> split(final String value) {
        if (value == null) {
            return Stream.empty();
        }
        return Stream.of(value.split(",")).map(String::trim).filter(v -> !v.isEmpty());
    }

    private long parseLong(final String value) {
        try {
            return Long.parseLong(value);
        } catch (final NumberFormatException e) {
            return 0L;
        }
    }

    /**
     * Gets the current time in seconds. Overridden in tests.
     *
     * @return the epoch seconds
     */
    protected long currentTimeSeconds() {
        return System.currentTimeMillis() / 1000L;
    }

    private String hashUserAgent(final String userAgent) {
        final byte[] digest = sha256((userAgent == null ? "" : userAgent).getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest, 0, 8);
    }

    private static byte[] sha256(final byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Appends the signature to a payload.
     *
     * @param payload the payload
     * @return {@code payload.signature}
     */
    private String sign(final String payload) {
        return payload + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(hmac(payload));
    }

    /**
     * Checks the signature of a string made by {@link #sign} and splits its payload.
     *
     * @param signed the string to check, may be null
     * @param version the version the payload must start with
     * @param fields the number of fields the payload must have
     * @return the fields of the payload, or null when the string is not ours
     */
    private String[] verifySignature(final String signed, final String version, final int fields) {
        if (signed == null) {
            return null;
        }
        final int index = signed.lastIndexOf('.');
        if (index <= 0) {
            return null;
        }
        final String payload = signed.substring(0, index);
        final byte[] expected = Base64.getUrlEncoder().withoutPadding().encodeToString(hmac(payload)).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, signed.substring(index + 1).getBytes(StandardCharsets.UTF_8))) {
            return null;
        }
        final String[] parts = payload.split("\\.", -1);
        if (parts.length != fields || !version.equals(parts[0])) {
            return null;
        }
        return parts;
    }

    private byte[] hmac(final String payload) {
        try {
            final Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(getSecret(), "HmacSHA256"));
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (final Exception e) {
            throw new IllegalStateException("Failed to sign the bot challenge.", e);
        }
    }

    private byte[] getSecret() {
        final String configured = ComponentUtil.getFessConfig().getBotChallengeSecret();
        if (StringUtil.isNotBlank(configured)) {
            return configured.getBytes(StandardCharsets.UTF_8);
        }
        byte[] secret = generatedSecret;
        if (secret == null) {
            synchronized (this) {
                secret = generatedSecret;
                if (secret == null) {
                    secret = new byte[SECRET_LENGTH];
                    random.nextBytes(secret);
                    generatedSecret = secret;
                    logger.info("bot.challenge.secret is empty, so a random secret was generated for this process. "
                            + "Set the same value on every node of a cluster, or a pass issued by one node is refused by the others.");
                }
            }
        }
        return secret;
    }
}
