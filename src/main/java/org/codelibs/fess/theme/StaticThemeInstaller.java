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
package org.codelibs.fess.theme;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.apache.commons.io.FileUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.lastaflute.web.util.LaServletContextUtil;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;

/**
 * Installs themes from uploaded ZIP archives.
 *
 * <p>The installer enforces security guards against ZipSlip, oversized
 * extractions, excessive entry counts, and compression-ratio bombs. Successful
 * extractions are promoted into the active themes directory via an atomic
 * directory rename so partial installs never become visible to readers.</p>
 *
 * <p>Lifecycle:</p>
 * <ol>
 *   <li>Stream the archive into a staging directory under
 *       {@code themes/.staging-&lt;uuid&gt;}.</li>
 *   <li>Validate the embedded {@code theme.yml} via {@link ThemeManifest}.</li>
 *   <li>If a theme with the same name exists, rename it to an {@code .attic-}
 *       backup so a failed promotion can roll back. The attic's
 *       {@code lastModifiedTime} is reset to "now" right after the rename so
 *       the {@code theme.upload.attic.retention.days} window starts from the
 *       install moment, not the original theme directory's age.</li>
 *   <li>Atomically rename the staging directory to {@code themes/&lt;name&gt;}
 *       and reload the {@link ThemeRegistry}.</li>
 *   <li>On success the attic backup is retained per
 *       {@code theme.upload.attic.retention.days} (default
 *       {@value #DEFAULT_ATTIC_RETENTION_DAYS} days) and aged out by
 *       {@link #cleanupOldAtticDirs(Path)}; it is no longer eagerly deleted.</li>
 * </ol>
 */
public class StaticThemeInstaller {

    /**
     * Default constructor. Configured limits are read from {@link FessConfig}
     * during {@link #init()}; falls back to built-in defaults when DI is absent.
     */
    public StaticThemeInstaller() {
        // default constructor for DI
    }

    private static final Logger logger = LogManager.getLogger(StaticThemeInstaller.class);

    /** Injected Fess configuration used to resolve limits and the themes directory. */
    @Resource
    protected FessConfig fessConfig;

    /** Injected theme registry reloaded after successful install/delete. */
    @Resource
    protected ThemeRegistry themeRegistry;

    private Path themesDirOverride;
    private long maxExtractedSize = 209_715_200L;
    private int maxEntries = 1000;
    private int maxCompressionRatio = 100;
    /** Incremental zip-bomb guard: maximum allowed cumulative uncompressed/compressed ratio. */
    private int zipRatioMax = 50;
    /** Incremental zip-bomb guard: minimum cumulative compressed bytes before ratio is evaluated (suppresses FP on tiny archives). */
    private long zipRatioCheckThresholdBytes = 65_536L;
    /** Test seam: when non-null, overrides the {@code FessConfig}-driven attic retention. */
    private Integer atticRetentionDaysOverride;

    /**
     * Wire configuration keys from {@link FessConfig} and sweep JVM-crash
     * orphan staging directories at container startup.
     *
     * <p>Hardcoded field values above serve as defaults when {@code FessConfig}
     * is absent (e.g. unit tests where DI is not set up).</p>
     */
    @PostConstruct
    public void init() {
        if (fessConfig != null) {
            try {
                final Integer cfgExtracted = fessConfig.getThemeUploadMaxExtractedSizeAsInteger();
                if (cfgExtracted != null) {
                    maxExtractedSize = cfgExtracted.longValue();
                }
                final Integer cfgEntries = fessConfig.getThemeUploadMaxEntriesAsInteger();
                if (cfgEntries != null) {
                    maxEntries = cfgEntries;
                }
                final Integer cfgRatio = fessConfig.getThemeUploadMaxCompressionRatioAsInteger();
                if (cfgRatio != null) {
                    maxCompressionRatio = cfgRatio;
                }
                final Integer cfgZipRatioMax = fessConfig.getThemeUploadZipRatioMaxAsInteger();
                if (cfgZipRatioMax != null) {
                    zipRatioMax = cfgZipRatioMax;
                }
                final Integer cfgZipRatioThreshold = fessConfig.getThemeUploadZipRatioCheckThresholdBytesAsInteger();
                if (cfgZipRatioThreshold != null) {
                    zipRatioCheckThresholdBytes = cfgZipRatioThreshold.longValue();
                }
            } catch (final Exception e) {
                logger.warn("Failed to read theme upload config from FessConfig; using defaults", e);
            }
        }
        // Sweep JVM-crash orphan staging directories from previous runs.
        try {
            cleanupOldAtticDirs(resolveThemesDir());
        } catch (final Exception e) {
            logger.warn("Failed to sweep orphan staging dirs at startup", e);
        }
    }

