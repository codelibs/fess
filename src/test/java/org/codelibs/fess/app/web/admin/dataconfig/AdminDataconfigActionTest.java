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
package org.codelibs.fess.app.web.admin.dataconfig;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.codelibs.fess.ds.DataStoreFactory;
import org.codelibs.fess.ds.DataStoreTemplate;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

public class AdminDataconfigActionTest extends UnitFessTestCase {

    @Test
    public void test_theExamplesAreGivenToTheScreenInTheOrderOfTheHandlers() {
        final DataStoreTemplate synced = new DataStoreTemplate("url=\n", "url=url\n");
        synced.setClearDefaultPermission(true);
        final Map<String, DataStoreTemplate> templates = new LinkedHashMap<>();
        templates.put("SyncedDataStore", synced);
        templates.put("PlainDataStore", new DataStoreTemplate("a=1", "b=c"));
        final AdminDataconfigAction action = new AdminDataconfigAction();
        action.dataStoreFactory = new DataStoreFactory() {
            @Override
            public synchronized String[] getDataStoreNames() {
                return new String[] { "NoTemplateDataStore", "PlainDataStore", "SyncedDataStore" };
            }

            @Override
            public synchronized Map<String, DataStoreTemplate> getDataStoreTemplates() {
                return templates;
            }
        };

        assertEquals(List.of(
                Map.of("handlerName", "PlainDataStore", "parameters", "a=1", "script", "b=c", "clearDefaultPermission", "false"),
                Map.of("handlerName", "SyncedDataStore", "parameters", "url=\n", "script", "url=url\n", "clearDefaultPermission", "true")),
                action.getDataStoreTemplateItems());
    }
}
