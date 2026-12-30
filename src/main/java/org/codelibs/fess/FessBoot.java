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
package org.codelibs.fess;

// DO NOT DEPEND OTHER JARs

import java.io.File;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.function.Supplier;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import jakarta.servlet.SessionTrackingMode;

import org.apache.catalina.Container;
import org.apache.catalina.Context;
import org.apache.catalina.Lifecycle;
import org.apache.catalina.Service;
import org.apache.catalina.Host;
import org.apache.catalina.connector.Connector;
import org.apache.tomcat.util.descriptor.web.FilterDef;
import org.apache.tomcat.util.descriptor.web.FilterMap;
import org.apache.catalina.core.StandardHost;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.http.CookieProcessorBase;
import org.apache.tomcat.util.net.SSLHostConfig;
import org.apache.tomcat.util.net.SSLHostConfigCertificate;
import org.codelibs.fess.tomcat.TomcatConfigProperties;
import org.codelibs.fess.tomcat.session.FessSessionFilter;
import org.codelibs.fess.tomcat.session.FessSessionManager;
import org.codelibs.fess.tomcat.session.FessSessionValve;
import org.codelibs.fess.tomcat.session.SessionCookieProcessor;
import org.codelibs.fess.tomcat.valve.SuppressErrorReportValve;
import org.codelibs.fess.tomcat.webresources.FessWebResourceRoot;
import org.dbflute.tomcat.TomcatBoot;
import org.dbflute.tomcat.logging.BootLogger;
import org.dbflute.tomcat.logging.TomcatLoggingOption;
import org.dbflute.tomcat.props.BootPropsTranslator;

/**
 * Main boot class for the Fess search engine application.
 * This class extends TomcatBoot to provide Fess-specific Tomcat server configuration
 * and initialization, including SSL setup, context path handling, and resource management.
 *
 * <p>The class handles system property configuration for paths, ports, and other
 * Fess-specific settings during application startup.</p>
 *
 * @since 1.0
 */
public class FessBoot extends TomcatBoot {

    /** Configuration file name for logging properties */
    private static final String LOGGING_PROPERTIES = "logging.properties";

    /** System property key for Fess context path configuration */
    private static final String FESS_CONTEXT_PATH = "fess.context.path";

    /** System property key for Fess port configuration */
    private static final String FESS_PORT = "fess.port";

    /** System property key for Fess temporary directory path */
    private static final String FESS_TEMP_PATH = "fess.temp.path";

    /** System property key for Fess variable directory path */
    private static final String FESS_VAR_PATH = "fess.var.path";

    /** System property key for Fess web application path */
    private static final String FESS_WEBAPP_PATH = "fess.webapp.path";

    /** System property key for Java temporary directory */
    private static final String JAVA_IO_TMPDIR = "java.io.tmpdir";

    /** System property key for Tomcat configuration path */
    private static final String TOMCAT_CONFIG_PATH = "tomcat.config.path";

    /** Environment variable that selects the HTTP session store ({@code opensearch}); unset keeps Tomcat's in-memory sessions */
    protected static final String FESS_SESSION_STORE = "FESS_SESSION_STORE";

    /** Key of the tomcat configuration file that sets the compression of the responses ({@code on} or {@code off}) */
    protected static final String COMPRESSION_KEY = "tomcat.compression";

    /** Key of the tomcat configuration file that sets how many entries of an Accept-Language list Tomcat reads */
    protected static final String MAX_LOCALE_COUNT_KEY = "tomcat.maxLocaleCount";

    /**
     * Entries of an Accept-Language list that Tomcat reads. Tomcat limits it to 10 by default, and a browser with six languages sends 12
     * entries: 11.0.27 threw for such a request, so every page that reads the locale answered 500 (the login, the admin console), and
     * 11.0.29 drops the entries over the limit.
     */
    protected static final String DEFAULT_MAX_LOCALE_COUNT = "100";

    /** System property of Tomcat that selects the Accept-Language parser that builds the locales with {@code Locale.forLanguageTag} */
    protected static final String STANDARD_ACCEPT_LANGUAGE_PARSER = "org.apache.tomcat.util.http.parser.StandardAcceptLanguageParser";

