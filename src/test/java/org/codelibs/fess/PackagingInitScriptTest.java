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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * The System V init scripts of the packages source the environment file and pass on only the variables that they export, so
 * every variable that the shipped environment file sets has to be exported by both of them.
 * The build also filters the package files, so a shell variable in them must not look like a placeholder.
 * The stop tests run the scripts with stubs in place of the commands and functions of the distribution.
 */
public class PackagingInitScriptTest {

    private static final Pattern ASSIGNMENT = Pattern.compile("^([A-Z][A-Z0-9_]*)=");

    /** A placeholder that the build is not meant to replace: it would, if a property of that name is set where it runs. */
    private static final Pattern UNINTENDED_PLACEHOLDER = Pattern.compile("\\$\\{(?!packaging\\.|project\\.)[^}]*\\}");

    /** Variables that the installation guide tells to set in the environment file, though the shipped file does not set them. */
    private static final List<String> DOCUMENTED_VARIABLES = List.of("FESS_HEAP_NEWSIZE", "FESS_LOG_LEVEL", "FESS_USE_IPV4",
            "FESS_SESSION_STORE", "FESS_USE_GC_LOGGING", "FESS_PROXY_HOST", "FESS_PROXY_PORT", "FESS_NON_PROXY_HOSTS");

    @TempDir
    Path dir;

    @Test
    public void test_debInitScriptExportsTheVariablesOfTheEnvFile() throws IOException {
        assertExported(Path.of("src/packaging/deb/init.d/fess"));
    }

    @Test
    public void test_rpmInitScriptExportsTheVariablesOfTheEnvFile() throws IOException {
        assertExported(Path.of("src/packaging/rpm/init.d/fess"));
    }

