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

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.timer.TimeoutManager;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.IpAddressUtil;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/**
 * In-memory, per-instance rate limiter for /api/v2/auth/login (and /auth/password).
 *
 * <p>Maintains a sliding window of attempt timestamps per (scope, key) pair plus
 * an optional lockout-until timestamp. Six scopes are recognized: IP, USER,
 * CHAT, EXPORT, SIMILAR and SUMMARY. {@link Scope#CHAT} is used by the v2 chat endpoints to throttle
 * per-user chat invocations independently of the login buckets, and
 * {@link Scope#EXPORT} and {@link Scope#SUMMARY} do the same for the search result export and the
 * search summary.
 * Thresholds are passed in per call so the manager can read FessConfig once and
 * forward the values; this keeps the helper test-friendly (no static config).</p>
 *
 * <p>{@link Scope#IP} buckets are keyed by {@link IpAddressUtil#toBucketKey}: the IPv6 addresses of one
 * {@code rate.limit.ipv6.prefix.length} prefix share a bucket. The keys of the other scopes are used as
 * given.</p>
 *
 * <p>Eviction: each {@link #allow} call drops timestamps older than the window
 * from the head of the queue. Idle keys remain in the map until the next call;
 * {@link #sweep} can be invoked periodically to evict empty entries.</p>
 *
 * <p>Memory cap: the entries map is bounded by {@link #effectiveCap}. When the cap
 * is reached, an insert examines up to {@link #EVICTION_SCAN_LIMIT} entries from the
 * head of the map and evicts the first <em>idle</em> one (no in-window hits AND
 * no active lockout) — M-4: locked-out entries are never evicted, otherwise an
 * attacker could pump bogus usernames to silently release a victim's lockout. The
 * examined entries that are kept move to the tail, so later inserts reach the ones
 * behind them and the time the map is locked does not grow with its size. If none of
 * the examined entries is idle, the map is allowed to grow above cap by one and a
 * WARN is logged (best-effort policy: prefer correctness over a strict cap). The cap
 * defaults to {@link #DEFAULT_MAX_ENTRIES} (100,000) and can be
 * tuned via the {@code theme.api.login.rate.limit.max.entries} property.</p>
 *
 * <p>Sweep schedule: on DI init a {@link TimeoutManager} periodic task calls
 * {@link #sweep()} every {@link #SWEEP_INTERVAL_SECONDS} seconds (default 300).
 * This is the same background-task pattern used by CoordinatorHelper and
 * LogNotificationHelper in this codebase.</p>
 *
 * <p>MJ-30 i18n note: error.message is developer-facing English. Clients MUST use
 * error.code (the V2ErrorCode token) for user-facing i18n.</p>
 *
 * <p>Multi-node deployments require LB-level rate limiting; see Plan 3 risks.</p>
 */
public class LoginRateLimiter {

    private static final Logger logger = LogManager.getLogger(LoginRateLimiter.class);

    /** Default sweep interval in seconds; matches a 5-minute schedule. */
    static final int SWEEP_INTERVAL_SECONDS = 300;

    /** Default age in seconds after which a hit is stale. */
    static final int DEFAULT_IDLE_WINDOW_SECONDS = 300;

    /**
     * Lower bound of the idle window in seconds: the sliding window the callers pass to {@link #allow}.
     * A shorter idle window would discard hits that still count.
     */
    static final int MIN_IDLE_WINDOW_SECONDS = 60;

    /** Default maximum number of distinct (scope, key) entries in the map. */
    static final int DEFAULT_MAX_ENTRIES = 100_000;

    /** Maximum number of entries that one insert at the cap examines to find an idle one. */
    static final int EVICTION_SCAN_LIMIT = 100;

