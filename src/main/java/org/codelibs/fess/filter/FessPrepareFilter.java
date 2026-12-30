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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.fess.helper.PluginHelper.ArtifactType;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.ConfigEnvUtil;
import org.codelibs.fess.mylasta.direction.sponsor.FessMessageResources;
import org.lastaflute.web.ruts.message.MessageResources;
import org.lastaflute.web.servlet.filter.LastaPrepareFilter;

import jakarta.servlet.ServletContext;
import jakarta.servlet.SessionCookieConfig;
import jakarta.servlet.SessionTrackingMode;

/**
 * The filter that prepares the LastaFlute container, with the message resources of Fess.
 *
 * @see FessMessageResources
 */
public class FessPrepareFilter extends LastaPrepareFilter {

    private static final Logger logger = LogManager.getLogger(FessPrepareFilter.class);

    /** A plugin jar name: the artifact id runs up to the first hyphen followed by a digit, where the version starts. */
    private static final Pattern PLUGIN_JAR = Pattern.compile("(.+?)-\\d.*\\.jar");

    /**
     * Creates the filter.
     */
    public FessPrepareFilter() {
        super();
    }

    /**
     * Initializes the container, after saying which plugin jars are installed twice or cannot be read.
     *
     * <p>Two versions of one plugin are both loaded, and when the older one comes first the
     * container fails to initialize with an error about a class of the plugin that never says
     * which jar it came from.</p>
     */
    @Override
    protected void initializeContainer(final ServletContext servletContext) {
        final String pluginDir = servletContext.getRealPath("/WEB-INF/plugin");
        if (pluginDir != null) {
            duplicatedPlugins(Path.of(pluginDir)).forEach(logger::error);
            unreadablePlugins(Path.of(pluginDir)).forEach(logger::warn);
        }
        // the web application starts once; the crawler and the other processes it starts get the same options
        ConfigEnvUtil.secretsOnCommandLine().forEach(logger::warn);
        super.initializeContainer(servletContext);
        // the session cookie can be changed only while the servlet context is still starting
        try {
            configureSessionCookie(servletContext, ComponentUtil.getFessConfig());
        } catch (final RuntimeException e) {
            logger.warn("Failed to configure the session cookie.", e);
        }
    }

    /**
     * Applies {@code session.cookie.secure} and {@code session.tracking.modes} of {@code fess_config.properties}, where
     * they were set before {@code tomcat_config.properties} took them over as {@code tomcat.sessionCookieSecure} and
     * {@code tomcat.sessionTrackingModes}, which {@code FessBoot} applies. An installation that still sets them keeps its
     * behavior. Must be called while the servlet context is still starting (i.e. before it becomes available), which is
     * the only state in which {@link SessionCookieConfig} may be mutated.
     *
     * @param servletContext the servlet context to configure
     * @param fessConfig the configuration that may still hold the old settings
     */
    protected void configureSessionCookie(final ServletContext servletContext, final FessConfig fessConfig) {
        // first, so that a tracking mode that cannot be read does not leave the cookie without it
        if (fessConfig.isSessionCookieSecureEnabled()) {
            logger.warn("session.cookie.secure is deprecated and overrides tomcat_config.properties. Set tomcat.sessionCookieSecure=true "
                    + "there, and remove session.cookie.secure.");
            servletContext.getSessionCookieConfig().setSecure(true);
        }
        final Set<String> trackingModes = fessConfig.getSessionTrackingModesAsSet();
        // "cookie" is what fess_config.properties shipped and what web.xml says, so it must not override the new setting
        if (!trackingModes.isEmpty() && !trackingModes.equals(Set.of("COOKIE"))) {
            logger.warn("session.tracking.modes is deprecated and overrides tomcat_config.properties. Set tomcat.sessionTrackingModes "
                    + "there, and remove session.tracking.modes.");
            servletContext.setSessionTrackingModes(trackingModes.stream().map(SessionTrackingMode::valueOf).collect(Collectors.toSet()));
        }
    }

    /**
     * Describes each plugin that has more than one jar in the plugin directory.
     *
     * <p>This runs before the container, from a filter that is in the war, so it cannot use
     * {@code org.codelibs.fess.setup}: {@code packagingExcludes} in pom.xml keeps that package
     * out of the war. The plugin names follow the same rule as {@code FessPluginInstaller}.</p>
     *
     * @param directory the plugin directory
     * @return one message per duplicated plugin, empty when there is none or the directory cannot be read
     */
    static List<String> duplicatedPlugins(final Path directory) {
        final Map<String, List<String>> jarsByPlugin = new TreeMap<>();
        if (Files.isDirectory(directory)) {
            try (Stream<Path> files = Files.list(directory)) {
                files.filter(Files::isRegularFile).map(file -> file.getFileName().toString()).sorted().forEach(name -> {
                    final Matcher matcher = PLUGIN_JAR.matcher(name);
                    if (matcher.matches() && isPluginName(matcher.group(1))) {
                        jarsByPlugin.computeIfAbsent(matcher.group(1), k -> new ArrayList<>()).add(name);
                    }
                });
            } catch (final IOException | UncheckedIOException e) {
                logger.debug("Failed to check the plugin directory: {}", directory, e);
                return List.of();
            }
        }
        final List<String> messages = new ArrayList<>();
        jarsByPlugin.forEach((artifactId, jars) -> {
            if (jars.size() > 1) {
                messages.add("The plugin " + artifactId + " is installed more than once in " + directory + ": " + String.join(", ", jars)
                        + ". Keep one jar; fess-setup remove plugin " + artifactId + " removes them all, and fess-setup install plugin "
                        + artifactId + " installs the version of this release.");
            }
        });
        return messages;
    }

    /**
     * Describes each jar of the plugin directory that cannot be opened as a jar (an empty, truncated or
     * not-a-zip file).
     *
     * <p>Fess starts without such a jar, and the web application server reports it only in its own log
     * ({@code server_0.log}), so without this the only trace in {@code fess.log} is a missing plugin.</p>
     *
     * @param directory the plugin directory
     * @return one message per unreadable jar, empty when there is none or the directory cannot be read
     */
    static List<String> unreadablePlugins(final Path directory) {
        final List<String> messages = new ArrayList<>();
        if (Files.isDirectory(directory)) {
            try (Stream<Path> files = Files.list(directory)) {
                files.filter(Files::isRegularFile).filter(file -> file.getFileName().toString().endsWith(".jar")).sorted().forEach(file -> {
                    try (ZipFile zip = new ZipFile(file.toFile())) {
                        // the central directory is readable
                    } catch (final IOException e) {
                        final String name = file.getFileName().toString();
                        final Matcher matcher = PLUGIN_JAR.matcher(name);
                        final String hint = matcher.matches() && isPluginName(matcher.group(1))
                                ? " Remove it with fess-setup remove plugin " + matcher.group(1) + ", then install the plugin again."
                                : " Remove the file.";
                        messages.add(
                                "The plugin jar " + file + " cannot be opened as a jar and is not used (" + e.getMessage() + ")." + hint);
                    }
                });
            } catch (final IOException | UncheckedIOException e) {
                logger.debug("Failed to check the plugin directory: {}", directory, e);
                return List.of();
            }
        }
        return messages;
    }

    private static boolean isPluginName(final String artifactId) {
        return Arrays.stream(ArtifactType.values())
                .filter(type -> type != ArtifactType.UNKNOWN)
                .anyMatch(type -> artifactId.startsWith(type.getId() + "-"));
    }

    @Override
    protected MessageResources newMessageResources() {
        return new FessMessageResources();
    }
}
