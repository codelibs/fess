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
package org.codelibs.fess.crawler.extractor;

import java.util.function.LongConsumer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.crawler.extractor.impl.TikaExtractor;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;

import jakarta.annotation.PostConstruct;

/**
 * The TikaExtractor of Fess, which takes its limits from fess_config.properties.
 * A blank or invalid value leaves the limit as TikaExtractor has it.
 */
public class FessTikaExtractor extends TikaExtractor {

    private static final Logger logger = LogManager.getLogger(FessTikaExtractor.class);

    /**
     * Creates the extractor.
     */
    public FessTikaExtractor() {
        // Default constructor
    }

    // the annotation is not inherited: LastaDi looks for it on the overriding method
    @PostConstruct
    @Override
    public void init() {
        super.init();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        applyLimit(FessConfig.CRAWLER_DOCUMENT_TIKA_MAX_COMPRESSION_RATIO, fessConfig.getCrawlerDocumentTikaMaxCompressionRatio(),
                this::setMaxCompressionRatio);
        applyLimit(FessConfig.CRAWLER_DOCUMENT_TIKA_MAX_UNCOMPRESSION_SIZE, fessConfig.getCrawlerDocumentTikaMaxUncompressionSize(),
                this::setMaxUncompressionSize);
        applyLimit(FessConfig.CRAWLER_DOCUMENT_TIKA_MAX_TEXT_BYTES, fessConfig.getCrawlerDocumentTikaMaxTextBytes(), this::setMaxTextBytes);
        // a zip bomb that is indexed keeps the beginning of its text, which TikaExtractor does only when it is told to.
        // One that is recorded as a failure url has to fail the extraction, so it keeps none.
        if (fessConfig.isCrawlerIgnoreContentException() && fessConfig.isCrawlerIgnoreZipBombException()) {
            setMaxZipBombTextLength(1_000_000);
        }
    }

    private void applyLimit(final String key, final String value, final LongConsumer setter) {
        if (StringUtil.isBlank(value)) {
            return;
        }
        try {
            setter.accept(Long.parseLong(value.trim()));
        } catch (final NumberFormatException e) {
            logger.warn("Invalid value, so the default of the extractor is used: key={}, value={}", key, value);
        }
    }
}