    /**
     * Rate-limit scope: distinguishes the bucket namespace so the same
     * {@code key} value (e.g. {@code "alice"}) can be tracked independently
     * for login throttling and chat throttling.
     */
    public enum Scope {
        /** Per-client-IP login bucket. */
        IP,
        /** Per-username login bucket. */
        USER,
        /** Per-user chat-invocation bucket used by the v2 chat endpoints. */
        CHAT,
        /** Per-user search-result-export bucket used by the v2 export endpoint. */
        EXPORT,
        /** Per-user bucket used by the v2 similar-documents endpoint. */
        SIMILAR,
        /** Per-user bucket used by the v2 search summary endpoint. */
        SUMMARY
    }

    private static final class Entry {
        final Deque<Long> hits = new ArrayDeque<>();
        long lockUntilEpochMs = 0L;
    }

    private final LongSupplier clock;

    /**
     * Effective cap — initialised to {@link #DEFAULT_MAX_ENTRIES} and updated from
     * FessConfig in {@link #init()} if the property is configured. Using a volatile
     * int rather than a final int allows the DI lifecycle to override the cap from
     * config without requiring a per-test constructor parameter.
     */
    private volatile int effectiveCap;

    /** Age in milliseconds after which a hit is stale, shared by the eviction at the cap and {@link #sweep}. */
    private volatile long idleWindowMs = DEFAULT_IDLE_WINDOW_SECONDS * 1_000L;

    /** Interval in seconds of the sweep task; {@link #init()} may override it from {@code FessConfig}. */
    private volatile int sweepIntervalSeconds = SWEEP_INTERVAL_SECONDS;

    /** Prefix length of the IPv6 addresses that share a {@link Scope#IP} bucket; {@link #init()} may override it. */
    private volatile int ipv6PrefixLength = IpAddressUtil.DEFAULT_IPV6_PREFIX_LENGTH;

    /**
     * Set when the cap WARN is logged, to avoid flooding the log; {@link #sweep} clears it once the map
     * is below half of {@link #effectiveCap}.
     */
    private volatile boolean capWarnLogged = false;

    /**
     * Map capped at {@link #effectiveCap}. Access-order=false: the order is the order of insertion,
     * changed only by {@link #evictIdleEntry}, so the head holds the next entries to examine.
     * Eviction is deliberately NOT
     * delegated to {@link LinkedHashMap#removeEldestEntry} because that would happily
     * evict a locked-out entry — letting an attacker pump bogus usernames to silently
     * release a victim's lockout. Instead, all insertions go through
     * {@link #insertWithEviction} which looks for an idle (no hits, no active lockout)
     * entry near the head; if it finds none the map grows by one and a WARN is logged. All
     * mutations and removals are guarded by synchronized(entries).
     */
    private final Map<String, Entry> entries;

    /** Number of running requests per (scope, key), see {@link #tryEnter}. Holds no key without a running request. */
    private final Map<String, Integer> running = new ConcurrentHashMap<>();

    private org.codelibs.core.timer.TimeoutTask sweepTask;

    /**
     * Default constructor used by the DI container. Uses
     * {@link System#currentTimeMillis} as the clock and {@link #DEFAULT_MAX_ENTRIES}
     * as the initial cap; {@link #init()} may override the cap from
     * {@code FessConfig} once DI is fully wired.
     */
    public LoginRateLimiter() {
        this(System::currentTimeMillis, DEFAULT_MAX_ENTRIES);
    }

    LoginRateLimiter(final LongSupplier clock) {
        this(clock, DEFAULT_MAX_ENTRIES);
    }

    LoginRateLimiter(final LongSupplier clock, final int maxEntries) {
        this.clock = clock;
        this.effectiveCap = maxEntries;
        // accessOrder=false: a lookup does not move an entry; only evictIdleEntry reorders. We do NOT
        // override removeEldestEntry — eviction is performed explicitly in insertWithEviction so
        // locked-out entries are never evicted.
        this.entries = new LinkedHashMap<>(16, 0.75f, false);
    }

