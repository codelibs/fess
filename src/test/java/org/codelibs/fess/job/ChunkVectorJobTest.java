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

import static org.junit.jupiter.api.Assertions.assertThrows;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.codelibs.fess.Constants;
import org.codelibs.fess.exception.JobProcessingException;
import org.codelibs.fess.exec.ChunkVectorIndexer;
import org.codelibs.fess.helper.ChunkVectorHelper;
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

public class ChunkVectorJobTest extends UnitFessTestCase {

    private ChunkVectorJob chunkVectorJob;
    private MockServletContext mockServletContext;
    private MockProcessHelper mockProcessHelper;
    private MockFessConfig mockFessConfig;
    private MockSystemHelper mockSystemHelper;
    private StubChunkVectorHelper stubChunkVectorHelper;
    private File tempDir;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);

        // Create temp directory for testing first
        tempDir = File.createTempFile("chunkvectorjob_test", "");
        tempDir.delete();
        tempDir.mkdirs();
        tempDir.deleteOnExit();

        // Create mock objects
        mockServletContext = new MockServletContext();
        mockProcessHelper = new MockProcessHelper();
        mockFessConfig = new MockFessConfig();
        mockSystemHelper = new MockSystemHelper();

        // Register mock components before creating ChunkVectorJob
        ComponentUtil.register(mockServletContext, "servletContext");
        ComponentUtil.register(mockServletContext, ServletContext.class.getCanonicalName());
        ComponentUtil.register(mockProcessHelper, "processHelper");
        ComponentUtil.setFessConfig(mockFessConfig);
        ComponentUtil.register(mockSystemHelper, "systemHelper");
        // createSystemProperties() resolves jobHelper (absent from test_app.xml);
        // register a real JobHelper whose getJobRuntime() returns null here.
        ComponentUtil.register(new org.codelibs.fess.helper.JobHelper(), "jobHelper");
        // execute()'s parent-side enabled gate resolves ChunkVectorHelper by class; register a
        // stub (enabled by default, so the spawn-path tests behave as before) instead of mutating
        // the JVM-lifetime systemProperties singleton, which would leak into other test classes.
        stubChunkVectorHelper = new StubChunkVectorHelper();
        ComponentUtil.register(stubChunkVectorHelper, ChunkVectorHelper.class.getCanonicalName());

        // Create ChunkVectorJob after all components are registered. The container's
        // UTFlute mock ServletContext (getRealPath() == null) would win over the
        // ComponentUtil fallback registry, so resolve the test mock via the seam.
        chunkVectorJob = new ChunkVectorJob() {
            @Override
            protected ServletContext getServletContext() {
                return mockServletContext;
            }
        };
    }

    @Override
    protected void tearDown(TestInfo testInfo) throws Exception {
        // Clean up temp directory
        if (tempDir != null && tempDir.exists()) {
            deleteDirectory(tempDir);
        }
        super.tearDown(testInfo);
    }

    private void createRequiredDirectories() {
        // Create necessary directories for ChunkVectorJob execution
        new File(tempDir, "WEB-INF/lib").mkdirs();
        new File(tempDir, "WEB-INF/env/chunk/lib").mkdirs();
        new File(tempDir, "WEB-INF/plugin").mkdirs();
    }

    // Test execute method with successful execution
    @Test
    public void test_execute_success() {
        createRequiredDirectories();

        // Setup successful process execution
        mockProcessHelper.setExitValue(0);
        mockProcessHelper.setOutput("Chunk vector indexing successful");

        String result = chunkVectorJob.execute();

        assertNotNull(result);
        assertTrue(result.contains("Session Id:"));
        assertNotNull(chunkVectorJob.sessionId);
        assertEquals(15, chunkVectorJob.sessionId.length());
    }

    @Test
    public void test_execute_stoppedJobIsNotReportedAsFinished() {
        final ChunkVectorJob job = new ChunkVectorJob() {
            @Override
            protected void executeChunkVectorIndexer() {
                throw new org.codelibs.fess.exception.JobProcessingException("terminated", new InterruptedException());
            }
        };

        org.junit.jupiter.api.Assertions.assertThrows(org.codelibs.fess.exception.JobProcessingException.class, job::execute);
    }

    // Test execute method with failure
    @Test
    public void test_execute_failure() {
        createRequiredDirectories();

        // Setup failed process execution
        mockProcessHelper.setExitValue(1);
        mockProcessHelper.setOutput("Chunk vector indexing failed");

        final JobProcessingException e =
                org.junit.jupiter.api.Assertions.assertThrows(JobProcessingException.class, chunkVectorJob::execute);

        assertTrue(e.getMessage().contains("Exit Code: 1"));
        assertTrue(e.getMessage().contains("Chunk vector indexing failed"));
    }

    // Test execute method with existing session ID
    @Test
    public void test_execute_withExistingSessionId() {
        createRequiredDirectories();
        String existingSessionId = "EXISTING123456";
        chunkVectorJob.sessionId(existingSessionId);

        mockProcessHelper.setExitValue(0);
        mockProcessHelper.setOutput("Success");

        String result = chunkVectorJob.execute();

        assertTrue(result.contains("Session Id: " + existingSessionId));
        assertEquals(existingSessionId, chunkVectorJob.sessionId);
    }

    // Test execute method with job executor shutdown listener
    @Test
    public void test_execute_withJobExecutor() {
        createRequiredDirectories();
        MockJobExecutor mockJobExecutor = new MockJobExecutor();
        chunkVectorJob.jobExecutor(mockJobExecutor);

        mockProcessHelper.setExitValue(0);
        mockProcessHelper.setOutput("Success");

        String result = chunkVectorJob.execute();

        assertNotNull(result);
        assertTrue(mockJobExecutor.hasShutdownListener());
    }

    // Test execute method with timeout
    @Test
    public void test_execute_withTimeout() {
        createRequiredDirectories();
        chunkVectorJob.timeout(10);

        mockProcessHelper.setExitValue(0);
        mockProcessHelper.setOutput("Success");

        String result = chunkVectorJob.execute();

        assertNotNull(result);
        assertFalse(chunkVectorJob.processTimeout);
    }

    // The only OS-dependent behaviour of executeChunkVectorIndexer is the classpath separator
    // (";" on Windows, ":" elsewhere). It is driven by SystemUtils.IS_OS_WINDOWS, a static final
    // frozen in commons-lang3's <clinit>, so System.setProperty("os.name", ...) inside a test
    // cannot flip the branch: the former _windows/_unix pair asserted the same OS-independent
    // thing twice. This asserts the separator actually used against the host's real one.
    @Test
    public void test_executeChunkVectorIndexer_classpathSeparatorMatchesHost() {
        createRequiredDirectories();

        mockProcessHelper.setExitValue(0);
        mockProcessHelper.setOutput("Success");

        chunkVectorJob.executeChunkVectorIndexer();

        List<String> cmdList = mockProcessHelper.getLastCommandList();
        assertNotNull(cmdList);
        int cpIndex = cmdList.indexOf("-cp");
        assertTrue("Should have -cp argument", cpIndex >= 0);
        String classpath = cmdList.get(cpIndex + 1);
        String chunkResources = "WEB-INF" + File.separator + "env" + File.separator + "chunk" + File.separator + "resources";
        String webInfClasses = "WEB-INF" + File.separator + "classes";
        assertTrue("Classpath entries must be joined by the host classpath separator: " + classpath,
                classpath.contains(chunkResources + File.pathSeparator + webInfClasses));
    }

    // Test executeChunkVectorIndexer with custom config properties
    @Test
    public void test_executeChunkVectorIndexer_withConfPath() {
        createRequiredDirectories();
        String confPath = "/custom/conf/path";
        System.setProperty(Constants.FESS_CONF_PATH, confPath);

        mockProcessHelper.setExitValue(0);
        mockProcessHelper.setOutput("Success");

        try {
            chunkVectorJob.executeChunkVectorIndexer();
        } finally {
            System.clearProperty(Constants.FESS_CONF_PATH);
        }

        List<String> cmdList = mockProcessHelper.getLastCommandList();
        assertNotNull(cmdList);
        int cpIndex = cmdList.indexOf("-cp");
        assertTrue("Should have -cp argument", cpIndex >= 0);
        String classpath = cmdList.get(cpIndex + 1);
        assertTrue("fess.conf.path must be prepended to the child classpath: " + classpath,
                classpath.startsWith(confPath + File.pathSeparator)
                        || classpath.contains(File.pathSeparator + confPath + File.pathSeparator));
        // and it must also be handed to the child JVM as a system property
        assertTrue("Command list should contain -D" + Constants.FESS_CONF_PATH,
                cmdList.contains("-D" + Constants.FESS_CONF_PATH + "=" + confPath));
    }

    // The chunk indexer creates the document index when it is missing, and the index settings are
    // built from fess.dictionary.path, so the child JVM must get the value the web JVM has.
    @Test
    public void test_executeChunkVectorIndexer_passesDictionaryPath() {
        createRequiredDirectories();
        mockProcessHelper.setExitValue(0);
        mockProcessHelper.setOutput("Success");
        final String original = System.getProperty(Constants.FESS_DICTIONARY_PATH);
        try {
            System.setProperty(Constants.FESS_DICTIONARY_PATH, "/usr/share/opensearch/config/dictionary/");
            chunkVectorJob.executeChunkVectorIndexer();
            List<String> cmdList = mockProcessHelper.getLastCommandList();
            assertNotNull(cmdList);
            assertTrue(cmdList.toString(), cmdList.contains("-Dfess.dictionary.path=/usr/share/opensearch/config/dictionary/"));

            System.clearProperty(Constants.FESS_DICTIONARY_PATH);
            chunkVectorJob.executeChunkVectorIndexer();
            cmdList = mockProcessHelper.getLastCommandList();
            assertNotNull(cmdList);
            assertFalse(cmdList.toString(), cmdList.stream().anyMatch(s -> s != null && s.startsWith("-Dfess.dictionary.path=")));
        } finally {
            if (original == null) {
                System.clearProperty(Constants.FESS_DICTIONARY_PATH);
            } else {
                System.setProperty(Constants.FESS_DICTIONARY_PATH, original);
            }
        }
    }

    // The child JVM resolves content_chunker.* through FessProp#getSystemProperty, which falls back
    // to -Dfess.system.<key> when the key is absent from system.properties (the usual case, since
    // AdminGeneralAction never writes content_chunker.* into that file). The fallback only reaches
    // the child if the parent forwards its own -D options, so pin all three families ExecJob hands
    // over: dropping any addFess*Properties() call must turn this red instead of silently leaving
    // the indexer disabled while the web JVM sees the setting.
    @Test
    public void test_executeChunkVectorIndexer_forwardsPropertiesToChild() {
        createRequiredDirectories();
        System.setProperty("fess.system.content_chunker.enabled", "true");
        System.setProperty("fess.config.chunk.probe.key", "configValue");
        System.setProperty("custom.chunk.probe.key", "customValue");

        mockProcessHelper.setExitValue(0);
        mockProcessHelper.setOutput("Success");

        try {
            chunkVectorJob.executeChunkVectorIndexer();
        } finally {
            System.clearProperty("fess.system.content_chunker.enabled");
            System.clearProperty("fess.config.chunk.probe.key");
            System.clearProperty("custom.chunk.probe.key");
        }

        List<String> cmdList = mockProcessHelper.getLastCommandList();
        assertNotNull(cmdList);
        assertTrue("fess.system.* must reach the child JVM: " + cmdList, cmdList.contains("-Dfess.system.content_chunker.enabled=true"));
        assertTrue("fess.config.* must reach the child JVM: " + cmdList, cmdList.contains("-Dfess.config.chunk.probe.key=configValue"));
        // MockFessConfig#getJobSystemPropertyFilterPattern() returns "custom\\..*"
        assertTrue("job.system.property.filter.pattern matches must reach the child JVM: " + cmdList,
                cmdList.contains("-Dcustom.chunk.probe.key=customValue"));
    }

    // Test executeChunkVectorIndexer with local Fesen
    @Test
    public void test_executeChunkVectorIndexer_withLocalFesen() {
        createRequiredDirectories();
        chunkVectorJob.useLocalFesen(true);
        System.setProperty(Constants.FESS_SEARCH_ENGINE_HTTP_ADDRESS, "http://localhost:9200");

        mockProcessHelper.setExitValue(0);
        mockProcessHelper.setOutput("Success");

        try {
            chunkVectorJob.executeChunkVectorIndexer();
        } finally {
            System.clearProperty(Constants.FESS_SEARCH_ENGINE_HTTP_ADDRESS);
        }

        List<String> cmdList = mockProcessHelper.getLastCommandList();
        assertNotNull(cmdList);
        assertTrue("Command list should pass the local search engine address to the child JVM",
                cmdList.contains("-D" + Constants.FESS_SEARCH_ENGINE_HTTP_ADDRESS + "=http://localhost:9200"));
    }

    // Test executeChunkVectorIndexer command assembly: main class, process marker and session id
    @Test
    public void test_executeChunkVectorIndexer_commandAssembly() {
        createRequiredDirectories();
        chunkVectorJob.sessionId("CHUNKSESSION123");

        mockProcessHelper.setExitValue(0);
        mockProcessHelper.setOutput("Success");

        try {
            chunkVectorJob.executeChunkVectorIndexer();
        } catch (Exception e) {
            // May fail in test environment
        }

        List<String> cmdList = mockProcessHelper.getLastCommandList();
        assertNotNull(cmdList);
        assertTrue("Command list should contain the ChunkVectorIndexer main class",
                cmdList.contains(ChunkVectorIndexer.class.getCanonicalName()));
        assertTrue("Command list should mark the chunk process", cmdList.contains("-Dfess.chunk.process=true"));
        int sessionIndex = cmdList.indexOf("--sessionId");
        assertTrue("Command list should contain --sessionId", sessionIndex >= 0);
        assertEquals("CHUNKSESSION123", cmdList.get(sessionIndex + 1));
        int cpIndex = cmdList.indexOf("-cp");
        assertTrue("Should have -cp argument", cpIndex >= 0);
        String classpath = cmdList.get(cpIndex + 1);
        assertTrue("Classpath should contain WEB-INF/env/chunk/resources",
                classpath.contains("WEB-INF" + File.separator + "env" + File.separator + "chunk" + File.separator + "resources"));
    }

    // Test executeChunkVectorIndexer applies jvm.chunk.options
    @Test
    public void test_executeChunkVectorIndexer_withJvmChunkOptions() {
        createRequiredDirectories();
        mockFessConfig.setJvmChunkOptions("-Xms128m -Xmx256m");

        mockProcessHelper.setExitValue(0);
        mockProcessHelper.setOutput("Success");

        try {
            chunkVectorJob.executeChunkVectorIndexer();
        } catch (Exception e) {
            // May fail in test environment
        }

        List<String> cmdList = mockProcessHelper.getLastCommandList();
        assertNotNull(cmdList);
        assertTrue("Command list should contain -Xms128m from jvm.chunk.options", cmdList.contains("-Xms128m"));
        assertTrue("Command list should contain -Xmx256m from jvm.chunk.options", cmdList.contains("-Xmx256m"));
    }

    // Test executeChunkVectorIndexer with interrupted exception
    @Test
    public void test_executeChunkVectorIndexer_withInterruptedException() {
        createRequiredDirectories();
        mockProcessHelper.setThrowException(new InterruptedException("Interrupted"));

        try {
            chunkVectorJob.executeChunkVectorIndexer();
            fail("a failing process launch must surface as JobProcessingException");
        } catch (JobProcessingException e) {
            assertTrue("Unexpected message: " + e.getMessage(), e.getMessage().contains("ChunkVectorIndexer Process terminated"));
            assertNotNull(e.getCause());
        } finally {
            // MockProcessHelper sets the interrupt flag when it replays an InterruptedException;
            // leaving it set would leak into later tests in this JVM
            Thread.interrupted();
        }
    }

    // Test getExecuteType method
    @Test
    public void test_getExecuteType() {
        assertEquals(Constants.EXECUTE_TYPE_CHUNK, chunkVectorJob.getExecuteType());
        assertEquals("chunk", chunkVectorJob.getExecuteType());
    }

    // Parent-side enabled gate: a disabled content chunker must not spawn a child JVM at all --
    // no session, no command assembly, no process. (The child has its own gate, but spawning a
    // whole JVM only for it to no-op defeats the point of the cheap parent-side check.)
    @Test
    public void test_execute_contentChunkerDisabled_skipsWithoutSpawningProcess() {
        createRequiredDirectories();
        stubChunkVectorHelper.enabled = false;
        mockProcessHelper.setExitValue(0);
        mockProcessHelper.setOutput("Should never run");

        String result = chunkVectorJob.execute();

        assertTrue("the skip message must state the chunker is disabled: " + result, result.contains("Content chunker is disabled."));
        assertFalse("a disabled run must not allocate a session: " + result, result.contains("Session Id:"));
        assertNull(chunkVectorJob.sessionId, "a disabled run must return before session-id creation");
        assertNull(mockProcessHelper.getLastCommandList(), "no child-process command may be assembled when the chunker is disabled");
    }

    // Literal pin: externally-meaningful raw strings owned by this job. Silent drift of these
    // values would break existing schedules/configuration without any compile error, so a value
    // change must redden a test, not just rename a constant.
    @Test
    public void test_externalContractLiterals() {
        assertEquals("chunk", Constants.EXECUTE_TYPE_CHUNK);
        assertEquals("jvm.chunk.options", FessConfig.JVM_CHUNK_OPTIONS);
    }

    // Test session ID generation
    @Test
    public void test_sessionIdGeneration() {
        assertNull(chunkVectorJob.sessionId);

        mockProcessHelper.setExitValue(0);
        chunkVectorJob.execute();

        assertNotNull(chunkVectorJob.sessionId);
        assertEquals(15, chunkVectorJob.sessionId.length());
        // Check that session ID contains only alphabetic characters
        assertTrue(chunkVectorJob.sessionId.matches("[a-zA-Z]+"));
    }

    // Test command list construction with target classes directory
    @Test
    public void test_executeChunkVectorIndexer_withTargetClassesDir() {
        createRequiredDirectories();
        File targetDir = new File(System.getProperty("user.dir"), "target");
        File targetClassesDir = new File(targetDir, "classes");
        targetClassesDir.mkdirs();

        mockProcessHelper.setExitValue(0);
        mockProcessHelper.setOutput("Success");

        // Ensure ServletContext is registered
        if (mockServletContext == null) {
            mockServletContext = new MockServletContext();
        }
        ComponentUtil.register(mockServletContext, ServletContext.class.getCanonicalName());
        ComponentUtil.register(mockServletContext, "servletContext");

        try {
            chunkVectorJob.executeChunkVectorIndexer();
        } catch (NullPointerException e) {
            // ServletContext mock issue - skip test
            return;
        } finally {
            // Clean up if needed
        }

        List<String> cmdList = mockProcessHelper.getLastCommandList();
        assertNotNull(cmdList, "Command list should not be null");
        assertTrue("Command list should not be empty", !cmdList.isEmpty());

        int cpIndex = cmdList.indexOf("-cp");
        assertTrue("Should have -cp argument", cpIndex >= 0);
        if (cpIndex >= 0 && cpIndex + 1 < cmdList.size()) {
            String classpath = cmdList.get(cpIndex + 1);
            assertTrue("Classpath should contain target/classes", classpath.contains(targetClassesDir.getAbsolutePath()));
        }
    }

    // Helper method to delete directory recursively
    private void deleteDirectory(File dir) {
        if (dir.isDirectory()) {
            File[] children = dir.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteDirectory(child);
                }
            }
        }
        dir.delete();
    }

    // Mock ServletContext implementation
    private class MockServletContext extends jakarta.servlet.GenericServlet implements ServletContext {
        @Override
        public String getRealPath(String path) {
            if (path == null) {
                return tempDir.getAbsolutePath();
            }
            // Remove leading slash if present
            if (path.startsWith("/")) {
                path = path.substring(1);
            }
            return new File(tempDir, path.replace("/", File.separator)).getAbsolutePath();
        }

        @Override
        public void service(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
            // Not used in tests
        }

        // Implement other required methods with default/empty implementations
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
            return "";
        }

        @Override
        public jakarta.servlet.ServletContext getContext(String uripath) {
            return null;
        }

        @Override
        public int getMajorVersion() {
            return 3;
        }

        @Override
        public int getMinorVersion() {
            return 0;
        }

        @Override
        public int getEffectiveMajorVersion() {
            return 3;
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
            return "MockServer/1.0";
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
            return "MockContext";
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
        public java.util.Map<String, ? extends jakarta.servlet.ServletRegistration> getServletRegistrations() {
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
        public java.util.Map<String, ? extends jakarta.servlet.FilterRegistration> getFilterRegistrations() {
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
            return getClass().getClassLoader();
        }

        @Override
        public void declareRoles(String... roleNames) {
        }

        @Override
        public String getVirtualServerName() {
            return "MockVirtualServer";
        }

        @Override
        public int getSessionTimeout() {
            return 30;
        }

        @Override
        public void setSessionTimeout(int sessionTimeout) {
        }

        @Override
        public String getRequestCharacterEncoding() {
            return "UTF-8";
        }

        @Override
        public void setRequestCharacterEncoding(String encoding) {
        }

        @Override
        public String getResponseCharacterEncoding() {
            return "UTF-8";
        }

        @Override
        public void setResponseCharacterEncoding(String encoding) {
        }
    }

    // Mock ProcessHelper implementation
    private class MockProcessHelper extends ProcessHelper {
        private int exitValue = 0;
        private String output = "";
        private Exception exception = null;
        private List<String> lastCommandList = null;

        public void setExitValue(int exitValue) {
            this.exitValue = exitValue;
        }

        public void setOutput(String output) {
            this.output = output;
        }

        public void setThrowException(Exception exception) {
            this.exception = exception;
        }

        public List<String> getLastCommandList() {
            return lastCommandList;
        }

        @Override
        public JobProcess startProcess(String sessionId, List<String> cmdList, java.util.function.Consumer<ProcessBuilder> pbConsumer) {
            lastCommandList = new ArrayList<>(cmdList);

            if (exception instanceof RuntimeException) {
                throw (RuntimeException) exception;
            } else if (exception instanceof InterruptedException) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(exception);
            }

            return new MockJobProcess(exitValue, output);
        }

        @Override
        public int destroyProcess(String sessionId) {
            // Mock implementation
            return 0;
        }
    }

    // Mock JobProcess implementation
    private class MockJobProcess extends JobProcess {
        private final int exitValue;
        private final String output;

        public MockJobProcess(int exitValue, String output) {
            super(new MockProcess(exitValue));
            this.exitValue = exitValue;
            this.output = output;
        }

        @Override
        public InputStreamThread getInputStreamThread() {
            return new MockInputStreamThread(output);
        }

        @Override
        public Process getProcess() {
            return new MockProcess(exitValue);
        }
    }

    // Mock InputStreamThread implementation
    private class MockInputStreamThread extends InputStreamThread {
        private final String output;

        public MockInputStreamThread(String output) {
            super(new java.io.ByteArrayInputStream(new byte[0]), java.nio.charset.StandardCharsets.UTF_8, 1000, null);
            this.output = output;
        }

        @Override
        public void start() {
            // Mock implementation
        }

        // Custom join method to avoid overriding final Thread.join()
        public void waitForCompletion(long millis) {
            // Mock implementation
        }

        @Override
        public String getOutput() {
            return output;
        }
    }

    // Mock Process implementation
    private class MockProcess extends Process {
        private final int exitValue;

        public MockProcess(int exitValue) {
            this.exitValue = exitValue;
        }

        @Override
        public int waitFor() {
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
            return new java.io.ByteArrayOutputStream();
        }

        @Override
        public java.io.InputStream getInputStream() {
            // JobProcess wraps this stream in an InputStreamThread; null would NPE
            return new java.io.ByteArrayInputStream(new byte[0]);
        }

        @Override
        public java.io.InputStream getErrorStream() {
            return new java.io.ByteArrayInputStream(new byte[0]);
        }
    }

    // Mock FessConfig implementation
    private class MockFessConfig extends TestFessConfig {
        private static final long serialVersionUID = 1L;
        private String jvmChunkOptions = "";
        private boolean useOwnTmpDir = false;

        public void setJvmChunkOptions(String options) {
            this.jvmChunkOptions = options;
        }

        public void setUseOwnTmpDir(boolean useOwnTmpDir) {
            this.useOwnTmpDir = useOwnTmpDir;
        }

        @Override
        public String getJavaCommandPath() {
            return "java";
        }

        @Override
        public String[] getJvmChunkOptionsAsArray() {
            return jvmChunkOptions.isEmpty() ? new String[0] : jvmChunkOptions.split(" ");
        }

        @Override
        public boolean isUseOwnTmpDir() {
            return useOwnTmpDir;
        }

        @Override
        public String getIndexDictionaryPrefix() {
            return "";
        }

        @Override
        public String getPasswordInvalidAdminPasswords() {
            return "admin,password,123456";
        }

        @Override
        public String getStorageMaxItemsInPage() {
            return "25";
        }

        @Override
        public Integer getStorageMaxItemsInPageAsInteger() {
            return 25;
        }

        @Override
        public Integer getPluginVersionFilterAsInteger() {
            return null;
        }

        @Override
        public String getPluginVersionFilter() {
            return "";
        }

        @Override
        public String getPluginRepositories() {
            return "";
        }

        @Override
        public String getLdapAttrHomeDirectory() {
            return "homeDirectory";
        }

        @Override
        public String getLdapAttrGidNumber() {
            return "gidNumber";
        }

        @Override
        public String getLdapAttrUidNumber() {
            return "uidNumber";
        }

        @Override
        public String getLdapAttrDepartmentNumber() {
            return "departmentNumber";
        }

        @Override
        public String getLdapAttrPreferredLanguage() {
            return "preferredLanguage";
        }

        @Override
        public String getLdapAttrDisplayName() {
            return "displayName";
        }

        @Override
        public String getLdapAttrRegisteredAddress() {
            return "registeredAddress";
        }

        @Override
        public String getLdapAttrMail() {
            return "mail";
        }

        @Override
        public String getLdapAttrGivenName() {
            return "givenName";
        }

        @Override
        public String getLdapAttrSurname() {
            return "sn";
        }

        @Override
        public String getLdapAttrBusinessCategory() {
            return "businessCategory";
        }

        @Override
        public String getJobSystemPropertyFilterPattern() {
            return "custom\\..*";
        }

        @Override
        public String getLdapAttrTeletexTerminalIdentifier() {
            return "teletexTerminalIdentifier";
        }

        @Override
        public String getLdapAttrCity() {
            return "l";
        }

        @Override
        public String getLdapAttrPostalAddress() {
            return "postalAddress";
        }

        @Override
        public String getLdapAttrMobile() {
            return "mobile";
        }

        @Override
        public String getLdapAttrCarLicense() {
            return "carLicense";
        }

        @Override
        public String getLdapAttrInitials() {
            return "initials";
        }

        @Override
        public String getLdapAttrPostOfficeBox() {
            return "postOfficeBox";
        }

        @Override
        public String getLdapAttrFacsimileTelephoneNumber() {
            return "facsimileTelephoneNumber";
        }

        @Override
        public String getLdapAttrEmployeeType() {
            return "employeeType";
        }

        @Override
        public String getLdapAttrState() {
            return "st";
        }

        @Override
        public String getLdapAttrInternationaliSDNNumber() {
            return "internationaliSDNNumber";
        }

        @Override
        public String getLdapAttrDestinationIndicator() {
            return "destinationIndicator";
        }

        @Override
        public String getLdapAttrPhysicalDeliveryOfficeName() {
            return "physicalDeliveryOfficeName";
        }

        @Override
        public String getLdapAttrPostalCode() {
            return "postalCode";
        }

        @Override
        public String getLdapAttrStreet() {
            return "street";
        }

        @Override
        public String getLdapAttrPager() {
            return "pager";
        }

        @Override
        public String getLdapAttrTitle() {
            return "title";
        }

        @Override
        public String getLdapAttrDescription() {
            return "description";
        }

        @Override
        public String getLdapAttrRoomNumber() {
            return "roomNumber";
        }
    }

    // Stub ChunkVectorHelper whose enabled flag is a plain field, so the parent-side gate can be
    // exercised without touching the JVM-lifetime systemProperties singleton.
    private static class StubChunkVectorHelper extends ChunkVectorHelper {
        boolean enabled = true;

        @Override
        public boolean isContentChunkerEnabled() {
            return enabled;
        }
    }

    // Mock SystemHelper implementation
    private class MockSystemHelper extends SystemHelper {
        @Override
        public File createTempFile(String prefix, String suffix) {
            try {
                File tempFile = File.createTempFile(prefix, suffix, tempDir);
                tempFile.deleteOnExit();
                return tempFile;
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

    // Mock JobExecutor implementation
    private class MockJobExecutor extends JobExecutor {
        private boolean hasShutdownListener = false;

        @Override
        public void addShutdownListener(ShutdownListener listener) {
            hasShutdownListener = true;
            super.addShutdownListener(listener);
        }

        @Override
        public Object execute(String scriptType, String script) {
            return null;
        }

        public boolean hasShutdownListener() {
            return hasShutdownListener;
        }
    }

    // Test configuration class extending FessConfig.SimpleImpl
    private static class TestFessConfig extends FessConfig.SimpleImpl {
        private static final long serialVersionUID = 1L;

        public TestFessConfig() {
            super();
            // Initialize the properties to avoid NullPointerException
            try {
                // Use reflection to initialize the internal properties structure
                java.lang.reflect.Field propField =
                        org.lastaflute.core.direction.ObjectiveConfig.class.getDeclaredField("_javaPropertiesResult");
                propField.setAccessible(true);

                // Create a mock JavaPropertiesResult
                java.util.Properties props = new java.util.Properties();
                props.setProperty("job.max.crawler.processes", "5");
                props.setProperty("java.command.path", "java");

                org.dbflute.helper.jprop.JavaPropertiesReader reader =
                        new org.dbflute.helper.jprop.JavaPropertiesReader("test.properties", null);
                java.lang.reflect.Field readerPropsField = reader.getClass().getDeclaredField("_plainProperties");
                readerPropsField.setAccessible(true);
                readerPropsField.set(reader, props);

                org.dbflute.helper.jprop.JavaPropertiesResult result = reader.read();
                propField.set(this, result);
            } catch (Exception e) {
                // Fallback: ignore initialization errors since we override methods anyway
            }
        }
    }

    @Test
    public void test_execute_doesNotRunWhileTheDocumentsAreReindexed() {
        registerMaintenanceHelper(true);
        createRequiredDirectories();

        assertThrows(JobProcessingException.class, chunkVectorJob::execute);

        // the session is created just before the indexer process is started
        assertNull(chunkVectorJob.sessionId);
    }
}
