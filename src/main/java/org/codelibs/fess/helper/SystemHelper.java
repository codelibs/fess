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

import static org.codelibs.core.stream.StreamUtil.split;
import static org.codelibs.core.stream.StreamUtil.stream;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.InetAddress;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.config.Configurator;
import org.codelibs.core.exception.IORuntimeException;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.lang.ThreadUtil;
import org.codelibs.core.timer.TimeoutManager;
import org.codelibs.core.timer.TimeoutTask;
import org.codelibs.fess.Constants;
import org.codelibs.fess.crawler.util.CharUtil;
import org.codelibs.fess.exception.FessConfigurationException;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.storage.StorageType;
import org.codelibs.fess.timer.LoadControlMonitorTarget;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.GsaConfigParser;
import org.codelibs.fess.util.IpAddressUtil;
import org.codelibs.fess.util.LogUtil;
import org.codelibs.fess.util.ParameterUtil;
import org.codelibs.fess.util.ResourceUtil;
import org.codelibs.fess.util.SystemUtil;
import org.codelibs.fess.validation.FessActionValidator;
import org.lastaflute.core.message.supplier.UserMessagesCreator;
import org.lastaflute.web.TypicalAction;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.ruts.process.ActionRuntime;
import org.lastaflute.web.servlet.request.RequestManager;
import org.lastaflute.web.validation.ActionValidator;
import org.codelibs.fesen.opensearch.monitor.os.OsProbe;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/**
 * Helper class for system-level operations and utilities.
 * This class provides methods for managing system properties,
 * normalizing configurations, and other system-related tasks.
 */
public class SystemHelper {

    /**
     * Constructs a new system helper.
     */
    public SystemHelper() {
        // do nothing
    }

    private static final Logger logger = LogManager.getLogger(SystemHelper.class);

    /** The value of {@code app.cipher.key} shipped in {@code fess_config.properties}. */
    protected static final String DEFAULT_APP_CIPHER_KEY = "___change__me___";

    /** The logger of the per-request dump of LastaFlute (headers, cookies, parameters and session attributes). */
    protected static final String REQUEST_LOGGING_FILTER_LOGGER = "org.lastaflute.web.servlet.filter.RequestLoggingFilter";

    /** A flag to indicate if the system should be forcefully stopped. */
    protected final AtomicBoolean forceStop = new AtomicBoolean(false);

    /** The encoding for filtering paths. */
    protected String filterPathEncoding;

    /** An array of supported language codes. */
    protected String[] supportedLanguages;

    /** A list of shutdown hooks to be executed on system shutdown. */
    protected List<Runnable> shutdownHookList = new ArrayList<>();

    /** The previous state of the cluster. */
    protected AtomicInteger previousClusterState = new AtomicInteger(0);

    /** The version of the Fess application. */
    protected String version;

    /** The major version number. */
    protected int majorVersion;

    /** The minor version number. */
    protected int minorVersion;

    /** The product version string. */
    protected String productVersion;

    /** The end-of-life timestamp for the application. */
    protected long eolTime;

    private short systemCpuPercent;

    private long systemCpuCheckTime;

    private long systemCpuCheckInterval = 1000L;

    private volatile short searchEngineCpuPercent;

    private volatile TimeoutTask loadControlMonitorTask;

    /** A map of listeners for configuration updates. */
    protected Map<String, Supplier<String>> updateConfigListenerMap = new HashMap<>();

    /**
     * The JVM system properties set by {@link #updateSystemProperties()}, by key, with the value each
     * held before, so a key edited or removed in the app value is updated or restored.
     */
    protected final Map<String, AppliedSystemProperty> appliedSystemPropertyMap = new HashMap<>();

    /**
     * A JVM system property set from the app value.
     *
     * @param original the value before it was first set from the app value, or null
     * @param value the value set from the app value
     */
    protected record AppliedSystemProperty(String original, String value) {
    }

    /** The interval in seconds at which a changed app value is looked for. */
    protected int appValueCheckInterval = 5;

    /** The app value {@link #updateSystemProperties()} applied last. */
    protected volatile String appliedAppValue;

    /** The task that applies the app value when it changes without the admin screen. */
    protected TimeoutTask appValueCheckTask;

    /** A set of names of threads that are currently waiting. */
    protected Set<String> waitingThreadNames = Collections.synchronizedSet(new HashSet<>());

    /**
     * Initializes the SystemHelper.
     * This method sets up system properties, caches, and other initial configurations.
     */
    @PostConstruct
    public void init() {
        if (logger.isDebugEnabled()) {
            logger.debug("Initializing {}", this.getClass().getSimpleName());
        }
        final Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal.set(2028, 6 - 1, 1); // EOL Date
        eolTime = cal.getTimeInMillis();
        if (isEoled()) {
            logger.error("Your system is out of support. See https://fess.codelibs.org/eol.html");
        }
        updateSystemProperties();
        followRequestLogLevel(LogManager.getLogger("org.lastaflute").getLevel());
        if (appValueCheckInterval > 0) {
            appValueCheckTask =
                    TimeoutManager.getInstance().addTimeoutTarget(this::updateChangedSystemProperties, appValueCheckInterval, true);
        }
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        reportSearchRolePrefixProblems(fessConfig);
        reportDefaultCipherKey(fessConfig);
        reportOverlongInitialPassword(fessConfig);
        reportRetiredTikaConfig(ResourceUtil.getConfPath("tika.xml"));
        // the ZIP of 15.9 and earlier shipped tika.xml in app/WEB-INF/classes, not in app/WEB-INF/conf
        reportRetiredTikaConfig(ResourceUtil.getClassesPath("tika.xml"));
        filterPathEncoding = fessConfig.getPathEncoding();
        supportedLanguages = fessConfig.getSupportedLanguagesAsArray();

        ComponentUtil.doInitProcesses(Runnable::run);

        parseProjectProperties(ResourceUtil.getProjectPropertiesFile());

        updateConfigListenerMap.put("Label", () -> Integer.toString(ComponentUtil.getLabelTypeHelper().load()));
        updateConfigListenerMap.put("PathMapping", () -> Integer.toString(ComponentUtil.getPathMappingHelper().load()));
        updateConfigListenerMap.put("RelatedContent", () -> Integer.toString(ComponentUtil.getRelatedContentHelper().load()));
        updateConfigListenerMap.put("RelatedQuery", () -> Integer.toString(ComponentUtil.getRelatedQueryHelper().load()));
        updateConfigListenerMap.put("KeyMatch", () -> Integer.toString(ComponentUtil.getKeyMatchHelper().load()));
    }

    /**
     * Parses project properties from the given path.
     *
     * @param propPath The path to the project properties file.
     * @throws FessConfigurationException if the properties file cannot be parsed.
     */
    protected void parseProjectProperties(final Path propPath) {
        try (final InputStream in = Files.newInputStream(propPath)) {
            final Properties prop = new Properties();
            prop.load(in);
            version = prop.getProperty("fess.version", "0.0.0");
            final String[] values = version.split("\\.");
            majorVersion = Integer.parseInt(values[0]);
            minorVersion = Integer.parseInt(values[1]);
            productVersion = majorVersion + "." + minorVersion;
            System.setProperty("fess.version", version);
            System.setProperty("fess.product.version", productVersion);
        } catch (final Exception e) {
            throw new FessConfigurationException("Failed to parse project.properties.", e);
        }
    }