    /**
     * Inserts a fresh Entry for {@code mapKey}, performing best-effort eviction to honour
     * {@link #effectiveCap}. If {@link #evictIdleEntry} finds nothing to remove, the map is
     * allowed to grow above cap by one and a WARN is logged (best-effort policy: prefer
     * correctness over a strict cap).
     *
     * <p>Must be called while holding {@code synchronized(entries)}.</p>
     *
     * @return the Entry now associated with {@code mapKey}
     */
    private Entry insertWithEviction(final String mapKey, final long now) {
        if (entries.size() >= effectiveCap && !evictIdleEntry(now) && !capWarnLogged) {
            // Every entry examined is locked-out or has a recent hit. Best-effort policy:
            // allow the map to grow by one rather than evicting a locked entry, and log
            // WARN so operators see the cap-pressure signal.
            logger.warn("""
                    LoginRateLimiter entries map at cap={} but no idle entry among the {} examined \
                    (all locked or active); growing temporarily. \
                    Consider increasing theme.api.login.rate.limit.max.entries or investigating traffic anomaly.""", effectiveCap,
                    EVICTION_SCAN_LIMIT);
            capWarnLogged = true;
        }
        final Entry e = new Entry();
        entries.put(mapKey, e);
        return e;
    }

    /**
     * Examines up to {@link #EVICTION_SCAN_LIMIT} entries from the head of the map and removes the
     * first one whose lockout has expired AND whose hit-deque contains no timestamp newer than the
     * {@code idleWindowMs} threshold. Locked-out entries (lockUntilEpochMs >= now) are NEVER evicted
     * — M-4: otherwise an attacker could pump bogus usernames to silently release a victim's
     * lockout. The examined entries that are kept move to the tail, so the next call continues
     * with the entries behind them.
     *
     * <p>The {@code idleWindowMs} bound must not be shorter than any sliding window: the
     * call sites use 60s, so it is at least {@link #MIN_IDLE_WINDOW_SECONDS} and defaults
     * to {@link #DEFAULT_IDLE_WINDOW_SECONDS}.</p>
     *
     * <p>Must be called while holding {@code synchronized(entries)}.</p>
     *
     * @return true if an entry was removed
     */
    private boolean evictIdleEntry(final long now) {
        final Map<String, Entry> kept = new LinkedHashMap<>();
        boolean evicted = false;
        final Iterator<Map.Entry<String, Entry>> it = entries.entrySet().iterator();
        while (!evicted && kept.size() < EVICTION_SCAN_LIMIT && it.hasNext()) {
            final Map.Entry<String, Entry> en = it.next();
            final Entry candidate = en.getValue();
            synchronized (candidate) {
                // Hits are appended in chronological order, so peekLast() is the newest one.
                if (candidate.lockUntilEpochMs < now && (candidate.hits.isEmpty() || candidate.hits.peekLast() < now - idleWindowMs)) {
                    evicted = true;
                } else {
                    kept.put(en.getKey(), candidate);
                }
            }
            it.remove();
        }
        // The same Entry instances go back: a caller may already hold one of them.
        entries.putAll(kept);
        return evicted;
    }

