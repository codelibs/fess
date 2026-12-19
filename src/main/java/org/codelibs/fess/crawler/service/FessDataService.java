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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.crawler.service.impl.OpenSearchDataService;
import org.codelibs.fess.crawler.util.OpenSearchCrawlerConfig;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;

import jakarta.annotation.PostConstruct;

/**
 * The data service of Fess, whose limit on the size of the data of a document can be set in
 * fess_config.properties.
 */
public class FessDataService extends OpenSearchDataService {

    private static final Logger logger = LogManager.getLogger(FessDataService.class);

    /**
     * Creates the data service.
     *
     * @param crawlerConfig the OpenSearch crawler configuration
     */
    public FessDataService(final OpenSearchCrawlerConfig crawlerConfig) {
        super(crawlerConfig);
    }

    // the annotation is not inherited: LastaDi looks for it on the overriding method
    @PostConstruct
    @Override
    public void init() {
        super.init();
        applyMaxDataSize();
    }

    /**
     * Sets the limit of fess_config.properties. A blank or invalid value leaves it as it is.
     */
    protected void applyMaxDataSize() {
        final String value = ComponentUtil.getFessConfig().getCrawlerDataMaxBytes();
        if (StringUtil.isBlank(value)) {
            return;
        }
        try {
            setMaxDataSize(Integer.parseInt(value.trim()));
        } catch (final NumberFormatException e) {
            logger.warn("Invalid value, so the default is used: key={}, value={}", FessConfig.CRAWLER_DATA_MAX_BYTES, value);
        }
    }
}
