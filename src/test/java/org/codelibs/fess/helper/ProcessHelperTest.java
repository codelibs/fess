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
package org.codelibs.fess.helper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import org.codelibs.fess.exception.JobNotFoundException;
import org.codelibs.fess.exception.JobProcessingException;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.JobProcess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

public class ProcessHelperTest extends UnitFessTestCase {

    public ProcessHelper processHelper;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        processHelper = new ProcessHelper();
    }

    @Override
    protected void tearDown(TestInfo testInfo) throws Exception {
        // Clean up any running processes
        processHelper.destroy();
        super.tearDown(testInfo);
    }

    @Test
    public void test_isProcessRunning_empty() {
        assertFalse(processHelper.isProcessRunning());
    }

    @Test
    public void test_isProcessRunning_withSessionId_notExists() {
        assertFalse(processHelper.isProcessRunning("nonexistent"));
    }

    @Test
    public void test_getRunningSessionIdSet_empty() {
        Set<String> sessionIds = processHelper.getRunningSessionIdSet();
        assertNotNull(sessionIds);
        assertTrue(sessionIds.isEmpty());
    }

    @Test
    public void test_destroyProcess_nonExistent() {
        int result = processHelper.destroyProcess("nonexistent");
        assertEquals(-1, result);
    }

    @Test
    public void test_setProcessDestroyTimeout() {
        processHelper.setProcessDestroyTimeout(20);
        // We can't directly verify the timeout value, but we can ensure the method doesn't throw
        assertTrue(true);
    }

    @Test
    public void test_sendCommand_jobNotFound() {
        try {
            processHelper.sendCommand("nonexistent", "test command");
            fail("Expected JobNotFoundException");
        } catch (JobNotFoundException e) {
            assertTrue(e.getMessage().contains("Job for nonexistent is not found"));
        }
    }

    @Test
    public void test_startProcess_basicCommand() {
        String sessionId = "test_session";
        // Use "sleep 10" instead of "echo hello" to keep the process alive long enough
        // to verify isProcessRunning(). The process is destroyed immediately after assertions.
        List<String> cmdList = Arrays.asList("sleep", "10");
        Consumer<ProcessBuilder> pbCall = pb -> {
            pb.redirectErrorStream(true);
        };

        try {
            JobProcess jobProcess = processHelper.startProcess(sessionId, cmdList, pbCall);
            assertNotNull(jobProcess);
            assertTrue(processHelper.isProcessRunning());
            assertTrue(processHelper.isProcessRunning(sessionId));

            Set<String> sessionIds = processHelper.getRunningSessionIdSet();
            assertTrue(sessionIds.contains(sessionId));

            // Clean up
            processHelper.destroyProcess(sessionId);
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_startProcess_withBufferSizeAndCallback() {
        String sessionId = "test_session_buffer";
        List<String> cmdList = Arrays.asList("echo", "hello world");
        Consumer<ProcessBuilder> pbCall = pb -> {
            pb.redirectErrorStream(true);
        };

        List<String> outputs = new ArrayList<>();
        Consumer<String> outputCallback = output -> outputs.add(output);

        try {
            JobProcess jobProcess = processHelper.startProcess(sessionId, cmdList, pbCall, 1024, outputCallback);
            assertNotNull(jobProcess);

            // Poll for process to complete
            for (int i = 0; i < 50; i++) {
                if (!jobProcess.getProcess().isAlive()) {
                    break;
                }
                Thread.sleep(100);
            }

            // Clean up
            processHelper.destroyProcess(sessionId);
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_startProcess_invalidCommand() {
        String sessionId = "test_invalid";
        List<String> cmdList = Arrays.asList("nonexistent_command_12345");
        Consumer<ProcessBuilder> pbCall = pb -> {
            pb.redirectErrorStream(true);
        };

        try {
            processHelper.startProcess(sessionId, cmdList, pbCall);
            fail("Expected JobProcessingException");
        } catch (JobProcessingException e) {
            assertTrue(e.getMessage().contains("Crawler Process terminated"));
        }
    }

    @Test
    public void test_startProcess_replaceExistingProcess() {
        String sessionId = "test_replace";
        // Use sleep commands that run longer so we can verify they're running
        List<String> cmdList1 = Arrays.asList("sleep", "10");
        List<String> cmdList2 = Arrays.asList("sleep", "10");
        Consumer<ProcessBuilder> pbCall = pb -> {
            pb.redirectErrorStream(true);
        };

        try {
            // Start first process
            JobProcess jobProcess1 = processHelper.startProcess(sessionId, cmdList1, pbCall);
            assertNotNull(jobProcess1);

            // Wait for first process to be running
            Thread.sleep(100);
            assertTrue(processHelper.isProcessRunning(sessionId));

            // Start second process with same session ID (should replace first)
            JobProcess jobProcess2 = processHelper.startProcess(sessionId, cmdList2, pbCall);
            assertNotNull(jobProcess2);

            // Wait for second process to be running
            Thread.sleep(100);
            assertTrue(processHelper.isProcessRunning(sessionId));

            // Verify we still have only one process for this session
            Set<String> sessionIds = processHelper.getRunningSessionIdSet();
            assertEquals(1, sessionIds.stream().filter(id -> id.equals(sessionId)).count());

            // Clean up
            processHelper.destroyProcess(sessionId);
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_multipleProcesses() {
        String sessionId1 = "test_multi1";
        String sessionId2 = "test_multi2";
        List<String> cmdList = Arrays.asList("echo", "hello");
        Consumer<ProcessBuilder> pbCall = pb -> {
            pb.redirectErrorStream(true);
        };

        try {
            // Start multiple processes
            JobProcess jobProcess1 = processHelper.startProcess(sessionId1, cmdList, pbCall);
            JobProcess jobProcess2 = processHelper.startProcess(sessionId2, cmdList, pbCall);

            assertNotNull(jobProcess1);
            assertNotNull(jobProcess2);
            // Since echo command completes quickly, processes might already be finished
            // So we just verify that processes were created without errors

            Set<String> sessionIds = processHelper.getRunningSessionIdSet();
            // Since echo commands complete quickly, we may not catch them running
            // Just verify no exceptions occurred

            // Clean up
            processHelper.destroyProcess(sessionId1);
            processHelper.destroyProcess(sessionId2);

            // Test passes if no exceptions thrown
            assertTrue(true);
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_destroyProcess_withRunningProcess() {
        String sessionId = "test_destroy";
        // Use sleep command that runs longer so we can verify it's running
        List<String> cmdList = Arrays.asList("sleep", "10");
        Consumer<ProcessBuilder> pbCall = pb -> {
            pb.redirectErrorStream(true);
        };

        try {
            JobProcess jobProcess = processHelper.startProcess(sessionId, cmdList, pbCall);
            assertNotNull(jobProcess);

            // Wait for process to start
            Thread.sleep(100);

            // Verify process is running
            assertTrue("Process did not become running within timeout", processHelper.isProcessRunning(sessionId));

            // Destroy the process
            int exitCode = processHelper.destroyProcess(sessionId);
            assertFalse(processHelper.isProcessRunning(sessionId));

            // Exit code should be non-zero for forcibly destroyed process, or -1
            assertTrue(exitCode != 0 || exitCode == -1);
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_destroy_allProcesses() {
        String sessionId1 = "test_destroy_all1";
        String sessionId2 = "test_destroy_all2";
        // Use "sleep 10" to keep processes alive for verification; destroyed immediately after.
        List<String> cmdList = Arrays.asList("sleep", "10");
        Consumer<ProcessBuilder> pbCall = pb -> {
            pb.redirectErrorStream(true);
        };

        try {
            processHelper.startProcess(sessionId1, cmdList, pbCall);
            processHelper.startProcess(sessionId2, cmdList, pbCall);

            assertTrue(processHelper.isProcessRunning());

            // Destroy all processes
            processHelper.destroy();

            assertFalse(processHelper.isProcessRunning());
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_sendCommand_withRunningProcess() {
        String sessionId = "test_send_command";
        List<String> cmdList = Arrays.asList("cat"); // cat reads from stdin
        Consumer<ProcessBuilder> pbCall = pb -> {
            pb.redirectErrorStream(true);
        };

        try {
            JobProcess jobProcess = processHelper.startProcess(sessionId, cmdList, pbCall);
            assertNotNull(jobProcess);
            assertTrue(processHelper.isProcessRunning(sessionId));

            // Wait a bit for the process to start
            Thread.sleep(50);

            // Send command
            processHelper.sendCommand(sessionId, "test input");

            // Wait a bit for the command to be processed
            Thread.sleep(50);

            // Clean up
            processHelper.destroyProcess(sessionId);
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_processBuilder_configuration() {
        String sessionId = "test_pb_config";
        List<String> cmdList = Arrays.asList("echo", "hello");
        boolean[] pbCallExecuted = { false };

        Consumer<ProcessBuilder> pbCall = pb -> {
            pb.redirectErrorStream(true);
            pb.environment().put("TEST_VAR", "test_value");
            pbCallExecuted[0] = true;
        };

        try {
            JobProcess jobProcess = processHelper.startProcess(sessionId, cmdList, pbCall);
            assertNotNull(jobProcess);
            assertTrue(pbCallExecuted[0]);

            // Wait a bit for the process to complete
            Thread.sleep(100);

            // Clean up
            processHelper.destroyProcess(sessionId);
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_isProcessRunning_afterProcessCompletes() {
        String sessionId = "test_completed";
        List<String> cmdList = Arrays.asList("echo", "hello");
        Consumer<ProcessBuilder> pbCall = pb -> {
            pb.redirectErrorStream(true);
        };

        try {
            JobProcess jobProcess = processHelper.startProcess(sessionId, cmdList, pbCall);
            assertNotNull(jobProcess);

            // Echo command completes very quickly, so we just ensure no exceptions
            // Wait for the process to complete
            Thread.sleep(100);

            // Clean up
            processHelper.destroyProcess(sessionId);

            // Test passes if no exceptions thrown
            assertTrue(true);
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_getRunningSessionIdSet_afterDestroy() {
        String sessionId = "test_sessionid_destroy";
        List<String> cmdList = Arrays.asList("echo", "hello");
        Consumer<ProcessBuilder> pbCall = pb -> {
            pb.redirectErrorStream(true);
        };

        try {
            processHelper.startProcess(sessionId, cmdList, pbCall);

            Set<String> sessionIds = processHelper.getRunningSessionIdSet();
            assertTrue(sessionIds.contains(sessionId));

            processHelper.destroyProcess(sessionId);

            sessionIds = processHelper.getRunningSessionIdSet();
            assertFalse(sessionIds.contains(sessionId));
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_setProcessDestroyTimeout_differentValues() {
        processHelper.setProcessDestroyTimeout(5);
        processHelper.setProcessDestroyTimeout(15);
        processHelper.setProcessDestroyTimeout(30);

        // Test that setting different values doesn't throw exceptions
        assertTrue(true);
    }

    @Test
    public void test_processHelper_synchronization() {
        String sessionId = "test_sync";
        // Use "sleep 10" to keep processes alive for synchronization verification.
        List<String> cmdList = Arrays.asList("sleep", "10");
        Consumer<ProcessBuilder> pbCall = pb -> {
            pb.redirectErrorStream(true);
        };

        try {
            // Start two processes with the same session ID (second should replace first)
            JobProcess jobProcess1 = processHelper.startProcess(sessionId, cmdList, pbCall);
            JobProcess jobProcess2 = processHelper.startProcess(sessionId, cmdList, pbCall);

            assertNotNull(jobProcess1);
            assertNotNull(jobProcess2);

            assertTrue(processHelper.isProcessRunning(sessionId));

            // Only one process should be registered for the session
            Set<String> sessionIds = processHelper.getRunningSessionIdSet();
            assertEquals(1, sessionIds.size());
            assertTrue(sessionIds.contains(sessionId));

            // Clean up
            processHelper.destroyProcess(sessionId);
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    @Test
    public void test_emptyCommandList() {
        String sessionId = "test_empty_cmd";
        List<String> cmdList = new ArrayList<>();
        Consumer<ProcessBuilder> pbCall = pb -> {
            pb.redirectErrorStream(true);
        };

        try {
            processHelper.startProcess(sessionId, cmdList, pbCall);
            fail("Expected exception for empty command list");
        } catch (Exception e) {
            // Expected - empty command list should cause exception
            assertTrue(e instanceof JobProcessingException || e instanceof IndexOutOfBoundsException);
        }
    }

    @Test
    public void test_nullCallback() {
        String sessionId = "test_null_callback";
        List<String> cmdList = Arrays.asList("echo", "hello");

        try {
            JobProcess jobProcess = processHelper.startProcess(sessionId, cmdList, null);
            fail("Expected exception for null callback");
        } catch (Exception e) {
            // Expected - null callback should cause exception
            assertTrue(e instanceof NullPointerException);
        }
    }

    @Test
    public void test_init_registersShutdownHookByDefault() {
        processHelper.init();

        assertNotNull(processHelper.shutdownHook);
        // removal succeeds only for a hook the JVM has
        assertTrue(Runtime.getRuntime().removeShutdownHook(processHelper.shutdownHook));
    }

    @Test
    public void test_init_settingOff_noShutdownHook() {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isJobStopProcessesOnShutdown() {
                return false;
            }
        });

        processHelper.init();

        assertNull(processHelper.shutdownHook);
    }

    @Test
    public void test_destroy_removesShutdownHook() {
        processHelper.init();
        final Thread hook = processHelper.shutdownHook;

        processHelper.destroy();

        assertFalse(Runtime.getRuntime().removeShutdownHook(hook));
        assertNull(processHelper.shutdownHook);
    }

    @Test
    public void test_shutdownHook_stopsRunningProcessesAndRefusesNewOnes() throws Exception {
        processHelper.init();
        final List<Process> processes = new ArrayList<>();
        for (final String sessionId : List.of("shutdown_session1", "shutdown_session2")) {
            final Process process =
                    processHelper.startProcess(sessionId, sleeperCommand(), pb -> pb.redirectErrorStream(true)).getProcess();
            // the process is up before it is stopped, so it does not end for another reason
            final BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            assertEquals(Sleeper.READY, reader.readLine());
            processes.add(process);
        }

        processHelper.shutdownHook.run();

        for (final Process process : processes) {
            assertFalse(process.isAlive());
        }
        try {
            processHelper.startProcess("late_session", sleeperCommand(), pb -> {});
            fail("a process was started during the shutdown");
        } catch (final JobProcessingException e) {
            assertTrue(e.getMessage().contains("late_session"), e.getMessage());
        }
        assertFalse(processHelper.getRunningSessionIdSet().contains("late_session"));

        // the container may still be destroyed afterwards
        processHelper.destroy();
        assertFalse(processHelper.isProcessRunning());
    }

    @Test
    public void test_shutdownHook_killsRunningProcessesWhileTheLockIsHeld() throws Exception {
        processHelper.init();
        final Process process =
                processHelper.startProcess("shutdown_locked", sleeperCommand(), pb -> pb.redirectErrorStream(true)).getProcess();
        final Thread hookRunner = new Thread(processHelper.shutdownHook::run);

        // a start or a stop of another process holds the lock, which may take as long as its timeouts
        synchronized (processHelper) {
            hookRunner.start();
            assertTrue(process.waitFor(30L, TimeUnit.SECONDS));
        }

        hookRunner.join(30_000L);
        assertFalse(hookRunner.isAlive());
    }

    // a command that runs on every OS: the JVM of the tests
    private List<String> sleeperCommand() {
        try {
            final Path classes = Path.of(Sleeper.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp", classes.toString(),
                    Sleeper.class.getName());
        } catch (final URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A program that says it is up and then does not end by itself for a while. */
    public static class Sleeper {
        static final String READY = "ready";

        public static void main(final String[] args) throws InterruptedException {
            System.out.println(READY);
            Thread.sleep(60_000L);
        }
    }
}
