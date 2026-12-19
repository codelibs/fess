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

import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class FessTikaExtractorTest extends UnitFessTestCase {

    /** The limits of TikaExtractor itself, which apply when the configuration gives none. */
    private static final long LIBRARY_RATIO = 100L;

    private static final long LIBRARY_SIZE = 1_000_000L;

    private static final long LIBRARY_TEXT_BYTES = 36_000_000L;

    @Test
    public void test_init_appliesTheConfiguredLimits() {
        assertLimits(7L, 1234L, 5678L, "7", "1234", "5678");
    }

    @Test
    public void test_init_keepsTheDefaultsForBlankValues() {
        assertLimits(LIBRARY_RATIO, LIBRARY_SIZE, LIBRARY_TEXT_BYTES, "", " ", "");
    }

    @Test
    public void test_init_keepsTheDefaultsForInvalidValues() {
        assertLimits(LIBRARY_RATIO, LIBRARY_SIZE, LIBRARY_TEXT_BYTES, "two", "1.5", "10MB");
    }

    /** The value is passed on as it is: what 0 means is up to TikaExtractor. */
    @Test
    public void test_init_passesOnZeroTextBytes() {
        assertLimits(2L, 10L, 0L, " 2 ", "10", "0");
    }

    private void assertLimits(final long ratio, final long size, final long textBytes, final String ratioValue, final String sizeValue,
            final String textBytesValue) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getCrawlerDocumentTikaMaxCompressionRatio() {
                return ratioValue;
            }

            @Override
            public String getCrawlerDocumentTikaMaxUncompressionSize() {
                return sizeValue;
            }

            @Override
            public String getCrawlerDocumentTikaMaxTextBytes() {
                return textBytesValue;
            }
        });
        final long[] limits = new long[3];
        new FessTikaExtractor() {
            void read() {
                init();
                limits[0] = maxCompressionRatio;
                limits[1] = maxUncompressionSize;
                limits[2] = maxTextBytes;
            }
        }.read();
        assertEquals(ratio, limits[0]);
        assertEquals(size, limits[1]);
        assertEquals(textBytes, limits[2]);
    }
}