    /**
     * Called by Lasta Di after the component is bound. Reads the
     * {@code theme.api.login.rate.limit.max.entries} property (if present) to
     * override the default cap, and {@code theme.api.login.rate.limit.idle.window.seconds},
     * {@code theme.api.login.rate.limit.sweep.interval.seconds} and {@code rate.limit.ipv6.prefix.length}, then registers a
     * periodic sweep task via {@link TimeoutManager} — the same pattern used by
     * CoordinatorHelper and LogNotificationHelper. A missing or non-positive value keeps
     * the default.
     */
    @PostConstruct
    public void init() {
        try {
            final Integer configCap = ComponentUtil.getFessConfig().getThemeApiLoginRateLimitMaxEntriesAsInteger();
            if (configCap != null && configCap > 0) {
                effectiveCap = configCap;
            }
        } catch (final Exception e) {
            // FessConfig not available in slim test harnesses — keep DEFAULT_MAX_ENTRIES.
            logger.debug("LoginRateLimiter: could not read max entries from FessConfig; using default={}", effectiveCap);
        }
        idleWindowMs = Math.max(positiveOrDefault(() -> ComponentUtil.getFessConfig().getThemeApiLoginRateLimitIdleWindowSecondsAsInteger(),
                "theme.api.login.rate.limit.idle.window.seconds", DEFAULT_IDLE_WINDOW_SECONDS), MIN_IDLE_WINDOW_SECONDS) * 1_000L;
        sweepIntervalSeconds =
                positiveOrDefault(() -> ComponentUtil.getFessConfig().getThemeApiLoginRateLimitSweepIntervalSecondsAsInteger(),
                        "theme.api.login.rate.limit.sweep.interval.seconds", SWEEP_INTERVAL_SECONDS);
        ipv6PrefixLength = positiveOrDefault(() -> ComponentUtil.getFessConfig().getRateLimitIpv6PrefixLengthAsInteger(),
                "rate.limit.ipv6.prefix.length", IpAddressUtil.DEFAULT_IPV6_PREFIX_LENGTH);
        try {
            sweepTask = TimeoutManager.getInstance().addTimeoutTarget(this::sweep, sweepIntervalSeconds, true);
            if (logger.isInfoEnabled()) {
                logger.info("LoginRateLimiter sweep scheduled: intervalSeconds={}, idleWindowSeconds={}, maxEntries={}",
                        sweepIntervalSeconds, idleWindowMs / 1_000L, effectiveCap);
            }
        } catch (final Exception e) {
            // TimeoutManager may be absent in slim test DI graphs — degrade gracefully.
            logger.warn("LoginRateLimiter could not register sweep task; map will not be automatically evicted.", e);
        }
    }

    private static int positiveOrDefault(final Supplier<Integer> setting, final String key, final int defaultValue) {
        try {
            final Integer value = setting.get();
            if (value != null && value > 0) {
                return value;
            }
        } catch (final Exception e) {
            logger.warn("LoginRateLimiter could not read {}; using default={}", key, defaultValue, e);
        }
        return defaultValue;
    }

    /** Stops the background sweep task on shutdown. */
    @PreDestroy
    public void destroy() {
        if (sweepTask != null) {
            sweepTask.stop();
        }
    }

    private String toMapKey(final Scope scope, final String key) {
        return scope.name() + ":" + (scope == Scope.IP ? IpAddressUtil.toBucketKey(key, ipv6PrefixLength) : key);
    }

    /**
     * Attempts to consume one slot in the (scope, key) bucket within a sliding
     * window of {@code windowSeconds}. Expired timestamps at the head of the
     * queue are evicted first; if the bucket is currently locked out or already
     * at {@code maxPerWindow} the call returns {@code false} without recording
     * a hit.
     *
     * <p>MJ-6: empty or null {@code key} is denied rather than silently
     * allowed; an empty key usually means the caller failed to resolve the
     * client identity, and granting access would bypass the gate entirely.</p>
     *
     * @param scope rate-limit scope (e.g. IP, USER, CHAT)
     * @param key bucket key (e.g. IP address or username)
     * @param maxPerWindow upper bound of attempts permitted within {@code windowSeconds};
     *                     values {@code <= 0} disable the gate and return {@code true}
     * @param windowSeconds sliding-window width in seconds
     * @return {@code true} if the slot was consumed, {@code false} if the bucket is full or locked out
     */
    public boolean allow(final Scope scope, final String key, final int maxPerWindow, final int windowSeconds) {
        if (maxPerWindow <= 0) {
            return true;
        }
        // MJ-6: empty or null key is denied rather than silently allowed.
        // Defense-in-depth: an empty key usually means the caller failed to resolve
        // the client IP or username; granting access would bypass the gate entirely.
        if (key == null || key.isEmpty()) {
            return false;
        }
        final String mapKey = toMapKey(scope, key);
        final long now = clock.getAsLong();
        final long windowMs = windowSeconds * 1_000L;
        final Entry e;
        synchronized (entries) {
            Entry existing = entries.get(mapKey);
            if (existing == null) {
                existing = insertWithEviction(mapKey, now);
            }
            e = existing;
        }
        synchronized (e) {
            if (now < e.lockUntilEpochMs) {
                return false;
            }
            while (!e.hits.isEmpty() && e.hits.peekFirst() < now - windowMs) {
                e.hits.pollFirst();
            }
            if (e.hits.size() >= maxPerWindow) {
                return false;
            }
            e.hits.addLast(now);
            return true;
        }
    }