    /**
     * Pattern from spec §4.2 — delegated to {@link ThemeManifest#NAME_PATTERN}
     * to avoid drift between the two identical regexes.
     */
    private static final Pattern NAME_RE = ThemeManifest.NAME_PATTERN;

    /**
     * Denylist of path segments that must never appear in a ZIP entry name.
     * Note: only these exact segment names are blocked; segments merely starting
     * with '.' are now permitted (e.g. .well-known).
     */
    private static final Set<String> DENIED_SEGMENTS = Set.of(".git", ".svn", ".hg", "__MACOSX", ".DS_Store");

    /**
     * File extensions of server-side pages the servlet container would evaluate rather than
     * serve as files. A theme is plain files only, so these are refused at install time
     * and never served from {@code /themes/}.
     */
    private static final List<String> SERVER_SIDE_EXTENSIONS = List.of(".jsp", ".jspx", ".jspf");

    /**
     * Returns whether the path names a server-side page (JSP and the like) rather than a static
     * file. Compared case-insensitively.
     *
     * @param path a ZIP entry name or request path
     * @return true when the path ends with one of the server-side page extensions
     */
    public static boolean isServerSidePage(final String path) {
        if (path == null) {
            return false;
        }
        final String lower = path.toLowerCase(Locale.ROOT);
        for (final String ext : SERVER_SIDE_EXTENSIONS) {
            if (lower.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }

    /** Retention duration in days for attic dirs (used when fessConfig is absent). */
    private static final int DEFAULT_ATTIC_RETENTION_DAYS = 7;

    /** Staging dirs older than this (orphaned from JVM crashes) are cleaned up. */
    private static final long ORPHAN_STAGING_MAX_AGE_HOURS = 1L;

    /** Test seam: returns the currently active default theme name, or {@code null}. */
    private Supplier<String> activeDefaultProbe;

    /** Supplies the running Fess product version ("major.minor"); overridable in tests. */
    private Supplier<String> productVersionSupplier;

    /** Raised on any failure during ZIP validation or extraction. */
    public static class InstallException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        /** Structured error codes for callers that need to dispatch on the cause. */
        public enum Code {
            /** Theme name failed regex validation. */
            INVALID_NAME,
            /** Refused because the theme is the currently active default. */
            ACTIVE_DEFAULT,
            /** Deletion refused because the theme is bundled with the WAR and is the last-resort fallback. */
            BUILT_IN,
            /** Theme directory not found under the themes root. */
            NOT_FOUND,
            /** ZIP extraction failed (e.g. ZipSlip, denied segment). */
            EXTRACT_FAILED,
            /** Atomic directory rename failed during promotion or rollback. */
            MOVE_FAILED,
            /** {@code theme.yml} missing or failed validation. */
            MANIFEST_INVALID,
            /** Cumulative extracted size exceeded the configured limit. */
            SIZE_LIMIT,
            /** Number of ZIP entries exceeded the configured limit. */
            ENTRY_LIMIT,
            /** Per-entry compression ratio exceeded the configured limit. */
            RATIO_LIMIT,
            /** Cumulative uncompressed/compressed ratio exceeded the configured limit. */
            ZIP_BOMB_RATIO,
            /** The running Fess is older than the theme's declared minFessVersion. */
            INCOMPATIBLE_FESS_VERSION,
            /** Fallback for failures that do not fit any other category. */
            OTHER
        }

        /** Structured error code attached to this exception. */
        private final Code code;

        /**
         * Constructs an exception with the default {@link Code#OTHER OTHER} code.
         *
         * @param msg diagnostic message
         */
        public InstallException(final String msg) {
            super(msg);
            this.code = Code.OTHER;
        }

        /**
         * Constructs an exception with the default {@link Code#OTHER OTHER} code and a cause.
         *
         * @param msg diagnostic message
         * @param cause underlying throwable
         */
        public InstallException(final String msg, final Throwable cause) {
            super(msg, cause);
            this.code = Code.OTHER;
        }

        /**
         * Constructs an exception with the supplied structured code.
         *
         * @param code structured error code
         * @param msg diagnostic message
         */
        public InstallException(final Code code, final String msg) {
            super(msg);
            this.code = code;
        }

        /**
         * Constructs an exception with the supplied structured code and a cause.
         *
         * @param code structured error code
         * @param msg diagnostic message
         * @param cause underlying throwable
         */
        public InstallException(final Code code, final String msg, final Throwable cause) {
            super(msg, cause);
            this.code = code;
        }

        /**
         * Returns the structured error code associated with this exception.
         *
         * @return the structured error code
         */
        public Code code() {
            return code;
        }
    }

    /**
     * Installs a theme from the supplied ZIP stream.
     *
     * @param zipStream the archive content; the caller retains ownership of
     *        closing the underlying stream
     * @throws InstallException if validation, extraction, or promotion fails
     */
    public void installZip(final InputStream zipStream) {
        final Path themesDir = resolveThemesDir();
        try {
            Files.createDirectories(themesDir);
        } catch (final IOException e) {
            throw new InstallException(InstallException.Code.OTHER, "Failed to create themes dir " + themesDir, e);
        }
        final Path staging = themesDir.resolve(".staging-" + UUID.randomUUID());
        try {
            Files.createDirectory(staging);
            extract(zipStream, staging);
            final Path manifestPath = staging.resolve("theme.yml");
            if (!Files.isRegularFile(manifestPath)) {
                throw new InstallException(InstallException.Code.MANIFEST_INVALID, "theme.yml missing");
            }
            final ThemeManifest m;
            try (InputStream in = Files.newInputStream(manifestPath)) {
                try {
                    m = ThemeManifest.parse(in);
                } catch (final ThemeManifestException tme) {
                    throw new InstallException(InstallException.Code.MANIFEST_INVALID, "Invalid theme.yml: " + tme.getMessage(), tme);
                }
            }
            if (ThemeRegistry.LEGACY_BUILT_IN_THEME_NAME.equals(m.getName())) {
                // ThemeRegistry would not load it next to the bundled theme.
                throw new InstallException(InstallException.Code.BUILT_IN, "The theme name '" + m.getName()
                        + "' is reserved: the built-in theme is now '" + ThemeRegistry.BUILT_IN_THEME_NAME + "'");
            }
            final String productVersion = resolveProductVersion();
            if (!isFessVersionCompatible(m.getMinFessVersion(), productVersion)) {
                throw new InstallException(InstallException.Code.INCOMPATIBLE_FESS_VERSION, "Theme " + m.getName() + " requires Fess "
                        + m.getMinFessVersion() + " or later, but this server is " + productVersion);
            }
            if (isForeignFessLine(m.getVersion(), productVersion)) {
                logger.warn("Theme {} is versioned for another Fess line: themeVersion={}, fessVersion={}", m.getName(), m.getVersion(),
                        productVersion);
            }
            final Path target = themesDir.resolve(m.getName());
            // A-3: reject symlinks at the target path — a symlink could redirect the
            // atomic rename onto a location outside the themes directory.
            if (Files.isSymbolicLink(target)) {
                throw new InstallException(InstallException.Code.OTHER, "Refusing to install: target is a symbolic link: " + target);
            }
            Path attic = null;
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                attic = themesDir.resolve(
                        ".attic-" + m.getName() + "-" + Instant.now().toEpochMilli() + "-" + UUID.randomUUID().toString().substring(0, 8));
                moveDir(target, attic);
                // Files.move preserves the source dir's lastModifiedTime, so a long-lived
                // theme dir would be atticized with an old mtime and instantly culled by
                // cleanupOldAtticDirs. Reset to "now" so the retention window starts from
                // the install moment. Best effort: never fail the install on this.
                try {
                    Files.setLastModifiedTime(attic, FileTime.from(Instant.now()));
                } catch (final IOException mtimeErr) {
                    logger.warn("Failed to reset attic mtime; retention window may be shortened: attic={}", attic, mtimeErr);
                }
            }
            try {
                moveDir(staging, target);
            } catch (final IOException moveErr) {
                if (attic != null) {
                    try {
                        moveDir(attic, target);
                    } catch (final IOException rollbackErr) {
                        moveErr.addSuppressed(rollbackErr);
                        logger.error("Failed to roll back attic to target after move failure; "
                                + "manual recovery required: attic={}, target={}", attic, target, rollbackErr);
                    }
                }
                throw new InstallException(InstallException.Code.MOVE_FAILED, "Failed to finalize install", moveErr);
            }
            // Note: the previous attic is intentionally NOT deleted here. It is retained
            // per theme.upload.attic.retention.days (default DEFAULT_ATTIC_RETENTION_DAYS)
            // and aged out by cleanupOldAtticDirs to honor the §4.4 retention semantics.
            if (themeRegistry != null) {
                themeRegistry.reload();
            }
            if (logger.isInfoEnabled()) {
                logger.info("Installed theme name={} target={}", m.getName(), target);
            }
            cleanupOldAtticDirs(themesDir);
        } catch (final InstallException ex) {
            deleteRecursivelyQuiet(staging);
            throw ex;
        } catch (final Exception ex) {
            deleteRecursivelyQuiet(staging);
            throw new InstallException(InstallException.Code.OTHER, "Install failed: " + ex.getMessage(), ex);
        }
    }

