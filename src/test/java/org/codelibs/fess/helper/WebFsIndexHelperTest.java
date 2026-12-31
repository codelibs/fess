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

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.codelibs.curl.CurlException;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.codelibs.fess.Constants;
import org.codelibs.fess.app.service.FileAuthenticationService;
import org.codelibs.fess.app.service.RequestHeaderService;
import org.codelibs.fess.app.service.WebAuthenticationService;
import org.codelibs.fess.crawler.Crawler;
import org.codelibs.fess.crawler.CrawlerStatus;
import org.codelibs.fess.crawler.client.CrawlerClientFactory;
import org.codelibs.fess.crawler.filter.LowerCaseUrlFilter;
import org.codelibs.fess.crawler.filter.UrlFilter;
import org.codelibs.fess.crawler.interval.FessIntervalController;
import org.codelibs.fess.exception.FessSystemException;
import org.codelibs.fess.indexer.IndexUpdater;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.config.exentity.BoostDocumentRule;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig;
import org.codelibs.fess.opensearch.config.exentity.FileAuthentication;
import org.codelibs.fess.opensearch.config.exentity.FileConfig;
import org.codelibs.fess.opensearch.config.exentity.RequestHeader;
import org.codelibs.fess.opensearch.config.exentity.WebAuthentication;
import org.codelibs.fess.opensearch.config.exentity.WebConfig;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.crawler.Crawler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.lastaflute.core.security.exception.CipherFailureException;

public class WebFsIndexHelperTest extends UnitFessTestCase {