    /** Key of the tomcat configuration file that adds types to the compressed responses (comma-separated) */
    protected static final String COMPRESSION_MIME_KEY = "tomcat.compression.mime";

    /**
     * The types of the responses that are compressed by default: the static files only. HTML and JSON are left out
     * because the admin screens put a session token in the page and reflect the request, so the size of a compressed
     * response can reveal the token; add them with {@code tomcat.compression.mime} when that does not matter.
     */
    protected static final String COMPRESSIBLE_MIME_TYPES = "text/css,text/javascript,application/javascript,image/svg+xml";

    /** Key of the tomcat configuration file that sets the minutes without a request after which an HTTP session expires */
    protected static final String SESSION_TIMEOUT_KEY = "tomcat.sessionTimeout";

    /** Key of the tomcat configuration file that sets the name of the session cookie */
    protected static final String SESSION_COOKIE_NAME_KEY = "tomcat.sessionCookieName";

    /** The key of the tomcat configuration that adds the {@code Secure} attribute to the session cookie. */
    protected static final String SESSION_COOKIE_SECURE_KEY = "tomcat.sessionCookieSecure";

    /** The key of the tomcat configuration for the session tracking modes. */
    protected static final String SESSION_TRACKING_MODES_KEY = "tomcat.sessionTrackingModes";

    /** The longest session timeout in minutes: Tomcat keeps it in seconds in an int, where a longer one overflows */
    protected static final int MAX_SESSION_TIMEOUT = Integer.MAX_VALUE / 60;

    /** The characters a cookie name can have (a token of RFC 6265) */
    private static final Pattern COOKIE_NAME_PATTERN = Pattern.compile("[!#$%&'*+\\-.^_`|~0-9A-Za-z]+");

    /** The name of the filter that saves the sessions before a response is committed */
    protected static final String SESSION_FILTER_NAME = "fessSessionFilter";

    /**
     * Constructs a new FessBoot instance with the specified port and context path.
     *
     * @param port the port number for the Tomcat server
     * @param contextPath the context path for the web application
     */
    public FessBoot(final int port, final String contextPath) {
        super(port, contextPath);
    }

    /**
     * Prepares and returns the web application path.
     * Checks for the fess.webapp.path system property first, then falls back to the parent implementation.
     *
     * @return the web application path
     */
    @Override
    protected String prepareWebappPath() {
        final String value = System.getProperty(FESS_WEBAPP_PATH);
        if (value != null) {
            return value;
        }
        return super.prepareWebappPath();
    }

    /**
     * Starts Tomcat and exits the process when the web application or a connector did not start.
     *
     * <p>Tomcat does not fail when a web application fails to initialize (for example, when
     * the search engine cannot be reached at startup): the context is left in the failed
     * state, the connector stays open and every request is answered with 404. Nor does it
     * fail when a connector cannot bind its port (for example, when another Fess already
     * uses it): the error is only logged and the process keeps running, with its scheduler
     * jobs, without serving anything. Nothing would ever start either again, so leave it to
     * the launcher (a service manager, a container restart policy or the operator) to notice
     * the failure and retry.</p>
     *
     * @return the URI Tomcat is serving
     */
    @Override
    protected URI startServer() {
        final URI uri = super.startServer();
        final List<Integer> failedPorts = findUnavailableConnectors(server.getService());
        if (!failedPorts.isEmpty()) {
            abortStartupOnPorts(failedPorts);
        }
        final List<String> failedContexts = findUnavailableContexts(server.getHost());
        if (!failedContexts.isEmpty()) {
            abortStartup(failedContexts);
        }
        return uri;
    }

    /**
     * Finds the web applications of a host that are not available after Tomcat has started.
     *
     * @param host the host that holds the web applications
     * @return the context paths of the web applications that are not available ("/" for the root context)
     */
    protected static List<String> findUnavailableContexts(final Container host) {
        final List<String> paths = new ArrayList<>();
        for (final Container child : host.findChildren()) {
            if (child instanceof final Context context && !context.getState().isAvailable()) {
                paths.add(context.getPath() == null || context.getPath().isEmpty() ? "/" : context.getPath());
            }
        }
        return paths;
    }

