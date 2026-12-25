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
package org.codelibs.fess.opensearch.config.exentity;

import java.util.List;

import org.codelibs.fess.Constants;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

public class CrawlingInfoParamTest extends UnitFessTestCase {

    // the details page of the crawling information shows the label of each key a crawl records, and fails without one
    @Test
    public void test_getKeyMsg_everyKeyOfACrawlHasALabel() {
        for (final String key : List.of(Constants.CRAWLER_STATUS, Constants.CRAWLER_ERRORS, Constants.CRAWLER_SKIPPED_CONFIGS,
                Constants.CRAWLER_START_TIME, Constants.CRAWLER_END_TIME, Constants.CRAWLER_EXEC_TIME, Constants.WEB_FS_CRAWLER_START_TIME,
                Constants.WEB_FS_CRAWLER_END_TIME, Constants.WEB_FS_CRAWLING_EXEC_TIME, Constants.WEB_FS_INDEX_EXEC_TIME,
                Constants.WEB_FS_INDEX_SIZE, Constants.DATA_CRAWLER_START_TIME, Constants.DATA_CRAWLER_END_TIME,
                Constants.DATA_CRAWLING_EXEC_TIME, Constants.DATA_INDEX_EXEC_TIME, Constants.DATA_INDEX_SIZE)) {
            final CrawlingInfoParam crawlingInfoParam = new CrawlingInfoParam();
            crawlingInfoParam.setKey(key);

            final String keyMsg = crawlingInfoParam.getKeyMsg();

            assertFalse(key, key.equals(keyMsg));
        }
    }

    @Test
    public void test_getKeyMsg_keyWithoutLabel() {
        final CrawlingInfoParam crawlingInfoParam = new CrawlingInfoParam();
        crawlingInfoParam.setKey("UnknownKey");

        assertEquals("UnknownKey", crawlingInfoParam.getKeyMsg());
    }
}
