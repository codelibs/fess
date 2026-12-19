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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.codelibs.fess.crawler.exception.ExtractException;
import org.codelibs.fess.crawler.extractor.impl.TikaExtractor;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.lastaflute.di.core.LaContainer;
import org.lastaflute.di.core.factory.LaContainerFactory;

/**
 * Checks the zip bomb limits of the shipped tikaExtractor: a text longer than {@code maxUncompressionSize} is
 * rejected when it is also more than {@code maxCompressionRatio} times longer than the file. The size limit is
 * lowered here, so that the test data stays small.
 */
public class TikaExtractorZipBombLimitTest extends UnitFessTestCase {

    private static final String CONFIG_PATH = "crawler/extractor+tikaExtractor.xml";

    private static final String MARKER = "zipmarkerword";

    private static final int SIZE_LIMIT = 100_000;

    private FessTikaExtractor createShippedExtractor() {
        final LaContainer container = LaContainerFactory.create(CONFIG_PATH);
        container.init();
        return (FessTikaExtractor) container.getComponent("tikaExtractor");
    }

    private FessTikaExtractor createExtractorWithSmallSizeLimit() {
        final FessTikaExtractor extractor = createShippedExtractor();
        extractor.setMaxUncompressionSize(SIZE_LIMIT);
        return extractor;
    }

    /** Random words from a vocabulary of the given size: the smaller it is, the better the text compresses. */
    private static byte[] createText(final int vocabularySize, final int length) {
        final Random random = new Random(42);
        final String[] words = new String[vocabularySize];
        for (int i = 0; i < words.length; i++) {
            final StringBuilder word = new StringBuilder();
            for (int j = random.nextInt(6) + 3; j > 0; j--) {
                word.append((char) ('a' + random.nextInt(26)));
            }
            words[i] = word.toString();
        }
        final StringBuilder text = new StringBuilder(length + 64).append(MARKER).append(' ');
        while (text.length() < length) {
            text.append(words[random.nextInt(words.length)]).append(random.nextInt(5) == 0 ? ".\n" : " ");
        }
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] zip(final byte[] content, final int level) throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            out.setLevel(level);
            out.putNextEntry(new ZipEntry("data.txt"));
            out.write(content);
            out.closeEntry();
        }
        return bytes.toByteArray();
    }

    private void assertExtracted(final byte[] zip) {
        final FessTikaExtractor extractor = createExtractorWithSmallSizeLimit();
        assertTrue(extractor.getText(new ByteArrayInputStream(zip), null).getContent().contains(MARKER));
    }

    private void assertRejected(final byte[] zip) {
        final FessTikaExtractor extractor = createExtractorWithSmallSizeLimit();
        try {
            extractor.getText(new ByteArrayInputStream(zip), null);
            fail("Should reject the archive");
        } catch (final ExtractException e) {
            assertTrue(e.getMessage().contains("reason=zipBombDetected"), e.getMessage());
        }
    }

    @Test
    public void test_shippedConfiguration() throws Exception {
        assertEquals("2", ComponentUtil.getFessConfig().getCrawlerDocumentTikaMaxCompressionRatio());
        assertEquals("10000000", ComponentUtil.getFessConfig().getCrawlerDocumentTikaMaxUncompressionSize());
        assertEquals("", ComponentUtil.getFessConfig().getCrawlerDocumentTikaMaxTextBytes());
        final FessTikaExtractor extractor = createShippedExtractor();
        assertEquals(2L, limitOf(extractor, "maxCompressionRatio"));
        assertEquals(10_000_000L, limitOf(extractor, "maxUncompressionSize"));
        assertEquals(36_000_000L, limitOf(extractor, "maxTextBytes"));
    }

    private static long limitOf(final TikaExtractor extractor, final String name) throws Exception {
        final Field field = TikaExtractor.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.getLong(extractor);
    }

    @Test
    public void test_compressibleTextBelowSizeLimit_isExtracted() throws Exception {
        assertExtracted(zip(createText(20, SIZE_LIMIT / 2), Deflater.BEST_COMPRESSION));
    }

    @Test
    public void test_textAboveSizeLimit_withinRatio_isExtracted() throws Exception {
        assertExtracted(zip(createText(4_000, SIZE_LIMIT * 3), Deflater.NO_COMPRESSION));
    }

    @Test
    public void test_textAboveSizeLimit_aboveRatio_isRejected() throws Exception {
        assertRejected(zip(createText(20, SIZE_LIMIT * 3), Deflater.BEST_COMPRESSION));
    }

    @Test
    public void test_zipBomb_isRejected() throws Exception {
        final byte[] text = new byte[SIZE_LIMIT * 5];
        java.util.Arrays.fill(text, (byte) 'a');
        assertRejected(zip(text, Deflater.BEST_COMPRESSION));
    }
}
