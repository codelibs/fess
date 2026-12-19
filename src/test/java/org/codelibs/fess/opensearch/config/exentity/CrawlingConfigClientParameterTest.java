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

import java.util.HashMap;
import java.util.Map;

import org.codelibs.fess.crawler.client.AbstractCrawlerClient;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class CrawlingConfigClientParameterTest extends UnitFessTestCase {

    private Object parameterFor(final boolean crawlerProcess, final boolean ignoreOverLength) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isCrawlerIgnoreMaxContentLengthException() {
                return ignoreOverLength;
            }
        });
        final Map<String, Object> paramMap = new HashMap<>();
        CrawlingConfig.putCrawlerClientParameters(paramMap, crawlerProcess);
        return paramMap.get(AbstractCrawlerClient.SKIP_CONTENT_OVER_MAX_LENGTH);
    }

    @Test
    public void test_putCrawlerClientParameters_inTheCrawler() {
        assertEquals("true", parameterFor(true, true));
        assertNull(parameterFor(true, false));
    }

    /** The link of a search result and the thumbnail need the content or an error. */
    @Test
    public void test_putCrawlerClientParameters_outsideTheCrawler() {
        assertNull(parameterFor(false, true));
    }
}
