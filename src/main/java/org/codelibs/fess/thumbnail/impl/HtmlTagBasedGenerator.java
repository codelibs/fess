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

import java.awt.Image;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.misc.Tuple3;
import org.codelibs.fess.crawler.entity.ResponseData;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.CredentialUrlUtil;
import org.codelibs.fess.util.DocumentUtil;

/**
 * HTML tag-based thumbnail generator that creates thumbnails from image content
 * referenced in HTML documents. This generator extracts images from HTML content
 * and processes them to create thumbnail images based on configured dimensions
 * and format settings.
 *
 * <p>The generator validates image MIME types, processes image data through
 * ImageIO operations, and applies scaling and cropping to generate thumbnails
 * that meet the specified size requirements.</p>
 *
 */
public class HtmlTagBasedGenerator extends BaseThumbnailGenerator {

    private static final Logger logger = LogManager.getLogger(HtmlTagBasedGenerator.class);

    /** Maximum number of scans of a JPEG image to be decoded. A progressive JPEG usually has about ten. */
    protected static final int MAX_JPEG_SCANS = 100;

    /**
     * Default constructor for HtmlTagBasedGenerator.
     */
    public HtmlTagBasedGenerator() {
    }

    /**
     * Destroys this thumbnail generator and releases any resources.
     * This implementation is empty as no cleanup is required.
     */
    @Override
    public void destroy() {
    }

