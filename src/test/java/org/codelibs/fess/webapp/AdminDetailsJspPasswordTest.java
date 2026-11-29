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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Guards the details pages of the admin screens against writing a password into the page.
 *
 * <p>A details page is open to the view role of its screen, and the form of the web and file
 * authentication details pages carries the decrypted password, so a form field for it would put the
 * password in the HTML for a user who may only view the setting. The buttons of a details page do not need
 * it: edit and delete load the setting again by its id. A JSP is not compiled by the build and no unit test
 * renders it, so the pages are checked as text.</p>
 */
public class AdminDetailsJspPasswordTest {

    private static final Path VIEW_DIR = Paths.get("src/main/webapp/WEB-INF/view/admin");

    private static final Pattern PASSWORD_PROPERTY = Pattern.compile("property\\s*=\\s*\"password\"");

    private static String read(final Path jsp) throws Exception {
        return new String(Files.readAllBytes(jsp), StandardCharsets.UTF_8);
    }

    @Test
    public void test_detailsPagesHaveNoPasswordField() throws Exception {
        final List<Path> pages;
        try (Stream<Path> stream = Files.walk(VIEW_DIR)) {
            pages = stream.filter(p -> p.getFileName().toString().endsWith("_details.jsp")).toList();
        }
        assertTrue(pages.size() > 2, "no details page found under " + VIEW_DIR);
        for (final Path page : pages) {
            assertFalse(PASSWORD_PROPERTY.matcher(read(page)).find(), page + " must not write the password into the page");
        }
    }

    @Test
    public void test_authenticationDetailsPagesStillShowThatAPasswordIsSet() throws Exception {
        for (final String jsp : new String[] { "webauth/admin_webauth_details.jsp", "fileauth/admin_fileauth_details.jsp" }) {
            assertTrue(read(VIEW_DIR.resolve(jsp)).contains("<c:if test=\"${password!=''}\">******</c:if>"), jsp);
        }
    }
}
