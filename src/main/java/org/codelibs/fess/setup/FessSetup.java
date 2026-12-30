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
package org.codelibs.fess.setup;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.Reader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Function;
import java.util.Set;

/**
 * Installs the artifacts Fess needs but does not bundle.
 *
 * <p>Runs from {@code bin/fess-setup} before Fess itself does, so it depends on nothing but
 * the JDK: its only classpath is its own jar.</p>
 */
public final class FessSetup {

    private static final String DEFINITION_RESOURCE = "/fess-setup.properties";

    /** Post-install hook that installs the Fess plugins and writes configsync.config_path. */
    private static final String POST_OPENSEARCH = "opensearch";

    /** The definition holding where Fess plugins come from and go, rather than a download. */
    private static final String PLUGIN_COMPONENT = "plugin";

    /** The {@code search_engine.type} values of an engine without the CodeLibs plugins. */
    private static final Set<String> PLUGINLESS_ENGINE_TYPES = Set.of("vanilla", "aws", "cloud");

    /** The definition holding where themes come from and go, rather than a download. */
    private static final String THEME_COMPONENT = "theme";

    private static final int EXIT_OK = 0;

    private static final int EXIT_FAILED = 1;

    private static final int EXIT_USAGE = 2;

    private static final String KEEP_BUNDLED_PLUGINS = "keep-bundled-plugins";

    private static final String USAGE = """
            Usage: fess-setup <command> [options]

            Commands:
              install opensearch [--dest <dir>] [--version <version>] [--keep-bundled-plugins]
                  Download OpenSearch, install the Fess plugins into it, remove the bundled
                  plugins Fess does not use and configure it. --keep-bundled-plugins leaves
                  the bundled plugins in place.
                  Official builds exist for Linux and Windows only.

              install opensearch-plugins --opensearch-home <dir> [--version <version>]
                  Install the Fess plugins into an OpenSearch you already have, in place of
                  running its bin/opensearch-plugin four times by hand.

              install nodejs [--dest <dir>] [--version <version>]
                  Download Node.js, which the Playwright plugins (the crawler and the
                  thumbnail generator) need.

              install plugin <name>[:<version>]... [--version <version>] [--repository <url>] [--dest <dir>]
                  Install Fess plugins, for example fess-script-groovy or fess-ds-git.
                  A name with no version is resolved against the repository, which picks
                  the newest one built for this Fess. Name one instead to pin it, either
                  per plugin as fess-script-groovy:15.9.0 or, for every plugin that has
                  no version of its own, with --version.
                  A release comes from the plugin's GitHub release, or from the Maven
                  repository when GitHub has no such asset. A development build of Fess
                  installs the snapshots of its own line as well, and prefers them.
                  Every jar is checked against the SHA-1 the Maven repository publishes.
                  --repository takes every version, jar and checksum from one repository,
                  GitHub included. A file:/// URL names a copy of the repository on this
                  machine, for a server with no route to the Internet.

              install theme <name>[:<version>]... [--version <version>] [--repository <url>] [--dest <dir>]
                  Install themes, for example docuforge or voicebox.
                  A theme's version is the Fess line it targets, so a name with no version
                  resolves to the theme built for this Fess. The archive is checked against
                  the SHA-1 the Maven repository publishes and extracted into the themes
                  directory; a theme already installed under that name is kept as a backup
                  for the same period as one replaced from the admin screen.

              remove plugin <name>... [--dest <dir>]
                  Delete installed Fess plugins.

              remove theme <name>... [--dest <dir>]
                  Delete installed themes, keeping each as a backup.

              list
                  Show the components this build knows how to install.

              list plugins [--repository <url>] [--dest <dir>]
                  Show the Fess plugins published for this version, and which are installed.
                  A plugin with no build for this Fess line is marked "(no build for <line>)":
                  the repository still lists it, but install plugin would be refused.
                  A development build lists the snapshot repository too.

              list themes [--repository <url>] [--dest <dir>]
                  Show the themes published for this version, and which are installed.
                  The names come from theme-index.txt, which the deploy publishes beside the
                  themes; when that cannot be read, the installed themes are still shown and a
                  theme can be installed by naming it.

              list installed [--dest <dir>]
                  Show the installed Fess plugins, without asking the repository.

              upgrade plugins [--repository <url>] [--dest <dir>]
                  Re-install every installed Fess plugin at the version that fits this Fess.

              check [--url <engine url>] [--playwright] [--dest <dir>]
                  Report on the installation: the engine, its plugins, the dictionary paths its
                  indices record, and the installed plugins. With search_engine.type=vanilla or
                  aws, read from fess_config.properties or its FESS_CONFIG_ variable (in the
                  container image, also SEARCH_ENGINE_TYPE), the stock plugins that such an
                  engine needs are checked instead. The engine is asked at the URL, as the user and
                  trusting the certificates that Fess is configured with. Exit 0 when everything
                  is in order, 1 when something is wrong.

              init [--admin-password <password>] [--cipher-key <key>] [--config <file>] [--force]
                  Set the initial password of the admin user (index.user.initial_password) and the
                  cipher key (app.cipher.key) in fess_config.properties, which ship as admin and
                  ___change__me___. Run it once, before Fess starts for the first time.
                  A random password is generated when --admin-password is not given, and shown
                  once; a password on the command line is visible to other users of the machine.
                  A password you give may be at most 72 bytes in UTF-8 when app.password.algorithm
                  is bcrypt, the default.
                  A random cipher key is generated when --cipher-key is not given; a key you
                  give must be 16, 24 or 32 characters.
                  --config names the file, by default app/WEB-INF/classes/fess_config.properties
                  under this Fess (/etc/fess/fess_config.properties for an RPM or DEB package).
                  A cipher key that is no longer the shipped one is replaced only with --force:
                  values Fess saved under the old key cannot be read until rekey converts them.

              rekey [--apply] [--old-key <key>] [--config <file>] [--system-properties <file>] [--url <engine url>]
                  Convert what Fess saved under the old cipher key to the app.cipher.key in use now:
                  the passwords and parameters of the crawl settings, the values in system.properties
                  and the favorites of signed-in users. Stop Fess, set the new key and run it; the
                  search engine has to be up. Without --apply it only reports what it would do.
                  --old-key is the key the values were saved under, ___change__me___ by default;
                  a key given on the command line is visible to other users of the machine.
                  The key and the engine settings are read from fess_config.properties and from
                  their FESS_CONFIG_* variables in this shell. system.properties is per server, so
                  run it on every server that keeps a password there.

            On a plugin or theme command, --dest names the plugins or themes directory to use
            in place of the one under this Fess.
            """;

    /** The directory the container image reads settings from before its own. */
    private static final Path DOCKER_OVERRIDE = Path.of("/opt/fess");

    private FessSetup() {
    }

