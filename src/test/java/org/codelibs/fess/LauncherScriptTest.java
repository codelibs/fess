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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * Runs bin/fess with a PATH that holds only the tools every image has. A bare Amazon Linux 2023 image, for
 * example, has no getopt, no hostname and no which.
 */
@DisabledOnOs(OS.WINDOWS)
public class LauncherScriptTest {

    private static final List<String> TOOLS = List.of("cat", "dirname", "expr", "grep", "ls", "sed", "uname");

    @TempDir
    Path home;

    private Path tools;

    private Path javaLog;

    @BeforeEach
    void setUp() throws IOException {
        Files.createDirectories(home.resolve("bin"));
        Files.copy(Path.of("src/main/assemblies/files/fess"), home.resolve("bin/fess"));
        Files.writeString(home.resolve("include.sh"), "FESS_CLASSPATH=\"$FESS_HOME/lib/classes\"\n");
        Files.createDirectories(home.resolve("app/WEB-INF"));
        Files.writeString(home.resolve("app/WEB-INF/project.properties"), "fess.version=1.2.3\n");

        tools = Files.createDirectory(home.resolve("tools"));
        for (final String name : TOOLS) {
            final Path source = Files.exists(Path.of("/bin", name)) ? Path.of("/bin", name) : Path.of("/usr/bin", name);
            Files.createSymbolicLink(tools.resolve(name), source);
        }

        javaLog = home.resolve("java.log");
        final Path java = tools.resolve("java");
        Files.writeString(java, "#!/bin/sh\n{ printf '%s\\n' \"$@\"; printf 'HOSTNAME=%s\\n' \"$HOSTNAME\"; } > '" + javaLog + "'\n");
        Files.setPosixFilePermissions(java, PosixFilePermissions.fromString("rwxr-xr-x"));
    }

    @Test
    public void test_help() throws Exception {
        final Result result = launch("--help");

        assertEquals(0, result.status, result.output);
        assertTrue(result.output.startsWith("Usage:"), result.output);
    }

    @Test
    public void test_version() throws Exception {
        final Result result = launch("-v");

        assertEquals(0, result.status, result.output);
        assertEquals("1.2.3", result.output.trim());
    }

    @Test
    public void test_options() throws Exception {
        final String pidFile = home.resolve("fess.pid").toString();

        final Result result = launch("-p", pidFile, "-Dfoo=bar", "-D", "baz=1", "-Xmx64m", "--one=1", "--two", "2");

        assertEquals(0, result.status, result.output);
        assertEquals("", result.output);
        final List<String> args = Files.readAllLines(javaLog);
        for (final String expected : Arrays.asList("-Dfess.pidfile=" + pidFile, "-Dfoo=bar", "-Dbaz=1", "-Xmx64m", "-Dfess.one=1",
                "-Dfess.two=2", "org.codelibs.fess.FessBoot")) {
            assertTrue(args.contains(expected), expected + " is not in " + args);
        }
        final String hostname = args.stream().filter(s -> s.startsWith("HOSTNAME=")).findFirst().get().substring("HOSTNAME=".length());
        assertTrue(!hostname.isEmpty() && hostname.indexOf('.') < 0, hostname);
    }

    @Test
    public void test_unknownOptionIsReportedAndIgnored() throws Exception {
        final Result result = launch("-z", "-v");

        assertEquals(0, result.status, result.output);
        assertTrue(result.output.contains("z"), result.output);
        assertTrue(result.output.trim().endsWith("1.2.3"), result.output);
    }

    @Test
    public void test_pathsWithSpaces() throws Exception {
        final Path installDir = Files.createDirectories(home.resolve("My Apps"));
        Files.createDirectories(installDir.resolve("bin"));
        Files.copy(Path.of("src/main/assemblies/files/fess"), installDir.resolve("bin/fess"));
        Files.copy(Path.of("src/main/assemblies/files/fess.in.sh"), installDir.resolve("bin/fess.in.sh"));
        final Map<String, String> env = Map.of("FESS_INCLUDE", installDir.resolve("bin/fess.in.sh").toString(), //
                "FESS_LOG_PATH", "/a b/log", "FESS_TEMP_PATH", "/a b/temp", "FESS_CONF_PATH", "/a b/conf", //
                "FESS_VAR_PATH", "/a b/var", "FESS_DICTIONARY_PATH", "/a b/dictionary/", "FESS_USE_GC_LOGGING", "true", //
                "FESS_JAVA_OPTS", "-Done=1 -Dtwo=2");

        final Result result = run(installDir.resolve("bin/fess"), env);

        assertEquals(0, result.status, result.output);
        assertEquals("", result.output);
        final List<String> args = Files.readAllLines(javaLog);
        for (final String expected : Arrays.asList("-Done=1", "-Dtwo=2", "-Dfess.log.path=/a b/log", "-Dfess.temp.path=/a b/temp",
                "-Dfess.conf.path=/a b/conf", "-Dfess.var.path=/a b/var", "-Dfess.dictionary.path=/a b/dictionary/",
                "-Xlog:gc*,gc+age=trace,safepoint:file=/a b/log/gc-fess.log:utctime,pid,tags:filecount=5,filesize=64m",
                "org.codelibs.fess.FessBoot")) {
            assertTrue(args.contains(expected), expected + " is not in " + args);
        }
        for (final String prefix : Arrays.asList("-Dfess.home=", "-Dfess.webapp.path=")) {
            assertTrue(args.stream().anyMatch(s -> s.startsWith(prefix) && s.contains("/My Apps")), prefix + " " + args);
        }
    }

    @Test
    public void test_batFilePathsAreQuoted() throws IOException {
        for (final String line : Files.readAllLines(Path.of("src/main/assemblies/files/fess.in.bat"))) {
            final int pos = line.indexOf("%FESS_HOME%");
            if (pos >= 0 && line.contains("set FESS_JAVA_OPTS=") && !line.startsWith("REM")) {
                assertTrue(line.substring(0, pos).chars().filter(c -> c == '"').count() % 2 == 1, line);
            }
        }
    }

    @Test
    public void test_serviceBatKeepsSpacesOfPaths() throws IOException {
        final String content = Files.readString(Path.of("src/main/assemblies/files/service.bat"));

        // replacing every space with the separator of the options would cut a path into pieces
        assertFalse(content.contains("%FESS_JAVA_OPTS: =;%"), content);
        assertTrue(content.contains("--JvmOptions \"%JVM_OPTS%\""), content);
        // an option after FESS_JAVA_OPTS keeps its trailing space or backslash out of the quoted list's end
        assertTrue(content.contains("%FESS_JAVA_OPTS:\"=% -Dfess\""), content);
    }

    private Result launch(final String... args) throws IOException, InterruptedException {
        return run(home.resolve("bin/fess"), Map.of("FESS_INCLUDE", home.resolve("include.sh").toString()), args);
    }

    private Result run(final Path launcher, final Map<String, String> variables, final String... args)
            throws IOException, InterruptedException {
        final List<String> command = new ArrayList<>(List.of("/bin/sh", launcher.toString()));
        command.addAll(Arrays.asList(args));
        final File output = home.resolve("output.log").toFile();
        final ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(output);
        final Map<String, String> env = builder.environment();
        env.clear();
        env.put("PATH", tools.toString());
        env.putAll(variables);
        // no JDK there, so that java is looked up on PATH. Unset, the launcher would take /bin/java
        env.put("JAVA_HOME", home.resolve("no-jdk").toString());
        final Process process = builder.start();
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        return new Result(process.exitValue(), Files.readString(output.toPath(), StandardCharsets.UTF_8));
    }

    private record Result(int status, String output) {
    }
}
