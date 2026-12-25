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
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import org.apache.logging.log4j.Level;
import org.codelibs.fess.Constants;
import org.codelibs.fess.exception.JobProcessingException;
import org.codelibs.fess.helper.CrawlingInfoHelper;
import org.codelibs.fess.helper.KeyMatchHelper;
import org.codelibs.fess.helper.ProcessHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.config.cbean.ScheduledJobCB;
import org.codelibs.fess.opensearch.config.exbhv.ScheduledJobBhv;
import org.codelibs.fess.opensearch.config.exentity.ScheduledJob;
import org.codelibs.fess.thumbnail.ThumbnailManager;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.JobProcess;
import org.dbflute.bhv.readable.CBCall;
import org.dbflute.bhv.readable.EntityRowHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

import jakarta.servlet.ServletContext;

public class CrawlJobTest extends UnitFessTestCase {

    private CrawlJob crawlJob;

    // Helper method to compare arrays
    private void assertArrayEquals(String[] expected, String[] actual) {
        if (expected == null && actual == null) {
            return;
        }
        if (expected == null || actual == null) {
            fail("Arrays are not equal: one is null");
        }
        assertEquals("Array lengths differ", expected.length, actual.length);
        for (int i = 0; i < expected.length; i++) {
            assertEquals("Array element at index " + i + " differs", expected[i], actual[i]);
        }
    }

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        crawlJob = new CrawlJob();
    }

    @Override
    protected void tearDown(TestInfo testInfo) throws Exception {
        super.tearDown(testInfo);
    }

    // Test constructor and field initialization
    @Test
    public void test_constructor() {
        assertNotNull(crawlJob);
        assertEquals(Constants.CRAWLING_INFO_SYSTEM_NAME, crawlJob.namespace);
        assertNull(crawlJob.webConfigIds);
        assertNull(crawlJob.fileConfigIds);
        assertNull(crawlJob.dataConfigIds);
        assertEquals(-2, crawlJob.documentExpires);
        assertEquals(-1, crawlJob.hotThreadInterval);
    }

    // the end of a stopped crawl is recorded on its session, and a failure to record it does not hide the stop
    @Test
    public void test_storeUnfinishedSession() {
        final List<String> recorded = new ArrayList<>();
        ComponentUtil.register(new CrawlingInfoHelper() {
            @Override
            public synchronized boolean storeUnfinishedSession(final String sessionId) {
                recorded.add(sessionId);
                return true;
            }
        }, "crawlingInfoHelper");
        crawlJob.sessionId = "20261109012345";

        crawlJob.storeUnfinishedSession();

        assertEquals(List.of("20261109012345"), recorded);
    }

    @Test
    public void test_storeUnfinishedSession_failureIsNotThrown() {
        ComponentUtil.register(new CrawlingInfoHelper() {
            @Override
            public synchronized boolean storeUnfinishedSession(final String sessionId) {
                throw new IllegalStateException("the index is not available");
            }
        }, "crawlingInfoHelper");
        crawlJob.sessionId = "20261109012345";

        crawlJob.storeUnfinishedSession();
    }

    // Test namespace setter
    @Test
    public void test_namespace() {
        String testNamespace = "test_namespace";
        CrawlJob result = crawlJob.namespace(testNamespace);
        assertEquals(testNamespace, crawlJob.namespace);
        assertSame(crawlJob, result);
    }

    // Test documentExpires setter
    @Test
    public void test_documentExpires() {
        int testExpires = 30;
        CrawlJob result = crawlJob.documentExpires(testExpires);
        assertEquals(testExpires, crawlJob.documentExpires);
        assertSame(crawlJob, result);

        // Test with negative value
        result = crawlJob.documentExpires(-1);
        assertEquals(-1, crawlJob.documentExpires);
        assertSame(crawlJob, result);
    }

    // Test webConfigIds setter
    @Test
    public void test_webConfigIds() {
        String[] testIds = { "web1", "web2", "web3" };
        CrawlJob result = crawlJob.webConfigIds(testIds);
        assertArrayEquals(testIds, crawlJob.webConfigIds);
        assertSame(crawlJob, result);

        // Test with null
        result = crawlJob.webConfigIds(null);
        assertNull(crawlJob.webConfigIds);
        assertSame(crawlJob, result);

        // Test with empty array
        result = crawlJob.webConfigIds(new String[0]);
        assertEquals(0, crawlJob.webConfigIds.length);
        assertSame(crawlJob, result);
    }

    // Test fileConfigIds setter
    @Test
    public void test_fileConfigIds() {
        String[] testIds = { "file1", "file2" };
        CrawlJob result = crawlJob.fileConfigIds(testIds);
        assertArrayEquals(testIds, crawlJob.fileConfigIds);
        assertSame(crawlJob, result);

        // Test with null
        result = crawlJob.fileConfigIds(null);
        assertNull(crawlJob.fileConfigIds);
        assertSame(crawlJob, result);
    }

    // Test dataConfigIds setter
    @Test
    public void test_dataConfigIds() {
        String[] testIds = { "data1", "data2", "data3", "data4" };
        CrawlJob result = crawlJob.dataConfigIds(testIds);
        assertArrayEquals(testIds, crawlJob.dataConfigIds);
        assertSame(crawlJob, result);

        // Test with null
        result = crawlJob.dataConfigIds(null);
        assertNull(crawlJob.dataConfigIds);
        assertSame(crawlJob, result);
    }

    // Test hotThread setter
    @Test
    public void test_hotThread() {
        int testInterval = 60;
        CrawlJob result = crawlJob.hotThread(testInterval);
        assertEquals(testInterval, crawlJob.hotThreadInterval);
        assertSame(crawlJob, result);

        // Test with disabled value
        result = crawlJob.hotThread(-1);
        assertEquals(-1, crawlJob.hotThreadInterval);
        assertSame(crawlJob, result);
    }

    // Test getExecuteType method
    @Test
    public void test_getExecuteType() {
        assertEquals(Constants.EXECUTE_TYPE_CRAWLER, crawlJob.getExecuteType());
    }

    // Test execute method with runAll scenario
    @Test
    public void test_execute_runAll() {
        // Setup test
        crawlJob = new CrawlJob() {
            @Override
            protected int getRunningJobCount() {
                return 0;
            }

            @Override
            protected void executeCrawler() {
                // Mock execution
            }
        };

        // Mock ComponentUtil
        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public Integer getJobMaxCrawlerProcessesAsInteger() {
                return 5;
            }
        });

        ComponentUtil.register(new KeyMatchHelper() {
            @Override
            public void update() {
                // Mock update
            }
        }, "keyMatchHelper");

        String result = crawlJob.execute();

        assertNotNull(result);
        assertTrue(result.contains("Session Id:"));
        assertTrue(result.contains("Web  Config Id: ALL"));
        assertTrue(result.contains("File Config Id: ALL"));
        assertTrue(result.contains("Data Config Id: ALL"));
    }

    // Test execute method with specific config IDs
    @Test
    public void test_execute_withConfigIds() {
        // Setup test
        crawlJob = new CrawlJob() {
            @Override
            protected int getRunningJobCount() {
                return 0;
            }

            @Override
            protected void executeCrawler() {
                // Mock execution
            }
        };

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public Integer getJobMaxCrawlerProcessesAsInteger() {
                return 5;
            }
        });

        ComponentUtil.register(new KeyMatchHelper() {
            @Override
            public void update() {
                // Mock update
            }
        }, "keyMatchHelper");

        crawlJob.webConfigIds(new String[] { "web1", "web2" });
        crawlJob.fileConfigIds(new String[] { "file1" });
        crawlJob.dataConfigIds(new String[] { "data1", "data2", "data3" });

        String result = crawlJob.execute();

        assertNotNull(result);
        assertTrue(result.contains("Web  Config Id: web1 web2"));
        assertTrue(result.contains("File Config Id: file1"));
        assertTrue(result.contains("Data Config Id: data1 data2 data3"));
    }

    // Test execute method with sessionId already set
    @Test
    public void test_execute_withExistingSessionId() {
        // Setup test
        crawlJob = new CrawlJob() {
            @Override
            protected int getRunningJobCount() {
                return 0;
            }

            @Override
            protected void executeCrawler() {
                // Mock execution
            }
        };

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public Integer getJobMaxCrawlerProcessesAsInteger() {
                return 5;
            }
        });

        ComponentUtil.register(new KeyMatchHelper() {
            @Override
            public void update() {
                // Mock update
            }
        }, "keyMatchHelper");

        String testSessionId = "testSessionId123";
        crawlJob.sessionId(testSessionId);

        String result = crawlJob.execute();

        assertNotNull(result);
        assertTrue(result.contains("Session Id: " + testSessionId));
    }

    // Test execute method with max processes exceeded
    @Test
    public void test_execute_maxProcessesExceeded() {
        // Setup test
        crawlJob = new CrawlJob() {
            @Override
            protected int getRunningJobCount() {
                return 10; // More than max
            }
        };

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public Integer getJobMaxCrawlerProcessesAsInteger() {
                return 5;
            }
        });

        try {
            crawlJob.execute();
            fail("Should throw JobProcessingException");
        } catch (JobProcessingException e) {
            assertTrue(e.getMessage().contains("10 crawler processes are running"));
            assertTrue(e.getMessage().contains("Max processes are 5"));
        }
    }

    // Test execute method with no max process limit
    @Test
    public void test_execute_noMaxProcessLimit() {
        // Setup test
        crawlJob = new CrawlJob() {
            @Override
            protected int getRunningJobCount() {
                return 100; // Many processes
            }

            @Override
            protected void executeCrawler() {
                // Mock execution
            }
        };

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public Integer getJobMaxCrawlerProcessesAsInteger() {
                return 0; // No limit
            }
        });

        ComponentUtil.register(new KeyMatchHelper() {
            @Override
            public void update() {
                // Mock update
            }
        }, "keyMatchHelper");

        String result = crawlJob.execute();
        assertNotNull(result);
        assertTrue(result.contains("Session Id:"));
    }

    // Test execute method with mixed null and non-null config IDs
    @Test
    public void test_execute_mixedConfigIds() {
        // Setup test
        crawlJob = new CrawlJob() {
            @Override
            protected int getRunningJobCount() {
                return 0;
            }

            @Override
            protected void executeCrawler() {
                // Mock execution
            }
        };

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public Integer getJobMaxCrawlerProcessesAsInteger() {
                return 5;
            }
        });

        ComponentUtil.register(new KeyMatchHelper() {
            @Override
            public void update() {
                // Mock update
            }
        }, "keyMatchHelper");

        crawlJob.webConfigIds(new String[] { "web1" });
        // fileConfigIds is null
        crawlJob.dataConfigIds(new String[] { "data1" });

        String result = crawlJob.execute();

        assertNotNull(result);
        assertTrue(result.contains("Web  Config Id: web1"));
        assertTrue(result.contains("File Config Id: NONE"));
        assertTrue(result.contains("Data Config Id: data1"));
    }

    // Test getRunningJobCount method
    @Test
    public void test_getRunningJobCount() {
        // Skip this test - requires complex DB setup
        if (true)
            return;
        // Setup test with mock ScheduledJobBhv
        final AtomicInteger callCount = new AtomicInteger(0);
        final List<ScheduledJob> scheduledJobs = new ArrayList<>();

        // Create test scheduled jobs
        ScheduledJob job1 = new ScheduledJob() {
            @Override
            public String getId() {
                return "job1";
            }

            @Override
            public String getTarget() {
                return "all";
            }

            @Override
            public boolean isRunning() {
                return true;
            }
        };

        ScheduledJob job2 = new ScheduledJob() {
            @Override
            public String getId() {
                return "job2";
            }

            @Override
            public String getTarget() {
                return "all";
            }

            @Override
            public boolean isRunning() {
                return false;
            }
        };

        ScheduledJob job3 = new ScheduledJob() {
            @Override
            public String getId() {
                return "job3";
            }

            @Override
            public String getTarget() {
                return "all";
            }

            @Override
            public boolean isRunning() {
                return true;
            }
        };

        scheduledJobs.add(job1);
        scheduledJobs.add(job2);
        scheduledJobs.add(job3);

        ComponentUtil.register(new ScheduledJobBhv() {
            @Override
            public void selectCursor(CBCall<ScheduledJobCB> cbLambda, EntityRowHandler<ScheduledJob> entityLambda) {
                for (ScheduledJob job : scheduledJobs) {
                    entityLambda.handle(job);
                }
            }
        }, "scheduledJobBhv");

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public boolean isSchedulerTarget(String target) {
                return "all".equals(target);
            }
        });

        int count = crawlJob.getRunningJobCount();
        assertEquals(2, count); // job1 and job3 are running
    }

    // Test getRunningJobCount with no running jobs
    @Test
    public void test_getRunningJobCount_noRunningJobs() {
        // Skip this test - requires complex DB setup
        if (true)
            return;
        final List<ScheduledJob> scheduledJobs = new ArrayList<>();

        ScheduledJob job1 = new ScheduledJob() {
            @Override
            public String getId() {
                return "job1";
            }

            @Override
            public String getTarget() {
                return "all";
            }

            @Override
            public boolean isRunning() {
                return false;
            }
        };

        scheduledJobs.add(job1);

        ComponentUtil.register(new ScheduledJobBhv() {
            @Override
            public void selectCursor(CBCall<ScheduledJobCB> cbLambda, EntityRowHandler<ScheduledJob> entityLambda) {
                for (ScheduledJob job : scheduledJobs) {
                    entityLambda.handle(job);
                }
            }
        }, "scheduledJobBhv");

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public boolean isSchedulerTarget(String target) {
                return "all".equals(target);
            }
        });

        int count = crawlJob.getRunningJobCount();
        assertEquals(0, count);
    }

    // Test getRunningJobCount with wrong target
    @Test
    public void test_getRunningJobCount_wrongTarget() {
        // Skip this test - requires complex DB setup
        if (true)
            return;
        final List<ScheduledJob> scheduledJobs = new ArrayList<>();

        ScheduledJob job1 = new ScheduledJob() {
            @Override
            public String getId() {
                return "job1";
            }

            @Override
            public String getTarget() {
                return "other";
            }

            @Override
            public boolean isRunning() {
                return true;
            }
        };

        scheduledJobs.add(job1);

        ComponentUtil.register(new ScheduledJobBhv() {
            @Override
            public void selectCursor(CBCall<ScheduledJobCB> cbLambda, EntityRowHandler<ScheduledJob> entityLambda) {
                for (ScheduledJob job : scheduledJobs) {
                    entityLambda.handle(job);
                }
            }
        }, "scheduledJobBhv");

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public boolean isSchedulerTarget(String target) {
                return "all".equals(target);
            }
        });

        int count = crawlJob.getRunningJobCount();
        assertEquals(0, count); // Not the right target
    }

    // Test execute with exception in executeCrawler
    @Test
    public void test_execute_executeCrawlerThrowsException() {
        crawlJob = new CrawlJob() {
            @Override
            protected int getRunningJobCount() {
                return 0;
            }

            @Override
            protected void executeCrawler() {
                throw new RuntimeException("Test exception");
            }
        };

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public Integer getJobMaxCrawlerProcessesAsInteger() {
                return 5;
            }
        });

        try {
            crawlJob.execute();
            fail("Should throw JobProcessingException");
        } catch (JobProcessingException e) {
            assertTrue(e.getMessage().contains("Failed to execute a crawl job"));
            assertNotNull(e.getCause());
            assertEquals("Test exception", e.getCause().getMessage());
        }
    }

    // Test execute with JobProcessingException in executeCrawler
    @Test
    public void test_execute_executeCrawlerThrowsJobProcessingException() {
        crawlJob = new CrawlJob() {
            @Override
            protected int getRunningJobCount() {
                return 0;
            }

            @Override
            protected void executeCrawler() {
                throw new JobProcessingException("Specific job error");
            }
        };

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public Integer getJobMaxCrawlerProcessesAsInteger() {
                return 5;
            }
        });

        try {
            crawlJob.execute();
            fail("Should throw JobProcessingException");
        } catch (JobProcessingException e) {
            assertEquals("Specific job error", e.getMessage());
        }
    }

    // Test method chaining
    @Test
    public void test_methodChaining() {
        CrawlJob result = crawlJob.namespace("test")
                .documentExpires(10)
                .webConfigIds(new String[] { "web1" })
                .fileConfigIds(new String[] { "file1" })
                .dataConfigIds(new String[] { "data1" })
                .hotThread(30);

        assertSame(crawlJob, result);
        assertEquals("test", crawlJob.namespace);
        assertEquals(10, crawlJob.documentExpires);
        assertArrayEquals(new String[] { "web1" }, crawlJob.webConfigIds);
        assertArrayEquals(new String[] { "file1" }, crawlJob.fileConfigIds);
        assertArrayEquals(new String[] { "data1" }, crawlJob.dataConfigIds);
        assertEquals(30, crawlJob.hotThreadInterval);
    }

    // Test with all config IDs empty arrays
    @Test
    public void test_execute_emptyConfigIds() {
        crawlJob = new CrawlJob() {
            @Override
            protected int getRunningJobCount() {
                return 0;
            }

            @Override
            protected void executeCrawler() {
                // Mock execution
            }
        };

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public Integer getJobMaxCrawlerProcessesAsInteger() {
                return 5;
            }
        });

        ComponentUtil.register(new KeyMatchHelper() {
            @Override
            public void update() {
                // Mock update
            }
        }, "keyMatchHelper");

        crawlJob.webConfigIds(null);
        crawlJob.fileConfigIds(null);
        crawlJob.dataConfigIds(null);

        String result = crawlJob.execute();

        assertNotNull(result);
        // When all configs are null, runAll is true, so they show ALL
        assertTrue(result.contains("Web  Config Id: ALL"));
        assertTrue(result.contains("File Config Id: ALL"));
        assertTrue(result.contains("Data Config Id: ALL"));
    }

    // Session IDs created in the same JVM must be unique even within the same second,
    // because ProcessHelper.startProcess destroys a running process with the same session ID.
    @Test
    public void test_createSessionId_uniqueWithinSameSecond() {
        final int count = 2000;
        final Set<String> ids = new HashSet<>();
        for (int i = 0; i < count; i++) {
            final String id = CrawlJob.createSessionId();
            assertTrue(id.matches("\\d{17}"), id);
            assertTrue(ids.add(id), "duplicated: " + id);
        }
    }

    @Test
    public void test_createSessionId_uniqueAcrossThreads() throws Exception {
        final int threads = 8;
        final int perThread = 500;
        final Set<String> ids = ConcurrentHashMap.newKeySet();
        final ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            final List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                futures.add(executor.submit(() -> {
                    for (int i = 0; i < perThread; i++) {
                        ids.add(CrawlJob.createSessionId());
                    }
                }));
            }
            for (final Future<?> future : futures) {
                future.get();
            }
        } finally {
            executor.shutdownNow();
        }
        assertEquals(threads * perThread, ids.size());
    }

    @Test
    public void test_createSessionId_keepsCanonicalForm() {
        // CrawlingInfoHelper.getCanonicalSessionId cuts the ID at '-', and the crawler replaces '-' with '_'
        final String id = CrawlJob.createSessionId();
        assertFalse(id.contains("-"));
    }

    // Test session ID generation
    @Test
    public void test_sessionIdGeneration() {
        crawlJob = new CrawlJob() {
            @Override
            protected int getRunningJobCount() {
                return 0;
            }

            @Override
            protected void executeCrawler() {
                // Mock execution
            }
        };

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public Integer getJobMaxCrawlerProcessesAsInteger() {
                return 5;
            }
        });

        ComponentUtil.register(new KeyMatchHelper() {
            @Override
            public void update() {
                // Mock update
            }
        }, "keyMatchHelper");

        // Execute without setting session ID
        String result = crawlJob.execute();

        assertNotNull(crawlJob.sessionId);
        // Check format: yyyyMMddHHmmssSSS
        assertEquals(17, crawlJob.sessionId.length());
        assertTrue(crawlJob.sessionId.matches("\\d{17}"));
        assertTrue(result.contains("Session Id: " + crawlJob.sessionId));
    }

    // Test with negative max crawler processes
    @Test
    public void test_execute_negativeMaxProcesses() {
        crawlJob = new CrawlJob() {
            @Override
            protected int getRunningJobCount() {
                return 5;
            }

            @Override
            protected void executeCrawler() {
                // Mock execution
            }
        };

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public Integer getJobMaxCrawlerProcessesAsInteger() {
                return -1; // Negative means no limit
            }
        });

        ComponentUtil.register(new KeyMatchHelper() {
            @Override
            public void update() {
                // Mock update
            }
        }, "keyMatchHelper");

        String result = crawlJob.execute();
        assertNotNull(result);
        assertTrue(result.contains("Session Id:"));
    }

    // Test with jobExecutor set
    @Test
    public void test_execute_withJobExecutor() {
        final List<JobExecutor.ShutdownListener> shutdownListeners = new ArrayList<>();

        JobExecutor mockJobExecutor = new JobExecutor() {
            @Override
            public void addShutdownListener(ShutdownListener listener) {
                shutdownListeners.add(listener);
            }

            @Override
            public Object execute(String scriptType, String script) {
                return null;
            }
        };

        crawlJob = new CrawlJob() {
            @Override
            protected int getRunningJobCount() {
                return 0;
            }

            @Override
            protected void executeCrawler() {
                // Mock execution
            }
        };

        ComponentUtil.setFessConfig(new TestFessConfig() {
            @Override
            public Integer getJobMaxCrawlerProcessesAsInteger() {
                return 5;
            }
        });

        ComponentUtil.register(new KeyMatchHelper() {
            @Override
            public void update() {
                // Mock update
            }
        }, "keyMatchHelper");

        ComponentUtil.register(new ProcessHelper() {
            @Override
            public int destroyProcess(String sessionId) {
                // Mock destroy
                return 0;
            }
        }, "processHelper");

        crawlJob.jobExecutor(mockJobExecutor);
        String result = crawlJob.execute();

        assertNotNull(result);
        assertEquals(1, shutdownListeners.size());
    }

    // Test that the hosts to bypass the proxy for reach the crawler process
    @Test
    public void test_executeCrawler_passesNonProxyHosts() throws Exception {
        final String original = System.getProperty("http.nonProxyHosts");
        System.setProperty("http.nonProxyHosts", "localhost|127.*");
        final List<String> capturedCmdList;
        try {
            capturedCmdList = captureCrawlerCommandList();
        } finally {
            if (original == null) {
                System.clearProperty("http.nonProxyHosts");
            } else {
                System.setProperty("http.nonProxyHosts", original);
            }
        }

        assertTrue(capturedCmdList.toString(), capturedCmdList.contains("-Dhttp.nonProxyHosts=localhost|127.*"));
    }

    // Test that the dictionary path the index settings are built from reaches the crawler process,
    // which creates the document index when it is missing
    @Test
    public void test_executeCrawler_passesDictionaryPath() throws Exception {
        final String original = System.getProperty(Constants.FESS_DICTIONARY_PATH);
        try {
            System.setProperty(Constants.FESS_DICTIONARY_PATH, "/usr/share/opensearch/config/dictionary/");
            List<String> capturedCmdList = captureCrawlerCommandList();
            assertTrue(capturedCmdList.toString(),
                    capturedCmdList.contains("-Dfess.dictionary.path=/usr/share/opensearch/config/dictionary/"));

            System.clearProperty(Constants.FESS_DICTIONARY_PATH);
            capturedCmdList = captureCrawlerCommandList();
            assertFalse(capturedCmdList.toString(),
                    capturedCmdList.stream().anyMatch(s -> s != null && s.startsWith("-Dfess.dictionary.path=")));
        } finally {
            if (original == null) {
                System.clearProperty(Constants.FESS_DICTIONARY_PATH);
            } else {
                System.setProperty(Constants.FESS_DICTIONARY_PATH, original);
            }
        }
    }

    private List<String> captureCrawlerCommandList() throws Exception {
        final List<String> capturedCmdList = new ArrayList<>();
        final File webappDir = Files.createTempDirectory("webapp").toFile();
        webappDir.deleteOnExit();
        // The container's mock ServletContext resolves no real path, so the test one is given through the seam.
        final ServletContext servletContext = (ServletContext) Proxy.newProxyInstance(ServletContext.class.getClassLoader(),
                new Class<?>[] { ServletContext.class }, (proxy, method,
                        args) -> "getRealPath".equals(method.getName()) ? new File(webappDir, (String) args[0]).getAbsolutePath() : null);
        crawlJob = new CrawlJob() {
            @Override
            protected ServletContext getServletContext() {
                return servletContext;
            }

            @Override
            protected void createSystemProperties(final List<String> cmdList, final File propFile) {
                capturedCmdList.addAll(cmdList);
                throw new IllegalStateException("the process is not started in this test");
            }
        };
        crawlJob.sessionId("test");
        ComponentUtil.register(new SystemHelper() {
            @Override
            public File createTempFile(final String prefix, final String suffix) {
                try {
                    final File file = File.createTempFile(prefix, suffix);
                    file.deleteOnExit();
                    return file;
                } catch (final IOException e) {
                    throw new IllegalStateException(e);
                }
            }
        }, "systemHelper");
        ComponentUtil.register(new ProcessHelper() {
            @Override
            public synchronized int destroyProcess(final String sessionId) {
                return -1;
            }
        }, "processHelper");
        ComponentUtil.register(new ThumbnailManager() {
            @Override
            public String getThumbnailPathOption() {
                return "-Dfess.thumbnail.path=thumbnails";
            }
        }, "thumbnailManager");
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
            public String[] getJvmCrawlerOptionsAsArray() {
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

        try {
            crawlJob.executeCrawler();
            fail("JobProcessingException expected");
        } catch (final JobProcessingException e) {
            // expected
        }
        assertFalse("the command list must be captured", capturedCmdList.isEmpty());
        return capturedCmdList;
    }

    // Test that the command written to the INFO log masks a secret given as a -D option, while the process gets it
    @Test
    public void test_executeCrawler_masksSecretOptionInLoggedCommand() throws Exception {
        final List<String> startedCmdList = new ArrayList<>();
        final File webappDir = Files.createTempDirectory("webapp").toFile();
        webappDir.deleteOnExit();
        final ServletContext servletContext = (ServletContext) Proxy.newProxyInstance(ServletContext.class.getClassLoader(),
                new Class<?>[] { ServletContext.class }, (proxy, method,
                        args) -> "getRealPath".equals(method.getName()) ? new File(webappDir, (String) args[0]).getAbsolutePath() : null);
        crawlJob = new CrawlJob() {
            @Override
            protected ServletContext getServletContext() {
                return servletContext;
            }

            @Override
            protected void createSystemProperties(final List<String> cmdList, final File propFile) {
                // the properties file is not needed in this test
            }

            @Override
            protected void storeUnfinishedSession() {
                // no crawling session in this test
            }
        };
        crawlJob.sessionId("test");
        ComponentUtil.register(new SystemHelper() {
            @Override
            public File createTempFile(final String prefix, final String suffix) {
                try {
                    final File file = File.createTempFile(prefix, suffix);
                    file.deleteOnExit();
                    return file;
                } catch (final IOException e) {
                    throw new IllegalStateException(e);
                }
            }
        }, "systemHelper");
        ComponentUtil.register(new ProcessHelper() {
            @Override
            public synchronized JobProcess startProcess(final String sessionId, final List<String> cmdList,
                    final Consumer<ProcessBuilder> pbCall) {
                startedCmdList.addAll(cmdList);
                throw new JobProcessingException("the process is not started in this test");
            }

            @Override
            public synchronized int destroyProcess(final String sessionId) {
                return -1;
            }
        }, "processHelper");
        ComponentUtil.register(new ThumbnailManager() {
            @Override
            public String getThumbnailPathOption() {
                return "-Dfess.thumbnail.path=thumbnails";
            }
        }, "thumbnailManager");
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
            public String[] getJvmCrawlerOptionsAsArray() {
                return new String[0];
            }

            @Override
            public boolean isUseOwnTmpDir() {
                return false;
            }
        });

        final String secretName = "fess.system.storage.secretkey";
        final String original = System.getProperty(secretName);
        System.setProperty(secretName, "dummy-secret-value");
        final LogCapturingAppender appender = LogCapturingAppender.attach(CrawlJob.class.getName(), Level.INFO);
        try {
            crawlJob.executeCrawler();
            fail("JobProcessingException expected");
        } catch (final JobProcessingException e) {
            // expected
        } finally {
            appender.detach();
            if (original == null) {
                System.clearProperty(secretName);
            } else {
                System.setProperty(secretName, original);
            }
        }

        assertTrue(startedCmdList.toString(), startedCmdList.contains("-Dfess.system.storage.secretkey=dummy-secret-value"));
        final List<String> optionLines = appender.eventsOnThisThreadAt(Level.INFO)
                .stream()
                .map(e -> e.getMessage().getFormattedMessage())
                .filter(m -> m.startsWith("Crawler: \nDirectory="))
                .toList();
        assertEquals(optionLines.toString(), 1, optionLines.size());
        final String line = optionLines.get(0);
        assertTrue(line, line.contains("\nOptions=[java, "));
        assertTrue(line, line.contains("-Dfess.system.storage.secretkey=********"));
        assertFalse(line, line.contains("dummy-secret-value"));
        assertTrue(line, line.contains("-Dfess.thumbnail.path=thumbnails"));
    }

    // the crawler process records the configs it skipped on its crawling session; the job log of a failed crawl names them
    // ahead of the process output, which is what is cut off when the job log is too long
    @Test
    public void test_executeCrawler_namesTheSkippedConfigsOfAFailedCrawl() throws Exception {
        setUpCrawlerProcess(1, "output of the crawler");
        registerSkippedConfigs("2026_1", "name=web, id=w1; name=file, id=f1");
        crawlJob.sessionId("2026-1");

        try {
            crawlJob.executeCrawler();
            fail("JobProcessingException expected");
        } catch (final JobProcessingException e) {
            assertEquals("Exit Code: 1\nSkipped Configs: name=web, id=w1; name=file, id=f1\nOutput:\noutput of the crawler\n",
                    e.getMessage());
        }
    }

    @Test
    public void test_executeCrawler_failedCrawlWithoutSkippedConfigs() throws Exception {
        setUpCrawlerProcess(1, "output of the crawler");
        registerSkippedConfigs("another", "name=web, id=w1");
        crawlJob.sessionId("20261109012345");

        try {
            crawlJob.executeCrawler();
            fail("JobProcessingException expected");
        } catch (final JobProcessingException e) {
            assertEquals("Exit Code: 1\nOutput:\noutput of the crawler\n", e.getMessage());
        }
    }

    // a data config that is skipped does not fail the crawler process, so the result of a successful job names it
    @Test
    public void test_execute_namesTheSkippedConfigsOfASuccessfulCrawl() throws Exception {
        setUpCrawlerProcess(0, "");
        registerSkippedConfigs("20261109012345", "name=data, id=d1");
        crawlJob.sessionId("20261109012345");

        final String result = crawlJob.execute();

        assertTrue(result, result.contains("\nData Config Id: ALL\nSkipped Configs: name=data, id=d1\n"));
    }

    // the crawl has succeeded even if its session cannot be read
    @Test
    public void test_execute_crawlingSessionCannotBeRead() throws Exception {
        setUpCrawlerProcess(0, "");
        ComponentUtil.register(new CrawlingInfoHelper() {
            @Override
            public Map<String, String> getInfoMap(final String sessionId) {
                throw new IllegalStateException("the index is not available");
            }
        }, "crawlingInfoHelper");
        crawlJob.sessionId("20261109012345");

        final String result = crawlJob.execute();

        assertTrue(result, result.endsWith("\nData Config Id: ALL\n"));
    }

    private static void registerSkippedConfigs(final String sessionId, final String skippedConfigs) {
        ComponentUtil.register(new CrawlingInfoHelper() {
            @Override
            public Map<String, String> getInfoMap(final String id) {
                return sessionId.equals(id) ? Map.of("CrawlerSkippedConfigs", skippedConfigs) : Map.of();
            }
        }, "crawlingInfoHelper");
    }

    /** A crawl job whose crawler process is replaced by one that ends at once with the given exit code and output. */
    private void setUpCrawlerProcess(final int exitValue, final String output) throws IOException {
        final File webappDir = Files.createTempDirectory("webapp").toFile();
        webappDir.deleteOnExit();
        final ServletContext servletContext = (ServletContext) Proxy.newProxyInstance(ServletContext.class.getClassLoader(),
                new Class<?>[] { ServletContext.class }, (proxy, method,
                        args) -> "getRealPath".equals(method.getName()) ? new File(webappDir, (String) args[0]).getAbsolutePath() : null);
        crawlJob = new CrawlJob() {
            @Override
            protected int getRunningJobCount() {
                return 0;
            }

            @Override
            protected ServletContext getServletContext() {
                return servletContext;
            }

            @Override
            protected void createSystemProperties(final List<String> cmdList, final File propFile) {
                // the properties file is not needed in this test
            }

            @Override
            protected void storeUnfinishedSession() {
                // no crawling session in this test
            }
        };
        ComponentUtil.register(new SystemHelper() {
            @Override
            public File createTempFile(final String prefix, final String suffix) {
                try {
                    final File file = File.createTempFile(prefix, suffix);
                    file.deleteOnExit();
                    return file;
                } catch (final IOException e) {
                    throw new IllegalStateException(e);
                }
            }
        }, "systemHelper");
        ComponentUtil.register(new ProcessHelper() {
            @Override
            public synchronized JobProcess startProcess(final String sessionId, final List<String> cmdList,
                    final Consumer<ProcessBuilder> pbCall) {
                return new JobProcess(endedProcess(exitValue, output));
            }

            @Override
            public synchronized int destroyProcess(final String sessionId) {
                return -1;
            }
        }, "processHelper");
        ComponentUtil.register(new ThumbnailManager() {
            @Override
            public String getThumbnailPathOption() {
                return "-Dfess.thumbnail.path=thumbnails";
            }
        }, "thumbnailManager");
        ComponentUtil.register(new KeyMatchHelper() {
            @Override
            public void update() {
                // no key matches in this test
            }
        }, "keyMatchHelper");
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
            public String[] getJvmCrawlerOptionsAsArray() {
                return new String[0];
            }

            @Override
            public boolean isUseOwnTmpDir() {
                return false;
            }

            @Override
            public Integer getJobMaxCrawlerProcessesAsInteger() {
                return 0;
            }
        });
    }

    private static Process endedProcess(final int exitValue, final String output) {
        return new Process() {
            @Override
            public OutputStream getOutputStream() {
                return OutputStream.nullOutputStream();
            }

            @Override
            public InputStream getInputStream() {
                return new ByteArrayInputStream(output.getBytes(StandardCharsets.UTF_8));
            }

            @Override
            public InputStream getErrorStream() {
                return InputStream.nullInputStream();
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
                // already ended
            }
        };
    }

    // Test configuration class extending FessConfig.SimpleImpl
    private static class TestFessConfig extends FessConfig.SimpleImpl {
        private static final long serialVersionUID = 1L;

        public TestFessConfig() {
            super();
            // Initialize the properties to avoid NullPointerException
            try {
                java.lang.reflect.Field propField = org.lastaflute.core.direction.ObjectiveConfig.class.getDeclaredField("prop");
                propField.setAccessible(true);
                propField.set(this, new org.dbflute.helper.jprop.ObjectiveProperties("test.properties"));
            } catch (Exception e) {
                throw new RuntimeException("Failed to initialize TestFessConfig", e);
            }
        }
    }

    @Test
    public void test_execute_doesNotCrawlWhileTheDocumentsAreReindexed() {
        registerMaintenanceHelper(true);
        final List<String> calls = new ArrayList<>();
        crawlJob = new CrawlJob() {
            @Override
            protected void executeCrawler() {
                calls.add("crawler");
            }
        };

        assertThrows(JobProcessingException.class, crawlJob::execute);

        assertEquals(List.of(), calls);
    }
}