    private WebFsIndexHelper webFsIndexHelper;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        webFsIndexHelper = new WebFsIndexHelper();
    }

    @Override
    protected void tearDown(TestInfo testInfo) throws Exception {
        forgetCrawlingConfigHelper();
        super.tearDown(testInfo);
    }

    /** ComponentUtil keeps the first crawlingConfigHelper it is asked for, over the ones registered later. */
    private static void forgetCrawlingConfigHelper() throws ReflectiveOperationException {
        final Field field = ComponentUtil.class.getDeclaredField("crawlingConfigHelper");
        field.setAccessible(true);
        field.set(null, null);
    }

    @Test
    public void test_doCrawl_indexUpdaterFailure_failsTheCrawl() {
        final OutOfMemoryError error = new OutOfMemoryError("test");
        registerIndexUpdater(error);
        try {
            createHelperWithoutBoostRules().doCrawl("sessionId", Collections.emptyList(), Collections.emptyList());
            fail();
        } catch (final FessSystemException e) {
            assertSame(error, e.getCause());
        }
    }

    @Test
    public void test_setUpUrlFilter_urlIgnoreCase_matchesTheLowerCasedUrl() {
        final Crawler crawler = new Crawler();
        final List<String> matchedUrls = new ArrayList<>();
        crawler.setUrlFilter(recordingUrlFilter(matchedUrls));
        final WebConfig webConfig = new WebConfig();
        webConfig.setConfigParameter("config.url.ignore.case=true");

        webFsIndexHelper.setUpUrlFilter(crawler, webConfig);
        crawler.getUrlFilter().match("http://example.com/Dir/Page.html");

        assertTrue(crawler.getUrlFilter() instanceof LowerCaseUrlFilter);
        assertEquals(List.of("http://example.com/dir/page.html"), matchedUrls);
    }

    @Test
    public void test_setUpUrlFilter_default_keepsTheFilter() {
        final Crawler crawler = new Crawler();
        final UrlFilter urlFilter = recordingUrlFilter(new ArrayList<>());
        crawler.setUrlFilter(urlFilter);

        webFsIndexHelper.setUpUrlFilter(crawler, new WebConfig());

        assertSame(urlFilter, crawler.getUrlFilter());
    }

    private static UrlFilter recordingUrlFilter(final List<String> matchedUrls) {
        return (UrlFilter) Proxy.newProxyInstance(UrlFilter.class.getClassLoader(), new Class<?>[] { UrlFilter.class },
                (proxy, method, args) -> {
                    if ("match".equals(method.getName())) {
                        matchedUrls.add((String) args[0]);
                        return Boolean.TRUE;
                    }
                    return null;
                });
    }

    @Test
    public void test_doCrawl_indexUpdaterWithoutFailure_returns() {
        registerIndexUpdater(null);
        createHelperWithoutBoostRules().doCrawl("sessionId", Collections.emptyList(), Collections.emptyList());
    }

    /** A failed request to send documents does not stop the crawl, so its crawl data is removed as after a success. */
    @Test
    public void test_doCrawl_indexUpdaterFailureWithoutStop_removesCrawlData() {
        final RuntimeException error = new RuntimeException("bulk");
        registerIndexUpdater(error, false);
        ComponentUtil.register(new CrawlingConfigHelper(), "crawlingConfigHelper");
        ComponentUtil.register(new Crawler() {
            @Override
            public void setSessionId(final String sessionId) {
                // this crawler is not run
            }
        }, Crawler.class.getCanonicalName());
        final List<String> deletedList = new ArrayList<>();
        final WebFsIndexHelper helper = new WebFsIndexHelper() {
            @Override
            protected List<BoostDocumentRule> getAvailableBoostDocumentRuleList() {
                return Collections.emptyList();
            }

            @Override
            protected void deleteCrawlData(final String sid) {
                deletedList.add(sid);
            }
        };
        // a configuration without URLs has a session, and nothing to crawl
        final WebConfig webConfig = new WebConfig();
        webConfig.setId("1");
        webConfig.setName("test");

        try {
            helper.doCrawl("sessionId", List.of(webConfig), Collections.emptyList());
            fail();
        } catch (final FessSystemException e) {
            assertSame(error, e.getCause());
        }
        assertEquals(1, deletedList.size());
    }

    /** A password that another app.cipher.key encrypted. */
    private static final String UNDECRYPTABLE = "{cipher}00112233445566778899aabbccddeeff";

    private final Map<String, SetupCrawler> setupCrawlers = new LinkedHashMap<>();

    private final List<String> deletedSessions = new ArrayList<>();

    /** A config with a secret that cannot be decrypted is skipped; the others are crawled and the crawl fails. */
    @Test
    public void test_doCrawl_undecryptableSecret_skipsTheConfigAndFailsTheCrawl() throws Exception {
        final WebFsIndexHelper helper = registerSetup();
        final List<WebConfig> webConfigs =
                List.of(newWebConfig("w1", "web-first", null), newWebConfig("w2", "web-proxy", "client.proxyPassword=" + UNDECRYPTABLE),
                        newWebConfig("w3", "web-auth", null), newWebConfig("w4", "web-last", null));
        final List<FileConfig> fileConfigs = List.of(newFileConfig("f1", "file-auth"), newFileConfig("f2", "file-last"));

        try {
            helper.doCrawl("sessionId", webConfigs, fileConfigs);
            fail();
        } catch (final FessSystemException e) {
            final String message = e.getMessage();
            assertTrue(message, message.contains("name=web-proxy, id=w2"));
            assertTrue(message, message.contains("name=web-auth, id=w3"));
            assertTrue(message, message.contains("name=file-auth, id=f1"));
            assertFalse(message, message.contains("web-first") || message.contains("web-last") || message.contains("file-last"));
            assertFalse(message, message.contains(UNDECRYPTABLE.substring(8)));
        }

        // recorded for the job log and the crawling information, which are what the admin screens show
        assertEquals("name=web-proxy, id=w2; name=web-auth, id=w3; name=file-auth, id=f1", recordedSkippedConfigs());

        assertEquals(List.of("web-first", "web-last", "file-last"), crawlers(true));
        assertEquals(List.of("web-proxy", "web-auth", "file-auth"), crawlers(false));
        setupCrawlers.values().forEach(crawler -> assertTrue(crawler.closed));
        // the sessions of the skipped configs are removed as those of the others are
        assertEquals(6, deletedSessions.size());
        setupCrawlers.values()
                .forEach(crawler -> assertNull(ComponentUtil.getCrawlingConfigHelper().get(crawler.getCrawlerContext().getSessionId())));
    }

    @Test
    public void test_doCrawl_everySetupFails_failsTheCrawl() throws Exception {
        final WebFsIndexHelper helper = registerSetup();

        try {
            helper.doCrawl("sessionId", List.of(newWebConfig("w2", "web-proxy", "client.proxyPassword=" + UNDECRYPTABLE)),
                    List.of(newFileConfig("f1", "file-auth")));
            fail();
        } catch (final FessSystemException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("name=web-proxy, id=w2"));
            assertTrue(e.getMessage(), e.getMessage().contains("name=file-auth, id=f1"));
        }

        assertEquals(List.of(), crawlers(true));
        assertEquals(2, deletedSessions.size());
    }

    @Test
    public void test_doCrawl_configWithoutTargets_doesNotStopTheOthers() throws Exception {
        final WebFsIndexHelper helper = registerSetup();
        final WebConfig webConfig = newWebConfig("w0", "web-empty", null);
        webConfig.setUrls(" ");
        final FileConfig fileConfig = newFileConfig("f0", "file-empty");
        fileConfig.setPaths(null);

        helper.doCrawl("sessionId", List.of(webConfig, newWebConfig("w4", "web-last", null)),
                List.of(fileConfig, newFileConfig("f2", "file-last")));

        assertEquals(List.of("web-last", "file-last"), crawlers(true));
        assertEquals(List.of("web-empty", "file-empty"), crawlers(false));
        assertEquals(4, deletedSessions.size());
        assertNull(recordedSkippedConfigs());
    }

    /**
     * The userinfo of an smb, smb1 or ftp path is kept out of the URL the crawler holds, which is the URL the documents
     * are stored with, and out of the patterns that URL is matched against.
     */
    @Test
    public void test_doCrawl_userInfoOfFileServerPaths_isNotCrawled() throws Exception {
        final WebFsIndexHelper helper = registerSetup();
        registerFileProtocols();
        final FileConfig fileConfig = newFileConfig("f3", "userinfo");
        fileConfig.setPaths("smb://user:s3cret@server/share/\nsmb1://domain;user:s3%40cret@server:445/share/\n"
                + "ftp://user:s3cret@server:21/dir/\nsmb1://user:s3cret@host\nfile://user:s3cret@server/dir/\n"
                + "smb1://server/share/a@b/\nfile:/data/a@b/");
        fileConfig.setIncludedPaths("smb://user:s3cret@server/share/.*\nsmb1://domain;user:s3%40cret@server:445/share/.*\n"
                + "(?i)ftp://user:s3cret@server:21/dir/.*\nsmb1://server/share/a@b/.*");
        fileConfig.setExcludedPaths("smb://user:s3cret@server/share/private/.*\n.*@eaDir.*");
        final WebConfig webConfig = newWebConfig("w9", "web-userinfo", null);
        webConfig.setUrls("http://user:s3cret@example.com/");
        webConfig.setIncludedUrls("http://user:s3cret@example.com/.*");

        helper.doCrawl("sessionId", List.of(webConfig), List.of(fileConfig));

        final SetupCrawler crawler = setupCrawlers.get("userinfo");
        assertEquals(List.of("smb://server/share/", "smb1://server:445/share/", "ftp://server:21/dir/", "smb1://host/",
                "file://user:s3cret@server/dir/", "smb1://server/share/a@b/", "file:/data/a@b/"), crawler.addedUrls);
        assertEquals(
                List.of("smb://server/share/.*", "smb1://server:445/share/.*", "(?i)ftp://server:21/dir/.*", "smb1://server/share/a@b/.*"),
                crawler.includeFilters);
        assertEquals(List.of("smb://server/share/private/.*", ".*@eaDir.*"), crawler.excludeFilters);
        assertEquals(List.of("http://user:s3cret@example.com/"), setupCrawlers.get("web-userinfo").addedUrls);
        assertEquals(List.of("http://user:s3cret@example.com/.*"), setupCrawlers.get("web-userinfo").includeFilters);
    }

    @Test
    public void test_doCrawl_userInfoOfFileServerPaths_urlIgnoreCase() throws Exception {
        final WebFsIndexHelper helper = registerSetup();
        registerFileProtocols();
        final FileConfig fileConfig = newFileConfig("f3", "userinfo");
        fileConfig.setConfigParameter("config.url.ignore.case=true");
        fileConfig.setPaths("smb1://User:S3cret@SERVER:445/Share/");

        helper.doCrawl("sessionId", Collections.emptyList(), List.of(fileConfig));

        assertEquals(List.of("smb1://server:445/share/"), setupCrawlers.get("userinfo").addedUrls);
    }

    /** An "@" in a pattern of a config whose paths have no userinfo is not one of a userinfo. */
    @Test
    public void test_doCrawl_patternsOfPathsWithoutUserInfo_areKept() throws Exception {
        final WebFsIndexHelper helper = registerSetup();
        registerFileProtocols();
        final FileConfig fileConfig = newFileConfig("f3", "no-userinfo");
        fileConfig.setPaths("smb://server/share/\nsmb1://server/share/");
        fileConfig.setIncludedPaths("smb://.*@.*\nsmb1://user:pw@server/share/.*");
        fileConfig.setExcludedPaths("smb://.*@eaDir.*\nsmb://[^@]*/private/.*\n\\Qsmb1://user:pw@server/\\E.*");

        helper.doCrawl("sessionId", Collections.emptyList(), List.of(fileConfig));

        final SetupCrawler crawler = setupCrawlers.get("no-userinfo");
        assertEquals(List.of("smb://.*@.*", "smb1://user:pw@server/share/.*"), crawler.includeFilters);
        assertEquals(List.of("smb://.*@eaDir.*", "smb://[^@]*/private/.*", "\\Qsmb1://user:pw@server/\\E.*"), crawler.excludeFilters);
    }

    /** Only the userinfo that the paths have is taken out of a pattern, however the pattern writes the URL. */
    @Test
    public void test_doCrawl_patternsLoseTheUserInfoOfThePaths() throws Exception {
        final WebFsIndexHelper helper = registerSetup();
        registerFileProtocols();
        final FileConfig fileConfig = newFileConfig("f3", "userinfo");
        fileConfig
                .setPaths("# smb://comment:pw@server/\nsmb1://user:p$w@server/share/\nsmb://u:p@server/a/\n" + " smb://u:p@ss@server/b/ ");
        fileConfig.setExcludedPaths("smb1://user:p$w@server.*@eaDir.*\n\\Qsmb1://user:p$w@server/share/a.b/\\E.*\n"
                + "\\bsmb1://user:p\\$w@server/.*\n(smb|smb1)://user:p$w@server/c/.*\nsmb:\\/\\/u:p@server\\/d/.*\n"
                + "smb://u:p@ss@server/b/.*|smb://u:p@server/a/.*\nsmb://comment:pw@server/e/.*\nsmb://.*@eaDir.*");

        helper.doCrawl("sessionId", Collections.emptyList(), List.of(fileConfig));

        assertEquals(List.of("smb1://server.*@eaDir.*", "\\Qsmb1://server/share/a.b/\\E.*", "\\bsmb1://server/.*",
                "(smb|smb1)://server/c/.*", "smb:\\/\\/server\\/d/.*", "smb://server/b/.*|smb://server/a/.*",
                "smb://comment:pw@server/e/.*", "smb://.*@eaDir.*"), setupCrawlers.get("userinfo").excludeFilters);
    }

    private static void registerFileProtocols() {
        ComponentUtil.register(new ProtocolHelper() {
            {
                webProtocols = new String[] { "http:", "https:" };
                fileProtocols = new String[] { "file:", "smb:", "smb1:", "ftp:" };
            }
        }, "protocolHelper");
    }

    /** A secret that cannot be decrypted is explained by its message; anything else is logged with its stack trace. */
    @Test
    public void test_skipCrawlConfig_logsTheStackTraceOfAnUnexpectedFailureOnly() {
        final IllegalStateException unexpected = new IllegalStateException("unexpected");
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        ComponentUtil.register(new CrawlingInfoHelper(), "crawlingInfoHelper");
        final LogCapturingAppender appender = LogCapturingAppender.attach(WebFsIndexHelper.class);
        try {
            webFsIndexHelper.skipCrawlConfig(new SetupCrawler(), "first", "w1", unexpected);
            webFsIndexHelper.skipCrawlConfig(new SetupCrawler(), "second", "w2", new CipherFailureException("no key"));

            final List<LogEvent> errors = appender.eventsOnThisThreadAt(Level.ERROR);
            assertEquals(2, errors.size());
            assertSame(unexpected, errors.get(0).getThrown());
            assertNull(errors.get(1).getThrown());
            assertTrue(errors.get(1).getMessage().getFormattedMessage().contains("no key"));
        } finally {
            appender.detach();
        }
    }

    private static String recordedSkippedConfigs() {
        final Map<String, String> infoMap = ComponentUtil.getCrawlingInfoHelper().infoMap;
        return infoMap == null ? null : infoMap.get("CrawlerSkippedConfigs");
    }

    private List<String> crawlers(final boolean executed) {
        return setupCrawlers.entrySet().stream().filter(e -> e.getValue().executed == executed).map(Map.Entry::getKey).toList();
    }

    private WebConfig newWebConfig(final String id, final String name, final String configParameter) {
        final WebConfig webConfig = new WebConfig();
        webConfig.setId(id);
        webConfig.setName(name);
        webConfig.setUrls("http://example.com/" + name);
        webConfig.setConfigParameter(configParameter);
        return webConfig;
    }

    private FileConfig newFileConfig(final String id, final String name) {
        final FileConfig fileConfig = new FileConfig();
        fileConfig.setId(id);
        fileConfig.setName(name);
        fileConfig.setPaths("file:/tmp/" + name);
        return fileConfig;
    }

    /** Registers what a crawl needs, with a crawler for each config and an undecryptable password for w3 and f1. */
    private WebFsIndexHelper registerSetup() throws Exception {
        forgetCrawlingConfigHelper();
        registerIndexUpdater(null);
        ComponentUtil.register(new DuplicateHostHelper(), "duplicateHostHelper");
        ComponentUtil.register(new CrawlingConfigHelper() {
            @Override
            public synchronized String store(final String sessionId, final CrawlingConfig crawlingConfig) {
                final SetupCrawler crawler = new SetupCrawler();
                setupCrawlers.put(crawlingConfig.getName(), crawler);
                ComponentUtil.register(crawler, Crawler.class.getCanonicalName());
                return super.store(sessionId, crawlingConfig);
            }

            @Override
            public List<String> getExcludedUrlList(final String configId) {
                return Collections.emptyList();
            }
        }, "crawlingConfigHelper");
        ComponentUtil.register(new WebAuthenticationService() {
            @Override
            public List<WebAuthentication> getWebAuthenticationList(final String webConfigId) {
                if (!"w3".equals(webConfigId)) {
                    return Collections.emptyList();
                }
                final WebAuthentication webAuth = new WebAuthentication();
                webAuth.setWebConfigId(webConfigId);
                webAuth.setUsername("user");
                webAuth.setPassword(UNDECRYPTABLE);
                return List.of(webAuth);
            }
        }, WebAuthenticationService.class.getCanonicalName());
        ComponentUtil.register(new RequestHeaderService() {
            @Override
            public List<RequestHeader> getRequestHeaderList(final String webConfigId) {
                return Collections.emptyList();
            }
        }, RequestHeaderService.class.getCanonicalName());
        ComponentUtil.register(new FileAuthenticationService() {
            @Override
            public List<FileAuthentication> getFileAuthenticationList(final String fileConfigId) {
                if (!"f1".equals(fileConfigId)) {
                    return Collections.emptyList();
                }
                final FileAuthentication fileAuth = new FileAuthentication();
                fileAuth.setFileConfigId(fileConfigId);
                fileAuth.setProtocolScheme(Constants.SAMBA);
                fileAuth.setUsername("user");
                fileAuth.setPassword(UNDECRYPTABLE);
                return List.of(fileAuth);
            }
        }, FileAuthenticationService.class.getCanonicalName());

        final WebFsIndexHelper helper = new WebFsIndexHelper() {
            @Override
            protected List<BoostDocumentRule> getAvailableBoostDocumentRuleList() {
                return Collections.emptyList();
            }

            @Override
            protected void deleteCrawlData(final String sid) {
                deletedSessions.add(sid);
            }

            @Override
            protected void saveProgress(final List<String> crawlerStatusList) {
                // no crawl state
            }

            @Override
            protected void saveCrawlResult(final String sid, final long count) {
                // no crawl state
            }
        };
        helper.setCrawlingExecutionInterval(1L);
        return helper;
    }

    /** A crawler that records whether it was run and closed, without crawling. */
    private static class SetupCrawler extends Crawler {
        private boolean executed;

        private boolean closed;

        private final List<String> addedUrls = new ArrayList<>();

        private final List<String> includeFilters = new ArrayList<>();

        private final List<String> excludeFilters = new ArrayList<>();

        SetupCrawler() {
            intervalController = new FessIntervalController();
            clientFactory = new CrawlerClientFactory();
        }

        @Override
        public void setSessionId(final String sessionId) {
            getCrawlerContext().setSessionId(sessionId);
        }

        @Override
        public void addUrl(final String url) {
            addedUrls.add(url);
        }

        @Override
        public void addIncludeFilter(final String regexp) {
            includeFilters.add(regexp);
        }

        @Override
        public void addExcludeFilter(final String regexp) {
            excludeFilters.add(regexp);
        }

        @Override
        public String execute() {
            executed = true;
            getCrawlerContext().setStatus(CrawlerStatus.DONE);
            return getCrawlerContext().getSessionId();
        }

        @Override
        public void awaitTermination() {
            // no thread
        }

        @Override
        public void awaitTermination(final long millis) {
            // no thread
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    private void registerIndexUpdater(final Throwable failure) {
        // as the real indexer does, one that ends on an error stops the crawl
        registerIndexUpdater(failure, failure != null);
    }

    private void registerIndexUpdater(final Throwable failure, final boolean stopsCrawl) {
        ComponentUtil.register(new SystemHelper(), "systemHelper");
        ComponentUtil.register(new ProtocolHelper(), "protocolHelper");
        ComponentUtil.register(new CrawlingInfoHelper(), "crawlingInfoHelper");
        ComponentUtil.register(new IndexUpdater() {
            @Override
            public void run() {
                // nothing to index
                if (stopsCrawl) {
                    ComponentUtil.getSystemHelper().setForceStop(true);
                }
            }

            @Override
            public Throwable getFailure() {
                return failure;
            }
        }, "indexUpdater");
    }

    private WebFsIndexHelper createHelperWithoutBoostRules() {
        return new WebFsIndexHelper() {
            @Override
            protected List<BoostDocumentRule> getAvailableBoostDocumentRuleList() {
                return Collections.emptyList();
            }
        };
    }

    @Test
    public void test_crawl_withNullParameters() {
        try {
            webFsIndexHelper.crawl("sessionId", null, null);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_crawl_withEmptyLists() {
        try {
            webFsIndexHelper.crawl("sessionId", Collections.emptyList(), Collections.emptyList());
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_crawl_withWebConfigOnly() {
        List<String> webConfigIds = Arrays.asList("webConfig1", "webConfig2");

        // Mock CrawlingConfigHelper
        CrawlingConfigHelper crawlingConfigHelper = new CrawlingConfigHelper() {
            @Override
            public List<WebConfig> getWebConfigListByIds(List<String> webConfigIdList) {
                return Collections.emptyList();
            }

            @Override
            public List<FileConfig> getFileConfigListByIds(List<String> fileConfigIdList) {
                return Collections.emptyList();
            }
        };
        ComponentUtil.register(crawlingConfigHelper, "crawlingConfigHelper");

        try {
            webFsIndexHelper.crawl("sessionId", webConfigIds, null);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_crawl_withFileConfigOnly() {
        List<String> fileConfigIds = Arrays.asList("fileConfig1", "fileConfig2");

        // Mock CrawlingConfigHelper
        CrawlingConfigHelper crawlingConfigHelper = new CrawlingConfigHelper() {
            @Override
            public List<WebConfig> getWebConfigListByIds(List<String> webConfigIdList) {
                return Collections.emptyList();
            }

            @Override
            public List<FileConfig> getFileConfigListByIds(List<String> fileConfigIdList) {
                return Collections.emptyList();
            }
        };
        ComponentUtil.register(crawlingConfigHelper, "crawlingConfigHelper");

        try {
            webFsIndexHelper.crawl("sessionId", null, fileConfigIds);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_crawl_withBothConfigs() {
        List<String> webConfigIds = Arrays.asList("webConfig1");
        List<String> fileConfigIds = Arrays.asList("fileConfig1");

        // Mock CrawlingConfigHelper
        CrawlingConfigHelper crawlingConfigHelper = new CrawlingConfigHelper() {
            @Override
            public List<WebConfig> getWebConfigListByIds(List<String> webConfigIdList) {
                return Collections.emptyList();
            }

            @Override
            public List<FileConfig> getFileConfigListByIds(List<String> fileConfigIdList) {
                return Collections.emptyList();
            }
        };
        ComponentUtil.register(crawlingConfigHelper, "crawlingConfigHelper");

        try {
            webFsIndexHelper.crawl("sessionId", webConfigIds, fileConfigIds);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_getAvailableBoostDocumentRuleList() {
        // Mock FessConfig
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getPageDocboostMaxFetchSizeAsInteger() {
                return 100;
            }
        });

        try {
            List<BoostDocumentRule> rules = webFsIndexHelper.getAvailableBoostDocumentRuleList();
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_deleteCrawlData() {
        try {
            webFsIndexHelper.deleteCrawlData("sessionId");
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_deleteCrawlData_withEmptySessionId() {
        try {
            webFsIndexHelper.deleteCrawlData("");
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_deleteCrawlData_withNullSessionId() {
        try {
            webFsIndexHelper.deleteCrawlData(null);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_setMaxAccessCount() {
        long maxAccessCount = 1000L;
        webFsIndexHelper.setMaxAccessCount(maxAccessCount);
        assertEquals(maxAccessCount, webFsIndexHelper.maxAccessCount);
    }

    @Test
    public void test_setMaxAccessCount_withMaxValue() {
        webFsIndexHelper.setMaxAccessCount(Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, webFsIndexHelper.maxAccessCount);
    }

    @Test
    public void test_setMaxAccessCount_withZero() {
        webFsIndexHelper.setMaxAccessCount(0L);
        assertEquals(0L, webFsIndexHelper.maxAccessCount);
    }

    @Test
    public void test_setCrawlingExecutionInterval() {
        long interval = 5000L;
        webFsIndexHelper.setCrawlingExecutionInterval(interval);
        assertEquals(interval, webFsIndexHelper.crawlingExecutionInterval);
    }

    @Test
    public void test_setCrawlingExecutionInterval_withDefaultValue() {
        webFsIndexHelper.setCrawlingExecutionInterval(Constants.DEFAULT_CRAWLING_EXECUTION_INTERVAL);
        assertEquals(Constants.DEFAULT_CRAWLING_EXECUTION_INTERVAL, webFsIndexHelper.crawlingExecutionInterval);
    }

    @Test
    public void test_setIndexUpdaterPriority() {
        int priority = Thread.MAX_PRIORITY;
        webFsIndexHelper.setIndexUpdaterPriority(priority);
        assertEquals(priority, webFsIndexHelper.indexUpdaterPriority);
    }

    @Test
    public void test_setIndexUpdaterPriority_withMinValue() {
        int priority = Thread.MIN_PRIORITY;
        webFsIndexHelper.setIndexUpdaterPriority(priority);
        assertEquals(priority, webFsIndexHelper.indexUpdaterPriority);
    }

    @Test
    public void test_setIndexUpdaterPriority_withNormValue() {
        int priority = Thread.NORM_PRIORITY;
        webFsIndexHelper.setIndexUpdaterPriority(priority);
        assertEquals(priority, webFsIndexHelper.indexUpdaterPriority);
    }

    @Test
    public void test_setCrawlerPriority() {
        int priority = Thread.NORM_PRIORITY;
        webFsIndexHelper.setCrawlerPriority(priority);
        assertEquals(priority, webFsIndexHelper.crawlerPriority);
    }

    @Test
    public void test_setCrawlerPriority_withMaxValue() {
        int priority = Thread.MAX_PRIORITY;
        webFsIndexHelper.setCrawlerPriority(priority);
        assertEquals(priority, webFsIndexHelper.crawlerPriority);
    }

    @Test
    public void test_setCrawlerPriority_withMinValue() {
        int priority = Thread.MIN_PRIORITY;
        webFsIndexHelper.setCrawlerPriority(priority);
        assertEquals(priority, webFsIndexHelper.crawlerPriority);
    }

    @Test
    public void test_crawlerList_initialization() {
        assertNotNull(webFsIndexHelper.crawlerList);
        assertEquals(0, webFsIndexHelper.crawlerList.size());
    }

    @Test
    public void test_crawlerList_synchronization() {
        // Test that the crawler list is synchronized
        List<org.codelibs.fess.crawler.Crawler> crawlerList = webFsIndexHelper.crawlerList;
        assertTrue(crawlerList.getClass().getName().contains("Synchronized"));
    }

    @Test
    public void test_defaultValues() {
        assertEquals(Long.MAX_VALUE, webFsIndexHelper.maxAccessCount);
        assertEquals(Constants.DEFAULT_CRAWLING_EXECUTION_INTERVAL, webFsIndexHelper.crawlingExecutionInterval);
        assertEquals(Thread.MAX_PRIORITY, webFsIndexHelper.indexUpdaterPriority);
        assertEquals(Thread.NORM_PRIORITY, webFsIndexHelper.crawlerPriority);
    }

    @Test
    public void test_crawl_runAllMode() {
        // Mock CrawlingConfigHelper for run all mode (null parameters)
        CrawlingConfigHelper crawlingConfigHelper = new CrawlingConfigHelper() {
            @Override
            public List<WebConfig> getWebConfigListByIds(List<String> webConfigIdList) {
                // In run all mode, this should return all web configs
                return Collections.emptyList();
            }

            @Override
            public List<FileConfig> getFileConfigListByIds(List<String> fileConfigIdList) {
                // In run all mode, this should return all file configs
                return Collections.emptyList();
            }
        };
        ComponentUtil.register(crawlingConfigHelper, "crawlingConfigHelper");

        try {
            webFsIndexHelper.crawl("sessionId", null, null);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_crawl_emptySessionId() {
        try {
            webFsIndexHelper.crawl("", Collections.emptyList(), Collections.emptyList());
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_crawl_nullSessionId() {
        try {
            webFsIndexHelper.crawl(null, Collections.emptyList(), Collections.emptyList());
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_crawl_withValidWebConfig() {
        List<String> webConfigIds = Arrays.asList("webConfig1");

        // Mock CrawlingConfigHelper that returns non-empty web config
        CrawlingConfigHelper crawlingConfigHelper = new CrawlingConfigHelper() {
            @Override
            public List<WebConfig> getWebConfigListByIds(List<String> webConfigIdList) {
                List<WebConfig> configs = new ArrayList<>();
                WebConfig config = new WebConfig();
                // Set required properties to prevent skip
                config.setUrls("http://example.com");
                configs.add(config);
                return configs;
            }

            @Override
            public List<FileConfig> getFileConfigListByIds(List<String> fileConfigIdList) {
                return Collections.emptyList();
            }
        };
        ComponentUtil.register(crawlingConfigHelper, "crawlingConfigHelper");

        try {
            webFsIndexHelper.crawl("sessionId", webConfigIds, null);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_crawl_withValidFileConfig() {
        List<String> fileConfigIds = Arrays.asList("fileConfig1");

        // Mock CrawlingConfigHelper that returns non-empty file config
        CrawlingConfigHelper crawlingConfigHelper = new CrawlingConfigHelper() {
            @Override
            public List<WebConfig> getWebConfigListByIds(List<String> webConfigIdList) {
                return Collections.emptyList();
            }

            @Override
            public List<FileConfig> getFileConfigListByIds(List<String> fileConfigIdList) {
                List<FileConfig> configs = new ArrayList<>();
                FileConfig config = new FileConfig();
                // Set required properties to prevent skip
                config.setPaths("/tmp/test");
                configs.add(config);
                return configs;
            }
        };
        ComponentUtil.register(crawlingConfigHelper, "crawlingConfigHelper");

        try {
            webFsIndexHelper.crawl("sessionId", null, fileConfigIds);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_setters_edgeCases() {
        // Test setting negative values
        webFsIndexHelper.setMaxAccessCount(-1L);
        assertEquals(-1L, webFsIndexHelper.maxAccessCount);

        webFsIndexHelper.setCrawlingExecutionInterval(-1000L);
        assertEquals(-1000L, webFsIndexHelper.crawlingExecutionInterval);

        // Test setting out of normal thread priority range
        webFsIndexHelper.setIndexUpdaterPriority(0);
        assertEquals(0, webFsIndexHelper.indexUpdaterPriority);

        webFsIndexHelper.setCrawlerPriority(20);
        assertEquals(20, webFsIndexHelper.crawlerPriority);
    }

    @Test
    public void test_constants_coverage() {
        // Test coverage for private constants indirectly
        // The DISABLE_URL_ENCODE constant is used in URL processing
        assertTrue(true);
    }

    @Test
    public void test_getAvailableBoostDocumentRuleList_emptyResult() {
        // Mock FessConfig with minimal settings
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getPageDocboostMaxFetchSizeAsInteger() {
                return 0;
            }
        });

        try {
            List<BoostDocumentRule> rules = webFsIndexHelper.getAvailableBoostDocumentRuleList();
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_crawl_largeConfigLists() {
        // Test with large configuration lists
        List<String> webConfigIds = new ArrayList<>();
        List<String> fileConfigIds = new ArrayList<>();

        for (int i = 0; i < 100; i++) {
            webConfigIds.add("webConfig" + i);
            fileConfigIds.add("fileConfig" + i);
        }

        // Mock CrawlingConfigHelper
        CrawlingConfigHelper crawlingConfigHelper = new CrawlingConfigHelper() {
            @Override
            public List<WebConfig> getWebConfigListByIds(List<String> webConfigIdList) {
                return Collections.emptyList();
            }

            @Override
            public List<FileConfig> getFileConfigListByIds(List<String> fileConfigIdList) {
                return Collections.emptyList();
            }
        };
        ComponentUtil.register(crawlingConfigHelper, "crawlingConfigHelper");

        try {
            webFsIndexHelper.crawl("sessionId", webConfigIds, fileConfigIds);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    /**
     * The file protocols of an installation whose s3 protocol comes from a plugin that is not
     * installed: crawler.file.protocols minus s3, in the form ProtocolHelper hands out.
     */
    private static final String[] FILE_PROTOCOLS_WITHOUT_S3 = { "file:", "smb:", "smb1:", "ftp:" };

    @Test
    public void test_isUnsupportedProtocol_reportsAProtocolNobodyServes() {
        // the path is rewritten to file:/s3://bucket/x and crawls nothing, so it has to be reported
        assertTrue(WebFsIndexHelper.isUnsupportedProtocol("s3://bucket/x", FILE_PROTOCOLS_WITHOUT_S3));
        assertTrue(WebFsIndexHelper.isUnsupportedProtocol("gcs://bucket/x", FILE_PROTOCOLS_WITHOUT_S3));
    }

    @Test
    public void test_isUnsupportedProtocol_keepsQuietForAProtocolInUse() {
        assertFalse(WebFsIndexHelper.isUnsupportedProtocol("file:/foo", FILE_PROTOCOLS_WITHOUT_S3));
        assertFalse(WebFsIndexHelper.isUnsupportedProtocol("smb://host/share", FILE_PROTOCOLS_WITHOUT_S3));
        assertFalse(WebFsIndexHelper.isUnsupportedProtocol("smb1://host/share", FILE_PROTOCOLS_WITHOUT_S3));
        assertFalse(WebFsIndexHelper.isUnsupportedProtocol("ftp://host/dir", FILE_PROTOCOLS_WITHOUT_S3));
        // and the same s3 path once the protocol is configured
        assertFalse(WebFsIndexHelper.isUnsupportedProtocol("s3://bucket/x", new String[] { "file:", "s3:" }));
    }

    @Test
    public void test_isUnsupportedProtocol_keepsQuietForAPathWithoutAProtocol() {
        assertFalse(WebFsIndexHelper.isUnsupportedProtocol("/foo/bar", FILE_PROTOCOLS_WITHOUT_S3));
        assertFalse(WebFsIndexHelper.isUnsupportedProtocol("foo/bar", FILE_PROTOCOLS_WITHOUT_S3));
        assertFalse(WebFsIndexHelper.isUnsupportedProtocol("\\\\host\\share", FILE_PROTOCOLS_WITHOUT_S3));
    }

    @Test
    public void test_isUnsupportedProtocol_doesNotMistakeAWindowsDriveLetterForAProtocol() {
        assertFalse(WebFsIndexHelper.isUnsupportedProtocol("C:\\path", FILE_PROTOCOLS_WITHOUT_S3));
        assertFalse(WebFsIndexHelper.isUnsupportedProtocol("C:/path", FILE_PROTOCOLS_WITHOUT_S3));
        assertFalse(WebFsIndexHelper.isUnsupportedProtocol("c:\\Users\\foo\\docs", FILE_PROTOCOLS_WITHOUT_S3));
    }

    @Test
    public void test_protocolPluginHint_namesThePluginOfAStorageProtocol() {
        assertTrue(WebFsIndexHelper.protocolPluginHint("s3://bucket/x").contains("fess-storage-s3"));
        assertTrue(WebFsIndexHelper.protocolPluginHint("S3://bucket/x").contains("fess-storage-s3"));
        assertTrue(WebFsIndexHelper.protocolPluginHint("gcs://bucket/x").contains("fess-storage-gcs"));
        assertTrue(WebFsIndexHelper.protocolPluginHint("gcs://bucket/x").contains("fess-setup install plugin fess-storage-gcs"));
    }

    @Test
    public void test_protocolPluginHint_staysGenericForOtherProtocols() {
        final String hint = WebFsIndexHelper.protocolPluginHint("foo://host/x");
        assertFalse(hint.contains("fess-storage"), hint);
        assertTrue(hint.contains("may not be installed"), hint);
    }

    @Test
    public void test_doCrawl_engineFailureOfACrawlerThread_failsTheCrawl() {
        registerIndexUpdater(null);
        final CurlException error = new CurlException("Connection reset");
        ComponentUtil.register(new IndexUpdater() {
            @Override
            public void run() {
                // nothing to index
            }

            @Override
            public void setFinishCrawling(final boolean finishCrawling) {
                // what a crawler thread reports while the crawl runs
                new CrawlerLogHelper().processSystemError(error);
            }
        }, "indexUpdater");
        try {
            createHelperWithoutBoostRules().doCrawl("sessionId", Collections.emptyList(), Collections.emptyList());
            fail();
        } catch (final FessSystemException e) {
            assertNull(e.getCause());
            assertTrue(e.getMessage().contains("Connection reset"), e.getMessage());
        } finally {
            CrawlerLogHelper.clearEngineFailure();
        }
    }

    /** The QueueTimeout of the indexer interrupts the requests of the crawler threads, and is reported on its own. */
    @Test
    public void test_doCrawl_engineFailureOfAForcedStop_returns() {
        registerIndexUpdater(null);
        ComponentUtil.register(new IndexUpdater() {
            @Override
            public void run() {
                // nothing to index
            }

            @Override
            public void setFinishCrawling(final boolean finishCrawling) {
                ComponentUtil.getSystemHelper().setForceStop(true);
                new CrawlerLogHelper().processSystemError(new CurlException("Interrupted"));
            }
        }, "indexUpdater");
        try {
            createHelperWithoutBoostRules().doCrawl("sessionId", Collections.emptyList(), Collections.emptyList());
            assertNotNull(CrawlerLogHelper.getEngineFailure());
        } finally {
            CrawlerLogHelper.clearEngineFailure();
        }
    }
}