    /**
     * Removes the theme directory atomically.
     *
     * <p>Refuses when (a) the name fails the spec §4.2 regex
     * ({@code ^[a-z0-9][a-z0-9_-]{0,63}$}), (b) the theme is
     * {@link ThemeRegistry#BUILT_IN_THEME_NAME} or its former name, i.e. the bundled theme that
     * {@link ThemeRegistry#resolveActiveTheme(String)} falls back to when nothing else
     * resolves, (c) the theme is the currently active default (per the configured probe or
     * {@link ThemeRegistry#resolveActiveTheme(String)}), or (d) the directory does not exist
     * under the themes root.</p>
     *
     * <p>Successful deletion atomically renames the directory to
     * {@code themes/.attic-<name>-<timestamp>/} — preserving the §4.4 7-day
     * retention semantics — and reloads the {@link ThemeRegistry}.</p>
     *
     * @param name the theme directory name; must match
     *        {@code ^[a-z0-9][a-z0-9_-]{0,63}$}
     * @throws InstallException on validation, lookup, or rename failure
     */
    public void delete(final String name) {
        if (name == null || !NAME_RE.matcher(name).matches()) {
            throw new InstallException(InstallException.Code.INVALID_NAME, "Invalid theme name: " + name);
        }
        if (ThemeRegistry.BUILT_IN_THEME_NAME.equals(name) || ThemeRegistry.LEGACY_BUILT_IN_THEME_NAME.equals(name)) {
            // The bundled theme is what ThemeRegistry falls back to when no other theme
            // resolves; deleting it would leave the instance with no static UI at all.
            throw new InstallException(InstallException.Code.BUILT_IN, "Cannot delete the built-in theme: " + name);
        }
        final String active = activeDefaultProbe != null ? activeDefaultProbe.get()
                : (themeRegistry == null ? null : themeRegistry.resolveActiveTheme(null).map(Theme::getName).orElse(null));
        if (name.equals(active)) {
            throw new InstallException(InstallException.Code.ACTIVE_DEFAULT, "Cannot delete active default theme: " + name);
        }
        final Path themesDir = resolveThemesDir();
        final Path target = themesDir.resolve(name);
        // A-3: reject symlinks at the target path — a symlink could redirect the
        // atomic rename onto a location outside the themes directory.
        if (Files.isSymbolicLink(target)) {
            throw new InstallException(InstallException.Code.OTHER, "Refusing to delete: target is a symbolic link: " + target);
        }
        if (!Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new InstallException(InstallException.Code.NOT_FOUND, "Theme not found: " + name);
        }
        final Path attic = themesDir
                .resolve(".attic-" + name + "-" + Instant.now().toEpochMilli() + "-" + UUID.randomUUID().toString().substring(0, 8));
        try {
            moveDir(target, attic);
        } catch (final IOException e) {
            throw new InstallException(InstallException.Code.MOVE_FAILED, "Failed to atticize theme " + name, e);
        }
        if (themeRegistry != null) {
            themeRegistry.reload();
        }
        if (logger.isInfoEnabled()) {
            logger.info("Deleted theme name={} attic={}", name, attic);
        }
        cleanupOldAtticDirs(themesDir);
    }

