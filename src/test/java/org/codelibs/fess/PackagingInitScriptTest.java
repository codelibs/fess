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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * The System V init scripts of the packages source the environment file and pass on only the variables that they export, so
 * every variable that the shipped environment file sets has to be exported by both of them.
 * The build also filters the package files, so a shell variable in them must not look like a placeholder.
 */
public class PackagingInitScriptTest {

    private static final Pattern ASSIGNMENT = Pattern.compile("^([A-Z][A-Z0-9_]*)=");

    /** A placeholder that the build is not meant to replace: it would, if a property of that name is set where it runs. */
    private static final Pattern UNINTENDED_PLACEHOLDER = Pattern.compile("\\$\\{(?!packaging\\.|project\\.)[^}]*\\}");

    /** Variables that the installation guide tells to set in the environment file, though the shipped file does not set them. */
    private static final List<String> DOCUMENTED_VARIABLES = List.of("FESS_HEAP_NEWSIZE", "FESS_LOG_LEVEL", "FESS_USE_IPV4",
            "FESS_SESSION_STORE", "FESS_USE_GC_LOGGING", "FESS_PROXY_HOST", "FESS_PROXY_PORT", "FESS_NON_PROXY_HOSTS");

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
