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
import java.util.concurrent.atomic.AtomicReference;

import org.codelibs.fess.crawler.client.AbstractCrawlerClient;
import org.codelibs.fess.crawler.client.CrawlerClientFactory;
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

            @Override
            public String getCrawlerDocumentFileNameEncoding() {
                return "";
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

    private void setFileNameEncoding(final String encoding) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getCrawlerDocumentFileNameEncoding() {
                return encoding;
            }

            @Override
            public boolean isCrawlerIgnoreMaxContentLengthException() {
                return false;
            }

            // a data config without a proxy of its own reads the default one
            @Override
            public String getHttpProxyHost() {
                return "";
            }

            @Override
            public String getHttpProxyPort() {
                return "";
            }
        });
    }

    /** The clients decode the file name of a URL, so they have the charset that is configured for it. */
    @Test
    public void test_putCrawlerClientParameters_fileNameEncoding() {
        setFileNameEncoding("Shift_JIS");
        for (final boolean crawlerProcess : new boolean[] { true, false }) {
            final Map<String, Object> paramMap = new HashMap<>();
            CrawlingConfig.putCrawlerClientParameters(paramMap, crawlerProcess);
            assertEquals("Shift_JIS", paramMap.get(AbstractCrawlerClient.FILE_NAME_ENCODING));
        }
        setFileNameEncoding("");
        final Map<String, Object> paramMap = new HashMap<>();
        CrawlingConfig.putCrawlerClientParameters(paramMap, true);
        assertFalse(paramMap.containsKey(AbstractCrawlerClient.FILE_NAME_ENCODING));
    }

    @Test
    public void test_initializeClientFactory_dataConfig() {
        setFileNameEncoding("Shift_JIS");
        final AtomicReference<Map<String, Object>> params = new AtomicReference<>();
        new DataConfig().initializeClientFactory(() -> new CrawlerClientFactory() {
            @Override
            public void setInitParameterMap(final Map<String, Object> paramMap) {
                params.set(paramMap);
            }
        });
        assertEquals("Shift_JIS", params.get().get(AbstractCrawlerClient.FILE_NAME_ENCODING));
    }
}