    /**
     * Creates a thumbnail generation task for the specified document.
     *
     * @param path the file path or URL of the document
     * @param docMap the document metadata map containing field values
     * @return a tuple containing the generator name, thumbnail ID, and path
     */
    @Override
    public Tuple3<String, String, String> createTask(final String path, final Map<String, Object> docMap) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final String thumbnailId = DocumentUtil.getValue(docMap, fessConfig.getIndexFieldId(), String.class);
        final Tuple3<String, String, String> task = new Tuple3<>(getName(), thumbnailId, path);
        if (logger.isDebugEnabled()) {
            logger.debug("Create thumbnail task: {}", task);
        }
        return task;
    }

    /**
     * Generates a thumbnail image and saves it to the specified output file.
     *
     * <p>This method processes the image content associated with the thumbnail ID,
     * validates the image format, applies scaling and cropping transformations,
     * and writes the resulting thumbnail to the output file.</p>
     *
     * @param thumbnailId the unique identifier for the thumbnail
     * @param outputFile the file where the generated thumbnail will be saved
     * @return true if the thumbnail was successfully generated, false otherwise
     */
    @Override
    public boolean generate(final String thumbnailId, final File outputFile) {
        if (logger.isDebugEnabled()) {
            logger.debug("Generate Thumbnail: {}", thumbnailId);
        }

        if (outputFile.exists()) {
            if (logger.isDebugEnabled()) {
                logger.debug("The thumbnail file exists: {}", outputFile.getAbsolutePath());
            }
            return true;
        }

        final File parentFile = outputFile.getParentFile();
        final Path parentPath = parentFile.toPath();
        try {
            Files.createDirectories(parentPath);
        } catch (final IOException e) {
            logger.warn("Failed to create parent directory: {}", parentFile.getAbsolutePath(), e);
            return false;
        }

        return process(thumbnailId, responseData -> {
            if (!isImageMimeType(responseData)) {
                if (logger.isDebugEnabled()) {
                    logger.debug("Thumbnail is not image: {} : {}", thumbnailId, CredentialUrlUtil.removeUserInfo(responseData.getUrl()));
                }
                updateThumbnailField(thumbnailId, StringUtil.EMPTY);
                return false;
            }
            boolean created = false;
            try (InputStream body = responseData.getResponseBody(); ImageInputStream input = ImageIO.createImageInputStream(body)) {
                switch (saveImage(input, outputFile)) {
                case OK:
                    created = true;
                    break;
                case FAILED:
                    logger.warn("Failed to create thumbnail: {} -> {}", thumbnailId,
                            CredentialUrlUtil.removeUserInfo(responseData.getUrl()));
                    break;
                case INVALID_SIZE:
                    logger.info("Unmatched thumbnail size: {} -> {}", thumbnailId, CredentialUrlUtil.removeUserInfo(responseData.getUrl()));
                    break;
                case NO_IMAGE:
                    if (logger.isDebugEnabled()) {
                        logger.debug("No thumbnail: {} -> {}", thumbnailId, CredentialUrlUtil.removeUserInfo(responseData.getUrl()));
                    }
                    break;
                default:
                    logger.error("Unknown thumbnail result: {} -> {}", thumbnailId,
                            CredentialUrlUtil.removeUserInfo(responseData.getUrl()));
                    break;
                }
            } catch (final Throwable t) {
                logger.warn("Failed to create thumbnail: {} -> {} ({}:{})", thumbnailId,
                        CredentialUrlUtil.removeUserInfo(responseData.getUrl()), t.getClass().getCanonicalName(), t.getMessage());
                if (logger.isDebugEnabled()) {
                    logger.debug("Details for failed thumbnail creation.", t);
                }
            } finally {
                if (!created) {
                    updateThumbnailField(thumbnailId, StringUtil.EMPTY);
                    try {
                        Files.deleteIfExists(outputFile.toPath());
                    } catch (final IOException e) {
                        logger.warn("Failed to delete output file: {}", outputFile.getAbsolutePath(), e);
                    }
                }
            }
            return outputFile.exists();
        });

    }

    /**
     * Checks if the response data contains an image MIME type that can be processed
     * for thumbnail generation.
     *
     * @param responseData the response data containing MIME type information
     * @return true if the MIME type represents a supported image format, false otherwise
     */
    protected boolean isImageMimeType(final ResponseData responseData) {
        final String mimeType = responseData.getMimeType();
        if (mimeType == null) {
            return true;
        }

        return switch (mimeType) {
        case "image/png", "image/gif", "image/jpeg", "image/bmp", "image/webp" -> true;
        default -> false;
        };
    }

    /**
     * Processes and saves an image from the input stream to the output file as a thumbnail.
     *
     * <p>This method reads image data, validates dimensions, applies subsampling and scaling
     * transformations based on configuration settings, and writes the processed thumbnail
     * to the specified output file.</p>
     *
     * @param input the image input stream containing the source image data
     * @param outputFile the file where the processed thumbnail will be saved
     * @return the result of the image processing operation
     * @throws IOException if an error occurs during image reading or writing operations
     */
    protected Result saveImage(final ImageInputStream input, final File outputFile) throws IOException {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
        if (readers.hasNext()) {
            final ImageReader reader = readers.next();
            try {
                if (!isSupportedFormat(reader, input)) {
                    return Result.NO_IMAGE; // not a failure: such an image is left without a thumbnail
                }
                if ("jpeg".equalsIgnoreCase(reader.getFormatName()) && hasTooManyScans(input)) {
                    return Result.FAILED;
                }
                // the metadata is not used, and its compressed text is not to be inflated
                reader.setInput(input, true, true);
                final ImageReadParam param = reader.getDefaultReadParam();
                final int width = reader.getWidth(0);
                final int height = reader.getHeight(0);
                if (width <= 0 || height <= 0) {
                    return Result.NO_IMAGE;
                }
                if (!fessConfig.validateThumbnailSize(width, height)) {
                    return Result.INVALID_SIZE;
                }
                if ((long) width * height > fessConfig.getThumbnailHtmlImageMaxPixelsAsInteger()) {
                    return Result.INVALID_SIZE;
                }
                final int samplingWidth = width / fessConfig.getThumbnailHtmlImageThumbnailWidthAsInteger();
                final int samplingHeight = height / fessConfig.getThumbnailHtmlImageThumbnailHeightAsInteger();
                param.setSourceSubsampling(samplingWidth <= 0 ? 1 : samplingWidth, samplingHeight <= 0 ? 1 : samplingHeight, 0, 0);
                param.setSourceRegion(new Rectangle(width, height > width ? width : height));
                final BufferedImage image = reader.read(0, param);
                final int thumbnailWidth = fessConfig.getThumbnailHtmlImageThumbnailWidthAsInteger();
                final int thumbnailHeight = (int) ((height > width ? width : height)
                        * fessConfig.getThumbnailHtmlImageThumbnailWidthAsInteger().floatValue() / width);
                final BufferedImage thumbnail = new BufferedImage(thumbnailWidth, thumbnailHeight, image.getType());
                thumbnail.getGraphics()
                        .drawImage(image.getScaledInstance(thumbnailWidth, thumbnailHeight, Image.SCALE_AREA_AVERAGING), 0, 0,
                                thumbnailWidth, thumbnailHeight, null);
                ImageIO.write(thumbnail, fessConfig.getThumbnailHtmlImageFormat(), outputFile);
                image.flush();
                return Result.OK;
            } finally {
                reader.dispose();
            }
        }
        return Result.FAILED;
    }

    /**
     * Checks if the content of the image, whatever its declared MIME type is, is in a format
     * that this generator decodes: PNG, GIF, JPEG, plain BMP or lossy still WebP.
     *
     * @param reader the image reader which was selected for the content
     * @param input the image input stream containing the source image data
     * @return true if the image can be processed
     * @throws IOException if an error occurs while reading the image data
     */
    protected boolean isSupportedFormat(final ImageReader reader, final ImageInputStream input) throws IOException {
        return switch (reader.getFormatName().toLowerCase(Locale.ROOT)) {
        case "png", "gif", "jpeg" -> true;
        case "bmp" -> !hasEmbeddedImage(input);
        case "webp" -> isLossyStillWebp(input);
        default -> false;
        };
    }

    /**
     * Checks if a BMP file wraps a JPEG or PNG image instead of holding a bitmap.
     *
     * @param input the image input stream positioned at the start of a BMP file
     * @return true if the BMP file has an embedded image
     * @throws IOException if an error occurs while reading the header
     */
    private boolean hasEmbeddedImage(final ImageInputStream input) throws IOException {
        final ByteOrder byteOrder = input.getByteOrder();
        input.mark();
        try {
            input.setByteOrder(ByteOrder.LITTLE_ENDIAN);
            input.skipBytes(14); // file header
            if (input.readInt() < 40) {
                return false; // a header without the compression field
            }
            input.skipBytes(12); // width, height, planes and bit count
            final int compression = input.readInt();
            return compression == 4 || compression == 5; // BI_JPEG or BI_PNG
        } finally {
            input.reset();
            input.setByteOrder(byteOrder);
        }
    }

    /**
     * Checks if a WebP file is a lossy still image without transparency. In the extended format,
     * the file also has to contain exactly one frame which fits in its canvas.
     *
     * @param input the image input stream positioned at the start of a WebP file
     * @return true if the file is such an image
     * @throws IOException if an error occurs while reading the file
     */
    private boolean isLossyStillWebp(final ImageInputStream input) throws IOException {
        final ByteOrder byteOrder = input.getByteOrder();
        input.mark();
        try {
            input.setByteOrder(ByteOrder.LITTLE_ENDIAN);
            input.skipBytes(12); // RIFF header
            final String firstChunk = readChunkType(input);
            if ("VP8 ".equals(firstChunk)) {
                return true; // the simple format: the frame is the whole image
            }
            if (!"VP8X".equals(firstChunk)) {
                return false;
            }
            input.skipBytes(8); // chunk size and flags
            final int canvasWidth = read24BitSize(input);
            final int canvasHeight = read24BitSize(input);

            int frames = 0;
            long position = input.getStreamPosition();
            while (true) {
                input.seek(position);
                final String type;
                final long size;
                try {
                    type = readChunkType(input);
                    size = input.readUnsignedInt();
                } catch (final EOFException e) {
                    return frames == 1;
                }
                switch (type) {
                case "VP8 " -> {
                    input.skipBytes(6); // frame tag and start code
                    if ((input.readUnsignedShort() & 0x3fff) > canvasWidth || (input.readUnsignedShort() & 0x3fff) > canvasHeight) {
                        return false;
                    }
                    frames++;
                }
                case "ALPH", "VP8L", "ANIM", "ANMF" -> {
                    return false;
                }
                default -> {
                    // metadata
                }
                }
                position += 8 + size + (size & 1); // chunks are padded to an even size
            }
        } finally {
            input.reset();
            input.setByteOrder(byteOrder);
        }
    }

    private String readChunkType(final ImageInputStream input) throws IOException {
        final byte[] type = new byte[4];
        input.readFully(type);
        return new String(type, StandardCharsets.US_ASCII);
    }

    private int read24BitSize(final ImageInputStream input) throws IOException {
        // stored as the size minus one
        return 1 + input.readUnsignedByte() + (input.readUnsignedByte() << 8) + (input.readUnsignedByte() << 16);
    }

    /**
     * Checks if a JPEG file has more scans than are decoded. Each scan is processed over the whole image,
     * so the number of scans is limited as well as the number of pixels.
     *
     * <p>Every scan starts with the start of scan marker, which the compressed data cannot contain.
     * A marker in embedded data, such as the thumbnail of an Exif segment, is counted too.</p>
     *
     * @param input the image input stream positioned at the start of a JPEG file
     * @return true if the file has more than {@link #MAX_JPEG_SCANS} scans
     * @throws IOException if an error occurs while reading the file
     */
    private boolean hasTooManyScans(final ImageInputStream input) throws IOException {
        input.mark();
        try {
            final byte[] buffer = new byte[8192];
            byte previous = 0;
            int scans = 0;
            int length;
            while ((length = input.read(buffer)) != -1) {
                for (int i = 0; i < length; i++) {
                    if (previous == (byte) 0xff && buffer[i] == (byte) 0xda && ++scans > MAX_JPEG_SCANS) {
                        return true;
                    }
                    previous = buffer[i];
                }
            }
            return false;
        } finally {
            input.reset();
        }
    }

    /**
     * Enumeration representing the possible results of thumbnail image processing.
     */
    protected enum Result {
        /** Thumbnail was successfully generated */
        OK,
        /** Thumbnail generation failed due to processing errors */
        FAILED,
        /** Image dimensions do not meet validation requirements */
        INVALID_SIZE,
        /** No image which can be used was found in the input */
        NO_IMAGE;
    }
}
