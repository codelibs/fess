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
package org.codelibs.fess.crawler.transformer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.ClassUtil;
import org.codelibs.core.lang.FieldUtil;
import org.codelibs.core.misc.Tuple3;
import org.codelibs.fess.Constants;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.crawler.client.fs.FileSystemClient;
import org.codelibs.fess.crawler.client.ftp.FtpClient;
import org.codelibs.fess.crawler.client.smb.SmbClient;
import org.codelibs.fess.crawler.entity.ExtractData;
import org.codelibs.fess.crawler.entity.ResponseData;
import org.codelibs.fess.crawler.entity.ResultData;
import org.codelibs.fess.crawler.exception.CrawlingAccessException;
import org.codelibs.fess.crawler.exception.ExtractException;
import org.codelibs.fess.crawler.exception.MaxLengthExceededException;
import org.codelibs.fess.crawler.extractor.Extractor;
import org.codelibs.fess.crawler.serializer.DataSerializer;
import org.codelibs.fess.helper.CrawlingConfigHelper;
import org.codelibs.fess.helper.CrawlingInfoHelper;
import org.codelibs.fess.helper.DocumentHelper;
import org.codelibs.fess.helper.FileTypeHelper;
import org.codelibs.fess.helper.LabelTypeHelper;
import org.codelibs.fess.helper.LanguageHelper;
import org.codelibs.fess.helper.LabelTypeHelper.LabelTypePattern;
import org.codelibs.fess.helper.PathMappingHelper;
import org.codelibs.fess.helper.ProtocolHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.config.exentity.FileConfig;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

/**
 * Unit tests for {@link AbstractFessFileTransformer}.
 * Tests file transformation logic including content extraction and metadata handling.
 */
public class AbstractFessFileTransformerTest extends UnitFessTestCase {

    private static final String DOCX_MIMETYPE = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private TestableAbstractFessFileTransformer transformer;

    /** Whether the next generated response is one over the size limit. */
    private boolean overMaxContentLength;

    /** The text that the extractor of the next generated response returns. */
    private String extractedContent = "body text";

    private String responseUrl = "http://example.com/doc.pdf";