    /**
     * Finds the connectors of a service that are not available after Tomcat has started.
     *
     * @param service the service that holds the connectors
     * @return the ports of the connectors that are not available
     */
    protected static List<Integer> findUnavailableConnectors(final Service service) {
        final List<Integer> ports = new ArrayList<>();
        for (final Connector connector : service.findConnectors()) {
            if (!connector.getState().isAvailable()) {
                ports.add(connector.getPort());
            }
        }
        return ports;
    }

    /**
     * Reports that a connector did not start and terminates the JVM.
     *
     * @param ports the ports of the connectors that did not start
     */
    protected void abortStartupOnPorts(final List<Integer> ports) {
        reportAbort("Fess aborted the startup because the port " + ports
                + " could not be opened. Another process may already use it (see also the console output).");
        exit(1);
    }

    /**
     * Reports that the web application did not start and terminates the JVM.
     *
     * @param contextPaths the context paths of the web applications that did not start
     */
    protected void abortStartup(final List<String> contextPaths) {
        reportAbort("Fess aborted the startup because the web application " + contextPaths
                + " failed to initialize. The cause is in logs/fess.log (see also the console output).");
        exit(1);
    }

    /**
     * Reports why the startup is aborted on the standard error and in the server log.
     *
     * <p>The standard error is discarded when Fess is started as a service (an init script runs it in the
     * background with its output sent to /dev/null), so the reason is also logged at the highest level of the
     * logging that runs here: the java.util.logging configured by {@code logging.properties}, which writes
     * {@code server_*.log} in the log directory. Log4j is not used because it is not on this class path (the
     * web application has it); {@code fess.log} is written by the web application.</p>
     *
     * <p>The logger is looked up here, not kept in a static field: this class is loaded before
     * {@code main} points java.util.logging at {@code logging.properties}.</p>
     *
     * @param message the reason
     */
    protected void reportAbort(final String message) {
        System.err.println(message);
        Logger.getLogger(FessBoot.class.getName()).severe(message);
    }

    /**
     * Terminates the JVM.
     *
     * @param status the exit status
     */
    protected void exit(final int status) {
        System.exit(status);
    }

    /**
     * Returns the directory path for temporary mark files.
     *
     * @return the absolute path to the fessboot directory in the system temp directory
     */
    @Override
    protected String getMarkDir() {
        return new File(System.getProperty(JAVA_IO_TMPDIR), "fessboot").getAbsolutePath();
    }

    // ===================================================================================
    //                                                                        main
    //                                                                        ============

    /**
     * Selects Tomcat's standard Accept-Language parser, unless the system property is already set. The parser that Tomcat uses by default
     * discards the script of a language tag since 11.0.29: {@code zh-Hant} arrives as {@code zh} and {@code sr-Latn} as
     * {@code sr}, so a Traditional Chinese reader is answered in English or shown Simplified Chinese. It reads the property once, when its
     * request class is loaded.
     */
    protected static void setupAcceptLanguageParser() {
        if (System.getProperty(STANDARD_ACCEPT_LANGUAGE_PARSER) == null) {
            System.setProperty(STANDARD_ACCEPT_LANGUAGE_PARSER, Boolean.TRUE.toString());
        }
    }