    /**
     * Returns true when a fresh attempt against (scope, key) would currently be admitted by
     * {@link #allow}, but without consuming a bucket slot. Use this to short-circuit work
     * (e.g. credential verification) when the bucket is already exhausted, then call
     * {@link #allow} only on the failure path so success and system-error paths do not
     * count against the legitimate user's quota.
     *
     * <p>MJ-6: returns {@code false} (deny) when key is null or empty — defense in depth.
     * Empty key means the caller could not resolve the identity; passing rather than denying
     * would silently bypass the gate.</p>
     *
     * @param scope rate-limit scope (e.g. IP, USER, CHAT)
     * @param key bucket key (e.g. IP address or username)
     * @param maxPerWindow upper bound of attempts permitted within {@code windowSeconds}
     * @param windowSeconds sliding-window width
     * @return true if a subsequent {@link #allow} would currently succeed
     */
    public boolean peek(final Scope scope, final String key, final int maxPerWindow, final int windowSeconds) {
        if (maxPerWindow <= 0) {
            return true;
        }
        // MJ-6: empty/null key → deny (same rationale as allow()).
        if (key == null || key.isEmpty()) {
            return false;
        }
        final String mapKey = toMapKey(scope, key);
        final long now = clock.getAsLong();
        final long windowMs = windowSeconds * 1_000L;
        final Entry e;
        synchronized (entries) {
            e = entries.get(mapKey);
        }
        if (e == null) {
            return true;
        }
        synchronized (e) {
            if (now < e.lockUntilEpochMs) {
                return false;
            }
            // Note: we intentionally do not evict expired hits here — peek is a side-effect-free
            // check; the next allow() will evict them. This keeps peek() cheap and predictable.
            int active = 0;
            for (final long t : e.hits) {
                if (t >= now - windowMs) {
                    active++;
                }
            }
            return active < maxPerWindow;
        }
    }

