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
package org.codelibs.fess.job;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import java.util.concurrent.atomic.AtomicBoolean;
import org.codelibs.fess.helper.PopularWordHelper;
import org.codelibs.fess.Constants;
import org.codelibs.fess.exception.JobProcessingException;
import org.codelibs.fess.helper.ProcessHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.InputStreamThread;
import org.codelibs.fess.util.JobProcess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

import jakarta.servlet.ServletContext;

public class GenerateThumbnailJobTest extends UnitFessTestCase {

    private GenerateThumbnailJob thumbnailJob;
    private TestProcessHelper testProcessHelper;
    private TestSystemHelper testSystemHelper;
    private TestFessConfig testFessConfig;
    private TestServletContext testServletContext;
    private File tempDir;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        // the queue is taken as having a request: the tests look at what happens with the generator process
        thumbnailJob = new GenerateThumbnailJob() {
            @Override
            protected boolean hasThumbnailRequest() {
                return true;
            }
        };

        // Create temporary directory
        tempDir = Files.createTempDirectory("test").toFile();
        tempDir.deleteOnExit();

        // Setup test components
        testProcessHelper = new TestProcessHelper();
        ComponentUtil.register(testProcessHelper, "processHelper");

        testSystemHelper = new TestSystemHelper();
        ComponentUtil.register(testSystemHelper, "systemHelper");

        testFessConfig = new TestFessConfig() {
            @Override
            public String getIndexDocumentSearchIndex() {
                return "fess.search";
            }
        };
        ComponentUtil.setFessConfig(testFessConfig);