    private void extract(final InputStream in, final Path target) throws IOException {
        // Count raw bytes consumed from the underlying stream so the compression-ratio
        // guards still work for entries that omit compressed-size metadata (-1, as seen
        // with streamed/data-descriptor ZIPs); see the per-entry handling below.
        final CountingInputStream counting = new CountingInputStream(in);
        try (ZipInputStream zis = new ZipInputStream(counting)) {
            ZipEntry entry;
            int entries = 0;
            long total = 0;
            long cumulativeCompressed = 0L;
            long cumulativeUncompressed = 0L;
            long lastRawCount = 0L;
            final byte[] buffer = new byte[8192];
            while ((entry = zis.getNextEntry()) != null) {
                entries++;
                if (entries > maxEntries) {
                    throw new InstallException(InstallException.Code.ENTRY_LIMIT, "Too many entries (>" + maxEntries + ")");
                }
                final String name = entry.getName();
                // Reject null bytes, absolute paths, and backslashes
                if (name.contains("\0") || name.startsWith("/") || name.startsWith("\\") || name.contains("\\")) {
                    throw new InstallException(InstallException.Code.EXTRACT_FAILED, "Unsafe entry name: " + name);
                }
                // Per-segment checks: reject '..' segments exactly, and denylist segments
                for (final String seg : name.split("/", -1)) {
                    if ("..".equals(seg)) {
                        throw new InstallException(InstallException.Code.EXTRACT_FAILED, "Path traversal blocked: " + name);
                    }
                    if (DENIED_SEGMENTS.contains(seg)) {
                        throw new InstallException(InstallException.Code.EXTRACT_FAILED, "Denied entry segment '" + seg + "' in: " + name);
                    }
                }
                final Path resolved = target.resolve(name).normalize();
                if (!resolved.startsWith(target)) {
                    throw new InstallException(InstallException.Code.EXTRACT_FAILED, "ZipSlip blocked: " + name);
                }
                if (entry.isDirectory()) {
                    // A directory entry carries no content; content here would not be counted against the limits below.
                    if (zis.read(buffer) != -1) {
                        throw new InstallException(InstallException.Code.EXTRACT_FAILED, "Directory entry with data: " + name);
                    }
                    Files.createDirectories(resolved);
                    zis.closeEntry();
                    continue;
                }
                if (isServerSidePage(name)) {
                    throw new InstallException(InstallException.Code.EXTRACT_FAILED, "Server-side page not allowed in a theme: " + name);
                }
                final Path parent = resolved.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                long entrySize = 0;
                try (OutputStream os = Files.newOutputStream(resolved)) {
                    int read;
                    while ((read = zis.read(buffer)) > 0) {
                        entrySize += read;
                        total += read;
                        if (total > maxExtractedSize) {
                            throw new InstallException(InstallException.Code.SIZE_LIMIT, "Extracted size exceeds limit");
                        }
                        os.write(buffer, 0, read);
                    }
                }
                final long rawNow = counting.getCount();
                final long declaredCompressed = entry.getCompressedSize();
                // When an entry lacks compressed-size metadata (-1, e.g. streamed/data-descriptor
                // ZIPs), estimate it from the raw bytes consumed since the previous entry so the
                // ratio guards still engage instead of being silently skipped.
                final long compressed = declaredCompressed > 0 ? declaredCompressed : Math.max(1L, rawNow - lastRawCount);
                lastRawCount = rawNow;
                if (entrySize > 0) {
                    final long ratio = entrySize / Math.max(compressed, 1L);
                    if (ratio > maxCompressionRatio) {
                        throw new InstallException(InstallException.Code.RATIO_LIMIT, "Compression ratio for " + name + " exceeds limit");
                    }
                    // Accumulate for incremental zip-bomb ratio check.
                    cumulativeCompressed += compressed;
                    cumulativeUncompressed += entrySize;
                }
                // Incremental zip-bomb guard: once enough compressed bytes have been seen,
                // verify the cumulative ratio does not exceed the configured limit.
                if (cumulativeCompressed > zipRatioCheckThresholdBytes
                        && cumulativeUncompressed / Math.max(cumulativeCompressed, 1L) > zipRatioMax) {
                    logger.warn("Zip-bomb ratio exceeded: cumulativeUncompressed={}, cumulativeCompressed={}, ratio={}, ratioMax={}",
                            cumulativeUncompressed, cumulativeCompressed, cumulativeUncompressed / Math.max(cumulativeCompressed, 1L),
                            zipRatioMax);
                    throw new InstallException(InstallException.Code.ZIP_BOMB_RATIO,
                            "Cumulative compression ratio exceeds limit: cumulativeUncompressed=" + cumulativeUncompressed
                                    + " cumulativeCompressed=" + cumulativeCompressed);
                }
                zis.closeEntry();
            }
        }
    }

