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

import org.codelibs.fess.helper.CrawlerStatsHelper.StatsAction;
import org.codelibs.fess.crawler.exception.OpenSearchAccessException;
import org.codelibs.fess.crawler.exception.CrawlingAccessException;
import org.codelibs.curl.CurlException;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.Level;
import org.codelibs.fess.app.service.FailureUrlService;
import org.codelibs.fess.crawler.CrawlerContext;
import org.codelibs.fess.crawler.entity.UrlQueue;
import org.codelibs.fess.crawler.entity.UrlQueueImpl;
import org.codelibs.fess.crawler.exception.MaxLengthExceededException;
import org.codelibs.fess.crawler.exception.MultipleCrawlingAccessException;
import org.codelibs.fess.crawler.helper.impl.LogHelperImpl;
import org.codelibs.fess.crawler.log.LogType;
import org.codelibs.fess.entity.FailureUrlDetails;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig;
import org.codelibs.fess.opensearch.config.exentity.FailureUrl;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

public class CrawlerLogHelperTest extends UnitFessTestCase {

    private CrawlerLogHelper crawlerLogHelper;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        crawlerLogHelper = new CrawlerLogHelper();
    }

    private static final String PAGE_URL = "docs.example.com-a.pdf";

    private final List<FailureUrlDetails> storedDetails = new ArrayList<>();

    private CrawlerLogHelper createHelper() {
        storedDetails.clear();
        ComponentUtil.register(new CrawlerStatsHelper() {
            @Override
            public void record(final Object keyObj, final StatsAction action) {
                // no statistics
            }
        }, "crawlerStatsHelper");
        ComponentUtil.register(new FailureUrlService() {
            @Override
            public FailureUrl store(final CrawlingConfig config, final String errorName, final String url, final Throwable e,
                    final FailureUrlDetails details) {
                storedDetails.add(details);
                return null;
            }
        }, FailureUrlService.class.getCanonicalName());
        return new CrawlerLogHelper() {
            @Override
            protected CrawlingConfig getCrawlingConfig(final String sessionCountId) {
                return null;
            }

            @Override
            protected void processStartCrawling(final Object... objs) {
                // nothing
            }

            @Override
            protected void processCleanupCrawling(final Object... objs) {
                // nothing
            }
        };
    }

    private static UrlQueue<?> urlQueue(final String url) {
        final UrlQueueImpl<Long> urlQueue = new UrlQueueImpl<>();
        urlQueue.setUrl(url);
        return urlQueue;
    }

    @Override
    protected void tearDown(final TestInfo testInfo) throws Exception {
        CrawlerLogHelper.clearFailureDetails();
        super.tearDown(testInfo);
    }

    @Test
    public void test_storeFailureUrl_usesTheRememberedDetailsOnce() {
        final CrawlerLogHelper helper = createHelper();
        final FailureUrlDetails details = new FailureUrlDetails(2048L, "application/pdf", 200);
        CrawlerLogHelper.rememberFailureDetails(PAGE_URL, details);
        helper.storeFailureUrl(new CrawlerContext(), urlQueue(PAGE_URL), "E", new RuntimeException());
        helper.storeFailureUrl(new CrawlerContext(), urlQueue(PAGE_URL), "E", new RuntimeException());
        assertEquals(2, storedDetails.size());
        assertSame(details, storedDetails.get(0));
        // the second failure of the thread must not inherit them
        assertNull(storedDetails.get(1));
    }

    @Test
    public void test_storeFailureUrl_ignoresDetailsOfAnotherUrl() {
        final CrawlerLogHelper helper = createHelper();
        CrawlerLogHelper.rememberFailureDetails("other-url", new FailureUrlDetails(2048L, "application/pdf", 200));
        helper.storeFailureUrl(new CrawlerContext(), urlQueue(PAGE_URL), "E", new RuntimeException());
        assertNull(storedDetails.get(0));
        assertNull(CrawlerLogHelper.takeFailureDetails("other-url"));
    }

    @Test
    public void test_storeFailureUrl_readsTheSizeOfAClientRejection() {
        final CrawlerLogHelper helper = createHelper();
        final Throwable e = new MaxLengthExceededException("The content length (2048 byte) is over 1024 byte. The url is x");
        helper.storeFailureUrl(new CrawlerContext(), urlQueue(PAGE_URL), "E", e);
        assertEquals(Long.valueOf(2048L), storedDetails.get(0).contentLength());
        assertNull(storedDetails.get(0).mimeType());
        assertNull(storedDetails.get(0).httpStatusCode());
        // another failure does not guess a size from its message
        helper.storeFailureUrl(new CrawlerContext(), urlQueue(PAGE_URL), "E", new RuntimeException("timed out after (5 byte)"));
        assertNull(storedDetails.get(1));
    }

    @Test
    public void test_log_startAndCleanupForgetTheDetails() {
        final CrawlerLogHelper helper = createHelper();
        CrawlerLogHelper.rememberFailureDetails(PAGE_URL, new FailureUrlDetails(1L, null, null));
        helper.log(LogType.START_CRAWLING, new CrawlerContext(), urlQueue(PAGE_URL));
        assertNull(CrawlerLogHelper.takeFailureDetails(PAGE_URL));

        CrawlerLogHelper.rememberFailureDetails(PAGE_URL, new FailureUrlDetails(1L, null, null));
        helper.log(LogType.CLEANUP_CRAWLING, new CrawlerContext(), urlQueue(PAGE_URL));
        assertNull(CrawlerLogHelper.takeFailureDetails(PAGE_URL));
    }

    @Test
    public void test_instantiation() {
        assertNotNull(crawlerLogHelper);
    }

    @Test
    public void test_log_method_exists() {
        // Test that the log method exists and can be called
        // We can't easily test the actual functionality without complex mocking
        // but we can verify the class structure
        assertNotNull(crawlerLogHelper);
        assertTrue(CrawlerLogHelper.class.getSuperclass().getSimpleName().contains("LogHelper"));
    }

    /** Makes the statistics a no-op, so that the log handlers reach the logger without a configuration. */
    private static void registerLoggingComponents() {
        ComponentUtil.register(new CrawlerStatsHelper() {
            @Override
            public void begin(final Object keyObj) {
            }

            @Override
            public void record(final Object keyObj, final StatsAction action) {
            }
        }, "crawlerStatsHelper");
    }

    @Test
    public void test_log_startCrawling_doesNotLogTheUserInfoOfTheUrl() {
        registerLoggingComponents();

        final CrawlerLogHelper helper = new CrawlerLogHelper();
        final LogCapturingAppender helperAppender = LogCapturingAppender.attach(CrawlerLogHelper.class);
        final LogCapturingAppender baseAppender = LogCapturingAppender.attach(LogHelperImpl.class);
        try {
            helper.processStartCrawling(new CrawlerContext(), urlQueue("http://user:secret@host.example.com/path"));

            final List<String> messages = new ArrayList<>(helperAppender.messagesAt(Level.INFO));
            messages.addAll(baseAppender.messagesAt(Level.INFO));
            assertTrue(messages.toString(), messages.contains("Crawling URL: http://host.example.com/path"));
            messages.forEach(m -> assertFalse(m, m.contains("secret")));
        } finally {
            helperAppender.detach();
            baseAppender.detach();
        }
    }

    @Test
    public void test_log_crawlingAccessException_doesNotLogTheUserInfoOfTheUrl() {
        registerLoggingComponents();

        final CrawlerLogHelper helper = createHelper();
        final String url = "http://user:secret@host.example.com/path?q=1";
        // the message FaultTolerantClient builds: the url, then each failure, and the client repeats the url in its own
        final MultipleCrawlingAccessException e = new MultipleCrawlingAccessException(
                "Failed to access to " + url + "; I/O exception(Request URI authority contains deprecated userinfo component): " + url,
                new Throwable[] { new RuntimeException() });
        final LogCapturingAppender helperAppender = LogCapturingAppender.attach(CrawlerLogHelper.class);
        final LogCapturingAppender baseAppender = LogCapturingAppender.attach(LogHelperImpl.class);
        try {
            helper.processCrawlingAccessException(new CrawlerContext(), urlQueue(url), e);

            final List<String> messages = new ArrayList<>(helperAppender.messagesAt(Level.INFO));
            messages.addAll(baseAppender.messagesAt(Level.INFO));
            assertEquals(messages.toString(), 1, messages.size());
            assertEquals("[?] Failed to access to http://host.example.com/path?q=1; "
                    + "I/O exception(Request URI authority contains deprecated userinfo component): http://host.example.com/path?q=1",
                    messages.get(0));
        } finally {
            helperAppender.detach();
            baseAppender.detach();
        }
    }

    @Test
    public void test_log_crawlingAccessException_keepsAMessageWithoutTheUrl() {
        registerLoggingComponents();

        final CrawlerLogHelper helper = createHelper();
        final MultipleCrawlingAccessException e =
                new MultipleCrawlingAccessException("Connection time out", new Throwable[] { new RuntimeException() });
        final LogCapturingAppender helperAppender = LogCapturingAppender.attach(CrawlerLogHelper.class);
        try {
            helper.processCrawlingAccessException(new CrawlerContext(), urlQueue("http://host.example.com/path"), e);

            assertEquals(List.of("[?] Connection time out"), helperAppender.messagesAt(Level.INFO));
        } finally {
            helperAppender.detach();
        }
    }

    @Test
    public void test_log_engineFailureIsKeptAndNotStoredAsAFailureUrl() {
        CrawlerLogHelper.clearEngineFailure();
        final CrawlerLogHelper helper = createHelper();
        final CurlException e = new CurlException("Connection reset");

        helper.processCrawlingException(new CrawlerContext(), urlQueue(PAGE_URL), e);

        assertTrue(storedDetails.isEmpty());
        assertSame(e, CrawlerLogHelper.getEngineFailure());
        CrawlerLogHelper.clearEngineFailure();
    }

    @Test
    public void test_log_engineFailureInAnAccessExceptionIsKept() {
        CrawlerLogHelper.clearEngineFailure();
        final CrawlerLogHelper helper = createHelper();
        final CrawlingAccessException e = new CrawlingAccessException("failed", new CurlException("Connection reset"));

        helper.processCrawlingAccessException(new CrawlerContext(), urlQueue(PAGE_URL), e);

        assertTrue(storedDetails.isEmpty());
        assertSame(e, CrawlerLogHelper.getEngineFailure());
        CrawlerLogHelper.clearEngineFailure();
    }

    @Test
    public void test_log_fetchFailureIsStoredAsAFailureUrl() {
        CrawlerLogHelper.clearEngineFailure();
        final CrawlerLogHelper helper = createHelper();

        helper.processCrawlingException(new CrawlerContext(), urlQueue(PAGE_URL), new IllegalStateException("broken file"));

        assertEquals(1, storedDetails.size());
        assertNull(CrawlerLogHelper.getEngineFailure());
    }

    @Test
    public void test_log_systemErrorByTheEngineIsKept() {
        CrawlerLogHelper.clearEngineFailure();
        final OpenSearchAccessException e = new OpenSearchAccessException("Failed to delete");

        createHelper().processSystemError(e);

        assertSame(e, CrawlerLogHelper.getEngineFailure());
        CrawlerLogHelper.clearEngineFailure();
    }
}