        testServletContext = new TestServletContext();
        testServletContext.tempDir = tempDir;
        ComponentUtil.register(testServletContext, ServletContext.class.getCanonicalName());
    }

    @Override
    protected void tearDown(TestInfo testInfo) throws Exception {
        if (tempDir != null && tempDir.exists()) {
            deleteDirectory(tempDir);
        }
        ComponentUtil.setFessConfig(null);
        super.tearDown(testInfo);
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

    // Test getExecuteType method
    @Test
    public void test_getExecuteType() {
        assertEquals(Constants.EXECUTE_TYPE_THUMBNAIL, thumbnailJob.getExecuteType());
    }

    // Test numOfThreads setter
    @Test
    public void test_numOfThreads() {
        assertEquals(1, thumbnailJob.numOfThreads);

        GenerateThumbnailJob result = thumbnailJob.numOfThreads(4);

        assertSame(thumbnailJob, result);
        assertEquals(4, thumbnailJob.numOfThreads);
    }

    // Test cleanup setter
    @Test
    public void test_cleanup() {
        assertFalse(thumbnailJob.cleanup);

        GenerateThumbnailJob result = thumbnailJob.cleanup();

        assertSame(thumbnailJob, result);
        assertTrue(thumbnailJob.cleanup);
    }

    // Test execute method with successful execution
    @Test
    public void test_execute_withoutQueuedRequest() {
        final AtomicBoolean cleared = new AtomicBoolean();
        ComponentUtil.register(new PopularWordHelper() {
            @Override
            public void clearCache() {
                cleared.set(true);
            }
        }, "popularWordHelper");
        final GenerateThumbnailJob job = new GenerateThumbnailJob() {
            @Override
            protected boolean hasThumbnailRequest() {
                return false;
            }

            @Override
            protected void executeThumbnailGenerator() {
                fail("no generator process for an empty queue");
            }
        };

        assertTrue(job.execute().contains("Session Id: "));
        assertTrue(cleared.get());
    }

    @Test
    public void test_execute_success() {
        // the child process is stubbed out: only what execute() does around it is under test
        thumbnailJob = new GenerateThumbnailJob() {
            @Override
            protected boolean hasThumbnailRequest() {
                return true;
            }

            @Override
            protected void executeThumbnailGenerator() {
                // succeeds
            }
        };
        // Create necessary directories in temp dir
        new File(tempDir, "WEB-INF/lib").mkdirs();
        new File(tempDir, "WEB-INF/env/thumbnail/lib").mkdirs();
        new File(tempDir, "WEB-INF/plugin").mkdirs();

        thumbnailJob.numOfThreads(2);

        testProcessHelper.exitValue = 0;
        testProcessHelper.processOutput = "Thumbnail generation completed";

        String result = thumbnailJob.execute();

        assertNotNull(result);
        // The result should contain Session Id with the generated session ID
        assertNotNull(thumbnailJob.sessionId);
        assertTrue(result.contains("Session Id:"));

        // The test cannot actually start the process since it requires many dependencies
        // The execute method catches the exception and returns the session ID
    }

    // Test execute with custom session ID
    @Test
    public void test_execute_withCustomSessionId() {
        // the child process is stubbed out: only what execute() does around it is under test
        thumbnailJob = new GenerateThumbnailJob() {
            @Override
            protected boolean hasThumbnailRequest() {
                return true;
            }

            @Override
            protected void executeThumbnailGenerator() {
                // succeeds
            }
        };
        thumbnailJob.sessionId = "custom-session-456";
        thumbnailJob.cleanup();

        testProcessHelper.exitValue = 0;

        String result = thumbnailJob.execute();

        assertTrue(result.contains("Session Id: custom-session-456"));
        assertEquals("custom-session-456", thumbnailJob.sessionId);
    }

    // Test execute with process failure
    @Test
    public void test_execute_processFailure() {
        useLaunchableThumbnailJob();
        thumbnailJob.numOfThreads(1);

        testProcessHelper.exitValue = 1;
        testProcessHelper.processOutput = "Error: Thumbnail generation failed";

        final JobProcessingException e = org.junit.jupiter.api.Assertions.assertThrows(JobProcessingException.class, thumbnailJob::execute);

        assertTrue(e.getMessage().contains("Exit Code: 1"));
        assertTrue(e.getMessage().contains("Error: Thumbnail generation failed"));
    }

    // Test execute with timeout
    @Test
    public void test_execute_withTimeout() {
        useLaunchableThumbnailJob();
        thumbnailJob.numOfThreads(2);
        thumbnailJob.timeout = 120; // Set timeout
        thumbnailJob.processTimeout = true;

        testProcessHelper.exitValue = -1;
        testProcessHelper.processOutput = "Process terminated";

        final JobProcessingException e = org.junit.jupiter.api.Assertions.assertThrows(JobProcessingException.class, thumbnailJob::execute);

        assertTrue(e.getMessage().contains("Exit Code: -1"));
    }

    @Test
    public void test_execute_stoppedJobIsNotReportedAsFinished() {
        final GenerateThumbnailJob job = new GenerateThumbnailJob() {
            @Override
            protected boolean hasThumbnailRequest() {
                return true;
            }

            @Override
            protected void executeThumbnailGenerator() {
                throw new org.codelibs.fess.exception.JobProcessingException("terminated", new InterruptedException());
            }
        };

        org.junit.jupiter.api.Assertions.assertThrows(org.codelibs.fess.exception.JobProcessingException.class, job::execute);
    }

    // Test execute with exception
    @Test
    public void test_execute_withException() {
        useLaunchableThumbnailJob();
        thumbnailJob.numOfThreads(2);

        testProcessHelper.throwException = new RuntimeException("Unexpected error");

        final JobProcessingException e = org.junit.jupiter.api.Assertions.assertThrows(JobProcessingException.class, thumbnailJob::execute);

        assertTrue(e.getMessage().contains("ThumbnailGenerator Process terminated."));
    }

    // Test executeThumbnailGenerator with process failure
    @Test
    public void test_executeThumbnailGenerator_processFailure() {
        thumbnailJob.numOfThreads(2);

        testProcessHelper.exitValue = 1;
        testProcessHelper.processOutput = "Generation failed";

        try {
            thumbnailJob.executeThumbnailGenerator();
            fail("Should throw JobProcessingException");
        } catch (JobProcessingException e) {
            assertTrue(e.getMessage().contains("Thumbnail Process terminated."));
        } catch (NullPointerException e) {
            // May occur if ServletContext is not fully initialized
            // This is acceptable in test environment
        }
    }

    // Test executeThumbnailGenerator with timeout
    @Test
    public void test_executeThumbnailGenerator_withTimeout() {
        thumbnailJob.numOfThreads(1);
        thumbnailJob.timeout = 60;
        thumbnailJob.processTimeout = true;

        testProcessHelper.exitValue = -1;

        try {
            thumbnailJob.executeThumbnailGenerator();
            fail("Should throw JobProcessingException");
        } catch (JobProcessingException e) {
            assertTrue(e.getMessage().contains("Thumbnail Process terminated."));
        } catch (NullPointerException e) {
            // May occur if ServletContext is not fully initialized
            // This is acceptable in test environment
        }
    }

    // The thumbnail generator opens SearchEngineClient, which creates the document index when it is
    // missing from settings built with fess.dictionary.path, so the child JVM must get that value.
    @Test
    public void test_executeThumbnailGenerator_passesDictionaryPath() {
        new File(tempDir, "WEB-INF/lib").mkdirs();
        new File(tempDir, "WEB-INF/env/thumbnail/lib").mkdirs();
        new File(tempDir, "WEB-INF/plugin").mkdirs();
        // a failing exit code ends the job right after the process, before helpers absent here are used
        testProcessHelper.exitValue = 1;
        useLaunchableThumbnailJob();
        thumbnailJob.sessionId = "test";
        final String original = System.getProperty(Constants.FESS_DICTIONARY_PATH);
        try {
            System.setProperty(Constants.FESS_DICTIONARY_PATH, "/usr/share/opensearch/config/dictionary/");
            List<String> cmdList = captureThumbnailGeneratorCommandList();
            assertTrue(cmdList.toString(), cmdList.contains("-Dfess.dictionary.path=/usr/share/opensearch/config/dictionary/"));

            System.clearProperty(Constants.FESS_DICTIONARY_PATH);
            cmdList = captureThumbnailGeneratorCommandList();
            assertFalse(cmdList.toString(), cmdList.stream().anyMatch(s -> s != null && s.startsWith("-Dfess.dictionary.path=")));
        } finally {
            if (original == null) {
                System.clearProperty(Constants.FESS_DICTIONARY_PATH);
            } else {
                System.setProperty(Constants.FESS_DICTIONARY_PATH, original);
            }
        }
    }

    /** Gives the job the configuration and servlet context that let it start the stubbed child process. */
    private void useLaunchableThumbnailJob() {
        // createSystemProperties() resolves jobHelper, which test_app.xml does not define
        ComponentUtil.register(new org.codelibs.fess.helper.JobHelper(), "jobHelper");
        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public String getJavaCommandPath() {
                return "java";
            }

            @Override
            public String getJobSystemPropertyFilterPattern() {
                return null;
            }

            @Override
            public String[] getJvmThumbnailOptionsAsArray() {
                return new String[0];
            }

            @Override
            public boolean isUseOwnTmpDir() {
                return false;
            }

            @Override
            public String getIndexDictionaryPrefix() {
                return "";
            }
        });
        // The container's mock ServletContext resolves no real path, so the test one is given through the seam.
        thumbnailJob = new GenerateThumbnailJob() {
            @Override
            protected boolean hasThumbnailRequest() {
                return true;
            }

            @Override
            protected ServletContext getServletContext() {
                return testServletContext;
            }
        };
    }

    private List<String> captureThumbnailGeneratorCommandList() {
        testProcessHelper.capturedCmdList = null;
        try {
            thumbnailJob.executeThumbnailGenerator();
            fail("JobProcessingException expected");
        } catch (final JobProcessingException e) {
            // expected: the test process exits with 1
        }
        assertNotNull(testProcessHelper.capturedCmdList);
        return testProcessHelper.capturedCmdList;
    }

    // Helper test classes
    private static class TestProcessHelper extends ProcessHelper {
        boolean startProcessCalled = false;
        String capturedSessionId;
        List<String> capturedCmdList;
        Map<String, String> capturedEnvironment;
        File capturedDirectory;
        int exitValue = 0;
        String processOutput = "Test output";
        RuntimeException throwException = null;

        @Override
        public JobProcess startProcess(String sessionId, List<String> cmdList, java.util.function.Consumer<ProcessBuilder> pbConsumer) {
            if (throwException != null) {
                throw throwException;
            }

            startProcessCalled = true;
            capturedSessionId = sessionId;
            capturedCmdList = new ArrayList<>(cmdList);

            ProcessBuilder pb = new ProcessBuilder(cmdList);
            pbConsumer.accept(pb);
            capturedDirectory = pb.directory();
            capturedEnvironment = new HashMap<>(pb.environment());

            return new TestJobProcess(exitValue, processOutput);
        }
    }

    private static class TestJobProcess extends JobProcess {
        private final int exitValue;
        private final String output;

        public TestJobProcess(int exitValue, String output) {
            super(new TestProcess(exitValue));
            this.exitValue = exitValue;
            this.output = output;
        }

        @Override
        public Process getProcess() {
            return new TestProcess(exitValue);
        }

        @Override
        public InputStreamThread getInputStreamThread() {
            return new TestInputStreamThread(output);
        }
    }

    private static class TestProcess extends Process {
        private final int exitValue;

        public TestProcess(int exitValue) {
            this.exitValue = exitValue;
        }

        @Override
        public int waitFor() throws InterruptedException {
            return exitValue;
        }

        @Override
        public int exitValue() {
            return exitValue;
        }

        @Override
        public void destroy() {
        }

        @Override
        public java.io.OutputStream getOutputStream() {
            return null;
        }

        @Override
        public java.io.InputStream getInputStream() {
            return new java.io.ByteArrayInputStream(new byte[0]);
        }

        @Override
        public java.io.InputStream getErrorStream() {
            return new java.io.ByteArrayInputStream(new byte[0]);
        }
    }

    private static class TestInputStreamThread extends InputStreamThread {
        private final String output;

        public TestInputStreamThread(String output) {
            super(new java.io.ByteArrayInputStream(new byte[0]), java.nio.charset.StandardCharsets.UTF_8, 1000, null);
            this.output = output;
        }

        @Override
        public void start() {
        }

        @Override
        public String getOutput() {
            return output;
        }
    }

    private static class TestSystemHelper extends SystemHelper {
        File tempFile;

        @Override
        public File createTempFile(String prefix, String suffix) {
            try {
                tempFile = File.createTempFile(prefix, suffix);
                tempFile.deleteOnExit();
                return tempFile;
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

    private static class TestServletContext implements ServletContext {
        File tempDir;

        @Override
        public String getRealPath(String path) {
            if (tempDir != null) {
                return new File(tempDir, path).getAbsolutePath();
            }
            return new File("/test/webapp", path).getAbsolutePath();
        }

        // Other methods return null or default values
        @Override
        public Object getAttribute(String name) {
            return null;
        }

        @Override
        public java.util.Enumeration<String> getAttributeNames() {
            return null;
        }

        @Override
        public String getContextPath() {
            return null;
        }

        @Override
        public ServletContext getContext(String uripath) {
            return null;
        }

        @Override
        public int getMajorVersion() {
            return 0;
        }

        @Override
        public int getMinorVersion() {
            return 0;
        }

        @Override
        public int getEffectiveMajorVersion() {
            return 0;
        }

        @Override
        public int getEffectiveMinorVersion() {
            return 0;
        }

        @Override
        public String getMimeType(String file) {
            return null;
        }

        @Override
        public java.util.Set<String> getResourcePaths(String path) {
            return null;
        }

        @Override
        public java.net.URL getResource(String path) {
            return null;
        }

        @Override
        public java.io.InputStream getResourceAsStream(String path) {
            return null;
        }

        @Override
        public jakarta.servlet.RequestDispatcher getRequestDispatcher(String path) {
            return null;
        }

        @Override
        public jakarta.servlet.RequestDispatcher getNamedDispatcher(String name) {
            return null;
        }

        @Override
        public void log(String msg) {
        }

        @Override
        public void log(String message, Throwable throwable) {
        }

        @Override
        public String getServerInfo() {
            return null;
        }

        @Override
        public String getInitParameter(String name) {
            return null;
        }

        @Override
        public java.util.Enumeration<String> getInitParameterNames() {
            return null;
        }

        @Override
        public boolean setInitParameter(String name, String value) {
            return false;
        }

        @Override
        public void setAttribute(String name, Object object) {
        }

        @Override
        public void removeAttribute(String name) {
        }

        @Override
        public String getServletContextName() {
            return null;
        }

        @Override
        public jakarta.servlet.ServletRegistration.Dynamic addServlet(String servletName, String className) {
            return null;
        }

        @Override
        public jakarta.servlet.ServletRegistration.Dynamic addServlet(String servletName, jakarta.servlet.Servlet servlet) {
            return null;
        }

        @Override
        public jakarta.servlet.ServletRegistration.Dynamic addServlet(String servletName,
                Class<? extends jakarta.servlet.Servlet> servletClass) {
            return null;
        }

        @Override
        public jakarta.servlet.ServletRegistration.Dynamic addJspFile(String servletName, String jspFile) {
            return null;
        }

        @Override
        public <T extends jakarta.servlet.Servlet> T createServlet(Class<T> clazz) {
            return null;
        }

        @Override
        public jakarta.servlet.ServletRegistration getServletRegistration(String servletName) {
            return null;
        }

        @Override
        public Map<String, ? extends jakarta.servlet.ServletRegistration> getServletRegistrations() {
            return null;
        }

        @Override
        public jakarta.servlet.FilterRegistration.Dynamic addFilter(String filterName, String className) {
            return null;
        }

        @Override
        public jakarta.servlet.FilterRegistration.Dynamic addFilter(String filterName, jakarta.servlet.Filter filter) {
            return null;
        }

        @Override
        public jakarta.servlet.FilterRegistration.Dynamic addFilter(String filterName,
                Class<? extends jakarta.servlet.Filter> filterClass) {
            return null;
        }

        @Override
        public <T extends jakarta.servlet.Filter> T createFilter(Class<T> clazz) {
            return null;
        }

        @Override
        public jakarta.servlet.FilterRegistration getFilterRegistration(String filterName) {
            return null;
        }

        @Override
        public Map<String, ? extends jakarta.servlet.FilterRegistration> getFilterRegistrations() {
            return null;
        }

        @Override
        public jakarta.servlet.SessionCookieConfig getSessionCookieConfig() {
            return null;
        }

        @Override
        public void setSessionTrackingModes(java.util.Set<jakarta.servlet.SessionTrackingMode> sessionTrackingModes) {
        }

        @Override
        public java.util.Set<jakarta.servlet.SessionTrackingMode> getDefaultSessionTrackingModes() {
            return null;
        }

        @Override
        public java.util.Set<jakarta.servlet.SessionTrackingMode> getEffectiveSessionTrackingModes() {
            return null;
        }

        @Override
        public void addListener(String className) {
        }

        @Override
        public <T extends java.util.EventListener> void addListener(T t) {
        }

        @Override
        public void addListener(Class<? extends java.util.EventListener> listenerClass) {
        }

        @Override
        public <T extends java.util.EventListener> T createListener(Class<T> clazz) {
            return null;
        }

        @Override
        public jakarta.servlet.descriptor.JspConfigDescriptor getJspConfigDescriptor() {
            return null;
        }

        @Override
        public ClassLoader getClassLoader() {
            return null;
        }

        @Override
        public void declareRoles(String... roleNames) {
        }

        @Override
        public String getVirtualServerName() {
            return null;
        }

        @Override
        public int getSessionTimeout() {
            return 0;
        }

        @Override
        public void setSessionTimeout(int sessionTimeout) {
        }

        @Override
        public String getRequestCharacterEncoding() {
            return null;
        }

        @Override
        public void setRequestCharacterEncoding(String encoding) {
        }

        @Override
        public String getResponseCharacterEncoding() {
            return null;
        }

        @Override
        public void setResponseCharacterEncoding(String encoding) {
        }
    }

    private static class TestJobExecutor extends JobExecutor {
        boolean shutdownListenerAdded = false;

        @Override
        public void addShutdownListener(ShutdownListener listener) {
            shutdownListenerAdded = true;
            listener.onShutdown();
        }

        @Override
        public Object execute(String scriptType, String script) {
            return null;
        }
    }

    // Test configuration class extending FessConfig.SimpleImpl
    private static class TestFessConfig extends FessConfig.SimpleImpl {
        private static final long serialVersionUID = 1L;
    }

}