    /**
     * Atomically moves the directory {@code source} to {@code dest}. When the filesystem
     * cannot rename it, copies it to {@code dest} and then deletes {@code source}.
     *
     * <p>Exposed as an instance method (rather than a {@code static} helper) so
     * unit tests can subclass and inject failure modes to exercise the
     * promotion/rollback paths in {@link #installZip(InputStream)}.</p>
     *
     * @param source path to move
     * @param dest destination path
     * @throws IOException if the move fails on the underlying filesystem
     */
    protected void moveDir(final Path source, final Path dest) throws IOException {
        try {
            move(source, dest, StandardCopyOption.ATOMIC_MOVE);
        } catch (final java.nio.file.AtomicMoveNotSupportedException ex) {
            // A rename is refused across mounts, and by overlayfs for a directory that came with a
            // container image, such as the bundled theme of the Docker image. Files.move() cannot
            // move such a directory while it has content.
            FileUtils.copyDirectory(source.toFile(), dest.toFile());
            FileUtils.deleteDirectory(source.toFile());
        }
    }

    /**
     * Moves {@code source} to {@code dest} with {@link Files#move}. Tests override it to act like a
     * filesystem that refuses a rename.
     *
     * @param source path to move
     * @param dest destination path
     * @param options the copy options
     * @throws IOException if the move fails
     */
    protected void move(final Path source, final Path dest, final CopyOption... options) throws IOException {
        Files.move(source, dest, options);
    }