    @Test
    public void test_packageFilesWriteShellVariablesWithoutBraces() throws IOException {
        final List<Path> files;
        try (Stream<Path> paths = Files.walk(Path.of("src/packaging"))) {
            // packaging.properties are the filters themselves
            files = paths.filter(Files::isRegularFile).filter(path -> !path.endsWith("packaging.properties")).toList();
        }
        assertFalse(files.isEmpty());
        for (final Path file : files) {
            // the pattern is ASCII, and ISO-8859-1 does not fail on a stray binary file such as .DS_Store
            final Matcher matcher = UNINTENDED_PLACEHOLDER.matcher(Files.readString(file, StandardCharsets.ISO_8859_1));
            assertFalse(matcher.find(), () -> file + " contains " + matcher.group());
        }
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    public void test_debStopFailsWhenTheProcessSurvives() throws Exception {
        // --stop returns 1 when it cannot send the signal, and --status still finds the process
        final Path script = prepareDebScript("case \"$1\" in --stop) exit 1 ;; --status) exit 0 ;; esac");

        assertEquals(1, run(script, "stop"));
        assertTrue(Files.exists(dir.resolve("fess.pid")));
        assertEquals(1, run(script, "restart"));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    public void test_debStopRemovesTheStalePidFile() throws Exception {
        final Path script = prepareDebScript("case \"$1\" in --stop) exit 1 ;; --status) exit 1 ;; esac");

        assertEquals(0, run(script, "stop"));
        assertFalse(Files.exists(dir.resolve("fess.pid")));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    public void test_rpmStopKeepsThePidFileWhenTheProcessCannotBeSignalled() throws Exception {
        final Path script = prepareRpmScript("fess");

        assertEquals(1, run(script, "stop"));
        assertTrue(Files.exists(dir.resolve("fess.pid")));
        assertFalse(Files.exists(dir.resolve("killproc.log")));
        assertEquals(1, run(script, "restart"));
        assertFalse(Files.exists(dir.resolve("daemon.log")));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    public void test_rpmRestartStartsWhenKillprocHasRemovedThePidFile() throws Exception {
        final Path script = prepareRpmScript("fess");
        // signals can be sent, and killproc drops the PID file although it reports a failure
        Files.writeString(dir.resolve("functions"), "kill() { return 0; }\nkillproc() { rm -f \"$2\"; return 1; }\n",
                StandardOpenOption.APPEND);

        assertEquals(0, run(script, "restart"));
        assertTrue(Files.exists(dir.resolve("daemon.log")));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    public void test_rpmStopLeavesAZombieToKillproc() throws Exception {
        final Path script = prepareRpmScript("fess");
        writeProcessState("Z (zombie)");

        assertEquals(0, run(script, "stop"));
        assertTrue(Files.exists(dir.resolve("killproc.log")));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    public void test_debStopRemovesThePidFileOfAZombie() throws Exception {
        final Path script = prepareDebScript("case \"$1\" in --stop) exit 1 ;; --status) exit 0 ;; esac");
        writeProcessState("Z (zombie)");

        assertEquals(0, run(script, "stop"));
        assertFalse(Files.exists(dir.resolve("fess.pid")));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    public void test_rpmStopLeavesTheProcessOfAnotherUserToKillproc() throws Exception {
        // a stale PID file whose PID is now used by another user
        final Path script = prepareRpmScript("root");

        assertEquals(0, run(script, "stop"));
        assertTrue(Files.exists(dir.resolve("killproc.log")));
    }

    private Path prepareDebScript(final String startStopDaemon) throws IOException {
        writeCommand("id", "echo 0");
        writeCommand("start-stop-daemon", startStopDaemon);
        writeCommand("fess", ":");
        Files.writeString(dir.resolve("functions"),
                "log_daemon_msg() { :; }\nlog_progress_msg() { :; }\nlog_failure_msg() { :; }\nlog_end_msg() { :; }\n");
        Files.writeString(dir.resolve("env"), "PID_DIR=" + dir + "\nFESS_HOME=" + dir + "\nFESS_USER=fess\n");
        return prepareScript(Path.of("src/packaging/deb/init.d/fess"),
                Map.of("PATH=/bin:/usr/bin:/sbin:/usr/sbin", "PATH=" + dir.resolve("bin") + ":/bin:/usr/bin", ". /lib/lsb/init-functions",
                        ". " + dir.resolve("functions"), "DEFAULT=/etc/default/$NAME", "DEFAULT=" + dir.resolve("env"), "\"/proc/",
                        "\"" + dir.resolve("proc") + "/"));
    }

    private Path prepareRpmScript(final String processOwner) throws IOException {
        writeCommand("stat", "echo " + processOwner);
        writeCommand("java", ":");
        writeCommand("fess", ":");
        // kill fails as it does without CAP_KILL
        Files.writeString(dir.resolve("functions"),
                "status() { return 0; }\nfailure() { :; }\nkill() { return 1; }\n" + "killproc() { echo \"$@\" > '"
                        + dir.resolve("killproc.log") + "'; }\n" //
                        + "daemon() { echo \"$@\" > '" + dir.resolve("daemon.log") + "'; }\n");
        Files.writeString(dir.resolve("env"), "PID_DIR=" + dir + "\nFESS_USER=fess\nFESS_HOME=" + dir + "\nJAVA_HOME=" + dir + "\n");
        return prepareScript(Path.of("src/packaging/rpm/init.d/fess"),
                Map.of("/etc/rc.d/init.d/functions", dir.resolve("functions").toString(), "${packaging.env.file}",
                        dir.resolve("env").toString(), "lockfile=/var/lock/subsys/$prog", "lockfile=" + dir.resolve("lock"), "\"/proc/",
                        "\"" + dir.resolve("proc") + "/"));
    }

    private Path prepareScript(final Path initScript, final Map<String, String> replacements) throws IOException {
        String script = Files.readString(initScript, StandardCharsets.UTF_8);
        for (final Map.Entry<String, String> entry : replacements.entrySet()) {
            assertTrue(script.contains(entry.getKey()), initScript + " does not contain " + entry.getKey());
            script = script.replace(entry.getKey(), entry.getValue());
        }
        // the remaining placeholders are not valid shell
        script = script.replaceAll("\\$\\{(packaging|project)\\.[^}]*\\}", "unused");
        Files.writeString(dir.resolve("fess.pid"), "1\n");
        writeProcessState("S (sleeping)");
        final Path prepared = Files.writeString(dir.resolve("init.sh"), script);
        // restart of the DEB script runs $0
        return Files.setPosixFilePermissions(prepared, PosixFilePermissions.fromString("rwxr-xr-x"));
    }

    private void writeProcessState(final String state) throws IOException {
        final Path process = Files.createDirectories(dir.resolve("proc/1"));
        Files.writeString(process.resolve("status"), "Name:\tjava\nState:\t" + state + "\n");
    }

    private void writeCommand(final String name, final String body) throws IOException {
        final Path command = Files.createDirectories(dir.resolve("bin")).resolve(name);
        Files.writeString(command, "#!/bin/sh\n" + body + "\n");
        Files.setPosixFilePermissions(command, PosixFilePermissions.fromString("rwxr-xr-x"));
    }

    private int run(final Path script, final String action) throws IOException, InterruptedException {
        final ProcessBuilder builder = new ProcessBuilder("/bin/sh", script.toString(), action).redirectErrorStream(true)
                .redirectOutput(dir.resolve("output.log").toFile());
        builder.environment().put("PATH", dir.resolve("bin") + ":/bin:/usr/bin");
        final Process process = builder.start();
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        return process.exitValue();
    }

    private void assertExported(final Path initScript) throws IOException {
        final List<String> script = Files.readAllLines(initScript, StandardCharsets.UTF_8);
        for (final String line : Files.readAllLines(Path.of("src/packaging/common/env/fess"), StandardCharsets.UTF_8)) {
            final Matcher matcher = ASSIGNMENT.matcher(line);
            if (matcher.find()) {
                final String name = matcher.group(1);
                assertTrue(script.contains("export " + name), initScript + " does not export " + name);
            }
        }
        for (final String name : DOCUMENTED_VARIABLES) {
            assertTrue(script.contains("export " + name), initScript + " does not export " + name);
        }
    }
}
