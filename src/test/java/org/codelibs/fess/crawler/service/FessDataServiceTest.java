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
package org.codelibs.fess.crawler.service;

import org.codelibs.fess.crawler.util.OpenSearchCrawlerConfig;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class FessDataServiceTest extends UnitFessTestCase {

    /** The limit of OpenSearchDataService itself. */
    private static final int LIBRARY_MAX_DATA_SIZE = 37_000_000;

    private int maxDataSizeWith(final String value) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getCrawlerDataMaxBytes() {
                return value;
            }
        });
        final FessDataService dataService = new FessDataService(new OpenSearchCrawlerConfig());
        dataService.applyMaxDataSize();
        return dataService.getMaxDataSize();
    }

    @Test
    public void test_applyMaxDataSize() {
        assertEquals(100, maxDataSizeWith(" 100 "));
        assertEquals(0, maxDataSizeWith("0"));
    }

    @Test
    public void test_applyMaxDataSize_keepsTheDefaultForBlankOrInvalidValues() {
        assertEquals(LIBRARY_MAX_DATA_SIZE, maxDataSizeWith(""));
        assertEquals(LIBRARY_MAX_DATA_SIZE, maxDataSizeWith("10MB"));
        assertEquals(LIBRARY_MAX_DATA_SIZE, maxDataSizeWith("3000000000"));
    }
}
