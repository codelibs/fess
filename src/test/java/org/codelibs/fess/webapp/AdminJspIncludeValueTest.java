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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * A page hands values to a JSP it includes as request attributes, not as include parameters.
 *
 * <p>A JSP is not compiled by the build and a missing value only shows up on screen, for example as a
 * menu with nothing selected, so this also checks that each include is preceded by the values the
 * included page reads.</p>
 */
public class AdminJspIncludeValueTest {

    private static final Path WEBAPP = Paths.get("src/main/webapp");

    @Test
    public void test_noJspPassesAnIncludeParameter() throws Exception {
        final List<String> offenders = new ArrayList<>();
        for (final Map.Entry<Path, String> jsp : readJsps().entrySet()) {
            if (jsp.getValue().contains("<jsp:param")) {
                offenders.add(jsp.getKey().toString());
            }
        }
        assertEquals(List.of(), offenders, "JSPs that pass a value with jsp:param");
    }

    @Test
    public void test_sidebarIncludesSetTheSelectedMenu() throws Exception {
        assertValuesSetBeforeInclude("/WEB-INF/view/common/admin/sidebar.jsp", 100, "menuCategoryType", "menuType");
    }

    @Test
    public void test_csvLinkIncludesSetTheItem() throws Exception {
        assertValuesSetBeforeInclude("/WEB-INF/view/admin/searchlog/admin_searchlog_csvlink.jsp", 10, "item");
    }

    @Test
    public void test_includedPagesReadTheRequestScope() throws Exception {
        final Map<String, String> readers =
                Map.of("WEB-INF/view/common/admin/sidebar.jsp", "requestScope.menuType", "WEB-INF/view/common/admin/crud/breadcrumb.jsp",
                        "requestScope.menuCategoryType", "WEB-INF/view/admin/searchlog/admin_searchlog_tabs.jsp", "requestScope.tab",
                        "WEB-INF/view/admin/searchlog/admin_searchlog_csvlink.jsp", "requestScope.item");
        for (final Map.Entry<String, String> reader : readers.entrySet()) {
            final String source = new String(Files.readAllBytes(WEBAPP.resolve(reader.getKey())), StandardCharsets.UTF_8);
            assertTrue(source.contains(reader.getValue()), reader.getKey() + " does not read " + reader.getValue());
            assertFalse(source.matches("(?s).*\\bparam\\.(menuType|menuCategoryType|tab|item)\\b.*"),
                    reader.getKey() + " reads an include value from param");
        }
    }

    private void assertValuesSetBeforeInclude(final String page, final int minimumIncludes, final String... names) throws IOException {
        final StringBuilder expected = new StringBuilder();
        for (final String name : names) {
            expected.append("<c:set var=\"").append(name).append("\" value=\"[^\"]*\" scope=\"request\"\\s*/>\\s*");
        }
        final Pattern withValues = Pattern.compile(expected + "<jsp:include page=\"" + Pattern.quote(page) + "\"");
        final Pattern include = Pattern.compile("<jsp:include page=\"" + Pattern.quote(page) + "\"");
        int includes = 0;
        final List<String> offenders = new ArrayList<>();
        for (final Map.Entry<Path, String> jsp : readJsps().entrySet()) {
            final int found = count(include.matcher(jsp.getValue()));
            includes += found;
            if (found != count(withValues.matcher(jsp.getValue()))) {
                offenders.add(jsp.getKey().toString());
            }
        }
        // a lower bound, so a broken pattern cannot pass vacuously
        assertTrue(includes >= minimumIncludes, includes + " includes of " + page + " found");
        assertEquals(List.of(), offenders, "includes of " + page + " without " + String.join(", ", names));
    }

    private static int count(final Matcher matcher) {
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static Map<Path, String> readJsps() throws IOException {
        final List<Path> paths;
        try (Stream<Path> files = Files.walk(WEBAPP)) {
            paths = files.filter(path -> path.toString().endsWith(".jsp")).sorted().toList();
        }
        final Map<Path, String> jsps = new LinkedHashMap<>();
        for (final Path path : paths) {
            jsps.put(path, new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
        }
        return jsps;
    }
}