    /**
     * Locks out (scope, key) for {@code lockoutSeconds}, starting now.
     *
     * <p><b>An already-active lockout is never extended.</b> Every caller re-invokes this
     * method on each refused request, and {@link #allow}/{@link #peek} keep returning
     * {@code false} for the whole lockout — so re-stamping the deadline from the current
     * time would push the release point forward on every retry and a client that kept
     * polling would never be released, contradicting the {@code Retry-After:
     * lockoutSeconds} header the callers advertise (RFC 9110). Calls that arrive while
     * {@code now < lockUntilEpochMs} are therefore no-ops; a fresh lockout is armed only
     * once the previous one has elapsed.</p>
     *
     * <p>m-21: a shorter {@code lockoutSeconds} value supplied in a second call still never
     * shrinks an existing longer lockout. Note that the guard is <em>first deadline wins</em>,
     * not "stricter deadline wins": while a lockout is active the incoming
     * {@code lockoutSeconds} is not consulted at all, so a <em>longer</em> value is ignored
     * too. Since callers re-read the duration from configuration on every request, raising
     * {@code theme.api.login.lockout.seconds} does not lengthen a lockout that is already
     * running; the new value applies from the next lockout onwards. The guard still subsumes
     * the former {@code Math.max} for the m-21 direction: when no lockout is active the
     * stored deadline is already in the past, so {@code now + lockoutSeconds} is
     * unconditionally the larger value.</p>
     *
     * <p><b>Release is only as prompt as the sliding window allows.</b> {@link #allow} and
     * {@link #peek} return early while locked out, <em>before</em> the window-pruning step, so
     * the recorded hits are frozen for the duration of the lockout. When
     * {@code lockoutSeconds <= windowSeconds} those hits are therefore still in-window at the
     * moment the lockout expires, the next request is refused again, and the caller arms a
     * fresh lockout: effective release is about {@code windowSeconds + lockoutSeconds} and the
     * advertised {@code Retry-After} <em>understates</em> it. The loop is bounded — a refused
     * request records no new hit — and at the shipped defaults ({@code lockoutSeconds = 900},
     * window {@code 60}) it cannot occur. Callers advertise the configured duration rather
     * than the remaining time, so {@code Retry-After} over-states the wait on every retry
     * after the first; this class exposes no remaining-time accessor.</p>
     *
     * <p>The return value tells the caller whether this particular call armed the lockout.
     * Callers invoke this method on every refused request, so without it they cannot tell the
     * one request that triggered the lockout from the stream of retries that follow — and
     * logging each refusal at WARN would let a locked-out client generate unbounded log volume.
     * It is a best-effort signal for log volume, not an exactly-once guarantee: the entry is
     * resolved under the {@code entries} monitor and stamped under the entry monitor, so a
     * concurrent {@link #clear} (successful login), {@link #sweep} or eviction that unmaps the
     * entry in between can make the stamp land on a detached {@code Entry} — the call then
     * reports {@code true} although no lockout is in effect, and a second caller can report
     * {@code true} for the same key. Suppression is also keyed per {@code (scope, key)}, and
     * both key components are caller-supplied (client IP and user name), so the "one WARN per
     * lockout" bound holds per bucket, not per client.</p>
     *
     * @param scope rate-limit scope (e.g. IP, USER, CHAT) that the lockout applies to
     * @param key bucket key being locked out (e.g. IP address or username); ignored when {@code null} or empty
     * @param lockoutSeconds duration of the lockout in seconds; ignored when {@code <= 0}
     * @return {@code true} if this call armed a new lockout, {@code false} if the call was
     *         ignored (disabled or missing key) or a lockout was already active
     */
    public boolean lockOut(final Scope scope, final String key, final int lockoutSeconds) {
        if (key == null || key.isEmpty() || lockoutSeconds <= 0) {
            return false;
        }
        final String mapKey = toMapKey(scope, key);
        final long now = clock.getAsLong();
        final Entry e;
        synchronized (entries) {
            Entry existing = entries.get(mapKey);
            if (existing == null) {
                existing = insertWithEviction(mapKey, now);
            }
            e = existing;
        }
        synchronized (e) {
            if (now < e.lockUntilEpochMs) {
                // Already locked out: keep the original deadline so the advertised
                // Retry-After stays truthful instead of self-extending on every retry.
                return false;
            }
            e.lockUntilEpochMs = now + lockoutSeconds * 1_000L;
            return true;
        }
    }

    /**
     * Clears the rate-limit bucket for (scope, key) after a successful login so that
     * the user is not penalized for earlier failed attempts in the same window.
     *
     * <p>MJ-5: called by LoginHandler on the successful-login path for Scope.USER, whose
     * key is the (client IP, username) composite, so only that user's own failures are
     * forgiven. This prevents a legitimate user who previously exceeded the window from
     * being locked out on their next login after the correct password is supplied.</p>
     *
     * <p>Do not use this for Scope.IP on a successful login: the IP bucket also holds the
     * attempts of other users behind the same address, and wiping it would give anyone with
     * one valid account a fresh allowance of password guesses per success. Use
     * {@link #release} there.</p>
     *
     * @param scope the rate-limit scope
     * @param key the bucket key (username or IP address)
     */
    public void clear(final Scope scope, final String key) {
        if (key == null || key.isEmpty()) {
            return;
        }
        final String mapKey = toMapKey(scope, key);
        synchronized (entries) {
            entries.remove(mapKey);
        }
    }

