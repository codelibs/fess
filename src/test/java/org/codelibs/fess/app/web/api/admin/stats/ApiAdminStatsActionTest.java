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
package org.codelibs.fess.app.web.api.admin.stats;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;

import org.junit.jupiter.api.Test;

public class ApiAdminStatsActionTest {

    @Test
    public void test_toFsObj() {
        final ApiAdminStatsAction.FsObj fsObj = ApiAdminStatsAction.toFsObj(root(1000L, 250L));

        assertEquals(1000L, fsObj.total);
        assertEquals(250L, fsObj.usable);
        assertEquals(750L, fsObj.used);
        assertEquals((short) 75, fsObj.percent);
    }

    @Test
    public void test_toFsObj_rootWithoutSpace() {
        final ApiAdminStatsAction.FsObj fsObj = ApiAdminStatsAction.toFsObj(root(0L, 0L));

        assertEquals(0L, fsObj.total);
        assertEquals((short) 0, fsObj.percent);
    }

    private static File root(final long total, final long usable) {
        return new File("root") {
            private static final long serialVersionUID = 1L;

            @Override
            public long getTotalSpace() {
                return total;
            }

            @Override
            public long getUsableSpace() {
                return usable;
            }

            @Override
            public long getFreeSpace() {
                return usable;
            }
        };
    }
}