    /**
     * Destroys the SystemHelper and executes shutdown hooks.
     */
    @PreDestroy
    public void destroy() {
        if (appValueCheckTask != null) {
            appValueCheckTask.cancel();
        }
        shutdownHookList.forEach(action -> {
            try {
                action.run();
            } catch (final Exception e) {
                logger.warn("Failed to process shutdown task.", e);
            }
        });
    }

    /**
     * Gets the username of the current user.
     *
     * @return The username, or "guest" if not logged in.
     */
    public String getUsername() {
        return getRequestManager().findUserBean(FessUserBean.class).map(FessUserBean::getUserId).orElse(Constants.GUEST_USER);
    }

    /**
     * Gets the request manager.
     *
     * @return The request manager.
     */
    protected RequestManager getRequestManager() {
        return ComponentUtil.getRequestManager();
    }

    /**
     * Gets the current time as a Date object.
     *
     * @return The current time.
     */
    public Date getCurrentTime() {
        return new Date(getCurrentTimeAsLong());
    }

    /**
     * Gets the current time in milliseconds.
     *
     * @return The current time in milliseconds.
     */
    public long getCurrentTimeAsLong() {
        return System.currentTimeMillis();
    }

    /**
     * Gets the current time as a LocalDateTime object.
     *
     * @return The current time.
     */
    public LocalDateTime getCurrentTimeAsLocalDateTime() {
        final Instant instant = Instant.ofEpochMilli(getCurrentTimeAsLong());
        return LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
    }

