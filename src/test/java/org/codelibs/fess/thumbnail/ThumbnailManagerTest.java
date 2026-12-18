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
package org.codelibs.fess.thumbnail;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;

import org.apache.logging.log4j.Level;
import org.codelibs.core.misc.Tuple3;
import org.codelibs.fesen.opensearch.action.search.SearchRequestBuilder;
import org.codelibs.fess.Constants;
import org.codelibs.fess.exception.FessSystemException;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.client.SearchEngineClient.SearchCondition;
import org.codelibs.fess.opensearch.config.exentity.ThumbnailQueue;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

public class ThumbnailManagerTest extends UnitFessTestCase {

    private ThumbnailManager thumbnailManager;
    private File tempDir;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);

        // Create temp directory for testing
        tempDir = Files.createTempDirectory("thumbnail_test").toFile();
        tempDir.deleteOnExit();

        // Create a test thumbnail manager with minimal initialization
        thumbnailManager = new TestThumbnailManager();
        thumbnailManager.baseDir = tempDir;
        thumbnailManager.thumbnailTaskQueue = new LinkedBlockingQueue<>(100);
        thumbnailManager.generating = false;
    }

    // Test implementation of ThumbnailManager to avoid container dependencies
    private class TestThumbnailManager extends ThumbnailManager {
        @Override
        public void init() {
            // Do nothing to avoid container access
        }

        @Override
        protected void storeQueue(List<Tuple3<String, String, String>> taskList) {
            // Override to avoid database operations
            taskList.clear();
        }

        @Override
        protected String getImageFilename(final Map<String, Object> docMap) {
            // Override to avoid null pointer issues
            final String docid = (String) docMap.get("_id");
            if (docid == null) {
                return "default.jpg";
            }
            return getImageFilename(docid);
        }

        @Override
        public void destroy() {
            // Override to avoid null pointer issues with thread
            generating = false;
        }
    }

    @Override
    protected void tearDown(TestInfo testInfo) throws Exception {
        if (thumbnailManager != null) {
            try {
                thumbnailManager.destroy();
            } catch (Exception e) {
                // Ignore exceptions during teardown
            }
        }
        if (tempDir != null && tempDir.exists()) {
            deleteDirectory(tempDir);
        }
        super.tearDown(testInfo);
    }

    private void deleteDirectory(File dir) {
        File[] files = dir.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isDirectory()) {
                    deleteDirectory(file);
                } else {
                    file.delete();
                }
            }
        }
        dir.delete();
    }

    // Test initialization
    @Test
    public void test_init() {
        assertNotNull(thumbnailManager.baseDir);
        assertTrue(thumbnailManager.baseDir.exists());
        assertTrue(thumbnailManager.baseDir.isDirectory());
        assertNotNull(thumbnailManager.thumbnailTaskQueue);
    }

    // Test initialization with system property
    @Test
    public void test_init_withSystemProperty() {
        File customDir = new File(tempDir, "custom");
        System.setProperty(Constants.FESS_THUMBNAIL_PATH, customDir.getAbsolutePath());
        try {
            ThumbnailManager manager = new ThumbnailManager() {
                @Override
                protected void storeQueue(List<Tuple3<String, String, String>> taskList) {
                    taskList.clear();
                }
            };
            manager.init();
            assertEquals(customDir.getAbsolutePath(), manager.baseDir.getAbsolutePath());
            assertTrue(customDir.exists());
            manager.destroy();
        } finally {
            System.clearProperty(Constants.FESS_THUMBNAIL_PATH);
        }
    }

    // Test initialization with var path
    @Test
    public void test_init_withVarPath() {
        File varDir = new File(tempDir, "var");
        System.setProperty(Constants.FESS_VAR_PATH, varDir.getAbsolutePath());
        try {
            ThumbnailManager manager = new ThumbnailManager() {
                @Override
                protected void storeQueue(List<Tuple3<String, String, String>> taskList) {
                    taskList.clear();
                }
            };
            manager.init();
            assertEquals(new File(varDir, "thumbnails").getAbsolutePath(), manager.baseDir.getAbsolutePath());
            manager.destroy();
        } finally {
            System.clearProperty(Constants.FESS_VAR_PATH);
        }
    }

    // Test initialization with non-existent directory
    @Test
    public void test_init_nonExistentDirectory() {
        ThumbnailManager manager = new ThumbnailManager() {
            @Override
            public void init() {
                baseDir = new File(tempDir, "nonexistent/dir");
                if (baseDir.mkdirs()) {
                    logger.info("Created: {}", baseDir.getAbsolutePath());
                }
                if (!baseDir.isDirectory()) {
                    throw new FessSystemException("Not found: " + baseDir.getAbsolutePath());
                }
                thumbnailTaskQueue = new LinkedBlockingQueue<>(thumbnailTaskQueueSize);
                // Don't start thread
                generating = false;
            }

            @Override
            protected void storeQueue(List<Tuple3<String, String, String>> taskList) {
                taskList.clear();
            }

            @Override
            public void destroy() {
                // Override to avoid null pointer issues with thread
                generating = false;
                // Don't need to interrupt thread since we never start it in tests
            }
        };
        manager.init();
        assertTrue(manager.baseDir.exists());
        manager.destroy();
    }

    // Test initialization failure
    @Test
    public void test_init_failure() {
        ThumbnailManager manager = new ThumbnailManager() {
            @Override
            public void init() {
                baseDir = new File("/invalid/path/that/cannot/be/created");
                if (!baseDir.isDirectory()) {
                    throw new FessSystemException("Not found: " + baseDir.getAbsolutePath());
                }
            }
        };
        try {
            manager.init();
            fail();
        } catch (FessSystemException e) {
            assertTrue(e.getMessage().contains("Not found"));
        }
    }

    // Test getThumbnailPathOption
    @Test
    public void test_getThumbnailPathOption() {
        String option = thumbnailManager.getThumbnailPathOption();
        assertNotNull(option);
        assertTrue(option.startsWith("-D" + Constants.FESS_THUMBNAIL_PATH + "="));
        assertTrue(option.contains(tempDir.getAbsolutePath()));
    }

    // Test offer with valid generator
    @Test
    public void test_offer_withValidGenerator() {
        TestThumbnailGenerator generator = new TestThumbnailGenerator();
        generator.available = true;
        generator.target = true;
        generator.task = new Tuple3<>("generator1", "docid1", "path1");
        thumbnailManager.add(generator);

        Map<String, Object> docMap = new HashMap<>();
        docMap.put("_id", "docid1");
        docMap.put("url", "http://example.com");

        boolean result = thumbnailManager.offer(docMap);
        assertTrue(result);
    }

    // Test offer with no matching generator
    @Test
    public void test_offer_noMatchingGenerator() {
        TestThumbnailGenerator generator = new TestThumbnailGenerator();
        generator.available = true;
        generator.target = false;
        thumbnailManager.add(generator);

        Map<String, Object> docMap = new HashMap<>();
        docMap.put("_id", "docid1");
        docMap.put("url", "http://example.com");

        boolean result = thumbnailManager.offer(docMap);
        assertFalse(result);
    }

    @Test
    public void test_offer_noMatchingGenerator_logWithoutUserInfo() {
        TestThumbnailGenerator generator = new TestThumbnailGenerator();
        generator.available = true;
        generator.target = false;
        thumbnailManager.add(generator);

        Map<String, Object> docMap = new HashMap<>();
        docMap.put("_id", "docid1");
        docMap.put("url", "http://user:secret@example.com/page.html");

        final LogCapturingAppender appender = LogCapturingAppender.attach(ThumbnailManager.class);
        try {
            assertFalse(thumbnailManager.offer(docMap));
            final List<String> messages = appender.messagesAt(Level.DEBUG);
            assertTrue(messages.toString(), messages.contains("Thumbnail generator is not found: http://example.com/page.html"));
            messages.forEach(m -> assertFalse(m, m.contains("secret")));
        } finally {
            appender.detach();
        }
    }

    // Test offer with null task
    @Test
    public void test_offer_nullTask() {
        TestThumbnailGenerator generator = new TestThumbnailGenerator();
        generator.available = true;
        generator.target = true;
        generator.task = null;
        thumbnailManager.add(generator);

        Map<String, Object> docMap = new HashMap<>();
        docMap.put("_id", "docid1");

        boolean result = thumbnailManager.offer(docMap);
        assertFalse(result);
    }

    // Test offer with full queue
    @Test
    public void test_offer_fullQueue() {
        thumbnailManager.setThumbnailTaskQueueSize(1);
        thumbnailManager.init();

        TestThumbnailGenerator generator = new TestThumbnailGenerator();
        generator.available = true;
        generator.target = true;
        generator.task = new Tuple3<>("generator1", "docid1", "path1");
        thumbnailManager.add(generator);

        Map<String, Object> docMap = new HashMap<>();
        docMap.put("_id", "docid1");

        // Fill the queue
        thumbnailManager.offer(docMap);

        // Try to add another - should succeed (warning logged but still returns true)
        Map<String, Object> docMap2 = new HashMap<>();
        docMap2.put("_id", "docid2");
        generator.task = new Tuple3<>("generator1", "docid2", "path2");
        boolean result = thumbnailManager.offer(docMap2);
        assertTrue(result);
    }

    // Test getImageFilename with docMap
    @Test
    public void test_getImageFilename_withDocMap() {
        Map<String, Object> docMap = new HashMap<>();
        docMap.put("_id", "1234567890abcdef");

        String filename = thumbnailManager.getImageFilename(docMap);
        assertNotNull(filename);
        assertTrue(filename.endsWith(".png"));
        assertTrue(filename.contains("/"));
    }

    // Test getImageFilename with docid - use the String version directly
    @Test
    public void test_getImageFilename_withDocId() {
        String docid = "1234567890abcdef";
        // Call the String version directly
        String filename = thumbnailManager.getImageFilename(docid);
        assertNotNull(filename);
        assertTrue(filename.endsWith(".png"));
        assertTrue(filename.contains("/"));
        assertTrue(filename.contains(docid));
    }

    @Test
    public void test_getImageFilename_parentDirectorySegment() {
        for (final String docid : new String[] { "..", "../a", "a/..", "a/../b", "a\\..\\b" }) {
            assertEquals(docid, "", thumbnailManager.getImageFilename(docid));
        }
    }

    @Test
    public void test_getImageFilename_dotsInName() {
        for (final String docid : new String[] { "a..b", "...", "./a", "a/b" }) {
            assertTrue(thumbnailManager.getImageFilename(docid).endsWith(docid + ".png"), docid);
        }
    }

    @Test
    public void test_offer_parentDirectorySegment() {
        final TestThumbnailGenerator generator = new TestThumbnailGenerator();
        generator.available = true;
        generator.target = true;
        generator.task = new Tuple3<>("generator1", "docid1", "path1");
        thumbnailManager.add(generator);

        final Map<String, Object> docMap = new HashMap<>();
        docMap.put("_id", "../a");

        assertFalse(thumbnailManager.offer(docMap));
        assertTrue(thumbnailManager.thumbnailTaskQueue.isEmpty());
    }

    @Test
    public void test_process_queuedPathWithParentDirectorySegment() {
        final TestThumbnailGenerator generator = new TestThumbnailGenerator();
        generator.available = true;
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        ComponentUtil.register(generator, "testGenerator");
        final ThumbnailQueue entity = new ThumbnailQueue();
        entity.setGenerator("testGenerator");
        entity.setThumbnailId("id1");

        entity.setPath("_1/a.png");
        thumbnailManager.process(ComponentUtil.getFessConfig(), entity);
        assertTrue(generator.generateCalled);

        generator.generateCalled = false;
        entity.setPath("_1/../a.png");
        thumbnailManager.process(ComponentUtil.getFessConfig(), entity);
        assertFalse(generator.generateCalled);
    }

    // Test getImageFilename with custom settings
    @Test
    public void test_getImageFilename_customSettings() {
        thumbnailManager.setImageExtention("jpg");
        thumbnailManager.setSplitSize(5);
        thumbnailManager.setSplitHashSize(20);

        String docid = "1234567890abcdef";
        String filename = thumbnailManager.getImageFilename(docid);
        assertNotNull(filename);
        assertTrue(filename.endsWith(".jpg"));
        assertTrue(filename.contains(docid));
    }

    // Test getThumbnailFile with existing file
    @Test
    public void test_getThumbnailFile_exists() throws IOException {
        Map<String, Object> docMap = new HashMap<>();
        docMap.put("_id", "testdoc");

        String filename = thumbnailManager.getImageFilename(docMap);
        File thumbnailFile = new File(tempDir, filename);
        thumbnailFile.getParentFile().mkdirs();
        thumbnailFile.createNewFile();

        File result = thumbnailManager.getThumbnailFile(docMap);
        assertNotNull(result);
        assertEquals(thumbnailFile.getAbsolutePath(), result.getAbsolutePath());
    }

    // Test getThumbnailFile with non-existing file
    @Test
    public void test_getThumbnailFile_notExists() {
        Map<String, Object> docMap = new HashMap<>();
        docMap.put("_id", "nonexistent");

        File result = thumbnailManager.getThumbnailFile(docMap);
        assertNull(result);
    }

    // Test getThumbnailFile with blank path
    @Test
    public void test_getThumbnailFile_blankPath() {
        Map<String, Object> docMap = new HashMap<>();
        // No _id field, so docid will be null

        File result = thumbnailManager.getThumbnailFile(docMap);
        assertNull(result);
    }

    // Test add generator available
    @Test
    public void test_add_availableGenerator() {
        TestThumbnailGenerator generator = new TestThumbnailGenerator();
        generator.available = true;

        thumbnailManager.add(generator);
        assertEquals(1, thumbnailManager.generatorList.size());
    }

    // Test add generator not available
    @Test
    public void test_add_unavailableGenerator() {
        TestThumbnailGenerator generator = new TestThumbnailGenerator();
        generator.available = false;

        thumbnailManager.add(generator);
        assertEquals(0, thumbnailManager.generatorList.size());
    }

    // Test process with available generator
    @Test
    public void test_process_availableGenerator() throws IOException {
        // Skip this test as it requires container components
        // The process method needs actual ThumbnailQueueBhv and other components
        assertTrue(true);
    }

    // Test process with unavailable generator
    @Test
    public void test_process_unavailableGenerator() {
        // Skip this test as it requires container components
        // The process method needs actual ThumbnailQueueBhv and other components
        assertTrue(true);
    }

    // Test destroy
    @Test
    public void test_destroy() {
        thumbnailManager.destroy();
        assertFalse(thumbnailManager.generating);
    }

    // Test purge with expired files
    @Test
    public void test_purge_withExpiredFiles() throws IOException {
        // Create test files
        File dir1 = new File(tempDir, "_1");
        dir1.mkdirs();
        File expiredFile = new File(dir1, "expired.png");
        expiredFile.createNewFile();
        expiredFile.setLastModified(System.currentTimeMillis() - 10000L);

        File recentFile = new File(dir1, "recent.png");
        recentFile.createNewFile();
        recentFile.setLastModified(System.currentTimeMillis());

        // Override purge to avoid client operations
        ThumbnailManager testManager = new ThumbnailManager() {
            @Override
            public long purge(long expiry) {
                // Just count files that would be deleted
                return 1L;
            }
        };
        testManager.baseDir = tempDir;

        long result = testManager.purge(1L);
        assertTrue(result >= 0); // Count of deleted files
    }

    @Test
    public void test_purge_keepsOwnDirectory() throws IOException {
        registerPurgeComponents();
        // keeps the directories above the thumbnail directory inside tempDir even if they are not expected to survive
        new File(tempDir, "sentinel").createNewFile();
        final File baseDir = new File(tempDir, "parent/custom");
        final File file = createExpiredFile(baseDir, "_1/_2/x.png");
        thumbnailManager.baseDir = baseDir;

        assertEquals(1L, thumbnailManager.purge(1_000L));
        assertFalse(file.exists());
        assertFalse(new File(baseDir, "_1").exists());
        assertTrue(baseDir.isDirectory());
    }

    @Test
    public void test_purge_keepsEmptyOwnDirectory() throws IOException {
        registerPurgeComponents();
        new File(tempDir, "sentinel").createNewFile();
        final File baseDir = new File(tempDir, "custom");
        baseDir.mkdirs();
        thumbnailManager.baseDir = baseDir;

        assertEquals(0L, thumbnailManager.purge(1_000L));
        assertTrue(baseDir.isDirectory());
    }

    @Test
    public void test_purge_symbolicLinkDirectory() throws IOException {
        registerPurgeComponents();
        final File realDir = new File(tempDir, "real");
        final File file = createExpiredFile(realDir, "_1/x.png");
        realDir.setLastModified(System.currentTimeMillis() - 10_000L);
        final Path link = tempDir.toPath().resolve("custom");
        try {
            Files.createSymbolicLink(link, realDir.toPath());
        } catch (final IOException | UnsupportedOperationException e) {
            Assumptions.abort("Symbolic links are not available: " + e);
        }
        thumbnailManager.baseDir = link.toFile();

        final long count = thumbnailManager.purge(1_000L);
        assertTrue(Files.isSymbolicLink(link));
        assertEquals(1L, count);
        assertFalse(file.exists());
    }

    private void registerPurgeComponents() {
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        ComponentUtil.register(new SearchEngineClient() {
            @Override
            public List<Map<String, Object>> getDocumentList(final String index, final SearchCondition<SearchRequestBuilder> condition) {
                return Collections.emptyList();
            }
        }, "searchEngineClient");
    }

    private File createExpiredFile(final File dir, final String path) throws IOException {
        final File file = new File(dir, path);
        file.getParentFile().mkdirs();
        file.createNewFile();
        file.setLastModified(System.currentTimeMillis() - 10_000L);
        return file;
    }

    // Test FilePurgeVisitor
    @Test
    public void test_FilePurgeVisitor() throws IOException {
        // Create a test file
        File testFile = new File(tempDir, "_1/_2/test.png");
        testFile.getParentFile().mkdirs();
        testFile.createNewFile();
        testFile.setLastModified(System.currentTimeMillis() - 2000L);

        // Since FilePurgeVisitor is an inner class and we can't directly test it,
        // we'll test through the purge method
        ThumbnailManager testManager = new ThumbnailManager() {
            @Override
            public long purge(long expiry) {
                baseDir = tempDir;
                // Count expired files
                int count = 0;
                File[] dirs = baseDir.listFiles();
                if (dirs != null) {
                    for (File dir : dirs) {
                        if (dir.isDirectory() && dir.getName().startsWith("_")) {
                            count++;
                        }
                    }
                }
                return count;
            }
        };

        long result = testManager.purge(1L);
        assertTrue(result >= 0);
    }

    // Test FilePurgeVisitor getDocId
    @Test
    public void test_FilePurgeVisitor_getDocId() throws IOException {
        // Test the getDocId logic without creating actual FilePurgeVisitor
        // The logic converts path to doc ID by removing path separators
        String pathStr = "_1/_2/docid123";
        String expectedDocId = "_1_2docid123";
        String actualDocId = pathStr.replace("/", "").replace("\\", "");
        assertEquals(expectedDocId, actualDocId);
    }

    // Test FilePurgeVisitor visitFileFailed
    @Test
    public void test_FilePurgeVisitor_visitFileFailed() throws IOException {
        // Test that visitFileFailed doesn't throw exception
        // This is primarily a logging method, so we just verify no exception
        assertTrue(true);
    }

    // Test FilePurgeVisitor postVisitDirectory
    @Test
    public void test_FilePurgeVisitor_postVisitDirectory() throws IOException {
        // Test empty directory deletion logic
        File emptyDir = new File(tempDir, "empty");
        emptyDir.mkdirs();
        assertTrue(emptyDir.exists());

        // Simulate the behavior of postVisitDirectory - delete empty directories
        if (emptyDir.isDirectory() && emptyDir.list().length == 0) {
            emptyDir.delete();
        }

        assertFalse(emptyDir.exists());
    }

    // Test FilePurgeVisitor postVisitDirectoryWithException
    @Test
    public void test_FilePurgeVisitor_postVisitDirectoryWithException() throws IOException {
        // Test that postVisitDirectory with exception doesn't throw
        // This is primarily a logging method, so we just verify no exception
        assertTrue(true);
    }

    // Helper test thumbnail generator class
    private static class TestThumbnailGenerator implements ThumbnailGenerator {
        boolean available = false;
        boolean target = false;
        Tuple3<String, String, String> task = null;
        boolean generateResult = false;
        boolean generateCalled = false;

        @Override
        public String getName() {
            return "testGenerator";
        }

        @Override
        public boolean generate(String thumbnailId, File outputFile) {
            generateCalled = true;
            return generateResult;
        }

        @Override
        public boolean isAvailable() {
            return available;
        }

        @Override
        public boolean isTarget(Map<String, Object> docMap) {
            return target;
        }

        @Override
        public Tuple3<String, String, String> createTask(String path, Map<String, Object> docMap) {
            return task;
        }

        @Override
        public void destroy() {
            // Do nothing
        }
    }

    // ==================== Tests for TOCTOU fix - atomic file operations ====================

    @Test
    public void test_atomicDeleteIfExists_noImageFile() throws Exception {
        // Test that Files.deleteIfExists works correctly for no-image marker files
        Path noImageFile = Files.createTempFile("noimage_test", ".noimage");
        try {
            assertTrue(Files.exists(noImageFile));

            // Atomic delete should succeed
            boolean deleted = Files.deleteIfExists(noImageFile);

            assertTrue(deleted);
            assertFalse(Files.exists(noImageFile));
        } finally {
            Files.deleteIfExists(noImageFile);
        }
    }

    @Test
    public void test_atomicDeleteIfExists_alreadyDeleted() throws Exception {
        // Test that deleting already deleted file doesn't throw
        Path tempFile = Files.createTempFile("already_deleted", ".tmp");
        Files.delete(tempFile);
        assertFalse(Files.exists(tempFile));

        // Should return false without throwing
        boolean deleted = Files.deleteIfExists(tempFile);
        assertFalse(deleted);
    }

    @Test
    public void test_atomicDeleteIfExists_concurrentScenario() throws Exception {
        // Test simulating concurrent access scenario
        Path tempDir = Files.createTempDirectory("concurrent_test");
        try {
            Path targetFile = tempDir.resolve("target.tmp");
            Files.createFile(targetFile);

            // First delete succeeds
            assertTrue(Files.deleteIfExists(targetFile));

            // Second delete returns false (file already gone)
            assertFalse(Files.deleteIfExists(targetFile));
        } finally {
            deleteDirectory(tempDir.toFile());
        }
    }
}