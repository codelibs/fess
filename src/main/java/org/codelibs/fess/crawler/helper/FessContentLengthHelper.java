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
package org.codelibs.fess.crawler.helper;

import java.util.HashMap;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;

import jakarta.annotation.PostConstruct;

/**
 * The ContentLengthHelper of Fess, whose limits can be set in fess_config.properties. A value set there
 * takes precedence over the one of {@code crawler/contentlength.xml}.
 */
public class FessContentLengthHelper extends ContentLengthHelper {

    private static final Logger logger = LogManager.getLogger(FessContentLengthHelper.class);

    /** The default maximum length of fess_config.properties, or null if it is not set. */
    private Long configuredDefaultMaxLength;

    /** The maximum lengths per MIME type of fess_config.properties. */
    private final Map<String, Long> configuredMaxLengthMap = new HashMap<>();

    /**
     * Creates the helper.
     */
    public FessContentLengthHelper() {
        // Default constructor
    }

    /**
     * Reads the limits of fess_config.properties. They are kept apart from those of the XML, so that it
     * does not matter whether the XML sets its values before or after this method.
     */
    @PostConstruct
    public void init() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        configuredDefaultMaxLength =
                parseLength(FessConfig.CRAWLER_DOCUMENT_MAX_CONTENT_LENGTH, fessConfig.getCrawlerDocumentMaxContentLength());
        final String mimetypes = fessConfig.getCrawlerDocumentMaxContentLengthMimetypes();
        for (final String line : mimetypes.split("\n")) {
            if (StringUtil.isBlank(line)) {
                continue;
            }
            final String[] values = line.split("=", 2);
            final Long length =
                    values.length == 2 ? parseLength(FessConfig.CRAWLER_DOCUMENT_MAX_CONTENT_LENGTH_MIMETYPES, values[1]) : null;
            if (length == null || StringUtil.isBlank(values[0])) {
                logger.warn("Invalid line, so it is ignored: key={}, line={}", FessConfig.CRAWLER_DOCUMENT_MAX_CONTENT_LENGTH_MIMETYPES,
                        line.trim());
                continue;
            }
            configuredMaxLengthMap.put(values[0].trim(), length);
        }
    }

    private Long parseLength(final String key, final String value) {
        if (StringUtil.isBlank(value)) {
            return null;
        }
        try {
            final long length = Long.parseLong(value.trim());
            if (length >= 0) {
                return length;
            }
        } catch (final NumberFormatException e) {
            logger.debug("Not a number: key={}, value={}", key, value, e);
        }
        logger.warn("Invalid value, so it is ignored: key={}, value={}", key, value.trim());
        return null;
    }

    @Override
    public long getMaxLength(final String mimeType) {
        if (StringUtil.isBlank(mimeType)) {
            return getDefaultMaxLength();
        }
        final Long configured = configuredMaxLengthMap.get(mimeType);
        if (configured != null) {
            return configured;
        }
        return maxLengthMap.containsKey(mimeType) ? super.getMaxLength(mimeType) : getDefaultMaxLength();
    }

    @Override
    public long getDefaultMaxLength() {
        return configuredDefaultMaxLength != null ? configuredDefaultMaxLength : super.getDefaultMaxLength();
    }

    @Override
    public long getMaxLength() {
        long max = getDefaultMaxLength();
        for (final String mimeType : maxLengthMap.keySet()) {
            max = Math.max(max, getMaxLength(mimeType));
        }
        for (final long value : configuredMaxLengthMap.values()) {
            max = Math.max(max, value);
        }
        return max;
    }
}
