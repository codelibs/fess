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
package org.codelibs.fess.thumbnail.impl;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.CRC32;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.fess.crawler.entity.ResponseData;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class HtmlTagBasedGeneratorTest extends UnitFessTestCase {
    private static final Logger logger = LogManager.getLogger(HtmlTagBasedGeneratorTest.class);

    @Test
    public void test_saveImage() throws Exception {
        // Note: This test requires FessConfig from ComponentUtil
        // We skip it when container is not initialized
        try {
            HtmlTagBasedGenerator generator = new HtmlTagBasedGenerator();
            ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
            File outputFile = File.createTempFile("generator_", ".png");

            String imagePath = "thumbnail/600x400.png";
            try (ImageInputStream input = ImageIO.createImageInputStream(classLoader.getResourceAsStream(imagePath))) {
                generator.saveImage(input, outputFile);
            }
            assertImageSize(outputFile, 100, 66);

            imagePath = "thumbnail/600x400.gif";
            try (ImageInputStream input = ImageIO.createImageInputStream(classLoader.getResourceAsStream(imagePath))) {
                generator.saveImage(input, outputFile);
            }
            assertImageSize(outputFile, 100, 66);

            imagePath = "thumbnail/600x400.jpg";
            try (ImageInputStream input = ImageIO.createImageInputStream(classLoader.getResourceAsStream(imagePath))) {
                generator.saveImage(input, outputFile);
            }
            assertImageSize(outputFile, 100, 66);

            imagePath = "thumbnail/400x400.png";
            try (ImageInputStream input = ImageIO.createImageInputStream(classLoader.getResourceAsStream(imagePath))) {
                generator.saveImage(input, outputFile);
            }
            assertImageSize(outputFile, 100, 100);

            imagePath = "thumbnail/400x400.gif";
            try (ImageInputStream input = ImageIO.createImageInputStream(classLoader.getResourceAsStream(imagePath))) {
                generator.saveImage(input, outputFile);
            }
            assertImageSize(outputFile, 100, 100);

            imagePath = "thumbnail/400x400.jpg";
            try (ImageInputStream input = ImageIO.createImageInputStream(classLoader.getResourceAsStream(imagePath))) {
                generator.saveImage(input, outputFile);
            }
            assertImageSize(outputFile, 100, 100);

            imagePath = "thumbnail/400x600.png";
            try (ImageInputStream input = ImageIO.createImageInputStream(classLoader.getResourceAsStream(imagePath))) {
                generator.saveImage(input, outputFile);
            }
            assertImageSize(outputFile, 100, 100);

            imagePath = "thumbnail/400x600.gif";
            try (ImageInputStream input = ImageIO.createImageInputStream(classLoader.getResourceAsStream(imagePath))) {
                generator.saveImage(input, outputFile);
            }
            assertImageSize(outputFile, 100, 100);

            imagePath = "thumbnail/400x600.jpg";
            try (ImageInputStream input = ImageIO.createImageInputStream(classLoader.getResourceAsStream(imagePath))) {
                generator.saveImage(input, outputFile);
            }
            assertImageSize(outputFile, 100, 100);
        } catch (IllegalStateException e) {
            // Expected when container is not initialized
            if (e.getMessage().contains("Not initialized")) {
                // Skip test when container is not available
                return;
            }
            throw e;
        }
    }

    @Test
    public void test_saveImage_tooManyPixels() throws Exception {
        // only the header is valid: the dimensions are declared, and there is nothing to decode
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[] { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n' });
        // 65536 x 65536 is 0 when multiplied as int
        writeChunk(out, "IHDR", ByteBuffer.allocate(13).putInt(65536).putInt(65536).put(new byte[] { 8, 2, 0, 0, 0 }).array());
        writeChunk(out, "IDAT", new byte[0]);
        writeChunk(out, "IEND", new byte[0]);

        assertSaveImage(HtmlTagBasedGenerator.Result.INVALID_SIZE, out.toByteArray());
    }

    @Test
    public void test_saveImage_maxPixelsSetting() throws Exception {
        final byte[] png = createImage("png"); // 200 x 200
        try {
            setMaxPixels(40000);
            assertSaveImage(HtmlTagBasedGenerator.Result.OK, png);
            setMaxPixels(39999);
            assertSaveImage(HtmlTagBasedGenerator.Result.INVALID_SIZE, png);
        } finally {
            ComponentUtil.setFessConfig(null);
        }
    }

    @Test
    public void test_saveImage_textChunkIsNotRead() throws Exception {
        final byte[] png = createImage("png");
        final int headerEnd = 8 + 25; // signature and IHDR
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(png, 0, headerEnd);
        // fails to inflate if it is read
        writeChunk(out, "zTXt", new byte[] { 'a', 0, 0, 1, 2, 3, 4 });
        out.write(png, headerEnd, png.length - headerEnd);

        assertSaveImage(HtmlTagBasedGenerator.Result.OK, out.toByteArray());
    }

    @Test
    public void test_saveImage_unsupportedFormat() throws Exception {
        assertSaveImage(HtmlTagBasedGenerator.Result.NO_IMAGE, createImage("tiff"));
    }

    @Test
    public void test_saveImage_supportedFormats() throws Exception {
        for (final String format : new String[] { "png", "gif", "jpg", "bmp" }) {
            assertSaveImage(HtmlTagBasedGenerator.Result.OK, createImage(format));
        }
    }

    @Test
    public void test_isImageMimeType_webp() throws Exception {
        final ResponseData responseData = new ResponseData();
        responseData.setMimeType("image/webp");

        assertTrue(new HtmlTagBasedGenerator().isImageMimeType(responseData));
    }

    @Test
    public void test_saveImage_webp() throws Exception {
        // the second one is in the extended format and has a color profile
        for (final String name : new String[] { "600x400.webp", "600x400_icc.webp" }) {
            final File outputFile = File.createTempFile("generator_", ".png");
            try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(readResource(name)))) {
                assertEquals(HtmlTagBasedGenerator.Result.OK, new HtmlTagBasedGenerator().saveImage(input, outputFile));
                assertImageSize(outputFile, 100, 66);
            } finally {
                Files.deleteIfExists(outputFile.toPath());
            }
        }
    }

    @Test
    public void test_saveImage_webpLossless() throws Exception {
        assertSaveImage(HtmlTagBasedGenerator.Result.NO_IMAGE, readResource("200x200_lossless.webp"));
    }

    @Test
    public void test_saveImage_webpTransparent() throws Exception {
        assertSaveImage(HtmlTagBasedGenerator.Result.NO_IMAGE, readResource("600x400_alpha.webp"));
    }

    @Test
    public void test_saveImage_webpExtendedFormat() throws Exception {
        assertSaveImage(HtmlTagBasedGenerator.Result.OK, createExtendedWebp(600, 400, 0, readFrame()));
    }

    @Test
    public void test_saveImage_webpFrameLargerThanCanvas() throws Exception {
        assertSaveImage(HtmlTagBasedGenerator.Result.NO_IMAGE, createExtendedWebp(200, 200, 0, readFrame()));
    }

    @Test
    public void test_saveImage_webpWithMoreThanOneFrame() throws Exception {
        assertSaveImage(HtmlTagBasedGenerator.Result.NO_IMAGE, createExtendedWebp(600, 400, 0, readFrame(), readFrame()));
    }

    @Test
    public void test_saveImage_webpWithAlphaChunk() throws Exception {
        // the chunk is not announced by the flags
        final byte[] alpha = createWebpChunk("ALPH", new byte[] { 0, 0 });
        assertSaveImage(HtmlTagBasedGenerator.Result.NO_IMAGE, createExtendedWebp(600, 400, 0, alpha, readFrame()));
    }

    @Test
    public void test_saveImage_webpWithLosslessChunk() throws Exception {
        final byte[] lossless = readResource("200x200_lossless.webp");
        final byte[] losslessChunk = Arrays.copyOfRange(lossless, 12, lossless.length);
        assertSaveImage(HtmlTagBasedGenerator.Result.NO_IMAGE, createExtendedWebp(600, 400, 0, readFrame(), losslessChunk));
    }

    @Test
    public void test_saveImage_webpAnimation() throws Exception {
        final byte[] frame = readFrame();
        final ByteArrayOutputStream animationFrame = new ByteArrayOutputStream();
        animationFrame.write(new byte[] { 0, 0, 0, 0, 0, 0 }); // position
        animationFrame.write(to24Bit(600 - 1));
        animationFrame.write(to24Bit(400 - 1));
        animationFrame.write(new byte[] { 100, 0, 0, 0 }); // duration and flags
        animationFrame.write(frame);

        assertSaveImage(HtmlTagBasedGenerator.Result.NO_IMAGE, createExtendedWebp(600, 400, 0x02, createWebpChunk("ANIM", new byte[6]),
                createWebpChunk("ANMF", animationFrame.toByteArray())));
    }

    private byte[] readResource(final String name) throws IOException {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream("thumbnail/" + name)) {
            return in.readAllBytes();
        }
    }

    /** Returns the image chunk of a lossy WebP file of 600 x 400. */
    private byte[] readFrame() throws IOException {
        final byte[] webp = readResource("600x400.webp");
        return Arrays.copyOfRange(webp, 12, webp.length);
    }

    private byte[] to24Bit(final int value) {
        return new byte[] { (byte) value, (byte) (value >> 8), (byte) (value >> 16) };
    }

    private byte[] createWebpChunk(final String type, final byte[] data) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(type.getBytes(StandardCharsets.US_ASCII));
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(data.length).array());
        out.write(data);
        if (data.length % 2 != 0) {
            out.write(0);
        }
        return out.toByteArray();
    }

    private byte[] createExtendedWebp(final int width, final int height, final int flags, final byte[]... chunks) throws IOException {
        final ByteArrayOutputStream header = new ByteArrayOutputStream();
        header.write(new byte[] { (byte) flags, 0, 0, 0 });
        header.write(to24Bit(width - 1));
        header.write(to24Bit(height - 1));

        final ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write("WEBP".getBytes(StandardCharsets.US_ASCII));
        body.write(createWebpChunk("VP8X", header.toByteArray()));
        for (final byte[] chunk : chunks) {
            body.write(chunk);
        }
        return createWebpChunk("RIFF", body.toByteArray());
    }

    @Test
    public void test_saveImage_jpegWithManyScans() throws Exception {
        assertSaveImage(HtmlTagBasedGenerator.Result.OK, createJpegWithScans(100));
        assertSaveImage(HtmlTagBasedGenerator.Result.FAILED, createJpegWithScans(101));
    }

    @Test
    public void test_saveImage_jpegScansCountedAcrossReads() throws Exception {
        final File outputFile = File.createTempFile("generator_", ".png");
        // one byte for each read, so that every marker is split
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(createJpegWithScans(101))) {
            @Override
            public int read(final byte[] b, final int off, final int len) throws IOException {
                return super.read(b, off, Math.min(len, 1));
            }
        }) {
            assertEquals(HtmlTagBasedGenerator.Result.FAILED, new HtmlTagBasedGenerator().saveImage(input, outputFile));
        } finally {
            Files.deleteIfExists(outputFile.toPath());
        }
    }

    /** Returns a progressive JPEG whose last scan is repeated until it has the number of scans. */
    private byte[] createJpegWithScans(final int count) throws IOException {
        final ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        final ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(jpeg)) {
            final ImageWriteParam param = writer.getDefaultWriteParam();
            param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
            writer.setOutput(out);
            writer.write(null, new IIOImage(new BufferedImage(200, 200, BufferedImage.TYPE_3BYTE_BGR), null, null), param);
        } finally {
            writer.dispose();
        }
        final byte[] source = jpeg.toByteArray();

        int scans = 0;
        int lastScan = 0;
        for (int i = 0; i < source.length - 1; i++) {
            if (source[i] == (byte) 0xff && source[i + 1] == (byte) 0xda) {
                scans++;
                lastScan = i;
            }
        }
        final int end = source.length - 2; // the end of image marker
        assertTrue(scans > 1 && scans <= count);

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(source, 0, end);
        for (int i = scans; i < count; i++) {
            out.write(source, lastScan, end - lastScan);
        }
        out.write(source, end, 2);
        return out.toByteArray();
    }

    @Test
    public void test_saveImage_bmpWithEmbeddedImage() throws Exception {
        final byte[] png = createImage("png");
        final ByteBuffer bmp = ByteBuffer.allocate(54 + png.length).order(ByteOrder.LITTLE_ENDIAN);
        bmp.put((byte) 'B').put((byte) 'M').putInt(54 + png.length).putInt(0).putInt(54);
        // BITMAPINFOHEADER with BI_PNG compression
        bmp.putInt(40).putInt(200).putInt(200).putShort((short) 1).putShort((short) 24).putInt(5).putInt(png.length);
        bmp.putInt(0).putInt(0).putInt(0).putInt(0);
        bmp.put(png);

        assertSaveImage(HtmlTagBasedGenerator.Result.NO_IMAGE, bmp.array());
    }

    private void setMaxPixels(final int maxPixels) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public Integer getThumbnailHtmlImageMaxPixelsAsInteger() {
                return maxPixels;
            }

            @Override
            public boolean validateThumbnailSize(final int width, final int height) {
                return true;
            }

            @Override
            public Integer getThumbnailHtmlImageThumbnailWidthAsInteger() {
                return 100;
            }

            @Override
            public Integer getThumbnailHtmlImageThumbnailHeightAsInteger() {
                return 100;
            }

            @Override
            public String getThumbnailHtmlImageFormat() {
                return "png";
            }
        });
    }

    private byte[] createImage(final String format) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(new BufferedImage(200, 200, BufferedImage.TYPE_3BYTE_BGR), format, out));
        return out.toByteArray();
    }

    private void writeChunk(final ByteArrayOutputStream out, final String type, final byte[] data) throws IOException {
        final byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        final CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        out.write(ByteBuffer.allocate(4).putInt(data.length).array());
        out.write(typeBytes);
        out.write(data);
        out.write(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }

    private void assertSaveImage(final HtmlTagBasedGenerator.Result expected, final byte[] source) throws IOException {
        final File outputFile = File.createTempFile("generator_", ".png");
        Files.delete(outputFile.toPath());
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(source))) {
            assertEquals(expected, new HtmlTagBasedGenerator().saveImage(input, outputFile));
            assertEquals(expected == HtmlTagBasedGenerator.Result.OK, outputFile.exists());
        } finally {
            Files.deleteIfExists(outputFile.toPath());
        }
    }

    private void assertImageSize(File file, int width, int height) throws IOException {
        BufferedImage img = ImageIO.read(file);
        logger.debug("width: {}, height: {}", img.getWidth(), img.getHeight());
        assertEquals("Image Width", width, img.getWidth());
        assertEquals("Image Height", height, img.getHeight());
    }

    // Tests for atomic file operations (TOCTOU fix)

    @Test
    public void test_createDirectories_nestedPath() throws Exception {
        // Test that Files.createDirectories works correctly for nested paths
        Path tempDir = Files.createTempDirectory("toctou_test");
        try {
            Path nestedPath = tempDir.resolve("level1").resolve("level2").resolve("level3");
            assertFalse(Files.exists(nestedPath));

            Files.createDirectories(nestedPath);

            assertTrue(Files.exists(nestedPath));
            assertTrue(Files.isDirectory(nestedPath));
        } finally {
            // Cleanup
            deleteDirectory(tempDir.toFile());
        }
    }

    @Test
    public void test_createDirectories_existingPath() throws Exception {
        // Test that Files.createDirectories is idempotent (no exception on existing dir)
        Path tempDir = Files.createTempDirectory("toctou_test");
        try {
            Path existingPath = tempDir.resolve("existing");
            Files.createDirectories(existingPath);
            assertTrue(Files.exists(existingPath));

            // Calling again should not throw exception
            Files.createDirectories(existingPath);
            assertTrue(Files.exists(existingPath));
        } finally {
            deleteDirectory(tempDir.toFile());
        }
    }

    @Test
    public void test_deleteIfExists_existingFile() throws Exception {
        // Test that Files.deleteIfExists works correctly for existing files
        Path tempFile = Files.createTempFile("toctou_test", ".tmp");
        try {
            assertTrue(Files.exists(tempFile));

            boolean deleted = Files.deleteIfExists(tempFile);

            assertTrue(deleted);
            assertFalse(Files.exists(tempFile));
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }

    @Test
    public void test_deleteIfExists_nonExistingFile() throws Exception {
        // Test that Files.deleteIfExists doesn't throw on non-existing file
        Path tempDir = Files.createTempDirectory("toctou_test");
        try {
            Path nonExistingFile = tempDir.resolve("non_existing.tmp");
            assertFalse(Files.exists(nonExistingFile));

            // Should return false without throwing exception
            boolean deleted = Files.deleteIfExists(nonExistingFile);

            assertFalse(deleted);
        } finally {
            deleteDirectory(tempDir.toFile());
        }
    }

    private void deleteDirectory(File dir) {
        if (dir.isDirectory()) {
            File[] files = dir.listFiles();
            if (files != null) {
                for (File file : files) {
                    deleteDirectory(file);
                }
            }
        }
        dir.delete();
    }
}