    /**
     * Sets the supplier used to resolve the running Fess product version.
     * Tests use this instead of registering a SystemHelper.
     *
     * @param supplier supplier returning a {@code major.minor} version string
     */
    public void setProductVersionSupplier(final Supplier<String> supplier) {
        this.productVersionSupplier = supplier;
    }

    /**
     * Resolves the running Fess product version, or {@code null} when it cannot
     * be determined (for example when DI is absent).
     *
     * @return the {@code major.minor} version string, or {@code null}
     */
    protected String resolveProductVersion() {
        if (productVersionSupplier != null) {
            return productVersionSupplier.get();
        }
        try {
            return ComponentUtil.getSystemHelper().getProductVersion();
        } catch (final Exception e) {
            logger.debug("Could not resolve the running Fess version", e);
            return null;
        }
    }

    /**
     * Returns {@code true} when a theme declaring {@code minFessVersion} may be
     * installed on a Fess of {@code productVersion}. Both are compared as
     * {@code (major, minor)} pairs. A blank or unparsable value on either side is
     * treated as compatible: the field is optional, and an unreadable value must
     * not block an otherwise valid install.
     *
     * @param minFessVersion the theme's declared floor, may be null
     * @param productVersion the running Fess version, may be null
     * @return true when the install is allowed
     */
    static boolean isFessVersionCompatible(final String minFessVersion, final String productVersion) {
        final int[] min = parseMajorMinor(minFessVersion);
        final int[] cur = parseMajorMinor(productVersion);
        if (min == null || cur == null) {
            return true;
        }
        if (cur[0] != min[0]) {
            return cur[0] > min[0];
        }
        return cur[1] >= min[1];
    }

