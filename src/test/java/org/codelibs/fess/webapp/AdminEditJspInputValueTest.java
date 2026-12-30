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

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * Guards the edit pages of users and groups against plain HTML inputs that drop the stored value.
 *
 * <p>The {@code la:} form tags fill in the value of the form by themselves, a plain {@code <input>} does not.
 * One without a {@code value} is shown empty, and saving the page then replaces the stored value with an empty
 * one. A JSP is not compiled by the build and no unit test renders it, so the pages are checked as text.</p>
 */
public class AdminEditJspInputValueTest {

    private static final Path VIEW_DIR = Paths.get("src/main/webapp/WEB-INF/view/admin");

    private static final Pattern INPUT_TAG = Pattern.compile("<input\\s(?:\\$\\{[^}]*\\}|[^>])*>");

    private static final Pattern NAME = Pattern.compile("\\sname\\s*=\\s*\"([^\"]+)\"");

    private static String read(final String jsp) throws Exception {
        return new String(Files.readAllBytes(VIEW_DIR.resolve(jsp)), StandardCharsets.UTF_8);
    }

    private static void assertInputsKeepValues(final String jsp, final String... names) throws Exception {
        final String source = read(jsp);
        final Matcher matcher = INPUT_TAG.matcher(source);
        int count = 0;
        while (matcher.find()) {
            final Matcher name = NAME.matcher(matcher.group());
            if (name.find()) {
                assertTrue(matcher.group().contains("value=\"${f:h(" + name.group(1) + ")}\""),
                        jsp + " must show the stored value of " + name.group(1));
                count++;
            }
        }
        assertTrue(count >= names.length, "input not found in " + jsp);
        for (final String name : names) {
            assertTrue(source.contains("name=\"" + name + "\""), name + " not found in " + jsp);
        }
    }

    @Test
    public void test_groupEditKeepsNumberAttributes() throws Exception {
        assertInputsKeepValues("group/admin_group_edit.jsp", "attributes.gidNumber");
    }

    @Test
    public void test_userEditKeepsNumberAttributes() throws Exception {
        assertInputsKeepValues("user/admin_user_edit.jsp", "attributes.uidNumber", "attributes.gidNumber");
    }
}
