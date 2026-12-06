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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.codelibs.fess.annotation.Secured;
import org.codelibs.fess.app.web.admin.accesstoken.AdminAccesstokenAction;
import org.codelibs.fess.app.web.admin.accesstoken.CreateForm;
import org.codelibs.fess.app.web.admin.accesstoken.EditForm;
import org.junit.jupiter.api.Test;

/**
 * Guards the access token screens so that the token reaches the page only for a user who may edit
 * the access tokens.
 *
 * <p>The details page is open to the view role ({@code admin-accesstoken-view}). The token is
 * masked on the screen, but the mask is filled from {@code data-secret}, so the value would be in
 * the HTML of anybody who can open the page. The row with the token and its Show and Copy buttons
 * must therefore stay inside a {@code <c:if test="${editable}">} block. The edit page is rendered
 * only by actions that need the edit role, so it needs no guard.</p>
 */
public class AdminAccessTokenJspGuardTest {

    private static final String GUARD = "<c:if test=\"${editable}\">";

    private static final String VIEW_DIR = "src/main/webapp/WEB-INF/view/admin/";

    private static final String[] TOKEN_MARKERS = { "data-secret=", "${f:h(token)}", "data-toggle=\"secret\"",
            "data-toggle=\"copy-secret\"", "key=\"labels.access_token_token\"" };

    private static String read(final String jsp) throws Exception {
        return new String(Files.readAllBytes(Paths.get(VIEW_DIR + jsp)), StandardCharsets.UTF_8);
    }

    /** The text between each {@link #GUARD} and its closing tag, nested {@code c:if} elements included. */
    private static List<String> guardedBlocks(final String source) {
        final List<String> blocks = new ArrayList<>();
        int from = 0;
        while (true) {
            final int start = source.indexOf(GUARD, from);
            if (start < 0) {
                return blocks;
            }
            int depth = 1;
            int i = start + GUARD.length();
            while (depth > 0) {
                final int open = source.indexOf("<c:if", i);
                final int close = source.indexOf("</c:if>", i);
                assertTrue(close >= 0, "unclosed " + GUARD);
                if (open >= 0 && open < close) {
                    depth++;
                    i = open + "<c:if".length();
                } else {
                    depth--;
                    i = close + "</c:if>".length();
                }
            }
            blocks.add(source.substring(start + GUARD.length(), i - "</c:if>".length()));
            from = i;
        }
    }

    private static int count(final String source, final String text) {
        int count = 0;
        for (int i = source.indexOf(text); i >= 0; i = source.indexOf(text, i + text.length())) {
            count++;
        }
        return count;
    }

    @Test
    public void test_details_rendersTheTokenOnlyForAnEditor() throws Exception {
        final String jsp = "accesstoken/admin_accesstoken_details.jsp";
        final String source = read(jsp);

        for (final String marker : TOKEN_MARKERS) {
            final int total = count(source, marker);
            final int guarded = guardedBlocks(source).stream().mapToInt(block -> count(block, marker)).sum();
            assertTrue(total > 0, jsp + ": " + marker + " is not on the page");
            assertEquals(total, guarded, jsp + ": every " + marker + " must sit inside an editable guard");
        }
        // what the view role may see stays outside the guard
        for (final String marker : new String[] { "${f:h(name)}", "${f:br(f:h(permissions))}", "${f:h(expires)}" }) {
            assertTrue(source.contains(marker), jsp + ": " + marker);
            assertTrue(guardedBlocks(source).stream().noneMatch(block -> block.contains(marker)), jsp + ": " + marker);
        }
    }

    /**
     * The edit page shows the token without an editable guard, which is right only while every
     * action that renders it needs the edit role.
     */
    @Test
    public void test_edit_isRenderedOnlyForTheEditRole() throws Exception {
        assertTrue(read("accesstoken/admin_accesstoken_edit.jsp").contains("data-secret="));
        final Method[] methods =
                { AdminAccesstokenAction.class.getMethod("createnew"), AdminAccesstokenAction.class.getMethod("edit", EditForm.class),
                        AdminAccesstokenAction.class.getMethod("create", CreateForm.class),
                        AdminAccesstokenAction.class.getMethod("update", EditForm.class),
                        AdminAccesstokenAction.class.getMethod("delete", EditForm.class) };
        for (final Method method : methods) {
            final Secured secured = method.getAnnotation(Secured.class);
            assertNotNull(secured, method.getName());
            assertArrayEquals(new String[] { AdminAccesstokenAction.ROLE }, secured.value(), method.getName());
        }
    }
}