    private String responseFileName;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        transformer = new TestableAbstractFessFileTransformer();
        transformer.fessConfig = ComponentUtil.getFessConfig();
    }

    @Override
    protected void tearDown(TestInfo testInfo) throws Exception {
        super.tearDown(testInfo);
    }

    @Test
    public void test_transform_nullResponseData() {
        try {
            transformer.transform(null);
            fail("Should throw CrawlingAccessException for null response");
        } catch (final CrawlingAccessException e) {
            assertTrue(e.getMessage().contains("No response body"));
        }
    }

    @Test
    public void test_transform_noResponseBody() {
        final ResponseData responseData = new ResponseData();
        responseData.setUrl("http://example.com/test.pdf");
        // hasResponseBody() returns false when no body is set

        try {
            transformer.transform(responseData);
            fail("Should throw CrawlingAccessException for no response body");
        } catch (final CrawlingAccessException e) {
            assertTrue(e.getMessage().contains("No response body"));
        }
    }

    @Test
    public void test_responseData_basicProperties() {
        final ResponseData responseData = new ResponseData();

        responseData.setUrl("http://example.com/document.pdf");
        assertEquals("http://example.com/document.pdf", responseData.getUrl());

        responseData.setMimeType("application/pdf");
        assertEquals("application/pdf", responseData.getMimeType());

        responseData.setCharSet("UTF-8");
        assertEquals("UTF-8", responseData.getCharSet());

        responseData.setHttpStatusCode(200);
        assertEquals(200, responseData.getHttpStatusCode());

        responseData.setContentLength(12345L);
        assertEquals(12345L, responseData.getContentLength());

        responseData.setSessionId("session-123");
        assertEquals("session-123", responseData.getSessionId());
    }

    @Test
    public void test_responseData_executionTime() {
        final ResponseData responseData = new ResponseData();

        responseData.setExecutionTime(500L);
        assertEquals(500L, responseData.getExecutionTime());
    }

    @Test
    public void test_responseData_parentUrl() {
        final ResponseData responseData = new ResponseData();

        assertNull(responseData.getParentUrl());
        responseData.setParentUrl("http://example.com/parent");
        assertEquals("http://example.com/parent", responseData.getParentUrl());
    }

    @Test
    public void test_responseData_lastModified() {
        final ResponseData responseData = new ResponseData();

        assertNull(responseData.getLastModified());
        final Date now = new Date();
        responseData.setLastModified(now);
        assertEquals(now, responseData.getLastModified());
    }

    @Test
    public void test_metaContentMapping() {
        transformer.metaContentMapping = new HashMap<>();
        transformer.metaContentMapping.put("author", "dc:creator");
        transformer.metaContentMapping.put("title", "dc:title");

        assertEquals(2, transformer.metaContentMapping.size());
        assertEquals("dc:creator", transformer.metaContentMapping.get("author"));
        assertEquals("dc:title", transformer.metaContentMapping.get("title"));
    }

    @Test
    public void test_transformer_name() {
        transformer.setName("TestTransformer");
        assertEquals("TestTransformer", transformer.getName());
    }

    @Test
    public void test_responseData_method() {
        final ResponseData responseData = new ResponseData();

        responseData.setMethod("GET");
        assertEquals("GET", responseData.getMethod());

        responseData.setMethod("POST");
        assertEquals("POST", responseData.getMethod());
    }

    @Test
    public void test_responseData_metaDataMap() {
        final ResponseData responseData = new ResponseData();
        final Map<String, Object> metaDataMap = responseData.getMetaDataMap();
        metaDataMap.put("author", "John Doe");
        metaDataMap.put("keywords", new String[] { "java", "search" });

        assertNotNull(responseData.getMetaDataMap());
        assertEquals(2, responseData.getMetaDataMap().size());
        assertEquals("John Doe", responseData.getMetaDataMap().get("author"));
    }

    @Test
    public void test_fessConfig_crawlingDataEncoding() {
        final FessConfig config = ComponentUtil.getFessConfig();
        final String encoding = config.getCrawlerCrawlingDataEncoding();
        assertNotNull(encoding);
        // Default should be UTF-8 or similar
    }

    @Test
    public void test_fessConfig_ignoreEmptyContent() {
        final FessConfig config = ComponentUtil.getFessConfig();
        // Verify the config returns the expected default value (false)
        assertFalse(config.isCrawlerDocumentFileIgnoreEmptyContent());
    }

    @Test
    public void test_responseData_defaultValues() {
        final ResponseData responseData = new ResponseData();

        assertNull(responseData.getUrl());
        assertNull(responseData.getMimeType());
        assertNull(responseData.getCharSet());
        assertEquals(0, responseData.getHttpStatusCode());
        assertEquals(0, responseData.getContentLength());
    }

    @Test
    public void test_responseData_ruleId() {
        final ResponseData responseData = new ResponseData();

        assertNull(responseData.getRuleId());
        responseData.setRuleId("rule-123");
        assertEquals("rule-123", responseData.getRuleId());
    }

    @Test
    public void test_constants_mappingTypes() {
        assertEquals("array", Constants.MAPPING_TYPE_ARRAY);
        assertEquals("string", Constants.MAPPING_TYPE_STRING);
        assertEquals("long", Constants.MAPPING_TYPE_LONG);
        assertEquals("double", Constants.MAPPING_TYPE_DOUBLE);
        assertEquals("date", Constants.MAPPING_TYPE_DATE);
    }

    /**
     * Testable implementation of AbstractFessFileTransformer for unit testing.
     */
    /**
     * A document whose text cannot be extracted -- because it exceeds the maximum content
     * length, most often -- is still indexed, with no text at all. The crawl is not failed, so
     * no failure url is recorded either, and nothing downstream reports the loss. The warning is
     * the only record of it.
     */
    @Test
    public void test_getExtractData_reportsADocumentIndexedWithoutContent() {
        final Map<String, String> params = new HashMap<>();
        params.put(ExtractData.URL, "file:/share/huge.pdf");
        final Extractor failing = (in, p) -> {
            throw new MaxLengthExceededException("Content length (20000000 bytes) exceeds the maximum allowed length (10485760 bytes).");
        };
        final LogCapturingAppender capture = LogCapturingAppender.attach(AbstractFessFileTransformer.class);
        try {
            final ExtractData extractData = transformer.getExtractData(failing, new ByteArrayInputStream(new byte[0]), params);
            assertTrue(extractData.getContent() == null || extractData.getContent().isEmpty());
            assertTrue(capture.warnings().stream().anyMatch(m -> m.contains("file:/share/huge.pdf")),
                    "the document that lost its content must be named: " + capture.warnings());
        } finally {
            capture.detach();
        }
    }

    /**
     * A broken document is a handled case: the warning names the reason, down to the root cause,
     * and carries no stack trace.
     */
    @Test
    public void test_getExtractData_namesTheReasonWithoutAStackTrace() {
        final Map<String, String> params = new HashMap<>();
        params.put(ExtractData.URL, "file:/share/broken.pdf");
        final Extractor failing = (in, p) -> {
            throw new ExtractException("Failed to load PDF.", new IOException("Missing root object specification in trailer."));
        };
        final LogCapturingAppender capture = LogCapturingAppender.attach(AbstractFessFileTransformer.class);
        try {
            transformer.getExtractData(failing, new ByteArrayInputStream(new byte[0]), params);
            assertEquals(1, capture.eventsAt(Level.WARN).size());
            assertNull(capture.eventsAt(Level.WARN).get(0).getThrown());
            final String message = capture.eventsAt(Level.WARN).get(0).getMessage().getFormattedMessage();
            assertTrue(message.contains("file:/share/broken.pdf"), message);
            assertTrue(message.contains("Failed to load PDF."), message);
            assertTrue(message.contains("Missing root object specification in trailer."), message);
            assertTrue(capture.eventsAt(Level.DEBUG).stream().anyMatch(event -> event.getThrown() != null),
                    "the stack trace stays available at debug level");
        } finally {
            capture.detach();
        }
    }

    /**
     * The warning stays on one line even when the messages of the exceptions span several lines, quotes no
     * password, and names the class of an exception that has no message.
     */
    @Test
    public void test_getExtractionFailureReason() {
        assertEquals("Failed to parse. (java.io.IOException: line 1 line 2)",
                transformer.getExtractionFailureReason(new ExtractException("Failed to parse.", new IOException("line 1\r\nline 2"))));
        assertEquals("Could not read http://example.com/a.pdf",
                transformer.getExtractionFailureReason(new ExtractException("Could not read http://user:secret@example.com/a.pdf")));
        assertEquals("java.lang.IllegalStateException", transformer.getExtractionFailureReason(new IllegalStateException()));
    }

    /** By default a suspected zip bomb is indexed without its content, as other failed extractions are. */
    @Test
    public void test_getExtractData_indexesAZipBombWithoutContentByDefault() {
        assertTrue(ComponentUtil.getFessConfig().isCrawlerIgnoreContentException());
        assertTrue(ComponentUtil.getFessConfig().isCrawlerIgnoreZipBombException());

        final ExtractData extractData = getExtractDataOfAZipBomb();

        assertTrue(StringUtil.isBlank(extractData.getContent()));
    }

    /** The exception is rethrown, so that the crawler records the url as a failure url and does not index it. */
    @Test
    public void test_getExtractData_rethrowsAZipBombWhenZipBombsAreNotIgnored() {
        transformer.fessConfig = configIgnoring(true, false);
        try {
            getExtractDataOfAZipBomb();
            fail("Should rethrow the exception of a suspected zip bomb");
        } catch (final ExtractException e) {
            assertTrue(e.getMessage().contains("reason=zipBombDetected"), e.getMessage());
        }
    }

    @Test
    public void test_getExtractData_rethrowsAZipBombWhenContentExceptionsAreNotIgnored() {
        transformer.fessConfig = configIgnoring(false, true);
        try {
            getExtractDataOfAZipBomb();
            fail("Should rethrow the exception of a suspected zip bomb");
        } catch (final ExtractException e) {
            assertTrue(e.getMessage().contains("reason=zipBombDetected"), e.getMessage());
        }
    }

    private ExtractData getExtractDataOfAZipBomb() {
        final Map<String, String> params = new HashMap<>();
        params.put(ExtractData.URL, "http://example.com/files/bomb.docx");
        final Extractor extractor = (in, p) -> {
            throw new ExtractException("Failed to extract via Tika: reason=zipBombDetected", new IOException("Suspected zip bomb"));
        };
        return transformer.getExtractData(extractor, new ByteArrayInputStream(new byte[0]), params);
    }

    /** The shipped configuration, with the two settings on ignored exceptions replaced. */
    private static FessConfig configIgnoring(final boolean contentException, final boolean zipBombException) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return (FessConfig) Proxy.newProxyInstance(FessConfig.class.getClassLoader(), new Class<?>[] { FessConfig.class },
                (proxy, method, args) -> switch (method.getName()) {
                case "isCrawlerIgnoreContentException" -> contentException;
                case "isCrawlerIgnoreZipBombException" -> zipBombException;
                default -> method.invoke(fessConfig, args);
                });
    }

    /**
     * The message of the exception that transform throws for a document whose text could not be extracted is the first
     * line of the error log of the failure url: it names the reason (a suspected zip bomb here), not a serialization
     * failure, and it has no user name and password of the url.
     */
    @Test
    public void test_transform_failureMessageNamesTheReasonOfAFailedExtraction() {
        transformer.fessConfig = configIgnoring(true, false);
        final ExtractException bomb =
                new ExtractException("Failed to extract via Tika: reason=zipBombDetected", new IOException("Suspected zip bomb"));
        try {
            transformWith((in, p) -> {
                throw bomb;
            }, "http://user:secretpw@example.com/files/bomb.zip");
            fail("Should throw CrawlingAccessException for a document whose text cannot be extracted");
        } catch (final CrawlingAccessException e) {
            assertTrue(e.getMessage().contains("reason=zipBombDetected"), e.getMessage());
            assertTrue(e.getMessage().contains("http://example.com/files/bomb.zip"), e.getMessage());
            assertFalse(e.getMessage().contains("secretpw"), "the message must not carry the password");
            // still wrapped: the error name of the failure url is the class of the cause, as before
            assertTrue(e.getCause() instanceof CrawlingAccessException);
            assertSame(bomb, e.getCause().getCause());
        }
    }

    private Object transformWith(final Extractor extractor, final String url) {
        ComponentUtil.register(new CrawlingInfoHelper(), "crawlingInfoHelper");
        ComponentUtil.register(new PathMappingHelper(), "pathMappingHelper");
        ComponentUtil.register(new CrawlingConfigHelper(), "crawlingConfigHelper");
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        final FileConfig fileConfig = new FileConfig();
        fileConfig.setId("1");
        final String sessionId = ComponentUtil.getCrawlingConfigHelper().store("test", fileConfig);
        final TestableAbstractFessFileTransformer failing = new TestableAbstractFessFileTransformer() {
            @Override
            protected Extractor getExtractor(final ResponseData responseData) {
                return extractor;
            }
        };
        failing.fessConfig = transformer.fessConfig;
        final ResponseData responseData = new ResponseData();
        responseData.setUrl(url);
        responseData.setMimeType("application/zip");
        responseData.setContentLength(9L);
        responseData.setSessionId(sessionId);
        responseData.setResponseBody("body text".getBytes());
        return failing.transform(responseData);
    }

    private Map<String, Object> generateDataWithHeaders(final Map<String, Object> headers) {
        return generateDataWith(headers, null, Map.of(), null);
    }

    private Map<String, Object> generateDataWith(final Map<String, Object> headers, final String configParameter,
            final Map<String, String[]> extractedMetadata, final FessConfig fessConfig) {
        return generateDataWith("application/pdf", headers, configParameter, extractedMetadata, fessConfig);
    }

    /** A file over the size limit comes without its content: it is indexed by its name, and nothing is extracted. */
    @Test
    public void test_generateData_overMaxContentLength() {
        overMaxContentLength = true;
        final LogCapturingAppender capture = LogCapturingAppender.attach(AbstractFessFileTransformer.class);
        try {
            final Map<String, Object> dataMap = generateDataWith("application/pdf", new HashMap<>(), "", new HashMap<>(), null);

            assertFalse(String.valueOf(dataMap.get("content")).contains("body text"), "nothing is extracted");
            assertEquals("doc.pdf", dataMap.get("title"));
            assertEquals("http://example.com/doc.pdf", dataMap.get("url"));
            assertEquals("9", dataMap.get("content_length"));
            assertTrue(capture.warnings().stream().anyMatch(m -> m.contains("http://example.com/doc.pdf") && m.contains("size=9")),
                    "the document that is indexed without its content must be named: " + capture.warnings());
        } finally {
            capture.detach();
        }
    }

    /**
     * The key that skips a document whose text could not be extracted does not apply to a file over the size limit: that
     * one comes without its content on purpose, and is indexed by its name.
     */
    @Test
    public void test_generateData_overMaxContentLength_ignoreEmptyContent() {
        overMaxContentLength = true;
        final Map<String, Object> dataMap =
                generateDataWith("application/pdf", new HashMap<>(), "", new HashMap<>(), createFessConfigIgnoringEmptyContent());

        assertNotNull(dataMap, "the file is indexed by its name");
        assertEquals("doc.pdf", dataMap.get("title"));
        assertEquals("http://example.com/doc.pdf", dataMap.get("url"));
        assertEquals("9", dataMap.get("content_length"));
    }

    /** What the crawler stores for the file over the size limit can be read: the failure was in reading it. */
    @Test
    public void test_transform_overMaxContentLength_ignoreEmptyContent() {
        overMaxContentLength = true;
        final Extraction extraction =
                prepareExtraction("application/pdf", new HashMap<>(), "", new HashMap<>(), createFessConfigIgnoringEmptyContent());
        extraction.transformer().dataSerializer = new DataSerializer();

        final ResultData resultData = extraction.transformer().transform(extraction.responseData());

        assertNotNull(resultData.getRawData());
        assertTrue(resultData.getData().length > 0);
    }

    /** A document whose text is blank is still skipped when the key is on, and kept when it is off. */
    @Test
    public void test_generateData_blankContent_ignoreEmptyContent() {
        extractedContent = " ";
        assertNull(generateDataWith("application/pdf", new HashMap<>(), "", new HashMap<>(), createFessConfigIgnoringEmptyContent()));

        assertNotNull(generateDataWith("application/pdf", new HashMap<>(), "", new HashMap<>(), null));
    }

    /** The skipped document gives no result, so that the crawler skips it instead of recording a failure. */
    @Test
    public void test_transform_blankContent_ignoreEmptyContent() {
        extractedContent = " ";
        final Extraction extraction =
                prepareExtraction("application/pdf", new HashMap<>(), "", new HashMap<>(), createFessConfigIgnoringEmptyContent());
        extraction.transformer().dataSerializer = new DataSerializer();

        assertNull(extraction.transformer().transform(extraction.responseData()));
    }

    @Test
    public void test_generateData_content_ignoreEmptyContent() {
        assertNotNull(generateDataWith("application/pdf", new HashMap<>(), "", new HashMap<>(), createFessConfigIgnoringEmptyContent()));
    }

    private Map<String, Object> generateDataWith(final String mimeType, final Map<String, Object> headers, final String configParameter,
            final Map<String, String[]> extractedMetadata, final FessConfig fessConfig) {
        final Extraction extraction = prepareExtraction(mimeType, headers, configParameter, extractedMetadata, fessConfig);
        return extraction.transformer().generateData(extraction.responseData());
    }

    /** What a transformer is given to extract: the transformer, with the components it needs registered, and a response. */
    private record Extraction(TestableAbstractFessFileTransformer transformer, ResponseData responseData) {
    }

    private Extraction prepareExtraction(final String mimeType, final Map<String, Object> headers, final String configParameter,
            final Map<String, String[]> extractedMetadata, final FessConfig fessConfig) {
        ComponentUtil.register(new CrawlingInfoHelper(), "crawlingInfoHelper");
        ComponentUtil.register(new PathMappingHelper(), "pathMappingHelper");
        ComponentUtil.register(new CrawlingConfigHelper(), "crawlingConfigHelper");
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        final FileTypeHelper fileTypeHelper = new FileTypeHelper();
        fileTypeHelper.add("application/pdf", "pdf");
        fileTypeHelper.add(DOCX_MIMETYPE, "word");
        ComponentUtil.register(fileTypeHelper, "fileTypeHelper");
        ComponentUtil.register(new DocumentHelper(), "documentHelper");
        final LabelTypeHelper labelTypeHelper = new LabelTypeHelper();
        final Field patternList = ClassUtil.getDeclaredField(LabelTypeHelper.class, "labelTypePatternList");
        patternList.setAccessible(true);
        FieldUtil.set(patternList, labelTypeHelper, new ArrayList<LabelTypePattern>());
        ComponentUtil.register(labelTypeHelper, "labelTypeHelper");
        ComponentUtil.register(new ProtocolHelper(), "protocolHelper");
        ComponentUtil.register(new LanguageHelper() {
            @Override
            public String detectLanguage(final String content) {
                return null;
            }
        }, "languageHelper");
        final FileConfig fileConfig = new FileConfig();
        fileConfig.setId("1");
        fileConfig.setConfigParameter(configParameter);
        final String sessionId = ComponentUtil.getCrawlingConfigHelper().store("test", fileConfig);

        final TestableAbstractFessFileTransformer extracting = new TestableAbstractFessFileTransformer() {
            @Override
            protected Extractor getExtractor(final ResponseData responseData) {
                return (in, params) -> {
                    final ExtractData extractData = new ExtractData(extractedContent);
                    extractedMetadata.forEach(extractData::putValues);
                    return extractData;
                };
            }

            @Override
            protected List<String> getRoleTypes(final ResponseData responseData) {
                return new ArrayList<>();
            }
        };
        extracting.fessConfig = fessConfig != null ? fessConfig : ComponentUtil.getFessConfig();

        final ResponseData responseData = new ResponseData();
        responseData.setUrl(responseUrl);
        responseData.setFileName(responseFileName);
        responseData.setMimeType(mimeType);
        responseData.setCharSet("UTF-8");
        responseData.setContentLength(9L);
        responseData.setSessionId(sessionId);
        responseData.setResponseBody("body text".getBytes());
        responseData.setOverMaxContentLength(overMaxContentLength);
        addHeaders(responseData, headers);
        return new Extraction(extracting, responseData);
    }

    /** Adds the headers as a crawler client does; a List value is a header that the response repeats, one line per element. */
    /** The name that the client tells is the file name of the document, and its title when it has none. */
    @Test
    public void test_generateData_fileNameOfClient() {
        responseUrl = "http://example.com/download?id=123";
        responseFileName = "Annual Report.pdf";
        final Map<String, Object> dataMap = generateDataWithHeaders(Map.of());
        assertEquals("Annual Report.pdf", dataMap.get("title"));
        assertEquals("Annual Report.pdf", dataMap.get("filename"));
        assertEquals(responseUrl, dataMap.get("url"));
    }

    @Test
    public void test_generateData_fileNameOfUrlWhenClientTellsNone() {
        responseUrl = "http://example.com/download?id=123";
        final Map<String, Object> dataMap = generateDataWithHeaders(Map.of());
        assertEquals("download", dataMap.get("title"));
        assertEquals("download", dataMap.get("filename"));
    }

    @Test
    public void test_generateData_fileNameOfClientForUrlWithTrailingSlash() {
        responseUrl = "http://example.com/dir/";
        responseFileName = "report.pdf";
        assertEquals("report.pdf", generateDataWithHeaders(Map.of()).get("title"));
    }

    @Test
    public void test_generateData_extractedTitleBeforeFileName() {
        responseFileName = "report.pdf";
        final FessConfig config =
                createFessConfig(true, true, Map.of("dc:title", new Tuple3<>("title", Constants.MAPPING_TYPE_STRING, null)));
        final Map<String, Object> dataMap = generateDataWith(Map.of(), null, Map.of("dc:title", new String[] { "Original title" }), config);
        assertEquals("Original title", dataMap.get("title"));
        assertEquals("report.pdf", dataMap.get("filename"));
    }

    @Test
    public void test_getResourceName_fileNameOfClient() {
        final ResponseData responseData = new ResponseData();
        responseData.setUrl("http://example.com/download?id=123");
        responseData.setFileName("report.pdf");
        assertEquals("report.pdf", new TestableAbstractFessFileTransformer().getResourceName(responseData));
    }

    private static void addHeaders(final ResponseData responseData, final Map<String, Object> headers) {
        headers.forEach((name, value) -> {
            if (value instanceof final List<?> lines) {
                for (final Object line : lines) {
                    responseData.addMetaData(name, line);
                    responseData.addHeader(name, line.toString());
                }
            } else {
                responseData.addMetaData(name, value);
            }
        });
    }

    @Test
    public void test_generateData_storesEtagVerbatim() {
        assertEquals("W/\"abc\"", generateDataWithHeaders(Map.of("ETag", "W/\"abc\"")).get("etag"));
    }

    @Test
    public void test_generateData_storesEtagFromLowerCaseHeader() {
        assertEquals("\"v1\"", generateDataWithHeaders(Map.of("etag", "\"v1\"")).get("etag"));
    }

    @Test
    public void test_generateData_noEtagHeader_noEtagField() {
        assertFalse(generateDataWithHeaders(Map.of()).containsKey("etag"));
    }

    @Test
    public void test_generateData_smbOwner_indexesAccountName() {
        final Map<String, Object> dataMap =
                generateDataWith(Map.of(SmbClient.SMB_OWNER_ATTRIBUTES, new String[] { "alice", "CORP" }), null, Map.of(), null);
        assertEquals("alice", dataMap.get("owner"));
        // no last author in the document metadata, so the owner is the fallback
        assertEquals("alice", dataMap.get("last_modifier"));
    }

    @Test
    public void test_generateData_smb1Owner_indexesAccountName() {
        final Map<String, Object> dataMap = generateDataWith(
                Map.of(org.codelibs.fess.crawler.client.smb1.SmbClient.SMB_OWNER_ATTRIBUTES, new String[] { "bob", "CORP" }), null,
                Map.of(), null);
        assertEquals("bob", dataMap.get("owner"));
    }

    @Test
    public void test_generateData_fileOwner_removesDomainPrefix() {
        final Map<String, Object> dataMap = generateDataWith(Map.of(FileSystemClient.FS_FILE_USER, "CORP\\carol"), null, Map.of(), null);
        assertEquals("carol", dataMap.get("owner"));
    }

    @Test
    public void test_generateData_posixFileOwner() {
        assertEquals("dave", generateDataWith(Map.of(FileSystemClient.FS_FILE_USER, "dave"), null, Map.of(), null).get("owner"));
    }

    @Test
    public void test_generateData_ftpOwner() {
        assertEquals("erin", generateDataWith(Map.of(FtpClient.FTP_FILE_USER, "erin"), null, Map.of(), null).get("owner"));
    }

    @Test
    public void test_generateData_blankOwner_noOwnerField() {
        final Map<String, Object> dataMap = generateDataWith(Map.of(FileSystemClient.FS_FILE_USER, " "), null, Map.of(), null);
        assertFalse(dataMap.containsKey("owner"));
        assertFalse(dataMap.containsKey("last_modifier"));
    }

    @Test
    public void test_generateData_noOwnerMetadata_noOwnerFields() {
        final Map<String, Object> dataMap = generateDataWithHeaders(Map.of());
        assertFalse(dataMap.containsKey("owner"));
        assertFalse(dataMap.containsKey("last_modifier"));
    }

    @Test
    public void test_generateData_lastAuthorMetadata_isLastModifier() {
        final Map<String, Object> dataMap = generateDataWith(Map.of(FileSystemClient.FS_FILE_USER, "dave"), null,
                Map.of("meta:last-author", new String[] { "", " Taro Yamada " }), null);
        assertEquals("dave", dataMap.get("owner"));
        assertEquals("Taro Yamada", dataMap.get("last_modifier"));
    }

    @Test
    public void test_generateData_lastAuthorMetadata_withoutOwner() {
        final Map<String, Object> dataMap =
                generateDataWith(Map.of(), null, Map.of("meta:last-author", new String[] { "Taro Yamada" }), null);
        assertFalse(dataMap.containsKey("owner"));
        assertEquals("Taro Yamada", dataMap.get("last_modifier"));
    }

    @Test
    public void test_generateData_ownerDisabledByConfigParameter() {
        final Map<String, Object> dataMap =
                generateDataWith(Map.of(FileSystemClient.FS_FILE_USER, "dave"), "config.owner.enabled=false", Map.of(), null);
        assertFalse(dataMap.containsKey("owner"));
        // a disabled owner is not used as the fallback either
        assertFalse(dataMap.containsKey("last_modifier"));
    }

    @Test
    public void test_generateData_ownerDisabled_lastAuthorStillIndexed() {
        final Map<String, Object> dataMap = generateDataWith(Map.of(FileSystemClient.FS_FILE_USER, "dave"), "config.owner.enabled=false",
                Map.of("meta:last-author", new String[] { "Taro Yamada" }), null);
        assertFalse(dataMap.containsKey("owner"));
        assertEquals("Taro Yamada", dataMap.get("last_modifier"));
    }

    @Test
    public void test_generateData_lastModifierDisabledByConfigParameter() {
        final Map<String, Object> dataMap = generateDataWith(Map.of(FileSystemClient.FS_FILE_USER, "dave"),
                "config.last.modifier.enabled=false", Map.of("meta:last-author", new String[] { "Taro Yamada" }), null);
        assertEquals("dave", dataMap.get("owner"));
        assertFalse(dataMap.containsKey("last_modifier"));
    }

    @Test
    public void test_generateData_disabledByFessConfig() {
        final FessConfig fessConfig = createFessConfig(false, false, Map.of());
        final Map<String, Object> dataMap = generateDataWith(Map.of(FileSystemClient.FS_FILE_USER, "dave"), null,
                Map.of("meta:last-author", new String[] { "Taro Yamada" }), fessConfig);
        assertFalse(dataMap.containsKey("owner"));
        assertFalse(dataMap.containsKey("last_modifier"));
    }

    @Test
    public void test_generateData_configParameterOverridesFessConfig() {
        final FessConfig fessConfig = createFessConfig(false, false, Map.of());
        final Map<String, Object> dataMap = generateDataWith(Map.of(FileSystemClient.FS_FILE_USER, "dave"),
                "config.owner.enabled=true\nconfig.last.modifier.enabled=true", Map.of(), fessConfig);
        assertEquals("dave", dataMap.get("owner"));
        assertEquals("dave", dataMap.get("last_modifier"));
    }

    @Test
    public void test_generateData_mappedMetadataIsKept() {
        final FessConfig fessConfig =
                createFessConfig(true, true, Map.of("dc:creator", new Tuple3<>("owner", Constants.MAPPING_TYPE_STRING, null),
                        "custom:modifier", new Tuple3<>("last_modifier", Constants.MAPPING_TYPE_STRING, null)));
        final Map<String, Object> dataMap = generateDataWith(Map.of(FileSystemClient.FS_FILE_USER, "dave"), null,
                Map.of("dc:creator", new String[] { "Hanako" }, "custom:modifier", new String[] { "Jiro" }), fessConfig);
        assertEquals("Hanako", dataMap.get("owner"));
        assertEquals("Jiro", dataMap.get("last_modifier"));
    }

    @Test
    public void test_generateData_sameMetadataValueUnderSeveralNames_isAddedToContentOnce() {
        final Map<String, String[]> metadata = new HashMap<>();
        metadata.put("dc:description", new String[] { "Lighthouse on the northern cliff" });
        metadata.put("Exif IFD0:Image Description", new String[] { "Lighthouse on the northern cliff" });
        metadata.put("Exif IFD0:Artist", new String[] { "R1510 photographer" });
        final String content = (String) generateDataWith(Map.of(), null, metadata, null).get("content");
        assertEquals(1, content.split("Lighthouse on the northern cliff", -1).length - 1, content);
        assertEquals(1, content.split("R1510 photographer", -1).length - 1, content);
    }

    @Test
    public void test_generateData_repeatedValueInMultiValuedMetadata_isAddedToContentOnce() {
        final Map<String, String[]> metadata = new HashMap<>();
        metadata.put("dc:subject", new String[] { "harbour", "lighthouse" });
        metadata.put("Exif IFD0:Image Description", new String[] { "lighthouse" });
        final String content = (String) generateDataWith(Map.of(), null, metadata, null).get("content");
        assertEquals(1, content.split("lighthouse", -1).length - 1, content);
        assertTrue(content.contains("harbour"), content);
    }

    private static FessConfig createFessConfig(final boolean ownerEnabled, final boolean lastModifierEnabled,
            final Map<String, Tuple3<String, String, String>> metadataNameMappings) {
        // Delegate every call to the real configuration except the ones under test.
        final FessConfig real = ComponentUtil.getFessConfig();
        return (FessConfig) Proxy.newProxyInstance(FessConfig.class.getClassLoader(), new Class<?>[] { FessConfig.class },
                (proxy, method, args) -> {
                    switch (method.getName()) {
                    case "isCrawlerDocumentFileOwnerEnabled":
                        return ownerEnabled;
                    case "isCrawlerDocumentFileLastModifierEnabled":
                        return lastModifierEnabled;
                    case "getCrawlerMetadataNameMapping":
                        return metadataNameMappings.get(args[0]);
                    default:
                        try {
                            return method.invoke(real, args);
                        } catch (final InvocationTargetException e) {
                            throw e.getCause();
                        }
                    }
                });
    }

    private static FessConfig createFessConfigIgnoringEmptyContent() {
        // Delegate every call to the real configuration except the key under test.
        final FessConfig real = ComponentUtil.getFessConfig();
        return (FessConfig) Proxy.newProxyInstance(FessConfig.class.getClassLoader(), new Class<?>[] { FessConfig.class },
                (proxy, method, args) -> {
                    if ("isCrawlerDocumentFileIgnoreEmptyContent".equals(method.getName())) {
                        return true;
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (final InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    private Object indexingTargetOf(final Map<String, Object> headers, final String configParameter) {
        return generateDataWith(headers, configParameter, Map.of(), null).get(Constants.INDEXING_TARGET);
    }

    @Test
    public void test_generateData_xRobotsTagNoindex_isNotIndexed() {
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", "noindex"), null));
        assertEquals("false", indexingTargetOf(Map.of("x-robots-tag", "NoIndex, nofollow"), null));
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", "none"), null));
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", " NONE "), null));
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", "noarchive, noindex"), null));
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", "max-image-preview:none, noindex"), null));
        // directives separated by a space only, as FessXpathTransformer accepts them for HTML
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", "noindex nofollow"), null));
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", "nofollow noindex"), null));
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", "noarchive, nofollow none"), null));
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", "nofollow\t noindex"), null));
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", "  NOINDEX   NOFOLLOW  "), null));
    }

    @Test
    public void test_generateData_xRobotsTagWithoutNoindex_isIndexed() {
        assertEquals("true", indexingTargetOf(Map.of(), null));
        assertEquals("true", indexingTargetOf(Map.of("X-Robots-Tag", "nofollow"), null));
        assertEquals("true", indexingTargetOf(Map.of("X-Robots-Tag", "noarchive"), null));
        assertEquals("true", indexingTargetOf(Map.of("X-Robots-Tag", "noarchive, nosnippet"), null));
        assertEquals("true", indexingTargetOf(Map.of("X-Robots-Tag", "max-image-preview:none"), null));
        assertEquals("true", indexingTargetOf(Map.of("X-Robots-Tag", "max-snippet:-1, max-video-preview: none"), null));
        assertEquals("true", indexingTargetOf(Map.of("X-Robots-Tag", "unavailable_after: 25 Jun 2030 15:00:00 PST"), null));
        assertEquals("true", indexingTargetOf(Map.of("X-Robots-Tag", "nofollow noarchive"), null));
    }

    @Test
    public void test_generateData_xRobotsTagForAnotherBot_isIndexed() {
        assertEquals("true", indexingTargetOf(Map.of("X-Robots-Tag", "googlebot: noindex"), null));
        assertEquals("true", indexingTargetOf(Map.of("X-Robots-Tag", "otherbot: noindex, none"), null));
        assertEquals("true", indexingTargetOf(Map.of("X-Robots-Tag", "otherbot: noindex nofollow"), null));
    }

    @Test
    public void test_generateData_repeatedXRobotsTag_eachLineIsARule() {
        // a noindex in an earlier line is not lost
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", List.of("noindex", "nofollow")), null));
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", List.of("noarchive", "noindex")), null));
        // the rule of another crawler covers its own line only
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", List.of("googlebot: nofollow", "noindex")), null));
        assertEquals("true", indexingTargetOf(Map.of("X-Robots-Tag", List.of("googlebot: noindex", "nofollow")), null));
        assertEquals("true", indexingTargetOf(Map.of("X-Robots-Tag", List.of("googlebot: noindex", "otherbot: none")), null));
    }

    @Test
    public void test_generateData_xRobotsTagNoindex_ignoredByConfigParameter() {
        assertEquals("true", indexingTargetOf(Map.of("X-Robots-Tag", "noindex"), "config.ignore.robots.tags=true"));
        assertEquals("false", indexingTargetOf(Map.of("X-Robots-Tag", "noindex"), "config.ignore.robots.tags=false"));
    }

    private Map<String, Object> generateDataWithType(final String mimeType, final String... detectedTypes) {
        return generateDataWith(mimeType, Map.of(), null,
                detectedTypes.length == 0 ? Map.of() : Map.of(ExtractData.CONTENT_TYPE, detectedTypes), null);
    }

    @Test
    public void test_generateData_octetStream_indexesDetectedType() {
        final Map<String, Object> dataMap = generateDataWithType("application/octet-stream", DOCX_MIMETYPE);
        assertEquals(DOCX_MIMETYPE, dataMap.get("mimetype"));
        assertEquals("word", dataMap.get("filetype"));
    }

    @Test
    public void test_generateData_octetStream_dropsParametersOfDetectedType() {
        assertEquals("text/plain", generateDataWithType("application/octet-stream", "text/plain; charset=UTF-8").get("mimetype"));
    }

    @Test
    public void test_generateData_octetStream_keptWhenNothingMoreSpecificIsDetected() {
        assertEquals("application/octet-stream", generateDataWithType("application/octet-stream").get("mimetype"));
        assertEquals("application/octet-stream",
                generateDataWithType("application/octet-stream", "application/octet-stream").get("mimetype"));
        assertEquals("application/octet-stream", generateDataWithType("application/octet-stream", " ").get("mimetype"));
    }

    @Test
    public void test_generateData_specificResponseType_isKept() {
        final Map<String, Object> dataMap = generateDataWithType("application/pdf", DOCX_MIMETYPE);
        assertEquals("application/pdf", dataMap.get("mimetype"));
        assertEquals("pdf", dataMap.get("filetype"));
    }

    @Test
    public void test_normalizeOwner() {
        final TestableAbstractFessFileTransformer transformer = new TestableAbstractFessFileTransformer();
        assertNull(transformer.normalizeOwner(null));
        assertNull(transformer.normalizeOwner(""));
        assertNull(transformer.normalizeOwner("CORP\\"));
        assertEquals("alice", transformer.normalizeOwner(" alice "));
        assertEquals("alice", transformer.normalizeOwner("CORP\\alice"));
        assertEquals("1000", transformer.normalizeOwner("1000"));
    }

    @Test
    public void test_isConfigEnabled() {
        final TestableAbstractFessFileTransformer transformer = new TestableAbstractFessFileTransformer();
        assertTrue(transformer.isConfigEnabled(null, "owner.enabled", true));
        assertFalse(transformer.isConfigEnabled(Map.of(), "owner.enabled", false));
        assertFalse(transformer.isConfigEnabled(Map.of("owner.enabled", "false"), "owner.enabled", true));
        assertTrue(transformer.isConfigEnabled(Map.of("owner.enabled", " TRUE "), "owner.enabled", false));
        assertTrue(transformer.isConfigEnabled(Map.of("owner.enabled", " "), "owner.enabled", true));
    }

    private static class TestableAbstractFessFileTransformer extends AbstractFessFileTransformer {

        private static final Logger logger = LogManager.getLogger(TestableAbstractFessFileTransformer.class);

        @Override
        protected Extractor getExtractor(final ResponseData responseData) {
            return null; // Return null for testing
        }

        @Override
        public Logger getLogger() {
            return logger;
        }

        @Override
        public FessConfig getFessConfig() {
            return fessConfig;
        }
    }

    @Test
    public void test_getSiteOnFile_omitsTheUserInfo() {
        assertEquals("\\\\server\\share\\a.txt", transformer.getSiteOnFile("smb://user:secret@server/share/a.txt", "UTF-8"));
        assertEquals("\\\\server\\share\\a.txt", transformer.getSiteOnFile("smb1://user:secret@server/share/a.txt", "UTF-8"));
        assertEquals("server/a.txt", transformer.getSiteOnFile("ftp://user:secret@server/a.txt", "UTF-8"));
    }
}