    /**
     * Returns {@code true} when the theme's own version looks like a Fess-line
     * version (same major as the running Fess) but targets a different minor
     * line. A theme with its own versioning scheme (e.g. {@code 1.0.0}) has a
     * different major and is not reported, so third-party themes stay quiet.
     *
     * @param themeVersion the theme's version, may be null
     * @param productVersion the running Fess version, may be null
     * @return true when the theme is versioned for another Fess line
     */
    static boolean isForeignFessLine(final String themeVersion, final String productVersion) {
        final int[] theme = parseMajorMinor(themeVersion);
        final int[] cur = parseMajorMinor(productVersion);
        if (theme == null || cur == null) {
            return false;
        }
        return theme[0] == cur[0] && theme[1] != cur[1];
    }

    /**
     * Parses the leading {@code major.minor} of a version string.
     *
     * @param value the version string
     * @return a two-element array, or {@code null} when it cannot be parsed
     */
    private static int[] parseMajorMinor(final String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        final String[] parts = value.trim().split("\\.");
        if (parts.length < 2) {
            return null;
        }
        try {
            return new int[] { Integer.parseInt(parts[0]), Integer.parseInt(parts[1]) };
        } catch (final NumberFormatException e) {
            return null;
        }
    }

    private Path resolveThemesDir() {
        if (themesDirOverride != null) {
            return themesDirOverride;
        }
        final String configured = fessConfig == null ? "themes" : fessConfig.getThemeDirectoryPath();
        final Path p = Paths.get(configured);
        if (p.isAbsolute()) {
            return p;
        }
        try {
            final String realPath = LaServletContextUtil.getServletContext().getRealPath("/" + configured);
            if (realPath != null) {
                return Paths.get(realPath);
            }
        } catch (final Exception ignore) {
            // servlet context not available (unit test)
        }
        return p;
    }

    private static void deleteRecursivelyQuiet(final Path p) {
        if (p == null || !Files.exists(p)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(p)) {
            walk.sorted(Comparator.reverseOrder()).forEach(x -> {
                try {
                    Files.deleteIfExists(x);
                } catch (final Exception ignore) {
                    // best effort cleanup
                }
            });
        } catch (final Exception ignore) {
            // best effort cleanup
        }
    }

    /**
     * Recursively deletes {@code p} on a best-effort basis, returning whether the
     * tree is fully gone afterwards. Used by the success path of {@link #installZip}
     * so the caller can log a WARN if the previous attic could not be cleaned.
     *
     * @param p path to remove; {@code null} or non-existent paths are treated as
     *        success ({@code true})
     * @return {@code true} if {@code p} no longer exists, {@code false} otherwise
     */
    private static boolean deleteRecursivelyBestEffort(final Path p) {
        if (p == null || !Files.exists(p)) {
            return true;
        }
        deleteRecursivelyQuiet(p);
        return !Files.exists(p);
    }