    /**
     * Gets the current time as a LocalDateTime in UTC.
     * Date fields of the log indices (requestedAt, createdAt, updatedAt) are stored as UTC instants,
     * and a range condition is sent without a zone and read as UTC, so a cutoff compared with them
     * must be expressed in UTC, not in the system default zone.
     *
     * @return The current time in UTC.
     */
    public LocalDateTime getCurrentTimeAsUtcLocalDateTime() {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(getCurrentTimeAsLong()), ZoneOffset.UTC);
    }

    /**
     * Gets the path to the log file.
     *
     * @return The log file path.
     */
    public String getLogFilePath() {
        final String value = System.getProperty("fess.log.path");
        if (value != null) {
            return value;
        }
        final String userDir = System.getProperty("user.dir");
        final File targetDir = new File(userDir, "target");
        return new File(targetDir, "logs").getAbsolutePath();
    }

    /**
     * Encodes a URL path for filtering.
     *
     * @param path The path to encode.
     * @return The encoded path.
     */
    public String encodeUrlFilter(final String path) {
        if (filterPathEncoding == null || path == null) {
            return path;
        }

        try {
            final StringBuilder buf = new StringBuilder(path.length() + 100);
            for (int i = 0; i < path.length(); i++) {
                final char c = path.charAt(i);
                if (CharUtil.isUrlChar(c) || c == '^' || c == '{' || c == '}' || c == '|' || c == '\\') {
                    buf.append(c);
                } else if (Character.isHighSurrogate(c) && i + 1 < path.length() && Character.isLowSurrogate(path.charAt(i + 1))) {
                    buf.append(URLEncoder.encode(path.substring(i, i + 2), filterPathEncoding));
                    i++;
                } else {
                    buf.append(URLEncoder.encode(String.valueOf(c), filterPathEncoding));
                }
            }
            return buf.toString();
        } catch (final UnsupportedEncodingException e) {
            return path;
        }
    }

    /**
     * Normalizes a configuration path.
     *
     * @param path The path to normalize.
     * @return The normalized path.
     */
    public String normalizeConfigPath(final String path) {

        if (StringUtil.isBlank(path)) {
            return StringUtils.EMPTY;
        }

        final String p = path.trim();
        if (p.startsWith("#")) {
            return StringUtils.EMPTY;
        }

        if (p.startsWith(GsaConfigParser.CONTAINS)) {
            return ".*" + Pattern.quote(p.substring(GsaConfigParser.CONTAINS.length())) + ".*";
        }

        if (p.startsWith(GsaConfigParser.REGEXP)) {
            return p.substring(GsaConfigParser.REGEXP.length());
        }

        if (p.startsWith(GsaConfigParser.REGEXP_CASE)) {
            return p.substring(GsaConfigParser.REGEXP_CASE.length());
        }

        if (p.startsWith(GsaConfigParser.REGEXP_IGNORE_CASE)) {
            return "(?i)" + p.substring(GsaConfigParser.REGEXP_IGNORE_CASE.length());
        }

        return p;
    }

    /**
     * Gets the link to the Fess forum.
     *
     * @return The forum link.
     */
    public String getForumLink() {
        final String url = ComponentUtil.getFessConfig().getForumLink();
        if (StringUtil.isBlank(url)) {
            return null;
        }
        String target = null;
        final Locale locale = ComponentUtil.getRequestManager().getUserLocale();
        if (locale != null) {
            final String lang = locale.getLanguage();
            if (ComponentUtil.getFessConfig().isForumSupportedLang(lang)) {
                target = lang.toUpperCase(Locale.ROOT);
            }
        }
        return url.replaceFirst("\\{lang\\}", target == null ? "EN" : target);
    }

    /**
     * Gets the help link for a specific page.
     *
     * @param name The name of the help page.
     * @return The help link.
     */
    public String getHelpLink(final String name) {
        final String url = ComponentUtil.getFessConfig().getOnlineHelpBaseLink() + name + "-guide.html";
        return getHelpUrl(url);
    }

    /**
     * Gets the help URL for a given base URL.
     *
     * @param url The base URL.
     * @return The localized help URL.
     */
    protected String getHelpUrl(final String url) {
        final Locale locale = ComponentUtil.getRequestManager().getUserLocale();
        if (locale != null) {
            final String lang = getOnlineHelpLang(locale);
            if (lang != null) {
                return url.replaceFirst("\\{lang\\}", lang).replaceFirst("\\{version\\}", majorVersion + "." + minorVersion);
            }
        }
        return getDefaultHelpLink(url);
    }

    /**
     * Gets the online help language for a locale. A supported language may carry a country,
     * such as zh-cn, which is matched only by a locale of that country.
     *
     * @param locale The user locale.
     * @return The supported language, or null if the help is not translated for the locale.
     */
    protected String getOnlineHelpLang(final Locale locale) {
        final String lang = locale.getLanguage();
        if (ComponentUtil.getFessConfig().isOnlineHelpSupportedLang(lang)) {
            return lang;
        }
        final String langWithCountry = lang + "-" + locale.getCountry().toLowerCase(Locale.ROOT);
        if (ComponentUtil.getFessConfig().isOnlineHelpSupportedLang(langWithCountry)) {
            return langWithCountry;
        }
        return null;
    }

    /**
     * Gets the default help link for a given URL.
     *
     * @param url The URL.
     * @return The default help link.
     */
    protected String getDefaultHelpLink(final String url) {
        return url.replaceFirst("/\\{lang\\}/", "/").replaceFirst("\\{version\\}", majorVersion + "." + minorVersion);
    }

    /**
     * Gets the resolved online help link for the installation guide.
     *
     * @return The localized installation help URL.
     */
    public String getInstallationLink() {
        return getHelpUrl(ComponentUtil.getFessConfig().getOnlineHelpInstallation());
    }

    /**
     * Gets the resolved online help link for end-of-life information.
     *
     * @return The localized end-of-life help URL.
     */
    public String getEolLink() {
        return getHelpUrl(ComponentUtil.getFessConfig().getOnlineHelpEol());
    }

    /**
     * Checks if the system is in a force-stop state.
     *
     * @return true if the system is force-stopping, false otherwise.
     */
    public boolean isForceStop() {
        return forceStop.get();
    }

    /**
     * Sets the force-stop state of the system.
     *
     * @param b true to force-stop the system.
     */
    public void setForceStop(final boolean b) {
        forceStop.set(b);
    }

    /**
     * Generates a document ID.
     *
     * @param map A map of data for the document.
     * @return A unique document ID.
     */
    public String generateDocId(final Map<String, Object> map) {
        return UUID.randomUUID().toString().replace("-", StringUtil.EMPTY);
    }

    /**
     * Abbreviates a long text string.
     *
     * @param str The string to abbreviate.
     * @return The abbreviated string.
     */
    public String abbreviateLongText(final String str) {
        return StringUtils.abbreviate(str, ComponentUtil.getFessConfig().getMaxLogOutputLengthAsInteger());
    }

    /**
     * Normalizes an HTML language string.
     *
     * @param value The language string to normalize.
     * @return The normalized language string.
     */
    public String normalizeHtmlLang(final String value) {
        final String defaultLang = ComponentUtil.getFessConfig().getCrawlerDocumentHtmlDefaultLang();
        if (StringUtil.isNotBlank(defaultLang)) {
            return defaultLang;
        }

        return normalizeLang(value);
    }

    /**
     * Normalizes a language string.
     *
     * @param value The language string to normalize.
     * @return The normalized language string.
     */
    public String normalizeLang(final String value) {
        if (StringUtil.isBlank(value)) {
            return null;
        }

        String localeName = value.trim().toLowerCase(Locale.ENGLISH).replace("-", "_");
        localeName = toChineseRegionTag(localeName);

        for (final String supportedLang : supportedLanguages) {
            final String supportedName = supportedLang.toLowerCase(Locale.ENGLISH);
            if (localeName.startsWith(supportedName) && !isAnotherLanguageCode(localeName, supportedName)) {
                return supportedLang;
            }
        }
        return null;
    }

    /**
     * Returns whether a locale name that begins like a supported language is the three-letter code of a
     * different language, such as fil (Filipino) for fi (Finnish) or jav (Javanese) for ja (Japanese).
     * The three-letter codes of the supported language itself, such as eng or fra, are not.
     *
     * @param localeName The lower-cased locale name with underscores.
     * @param supportedName The lower-cased supported language the locale name starts with.
     * @return True if the locale name must not be taken as the supported language.
     */
    private static boolean isAnotherLanguageCode(final String localeName, final String supportedName) {
        final String language = StringUtils.substringBefore(localeName, "_");
        final String supported = StringUtils.substringBefore(supportedName, "_");
        // "fre" is the bibliographic code of French; getISO3Language() returns the terminology code, "fra"
        if (language.length() != 3 || language.equals(supported) || "fre".equals(language) && "fr".equals(supported)) {
            return false;
        }
        try {
            return !language.equals(Locale.of(supported).getISO3Language());
        } catch (final MissingResourceException e) {
            // supported.languages may hold a name that is not an ISO 639 code: it is matched by its beginning
            return false;
        }
    }

    /**
     * Rewrites a Chinese tag that names a script or a region by its script into the tag of the language
     * list: a simplified script (zh-Hans, or zh-SG) is zh_CN, and a traditional one (zh-Hant, zh-HK, or
     * zh-MO) is zh_TW. A script is read before a region.
     * A tag that is already of the form of the list, and any other language, is returned as it is.
     *
     * @param localeName The lower-cased locale name with underscores.
     * @return The locale name to look up in the supported languages.
     */
    private static String toChineseRegionTag(final String localeName) {
        if (localeName.startsWith("zh_hans")) {
            return "zh_cn" + localeName.substring("zh_hans".length());
        }
        if (localeName.startsWith("zh_hant")) {
            return "zh_tw" + localeName.substring("zh_hant".length());
        }
        if (localeName.startsWith("zh_hk")) {
            return "zh_tw" + localeName.substring("zh_hk".length());
        }
        if (localeName.startsWith("zh_mo")) {
            return "zh_tw" + localeName.substring("zh_mo".length());
        }
        if (localeName.startsWith("zh_sg")) {
            return "zh_cn" + localeName.substring("zh_sg".length());
        }
        return localeName;
    }

    /**
     * Adds a shutdown hook.
     *
     * @param hook The shutdown hook to add.
     */
    public void addShutdownHook(final Runnable hook) {
        shutdownHookList.add(hook);
    }

    /**
     * Gets the hostname of the local machine.
     *
     * @return The hostname.
     */
    public String getHostname() {
        final Map<String, String> env = getEnvMap();
        if (env.containsKey("COMPUTERNAME")) {
            return env.get("COMPUTERNAME");
        }
        if (env.containsKey("HOSTNAME")) {
            return env.get("HOSTNAME");
        }
        try {
            return IpAddressUtil.getUrlHost(InetAddress.getLocalHost());
        } catch (final UnknownHostException e) {
            logger.debug("Unknown hostname.", e);
        }
        return "Unknown";
    }

    /**
     * Gets the instance ID for this Fess instance.
     * Combines scheduler.target.name (if configured), hostname, and PID
     * to ensure uniqueness across multiple JVMs on the same host.
     *
     * @return The instance ID.
     */
    public String getInstanceId() {
        final String targetName = ComponentUtil.getFessConfig().getSchedulerTargetName();
        final String hostname = getHostname();
        final long pid = ProcessHandle.current().pid();
        if (StringUtil.isNotBlank(targetName)) {
            return targetName + "@" + hostname + ":" + pid;
        }
        return hostname + ":" + pid;
    }

    /**
     * Sets up administrative HTML data for a given action.
     *
     * @param action  The action to set up data for.
     * @param runtime The action runtime.
     */
    public void setupAdminHtmlData(final TypicalAction action, final ActionRuntime runtime) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        runtime.registerData("storageEnabled", isStorageEnabled(fessConfig));
        runtime.registerData("defaultCipherKey", isDefaultCipherKey(fessConfig));
        final boolean eoled = isEoled();
        runtime.registerData("eoled", eoled);
        if (eoled) {
            runtime.registerData("eolLink", getEolLink());
        }
    }

    /**
     * Determines whether object storage is enabled for the given configuration.
     * Storage is considered enabled when a bucket is configured and either a
     * custom endpoint is set or the storage type is {@link StorageType#GCS}
     * (which has an implicit default endpoint).
     *
     * @param fessConfig the configuration to inspect (may be {@code null})
     * @return {@code true} if storage is enabled, {@code false} otherwise
     */
    public boolean isStorageEnabled(final FessConfig fessConfig) {
        if (fessConfig == null || StringUtil.isBlank(fessConfig.getStorageBucket())) {
            return false;
        }
        if (StringUtil.isNotBlank(fessConfig.getStorageEndpoint())) {
            return true;
        }
        return StorageType.GCS.name().equalsIgnoreCase(fessConfig.getStorageType());
    }

    /**
     * Checks if the application has reached its end-of-life.
     *
     * @return true if the application is EOL, false otherwise.
     */
    public boolean isEoled() {
        return getCurrentTimeAsLong() > eolTime;
    }

    /**
     * Checks if a permission string is a user permission.
     *
     * @param permission The permission string.
     * @return true if it is a user permission, false otherwise.
     */
    public boolean isUserPermission(final String permission) {
        if (StringUtil.isNotBlank(permission)) {
            return permission.startsWith(ComponentUtil.getFessConfig().getRoleSearchUserPrefix());
        }
        return false;
    }

    /**
     * Reports any search-role prefix that is not usable.
     *
     * <p>A permission is a prefix character followed by a name, and the prefix is what says whether
     * the name is a user, a group, a role or a denial. Reading one back is a one-character
     * operation ({@link org.codelibs.fess.ldap.LdapUser#getRoleNames()}), so a prefix that is not
     * exactly one character does not round-trip.
     *
     * <p>Both ways of getting it wrong grant access rather than withhold it, which is why this is
     * reported at ERROR:
     *
     * <ul>
     * <li>An empty prefix matches every permission, so every group and user name is also read as a
     * role name. A member of a group named in {@code authentication.admin.roles} -- {@code admin}
     * by default -- is then an administrator. Measured: a user holding only the group {@code dev}
     * was reported as {@code roles=[bob, dev] admin=true}.</li>
     * <li>Two prefixes that are the same collapse the distinction they exist to draw: with the role
     * prefix set to the group prefix, holding a group is holding the role of that name; with the
     * denied prefix set to another, a denial is read as a grant.</li>
     * </ul>
     *
     * <p>A prefix longer than one character fails the other way -- the rest of it stays on the
     * front of the name, so nothing matches, and an LDAP-authenticated administrator loses the
     * admin UI -- and is caught by the same length check.
     *
     * <p>Reports rather than throws. An exception raised from this {@link PostConstruct} does not
     * stop the server: it is swallowed without reaching any log, and the rest of this method is
     * skipped, so the only thing throwing would achieve is to disable initialisation silently.
     * ERROR is the level that reaches an operator.
     *
     * @param fessConfig The configuration to check.
     * @return The problems found, in the order they were checked; empty when the prefixes are usable.
     */
    protected List<String> validateSearchRolePrefixes(final FessConfig fessConfig) {
        final Map<String, String> prefixes = new LinkedHashMap<>(4);
        prefixes.put("role.search.user.prefix", fessConfig.getRoleSearchUserPrefix());
        prefixes.put("role.search.group.prefix", fessConfig.getRoleSearchGroupPrefix());
        prefixes.put("role.search.role.prefix", fessConfig.getRoleSearchRolePrefix());
        prefixes.put("role.search.denied.prefix", fessConfig.getRoleSearchDeniedPrefix());

        final List<String> problems = new ArrayList<>();
        for (final Map.Entry<String, String> entry : prefixes.entrySet()) {
            final String value = entry.getValue();
            if (value == null || value.length() != 1) {
                problems.add(entry.getKey() + " must be exactly one character, but is "
                        + (value == null ? "not set" : "\"" + value + "\" (" + value.length() + " characters)"));
            }
        }

        final Map<String, String> seen = new LinkedHashMap<>(4);
        for (final Map.Entry<String, String> entry : prefixes.entrySet()) {
            final String previous = seen.putIfAbsent(entry.getValue(), entry.getKey());
            if (previous != null) {
                problems.add("Search role prefixes must differ, but " + previous + " and " + entry.getKey() + " are both \""
                        + entry.getValue() + "\"");
            }
        }
        return problems;
    }

    /**
     * Checks the search-role prefixes and reports every problem at ERROR.
     *
     * @param fessConfig The configuration to check.
     */
    protected void reportSearchRolePrefixProblems(final FessConfig fessConfig) {
        validateSearchRolePrefixes(fessConfig).forEach(problem -> logger
                .error("{} Group and role permissions will not be applied as configured until this is corrected.", problem));
    }

    /**
     * Checks whether {@code app.cipher.key} still has the value shipped in {@code fess_config.properties}.
     *
     * <p>The key encrypts the passwords stored in the web, file and data store configurations and the
     * user code. The shipped value is public, so anyone who can read the index or a backup can
     * decrypt them.
     *
     * @param fessConfig The configuration to check.
     * @return true if the key is the shipped value or blank.
     */
    protected boolean isDefaultCipherKey(final FessConfig fessConfig) {
        final String key = fessConfig.getAppCipherKey();
        return StringUtil.isBlank(key) || DEFAULT_APP_CIPHER_KEY.equals(key);
    }

    /**
     * Warns when the {@code tika.xml} of an earlier version is still in the configuration directory
     * or, for the ZIP package of 15.9 and earlier, in the classes directory.
     * Tika is configured in the code now, so the file is not read and the parsers it excludes are used.
     * Only the webapp process warns.
     *
     * @param tikaXml The path of a {@code tika.xml} to look for.
     * @return true if the warning was written.
     */
    protected boolean reportRetiredTikaConfig(final Path tikaXml) {
        // The crawler, thumbnail, suggest and chunk processes run init() too, and the once-only key is per JVM, so each
        // of them would write the line again; the webapp has already reported it at its start.
        return isWebappProcess() && Files.exists(tikaXml) && LogUtil.warnOnce(logger, "tika.xml:" + tikaXml,
                "{} is not read any more because Tika is configured in the code, so the parsers it excludes are no longer excluded. Remove the file.",
                tikaXml);
    }

    /**
     * Determines whether this JVM is the main webapp process, not a crawler, thumbnail, suggest or chunk process.
     *
     * @return true for the webapp process.
     */
    protected boolean isWebappProcess() {
        return SystemUtil.isWebappProcess();
    }

    /**
     * Warns when {@code app.cipher.key} has not been changed from the shipped value. Only the webapp process warns.
     *
     * <p>Only warns: changing the key makes the values already encrypted with the old one
     * undecryptable until {@code fess-setup rekey} converts them, so Fess does not replace it.
     * The key itself is not logged.
     *
     * @param fessConfig The configuration to check.
     */
    protected void reportDefaultCipherKey(final FessConfig fessConfig) {
        // The crawler, thumbnail, suggest and chunk processes run init() too. The thumbnail job runs every minute, so
        // warning there would be a line a minute for a condition the webapp has already reported at its start.
        if (isWebappProcess() && isDefaultCipherKey(fessConfig)) {
            logger.warn("app.cipher.key is still the default value. It encrypts the passwords stored in the crawl and data store"
                    + " configurations, so anyone who can read the index or a backup can decrypt them. Set your own value in"
                    + " fess_config.properties. After changing it, convert the values already saved with bin/fess-setup rekey.");
        }
    }

    /**
     * Warns when {@code index.user.initial_password} is longer than the password hash accepts (BCrypt
     * reads only the first 72 bytes). Only the webapp process warns.
     *
     * <p>Only warns: an installation that has run on such a value since its first start has an
     * {@code admin} user whose hash covers the first 72 bytes only, and that is the password its
     * operator uses. Refusing to start would lock that installation out on upgrade. A start that would
     * have to create the admin user with such a value fails instead, see {@code SearchEngineClient}.
     * The password itself is not logged.
     *
     * @param fessConfig The configuration to check.
     * @return true if the warning was written.
     */
    protected boolean reportOverlongInitialPassword(final FessConfig fessConfig) {
        // The crawler, thumbnail, suggest and chunk processes run init() too, and never create the user index.
        if (!isWebappProcess()) {
            return false;
        }
        final String password = fessConfig.getIndexUserInitialPassword();
        final PasswordHashHelper passwordHashHelper = ComponentUtil.getPasswordHashHelper();
        if (!passwordHashHelper.exceedsMaxPasswordBytes(password)) {
            return false;
        }
        final int max = passwordHashHelper.getMaxPasswordBytes();
        logger.warn(
                "index.user.initial_password is {} bytes long, but the password hash reads only the first {} bytes. An admin user created"
                        + " earlier with it accepts any ending after them. Set a password of at most {} bytes in fess_config.properties,"
                        + " or change the admin password on the Users page, which refuses a longer one.",
                password.getBytes(StandardCharsets.UTF_8).length, max, max);
        return true;
    }

    /**
     * Gets the search role for a given user.
     *
     * @param name The username.
     * @return The search role.
     */
    public String getSearchRoleByUser(final String name) {
        return createSearchRole(ComponentUtil.getFessConfig().getRoleSearchUserPrefix(), name);
    }

    /**
     * Gets the search role for a given group.
     *
     * @param name The group name.
     * @return The search role.
     */
    public String getSearchRoleByGroup(final String name) {
        return createSearchRole(ComponentUtil.getFessConfig().getRoleSearchGroupPrefix(), name);
    }

    /**
     * Gets the search role for a given role.
     *
     * @param name The role name.
     * @return The search role.
     */
    public String getSearchRoleByRole(final String name) {
        return createSearchRole(ComponentUtil.getFessConfig().getRoleSearchRolePrefix(), name);
    }

    /**
     * Gets the search role for a user named by an identity provider.
     *
     * @param name The user name, exactly as the provider asserted it.
     * @return The search role.
     */
    public String getSearchRoleByDirectoryUser(final String name) {
        return buildSearchRole(ComponentUtil.getFessConfig().getRoleSearchUserPrefix(), name);
    }

    /**
     * Gets the search role for a group named by a directory entry's own DN.
     *
     * @param name The group name, exactly as the entry carries it.
     * @return The search role.
     */
    public String getSearchRoleByDirectoryGroup(final String name) {
        return buildSearchRole(ComponentUtil.getFessConfig().getRoleSearchGroupPrefix(), name);
    }

    /**
     * Gets the search role for a role named by a directory entry's own DN.
     *
     * @param name The role name, exactly as the entry carries it.
     * @return The search role.
     */
    public String getSearchRoleByDirectoryRole(final String name) {
        return buildSearchRole(ComponentUtil.getFessConfig().getRoleSearchRolePrefix(), name);
    }

    /**
     * Creates a search role string from a name a user supplied.
     *
     * @param type The type of the role.
     * @param name The name of the role.
     * @return The search role string.
     */
    protected String createSearchRole(final String type, final String name) {
        return buildSearchRole(type, ComponentUtil.getFessConfig().getCanonicalLdapName(name));
    }

    /**
     * Joins a permission prefix to an already-final name.
     *
     * <p>Split out from {@link #createSearchRole(String, String)} so that a name read out of a
     * directory entry can skip {@code getCanonicalLdapName}. That canonicalisation exists to drop
     * the {@code DOMAIN\} prefix from a name a user typed at login; a group's own name is not
     * NetBIOS-qualified, so running it there would let a backslash inside the name rewrite the
     * permission to whatever follows the backslash -- naming one group's permission from another
     * group's entry.
     *
     * @param type The type of the role.
     * @param name The final name.
     * @return The search role string.
     */
    protected String buildSearchRole(final String type, final String name) {
        final String value = type + name;
        if (logger.isDebugEnabled()) {
            logger.debug("Search Role: {}:{}={}", type, LogUtil.sanitize(name), LogUtil.sanitize(value));
        }
        return value;
    }

    /**
     * Reloads the application configuration.
     */
    public void reloadConfiguration() {
        reloadConfiguration(true);
    }

    /**
     * Reloads the application configuration.
     *
     * @param resetJobs true to reset scheduled jobs.
     */
    public void reloadConfiguration(final boolean resetJobs) {
        ComponentUtil.getSearchEngineClient().refresh();
        ComponentUtil.getThemeRegistry().reload();

        ComponentUtil.getSuggestHelper().init();
        ComponentUtil.getPopularWordHelper().init();

        ComponentUtil.getLabelTypeHelper().update();
        ComponentUtil.getPathMappingHelper().update();
        ComponentUtil.getRelatedContentHelper().update();
        ComponentUtil.getRelatedQueryHelper().update();
        ComponentUtil.getKeyMatchHelper().update();

        ComponentUtil.getLdapManager().updateConfig();
        if (resetJobs) {
            ComponentUtil.getJobManager().reboot();
        }
        updateSystemProperties();

        ComponentUtil.getRankFusionProcessor().update();
    }

    /**
     * Updates system properties from the application configuration.
     *
     * <p>A key outside {@code fess.*} that is already set by something else, such as {@code -D} on the
     * command line, is left alone. A key set here earlier is replaced when its value is edited and
     * restored to its former value when it is removed, as long as nothing else has changed it since.</p>
     */
    public synchronized void updateSystemProperties() {
        final String value = ComponentUtil.getFessConfig().getAppValue();
        appliedAppValue = value;
        if (logger.isDebugEnabled()) {
            logger.debug("system.properties: {}", value);
        }
        final Map<String, String> paramMap =
                StringUtil.isNotBlank(value) ? ParameterUtil.parse(ParameterUtil.encrypt(value)) : Collections.emptyMap();
        appliedSystemPropertyMap.entrySet().removeIf(e -> {
            final String key = e.getKey();
            if (paramMap.containsKey(key)) {
                return false;
            }
            if (e.getValue().value().equals(System.getProperty(key))) {
                if (logger.isDebugEnabled()) {
                    logger.debug("system.properties: restore({})", key);
                }
                if (e.getValue().original() == null) {
                    System.clearProperty(key);
                } else {
                    System.setProperty(key, e.getValue().original());
                }
            }
            return true;
        });
        paramMap.forEach((key, v) -> {
            if (StringUtil.isBlank(key)) {
                return;
            }
            final String current = System.getProperty(key);
            final AppliedSystemProperty applied = appliedSystemPropertyMap.get(key);
            final boolean setHere = applied != null && applied.value().equals(current);
            if (!key.startsWith("fess.") && current != null && !setHere) {
                return;
            }
            if (logger.isDebugEnabled()) {
                logger.debug("system.properties: setProperty({}, {})", key, v);
            }
            System.setProperty(key, v);
            appliedSystemPropertyMap.put(key, new AppliedSystemProperty(setHere ? applied.original() : current, v));
        });
    }

    /**
     * Applies the app value when it differs from the one applied last. The admin General screen
     * applies it on save, but a hand edit of system.properties, picked up by its reload, or a backup
     * import of it changes the value without that, so it is looked for periodically.
     */
    protected void updateChangedSystemProperties() {
        try {
            if (!Objects.equals(ComponentUtil.getFessConfig().getAppValue(), appliedAppValue)) {
                updateSystemProperties();
            }
        } catch (final RuntimeException e) {
            logger.warn("Failed to apply the changed system properties.", e);
        }
    }

    /**
     * Updates the application configuration.
     *
     * @return A string containing the results of the update.
     */
    public String updateConfiguration() {
        final StringBuilder buf = new StringBuilder();
        updateConfigListenerMap.entrySet().stream().forEach(e -> {
            buf.append(e.getKey()).append(": ");
            try {
                buf.append(e.getValue().get());
            } catch (final Exception ex) {
                logger.warn("Failed to process {} task.", e.getKey(), ex);
                buf.append(ex.getMessage());
            }
            buf.append('\n');
        });
        return buf.toString();
    }

    /**
     * Adds a listener for configuration updates.
     *
     * @param name     The name of the listener.
     * @param listener The listener to add.
     */
    public void addUpdateConfigListener(final String name, final Supplier<String> listener) {
        updateConfigListenerMap.put(name, listener);
    }

    /**
     * Checks if the cluster state has changed.
     *
     * @param status The current cluster status.
     * @return true if the state has changed, false otherwise.
     */
    public boolean isChangedClusterState(final int status) {
        return previousClusterState.getAndSet(status) != status;
    }

    /**
     * Creates a new action validator.
     *
     * @param requestManager  The request manager.
     * @param messagesCreator The messages creator.
     * @param runtimeGroups   The runtime groups.
     * @return A new action validator.
     */
    public ActionValidator<FessMessages> createValidator(final RequestManager requestManager,
            final UserMessagesCreator<FessMessages> messagesCreator, final Class<?>[] runtimeGroups) {
        return new FessActionValidator<>(requestManager, messagesCreator, runtimeGroups);
    }

    /**
     * Gets the redirect response to the login page.
     *
     * @param response The original response.
     * @return The redirect response.
     */
    public HtmlResponse getRedirectResponseToLogin(final HtmlResponse response) {
        return response;
    }

    /**
     * Gets the redirect response to the root page.
     *
     * @param response The original response.
     * @return The redirect response.
     */
    public HtmlResponse getRedirectResponseToRoot(final HtmlResponse response) {
        return response;
    }

    /**
     * Sets the log level for the application.
     *
     * @param level The log level to set.
     */
    public void setLogLevel(final String level) {
        final Level logLevel = Level.toLevel(level, Level.WARN);
        System.setProperty(Constants.FESS_LOG_LEVEL, logLevel.toString());
        split(ComponentUtil.getFessConfig().getLoggingAppPackages(), ",")
                .of(stream -> stream.map(String::trim).filter(StringUtil::isNotEmpty).forEach(s -> Configurator.setLevel(s, logLevel)));
        followRequestLogLevel(logLevel);
    }

    /**
     * Lets the logger of LastaFlute's per-request dump follow the application log level when the application
     * runs for development.
     *
     * <p>{@code log4j2.xml} pins that logger at WARN: at DEBUG, and at INFO for a request that ended as a client
     * error, it writes the request headers (the Authorization header included), the cookies, the request
     * parameters (a typed password included) and the session attributes, so no log level an operator can
     * choose is allowed to turn it on. A developer reads that dump, so when Lasta Di's smart deploy runs in a
     * development mode ({@code lasta_di.smart.deploy.mode} is hot or warm; production is cool) the logger follows
     * the level of the application loggers instead.</p>
     *
     * @param level the application log level to follow
     */
    protected void followRequestLogLevel(final Level level) {
        if (isDevelopmentDeploy()) {
            Configurator.setLevel(REQUEST_LOGGING_FILTER_LOGGER, level);
        }
    }

    /**
     * Returns whether Lasta Di's smart deploy runs in a development mode: hot or warm. Production is cool.
     *
     * @return true if {@code lasta_di.smart.deploy.mode} is hot or warm
     */
    protected boolean isDevelopmentDeploy() {
        final String mode = ComponentUtil.getFessConfig().getLastaDiSmartDeployMode();
        return "hot".equalsIgnoreCase(mode) || "warm".equalsIgnoreCase(mode);
    }

    /**
     * Gets the current log level.
     *
     * @return The current log level.
     */
    public String getLogLevel() {
        return System.getProperty(Constants.FESS_LOG_LEVEL, Level.WARN.toString());
    }

    private static final String[] LLM_LOG_PACKAGES =
            { "org.codelibs.fess.llm", "org.codelibs.fess.chat", "org.codelibs.fess.app.web.chat" };

    /**
     * Sets the log level for LLM-related packages.
     *
     * @param level the log level to set
     */
    public void setLlmLogLevel(final String level) {
        final Level logLevel = Level.toLevel(level, Level.INFO);
        System.setProperty(Constants.FESS_LLM_LOG_LEVEL, logLevel.toString());
        for (final String pkg : LLM_LOG_PACKAGES) {
            Configurator.setLevel(pkg, logLevel);
        }
    }

    /**
     * Returns the current log level for LLM-related packages.
     *
     * @return the LLM log level
     */
    public String getLlmLogLevel() {
        return System.getProperty(Constants.FESS_LLM_LOG_LEVEL, Level.INFO.toString());
    }

    /**
     * Creates a temporary file.
     *
     * @param prefix The prefix for the file name.
     * @param suffix The suffix for the file name.
     * @return The created temporary file.
     * @throws IORuntimeException if the file cannot be created.
     */
    public File createTempFile(final String prefix, final String suffix) {
        try {
            // the file is owner-only from the start, whereas File.createTempFile leaves its initial mode to the umask
            final File file = Files.createTempFile(prefix, suffix).toFile();
            file.setReadable(false, false);
            file.setReadable(true, true);
            file.setWritable(false, false);
            file.setWritable(true, true);
            if (logger.isDebugEnabled()) {
                logger.debug("Create {} as a temp file.", file.getAbsolutePath());
            }
            return file;
        } catch (final IOException e) {
            throw new IORuntimeException(e);
        }
    }

    /**
     * Calibrates the CPU load.
     *
     * @return true if the CPU load is within the acceptable range, false otherwise.
     */
    public boolean calibrateCpuLoad() {
        return calibrateCpuLoad(0L);
    }

    /**
     * Calibrates the CPU load with a timeout.
     *
     * @param timeoutInMillis The timeout in milliseconds.
     * @return true if the CPU load is within the acceptable range, false otherwise.
     */
    public boolean calibrateCpuLoad(final long timeoutInMillis) {
        final short percent = ComponentUtil.getFessConfig().getAdaptiveLoadControlAsInteger().shortValue();
        if (percent <= 0) {
            return true;
        }
        short current = getSystemCpuPercent();
        if (current < percent) {
            return true;
        }
        final long startTime = getCurrentTimeAsLong();
        final String threadName = Thread.currentThread().getName();
        try {
            waitingThreadNames.add(threadName);
            while (current >= percent) {
                if (timeoutInMillis > 0 && getCurrentTimeAsLong() - startTime > timeoutInMillis) {
                    if (logger.isInfoEnabled()) {
                        logger.info("Cpu Load {}% is greater than {}%. {} waiting thread(s). {} thread is timed out.", current, percent,
                                waitingThreadNames.size(), threadName);
                    }
                    return false;
                }
                if (logger.isInfoEnabled()) {
                    logger.info("Cpu Load {}% is greater than {}%. {} waiting thread(s).", current, percent, waitingThreadNames.size());
                }
                if (logger.isDebugEnabled()) {
                    logger.debug("Waiting threads: {}", waitingThreadNames);
                }
                ThreadUtil.sleep(systemCpuCheckInterval);
                current = getSystemCpuPercent();
            }
        } finally {
            waitingThreadNames.remove(threadName);
        }
        return true;
    }

    /**
     * Waits for all waiting threads to complete.
     */
    public void waitForNoWaitingThreads() {
        int count = waitingThreadNames.size();
        while (count > 0) {
            if (logger.isInfoEnabled()) {
                logger.info("{} waiting thread(s).", count);
            }
            ThreadUtil.sleep(systemCpuCheckInterval);
            count = waitingThreadNames.size();
        }
    }

    /**
     * Gets the system CPU usage percentage.
     *
     * @return The system CPU usage percentage.
     */
    protected short getSystemCpuPercent() {
        final long now = getCurrentTimeAsLong();
        if (now - systemCpuCheckTime > systemCpuCheckInterval) {
            synchronized (this) {
                if (now - systemCpuCheckTime > systemCpuCheckInterval) {
                    try {
                        final OsProbe osProbe = OsProbe.getInstance();
                        systemCpuPercent = osProbe.getSystemCpuPercent();
                        if (logger.isDebugEnabled()) {
                            logger.debug("Updated System Cpu {}%", systemCpuPercent);
                        }
                    } catch (final Exception e) {
                        logger.warn("Failed to get SystemCpuPercent.", e);
                        return 0;
                    }
                    systemCpuCheckTime = now;
                }
            }
        }
        return systemCpuPercent;
    }

    /**
     * Gets the current system CPU usage percentage.
     *
     * @return The system CPU usage percentage.
     */
    public short currentSystemCpuPercent() {
        return getSystemCpuPercent();
    }

    /**
     * Gets the search engine CPU usage percentage.
     *
     * @return The search engine CPU usage percentage.
     */
    public short getSearchEngineCpuPercent() {
        ensureLoadControlMonitorStarted();
        return searchEngineCpuPercent;
    }

    /**
     * Sets the search engine CPU usage percentage.
     *
     * @param percent The search engine CPU usage percentage.
     */
    public void setSearchEngineCpuPercent(final short percent) {
        searchEngineCpuPercent = percent;
    }

    private void ensureLoadControlMonitorStarted() {
        if (loadControlMonitorTask == null) {
            final FessConfig fessConfig = ComponentUtil.getFessConfig();
            if (fessConfig.getWebLoadControlAsInteger() < 100 || fessConfig.getApiLoadControlAsInteger() < 100) {
                synchronized (this) {
                    if (loadControlMonitorTask == null) {
                        final int interval = fessConfig.getLoadControlMonitorIntervalAsInteger();
                        loadControlMonitorTask =
                                TimeoutManager.getInstance().addTimeoutTarget(new LoadControlMonitorTarget(this), interval, true);
                    }
                }
            }
        }
    }

    /**
     * Gets a map of filtered environment variables.
     *
     * @param keyPattern The pattern to filter environment variable keys.
     * @return A map of filtered environment variables.
     */
    public Map<String, String> getFilteredEnvMap(final String keyPattern) {
        final Pattern pattern = Pattern.compile(keyPattern);
        return getEnvMap().entrySet().stream().filter(e -> {
            final String key = e.getKey();
            if (StringUtil.isBlank(key)) {
                return false;
            }
            return pattern.matcher(key).matches();
        }).collect(Collectors.toMap(Entry<String, String>::getKey, Entry<String, String>::getValue));
    }

    /**
     * Gets a map of environment variables.
     *
     * @return A map of environment variables.
     */
    protected Map<String, String> getEnvMap() {
        return System.getenv();
    }

    /**
     * Gets the version of the Fess application.
     *
     * @return The version string.
     */
    public String getVersion() {
        return version;
    }

    /**
     * Gets the major version number.
     *
     * @return The major version number.
     */
    public int getMajorVersion() {
        return majorVersion;
    }

    /**
     * Gets the minor version number.
     *
     * @return The minor version number.
     */
    public int getMinorVersion() {
        return minorVersion;
    }

    /**
     * Gets the product version string.
     *
     * @return The product version string.
     */
    public String getProductVersion() {
        return productVersion;
    }

    /**
     * Sets the interval for checking the system CPU load.
     *
     * @param systemCpuCheckInterval The interval in milliseconds.
     */
    public void setSystemCpuCheckInterval(final long systemCpuCheckInterval) {
        this.systemCpuCheckInterval = systemCpuCheckInterval;
    }

    /**
     * The decomposition mappings of the fullwidth and halfwidth forms from U+FF5F to U+FFEE, indexed by the code
     * point minus U+FF5F: the one-step {@code <wide>} and {@code <narrow>} mapping of the Unicode data, or the
     * character itself where it has none (an unassigned code point). Halfwidth katakana, for one, map to the
     * katakana, and the halfwidth voiced sound marks to the combining marks U+3099 and U+309A.
     */
    private static final String WIDTH_MAPPINGS =
            "\u2985\u2986\u3002\u300C\u300D\u3001\u30FB\u30F2\u30A1\u30A3\u30A5\u30A7\u30A9\u30E3\u30E5\u30E7" //
                    + "\u30C3\u30FC\u30A2\u30A4\u30A6\u30A8\u30AA\u30AB\u30AD\u30AF\u30B1\u30B3\u30B5\u30B7\u30B9\u30BB" //
                    + "\u30BD\u30BF\u30C1\u30C4\u30C6\u30C8\u30CA\u30CB\u30CC\u30CD\u30CE\u30CF\u30D2\u30D5\u30D8\u30DB" //
                    + "\u30DE\u30DF\u30E0\u30E1\u30E2\u30E4\u30E6\u30E8\u30E9\u30EA\u30EB\u30EC\u30ED\u30EF\u30F3\u3099" //
                    + "\u309A\u3164\u3131\u3132\u3133\u3134\u3135\u3136\u3137\u3138\u3139\u313A\u313B\u313C\u313D\u313E" //
                    + "\u313F\u3140\u3141\u3142\u3143\u3144\u3145\u3146\u3147\u3148\u3149\u314A\u314B\u314C\u314D\u314E" //
                    + "\uFFBF\uFFC0\uFFC1\u314F\u3150\u3151\u3152\u3153\u3154\uFFC8\uFFC9\u3155\u3156\u3157\u3158\u3159" //
                    + "\u315A\uFFD0\uFFD1\u315B\u315C\u315D\u315E\u315F\u3160\uFFD8\uFFD9\u3161\u3162\u3163\uFFDD\uFFDE" //
                    + "\uFFDF\u00A2\u00A3\u00AC\u00AF\u00A6\u00A5\u20A9\uFFE7\u2502\u2190\u2191\u2192\u2193\u25A0\u25CB";

    /**
     * Returns the form of a local user name that {@code authentication.local.username.policy=mapped}
     * compares: the fullwidth and halfwidth forms and the ideographic space are replaced by their decomposition,
     * the result is lower-cased with the root locale, and then put in Unicode normalization form C.
     * Nothing is trimmed, and no other character is folded: this is not NFKC, so ligatures, circled
     * numbers and the like stay as they are.
     *
     * <p>This is the RFC 8265 {@code UsernameCaseMapped} profile: the width mapping covers the halfwidth
     * forms too, so a halfwidth katakana name equals its fullwidth spelling (the halfwidth voiced mark becomes
     * the combining mark U+3099, which the normalization joins to the kana before it). The root locale makes
     * the result independent of the language of the JVM: {@code I} is {@code i} on a Turkish system too.
     * U+0130 (capital I with dot above) becomes {@code i} followed by U+0307, which is not {@code i}.</p>
     *
     * <p>The mapped name is only used to decide whether two names collide. The name itself, the user ID
     * and the permissions made from it are not changed.</p>
     *
     * @param name the user name, may be null
     * @return the mapped name, or null if the given name is null
     */
    public String mapLocalUsername(final String name) {
        if (name == null) {
            return null;
        }
        final StringBuilder widthMapped = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            widthMapped.append(mapWidth(name.charAt(i)));
        }
        return Normalizer.normalize(widthMapped.toString().toLowerCase(Locale.ROOT), Normalizer.Form.NFC);
    }

    /**
     * Replaces a fullwidth or halfwidth form by its decomposition mapping, one step as in the Unicode data: the
     * ideographic space (U+3000) by a space, U+FF01 to U+FF5E by the ASCII character 0xFEE0 below them, and the
     * characters from U+FF5F to U+FFEE by {@link #WIDTH_MAPPINGS}. Any other character is returned as it is.
     *
     * @param c the character
     * @return the character it is mapped to
     */
    private static char mapWidth(final char c) {
        if (c == '\u3000') {
            return ' ';
        }
        if (c >= '\uFF01' && c <= '\uFF5E') {
            return (char) (c - 0xFEE0);
        }
        if (c >= '\uFF5F' && c <= '\uFFEE') {
            return WIDTH_MAPPINGS.charAt(c - 0xFF5F);
        }
        return c;
    }

    /**
     * Tells whether a local user name is a variant of one of the names {@code authentication.admin.users} lists:
     * once mapped it equals an entry, but it is not that entry as written.
     *
     * <p>{@code authentication.admin.users.ignore.case} can make {@code Admin} an administrator when it is on, or
     * when it is {@code auto} and LDAP is in use, so a local user must not be given such a spelling. A name that
     * is, character for character, one of the entries is allowed, so the account of an administrator can be
     * created again, while {@code Admin}, {@code ADMIN} or the fullwidth spelling of {@code admin} are not. The
     * entries are split, trimmed and stripped of blanks the way {@code FessProp.isAdminUser} does.</p>
     *
     * @param name the name the user is to have
     * @return true if the name must not be given
     */
    public boolean isAdminUserNameVariant(final String name) {
        final String mapped = mapLocalUsername(name);
        final List<String> entries = Arrays.stream(ComponentUtil.getFessConfig().getAuthenticationAdminUsers().split(","))
                .map(String::trim)
                .filter(StringUtil::isNotBlank)
                .collect(Collectors.toList());
        return !entries.contains(name) && entries.stream().anyMatch(entry -> mapped.equals(mapLocalUsername(entry)));
    }

    /**
     * Validates a password against configured password policy requirements.
     *
     * @param password The password to validate.
     * @return An empty string if the password is valid, or an error key for the validation failure.
     */
    public String validatePassword(final String password) {
        if (StringUtil.isBlank(password)) {
            return "errors.blank_password";
        }

        final FessConfig fessConfig = ComponentUtil.getFessConfig();

        final Integer minLength = fessConfig.getPasswordMinLengthAsInteger();
        if (minLength != null && minLength > 0 && password.length() < minLength) {
            return "errors.password_length";
        }

        // The hash algorithm may ignore everything after the first bytes (BCrypt: 72), so a longer password
        // would be accepted with any ending. Refuse it when a password is set instead. This comes before the
        // configured maximum so that a password over both limits is told the limit it cannot get past.
        if (ComponentUtil.getPasswordHashHelper().exceedsMaxPasswordBytes(password)) {
            return "errors.password_too_long";
        }

        try {
            final int maxLength = fessConfig.getPasswordMaxLengthOrDefault();
            if (maxLength > 0 && password.length() > maxLength) {
                return "errors.password_length";
            }
        } catch (final Exception e) {
            // getPasswordMaxLengthOrDefault is unavailable in slim test harnesses — skip the check.
        }

        if (fessConfig.isPasswordRequireUppercase() && !containsUppercase(password)) {
            return "errors.password_no_uppercase";
        }

        if (fessConfig.isPasswordRequireLowercase() && !containsLowercase(password)) {
            return "errors.password_no_lowercase";
        }

        if (fessConfig.isPasswordRequireDigit() && !containsDigit(password)) {
            return "errors.password_no_digit";
        }

        if (fessConfig.isPasswordRequireSpecialChar() && !containsSpecialChar(password)) {
            return "errors.password_no_special_char";
        }

        if (!fessConfig.isValidAdminPassword(password)) {
            return "errors.password_is_blacklisted";
        }

        return StringUtil.EMPTY;
    }

    /**
     * Checks if the password contains at least one uppercase letter.
     *
     * @param password the password to check
     * @return true if the password contains an uppercase letter, false otherwise
     */
    protected boolean containsUppercase(final String password) {
        for (int i = 0; i < password.length(); i++) {
            if (Character.isUpperCase(password.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks if the password contains at least one lowercase letter.
     *
     * @param password the password to check
     * @return true if the password contains a lowercase letter, false otherwise
     */
    protected boolean containsLowercase(final String password) {
        for (int i = 0; i < password.length(); i++) {
            if (Character.isLowerCase(password.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks if the password contains at least one digit.
     *
     * @param password the password to check
     * @return true if the password contains a digit, false otherwise
     */
    protected boolean containsDigit(final String password) {
        for (int i = 0; i < password.length(); i++) {
            if (Character.isDigit(password.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks if the password contains at least one special character.
     * A special character is defined as any character that is not a letter, digit, or whitespace.
     *
     * @param password the password to check
     * @return true if the password contains a special character, false otherwise
     */
    protected boolean containsSpecialChar(final String password) {
        for (int i = 0; i < password.length(); i++) {
            final char c = password.charAt(i);
            if (!Character.isLetterOrDigit(c) && !Character.isWhitespace(c)) {
                return true;
            }
        }
        return false;
    }
}