    /**
     * Gives back the single slot that the caller's own just-completed attempt consumed from
     * the (scope, key) bucket, by removing that bucket's most recent hit.
     *
     * <p>Use this instead of {@link #clear} for a bucket that is shared by clients the caller
     * cannot tell apart, i.e. {@link Scope#IP}. Callers consume a slot on entry of every
     * attempt, so a successful attempt leaves its own hit in the bucket; {@code clear()} would
     * also erase every hit recorded by other attempts behind the same address, which lets
     * anyone holding one valid account buy a fresh allowance of password guesses with each
     * successful login. Releasing only the caller's slot keeps those earlier hits counted.</p>
     *
     * <p>A lockout is never touched: it is neither lifted nor shortened. The call is a no-op
     * when {@code key} is {@code null} or empty, or when no such bucket exists. Under
     * concurrency "the most recent hit" may belong to another request that was admitted in
     * between; since hits are interchangeable the net effect on the bucket is the same.</p>
     *
     * @param scope the rate-limit scope
     * @param key the bucket key (e.g. IP address); ignored when {@code null} or empty
     */
    public void release(final Scope scope, final String key) {
        if (key == null || key.isEmpty()) {
            return;
        }
        final String mapKey = toMapKey(scope, key);
        final Entry e;
        synchronized (entries) {
            e = entries.get(mapKey);
        }
        if (e == null) {
            return;
        }
        synchronized (e) {
            e.hits.pollLast();
        }
    }

    /**
     * Takes one of the {@code max} slots for requests of (scope, key) that are running at the same time.
     * This is independent of the sliding window of {@link #allow}. A caller that got {@code true} with a
     * positive {@code max} must call {@link #leave} once when its request ends; a refused call takes
     * nothing.
     *
     * @param scope rate-limit scope (e.g. CHAT)
     * @param key bucket key; an empty or null key is denied, as in {@link #allow}
     * @param max upper bound of requests running at the same time; a value {@code <= 0} disables the gate,
     *            returns {@code true} and takes no slot, so {@link #leave} must not be called for it
     * @return {@code true} if the request may run
     */
    public boolean tryEnter(final Scope scope, final String key, final int max) {
        if (max <= 0) {
            return true;
        }
        if (key == null || key.isEmpty()) {
            return false;
        }
        final boolean[] entered = { false };
        running.compute(toMapKey(scope, key), (k, count) -> {
            final int current = count == null ? 0 : count;
            if (current >= max) {
                return count;
            }
            entered[0] = true;
            return current + 1;
        });
        return entered[0];
    }

    /**
     * Gives back a slot taken by {@link #tryEnter}. The entry of (scope, key) is removed when no request
     * of it is running. A call for a key without a running request does nothing.
     *
     * @param scope rate-limit scope
     * @param key bucket key; ignored when {@code null} or empty
     */
    public void leave(final Scope scope, final String key) {
        if (key == null || key.isEmpty()) {
            return;
        }
        running.computeIfPresent(toMapKey(scope, key), (k, count) -> count > 1 ? count - 1 : null);
    }

    /** @return the number of (scope, key) pairs with a running request */
    int runningKeyCount() {
        return running.size();
    }

    /**
     * Removes entries that no longer count anything; safe to call from any thread. Hits are pruned
     * lazily by {@link #allow}, so an entry used once and abandoned keeps its last hit: drop the hits
     * older than {@link #idleWindowMs} first, then remove the entry if it has no hit left. A locked-out
     * entry is left as it is.
     */
    public void sweep() {
        final long now = clock.getAsLong();
        synchronized (entries) {
            final Iterator<Map.Entry<String, Entry>> it = entries.entrySet().iterator();
            while (it.hasNext()) {
                final Map.Entry<String, Entry> en = it.next();
                final Entry existing = en.getValue();
                synchronized (existing) {
                    if (existing.lockUntilEpochMs >= now) {
                        continue;
                    }
                    while (!existing.hits.isEmpty() && existing.hits.peekFirst() < now - idleWindowMs) {
                        existing.hits.pollFirst();
                    }
                    if (existing.hits.isEmpty()) {
                        it.remove();
                    }
                }
            }
            // The pressure is over: report the next time the cap is reached.
            if (entries.size() < effectiveCap / 2) {
                capWarnLogged = false;
            }
        }
        if (logger.isDebugEnabled()) {
            synchronized (entries) {
                logger.debug("LoginRateLimiter.sweep completed: remaining entries={}", entries.size());
            }
        }
    }
}
