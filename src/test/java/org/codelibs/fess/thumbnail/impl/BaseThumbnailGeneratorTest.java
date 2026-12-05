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

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.apache.commons.io.FileUtils;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.codelibs.fess.Constants;
import org.codelibs.fess.crawler.client.CrawlerClient;
import org.codelibs.fess.crawler.client.CrawlerClientFactory;
import org.codelibs.fess.crawler.entity.RequestData;
import org.codelibs.fess.crawler.entity.ResponseData;
import org.codelibs.fess.helper.CrawlingConfigHelper;
import org.codelibs.fess.helper.IndexingHelper;
import org.codelibs.fess.helper.PathMappingHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig;
import org.codelibs.fess.opensearch.config.exentity.DataConfig;
import org.codelibs.fess.opensearch.config.exentity.PathMapping;
import org.codelibs.fess.opensearch.config.exentity.WebConfig;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class BaseThumbnailGeneratorTest extends UnitFessTestCase {

    private TestThumbnailGenerator generator;

    // Test concrete implementation for testing abstract BaseThumbnailGenerator
    private static class TestThumbnailGenerator extends BaseThumbnailGenerator {
        private boolean generateCalled = false;
        private boolean destroyCalled = false;

        @Override
        public boolean generate(String thumbnailId, File outputFile) {
            generateCalled = true;
            return true;
        }

        @Override
        public void destroy() {
            destroyCalled = true;
        }

        public boolean isGenerateCalled() {
            return generateCalled;
        }

        public boolean isDestroyCalled() {
            return destroyCalled;
        }
    }

    @Test
    public void test_isAvailable() {
        // Test default implementation
        generator = new TestThumbnailGenerator();
        assertTrue(generator.isAvailable());
    }

    @Test
    public void test_isTarget() {
        // Test isTarget method
        generator = new TestThumbnailGenerator();
        Map<String, Object> docMap = new HashMap<>();

        // Note: isTarget requires FessConfig which needs container
        // We can only verify the method handles missing container gracefully
        try {
            generator.isTarget(docMap);
        } catch (IllegalStateException e) {
            // Expected when container is not initialized
            assertTrue(e.getMessage().contains("Not initialized"));
        }
    }

    @Test
    public void test_addCondition() {
        // Test adding conditions
        generator = new TestThumbnailGenerator();

        // Test adding single condition
        generator.addCondition("field1", "value1");

        // Test adding multiple conditions for same field
        generator.addCondition("field1", "value2");

        // Test adding conditions for different fields
        generator.addCondition("field2", "pattern.*");

        // Verify conditions can be added without errors
        assertNotNull(generator);
    }

    @Test
    public void test_getName() {
        // Test getName and setName methods
        generator = new TestThumbnailGenerator();

        // Default name should be null
        assertNull(generator.getName());

        // Set and get name
        generator.setName("test-generator");
        assertEquals("test-generator", generator.getName());

        // Change name
        generator.setName("new-name");
        assertEquals("new-name", generator.getName());
    }

    @Test
    public void test_generate() {
        // Test generate method is called correctly
        generator = new TestThumbnailGenerator();
        File outputFile = new File("test.jpg");

        assertFalse(generator.isGenerateCalled());
        assertTrue(generator.generate("id123", outputFile));
        assertTrue(generator.isGenerateCalled());
    }

    @Test
    public void test_destroy() {
        // Test destroy method is called correctly
        generator = new TestThumbnailGenerator();

        assertFalse(generator.isDestroyCalled());
        generator.destroy();
        assertTrue(generator.isDestroyCalled());
    }

    @Test
    public void test_expandPath() {
        // Test expandPath method
        generator = new TestThumbnailGenerator();

        // Test without mappings
        assertEquals("path/to/file", generator.expandPath("path/to/file"));
        assertNull(generator.expandPath(null));

        // Test with exact match mappings (expandPath only replaces exact matches)
        generator.filePathMap.put("${home}/file", "/home/user/file");
        assertEquals("/home/user/file", generator.expandPath("${home}/file"));
        assertEquals("other/path", generator.expandPath("other/path"));

        // Test another exact mapping
        generator.filePathMap.put("${temp}", "/tmp");
        assertEquals("/tmp", generator.expandPath("${temp}"));
        assertEquals("${temp}/file", generator.expandPath("${temp}/file")); // No partial replacement
    }

    @Test
    public void test_directoryNameLength() {
        // Test directoryNameLength setter
        generator = new TestThumbnailGenerator();

        // Default value
        assertEquals(5, generator.directoryNameLength);

        // Set new value
        generator.setDirectoryNameLength(10);
        assertEquals(10, generator.directoryNameLength);

        // Set zero
        generator.setDirectoryNameLength(0);
        assertEquals(0, generator.directoryNameLength);
    }

    @Test
    public void test_maxRedirectCount() {
        // Test maxRedirectCount setter
        generator = new TestThumbnailGenerator();

        // Default value
        assertEquals(10, generator.maxRedirectCount);

        // Set new value
        generator.setMaxRedirectCount(20);
        assertEquals(20, generator.maxRedirectCount);

        // Set zero
        generator.setMaxRedirectCount(0);
        assertEquals(0, generator.maxRedirectCount);
    }

    @Test
    public void test_createTask() {
        // Test createTask method (requires FessConfig)
        generator = new TestThumbnailGenerator();
        Map<String, Object> docMap = new HashMap<>();
        docMap.put("id", "doc123");

        // Since createTask depends on FessConfig, it may not work properly
        // in unit tests without full container
        try {
            generator.createTask("/path/to/thumb.jpg", docMap);
        } catch (Exception e) {
            // Expected when FessConfig is not available
        }
    }

    @Test
    public void test_mimetypePatternMatching() {
        // Test that MIME type patterns work correctly as regex
        // This verifies the fix for SVG thumbnail generation issue
        // where image/svg+xml was not matching due to unescaped + character

        // SVG MIME type - the + must be escaped in regex
        String svgMimetype = "image/svg+xml";
        String svgPatternWrong = "image/svg+xml"; // Wrong: + means "one or more" in regex
        String svgPatternCorrect = "image/svg\\+xml"; // Correct: \\+ matches literal +

        // Verify wrong pattern does NOT match (demonstrates the bug)
        assertFalse(svgMimetype.matches(svgPatternWrong));

        // Verify correct pattern DOES match (demonstrates the fix)
        assertTrue(svgMimetype.matches(svgPatternCorrect));

        // Verify other common MIME types still work (no special chars)
        assertTrue("text/html".matches("text/html"));
        assertTrue("application/pdf".matches("application/pdf"));
        assertTrue("image/jpeg".matches("image/jpeg"));
        assertTrue("image/png".matches("image/png"));
        assertTrue("image/gif".matches("image/gif"));
        assertTrue("image/tiff".matches("image/tiff"));
    }

    @Test
    public void test_addConditionWithSvgMimetype() {
        // Test that addCondition works correctly with SVG MIME type pattern
        // This simulates what happens when the condition is loaded from fess_thumbnail.xml
        generator = new TestThumbnailGenerator();

        // The pattern as it would be loaded from XML: "image/svg\+xml"
        // In XML, a single backslash is passed directly (no Java string escaping)
        // So we use a literal backslash here to simulate XML-loaded value
        String xmlLoadedPattern = "image/svg" + "\\" + "+xml"; // Simulates XML value: image/svg\+xml

        generator.addCondition("mimetype", xmlLoadedPattern);

        // The condition map should store the pattern with a single backslash
        // which is correct for matching literal + in regex
        String svgMimetype = "image/svg+xml";
        assertTrue(svgMimetype.matches(xmlLoadedPattern));
    }

    @Test
    public void test_svgMimetypePatternVariants() {
        // Test different representations of the SVG pattern to understand escaping
        String svgMimetype = "image/svg+xml";

        // Pattern with single backslash (14 chars): should match
        String singleBackslash = "image/svg" + "\\" + "+xml";
        assertEquals("Single backslash pattern should be 14 chars", 14, singleBackslash.length());
        assertTrue(svgMimetype.matches(singleBackslash));

        // Pattern with double backslash (15 chars): should NOT match
        String doubleBackslash = "image/svg" + "\\\\" + "+xml";
        assertEquals("Double backslash pattern should be 15 chars", 15, doubleBackslash.length());
        assertFalse(svgMimetype.matches(doubleBackslash));

        // Pattern with no backslash (13 chars): should NOT match
        String noBackslash = "image/svg+xml";
        assertEquals("No backslash pattern should be 13 chars", 13, noBackslash.length());
        assertFalse(svgMimetype.matches(noBackslash));
    }

    @Test
    public void test_isTarget_withSvgMimetype() {
        // Test isTarget method through actual execution path with SVG MIME type
        // This tests the full flow: addCondition -> isTarget -> conditionMap -> matches
        generator = new TestThumbnailGenerator();

        // Setup mock FessConfig
        FessConfig mockConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getIndexFieldThumbnail() {
                return "thumbnail";
            }
        };
        ComponentUtil.setFessConfig(mockConfig);

        try {
            // Add condition with properly escaped SVG pattern (as loaded from XML)
            // In XML: image/svg\+xml -> Java string: "image/svg\\+xml" -> actual: image/svg\+xml
            String svgPattern = "image/svg" + "\\" + "+xml";
            generator.addCondition("mimetype", svgPattern);

            // Test case 1: SVG MIME type should match
            Map<String, Object> svgDocMap = new HashMap<>();
            svgDocMap.put("thumbnail", "http://example.com/image.svg");
            svgDocMap.put("mimetype", "image/svg+xml");
            assertTrue("SVG MIME type should be target", generator.isTarget(svgDocMap));

            // Test case 2: Different MIME type should not match
            Map<String, Object> pngDocMap = new HashMap<>();
            pngDocMap.put("thumbnail", "http://example.com/image.png");
            pngDocMap.put("mimetype", "image/png");
            assertFalse("PNG MIME type should not be target", generator.isTarget(pngDocMap));

            // Test case 3: Missing thumbnail field should not match
            Map<String, Object> noThumbDocMap = new HashMap<>();
            noThumbDocMap.put("mimetype", "image/svg+xml");
            assertFalse("Doc without thumbnail field should not be target", generator.isTarget(noThumbDocMap));
        } finally {
            ComponentUtil.setFessConfig(null);
        }
    }

    @Test
    public void test_isTarget_withXhtmlMimetype() {
        // Test isTarget with XHTML MIME type (application/xhtml+xml)
        // This tests the pattern used in rule.xml
        generator = new TestThumbnailGenerator();

        FessConfig mockConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getIndexFieldThumbnail() {
                return "thumbnail";
            }
        };
        ComponentUtil.setFessConfig(mockConfig);

        try {
            // Add condition with properly escaped XHTML pattern
            String xhtmlPattern = "application/xhtml" + "\\" + "+xml";
            generator.addCondition("mimetype", xhtmlPattern);

            // Test: XHTML MIME type should match
            Map<String, Object> xhtmlDocMap = new HashMap<>();
            xhtmlDocMap.put("thumbnail", "http://example.com/page.xhtml");
            xhtmlDocMap.put("mimetype", "application/xhtml+xml");
            assertTrue("XHTML MIME type should be target", generator.isTarget(xhtmlDocMap));

            // Test: Plain HTML should not match
            Map<String, Object> htmlDocMap = new HashMap<>();
            htmlDocMap.put("thumbnail", "http://example.com/page.html");
            htmlDocMap.put("mimetype", "text/html");
            assertFalse("HTML MIME type should not be target for XHTML pattern", generator.isTarget(htmlDocMap));
        } finally {
            ComponentUtil.setFessConfig(null);
        }
    }

    @Test
    public void test_isTarget_withRdfMimetype() {
        // Test isTarget with RDF MIME type (application/rdf+xml)
        generator = new TestThumbnailGenerator();

        FessConfig mockConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getIndexFieldThumbnail() {
                return "thumbnail";
            }
        };
        ComponentUtil.setFessConfig(mockConfig);

        try {
            // Add condition with properly escaped RDF pattern
            String rdfPattern = "application/rdf" + "\\" + "+xml";
            generator.addCondition("mimetype", rdfPattern);

            // Test: RDF MIME type should match
            Map<String, Object> rdfDocMap = new HashMap<>();
            rdfDocMap.put("thumbnail", "http://example.com/data.rdf");
            rdfDocMap.put("mimetype", "application/rdf+xml");
            assertTrue("RDF MIME type should be target", generator.isTarget(rdfDocMap));
        } finally {
            ComponentUtil.setFessConfig(null);
        }
    }

    @Test
    public void test_isTarget_withMultipleConditions() {
        // Test isTarget with multiple MIME type patterns (simulating real config)
        generator = new TestThumbnailGenerator();

        FessConfig mockConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getIndexFieldThumbnail() {
                return "thumbnail";
            }
        };
        ComponentUtil.setFessConfig(mockConfig);

        try {
            // Add multiple conditions for same field (like in fess_thumbnail.xml)
            // When same key is added multiple times, patterns are combined with |
            generator.addCondition("mimetype", "image/jpeg");
            generator.addCondition("mimetype", "image/png");
            generator.addCondition("mimetype", "image/svg" + "\\" + "+xml");

            // Test: All configured MIME types should match
            Map<String, Object> jpegDocMap = new HashMap<>();
            jpegDocMap.put("thumbnail", "http://example.com/image.jpg");
            jpegDocMap.put("mimetype", "image/jpeg");
            assertTrue("JPEG should be target", generator.isTarget(jpegDocMap));

            Map<String, Object> pngDocMap = new HashMap<>();
            pngDocMap.put("thumbnail", "http://example.com/image.png");
            pngDocMap.put("mimetype", "image/png");
            assertTrue("PNG should be target", generator.isTarget(pngDocMap));

            Map<String, Object> svgDocMap = new HashMap<>();
            svgDocMap.put("thumbnail", "http://example.com/image.svg");
            svgDocMap.put("mimetype", "image/svg+xml");
            assertTrue("SVG should be target", generator.isTarget(svgDocMap));

            // Test: Non-configured MIME type should not match
            Map<String, Object> gifDocMap = new HashMap<>();
            gifDocMap.put("thumbnail", "http://example.com/image.gif");
            gifDocMap.put("mimetype", "image/gif");
            assertFalse("GIF should not be target (not configured)", generator.isTarget(gifDocMap));
        } finally {
            ComponentUtil.setFessConfig(null);
        }
    }

    @Test
    public void test_isTarget_unescapedPlusDoesNotMatch() {
        // Demonstrate the bug: unescaped + in pattern does NOT match literal +
        generator = new TestThumbnailGenerator();

        FessConfig mockConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getIndexFieldThumbnail() {
                return "thumbnail";
            }
        };
        ComponentUtil.setFessConfig(mockConfig);

        try {
            // Add condition with WRONG pattern (unescaped +)
            // This simulates the bug before the fix
            String wrongPattern = "image/svg+xml"; // + is not escaped
            generator.addCondition("mimetype", wrongPattern);

            // Test: SVG MIME type should NOT match with wrong pattern
            Map<String, Object> svgDocMap = new HashMap<>();
            svgDocMap.put("thumbnail", "http://example.com/image.svg");
            svgDocMap.put("mimetype", "image/svg+xml");
            assertFalse("SVG should NOT match with unescaped + pattern", generator.isTarget(svgDocMap));
        } finally {
            ComponentUtil.setFessConfig(null);
        }
    }

    /**
     * The generator commands are declared as ${path}/generate-thumbnail, so the directories
     * ${path} stands for decide whether a thumbnail is ever produced. An installation unpacked
     * from the ZIP keeps them in its own bin directory, which is neither the packaged location
     * nor on PATH, so that directory is searched first.
     */
    @Test
    public void test_getSearchPathList_startsAtTheInstallationBinDirectory() {
        final String previous = System.getProperty(Constants.FESS_HOME);
        System.setProperty(Constants.FESS_HOME, "/opt/fess-example");
        try {
            final List<String> pathList = new CommandGenerator().getSearchPathList();
            assertEquals(new File("/opt/fess-example", "bin").getAbsolutePath(), pathList.get(0));
            assertTrue(pathList.contains("/usr/share/fess/bin"));
        } finally {
            if (previous == null) {
                System.clearProperty(Constants.FESS_HOME);
            } else {
                System.setProperty(Constants.FESS_HOME, previous);
            }
        }
    }

    /**
     * Without fess.home the packaged location is still searched first, so an RPM or DEB install
     * keeps working.
     */
    @Test
    public void test_getSearchPathList_keepsThePackagedLocation() {
        final String previous = System.getProperty(Constants.FESS_HOME);
        System.clearProperty(Constants.FESS_HOME);
        try {
            assertEquals("/usr/share/fess/bin", new CommandGenerator().getSearchPathList().get(0));
        } finally {
            if (previous != null) {
                System.setProperty(Constants.FESS_HOME, previous);
            }
        }
    }

    /**
     * Windows cannot start the generate-thumbnail shell script, so the batch file next to it is
     * used for the ${path}/generate-thumbnail command there.
     */
    @Test
    public void test_isAvailable_usesBatchFileOnWindows() throws Exception {
        final File binDir = Files.createTempDirectory("thumbnail_bin").toFile();
        try {
            final File script = new File(binDir, "generate-thumbnail");
            final File batchFile = new File(binDir, "generate-thumbnail.bat");
            assertTrue(script.createNewFile());
            assertTrue(batchFile.createNewFile());

            final CommandGenerator windowsGenerator = createCommandGenerator(binDir, true);
            assertTrue(windowsGenerator.isAvailable());
            assertEquals(batchFile.getAbsolutePath(), windowsGenerator.expandPath("${path}/generate-thumbnail"));

            final CommandGenerator unixGenerator = createCommandGenerator(binDir, false);
            assertTrue(unixGenerator.isAvailable());
            assertEquals(script.getAbsolutePath(), unixGenerator.expandPath("${path}/generate-thumbnail"));
        } finally {
            FileUtils.deleteDirectory(binDir);
        }
    }

    /**
     * Without the batch file, the shell script is not used on Windows, so the generator is not
     * registered instead of failing on every document.
     */
    @Test
    public void test_isAvailable_ignoresShellScriptOnWindows() throws Exception {
        final File binDir = Files.createTempDirectory("thumbnail_bin").toFile();
        try {
            assertTrue(new File(binDir, "generate-thumbnail").createNewFile());
            assertFalse(createCommandGenerator(binDir, true).isAvailable());
        } finally {
            FileUtils.deleteDirectory(binDir);
        }
    }

    @Test
    public void test_getCommandSuffixList() {
        assertEquals(List.of(".bat", ".cmd", ".exe"), createCommandGenerator(null, true).getCommandSuffixList());
        assertEquals(List.of(""), createCommandGenerator(null, false).getCommandSuffixList());
    }

    @Test
    public void test_isTarget_logWithoutUserInfo() {
        generator = new TestThumbnailGenerator();
        generator.setName("test");
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public String getIndexFieldThumbnail() {
                return "thumbnail";
            }
        });
        final LogCapturingAppender appender = LogCapturingAppender.attach(BaseThumbnailGenerator.class);
        try {
            final Map<String, Object> docMap = new HashMap<>();
            docMap.put("thumbnail", "http://user:secret@example.com/img/a.png");
            generator.isTarget(docMap);
            final List<String> messages = appender.messagesAt(Level.DEBUG);
            assertTrue(messages.toString(), messages.contains("[test] thumbnail: http://example.com/img/a.png"));
            messages.forEach(m -> assertFalse(m, m.contains("secret")));
        } finally {
            appender.detach();
            ComponentUtil.setFessConfig(null);
        }
    }

    @Test
    public void test_process_noCrawlerClient_logWithoutUserInfo() {
        generator = new TestThumbnailGenerator();
        registerThumbnailDocument("http://user:secret@example.com/img/a.png", new CrawlerClientFactory());
        final LogCapturingAppender appender = LogCapturingAppender.attach(BaseThumbnailGenerator.class);
        try {
            assertFalse(generator.process("doc1", responseData -> true));
            assertEquals(List.of("Generating Thumbnail: http://example.com/img/a.png"), appender.messagesAt(Level.INFO));
            assertEquals(List.of("No CrawlerClient: W1, url: http://example.com/img/a.png"), appender.messagesAt(Level.DEBUG));
            assertNoUserInfo(appender);
        } finally {
            appender.detach();
            clearThumbnailDocument();
        }
    }

    @Test
    public void test_process_failedContent_exceptionWithoutUserInfo() {
        generator = new TestThumbnailGenerator();
        final CrawlerClientFactory clientFactory = new CrawlerClientFactory();
        clientFactory.addClient("http:.*", new CrawlerClient() {
            @Override
            public void setInitParameterMap(final Map<String, Object> params) {
                // nothing
            }

            @Override
            public ResponseData execute(final RequestData data) {
                // the URL actually requested keeps its userinfo
                assertEquals("http://user:secret@example.com/img/a.png", data.getUrl());
                throw new IllegalStateException("connection refused");
            }
        });
        registerThumbnailDocument("http://user:secret@example.com/img/a.png", clientFactory);
        final LogCapturingAppender appender = LogCapturingAppender.attach(BaseThumbnailGenerator.class);
        try {
            assertFalse(generator.process("doc1", responseData -> true));
            final List<LogEvent> warnings = appender.eventsAt(Level.WARN);
            assertEquals(warnings.toString(), 1, warnings.size());
            assertEquals("Failed to process a thumbnail content: http://example.com/img/a.png", warnings.get(0).getThrown().getMessage());
            assertEquals(List.of("Generating Thumbnail: http://example.com/img/a.png"), appender.messagesAt(Level.INFO));
            assertNoUserInfo(appender);
        } finally {
            appender.detach();
            clearThumbnailDocument();
        }
    }

    /** A factory whose client records what it is asked for, answering from the given redirects. */
    private static CrawlerClientFactory recordingFactory(final List<String> requested, final Map<String, String> redirects) {
        final CrawlerClient client = new CrawlerClient() {
            @Override
            public void setInitParameterMap(final Map<String, Object> params) {
                // nothing
            }

            @Override
            public ResponseData execute(final RequestData data) {
                requested.add(data.getUrl());
                final ResponseData responseData = new ResponseData();
                responseData.setUrl(data.getUrl());
                responseData.setRedirectLocation(redirects.get(data.getUrl()));
                return responseData;
            }
        };
        final CrawlerClientFactory factory = new CrawlerClientFactory();
        factory.addClient(".*", client);
        return factory;
    }

    /** What the client of the crawl configuration was asked for when the thumbnail of a document was processed. */
    private List<String> requestedWithTheCrawlConfiguration(final String thumbnailUrl, final String documentUrl, final String configUrls,
            final Map<String, String> redirects) {
        final List<String> requested = new ArrayList<>();
        registerThumbnailDocument(thumbnailUrl, documentUrl, configUrls, false, recordingFactory(requested, redirects));
        try {
            new TestThumbnailGenerator().process("doc1", responseData -> true);
        } finally {
            clearThumbnailDocument();
        }
        return requested;
    }

    @Test
    public void test_process_sameHostAsTheDocument() {
        assertEquals(List.of("http://example.com/img/a.png"),
                requestedWithTheCrawlConfiguration("http://example.com/img/a.png", PAGE_URL, null, Map.of()));
        assertEquals(List.of("HTTP://Example.com:80/a.png"),
                requestedWithTheCrawlConfiguration("HTTP://Example.com:80/a.png", PAGE_URL, null, Map.of()));
        assertEquals(List.of("https://example.com/a.png"),
                requestedWithTheCrawlConfiguration("https://example.com/a.png", PAGE_URL, null, Map.of()));
        assertEquals(List.of("smb://server/share/a.png"),
                requestedWithTheCrawlConfiguration("smb://server/share/a.png", "smb://server/share/a.png", null, Map.of()));
    }

    /** The URL of a document can be rewritten by a path mapping, while the thumbnail keeps the crawled one. */
    @Test
    public void test_process_sameHostAsTheCrawlConfiguration() {
        assertEquals(List.of("file:/data/docs/a.pdf"), requestedWithTheCrawlConfiguration("file:/data/docs/a.pdf",
                "http://intranet.example.com/docs/a.pdf", "file:///data/docs/", Map.of()));
        assertEquals(List.of("http://crawled.example.com/a.png"), requestedWithTheCrawlConfiguration("http://crawled.example.com/a.png",
                "http://public.example.com/page.html", "http://start.example.com/\nhttp://crawled.example.com/", Map.of()));
    }

    @Test
    public void test_process_otherHostIsNotFetched() {
        for (final String thumbnailUrl : List.of("http://other.example.net/a.png", "http://example.com:8080/a.png",
                "http://example.com.other.example.net/a.png", "http://example.com@other.example.net/a.png",
                "http://other.example.net#@example.com/a.png", "//other.example.net/a.png", "file:/etc/a.png", "smb://example.com/a.png",
                // an http authority that URL parsers do not read the same way
                "http://other.example.net@other.example.net@example.com/a.png", "http://other.example.net\\@example.com/a.png",
                "http://other.example.net @example.com/a.png")) {
            assertEquals(thumbnailUrl, List.of(),
                    requestedWithTheCrawlConfiguration(thumbnailUrl, PAGE_URL, "http://example.com/", Map.of()));
        }
        assertEquals(List.of(), requestedWithTheCrawlConfiguration("file:////other/share/a.png", "file:////server/share/page.html",
                "file:////server/share/", Map.of()));
        // no downgrade: what the crawl configuration sends over https is not sent in the clear
        assertEquals(List.of(), requestedWithTheCrawlConfiguration("http://example.com/a.png", "https://example.com/page.html",
                "https://example.com/", Map.of()));
    }

    /** The thumbnail field of a skipped document is cleared, so that it is not queued again on every view. */
    @Test
    public void test_process_skippedThumbnailIsRemovedFromTheDocument() {
        requestedWithTheCrawlConfiguration("http://example.com/a.png", PAGE_URL, null, Map.of());
        assertEquals(List.of(), updatedFields);
        requestedWithTheCrawlConfiguration("http://other.example.net/a.png", PAGE_URL, null, Map.of());
        assertEquals(List.of("thumbnail="), updatedFields);
    }

    /** A file list data store keeps the crawled URL as the thumbnail, and has no URL of its own in its configuration. */
    @Test
    public void test_process_dataStoreDocumentWithMappedUrl() {
        assertEquals(List.of("smb://server/share/a.pdf"),
                requestedOfADataStore("smb://server/share/a.pdf", "http://intranet.example.com/share/a.pdf"));
        assertEquals(List.of(), updatedFields);
        assertEquals(List.of(), requestedOfADataStore("smb://other/share/a.pdf", "http://intranet.example.com/share/a.pdf"));
        assertEquals(List.of(), requestedOfADataStore("http://other.example.net/a.png", PAGE_URL));
    }

    /** As requestedWithTheCrawlConfiguration, for a data store with a path mapping from smb://server/ to the intranet. */
    private List<String> requestedOfADataStore(final String thumbnailUrl, final String documentUrl) {
        final List<String> requested = new ArrayList<>();
        final CrawlerClientFactory clientFactory = recordingFactory(requested, Map.of());
        registerThumbnailDocument(thumbnailUrl, documentUrl, null, false, clientFactory);
        ComponentUtil.register(new CrawlingConfigHelper() {
            @Override
            public CrawlingConfig getCrawlingConfig(final String configId) {
                return new DataConfig() {
                    @Override
                    public CrawlerClientFactory initializeClientFactory(final Supplier<CrawlerClientFactory> creator) {
                        return clientFactory;
                    }
                };
            }
        }, "crawlingConfigHelper");
        ComponentUtil.register(new PathMappingHelper(), "pathMappingHelper");
        final TestThumbnailGenerator generator = new TestThumbnailGenerator() {
            @Override
            protected List<PathMapping> loadCrawlPathMappings() {
                final PathMapping pathMapping = new PathMapping();
                pathMapping.setRegex("smb://server/");
                pathMapping.setReplacement("http://intranet.example.com/");
                pathMapping.setProcessType(Constants.PROCESS_TYPE_CRAWLING);
                return List.of(pathMapping);
            }
        };
        try {
            generator.process("doc1", responseData -> true);
        } finally {
            clearThumbnailDocument();
        }
        return requested;
    }

    @Test
    public void test_process_redirectToOtherHostIsNotFollowed() {
        assertEquals(List.of("http://example.com/a.png"), requestedWithTheCrawlConfiguration("http://example.com/a.png", PAGE_URL, null,
                Map.of("http://example.com/a.png", "http://other.example.net/b.png")));
    }

    @Test
    public void test_process_otherHostIsFetchedWithoutTheCrawlConfigurationWhenEnabled() {
        final List<String> withConfig = new ArrayList<>();
        final List<String> without = new ArrayList<>();
        registerThumbnailDocument("http://example.com/a.png", PAGE_URL, null, true,
                recordingFactory(withConfig, Map.of("http://example.com/a.png", "http://other.example.net/b.png")));
        final TestThumbnailGenerator otherHost = new TestThumbnailGenerator() {
            @Override
            protected CrawlerClientFactory createOtherHostClientFactory(final CrawlingConfig config) {
                return recordingFactory(without, Map.of("http://other.example.net/b.png", "http://example.com/c.png"));
            }
        };
        try {
            assertTrue(otherHost.process("doc1", responseData -> true));
        } finally {
            clearThumbnailDocument();
        }
        assertEquals(List.of("http://example.com/a.png", "http://example.com/c.png"), withConfig);
        assertEquals(List.of("http://other.example.net/b.png"), without);
    }

    @Test
    public void test_process_onlyHttpIsFetchedFromAnotherHost() {
        final List<String> requested = new ArrayList<>();
        registerThumbnailDocument("file:/etc/a.png", PAGE_URL, null, true, recordingFactory(requested, Map.of()));
        try {
            assertFalse(new TestThumbnailGenerator().process("doc1", responseData -> true));
        } finally {
            clearThumbnailDocument();
        }
        assertEquals(List.of(), requested);
    }

    @Test
    public void test_otherHostClientParameters() {
        final WebConfig webConfig = new WebConfig();
        webConfig.setConfigParameter("client.proxyHost=proxy.example.com\nclient.proxyPort=3128\n"
                + "client.proxyUsername=user\nclient.proxyPassword=pass\nclient.robotsTxtEnabled=false\n"
                + "client.accessTimeout=10\nclient.cookies=a");
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public boolean isCrawlerIgnoreRobotsTxt() {
                return false;
            }

            @Override
            public String getUserAgentName() {
                return "Fess/Test";
            }

            @Override
            public String getAppEncryptPropertyPattern() {
                return ".*password|.*key|.*token|.*secret";
            }

            @Override
            public String getAppCipherKey() {
                return "0123456789abcdef";
            }
        });
        try {
            final Map<String, Object> params = new TestThumbnailGenerator().getOtherHostClientParameters(webConfig);
            assertEquals("proxy.example.com", params.get("proxyHost"));
            assertEquals("3128", params.get("proxyPort"));
            assertNotNull(params.get("proxyCredentials"));
            assertEquals("false", params.get("robotsTxtEnabled"));
            assertEquals("Fess/Test", params.get("userAgent"));
            assertEquals(Set.of("proxyHost", "proxyPort", "proxyCredentials", "robotsTxtEnabled", "userAgent"), params.keySet());
        } finally {
            ComponentUtil.setFessConfig(null);
        }
    }

    private void assertNoUserInfo(final LogCapturingAppender appender) {
        for (final LogEvent event : appender.events()) {
            final String message = event.getMessage().getFormattedMessage();
            assertFalse(message, message.contains("secret"));
            if (event.getThrown() != null) {
                assertFalse(event.getThrown().getMessage(), event.getThrown().getMessage().contains("secret"));
            }
        }
    }

    private static final String PAGE_URL = "http://example.com/page.html";

    /** The field updates the registered document has received, as "field=value". */
    private final List<String> updatedFields = new ArrayList<>();

    private void registerThumbnailDocument(final String thumbnailUrl, final CrawlerClientFactory clientFactory) {
        registerThumbnailDocument(thumbnailUrl, PAGE_URL, null, false, clientFactory);
    }

    private void registerThumbnailDocument(final String thumbnailUrl, final String documentUrl, final String configUrls,
            final boolean otherHostEnabled, final CrawlerClientFactory clientFactory) {
        clearThumbnailDocument();
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public String getIndexFieldThumbnail() {
                return "thumbnail";
            }

            @Override
            public String getIndexFieldConfigId() {
                return "config_id";
            }

            @Override
            public String getIndexFieldUrl() {
                return "url";
            }

            @Override
            public boolean isThumbnailFetchOtherHostEnabled() {
                return otherHostEnabled;
            }
        });
        ComponentUtil.register(new SearchEngineClient(), "searchEngineClient");
        ComponentUtil.register(new IndexingHelper() {
            @Override
            public Map<String, Object> getDocument(final SearchEngineClient searchEngineClient, final String id, final String[] fields) {
                final Map<String, Object> doc = new HashMap<>();
                doc.put("thumbnail", thumbnailUrl);
                doc.put("config_id", "W1");
                doc.put("url", documentUrl);
                return doc;
            }

            @Override
            public boolean updateDocument(final SearchEngineClient searchEngineClient, final String id, final String field,
                    final Object value) {
                updatedFields.add(field + "=" + value);
                return true;
            }
        }, "indexingHelper");
        ComponentUtil.register(new CrawlingConfigHelper() {
            @Override
            public CrawlingConfig getCrawlingConfig(final String configId) {
                final WebConfig webConfig = new WebConfig() {
                    @Override
                    public CrawlerClientFactory initializeClientFactory(final Supplier<CrawlerClientFactory> creator) {
                        return clientFactory;
                    }
                };
                webConfig.setUrls(configUrls);
                return webConfig;
            }
        }, "crawlingConfigHelper");
    }

    private void clearThumbnailDocument() {
        // ComponentUtil caches these helpers, and the cache outlives ComponentUtil.register
        clearCachedComponent("indexingHelper");
        clearCachedComponent("crawlingConfigHelper");
        ComponentUtil.setFessConfig(null);
    }

    private static void clearCachedComponent(final String name) {
        try {
            final Field field = ComponentUtil.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(null, null);
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private CommandGenerator createCommandGenerator(final File binDir, final boolean windows) {
        final CommandGenerator commandGenerator = new CommandGenerator() {
            @Override
            protected List<String> getSearchPathList() {
                return List.of(binDir.getAbsolutePath());
            }

            @Override
            protected boolean isWindows() {
                return windows;
            }
        };
        commandGenerator.setGeneratorList(List.of("${path}/generate-thumbnail"));
        return commandGenerator;
    }
}