    /**
     * Entry point.
     *
     * @param args the command line
     */
    public static void main(final String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    /**
     * Runs one command.
     *
     * @param args the command line
     * @param out the stream for normal output
     * @param err the stream for errors
     * @return 0 on success, 1 on a setup failure, 2 on a usage error
     */
    public static int run(final String[] args, final PrintStream out, final PrintStream err) {
        if (args.length == 0) {
            err.println(USAGE);
            return EXIT_USAGE;
        }
        try {
            final Map<String, ComponentDefinition> definitions = loadDefinitions();
            return switch (args[0]) {
            case "list" -> list(args, definitions, out, err);
            case "install" -> install(args, definitions, out, err);
            case "remove" -> remove(args, definitions, out, err);
            case "upgrade" -> upgrade(args, definitions, out, err);
            case "check" -> check(parseOptions(args, 1), definitions, out, err);
            case "init" -> init(args, out, err);
            case "rekey" -> rekey(args, out, err);
            default -> {
                err.println(USAGE);
                yield EXIT_USAGE;
            }
            };
        } catch (final SetupException e) {
            err.println("error: " + e.getMessage());
            return EXIT_FAILED;
        } catch (final IOException e) {
            err.println("error: failed to read the setup definition: " + e.getMessage());
            return EXIT_FAILED;
        }
    }

    /**
     * Sets the initial admin password and the cipher key in {@code fess_config.properties}.
     *
     * @param args the command line
     * @param out the stream for normal output
     * @param err the stream for errors
     * @return 0 on success, 2 on a usage error
     * @throws SetupException if the values or the file cannot be used
     */
    private static int init(final String[] args, final PrintStream out, final PrintStream err) throws SetupException {
        String password = null;
        String key = null;
        Path config = null;
        boolean force = false;
        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
            case "--admin-password", "--cipher-key", "--config" -> {
                if (i + 1 >= args.length) {
                    err.println("error: " + args[i] + " needs a value");
                    return EXIT_USAGE;
                }
                final String value = args[++i];
                switch (args[i - 1]) {
                case "--admin-password" -> password = value;
                case "--cipher-key" -> key = value;
                default -> config = Path.of(value);
                }
            }
            case "--force" -> force = true;
            default -> {
                err.println("error: unexpected argument " + args[i]);
                err.println(USAGE);
                return EXIT_USAGE;
            }
            }
        }
        final boolean passwordGenerated = password == null;
        if (passwordGenerated) {
            password = ConfigInitializer.generatePassword();
        }
        final boolean keyGenerated = key == null;
        if (keyGenerated) {
            key = ConfigInitializer.generateCipherKey();
        }
        if (config == null) {
            config = ConfigInitializer.defaultConfig(Path.of(fessHome()));
        }
        final boolean keyReplaced = ConfigInitializer.initialize(config, password, key, force);
        out.println("Updated " + config);
        out.println("  " + ConfigInitializer.PASSWORD_KEY + ": set" + (passwordGenerated ? " (generated)" : ""));
        out.println("  " + ConfigInitializer.CIPHER_KEY + ": set" + (keyGenerated ? " (generated)" : ""));
        if (passwordGenerated) {
            out.println("Password of the admin user: " + password);
            out.println("This is the only time it is shown; it is also in the file above.");
        }
        if (keyReplaced) {
            out.println("warning: --force replaced the " + ConfigInitializer.CIPHER_KEY + " that was set before"
                    + (keyGenerated ? " with a generated one" : "")
                    + ". What Fess encrypted under the old key cannot be read until bin/fess-setup rekey --old-key <old key>"
                    + " converts it; without the old key, enter the passwords again.");
        }
        out.println("The password is read when Fess creates the user index, at its first start; it changes nothing afterwards.");
        out.println("Keep the cipher key: values Fess saves under it cannot be read under another one.");
        return EXIT_OK;
    }

    /**
     * Converts what was saved under another cipher key to the one in use now.
     *
     * @param args the command line
     * @param out the stream for normal output
     * @param err the stream for errors
     * @return 0 on success, 1 if something was left unconverted, 2 on a usage error
     * @throws SetupException if the settings or the engine cannot be used
     */
    private static int rekey(final String[] args, final PrintStream out, final PrintStream err) throws SetupException {
        String oldKey = ConfigInitializer.DEFAULT_CIPHER_KEY;
        String url = null;
        Path config = null;
        Path systemProperties = null;
        boolean apply = false;
        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
            case "--old-key", "--config", "--system-properties", "--url" -> {
                if (i + 1 >= args.length) {
                    err.println("error: " + args[i] + " needs a value");
                    return EXIT_USAGE;
                }
                final String value = args[++i];
                switch (args[i - 1]) {
                case "--old-key" -> oldKey = value;
                case "--config" -> config = Path.of(value);
                case "--system-properties" -> systemProperties = Path.of(value);
                default -> url = value;
                }
            }
            case "--apply" -> apply = true;
            default -> {
                err.println("error: unexpected argument " + args[i]);
                err.println(USAGE);
                return EXIT_USAGE;
            }
            }
        }
        final Path standard = ConfigInitializer.defaultConfig(Path.of(fessHome()));
        if (config == null) {
            config = rekeyConfig(standard, System::getenv, DOCKER_OVERRIDE);
        }
        final RekeySettings settings = RekeySettings.resolve(config, System::getenv, url);
        if (!"aes".equalsIgnoreCase(settings.algorithm())) {
            throw new SetupException("app.cipher.algorithm is " + settings.algorithm() + ". rekey converts aes only.");
        }
        if (settings.key().isEmpty() || settings.key().equals(oldKey)) {
            throw new SetupException("app.cipher.key is the old key. Set the new key first, in " + config + " or as "
                    + RekeySettings.envName("app.cipher.key") + " in this shell, as Fess gets it. Then run rekey.");
        }
        if (systemProperties == null) {
            systemProperties = systemProperties(config, standard, System::getenv, DOCKER_OVERRIDE);
        }
        out.println("Engine             " + settings.engineUrl());
        out.println("Indices            " + settings.configIndex() + ".*, " + settings.logIndex() + ".*");
        out.println("Config             " + config + " (app.cipher.key from "
                + (settings.keyFromEnvironment() ? "the environment)" : "this file)"));
        out.println("System properties  " + systemProperties + (Files.isRegularFile(systemProperties) ? "" : " (not found)"));
        final EngineClient engine =
                new EngineClient(settings.engineUrl(), settings.username(), settings.password(), settings.certificateAuthorities(), err);
        engine.ping();
        final CipherKeyMigration.Report report =
                new CipherKeyMigration(engine, new KeyConverter(new StoredValueCipher(oldKey), new StoredValueCipher(settings.key())),
                        settings.configIndex(), settings.logIndex()).run(systemProperties, apply);
        out.println();
        out.println(apply ? "Converted:" : "To convert:");
        report.places().forEach((place, count) -> out.printf("  %-40s %d value(s)%n", place, count));
        out.printf("  %-40s %d user(s), %d favorite(s)%n", "favorites of signed-in users", report.users(), report.favorites());
        out.println("Already under the new key: " + report.current() + " value(s)");
        if (!report.unreadable().isEmpty()) {
            out.println("Left as they are, because neither key reads them:");
            report.unreadable().forEach(name -> out.println("  " + name));
        }
        if (!report.changed().isEmpty()) {
            out.println("Changed while being converted (stop Fess, then run rekey again):");
            report.changed().forEach(name -> out.println("  " + name));
        }
        if (!apply) {
            out.println("Nothing was written. With Fess stopped, run again with --apply.");
        }
        return report.unreadable().isEmpty() && report.changed().isEmpty() ? EXIT_OK : EXIT_FAILED;
    }

    /**
     * Returns the {@code fess_config.properties} Fess reads: the one of the override directory of
     * the container image when there is one, else the one of the installation.
     *
     * @param standard the file of the installation
     * @param env the environment
     * @param override the override directory of the image
     * @return the file
     */
    static Path rekeyConfig(final Path standard, final Function<String, String> env, final Path override) {
        final String directory = env.apply("FESS_OVERRIDE_CONF_PATH");
        final Path overridden =
                (directory == null || directory.isBlank() ? override : Path.of(directory)).resolve("fess_config.properties");
        return isDockerImage(env) && Files.isRegularFile(overridden) ? overridden : standard;
    }

    /**
     * Returns the {@code system.properties} Fess reads, in the order of {@code ResourceUtil}.
     *
     * @param config the {@code fess_config.properties} in use
     * @param standard the {@code fess_config.properties} of the installation
     * @param env the environment
     * @param override the override directory of the image
     * @return in the container image, the file of the override directory when there is one; else
     *         the one in {@code FESS_CONF_PATH} when it is set; else the one in
     *         {@code WEB-INF/conf} for a ZIP package, or beside the configuration file
     */
    static Path systemProperties(final Path config, final Path standard, final Function<String, String> env, final Path override) {
        Path base = config;
        if (isDockerImage(env)) {
            final Path overridden = override.resolve("system.properties");
            if (Files.isRegularFile(overridden)) {
                return overridden;
            }
            // the image keeps it in its own directory, wherever fess_config.properties comes from
            base = standard;
        }
        final String confPath = env.apply("FESS_CONF_PATH");
        if (confPath != null && !confPath.isBlank()) {
            return Path.of(confPath, "system.properties");
        }
        final Path directory = base.toAbsolutePath().getParent();
        if (directory.endsWith(Path.of("WEB-INF", "classes"))) {
            return directory.resolveSibling("conf").resolve("system.properties");
        }
        return directory.resolve("system.properties");
    }

    private static boolean isDockerImage(final Function<String, String> env) {
        return "docker".equalsIgnoreCase(env.apply("FESS_APP_TYPE"));
    }

    /**
     * Loads the definition file bundled in this jar.
     *
     * @return the components, keyed by name
     * @throws IOException if the resource is missing or unreadable
     */
    static Map<String, ComponentDefinition> loadDefinitions() throws IOException {
        try (InputStream in = FessSetup.class.getResourceAsStream(DEFINITION_RESOURCE)) {
            if (in == null) {
                throw new IOException(DEFINITION_RESOURCE + " is missing from the jar");
            }
            return DefinitionLoader.load(in);
        }
    }

    private static int list(final String[] args, final Map<String, ComponentDefinition> definitions, final PrintStream out,
            final PrintStream err) throws SetupException {
        if (args.length > 1) {
            if ("installed".equals(args[1])) {
                return listInstalled(definitions, parseOptions(args, 2), out);
            }
            if ("themes".equals(args[1])) {
                return listThemes(definitions, parseOptions(args, 2), out);
            }
            if (!"plugins".equals(args[1])) {
                err.println("error: unknown list target: " + args[1]);
                err.println(USAGE);
                return EXIT_USAGE;
            }
            return listPlugins(definitions, parseOptions(args, 2), out);
        }
        definitions.forEach((name, definition) -> {
            // A definition without a URL describes where something comes from rather than a
            // download of its own: the plugin definition is one, and `install plugin` uses it.
            if (definition.get("url") == null) {
                return;
            }
            final String version = definition.get("version");
            out.println(version == null ? name : name + "  " + version);
        });
        return EXIT_OK;
    }

    /**
     * Prints the plugins the repository publishes for this Fess, marking the installed ones.
     *
     * @param definitions the setup definition
     * @param options the command line options
     * @param out the stream for normal output
     * @return 0
     * @throws SetupException if the repository or the plugin directory cannot be read
     */
    private static int listPlugins(final Map<String, ComponentDefinition> definitions, final Map<String, String> options,
            final PrintStream out) throws SetupException {
        final ComponentDefinition definition = definitions.get(PLUGIN_COMPONENT);
        final PluginSources sources = pluginSources(definition, options);
        final Path directory = pluginDirectory(definition, options);
        final String release = sources.releaseRepository();
        List<String> published = PluginRepository.namesFromListing(Downloader.readString(URI.create(release)));
        final StringBuilder consulted = new StringBuilder(release);
        if (developmentBuild() && sources.hasSnapshot()) {
            // A plugin whose line has no release yet is only in the snapshot repository, and
            // leaving it out would hide exactly the plugins a development build can install.
            try {
                published = PluginRepository.mergeNames(published,
                        PluginRepository.namesFromListing(Downloader.readString(URI.create(sources.snapshot()))));
                consulted.append(" and ").append(sources.snapshot());
            } catch (final SetupException e) {
                out.println("warning: " + e.getMessage());
            }
        }
        // The repository index lists every plugin it ever published, including ones that stopped
        // being released for this line (or were moved into the core). Without a Fess version
        // there is no line to check against, so nothing is marked.
        String product = null;
        try {
            product = FessPluginInstaller.productVersion(fessVersion());
        } catch (final SetupException e) {
            // Not running from the distribution jar: list the names unmarked.
        }
        for (final String name : published) {
            final String versions = installedVersions(directory, name);
            final StringBuilder line = new StringBuilder("  ").append(name);
            if (versions != null) {
                line.append("  (installed: ").append(versions).append(')');
            }
            if (product != null && hasNoBuild(sources, name, product, developmentBuild())) {
                line.append("  (no build for ").append(product).append(')');
            }
            out.println(line);
        }

        // A plugin built locally, or one published somewhere else, is installed but not listed
        // above. Saying nothing about it would make `list plugins` look as though it had lost it.
        final List<String> unlisted = new ArrayList<>();
        for (final Path jar : FessPluginInstaller.installed(directory)) {
            if (published.stream().noneMatch(name -> FessPluginInstaller.isJarOf(jar.getFileName().toString(), name))) {
                unlisted.add(jar.getFileName().toString());
            }
        }
        if (!unlisted.isEmpty()) {
            out.println();
            out.println("Installed but not published by " + consulted + ":");
            unlisted.forEach(name -> out.println("  " + name));
        }
        return EXIT_OK;
    }

    /**
     * Returns the installed versions of a plugin as a comma-separated string.
     *
     * @param directory the plugin directory
     * @param artifactId the plugin name
     * @return the versions, or {@code null} when the plugin is not installed
     * @throws SetupException if the plugin directory cannot be read
     */
    private static String installedVersions(final Path directory, final String artifactId) throws SetupException {
        final List<Path> jars = FessPluginInstaller.installedJars(directory, artifactId);
        if (jars.isEmpty()) {
            return null;
        }
        return String.join(", ",
                jars.stream().map(jar -> FessPluginInstaller.versionOf(jar.getFileName().toString(), artifactId)).toList());
    }

    private static int install(final String[] args, final Map<String, ComponentDefinition> definitions, final PrintStream out,
            final PrintStream err) throws SetupException {
        if (args.length < 2) {
            err.println(USAGE);
            return EXIT_USAGE;
        }
        final String target = args[1];
        final Map<String, String> options = parseOptions(args, 2);
        if ("opensearch-plugins".equals(target)) {
            final String home = options.get("opensearch-home");
            if (home == null) {
                err.println("error: install opensearch-plugins requires --opensearch-home <dir>");
                err.println(USAGE);
                return EXIT_USAGE;
            }
            installPlugins(definitions.get("opensearch"), Path.of(home), options, out);
            return EXIT_OK;
        }
        if (PLUGIN_COMPONENT.equals(target)) {
            return installFessPlugins(args, definitions, options, out, err);
        }
        if (THEME_COMPONENT.equals(target)) {
            return installThemes(args, definitions, options, out, err);
        }
        final ComponentDefinition definition = definitions.get(target);
        if (definition == null) {
            err.println("error: unknown component: " + target);
            return EXIT_FAILED;
        }
        return installComponent(definition, options, out, err);
    }

    /**
     * Installs Fess plugins into the webapp's plugin directory.
     *
     * <p>The version is resolved from the repository unless the caller names one, so that
     * {@code install plugin fess-ds-git} picks the latest release built for this Fess rather
     * than whatever is newest. A caller that needs a reproducible install -- a Dockerfile,
     * say -- names the version instead, per plugin, because the plugins of one Fess line are
     * released separately and need not all be at the same one.</p>
     *
     * <p>Every argument is parsed, and its version resolved, before the first download starts:
     * a typo in the last of seven plugin names should not leave six of them installed.</p>
     *
     * @param args the command line
     * @param definitions the setup definition
     * @param options the parsed options
     * @param out the stream for normal output
     * @param err the stream for errors
     * @return 0 on success, 2 when no plugin was named or one was named badly
     * @throws SetupException if a version cannot be resolved, or a download or a file operation fails
     */
    private static int installFessPlugins(final String[] args, final Map<String, ComponentDefinition> definitions,
            final Map<String, String> options, final PrintStream out, final PrintStream err) throws SetupException {
        final List<String> arguments = positionals(args, 2);
        if (arguments.isEmpty()) {
            err.println("error: install plugin requires at least one plugin name, for example:");
            err.println("  fess-setup install plugin fess-script-groovy");
            err.println("Run `fess-setup list plugins` to see what is published.");
            return EXIT_USAGE;
        }
        final List<PluginSpec> specs = new ArrayList<>();
        for (final String argument : arguments) {
            try {
                specs.add(parsePluginSpec(argument, options.get("version")));
            } catch (final SetupException e) {
                err.println("error: " + e.getMessage());
                return EXIT_USAGE;
            }
        }
        final ComponentDefinition definition = definitions.get(PLUGIN_COMPONENT);
        final PluginSources sources = pluginSources(definition, options);
        final Path directory = pluginDirectory(definition, options);
        final List<Resolved> resolved = new ArrayList<>();
        for (final PluginSpec spec : specs) {
            resolved.add(resolve(sources, spec.artifactId(), spec.version()));
        }
        for (int i = 0; i < specs.size(); i++) {
            installOne(sources, specs.get(i).artifactId(), resolved.get(i), directory, out);
        }
        out.println();
        out.println("Restart Fess to load " + (specs.size() == 1 ? "it." : "them."));
        return EXIT_OK;
    }

    /**
     * An artifact named on the command line -- a plugin or a theme: which one, and which version
     * of it to install.
     *
     * @param artifactId the artifact name
     * @param version the version to install, or {@code null} to let the repository decide
     */
    record PluginSpec(String artifactId, String version) {
    }

    /**
     * Parses one {@code install plugin} argument, which is a plugin name and may carry a
     * version after a colon.
     *
     * <p>The colon wins over {@code --version}, which is the default for the arguments that
     * do not carry one, so that a mostly uniform set of plugins can name the odd one out.</p>
     *
     * <p>Both parts are checked against the characters a Maven coordinate is made of. This is
     * not pedantry about version syntax: the name and the version become the jar's file name,
     * which is resolved against the plugin directory, so a separator in either would write the
     * jar somewhere else entirely.</p>
     *
     * <p>Only a name {@code list plugins} would offer is accepted, one of the plugin types Fess
     * loads ({@link PluginRepository#isPlugin(String)}); anything else -- {@code fess} itself,
     * a crawler library, a retired {@code fess-theme-*} JSP theme -- would be installed and then
     * ignored. {@code remove plugin} still takes any name, so that a jar an older release left
     * behind can be removed.</p>
     *
     * @param argument the argument, either {@code <name>} or {@code <name>:<version>}
     * @param defaultVersion the version {@code --version} named, or null
     * @return the plugin and its version
     * @throws SetupException if the argument or the default version is not in that shape, or the
     *             argument does not name a plugin Fess loads
     */
    static PluginSpec parsePluginSpec(final String argument, final String defaultVersion) throws SetupException {
        final PluginSpec spec = parseSpec(argument, defaultVersion, "plugin", "fess-script-groovy");
        if (!PluginRepository.isPlugin(spec.artifactId())) {
            throw new SetupException(spec.artifactId() + " is not a plugin Fess loads; install plugin takes "
                    + PluginRepository.describePluginPrefixes()
                    + ". For a theme use `fess-setup install theme <name>`; run `fess-setup list plugins` to see what is published.");
        }
        return spec;
    }

    /**
     * Parses one {@code <name>} or {@code <name>:<version>} argument.
     *
     * @param argument the argument
     * @param defaultVersion the version {@code --version} named, or null
     * @param kind what is being named, for the error message
     * @param example an example of a well-formed name, for the error message
     * @return the artifact and its version
     * @throws SetupException if the argument or the default version is not in that shape
     */
    static PluginSpec parseSpec(final String argument, final String defaultVersion, final String kind, final String example)
            throws SetupException {
        final int colon = argument.indexOf(':');
        if (colon < 0) {
            if (defaultVersion != null && !PluginRepository.COORDINATE.matcher(defaultVersion).matches()) {
                throw new SetupException("--version " + defaultVersion + " is not a version.");
            }
            if (!PluginRepository.COORDINATE.matcher(argument).matches()) {
                throw new SetupException("'" + argument + "' is not a " + kind + " name.");
            }
            return new PluginSpec(argument, defaultVersion);
        }
        final String artifactId = argument.substring(0, colon);
        final String version = argument.substring(colon + 1);
        if (!PluginRepository.COORDINATE.matcher(artifactId).matches() || !PluginRepository.COORDINATE.matcher(version).matches()) {
            throw new SetupException("'" + argument + "' is not a " + kind + ", which is written as <name> or <name>:<version>, "
                    + "for example " + example + " or " + example + ":15.9.0.");
        }
        return new PluginSpec(artifactId, version);
    }

    /**
     * Downloads one plugin jar into the plugin directory and removes the other versions of it.
     *
     * <p>The removal happens after the download on purpose: doing it first would leave an
     * installation with no plugin at all when the download then fails.</p>
     *
     * @param sources where plugins are published
     * @param artifactId the plugin name
     * @param resolved the version to install
     * @param directory the plugin directory
     * @param out the stream for normal output
     * @throws SetupException if the download or a file operation fails
     */
    private static void installOne(final PluginSources sources, final String artifactId, final Resolved resolved, final Path directory,
            final PrintStream out) throws SetupException {
        final Path jar = directory.resolve(FessPluginInstaller.jarName(artifactId, resolved.fileVersion()));
        out.println("Downloading " + artifactId + " " + resolved.version());
        final int[] lastPercent = { -1 };
        final String used =
                FessPluginInstaller.install(PluginRepository.jarUrls(sources, artifactId, resolved.version(), resolved.fileVersion()),
                        PluginRepository.checksumUrl(
                                PluginRepository.repositoryJarUrl(sources, artifactId, resolved.version(), resolved.fileVersion())),
                        jar, out, (bytes, total) -> reportProgress(out, bytes, total, lastPercent));
        out.println("  from " + used);
        for (final Path previous : FessPluginInstaller.removeOtherVersions(directory, artifactId, jar)) {
            out.println("Removed the previous " + previous.getFileName());
        }
        out.println("Installed " + jar);
    }

    /**
     * Installs themes into the webapp's themes directory.
     *
     * <p>A theme's version is the Fess line it targets, so the same major.minor narrowing that
     * picks a plugin picks the theme built for this Fess, and a name with no version needs no
     * catalogue to be consulted. Every argument is parsed and resolved before the first download
     * starts, for the reason it is for plugins.</p>
     *
     * @param args the command line
     * @param definitions the setup definition
     * @param options the parsed options
     * @param out the stream for normal output
     * @param err the stream for errors
     * @return 0 on success, 2 when no theme was named or one was named badly
     * @throws SetupException if a download or a file operation fails
     */
    private static int installThemes(final String[] args, final Map<String, ComponentDefinition> definitions,
            final Map<String, String> options, final PrintStream out, final PrintStream err) throws SetupException {
        final List<String> arguments = positionals(args, 2);
        if (arguments.isEmpty()) {
            err.println("error: install theme requires at least one theme name, for example:");
            err.println("  fess-setup install theme docuforge");
            err.println("Run `fess-setup list themes` to see what is published.");
            return EXIT_USAGE;
        }
        final List<PluginSpec> specs = new ArrayList<>();
        for (final String argument : arguments) {
            try {
                specs.add(parseSpec(argument, options.get("version"), THEME_COMPONENT, "docuforge"));
            } catch (final SetupException e) {
                err.println("error: " + e.getMessage());
                return EXIT_USAGE;
            }
        }
        if (specs.stream().anyMatch(spec -> ThemeInstaller.FORMER_BUNDLED_THEME.equals(spec.artifactId()))) {
            err.println("error: the " + ThemeInstaller.FORMER_BUNDLED_THEME + " theme is now named " + ThemeInstaller.BUNDLED_THEME + ".");
            return EXIT_USAGE;
        }
        final ComponentDefinition definition = definitions.get(THEME_COMPONENT);
        final PluginSources sources = pluginSources(definition, options);
        final Path directory = themeDirectory(definition, options);
        final List<Resolved> resolved = new ArrayList<>();
        for (final PluginSpec spec : specs) {
            resolved.add(resolve(sources, spec.artifactId(), spec.version()));
        }
        for (int i = 0; i < specs.size(); i++) {
            installOneTheme(sources, specs.get(i).artifactId(), resolved.get(i), directory, out);
        }
        out.println();
        out.println("Restart Fess, or reload the themes from the admin screen, to pick " + (specs.size() == 1 ? "it up." : "them up."));
        return EXIT_OK;
    }

    /**
     * Downloads one theme archive and extracts it into the themes directory.
     *
     * @param sources where themes are published
     * @param name the theme name
     * @param resolved the version to install
     * @param directory the themes directory
     * @param out the stream for normal output
     * @throws SetupException if the download or a file operation fails
     */
    private static void installOneTheme(final PluginSources sources, final String name, final Resolved resolved, final Path directory,
            final PrintStream out) throws SetupException {
        out.println("Downloading " + name + " " + resolved.version());
        final int[] lastPercent = { -1 };
        final String used = ThemeInstaller.install(sources.repositoryOf(resolved.version()), name, resolved.version(),
                resolved.fileVersion(), directory, out, (bytes, total) -> reportProgress(out, bytes, total, lastPercent));
        out.println("  from " + used);
        out.println("Installed " + directory.resolve(name));
    }

    /**
     * Prints the themes the repository publishes for this Fess, marking the installed ones.
     *
     * @param definitions the setup definition
     * @param options the command line options
     * @param out the stream for normal output
     * @return 0
     * @throws SetupException if the themes directory cannot be read
     */
    private static int listThemes(final Map<String, ComponentDefinition> definitions, final Map<String, String> options,
            final PrintStream out) throws SetupException {
        final ComponentDefinition definition = definitions.get(THEME_COMPONENT);
        final PluginSources sources = pluginSources(definition, options);
        final Path directory = themeDirectory(definition, options);
        final List<String> installed = ThemeInstaller.installed(directory);
        List<String> names = readThemeNames(sources.releaseRepository(), out);
        if (developmentBuild() && sources.hasSnapshot()) {
            names = PluginRepository.mergeNames(names, readThemeNames(sources.snapshot(), out));
        }
        final List<String> published = names;
        for (final String name : published) {
            final String version = installed.contains(name) ? ThemeInstaller.installedVersion(directory, name) : null;
            out.println(version == null ? "  " + name : "  " + name + "  (installed: " + version + ")");
        }

        // A theme installed from a zip by hand, or one whose name the listing could not be read
        // for, is installed but absent above. Saying nothing would make this look as though it
        // had lost it.
        final List<String> unlisted = installed.stream().filter(name -> !published.contains(name)).toList();
        if (!unlisted.isEmpty()) {
            if (!published.isEmpty()) {
                out.println();
            }
            out.println("Installed but not listed by the repository:");
            for (final String name : unlisted) {
                final String version = ThemeInstaller.installedVersion(directory, name);
                out.println(version == null ? "  " + name : "  " + name + "  " + version);
            }
        }
        if (published.isEmpty() && unlisted.isEmpty()) {
            out.println("No themes are published there, and none are installed in " + directory);
        }
        return EXIT_OK;
    }

    /**
     * Reads the theme names one repository lists, reporting rather than hiding a failure.
     *
     * <p>The list comes from the index the deploy publishes beside the themes, which is absent
     * for a tree nothing has been published to yet. Returning nothing and saying nothing would
     * present that as "no themes exist", which is neither true nor actionable: a theme installs
     * by name whether or not the index is there.</p>
     *
     * @param repository the group directory URL
     * @param out the stream for warnings
     * @return the theme names, empty when the listing cannot be read
     */
    private static List<String> readThemeNames(final String repository, final PrintStream out) {
        final String url = ThemeInstaller.indexUrl(repository);
        try {
            return ThemeInstaller.namesFromIndex(Downloader.readString(URI.create(url)));
        } catch (final SetupException e) {
            out.println("warning: " + e.getMessage());
            out.println("  " + url + " is the list of published themes, written by the deploy.");
            out.println("  A theme can still be installed by name: fess-setup install theme <name>");
            return List.of();
        }
    }

    /**
     * Deletes installed themes, keeping each as a backup.
     *
     * @param args the command line
     * @param definitions the setup definition
     * @param out the stream for normal output
     * @param err the stream for errors
     * @return 0 on success, 2 on a usage error
     * @throws SetupException if a theme cannot be moved aside
     */
    private static int removeThemes(final String[] args, final Map<String, ComponentDefinition> definitions, final PrintStream out,
            final PrintStream err) throws SetupException {
        final List<String> names = positionals(args, 2);
        if (names.isEmpty()) {
            err.println("error: remove theme requires at least one theme name");
            return EXIT_USAGE;
        }
        final Path directory = themeDirectory(definitions.get(THEME_COMPONENT), parseOptions(args, 2));
        boolean removedAny = false;
        for (final String name : names) {
            if (ThemeInstaller.remove(directory, name) == null) {
                out.println(name + " is not installed.");
            } else {
                out.println("Removed " + directory.resolve(name));
                removedAny = true;
            }
        }
        if (removedAny) {
            out.println();
            out.println("Restart Fess for the change to take effect. A theme still set as the default");
            out.println("leaves Fess on the bundled one until another is chosen on the admin screen.");
        }
        return EXIT_OK;
    }

    /**
     * Deletes installed Fess plugins.
     *
     * @param args the command line
     * @param definitions the setup definition
     * @param out the stream for normal output
     * @param err the stream for errors
     * @return 0 on success, 2 on a usage error
     * @throws SetupException if a jar cannot be deleted
     */
    private static int remove(final String[] args, final Map<String, ComponentDefinition> definitions, final PrintStream out,
            final PrintStream err) throws SetupException {
        if (args.length < 2) {
            err.println(USAGE);
            return EXIT_USAGE;
        }
        if (THEME_COMPONENT.equals(args[1])) {
            return removeThemes(args, definitions, out, err);
        }
        if (!PLUGIN_COMPONENT.equals(args[1])) {
            err.println(USAGE);
            return EXIT_USAGE;
        }
        final List<String> artifactIds = positionals(args, 2);
        if (artifactIds.isEmpty()) {
            err.println("error: remove plugin requires at least one plugin name");
            return EXIT_USAGE;
        }
        final Path directory = pluginDirectory(definitions.get(PLUGIN_COMPONENT), parseOptions(args, 2));
        boolean removedAny = false;
        for (final String artifactId : artifactIds) {
            final List<Path> removed = FessPluginInstaller.remove(directory, artifactId);
            if (removed.isEmpty()) {
                out.println(artifactId + " is not installed.");
            } else {
                removed.forEach(jar -> out.println("Removed " + jar));
                removedAny = true;
            }
        }
        if (removedAny) {
            out.println();
            out.println("Restart Fess for the change to take effect.");
        }
        return EXIT_OK;
    }

    /**
     * Prints the installed plugins without asking the repository.
     *
     * <p>The first question about a broken installation is what is installed, and the answer
     * must not depend on the machine having a route to the repository.</p>
     *
     * @param definitions the setup definition
     * @param options the command line options
     * @param out the stream for normal output
     * @return 0
     * @throws SetupException if the plugin directory cannot be read
     */
    private static int listInstalled(final Map<String, ComponentDefinition> definitions, final Map<String, String> options,
            final PrintStream out) throws SetupException {
        final Path directory = pluginDirectory(definitions.get(PLUGIN_COMPONENT), options);
        final List<String> artifactIds = Diagnostics.installedArtifactIds(directory);
        if (artifactIds.isEmpty()) {
            out.println("No plugins are installed in " + directory);
            return EXIT_OK;
        }
        for (final String artifactId : artifactIds) {
            out.println("  " + artifactId + "  " + installedVersions(directory, artifactId));
        }
        return EXIT_OK;
    }

    /**
     * Re-installs every installed plugin at the version that fits this Fess.
     *
     * <p>This is the chore a Fess upgrade creates: the plugins in WEB-INF/plugin were built
     * against the previous release and stay behind until each is reinstalled by hand.</p>
     *
     * @param args the command line
     * @param definitions the setup definition
     * @param out the stream for normal output
     * @param err the stream for errors
     * @return 0 on success, 1 if a plugin could not be upgraded, 2 on a usage error
     * @throws SetupException if the plugin directory cannot be read
     */
    private static int upgrade(final String[] args, final Map<String, ComponentDefinition> definitions, final PrintStream out,
            final PrintStream err) throws SetupException {
        if (args.length < 2 || !"plugins".equals(args[1])) {
            err.println(USAGE);
            return EXIT_USAGE;
        }
        final Map<String, String> options = parseOptions(args, 2);
        final ComponentDefinition definition = definitions.get(PLUGIN_COMPONENT);
        final PluginSources sources = pluginSources(definition, options);
        final Path directory = pluginDirectory(definition, options);
        final List<String> artifactIds = Diagnostics.installedArtifactIds(directory);
        if (artifactIds.isEmpty()) {
            out.println("No plugins are installed in " + directory);
            return EXIT_OK;
        }
        int upgraded = 0;
        final List<String> failed = new ArrayList<>();
        for (final String artifactId : artifactIds) {
            final String current = installedVersions(directory, artifactId);
            try {
                final Resolved wanted = resolve(sources, artifactId, null);
                // The file version, not the version, because a snapshot is on disk under the build
                // it came from: comparing 15.9.0-SNAPSHOT with the installed timestamp would either
                // re-download every time or never notice a newer build.
                if (wanted.fileVersion().equals(current)) {
                    out.println(artifactId + " is already at " + current);
                    continue;
                }
                out.println(artifactId + " " + current + " -> " + wanted.fileVersion());
                installOne(sources, artifactId, wanted, directory, out);
                upgraded++;
            } catch (final SetupException e) {
                // A jar of the user's own, or a plugin with no build for this Fess yet, must not
                // leave every plugin after it built for the previous release.
                err.println("error: could not upgrade " + artifactId + " from " + current + ": " + e.getMessage());
                failed.add(artifactId);
            }
        }
        out.println();
        if (upgraded > 0) {
            out.println("Restart Fess to load the new versions.");
        } else if (failed.isEmpty()) {
            out.println("Nothing to do.");
        }
        if (!failed.isEmpty()) {
            err.println("Not upgraded: " + String.join(", ", failed));
            return EXIT_FAILED;
        }
        return EXIT_OK;
    }

    /**
     * Reports on the installation: the engine, its plugins, and the installed Fess plugins.
     *
     * @param options the command line options
     * @param definitions the setup definition
     * @param out the stream for normal output
     * @param err the stream for errors
     * @return 0 when nothing failed, 1 otherwise
     * @throws SetupException if the plugin directory cannot be read
     */
    private static int check(final Map<String, String> options, final Map<String, ComponentDefinition> definitions, final PrintStream out,
            final PrintStream err) throws SetupException {
        final List<Diagnostics.Check> checks = new ArrayList<>();
        final Path config = rekeyConfig(ConfigInitializer.defaultConfig(Path.of(fessHome())), System::getenv, DOCKER_OVERRIDE);
        RekeySettings settings = null;
        try {
            settings = RekeySettings.resolve(config, System::getenv, options.get("url"));
        } catch (final SetupException e) {
            // without the file the engine is asked anonymously, with no certificates of its own
        }
        final String url = settings == null ? engineUrl(options) : settings.engineUrl();
        String engineType = "default";
        try {
            engineType = searchEngineType(config, System::getenv);
        } catch (final SetupException e) {
            // the rest of the report does not depend on it, and a package keeps the file from other users
            checks.add(new Diagnostics.Check(Diagnostics.Status.WARN, "search engine type",
                    "not read, checked as default (" + e.getMessage() + ")"));
        }
        final boolean pluginless = PLUGINLESS_ENGINE_TYPES.contains(engineType);

        out.println("Engine  " + url + (pluginless ? "  (search_engine.type=" + engineType + ")" : ""));
        try {
            final EngineClient engine = settings == null ? new EngineClient(url, "", "", null, err)
                    : new EngineClient(url, settings.username(), settings.password(), settings.certificateAuthorities(), err);
            engine.ping();
            checks.add(new Diagnostics.Check(Diagnostics.Status.OK, "reachable", "yes"));
            final ComponentDefinition opensearch = definitions.get("opensearch");
            final List<String> versions = Diagnostics.distinctLines(engine.get("/_cat/nodes?h=version"));
            // no engine plugin is installed into a plugin-less engine, so it has no version to match
            checks.add(Diagnostics.engineVersion(versions, pluginless ? null : bundledPluginVersion(opensearch)));
            final List<String> installed = Diagnostics.distinctLines(engine.get("/_cat/plugins?h=component"));
            if (pluginless) {
                // a managed service may name its plugins differently, so their absence is not certain there
                checks.add(
                        Diagnostics.stockPlugins(installed, "aws".equals(engineType) ? Diagnostics.Status.WARN : Diagnostics.Status.FAIL));
            } else {
                final List<String> required = opensearch.list("plugin.artifacts").stream().map(FessSetup::artifactIdOf).toList();
                checks.add(Diagnostics.enginePlugins(required, installed));
                checks.add(configsync(engine));
            }
            checks.addAll(dictionaryPaths(engine));
        } catch (final SetupException e) {
            // Every later engine check would repeat this one failure, so stop after saying it.
            checks.add(new Diagnostics.Check(Diagnostics.Status.FAIL, "reachable",
                    e.getMessage() + " (check SEARCH_ENGINE_HTTP_URL, search_engine.username, search_engine.password and "
                            + "search_engine.http.ssl.certificate_authorities, and that the engine is up)"));
        }
        checks.forEach(check -> print(out, check));

        final Path directory = pluginDirectory(definitions.get(PLUGIN_COMPONENT), options);
        out.println();
        out.println("Fess    " + fessHome());
        final List<Diagnostics.Check> local = new ArrayList<>();
        local.add(pluginDirectoryCheck(directory));
        local.addAll(Diagnostics.installedPlugins(directory, productVersionOrNull()));
        local.add(Diagnostics.nodejs(Path.of(fessHome()), options.containsKey("playwright")));
        local.forEach(check -> print(out, check));

        checks.addAll(local);
        final Diagnostics.Status worst = Diagnostics.worst(checks);
        out.println();
        if (worst == Diagnostics.Status.FAIL) {
            err.println("Something is wrong. See the FAIL lines above.");
            return EXIT_FAILED;
        }
        out.println(worst == Diagnostics.Status.WARN ? "Usable, with warnings." : "Everything checks out.");
        return EXIT_OK;
    }

    /**
     * Returns the {@code search_engine.type} Fess gets: {@code SEARCH_ENGINE_TYPE} in the
     * container image, which turns it into a JVM option, else the variable of the key, else the
     * configuration file. An option added to {@code FESS_JAVA_OPTS} by hand is not seen.
     *
     * @param config the {@code fess_config.properties} Fess reads
     * @param env the environment
     * @return the type, {@code default} when none is set
     * @throws SetupException if the file cannot be read
     */
    static String searchEngineType(final Path config, final Function<String, String> env) throws SetupException {
        final String key = "search_engine.type";
        String type = isDockerImage(env) ? env.apply("SEARCH_ENGINE_TYPE") : null;
        if (type == null || type.isEmpty()) {
            type = env.apply(RekeySettings.envName(key));
        }
        if ((type == null || type.isEmpty()) && Files.isRegularFile(config)) {
            final Properties properties = new Properties();
            try (Reader reader = Files.newBufferedReader(config, StandardCharsets.UTF_8)) {
                properties.load(reader);
            } catch (final IOException | IllegalArgumentException e) {
                throw new SetupException(config + " cannot be read: " + e, e);
            }
            type = properties.getProperty(key, "").trim();
        }
        return type == null || type.isEmpty() ? "default" : type;
    }

    private static Diagnostics.Check configsync(final EngineClient engine) {
        try {
            engine.get("/_configsync/file");
            return new Diagnostics.Check(Diagnostics.Status.OK, "configsync", "responding");
        } catch (final SetupException e) {
            return new Diagnostics.Check(Diagnostics.Status.FAIL, "configsync",
                    "not responding; dictionaries will not reach the engine (" + e.getMessage() + ")");
        }
    }

    private static List<Diagnostics.Check> dictionaryPaths(final EngineClient engine) {
        try {
            final List<String> outsideConfig = Diagnostics.indicesOutsideConfig(engine.get("/_cat/shards?h=index,unassigned.details"));
            return Diagnostics.dictionaryPaths(engine.get("/_settings/index.analysis.*?flat_settings=true&expand_wildcards=open,closed"),
                    outsideConfig);
        } catch (final SetupException e) {
            return List
                    .of(new Diagnostics.Check(Diagnostics.Status.WARN, "index dictionary paths", "not checked (" + e.getMessage() + ")"));
        }
    }

    private static Diagnostics.Check pluginDirectoryCheck(final Path directory) {
        if (!Files.isDirectory(directory)) {
            return new Diagnostics.Check(Diagnostics.Status.FAIL, "plugin directory", directory + " does not exist");
        }
        if (!Files.isWritable(directory)) {
            return new Diagnostics.Check(Diagnostics.Status.FAIL, "plugin directory", directory + " is not writable");
        }
        return new Diagnostics.Check(Diagnostics.Status.OK, "plugin directory", directory.toString());
    }

    private static void print(final PrintStream out, final Diagnostics.Check check) {
        out.printf("  %-4s  %-28s  %s%n", check.status(), check.name(), check.detail());
    }

    /**
     * Returns the engine URL: {@code --url}, else the environment variable the launcher sets,
     * else the default the shipped configuration uses.
     *
     * @param options the command line options
     * @return the URL, without a trailing slash
     */
    static String engineUrl(final Map<String, String> options) {
        String url = options.get("url");
        if (url == null) {
            url = System.getenv("SEARCH_ENGINE_HTTP_URL");
        }
        if (url == null || url.isBlank()) {
            url = "http://localhost:9200";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /**
     * Returns the artifact name of a {@code groupId:artifactId} coordinate.
     *
     * @param coordinate the coordinate
     * @return the artifact name
     */
    static String artifactIdOf(final String coordinate) {
        final int separator = coordinate.indexOf(':');
        return separator < 0 ? coordinate : coordinate.substring(separator + 1);
    }

    /**
     * Returns the plugin version this build accepts, or {@code null} when it cannot be told,
     * which is the case when the jar has no manifest.
     *
     * @return the major.minor, or null
     */
    private static String productVersionOrNull() {
        try {
            return FessPluginInstaller.productVersion(fessVersion());
        } catch (final SetupException e) {
            return null;
        }
    }

    /**
     * A plugin version, in the two forms a Maven repository gives it: the version itself, which
     * names the directory, and the version the jar's file name carries. They differ for a
     * snapshot, where {@code 15.9.0-SNAPSHOT} is published as {@code 15.9.0-20260903.015513-6}.
     *
     * @param version the version
     * @param fileVersion the version the file name carries
     */
    private record Resolved(String version, String fileVersion) {
    }

    /**
     * Reports whether this is a development build of Fess, which is what decides that the
     * snapshot repository is read at all.
     *
     * @return true when this build's version is a snapshot
     */
    private static boolean developmentBuild() {
        return PluginRepository.isSnapshot(fessVersion());
    }

    /**
     * Works out which version of a plugin to install, and where its jar is published.
     *
     * @param sources where plugins are published
     * @param artifactId the plugin name
     * @param named the version the caller asked for, or null to pick one
     * @return the resolved version
     * @throws SetupException if the metadata cannot be read or holds no matching version
     */
    private static Resolved resolve(final PluginSources sources, final String artifactId, final String named) throws SetupException {
        final String version = named != null ? named : resolveVersion(sources, artifactId);
        if (!PluginRepository.isSnapshot(version)) {
            return new Resolved(version, version);
        }
        final String metadata =
                Downloader.readString(URI.create(PluginRepository.versionMetadataUrl(sources.repositoryOf(version), artifactId, version)));
        try {
            return new Resolved(version, PluginRepository.snapshotFileVersion(metadata, version));
        } catch (final SetupException e) {
            throw withArtifactName(artifactId, e);
        }
    }

    /**
     * Names the artifact in a failure that only reports versions, as one command may resolve
     * several artifacts.
     *
     * @param artifactId the artifact name
     * @param e the failure
     * @return the failure with the artifact name in front of its message
     */
    private static SetupException withArtifactName(final String artifactId, final SetupException e) {
        return new SetupException(artifactId + ": " + e.getMessage(), e);
    }

    /**
     * Picks the plugin version that fits this Fess, reading the artifact's Maven metadata.
     *
     * <p>A development build reads the snapshot repository as well as the release one and
     * prefers a snapshot, so that plugins can be installed on a 15.9.0-SNAPSHOT Fess before the
     * 15.9 line has released any. A released Fess never reads the snapshot repository, so a
     * snapshot is neither listed nor installed there.</p>
     *
     * @param sources where plugins are published
     * @param artifactId the plugin name
     * @return the version to install
     * @throws SetupException if the metadata cannot be read or holds no matching version
     */
    private static String resolveVersion(final PluginSources sources, final String artifactId) throws SetupException {
        return resolveVersion(sources, artifactId, FessPluginInstaller.productVersion(fessVersion()), developmentBuild());
    }

    /**
     * Picks the plugin version that fits a given Fess.
     *
     * @param sources where plugins are published
     * @param artifactId the plugin name
     * @param productVersion the major.minor that Fess accepts, for example {@code 15.9}
     * @param development whether this is a snapshot build of Fess
     * @return the version to install
     * @throws SetupException if no repository could be read or none holds a matching version
     */
    static String resolveVersion(final PluginSources sources, final String artifactId, final String productVersion,
            final boolean development) throws SetupException {
        final List<String> problems = new ArrayList<>();
        final List<String> versions = publishedVersions(sources, artifactId, development, problems, new ArrayList<>());
        if (versions.isEmpty()) {
            throw new SetupException("Failed to read the published versions of " + artifactId + ": " + String.join("; ", problems));
        }
        try {
            return PluginRepository.selectVersion(versions, productVersion, development);
        } catch (final SetupException e) {
            throw withArtifactName(artifactId, e);
        }
    }

    /**
     * Reports whether a plugin is published but has no build for a given Fess line.
     *
     * <p>This is the case {@code install plugin} refuses with "No release matches". It is also
     * the case of a plugin the repository index still lists but whose metadata every consulted
     * repository answers 404 for -- one that was moved into the core. A plugin whose metadata
     * cannot be read for any other reason (a network error, a 5xx, a malformed document) is not
     * reported: that is a failure to find out, and calling it "no build" would claim something
     * the listing does not know.</p>
     *
     * @param sources where plugins are published
     * @param artifactId the plugin name
     * @param productVersion the major.minor that Fess accepts, for example {@code 15.9}
     * @param development whether this is a snapshot build of Fess
     * @return true when no repository publishes a version of the plugin that fits
     */
    static boolean hasNoBuild(final PluginSources sources, final String artifactId, final String productVersion,
            final boolean development) {
        final List<String> problems = new ArrayList<>();
        final List<String> absent = new ArrayList<>();
        final List<String> versions = publishedVersions(sources, artifactId, development, problems, absent);
        if (versions.isEmpty()) {
            return !absent.isEmpty() && absent.size() == problems.size();
        }
        try {
            PluginRepository.selectVersion(versions, productVersion, development);
            return false;
        } catch (final SetupException e) {
            return true;
        }
    }

    /**
     * Reads every version of a plugin from the repositories this Fess consults.
     *
     * @param sources where plugins are published
     * @param artifactId the plugin name
     * @param development whether the snapshot repository is read as well
     * @param problems collects the reason a repository returned nothing
     * @param absent collects the reasons that are a repository answering that it has no such plugin
     * @return the versions, empty when none could be read
     */
    private static List<String> publishedVersions(final PluginSources sources, final String artifactId, final boolean development,
            final List<String> problems, final List<String> absent) {
        final List<String> versions = new ArrayList<>();
        if (sources.hasRelease()) {
            versions.addAll(readVersions(sources.release(), artifactId, problems, absent));
        } else {
            problems.add("no release repository is configured");
        }
        if (development) {
            if (sources.hasSnapshot()) {
                versions.addAll(readVersions(sources.snapshot(), artifactId, problems, absent));
            } else {
                problems.add("no snapshot repository is configured");
            }
        }
        return versions;
    }

    /**
     * Reads the versions one repository publishes, keeping the reason when it has none.
     *
     * <p>A miss is not a failure while another repository is still to be read: a plugin is
     * routinely absent from the release repository before its line ships, and absent from the
     * snapshot repository once it stops being built there.</p>
     *
     * @param repository the repository URL
     * @param artifactId the plugin name
     * @param problems collects the reason a repository returned nothing
     * @param absent collects the reason too when it is the repository answering 404 for the metadata
     * @return the versions, empty when the metadata cannot be read
     */
    private static List<String> readVersions(final String repository, final String artifactId, final List<String> problems,
            final List<String> absent) {
        try {
            final String url = PluginRepository.metadataUrl(repository, artifactId);
            final String metadata = Downloader.readStringIfPresent(URI.create(url));
            if (metadata == null) {
                final String reason = "Failed to read " + url + ": not found";
                problems.add(reason);
                absent.add(reason);
                return List.of();
            }
            return PluginRepository.versionsFromMetadata(metadata);
        } catch (final SetupException e) {
            problems.add(e.getMessage());
            return List.of();
        }
    }

    /**
     * Returns where plugins are published.
     *
     * <p>{@code --repository} replaces every source rather than only the release one: it names
     * the repository the caller wants the plugins to come from -- a mirror, or a group
     * repository that serves both trees -- and honouring it for the version list while still
     * downloading the jar from github.com would defeat the point of naming it.</p>
     *
     * @param definition the plugin definition
     * @param options the command line options
     * @return the sources
     */
    static PluginSources pluginSources(final ComponentDefinition definition, final Map<String, String> options) {
        final String named = options.get("repository");
        if (named != null) {
            return new PluginSources(named, named, "");
        }
        return new PluginSources(definition.get("repository"), definition.get("snapshot.repository"), definition.get("github"));
    }

    /**
     * Returns the directory Fess loads plugins from, which {@code --dest} overrides.
     *
     * @param definition the plugin definition
     * @param options the command line options
     * @return the plugin directory
     */
    private static Path pluginDirectory(final ComponentDefinition definition, final Map<String, String> options) {
        return componentDirectory(definition, options, FessPluginInstaller.directory(fessHome()));
    }

    /**
     * Returns the directory Fess loads themes from, which {@code --dest} overrides.
     *
     * @param definition the theme definition
     * @param options the command line options
     * @return the themes directory
     */
    private static Path themeDirectory(final ComponentDefinition definition, final Map<String, String> options) {
        return componentDirectory(definition, options, ThemeInstaller.directory(fessHome()));
    }

    /**
     * Returns where a component installs to: the option, else the definition, else the default.
     *
     * @param definition the component definition
     * @param options the command line options
     * @param fallback the directory to use when the definition names none
     * @return the directory
     */
    private static Path componentDirectory(final ComponentDefinition definition, final Map<String, String> options, final Path fallback) {
        final String dest = options.get("dest");
        if (dest != null) {
            return Path.of(dest);
        }
        final String configured = definition.resolve("dest", Map.of("fess.home", fessHome()));
        return configured != null ? Path.of(configured) : fallback;
    }

    /**
     * Returns this build's version, which the jar's manifest carries.
     *
     * <p>Empty when there is no manifest, which is how the class runs under test and from an
     * IDE. {@link FessPluginInstaller#productVersion} then reports that {@code --version} is
     * needed rather than guessing one.</p>
     *
     * @return the version, or an empty string
     */
    static String fessVersion() {
        final String version = FessSetup.class.getPackage().getImplementationVersion();
        return version == null ? "" : version;
    }

    /**
     * Collects the arguments that are neither an option nor an option's value.
     *
     * @param args the command line
     * @param from the index to start at
     * @return the positional arguments, in order
     */
    static List<String> positionals(final String[] args, final int from) {
        final List<String> values = new ArrayList<>();
        for (int i = from; i < args.length; i++) {
            if (args[i].startsWith("--")) {
                if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                    i++;
                }
                continue;
            }
            values.add(args[i]);
        }
        return values;
    }

    /**
     * Parses {@code --key value} and {@code --flag} arguments.
     *
     * @param args the command line
     * @param from the index to start at
     * @return the options, in the order they appeared
     */
    static Map<String, String> parseOptions(final String[] args, final int from) {
        final Map<String, String> options = new LinkedHashMap<>();
        for (int i = from; i < args.length; i++) {
            if (args[i].startsWith("--")) {
                final String key = args[i].substring(2);
                final String value = i + 1 < args.length && !args[i + 1].startsWith("--") ? args[++i] : "true";
                options.put(key, value);
            }
        }
        return options;
    }

    private static int installComponent(final ComponentDefinition definition, final Map<String, String> options, final PrintStream out,
            final PrintStream err) throws SetupException {
        final Platform.Os os = Platform.current();
        final String osToken = definition.osToken(os);
        if (osToken == null) {
            err.println("error: " + definition.name() + " publishes no official build for this platform.");
            final String hint = definition.get("hint.unavailable");
            if (hint != null) {
                hint.lines().forEach(err::println);
            }
            return EXIT_FAILED;
        }
        final String arch = Platform.archFrom(System.getProperty("os.arch"));
        if (arch == null) {
            err.println("error: unsupported CPU architecture: " + System.getProperty("os.arch"));
            return EXIT_FAILED;
        }
        final String version = options.getOrDefault("version", definition.get("version"));
        final Map<String, String> vars = new HashMap<>();
        vars.put("os", osToken);
        vars.put("arch", arch);
        vars.put("archive.ext", Platform.archiveExt(os));
        vars.put("version", version);
        vars.put("fess.home", fessHome());

        final String url = definition.resolve("url", vars);
        final Path dest = Path.of(options.getOrDefault("dest", definition.resolve("dest", vars)));
        final Path home = dest.resolve(definition.resolve("dir", vars));

        if (Files.isDirectory(home)) {
            out.println(home + " already exists, skipping the download.");
        } else {
            final Path archive = dest.resolve(url.substring(url.lastIndexOf('/') + 1));
            out.println("Downloading " + url);
            final int[] lastPercent = { -1 };
            Downloader.download(URI.create(url), archive, (bytes, total) -> reportProgress(out, bytes, total, lastPercent));
            out.println();
            out.println("Extracting " + archive.getFileName());
            Archiver.extract(archive, dest);
        }

        if (POST_OPENSEARCH.equals(definition.get("post"))) {
            removePlugins(definition, home, options, out);
            installPlugins(definition, home, options, out);
            out.println("Configuring " + home);
            final List<String> added = OpenSearchConfigurer.configure(home);
            if (added.isEmpty()) {
                out.println("  opensearch.yml already has the settings Fess needs; left unchanged.");
            }
            added.forEach(setting -> out.println("  added to opensearch.yml: " + setting));
            out.println();
            out.println("Done. Start OpenSearch, then Fess.");
            final boolean foundByLauncher = OpenSearchConfigurer.isFoundByLauncher(Path.of(fessHome()), home);
            if (foundByLauncher) {
                out.println("bin/fess.in.sh finds this OpenSearch on its own, so there is nothing else to set:");
            } else {
                out.println("bin/fess.in.sh will not find this OpenSearch on its own. Set these in bin/fess.in.sh");
                out.println("or in the environment Fess starts with:");
            }
            out.println("  SEARCH_ENGINE_HTTP_URL=http://localhost:9200");
            out.println("  FESS_DICTIONARY_PATH=" + OpenSearchConfigurer.RELATIVE_DICTIONARY_PATH);
            if (!foundByLauncher) {
                // bin\fess.in.bat reads FESS_DICTIONARY_PATH but never SEARCH_ENGINE_HTTP_URL.
                out.println("On Windows, bin\\fess.in.bat reads FESS_DICTIONARY_PATH but not SEARCH_ENGINE_HTTP_URL: set the URL");
                out.println("with the -Dfess.search_engine.http_address option in bin\\fess.in.bat, or with");
                out.println("search_engine.http.url in fess_config.properties.");
            }
            return EXIT_OK;
        }

        out.println();
        out.println("Done. Installed to " + home);
        reportExecutable(definition, home, os, out);
        return EXIT_OK;
    }

    /**
     * Prints how to point Fess at a component's executable, when the definition names one.
     *
     * @param definition the component
     * @param home the extracted directory
     * @param os the operating system
     * @param out the stream for normal output
     */
    private static void reportExecutable(final ComponentDefinition definition, final Path home, final Platform.Os os,
            final PrintStream out) {
        final String executable = definition.executable(os);
        final String envName = definition.get("env");
        if (executable == null || envName == null) {
            return;
        }
        final Path path = home.resolve(executable).toAbsolutePath().normalize();
        final Path fessHomePath = Path.of(fessHome()).toAbsolutePath().normalize();
        out.println();
        if (path.startsWith(fessHomePath)) {
            out.println("bin/fess.in.sh finds this on its own, so there is nothing else to do.");
            out.println("  " + envName + "=" + path);
        } else {
            out.println("It is outside the Fess directory, so bin/fess.in.sh will not find it. Add this");
            out.println("to bin/fess.in.sh (bin\\fess.in.bat on Windows) so Fess and its crawler processes can:");
            out.println("  export " + envName + "=" + path);
        }
    }

    static void removePlugins(final ComponentDefinition definition, final Path home, final Map<String, String> options,
            final PrintStream out) throws SetupException {
        if (options.containsKey(KEEP_BUNDLED_PLUGINS)) {
            return;
        }
        for (final String name : definition.list("plugin.removals")) {
            if (OpenSearchPluginInstaller.remove(home, name)) {
                out.println("Removed " + name + ", which Fess does not use");
            }
        }
    }

    /** The version of the engine plugins that this build installs unless {@code --version} names another. */
    private static String bundledPluginVersion(final ComponentDefinition opensearch) {
        return opensearch.get("plugin.version");
    }

    private static void installPlugins(final ComponentDefinition definition, final Path home, final Map<String, String> options,
            final PrintStream out) throws SetupException {
        final String repository = definition.get("plugin.repository");
        final String version = options.getOrDefault("version", bundledPluginVersion(definition));
        final List<String> artifacts = definition.list("plugin.artifacts");
        // Report every plugin that cannot be installed, not just the first: an old installation
        // has all four at the wrong version, and fixing them one run at a time would take four runs.
        final Set<String> failures = new LinkedHashSet<>();
        for (final String coordinate : artifacts) {
            final String url = OpenSearchPluginInstaller.zipUrl(repository, coordinate, version);
            out.println("Installing " + coordinate + ":" + version);
            try {
                OpenSearchPluginInstaller.install(home, url, version);
            } catch (final SetupException e) {
                failures.add(e.getMessage());
            }
        }
        if (!failures.isEmpty()) {
            throw new SetupException(String.join(System.lineSeparator(), failures));
        }
    }

    /**
     * Returns the Fess installation directory, which the launcher passes in.
     *
     * <p>Falls back to the working directory so the jar stays usable when invoked directly with
     * {@code java -jar}, but the launcher always sets it: the default destinations are written
     * relative to it, and bin/fess.in.sh looks for an installed Node.js under it.</p>
     *
     * @return the Fess home directory
     */
    static String fessHome() {
        final String home = System.getProperty("fess.home");
        return home == null || home.isBlank() ? Path.of("").toAbsolutePath().toString() : home;
    }

    /**
     * Reports download progress, one line rewrite per completed percent.
     *
     * <p>The carriage return keeps a terminal on one line. Redrawing on every buffer instead
     * would emit tens of thousands of updates for a gigabyte, which is invisible on a terminal
     * but fills a log file when the output is redirected.</p>
     *
     * @param out the stream for normal output
     * @param bytes bytes written so far
     * @param total the total size, or -1 when unknown
     * @param lastPercent single-element holder of the last percentage reported
     */
    private static void reportProgress(final PrintStream out, final long bytes, final long total, final int[] lastPercent) {
        if (total > 0) {
            final int percent = (int) (bytes * 100 / total);
            if (percent == lastPercent[0]) {
                return;
            }
            lastPercent[0] = percent;
            out.printf("\r  %d%% (%s)", percent, sizes(bytes, total));
        } else {
            final int megabytes = (int) (bytes >> 20);
            if (megabytes == lastPercent[0]) {
                return;
            }
            lastPercent[0] = megabytes;
            out.printf("\r  %s", size(bytes));
        }
    }

    /**
     * Formats a byte count in the largest unit that does not round it to zero.
     *
     * @param bytes the count
     * @return the formatted size
     */
    static String size(final long bytes) {
        if (bytes >= 1L << 20) {
            return (bytes >> 20) + " MiB";
        }
        if (bytes >= 1L << 10) {
            return (bytes >> 10) + " KiB";
        }
        return bytes + " B";
    }

    /**
     * Formats a progress pair, both figures in the unit that suits the total.
     *
     * <p>Choosing the unit per figure would print "0 B/9 KiB" at the start of a small download,
     * and choosing MiB always -- which is what the OpenSearch bundle needs -- prints "0/0 MiB"
     * for a plugin jar of a few kilobytes.</p>
     *
     * @param bytes bytes so far
     * @param total the total size
     * @return the formatted pair
     */
    static String sizes(final long bytes, final long total) {
        if (total >= 1L << 20) {
            return (bytes >> 20) + "/" + (total >> 20) + " MiB";
        }
        if (total >= 1L << 10) {
            return (bytes >> 10) + "/" + (total >> 10) + " KiB";
        }
        return bytes + "/" + total + " B";
    }
}