    /**
     * Main method to start the Fess application.
     * Sets up system properties, configures Tomcat, and starts the server.
     *
     * @param args command line arguments (not used)
     */
    public static void main(final String[] args) {
        // before Tomcat loads its request class, which reads the property once
        setupAcceptLanguageParser();

        // update java.io.tmpdir
        final String tempPath = System.getProperty(FESS_TEMP_PATH);
        if (tempPath != null) {
            System.setProperty(JAVA_IO_TMPDIR, tempPath);
        }

        final TomcatBoot tomcatBoot = new FessBoot(getPort(), getContextPath()) //
                .useTldDetect(); // for JSP
        final String varPath = System.getProperty(FESS_VAR_PATH);
        if (varPath != null) {
            tomcatBoot.atBaseDir(new File(varPath, "webapp").getAbsolutePath());
        } else if (tempPath != null) {
            tomcatBoot.atBaseDir(new File(tempPath, "webapp").getAbsolutePath());
        }
        final String tomcatConfigPath = getTomcatConfigPath();
        if (tomcatConfigPath != null) {
            tomcatBoot.configure(tomcatConfigPath); // e.g. URIEncoding
        }
        tomcatBoot.logging(LOGGING_PROPERTIES, FessBoot::setupLoggingOption).asYouLikeIt(resource -> {
            final Host host = resource.getHost();
            if (host instanceof final StandardHost standardHost) {
                standardHost.setErrorReportValveClass(SuppressErrorReportValve.class.getName());
            }
        }).useTldDetect(jarName -> (jarName.contains("jstl") || jarName.contains("lasta-taglib"))).asDevelopment(isNoneEnv()).bootAwait();
    }

    /**
     * Sets how Tomcat reads {@code logging.properties}: {@code ${fess.log.path}} in it is the log directory.
     *
     * @param op the logging option of Tomcat
     */
    protected static void setupLoggingOption(final TomcatLoggingOption op) {
        op.ignoreNoFile();
        String fessLogPath = System.getProperty("fess.log.path");
        if (fessLogPath == null) {
            fessLogPath = "../../logs";
        }
        op.replace("fess.log.path", toLoggingValue(fessLogPath.replace("\\", "/")));
    }

    /**
     * Encodes a value for TomcatBoot to write into {@code logging.properties}. java.util.logging reads that
     * file as ISO-8859-1, so the other characters are written as Unicode escapes, or a log directory with a
     * non-ASCII name is not found. TomcatBoot inserts the value as a regular expression replacement, in which
     * a backslash and a dollar sign have to be quoted.
     *
     * @param value the value
     * @return the value to replace the variable with
     */
    protected static String toLoggingValue(final String value) {
        final StringBuilder buf = new StringBuilder(value.length());
        for (final char c : value.toCharArray()) {
            if (c < 0x80) {
                buf.append(c);
            } else {
                buf.append(String.format("\\u%04x", (int) c));
            }
        }
        return Matcher.quoteReplacement(buf.toString());
    }

    /**
     * Shuts down the Fess application.
     *
     * @param args command line arguments (not used)
     */
    public static void shutdown(final String[] args) {
        System.exit(0);
    }

    /**
     * Checks if the lasta.env system property is not set.
     *
     * @return true if lasta.env is not set, false otherwise
     */
    private static boolean isNoneEnv() {
        return System.getProperty("lasta.env") == null;
    }

    /**
     * Gets the port number for the Tomcat server from system properties.
     *
     * @return the port number (default 8080 if not specified)
     */
    protected static int getPort() {
        final String value = System.getProperty(FESS_PORT);
        if (value != null) {
            return Integer.parseInt(value);
        }
        return 8080;
    }

    /**
     * Gets the context path for the web application from system properties.
     *
     * @return the context path (empty string if not specified or if set to "/")
     */
    protected static String getContextPath() {
        final String value = System.getProperty(FESS_CONTEXT_PATH);
        if (value != null && !"/".equals(value)) {
            return value;
        }
        return "";
    }

    /**
     * Gets the Tomcat configuration path from system properties.
     *
     * @return the Tomcat configuration path, or null if not specified
     */
    protected static String getTomcatConfigPath() {
        return System.getProperty(TOMCAT_CONFIG_PATH);
    }

    /**
     * Sets up the web application context with Fess-specific configurations.
     * Configures the web resource root and cookie processor for the context.
     */
    @Override
    protected void setupWebappContext() {
        super.setupWebappContext();
        String contextPath = getContextPath();
        if (contextPath.length() > 0 && contextPath.endsWith("/")) {
            contextPath = contextPath.replaceAll("/+$", "");
        }
        final Context context = (Context) server.getHost().findChild(contextPath);
        if (context != null) {
            context.setResources(new FessWebResourceRoot(context));
            context.setCookieProcessor(new SessionCookieProcessor());
            addSessionConfig(context, () -> configProps);
            setupSessionStore(context, System.getenv(FESS_SESSION_STORE));
        }
    }

