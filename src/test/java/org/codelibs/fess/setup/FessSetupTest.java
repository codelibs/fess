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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpServer;

public class FessSetupTest {

    @TempDir
    Path tempDir;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int run(final String... args) {
        return FessSetup.run(args, new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    private String out() {
        return out.toString(StandardCharsets.UTF_8);
    }

    private String err() {
        return err.toString(StandardCharsets.UTF_8);
    }

    /** Answers what "check" asks an engine of the given version that has the four plugins. */
    private static HttpServer startEngine(final String version) throws IOException {
        return startEngine(version, "analysis-extension\nanalysis-fess\nconfigsync\nminhash\n");
    }

    /** Answers what "check" asks an engine of the given version that has the given plugins. */
    private static HttpServer startEngine(final String version, final String plugins) throws IOException {
        return startEngine(version, plugins, null);
    }

    /** Refuses a request that does not carry the given Authorization header, unless it is null. */
    private static HttpServer startEngine(final String version, final String plugins, final String authorization) throws IOException {
        final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            if (authorization != null && !authorization.equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                exchange.sendResponseHeaders(401, -1);
                exchange.close();
                return;
            }
            final String body = switch (exchange.getRequestURI().getPath()) {
            case "/_cat/nodes" -> version + "\n";
            case "/_cat/plugins" -> plugins;
            case "/_cat/shards" -> "";
            default -> "{}";
            };
            final byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length == 0 ? -1 : bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        return server;
    }

    private int check(final String engineVersion) throws IOException {
        final HttpServer server = startEngine(engineVersion);
        try {
            return run("check", "--url", "http://127.0.0.1:" + server.getAddress().getPort(), "--dest", tempDir.toString());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void test_check_warnsAboutAnEngineThatTheBundledPluginsDoNotFit() throws Exception {
        final String bundled = FessSetup.loadDefinitions().get("opensearch").get("plugin.version");

        assertEquals(0, check("3.10.0"), err());

        assertTrue(out().contains("WARN  engine version"), out());
        assertTrue(out().contains("3.10.0 (this Fess installs the engine plugins for OpenSearch " + bundled), out());
        assertTrue(out().contains("Usable, with warnings."), out());
        assertFalse(out().contains("Everything checks out."), out());
    }

    @Test
    public void test_check_acceptsTheEngineTheBundledPluginsAreBuiltFor() throws Exception {
        assertEquals(0, check(FessSetup.loadDefinitions().get("opensearch").get("plugin.version")), err());

        assertTrue(out().contains("OK    engine version"), out());
        assertTrue(out().contains("Everything checks out."), out());
    }

    /** Runs "check" for an installation whose fess_config.properties names the engine type. */
    private int checkPluginless(final String type, final String plugins) throws IOException {
        return checkWithConfig("search_engine.type=" + type + "\n", plugins);
    }

    /** Runs "check" for an installation with the given fess_config.properties. */
    private int checkWithConfig(final String properties, final String plugins) throws IOException {
        return checkWithConfig(properties, plugins, null);
    }

    private int checkWithConfig(final String properties, final String plugins, final String authorization) throws IOException {
        final Path classes = Files.createDirectories(tempDir.resolve("app/WEB-INF/classes"));
        Files.writeString(classes.resolve("fess_config.properties"), properties);
        final HttpServer server = startEngine("3.0.0", plugins, authorization);
        final String original = System.getProperty("fess.home");
        System.setProperty("fess.home", tempDir.toString());
        try {
            return run("check", "--url", "http://127.0.0.1:" + server.getAddress().getPort(), "--dest", tempDir.toString());
        } finally {
            server.stop(0);
            if (original == null) {
                System.clearProperty("fess.home");
            } else {
                System.setProperty("fess.home", original);
            }
        }
    }

    @Test
    public void test_check_signsInWithTheUserFessIsConfiguredWith() throws Exception {
        final String authorization = "Basic " + Base64.getEncoder().encodeToString("fess:secret".getBytes(StandardCharsets.UTF_8));

        assertEquals(0, checkWithConfig("search_engine.type=aws\nsearch_engine.username=fess\nsearch_engine.password=secret\n",
                "analysis-kuromoji\nanalysis-nori\nanalysis-smartcn\nopensearch-knn\n", authorization), err());

        assertTrue(out().contains("OK    reachable"), out());
        assertFalse(out().contains("secret"), out());
    }

    @Test
    public void test_check_expectsTheStockPluginsOfAnEngineWithoutTheCodeLibsPlugins() throws Exception {
        for (final String type : new String[] { "vanilla", "aws", "cloud" }) {
            out.reset();

            assertEquals(0, checkPluginless(type, "analysis-kuromoji\nanalysis-nori\nanalysis-smartcn\nopensearch-knn\n"), err());

            assertTrue(out().contains("search_engine.type=" + type), out());
            assertTrue(out().contains("Everything checks out."), out());
            assertFalse(out().contains("configsync"), out());
        }
    }

    @Test
    public void test_check_reportsAMissingStockPlugin() throws Exception {
        assertEquals(1, checkPluginless("vanilla", "analysis-kuromoji\nanalysis-smartcn\nopensearch-knn\n"), out());

        assertTrue(out().contains("missing: analysis-nori"), out());
        assertFalse(out().contains("install opensearch-plugins"), out());
    }

    @Test
    public void test_check_goesOnWhenTheConfigurationCannotBeRead() throws Exception {
        // a package installs the file for the fess user only; a bad escape fails the same way here
        assertEquals(0, checkWithConfig("search_engine.type=\\uZZZZ\n", "analysis-extension\nanalysis-fess\nconfigsync\nminhash\n"), err());

        assertTrue(out().contains("WARN  search engine type"), out());
        assertTrue(out().contains("checked as default"), out());
        assertTrue(out().contains("OK    engine plugins"), out());
    }

    @Test
    public void test_check_onlyWarnsAboutStockPluginsThatAmazonDoesNotReport() throws Exception {
        assertEquals(0, checkPluginless("aws", "analysis-kuromoji\nopensearch-knn\n"), err());

        assertTrue(out().contains("WARN  engine plugins"), out());
        assertTrue(out().contains("missing: analysis-nori, analysis-smartcn"), out());
    }

    @Test
    public void test_searchEngineType_followsWhatFessIsGiven() throws Exception {
        final Path config = tempDir.resolve("fess_config.properties");
        Files.writeString(config, "search_engine.type=vanilla\n");

        assertEquals("vanilla", FessSetup.searchEngineType(config, Map.<String, String> of()::get));
        assertEquals("aws", FessSetup.searchEngineType(config, Map.of("FESS_CONFIG_SEARCH_ENGINE_TYPE", "aws")::get));
        // only the container image turns SEARCH_ENGINE_TYPE into the option that Fess reads
        assertEquals("vanilla", FessSetup.searchEngineType(config, Map.of("SEARCH_ENGINE_TYPE", "aws")::get));
        assertEquals("aws", FessSetup.searchEngineType(config,
                Map.of("FESS_APP_TYPE", "docker", "SEARCH_ENGINE_TYPE", "aws", "FESS_CONFIG_SEARCH_ENGINE_TYPE", "default")::get));
        assertEquals("default", FessSetup.searchEngineType(tempDir.resolve("missing.properties"), Map.<String, String> of()::get));
    }

    @Test
    public void test_stockPlugins_areTheOnesFessLooksForAtStartup() throws Exception {
        final Field field = SearchEngineClient.class.getDeclaredField("REQUIRED_ENGINE_PLUGINS");
        field.setAccessible(true);

        assertEquals(field.get(null), Diagnostics.STOCK_PLUGINS);
    }

    @Test
    public void test_noArguments_printsUsage() {
        assertEquals(2, run());
        assertTrue(err().contains("Usage:"), err());
    }

    @Test
    public void test_list_showsOpensearch() {
        assertEquals(0, run("list"));
        assertTrue(out().contains("opensearch"), out());
        assertTrue(out().contains("3.10.1"), out());
    }

    @Test
    public void test_unknownComponent_isReported() {
        assertEquals(1, run("install", "nonexistent"));
        assertTrue(err().contains("nonexistent"), err());
    }

    @Test
    public void test_installOpensearchPlugins_requiresOpensearchHome() {
        assertEquals(2, run("install", "opensearch-plugins"));
        assertTrue(err().contains("--opensearch-home"), err());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    public void test_installOpensearchPlugins_failsWhenPluginsAreInstalledAtAnotherVersion() throws Exception {
        final Path tool = tempDir.resolve("bin").resolve("opensearch-plugin");
        Files.createDirectories(tool.getParent());
        Files.writeString(tool,
                """
                        #!/bin/sh
                        name=${3##*/}
                        name=${name#opensearch-}
                        name=${name%-*}
                        echo "ERROR: plugin directory [$(dirname "$0")/../plugins/$name] already exists; if you need to update the plugin, uninstall it first using command 'remove $name'"
                        exit 74
                        """,
                StandardCharsets.UTF_8);
        assertTrue(tool.toFile().setExecutable(true));
        for (final String name : List.of("analysis-fess", "analysis-extension", "minhash", "configsync")) {
            final Path directory = Files.createDirectories(tempDir.resolve("plugins").resolve(name));
            Files.writeString(directory.resolve("plugin-descriptor.properties"), "name=" + name + "\nversion=3.9.0\n",
                    StandardCharsets.UTF_8);
        }

        assertEquals(1, run("install", "opensearch-plugins", "--opensearch-home", tempDir.toString(), "--version", "3.10.0"));
        for (final String name : List.of("analysis-fess", "analysis-extension", "minhash", "configsync")) {
            assertTrue(err().contains("opensearch-plugin remove " + name), err());
        }
    }

    @Test
    public void test_removePlugins_keepBundledPlugins_leavesThemInPlace() throws Exception {
        final ComponentDefinition opensearch =
                new ComponentDefinition("opensearch", Map.of("plugin.removals", "opensearch-security-analytics"));
        final Path plugin = Files.createDirectories(tempDir.resolve("plugins").resolve("opensearch-security-analytics"));

        // No bin/opensearch-plugin: removing would fail, so passing means the tool was never run.
        FessSetup.removePlugins(opensearch, tempDir, FessSetup.parseOptions(new String[] { "--keep-bundled-plugins" }, 0),
                new PrintStream(out, true, StandardCharsets.UTF_8));
        assertTrue(Files.isDirectory(plugin));
        assertEquals("", out());

        assertThrows(SetupException.class,
                () -> FessSetup.removePlugins(opensearch, tempDir, Map.of(), new PrintStream(out, true, StandardCharsets.UTF_8)));
    }

    @Test
    public void test_usage_mentionsKeepBundledPlugins() {
        assertEquals(2, run());
        assertTrue(err().contains("--keep-bundled-plugins"), err());
    }

    @Test
    public void test_install_withoutTarget_printsUsage() {
        assertEquals(2, run("install"));
        assertTrue(err().contains("Usage:"), err());
    }

    @Test
    public void test_unknownCommand_printsUsage() {
        assertEquals(2, run("frobnicate"));
        assertTrue(err().contains("Usage:"), err());
    }

    @Test
    public void test_parseOptions_readsValuesAndFlags() {
        final Map<String, String> options =
                FessSetup.parseOptions(new String[] { "install", "opensearch", "--dest", "/opt", "--force" }, 2);
        assertEquals("/opt", options.get("dest"));
        assertEquals("true", options.get("force"));
    }

    @Test
    public void test_loadDefinitions_findsTheBundledFile() throws Exception {
        final Map<String, ComponentDefinition> defs = FessSetup.loadDefinitions();
        assertTrue(defs.containsKey("opensearch"), defs.keySet().toString());
        assertEquals("3.10.1", defs.get("opensearch").get("version"));
        assertEquals(4, defs.get("opensearch").list("plugin.artifacts").size());
        assertEquals(List.of("opensearch-security-analytics", "opensearch-performance-analyzer"),
                defs.get("opensearch").list("plugin.removals"));
    }

    @Test
    public void test_loadDefinitions_opensearchPlatforms() throws Exception {
        final ComponentDefinition opensearch = FessSetup.loadDefinitions().get("opensearch");
        assertEquals("linux", opensearch.osToken(Platform.Os.LINUX));
        assertEquals("windows", opensearch.osToken(Platform.Os.WINDOWS));
        assertNull(opensearch.osToken(Platform.Os.MACOS), "OpenSearch publishes no macOS build");
        assertNotNull(opensearch.get("hint.unavailable"), "macOS users need a way forward");
        assertTrue(opensearch.get("hint.unavailable").contains("brew"), opensearch.get("hint.unavailable"));
    }

    @Test
    public void test_loadDefinitions_nodejsForPlaywright() throws Exception {
        final Map<String, ComponentDefinition> defs = FessSetup.loadDefinitions();
        assertTrue(defs.containsKey("nodejs"), defs.keySet().toString());
        final ComponentDefinition nodejs = defs.get("nodejs");
        assertEquals("linux", nodejs.osToken(Platform.Os.LINUX));
        assertEquals("darwin", nodejs.osToken(Platform.Os.MACOS));
        assertEquals("win", nodejs.osToken(Platform.Os.WINDOWS));
        assertEquals("bin/node", nodejs.executable(Platform.Os.LINUX));
        assertEquals("node.exe", nodejs.executable(Platform.Os.WINDOWS));
        assertEquals("PLAYWRIGHT_NODEJS_PATH", nodejs.get("env"));
    }

    @Test
    public void test_loadDefinitions_nodejsUrlResolves() throws Exception {
        final ComponentDefinition nodejs = FessSetup.loadDefinitions().get("nodejs");
        final String url =
                nodejs.resolve("url", Map.of("os", "darwin", "arch", "arm64", "archive.ext", "tar.gz", "version", nodejs.get("version")));
        assertTrue(url.startsWith("https://nodejs.org/dist/v"), url);
        assertTrue(url.endsWith("-darwin-arm64.tar.gz"), url);
    }

    @Test
    public void test_list_showsBothComponents() {
        assertEquals(0, run("list"));
        assertTrue(out().contains("opensearch"), out());
        assertTrue(out().contains("nodejs"), out());
    }

    /**
     * The plugin definition holds a repository rather than a download of its own, so
     * {@code install plugin} uses it but {@code list} must not offer it as a component:
     * {@code install plugin} is the command, and there is nothing to download without a name.
     */
    @Test
    public void test_list_omitsThePluginDefinition() {
        assertEquals(0, run("list"));
        for (final String line : out().split("\n")) {
            assertTrue(!"plugin".equals(line.trim()), out());
        }
    }

    /**
     * The theme definition holds a repository rather than a download of its own, for the same
     * reason the plugin definition does.
     */
    @Test
    public void test_list_omitsTheThemeDefinition() {
        assertEquals(0, run("list"));
        for (final String line : out().split("\n")) {
            assertTrue(!"theme".equals(line.trim()), out());
        }
    }

    @Test
    public void test_loadDefinitions_themeRepository() throws Exception {
        final ComponentDefinition theme = FessSetup.loadDefinitions().get("theme");
        assertNotNull(theme, "install theme needs a repository to read");
        assertTrue(theme.get("repository").endsWith("/org/codelibs/fess/themes/"), theme.get("repository"));
        assertTrue(theme.get("snapshot.repository").endsWith("/org/codelibs/fess/themes/"), theme.get("snapshot.repository"));
        assertNull(theme.get("url"), "a theme is named on the command line, not by the definition");
        assertNull(theme.get("github"), "themes are published to the Maven repository only");
        assertEquals("/opt/fess/app/themes", theme.resolve("dest", Map.of("fess.home", "/opt/fess")));
    }

    @Test
    public void test_installTheme_withoutAName_saysSo() {
        assertEquals(2, run("install", "theme"));
        assertTrue(err().contains("list themes"), err());
    }

    @Test
    public void test_installTheme_reportsAMalformedNameAsAUsageError() {
        assertEquals(2, run("install", "theme", "../evil", "--dest", tempDir.toString()));
        assertTrue(err().contains("is not a theme name"), err());
    }

    @Test
    public void test_installTheme_refusesTheFormerBundledThemeName() {
        assertEquals(2, run("install", "theme", "bootstrap", "--dest", tempDir.toString()));
        assertTrue(err().contains("now named standard"), err());
    }

    @Test
    public void test_removeTheme_withoutAName_saysSo() {
        assertEquals(2, run("remove", "theme"));
        assertTrue(err().contains("theme name"), err());
    }

    @Test
    public void test_removeTheme_reportsAThemeThatIsNotInstalled() {
        assertEquals(0, run("remove", "theme", "docuforge", "--dest", tempDir.toString()));
        assertTrue(out().contains("docuforge is not installed"), out());
    }

    @Test
    public void test_usage_documentsTheThemeCommands() {
        assertEquals(2, run());
        assertTrue(err().contains("install theme"), err());
        assertTrue(err().contains("remove theme"), err());
        assertTrue(err().contains("list themes"), err());
    }

    @Test
    public void test_usage_documentsDestOnTheCommandsThatReadIt() {
        assertEquals(2, run());
        final List<String> usageLines = err().lines().map(String::strip).toList();
        for (final String command : List.of("install opensearch ", "install nodejs ", "install plugin ", "install theme ", "remove plugin ",
                "remove theme ", "list plugins ", "list themes ", "list installed ", "upgrade plugins ", "check ")) {
            final String line = usageLines.stream().filter(l -> l.startsWith(command)).findFirst().orElseThrow();
            assertTrue(line.contains("[--dest <dir>]"), line);
        }
        for (final String command : List.of("install opensearch-plugins ", "list ")) {
            final String line = usageLines.stream().filter(l -> (l + " ").startsWith(command)).findFirst().orElseThrow();
            assertFalse(line.contains("--dest"), line);
        }
    }

    @Test
    public void test_loadDefinitions_pluginRepository() throws Exception {
        final ComponentDefinition plugin = FessSetup.loadDefinitions().get("plugin");
        assertNotNull(plugin, "install plugin needs a repository to read");
        assertTrue(plugin.get("repository").startsWith("https://"), plugin.get("repository"));
        assertNull(plugin.get("url"), "a plugin is named on the command line, not by the definition");
        assertEquals("/opt/fess/app/WEB-INF/plugin", plugin.resolve("dest", Map.of("fess.home", "/opt/fess")));
    }

    @Test
    public void test_installPlugin_withoutAName_saysSo() {
        assertEquals(2, run("install", "plugin"));
        assertTrue(err().contains("list plugins"), err());
    }

    @Test
    public void test_removePlugin_withoutAName_saysSo() {
        assertEquals(2, run("remove", "plugin"));
        assertTrue(err().contains("plugin name"), err());
    }

    @Test
    public void test_remove_withoutTarget_printsUsage() {
        assertEquals(2, run("remove"));
        assertTrue(err().contains("Usage:"), err());
    }

    @Test
    public void test_removePlugin_reportsAPluginThatIsNotInstalled() {
        assertEquals(0, run("remove", "plugin", "fess-ds-git", "--dest", tempDir.toString()));
        assertTrue(out().contains("fess-ds-git is not installed"), out());
    }

    @Test
    public void test_removePlugin_deletesTheJarAndAsksForARestart() throws Exception {
        java.nio.file.Files.writeString(tempDir.resolve("fess-ds-git-15.9.0.jar"), "x");
        java.nio.file.Files.writeString(tempDir.resolve("fess-ds-slack-15.9.0.jar"), "x");

        assertEquals(0, run("remove", "plugin", "fess-ds-git", "--dest", tempDir.toString()));

        assertTrue(out().contains("fess-ds-git-15.9.0.jar"), out());
        assertTrue(out().contains("Restart Fess"), out());
        assertTrue(!java.nio.file.Files.exists(tempDir.resolve("fess-ds-git-15.9.0.jar")));
        assertTrue(java.nio.file.Files.exists(tempDir.resolve("fess-ds-slack-15.9.0.jar")));
    }

    @Test
    public void test_removePlugin_stillRemovesALeftoverJspTheme() throws Exception {
        // install plugin refuses the name, but a jar an older release left behind must still go.
        java.nio.file.Files.writeString(tempDir.resolve("fess-theme-simple-15.8.0.jar"), "x");

        assertEquals(0, run("remove", "plugin", "fess-theme-simple", "--dest", tempDir.toString()));

        assertTrue(out().contains("fess-theme-simple-15.8.0.jar"), out());
        assertTrue(!java.nio.file.Files.exists(tempDir.resolve("fess-theme-simple-15.8.0.jar")));
    }

    @Test
    public void test_list_rejectsAnUnknownTarget() {
        assertEquals(2, run("list", "widgets"));
        assertTrue(err().contains("widgets"), err());
    }

    @Test
    public void test_engineUrl_prefersTheOptionThenTheEnvironment() {
        assertEquals("http://es:9200", FessSetup.engineUrl(Map.of("url", "http://es:9200")));
        assertEquals("http://es:9200", FessSetup.engineUrl(Map.of("url", "http://es:9200/")), "a trailing slash would double up");
        // With neither option nor environment variable, the default matches the shipped config.
        if (System.getenv("SEARCH_ENGINE_HTTP_URL") == null) {
            assertEquals("http://localhost:9200", FessSetup.engineUrl(Map.of()));
        }
    }

    @Test
    public void test_artifactIdOf_dropsTheGroup() {
        assertEquals("opensearch-analysis-fess", FessSetup.artifactIdOf("org.codelibs.opensearch:opensearch-analysis-fess"));
        assertEquals("already-bare", FessSetup.artifactIdOf("already-bare"));
    }

    @Test
    public void test_listInstalled_onAnEmptyDirectory() {
        assertEquals(0, run("list", "installed", "--dest", tempDir.toString()));
        assertTrue(out().contains("No plugins are installed"), out());
    }

    @Test
    public void test_listInstalled_namesEachPluginOnce() throws Exception {
        java.nio.file.Files.writeString(tempDir.resolve("fess-ds-git-15.9.0.jar"), "x");
        java.nio.file.Files.writeString(tempDir.resolve("fess-script-groovy-15.9.0.jar"), "x");

        assertEquals(0, run("list", "installed", "--dest", tempDir.toString()));
        assertTrue(out().contains("fess-ds-git  15.9.0"), out());
        assertTrue(out().contains("fess-script-groovy  15.9.0"), out());
    }

    @Test
    public void test_upgrade_withoutTarget_printsUsage() {
        assertEquals(2, run("upgrade"));
        assertTrue(err().contains("Usage:"), err());
    }

    @Test
    public void test_upgrade_withNothingInstalled_saysSo() {
        assertEquals(0, run("upgrade", "plugins", "--dest", tempDir.toString()));
        assertTrue(out().contains("No plugins are installed"), out());
    }

    @Test
    public void test_upgrade_aPluginThatDoesNotResolveDoesNotStopTheOthers() throws Exception {
        java.nio.file.Files.writeString(tempDir.resolve("fess-ds-acme-1.0.0.jar"), "x");
        java.nio.file.Files.writeString(tempDir.resolve("fess-ds-zeta-2.0.0.jar"), "x");

        assertEquals(1, run("upgrade", "plugins", "--repository", tempDir.toUri().toString(), "--dest", tempDir.toString()));
        assertTrue(err().contains("could not upgrade fess-ds-acme from 1.0.0"), err());
        assertTrue(err().contains("could not upgrade fess-ds-zeta from 2.0.0"), err());
        assertTrue(err().contains("Not upgraded: fess-ds-acme, fess-ds-zeta"), err());
    }

    @Test
    public void test_sizes_useTheUnitThatSuitsTheTotal() {
        assertEquals("512/1024 MiB", FessSetup.sizes(512L << 20, 1024L << 20));
        assertEquals("4/9 KiB", FessSetup.sizes(4096L, 9728L));
        assertEquals("100/512 B", FessSetup.sizes(100L, 512L));
    }

    @Test
    public void test_size_picksTheLargestUnitThatDoesNotRoundToZero() {
        assertEquals("2 MiB", FessSetup.size(2L << 20));
        assertEquals("3 KiB", FessSetup.size(3072L));
        assertEquals("7 B", FessSetup.size(7L));
    }

    @Test
    public void test_positionals_skipOptionsAndTheirValues() {
        assertEquals(java.util.List.of("fess-ds-git", "fess-ds-slack"), FessSetup
                .positionals(new String[] { "install", "plugin", "fess-ds-git", "--version", "15.9.0", "fess-ds-slack", "--force" }, 2));
    }

    @Test
    public void test_parsePluginSpec_takesTheVersionAfterTheColon() throws Exception {
        final FessSetup.PluginSpec spec = FessSetup.parsePluginSpec("fess-ds-git:15.9.0", null);
        assertEquals("fess-ds-git", spec.artifactId());
        assertEquals("15.9.0", spec.version());
    }

    @Test
    public void test_parsePluginSpec_fallsBackToTheOptionVersion() throws Exception {
        final FessSetup.PluginSpec spec = FessSetup.parsePluginSpec("fess-ds-git", "15.9.0");
        assertEquals("fess-ds-git", spec.artifactId());
        assertEquals("15.9.0", spec.version());
    }

    @Test
    public void test_parsePluginSpec_leavesTheVersionUnresolvedWhenNoneIsGiven() throws Exception {
        final FessSetup.PluginSpec spec = FessSetup.parsePluginSpec("fess-ds-git", null);
        assertEquals("fess-ds-git", spec.artifactId());
        assertNull(spec.version());
    }

    @Test
    public void test_parsePluginSpec_prefersTheColonOverTheOption() throws Exception {
        assertEquals("15.9.1", FessSetup.parsePluginSpec("fess-ds-git:15.9.1", "15.9.0").version());
    }

    @Test
    public void test_parsePluginSpec_rejectsAnEmptyName() {
        final SetupException e = assertThrows(SetupException.class, () -> FessSetup.parsePluginSpec(":15.9.0", null));
        assertTrue(e.getMessage().contains(":15.9.0"), e.getMessage());
    }

    @Test
    public void test_parsePluginSpec_rejectsAnEmptyVersion() {
        final SetupException e = assertThrows(SetupException.class, () -> FessSetup.parsePluginSpec("fess-ds-git:", null));
        assertTrue(e.getMessage().contains("fess-ds-git:"), e.getMessage());
    }

    @Test
    public void test_parsePluginSpec_rejectsAVersionThatCouldEscapeThePluginDirectory() {
        // The version becomes the jar's file name, which is resolved against the plugin
        // directory, so a separator in it would write outside that directory.
        assertThrows(SetupException.class, () -> FessSetup.parsePluginSpec("fess-ds-git:../../evil", null));
        assertThrows(SetupException.class, () -> FessSetup.parsePluginSpec("fess-ds-git", "../../evil"));
    }

    @Test
    public void test_parsePluginSpec_acceptsEveryPluginType() throws SetupException {
        for (final String name : new String[] { "fess-ds-git", "fess-ingest-langfilter", "fess-script-groovy", "fess-webapp-mcp",
                "fess-thumbnail-pdfbox", "fess-crawler-playwright", "fess-llm-ollama", "fess-storage-s3", "fess-sso-saml" }) {
            assertEquals(name, FessSetup.parsePluginSpec(name, null).artifactId());
            assertEquals("15.9.0", FessSetup.parsePluginSpec(name + ":15.9.0", null).version());
        }
    }

    @Test
    public void test_parsePluginSpec_rejectsWhatFessDoesNotLoadAsAPlugin() {
        for (final String name : new String[] { "fess-theme-simple", "fess-theme-simple:15.8.0", "fess", "fess:15.9.0", "fess-parent",
                "fess-crawler", "fess-crawler-lasta", "fess-crawler-opensearch", "fess-suggest", "fess-ds", "fess-dsx-git", "opensearch",
                "commons-io" }) {
            final SetupException e = assertThrows(SetupException.class, () -> FessSetup.parsePluginSpec(name, null), name);
            final String artifactId = name.contains(":") ? name.substring(0, name.indexOf(':')) : name;
            assertTrue(e.getMessage().startsWith(artifactId + " is not a plugin Fess loads"), e.getMessage());
            assertTrue(e.getMessage().contains("fess-ds-*"), e.getMessage());
            assertTrue(e.getMessage().contains("fess-sso-*"), e.getMessage());
            assertTrue(e.getMessage().contains("fess-setup install theme"), e.getMessage());
        }
    }

    @Test
    public void test_installPlugin_refusesANonPluginBeforeDownloadingAnything() {
        // The first name is valid, so an install that checked names one by one would download it
        // before reaching the second; nothing may be written to the plugin directory.
        for (final String rejected : new String[] { "fess-theme-simple:15.8.0", "fess-parent", "fess-crawler-lasta" }) {
            out.reset();
            err.reset();
            assertEquals(2, run("install", "plugin", "fess-ds-git:15.9.0", rejected, "--dest", tempDir.toString()));
            final String[] lines = err().strip().split("\\R");
            assertEquals(1, lines.length, err());
            assertTrue(lines[0].startsWith("error: " + rejected.split(":")[0] + " is not a plugin Fess loads"), err());
            assertTrue(lines[0].contains("fess-setup install theme"), err());
            assertEquals("", out());
            assertEquals(0, tempDir.toFile().list().length);
        }
    }

    @Test
    public void test_installPlugin_reportsAMalformedSpecAsAUsageError() {
        assertEquals(2, run("install", "plugin", "fess-ds-git:"));
        assertTrue(err().contains("fess-ds-git:"), err());
    }

    @Test
    public void test_fessVersion_isEmptyWithoutAManifest() {
        // Under test the class comes from target/classes, which has no manifest. The install
        // path then reports that --version is needed rather than guessing a plugin version.
        final SetupException e = assertThrows(SetupException.class, () -> FessPluginInstaller.productVersion(FessSetup.fessVersion()));
        assertTrue(e.getMessage().contains("--version"), e.getMessage());
    }

    @Test
    public void test_fessHome_comesFromTheLauncher() {
        final String original = System.getProperty("fess.home");
        try {
            System.setProperty("fess.home", "/opt/fess");
            assertEquals("/opt/fess", FessSetup.fessHome());
        } finally {
            if (original == null) {
                System.clearProperty("fess.home");
            } else {
                System.setProperty("fess.home", original);
            }
        }
    }

    @Test
    public void test_fessHome_fallsBackToTheWorkingDirectory() {
        final String original = System.getProperty("fess.home");
        try {
            System.clearProperty("fess.home");
            final String home = FessSetup.fessHome();
            assertNotNull(home);
            assertTrue(Path.of(home).isAbsolute(), home);
        } finally {
            if (original != null) {
                System.setProperty("fess.home", original);
            }
        }
    }

    @Test
    public void test_destinationsAreRelativeToFessHome() throws Exception {
        final Map<String, ComponentDefinition> defs = FessSetup.loadDefinitions();
        for (final String name : new String[] { "opensearch", "nodejs" }) {
            final String dest = defs.get(name).resolve("dest", Map.of("fess.home", "/opt/fess"));
            assertTrue(dest.startsWith("/opt/fess/"), name + " -> " + dest);
        }
    }

    @Test
    public void test_loadDefinitions_pluginSnapshotRepository() throws Exception {
        final ComponentDefinition plugin = FessSetup.loadDefinitions().get("plugin");
        final String snapshot = plugin.get("snapshot.repository");
        assertNotNull(snapshot, "a development build installs plugins from the snapshot repository");
        assertTrue(snapshot.startsWith("https://"), snapshot);
        assertTrue(snapshot.contains("snapshot"), snapshot);
    }

    @Test
    public void test_loadDefinitions_pluginGithub() throws Exception {
        final ComponentDefinition plugin = FessSetup.loadDefinitions().get("plugin");
        final String github = plugin.get("github");
        assertNotNull(github, "a release is downloaded from the plugin's GitHub release");
        assertTrue(github.startsWith("https://github.com/"), github);
    }

    @Test
    public void test_pluginSources_comeFromTheDefinition() throws Exception {
        final ComponentDefinition plugin = FessSetup.loadDefinitions().get("plugin");
        final PluginSources sources = FessSetup.pluginSources(plugin, Map.<String, String> of());
        assertEquals(plugin.get("repository"), sources.release());
        assertEquals(plugin.get("snapshot.repository"), sources.snapshot());
        assertEquals(plugin.get("github"), sources.github());
    }

    @Test
    public void test_pluginSources_repositoryOptionReplacesEverySource() throws Exception {
        final ComponentDefinition plugin = FessSetup.loadDefinitions().get("plugin");
        final PluginSources sources = FessSetup.pluginSources(plugin, Map.of("repository", "https://example.org/m2"));
        assertEquals("https://example.org/m2", sources.release());
        assertEquals("https://example.org/m2", sources.snapshot(), "--repository names where every jar comes from");
        assertFalse(sources.hasGithub(), "--repository must not be quietly ignored in favour of github.com");
    }
}