    /**
     * Scans the themes directory for old {@code .attic-*} and orphaned
     * {@code .staging-*} directories and removes them on a best-effort basis.
     *
     * <ul>
     *   <li>{@code .attic-*} older than the configured retention period (default
     *       {@value #DEFAULT_ATTIC_RETENTION_DAYS} days) are deleted.</li>
     *   <li>{@code .staging-*} older than {@value #ORPHAN_STAGING_MAX_AGE_HOURS}
     *       hour(s) are considered JVM-crash orphans and are deleted.</li>
     * </ul>
     *
     * @param themesDir the themes root directory to scan
     */
    private void cleanupOldAtticDirs(final Path themesDir) {
        if (themesDir == null || !Files.isDirectory(themesDir)) {
            return;
        }
        int retentionDays = DEFAULT_ATTIC_RETENTION_DAYS;
        if (atticRetentionDaysOverride != null) {
            retentionDays = atticRetentionDaysOverride;
        } else if (fessConfig != null) {
            try {
                final Integer cfg = fessConfig.getThemeUploadAtticRetentionDaysAsInteger();
                if (cfg != null) {
                    retentionDays = cfg;
                }
            } catch (final Exception ignore) {
                // FessConfig unavailable during unit tests — use default
            }
        }
        final Instant atticCutoff = Instant.now().minus(retentionDays, ChronoUnit.DAYS);
        final Instant stagingCutoff = Instant.now().minus(ORPHAN_STAGING_MAX_AGE_HOURS, ChronoUnit.HOURS);
        try (Stream<Path> entries = Files.list(themesDir)) {
            // NOFOLLOW_LINKS: never follow symlinks when scanning for attic/staging dirs.
            entries.filter(p -> Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)).forEach(p -> {
                final String fname = p.getFileName().toString();
                final boolean isAttic = fname.startsWith(".attic-");
                final boolean isStaging = fname.startsWith(".staging-");
                if (!isAttic && !isStaging) {
                    return;
                }
                final Instant cutoff = isAttic ? atticCutoff : stagingCutoff;
                try {
                    final FileTime mtime = Files.getLastModifiedTime(p);
                    if (mtime.toInstant().isBefore(cutoff)) {
                        if (!deleteRecursivelyBestEffort(p)) {
                            logger.warn("Failed to clean up old directory: path={}", p);
                        } else if (logger.isInfoEnabled()) {
                            logger.info("Cleaned up old directory: path={}", p);
                        }
                    }
                } catch (final IOException e) {
                    logger.warn("Failed to check mtime for cleanup: path={}", p, e);
                }
            });
        } catch (final Exception e) {
            logger.warn("Failed to scan themes dir for cleanup: themesDir={}", themesDir, e);
        }
    }

    // ---- Test seams ----
    void setThemesDirOverride(final Path p) {
        this.themesDirOverride = p;
    }

    void setMaxExtractedSize(final long v) {
        this.maxExtractedSize = v;
    }

    void setMaxEntries(final int v) {
        this.maxEntries = v;
    }

    void setMaxCompressionRatio(final int v) {
        this.maxCompressionRatio = v;
    }

    void setZipRatioMax(final int v) {
        this.zipRatioMax = v;
    }

    void setZipRatioCheckThresholdBytes(final long v) {
        this.zipRatioCheckThresholdBytes = v;
    }

    void setThemeRegistry(final ThemeRegistry r) {
        this.themeRegistry = r;
    }

    void setActiveDefaultProbe(final Supplier<String> probe) {
        this.activeDefaultProbe = probe;
    }

    void setAtticRetentionDaysOverride(final Integer days) {
        this.atticRetentionDaysOverride = days;
    }

    /**
     * Test seam: invokes {@link #cleanupOldAtticDirs(Path)} against the resolved
     * themes directory.
     */
    void runCleanupOldAtticDirsForTest() {
        cleanupOldAtticDirs(resolveThemesDir());
    }

    /**
     * Counts the number of bytes read from the wrapped stream. Used to estimate
     * per-entry compressed size during ZIP extraction when the entry omits its
     * compressed-size metadata, so the compression-ratio bomb guards still apply.
     */
    private static final class CountingInputStream extends FilterInputStream {
        private long count;

        CountingInputStream(final InputStream in) {
            super(in);
        }

        long getCount() {
            return count;
        }

        @Override
        public int read() throws IOException {
            final int b = super.read();
            if (b != -1) {
                count++;
            }
            return b;
        }

        @Override
        public int read(final byte[] b, final int off, final int len) throws IOException {
            final int n = super.read(b, off, len);
            if (n > 0) {
                count += n;
            }
            return n;
        }
    }
}