    /**
     * Applies the session settings of the tomcat configuration to a web application when Tomcat reads its
     * {@code web.xml}. They cannot be set on the context before that: Tomcat's default settings, applied just before,
     * set the timeout to 30 minutes, and the {@code web.xml} of Fess leaves the cookie name unset.
     *
     * @param context the web application context, not started yet
     * @param props the tomcat configuration when the context starts, which supplies {@code null} when there is none
     */
    protected static void addSessionConfig(final Context context, final Supplier<Properties> props) {
        context.addLifecycleListener(event -> {
            if (Lifecycle.CONFIGURE_START_EVENT.equals(event.getType())) {
                setupSessionConfig(context, props.get());
            }
        });
    }

    /**
     * Sets the session timeout ({@code tomcat.sessionTimeout}, in minutes), the name of the session cookie
     * ({@code tomcat.sessionCookieName}), its {@code Secure} attribute ({@code tomcat.sessionCookieSecure}) and the
     * tracking modes ({@code tomcat.sessionTrackingModes}) from the tomcat configuration. A value that cannot be used is
     * reported and the default stays.
     *
     * @param context the web application context
     * @param props the tomcat configuration, or {@code null} when there is none
     */
    protected static void setupSessionConfig(final Context context, final Properties props) {
        final String timeout = getSessionSetting(props, SESSION_TIMEOUT_KEY);
        if (timeout != null) {
            int minutes = 0;
            try {
                minutes = Integer.parseInt(timeout);
            } catch (final NumberFormatException e) {
                // reported below
            }
            if (minutes > 0 && minutes <= MAX_SESSION_TIMEOUT) {
                context.setSessionTimeout(minutes);
            } else {
                warnSessionSetting(SESSION_TIMEOUT_KEY + " must be a number of minutes from 1 to " + MAX_SESSION_TIMEOUT + ", but it is '"
                        + timeout + "': using " + context.getSessionTimeout());
            }
        }
        final String cookieName = getSessionSetting(props, SESSION_COOKIE_NAME_KEY);
        if (cookieName != null) {
            if (COOKIE_NAME_PATTERN.matcher(cookieName).matches()) {
                // the servlet API's setting, which SessionCookieProcessor reads; the context's own name is not seen by it
                context.getServletContext().getSessionCookieConfig().setName(cookieName);
            } else {
                warnSessionSetting(SESSION_COOKIE_NAME_KEY + " is not a cookie name, so it is ignored: '" + cookieName + "'");
            }
        }
        final String cookieSecure = getSessionSetting(props, SESSION_COOKIE_SECURE_KEY);
        if (cookieSecure != null) {
            if (Boolean.TRUE.toString().equalsIgnoreCase(cookieSecure)) {
                context.getServletContext().getSessionCookieConfig().setSecure(true);
            } else if (!Boolean.FALSE.toString().equalsIgnoreCase(cookieSecure)) {
                warnSessionSetting(SESSION_COOKIE_SECURE_KEY + " must be true or false, so it is ignored: '" + cookieSecure + "'");
            }
        }
        final String trackingModes = getSessionSetting(props, SESSION_TRACKING_MODES_KEY);
        if (trackingModes != null) {
            try {
                final Set<SessionTrackingMode> modes = Arrays.stream(trackingModes.split(","))
                        .map(String::trim)
                        .filter(mode -> !mode.isEmpty())
                        .map(mode -> SessionTrackingMode.valueOf(mode.toUpperCase(Locale.ROOT)))
                        .collect(Collectors.toSet());
                if (modes.isEmpty()) {
                    // no mode at all would end session tracking, and with it the login
                    throw new IllegalArgumentException("no mode");
                }
                context.getServletContext().setSessionTrackingModes(modes);
            } catch (final IllegalArgumentException e) {
                warnSessionSetting(SESSION_TRACKING_MODES_KEY + " must be a list of cookie, url and ssl that Tomcat accepts, so it is "
                        + "ignored: '" + trackingModes + "' (" + e.getMessage() + ")");
            }
        }
    }

