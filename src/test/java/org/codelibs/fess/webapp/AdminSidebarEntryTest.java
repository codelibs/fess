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
package org.codelibs.fess.webapp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Guards the administration sidebar against entries for screens that no longer exist.
 *
 * <p>A JSP is not compiled by the build, so a menu item that still points at a removed
 * action is only noticed when an administrator clicks it. Every {@code /admin/<name>/}
 * link and every {@code admin-<name>-view} permission in the sidebar must name the action
 * class {@code org.codelibs.fess.app.web.admin.<name>.Admin<Name>Action}.</p>
 */
public class AdminSidebarEntryTest {

    private static final Path SIDEBAR_JSP = Paths.get("src/main/webapp/WEB-INF/view/common/admin/sidebar.jsp");

    /** Matches {@code fe:url('/admin/<name>/')}. */
    private static final Pattern LINK_PATTERN = Pattern.compile("fe:url\\('/admin/([a-z]+)/'\\)");

    /** Matches {@code fe:permission('admin-<name>-view')}. */
    private static final Pattern PERMISSION_PATTERN = Pattern.compile("fe:permission\\('admin-([a-z]+)-view'\\)");

    /** Lower bound on the names found, so a broken pattern cannot pass vacuously. */
    private static final int MINIMUM_EXPECTED_NAMES = 30;

    @Test
    public void test_everyLinkNamesAnExistingAction() throws Exception {
        assertEveryNameHasAnAction(LINK_PATTERN);
    }

    @Test
    public void test_everyPermissionNamesAnExistingAction() throws Exception {
        assertEveryNameHasAnAction(PERMISSION_PATTERN);
    }

    /**
     * The dictionary item and its share of the system category condition must both hide behind
     * {@code fesenPluginless}, or a role that holds only the dictionary permission gets a system
     * category with nothing in it.
     */
    @Test
    public void test_dictionaryEntryIsHiddenWithoutThePlugins() throws Exception {
        final String source = new String(Files.readAllBytes(SIDEBAR_JSP), StandardCharsets.UTF_8);
        final Matcher all = Pattern.compile(Pattern.quote("fe:permission('admin-dict-view')")).matcher(source);
        final Matcher guarded = Pattern.compile(Pattern.quote("fe:permission('admin-dict-view') and not fesenPluginless")).matcher(source);
        int allCount = 0;
        while (all.find()) {
            allCount++;
        }
        int guardedCount = 0;
        while (guarded.find()) {
            guardedCount++;
        }
        assertEquals(2, allCount, "the category condition and the item");
        assertEquals(allCount, guardedCount);
    }

    /**
     * {@code fesenType} is the canonical type (cloud is reported as vanilla), so a page that compares
     * it with a type name hides nothing for the other plugin-less types. Pages use the
     * {@code fesenPluginless} flag instead.
     */
    @Test
    public void test_noJspComparesTheSearchEngineTypeWithAPluginlessTypeName() throws Exception {
        final List<Path> jsps;
        try (Stream<Path> files = Files.walk(Paths.get("src/main/webapp/WEB-INF"))) {
            jsps = files.filter(path -> path.toString().endsWith(".jsp")).toList();
        }
        assertTrue(jsps.size() > 100, "only " + jsps.size() + " JSPs found, the walk is broken");
        // either quote, and anywhere in the file: a condition can be broken over several lines
        final Pattern typeName = Pattern.compile("[\"'](cloud|aws|vanilla)[\"']");
        final List<String> offenders = new ArrayList<>();
        for (final Path jsp : jsps) {
            final String source = new String(Files.readAllBytes(jsp), StandardCharsets.UTF_8);
            if (source.contains("fesenType")) {
                final Matcher matcher = typeName.matcher(source);
                while (matcher.find()) {
                    offenders.add(jsp + ": " + matcher.group());
                }
            }
        }
        assertEquals(List.of(), offenders, "JSP conditions that compare fesenType with a plugin-less type name");
    }

    /**
     * The logo can be replaced by a page that includes the sidebar. It hands the brand name and the
     * image path over as request attributes, and both are escaped where they are written.
     */
    @Test
    public void test_logoOverrideIsReadFromTheRequestScope() throws Exception {
        final String source = new String(Files.readAllBytes(SIDEBAR_JSP), StandardCharsets.UTF_8);
        assertFalse(Pattern.compile("\\bparam(Values)?(\\.|\\[['\"])(brandName|logoPath)").matcher(source).find());
        assertTrue(source.contains("src=\"${f:h(fe:url(requestScope.logoPath))}\""));
        assertTrue(source.contains("alt=\"${f:h(requestScope.brandName)}\""));
    }

    private void assertEveryNameHasAnAction(final Pattern pattern) throws Exception {
        final String source = new String(Files.readAllBytes(SIDEBAR_JSP), StandardCharsets.UTF_8);
        final Set<String> names = new TreeSet<>();
        final Matcher matcher = pattern.matcher(source);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        assertTrue(names.size() >= MINIMUM_EXPECTED_NAMES,
                names.size() + " names found in " + SIDEBAR_JSP + ", expected at least " + MINIMUM_EXPECTED_NAMES);
        final List<String> missing = new ArrayList<>();
        for (final String name : names) {
            final String className = "org.codelibs.fess.app.web.admin." + name + ".Admin" + name.substring(0, 1).toUpperCase(Locale.ROOT)
                    + name.substring(1) + "Action";
            try {
                Class.forName(className, false, getClass().getClassLoader());
            } catch (final ClassNotFoundException e) {
                missing.add(name + " -> " + className);
            }
        }
        assertEquals(List.of(), missing, "sidebar entries whose action class does not exist");
    }
}