    private static void warnSessionSetting(final String message) {
        Logger.getLogger(FessBoot.class.getName()).warning(message);
    }

    private static String getSessionSetting(final Properties props, final String key) {
        final String value = props == null ? null : props.getProperty(key);
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * Loads the tomcat configuration, in which a {@code fess.tomcat.*} system property or a {@code FESS_TOMCAT_*}
     * environment variable takes the place of the value of the file.
     */
    @Override
    protected void loadServerConfigIfNeeds() {
        super.loadServerConfigIfNeeds();
        configProps = new TomcatConfigProperties(configProps);
    }

    /**
     * Applies the connector settings Fess sets itself, after those of the tomcat configuration file.
     */
    @Override
    protected void setupServerConfigIfNeeds() {
        super.setupServerConfigIfNeeds();
        setupCompression(server.getConnector(), configProps);
        setupMaxLocaleCount(server.getConnector(), configProps);
    }

    /**
     * Raises the number of Accept-Language entries that Tomcat reads from its default of 10 to {@value #DEFAULT_MAX_LOCALE_COUNT}, or to
     * {@code tomcat.maxLocaleCount} of the tomcat configuration file. A value that is not a positive integer is reported and the
     * default is used.
     *
     * @param connector the HTTP connector
     * @param props the tomcat configuration, or {@code null} when there is none
     */
    protected static void setupMaxLocaleCount(final Connector connector, final Properties props) {
        final String value = props == null ? null : props.getProperty(MAX_LOCALE_COUNT_KEY);
        int count = Integer.parseInt(DEFAULT_MAX_LOCALE_COUNT);
        if (value != null && !value.isBlank()) {
            try {
                final int configured = Integer.parseInt(value.trim());
                if (configured > 0) {
                    count = configured;
                } else {
                    throw new NumberFormatException(value);
                }
            } catch (final NumberFormatException e) {
                Logger.getLogger(FessBoot.class.getName())
                        .warning(MAX_LOCALE_COUNT_KEY + " must be a positive integer, but it is '" + value.trim() + "': using " + count);
            }
        }
        connector.setMaxLocaleCount(count);
    }

    /**
     * Turns on the compression of the static text responses (scripts, styles, SVG) of 1 KB or more.
     * Pages and JSON carry the session token or reflect the request, so they stay as they are unless
     * {@code tomcat.compression.mime} in the tomcat configuration file adds their types. Binary content
     * (images, downloads) and event streams are not in the list either.
     * {@code tomcat.compression=off} turns the compression off, for a deployment whose reverse proxy compresses already.
     * While the compression is on, sendfile is turned off: a response sent with sendfile is not compressed.
     *
     * @param connector the HTTP connector
     * @param props the tomcat configuration, or {@code null} when there is none
     */
    protected static void setupCompression(final Connector connector, final Properties props) {
        final String compression = props == null ? null : props.getProperty(COMPRESSION_KEY);
        final String mode = compression == null || compression.isBlank() ? "on" : compression.trim();
        connector.setProperty("compression", mode);
        connector.setProperty("compressionMinSize", "1024");
        if (!"off".equalsIgnoreCase(mode)) {
            // Tomcat hands a file above the sendfile threshold (48 KB) to the operating system and never compresses it,
            // which would leave the largest scripts and styles (for example the admin icon font CSS) as they are
            connector.setProperty("useSendfile", "false");
        }
        final String extra = props == null ? null : props.getProperty(COMPRESSION_MIME_KEY);
        connector.setProperty("compressibleMimeType",
                extra == null || extra.isBlank() ? COMPRESSIBLE_MIME_TYPES : COMPRESSIBLE_MIME_TYPES + "," + extra.trim());
    }

    /**
     * Switches the context to the OpenSearch-backed HTTP session store when requested.
     * Nothing changes for an unset, empty or {@code memory} value; an unknown value is reported and treated as {@code memory}.
     *
     * @param context the web application context
     * @param sessionStore the value of {@link #FESS_SESSION_STORE}, or {@code null}
     */
    protected static void setupSessionStore(final Context context, final String sessionStore) {
        if (sessionStore == null || sessionStore.isBlank()) {
            return;
        }
        final String value = sessionStore.trim();
        if ("opensearch".equalsIgnoreCase(value)) {
            final FessSessionManager manager = new FessSessionManager();
            if (context.getCookieProcessor() instanceof final SessionCookieProcessor cookieProcessor) {
                cookieProcessor.setUnreadSession(manager::isKeptUnread);
            }
            context.setManager(manager);
            context.getPipeline().addValve(new FessSessionValve());
            // saves the sessions before a response is committed, which the valve cannot do (see FessSessionFilter)
            final FilterDef filterDef = new FilterDef();
            filterDef.setFilterName(SESSION_FILTER_NAME);
            filterDef.setFilter(new FessSessionFilter(manager));
            filterDef.setAsyncSupported("true");
            context.addFilterDef(filterDef);
            final FilterMap filterMap = new FilterMap();
            filterMap.setFilterName(SESSION_FILTER_NAME);
            filterMap.addURLPattern("/*");
            context.addFilterMapBefore(filterMap);
        } else if (!"memory".equalsIgnoreCase(value)) {
            System.err.println("Unknown " + FESS_SESSION_STORE + " value: " + value + ". Sessions are kept in memory.");
        }
    }

    /**
     * Creates a Fess-specific boot properties translator.
     *
     * @return a new FessBootPropsTranslator instance
     */
    @Override
    protected BootPropsTranslator createBootPropsTranslator() {
        return new FessBootPropsTranslator();
    }

    /**
     * Fess-specific implementation of BootPropsTranslator.
     * Handles SSL configuration and cookie settings for the Tomcat server.
     */
    static class FessBootPropsTranslator extends BootPropsTranslator {
        /**
         * Sets up server configuration if needed, including SSL and cookie settings.
         *
         * @param logger the boot logger for logging configuration messages
         * @param server the Tomcat server instance
         * @param connector the Tomcat connector
         * @param props the configuration properties
         * @param readConfigList the list of read configuration items
         */
        @Override
        public void setupServerConfigIfNeeds(final BootLogger logger, final Tomcat server, final Connector connector,
                final Properties props, final List<String> readConfigList) {
            if (props == null) {
                return;
            }
            super.setupServerConfigIfNeeds(logger, server, connector, props, readConfigList);
            doSetupServerConfig(logger, props, "SSLEnabled", value -> {
                if ("true".equalsIgnoreCase(value)) {
                    connector.setProperty("SSLEnabled", "true");
                    final SSLHostConfig sslHostConfig = new SSLHostConfig();
                    sslHostConfig.setHostName("_default_");
                    final SSLHostConfigCertificate certificate =
                            new SSLHostConfigCertificate(sslHostConfig, SSLHostConfigCertificate.Type.UNDEFINED);
                    doSetupServerConfig(logger, props, "certificateKeystoreFile", v -> certificate.setCertificateKeystoreFile(v));
                    // not through doSetupServerConfig, which writes the value to the server log
                    final String keystorePassword = props.getProperty("tomcat.certificateKeystorePassword");
                    if (keystorePassword != null && !keystorePassword.isEmpty()) {
                        certificate.setCertificateKeystorePassword(keystorePassword);
                    }
                    doSetupServerConfig(logger, props, "certificateKeyAlias", v -> certificate.setCertificateKeyAlias(v));
                    doSetupServerConfig(logger, props, "sslProtocol", v -> sslHostConfig.setSslProtocol(v));
                    doSetupServerConfig(logger, props, "enabledProtocols", v -> sslHostConfig.setEnabledProtocols(v.trim().split(",")));
                    sslHostConfig.addCertificate(certificate);
                    connector.addSslHostConfig(sslHostConfig);

                }
            });
            doSetupServerConfig(logger, props, "sameSiteCookies", value -> {
                for (final Container container : server.getHost().findChildren()) {
                    if (container instanceof final Context context
                            && context.getCookieProcessor() instanceof final CookieProcessorBase cookieProcessor) {
                        cookieProcessor.setSameSiteCookies(value);
                    }
                }
            });
        }
    }
}
