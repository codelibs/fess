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

import static org.codelibs.core.stream.StreamUtil.split;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.lang.ThreadUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.app.service.CrawlStateService;
import org.codelibs.fess.crawler.Crawler;
import org.codelibs.fess.crawler.CrawlerContext;
import org.codelibs.fess.crawler.CrawlerStatus;
import org.codelibs.fess.crawler.filter.LowerCaseUrlFilter;
import org.codelibs.fess.crawler.interval.FessIntervalController;
import org.codelibs.fess.crawler.service.impl.OpenSearchDataService;
import org.codelibs.fess.crawler.service.impl.OpenSearchUrlFilterService;
import org.codelibs.fess.crawler.service.impl.OpenSearchUrlQueueService;
import org.codelibs.fess.exception.FessSystemException;
import org.codelibs.fess.indexer.IndexUpdater;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.config.exbhv.BoostDocumentRuleBhv;
import org.codelibs.fess.opensearch.config.exentity.BoostDocumentRule;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig.ConfigName;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig.Param.Config;
import org.codelibs.fess.opensearch.config.exentity.FileConfig;
import org.codelibs.fess.opensearch.config.exentity.WebConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.UrlCaseUtil;
import org.codelibs.fess.util.CredentialUrlUtil;
import org.lastaflute.core.security.exception.CipherFailureException;

/**
 * Helper class for web and file system crawling and indexing operations.
 * Manages the crawling process for both web configurations and file configurations,
 * coordinating multiple crawler threads and handling indexing operations.
 */
public class WebFsIndexHelper {

    /**
     * Default constructor.
     */
    public WebFsIndexHelper() {
        // Default constructor
    }

    private static final Logger logger = LogManager.getLogger(WebFsIndexHelper.class);

    /** The comment line that leaves the line after it without URL encoding. */
    public static final String DISABLE_URL_ENCODE = "#DISABLE_URL_ENCODE";

    /**
     * Pattern of a URL scheme of two or more characters, such as {@code s3:} or {@code gcs:}.
     * A single-character scheme is out so that a Windows drive letter, as in {@code C:\path},
     * is not read as a protocol.
     */
    private static final Pattern SCHEME_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.\\-]+:");

    /**
     * Maximum number of URLs to access during crawling.
     */
    protected long maxAccessCount = Long.MAX_VALUE;

    /**
     * Interval time in milliseconds between crawling executions.
     */
    protected long crawlingExecutionInterval = Constants.DEFAULT_CRAWLING_EXECUTION_INTERVAL;

    /**
     * Thread priority for index updater operations.
     */
    protected int indexUpdaterPriority = Thread.MAX_PRIORITY;

    /**
     * Thread priority for crawler operations.
     */
    protected int crawlerPriority = Thread.NORM_PRIORITY;

    /**
     * Synchronized list of active crawlers.
     */
    protected final List<Crawler> crawlerList = Collections.synchronizedList(new ArrayList<>());

    /**
     * Time the progress of the running crawls was last written to the crawl state.
     */
    private long lastProgressTime = 0;

    /**
     * Initiates crawling for specified web and file configurations.
     *
     * @param sessionId The session ID for this crawling operation
     * @param webConfigIdList List of web configuration IDs to crawl, null for all
     * @param fileConfigIdList List of file configuration IDs to crawl, null for all
     */
    public void crawl(final String sessionId, final List<String> webConfigIdList, final List<String> fileConfigIdList) {
        final boolean runAll = webConfigIdList == null && fileConfigIdList == null;
        final List<WebConfig> webConfigList;
        if (runAll || webConfigIdList != null) {
            webConfigList = ComponentUtil.getCrawlingConfigHelper().getWebConfigListByIds(webConfigIdList);
        } else {
            webConfigList = Collections.emptyList();
        }
        final List<FileConfig> fileConfigList;
        if (runAll || fileConfigIdList != null) {
            fileConfigList = ComponentUtil.getCrawlingConfigHelper().getFileConfigListByIds(fileConfigIdList);
        } else {
            fileConfigList = Collections.emptyList();
        }

        if (webConfigList.isEmpty() && fileConfigList.isEmpty()) {
            // nothing
            if (logger.isInfoEnabled()) {
                logger.info("No crawling target urls.");
            }
            return;
        }

        doCrawl(sessionId, webConfigList, fileConfigList);
    }

    /**
     * Performs the actual crawling operation for the provided configurations.
     *
     * @param sessionId The session ID for this crawling operation
     * @param webConfigList List of web configurations to crawl
     * @param fileConfigList List of file configurations to crawl
     * @throws FessSystemException if an error left documents out of the index, or a crawl config could not be set up
     */
    protected void doCrawl(final String sessionId, final List<WebConfig> webConfigList, final List<FileConfig> fileConfigList) {
        final int multiprocessCrawlingCount = ComponentUtil.getFessConfig().getCrawlingThreadCount();

        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
        ComponentUtil.getFessConfig();
        final ProtocolHelper protocolHelper = ComponentUtil.getProtocolHelper();

        final long startTime = systemHelper.getCurrentTimeAsLong();

        final List<String> sessionIdList = new ArrayList<>();
        crawlerList.clear();
        lastProgressTime = 0;
        final List<String> crawlerStatusList = new ArrayList<>();
        final List<String> skippedConfigList = new ArrayList<>();
        // Web
        for (final WebConfig webConfig : webConfigList) {
            final String sid = ComponentUtil.getCrawlingConfigHelper().store(sessionId, webConfig);

            // create crawler
            final Crawler crawler = ComponentUtil.getComponent(Crawler.class);
            crawler.setSessionId(sid);
            sessionIdList.add(sid);

            try {
                final String urlsStr = webConfig.getUrls();
                if (StringUtil.isBlank(urlsStr)) {
                    logger.warn("[{}] No target urls. Skipped.", webConfig.getName());
                    continue;
                }

                // interval time
                final int intervalTime =
                        webConfig.getIntervalTime() != null ? webConfig.getIntervalTime() : Constants.DEFAULT_INTERVAL_TIME_FOR_WEB;
                ((FessIntervalController) crawler.getIntervalController()).setDelayMillisForWaitingNewUrl(intervalTime);

                final String includedUrlsStr = webConfig.getIncludedUrls() != null ? webConfig.getIncludedUrls() : StringUtil.EMPTY;
                final String excludedUrlsStr = webConfig.getExcludedUrls() != null ? webConfig.getExcludedUrls() : StringUtil.EMPTY;

                // num of threads
                final CrawlerContext crawlerContext = crawler.getCrawlerContext();
                final int numOfThread =
                        webConfig.getNumOfThread() != null ? webConfig.getNumOfThread() : Constants.DEFAULT_NUM_OF_THREAD_FOR_WEB;
                crawlerContext.setNumOfThread(numOfThread);

                // depth
                final int depth = webConfig.getDepth() != null ? webConfig.getDepth() : -1;
                crawlerContext.setMaxDepth(depth);

                // max count
                final long maxCount = webConfig.getMaxAccessCount() != null ? webConfig.getMaxAccessCount() : maxAccessCount;
                crawlerContext.setMaxAccessCount(maxCount);
                crawlerContext.setRobotsTxtIgnoreCase(webConfig.isUrlIgnoreCase());
                setUpUrlFilter(crawler, webConfig);

                webConfig.initializeClientFactory(() -> crawler.getClientFactory());
                final Map<String, String> configParamMap = webConfig.getConfigParameterMap(ConfigName.CONFIG);

                if (Constants.TRUE.equalsIgnoreCase(configParamMap.get(Config.CLEANUP_ALL))) {
                    deleteCrawlData(sid);
                } else if (Constants.TRUE.equalsIgnoreCase(configParamMap.get(Config.CLEANUP_URL_FILTERS))) {
                    final OpenSearchUrlFilterService urlFilterService = ComponentUtil.getComponent(OpenSearchUrlFilterService.class);
                    try {
                        urlFilterService.delete(sid);
                    } catch (final Exception e) {
                        logger.warn("Failed to delete UrlFilter: sessionId={}", sid);
                    }
                }

                final DuplicateHostHelper duplicateHostHelper = ComponentUtil.getDuplicateHostHelper();

                // set urls
                final List<String> startUrls = new ArrayList<>();
                split(urlsStr, "[\r\n]")
                        .of(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).distinct().forEach(urlValue -> {
                            if (!urlValue.startsWith("#")) {
                                if (protocolHelper.isValidWebProtocol(urlValue)) {
                                    final String u = toStartUrl(webConfig, duplicateHostHelper.convert(urlValue));
                                    crawler.addUrl(u);
                                    startUrls.add(u);
                                    if (logger.isInfoEnabled()) {
                                        logger.info("Target URL: {}", CredentialUrlUtil.removeUserInfo(u));
                                    }
                                    warnUserInfo(u);
                                } else {
                                    // Unlike a file crawling path, which falls back to file:, a web URL with an
                                    // unusable protocol is dropped, and used to be dropped without a trace: the
                                    // job then succeeded having crawled nothing.
                                    logger.warn(
                                            "Unsupported protocol in a crawling URL: {}. It is skipped. Available web protocols are {} ({}).",
                                            CredentialUrlUtil.removeUserInfo(urlValue),
                                            ComponentUtil.getFessConfig().getCrawlerWebProtocols(), FessConfig.CRAWLER_WEB_PROTOCOLS);
                                }
                            }
                        }));

                // set included urls
                for (final String urlValue : toFilterPatterns(includedUrlsStr, systemHelper)) {
                    crawler.addIncludeFilter(urlValue);
                    if (logger.isInfoEnabled()) {
                        logger.info("Included URL: {}", CredentialUrlUtil.removeUserInfoInText(urlValue));
                    }
                }

                // set excluded urls
                final List<String> excludePatterns = new ArrayList<>();
                for (final String urlValue : toFilterPatterns(excludedUrlsStr, systemHelper)) {
                    crawler.addExcludeFilter(urlValue);
                    excludePatterns.add(urlValue);
                    if (logger.isInfoEnabled()) {
                        logger.info("Excluded URL: {}", CredentialUrlUtil.removeUserInfoInText(urlValue));
                    }
                }

                // failure url
                final List<String> failureExcludePatterns = new ArrayList<>();
                final List<String> excludedUrlList = ComponentUtil.getCrawlingConfigHelper().getExcludedUrlList(webConfig.getConfigId());
                if (excludedUrlList != null) {
                    excludedUrlList.stream().filter(StringUtil::isNotBlank).map(String::trim).distinct().forEach(u -> {
                        final String urlValue = Pattern.quote(u);
                        crawler.addExcludeFilter(urlValue);
                        failureExcludePatterns.add(urlValue);
                        if (logger.isInfoEnabled()) {
                            logger.info("Excluded URL from failures: {}", CredentialUrlUtil.removeUserInfoInText(urlValue));
                        }
                    });
                }
                startUrls.forEach(u -> warnExcludedStartUrl(webConfig.getName(), "URL", u, excludePatterns, failureExcludePatterns));

                if (logger.isDebugEnabled()) {
                    logger.debug("Crawling {}", CredentialUrlUtil.removeUserInfoInText(urlsStr));
                }

                crawler.setBackground(true);
                crawler.setThreadPriority(crawlerPriority);

                crawlerList.add(crawler);
                crawlerStatusList.add(Constants.READY);
            } catch (final Exception e) {
                skippedConfigList.add(skipCrawlConfig(crawler, webConfig.getName(), webConfig.getId(), e));
            }
        }

        // File
        for (final FileConfig fileConfig : fileConfigList) {
            final String sid = ComponentUtil.getCrawlingConfigHelper().store(sessionId, fileConfig);

            // create crawler
            final Crawler crawler = ComponentUtil.getComponent(Crawler.class);
            crawler.setSessionId(sid);
            sessionIdList.add(sid);

            try {
                final String pathsStr = fileConfig.getPaths();
                if (StringUtil.isBlank(pathsStr)) {
                    logger.warn("[{}] No target uris. Skipped.", fileConfig.getName());
                    continue;
                }

                final int intervalTime =
                        fileConfig.getIntervalTime() != null ? fileConfig.getIntervalTime() : Constants.DEFAULT_INTERVAL_TIME_FOR_FS;
                ((FessIntervalController) crawler.getIntervalController()).setDelayMillisForWaitingNewUrl(intervalTime);

                final String includedPathsStr = fileConfig.getIncludedPaths() != null ? fileConfig.getIncludedPaths() : StringUtil.EMPTY;
                final String excludedPathsStr = fileConfig.getExcludedPaths() != null ? fileConfig.getExcludedPaths() : StringUtil.EMPTY;

                // num of threads
                final CrawlerContext crawlerContext = crawler.getCrawlerContext();
                final int numOfThread =
                        fileConfig.getNumOfThread() != null ? fileConfig.getNumOfThread() : Constants.DEFAULT_NUM_OF_THREAD_FOR_FS;
                crawlerContext.setNumOfThread(numOfThread);

                // depth
                final int depth = fileConfig.getDepth() != null ? fileConfig.getDepth() : -1;
                crawlerContext.setMaxDepth(depth);

                // max count
                final long maxCount = fileConfig.getMaxAccessCount() != null ? fileConfig.getMaxAccessCount() : maxAccessCount;
                crawlerContext.setMaxAccessCount(maxCount);
                crawlerContext.setRobotsTxtIgnoreCase(fileConfig.isUrlIgnoreCase());

                fileConfig.initializeClientFactory(() -> crawler.getClientFactory());
                final Map<String, String> configParamMap = fileConfig.getConfigParameterMap(ConfigName.CONFIG);

                if (Constants.TRUE.equalsIgnoreCase(configParamMap.get(Config.CLEANUP_ALL))) {
                    deleteCrawlData(sid);
                } else if (Constants.TRUE.equalsIgnoreCase(configParamMap.get(Config.CLEANUP_URL_FILTERS))) {
                    final OpenSearchUrlFilterService urlFilterService = ComponentUtil.getComponent(OpenSearchUrlFilterService.class);
                    try {
                        urlFilterService.delete(sid);
                    } catch (final Exception e) {
                        logger.warn("Failed to delete UrlFilter: sessionId={}", sid);
                    }
                }

                // set paths
                final List<String> startPaths = new ArrayList<>();
                split(pathsStr, "[\r\n]")
                        .of(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).distinct().forEach(urlValue -> {
                            if (!urlValue.startsWith("#")) {
                                final String path;
                                if (!protocolHelper.isValidFileProtocol(urlValue)) {
                                    if (isUnsupportedProtocol(urlValue, protocolHelper.getFileProtocols())) {
                                        logger.warn(
                                                "Unsupported protocol in a crawling path: {}. It is crawled as a local file path. Available file protocols are {} ({}). {}",
                                                CredentialUrlUtil.removeUserInfo(urlValue),
                                                ComponentUtil.getFessConfig().getCrawlerFileProtocols(), FessConfig.CRAWLER_FILE_PROTOCOLS,
                                                protocolPluginHint(urlValue));
                                    }
                                    if (urlValue.startsWith("/")) {
                                        path = "file:" + urlValue;
                                    } else {
                                        path = "file:/" + urlValue;
                                    }
                                } else {
                                    path = urlValue;
                                }
                                final String u = toStartUrl(fileConfig, toCrawlPath(path));
                                if (crawler.getClientFactory().getClient(u) == null) {
                                    // The other half of the report above: there, the protocol is not configured
                                    // at all; here it is, but nothing is registered to fetch it. An installation
                                    // that upgrades keeps its own crawler.file.protocols, so this is the shape a
                                    // missing protocol plugin takes for it. fess-crawler only logs the skip at
                                    // info level, per URL, once the crawl is under way.
                                    logger.warn("No crawler client is registered for a crawling path: {}. It is not crawled. {}",
                                            CredentialUrlUtil.removeUserInfo(u), protocolPluginHint(u));
                                }
                                crawler.addUrl(u);
                                startPaths.add(u);
                                if (logger.isInfoEnabled()) {
                                    logger.info("Target Path: {}", CredentialUrlUtil.removeUserInfo(u));
                                }
                                warnUserInfoInPath(path);
                            }
                        }));

                // set included paths
                for (final String urlValue : toFilterPatterns(CredentialUrlUtil.removeFileServerUserInfo(includedPathsStr, pathsStr),
                        systemHelper)) {
                    crawler.addIncludeFilter(urlValue);
                    if (logger.isInfoEnabled()) {
                        logger.info("Included Path: {}", CredentialUrlUtil.removeUserInfoInText(urlValue));
                    }
                }

                // set excluded paths
                final List<String> excludePatterns = new ArrayList<>();
                for (final String urlValue : toFilterPatterns(CredentialUrlUtil.removeFileServerUserInfo(excludedPathsStr, pathsStr),
                        systemHelper)) {
                    crawler.addExcludeFilter(urlValue);
                    excludePatterns.add(urlValue);
                    if (logger.isInfoEnabled()) {
                        logger.info("Excluded Path: {}", CredentialUrlUtil.removeUserInfoInText(urlValue));
                    }
                }

                // failure url
                final List<String> failureExcludePatterns = new ArrayList<>();
                final List<String> excludedUrlList = ComponentUtil.getCrawlingConfigHelper().getExcludedUrlList(fileConfig.getConfigId());
                if (excludedUrlList != null) {
                    excludedUrlList.stream().filter(StringUtil::isNotBlank).map(String::trim).distinct().forEach(u -> {
                        final String urlValue = Pattern.quote(u);
                        crawler.addExcludeFilter(urlValue);
                        failureExcludePatterns.add(urlValue);
                        if (logger.isInfoEnabled()) {
                            logger.info("Excluded Path from failures: {}", CredentialUrlUtil.removeUserInfoInText(urlValue));
                        }
                    });
                }
                startPaths.forEach(u -> warnExcludedStartUrl(fileConfig.getName(), "path", u, excludePatterns, failureExcludePatterns));

                if (logger.isDebugEnabled()) {
                    logger.debug("Crawling {}", CredentialUrlUtil.removeUserInfoInText(pathsStr));
                }

                crawler.setBackground(true);
                crawler.setThreadPriority(crawlerPriority);

                crawlerList.add(crawler);
                crawlerStatusList.add(Constants.READY);
            } catch (final Exception e) {
                skippedConfigList.add(skipCrawlConfig(crawler, fileConfig.getName(), fileConfig.getId(), e));
            }
        }

        // the crawlers are not started yet
        CrawlerLogHelper.clearEngineFailure();

        // run index update
        final IndexUpdater indexUpdater = ComponentUtil.getIndexUpdater();
        indexUpdater.setName("IndexUpdater");
        indexUpdater.setPriority(indexUpdaterPriority);
        indexUpdater.setSessionIdList(sessionIdList);
        indexUpdater.setDaemon(true);
        indexUpdater.setCrawlerList(crawlerList);
        getAvailableBoostDocumentRuleList().forEach(rule -> {
            final org.codelibs.fess.indexer.DocBoostMatcher docBoostMatcher = new org.codelibs.fess.indexer.DocBoostMatcher(rule);
            docBoostMatcher.checkScriptEngine();
            indexUpdater.addDocBoostMatcher(docBoostMatcher);
        });
        indexUpdater.start();

        int startedCrawlerNum = 0;
        int activeCrawlerNum = 0;
        try {
            while (startedCrawlerNum < crawlerList.size()) {
                // Force to stop crawl
                if (systemHelper.isForceStop()) {
                    for (final Crawler crawler : crawlerList) {
                        crawler.stop();
                    }
                    break;
                }

                saveProgress(crawlerStatusList);

                if (activeCrawlerNum < multiprocessCrawlingCount) {
                    // start crawling
                    crawlerList.get(startedCrawlerNum).execute();
                    crawlerStatusList.set(startedCrawlerNum, Constants.RUNNING);
                    startedCrawlerNum++;
                    activeCrawlerNum++;
                    ThreadUtil.sleep(crawlingExecutionInterval);
                    continue;
                }

                // check status
                for (int i = 0; i < startedCrawlerNum; i++) {
                    if (crawlerList.get(i).getCrawlerContext().getStatus() == CrawlerStatus.DONE
                            && Constants.RUNNING.equals(crawlerStatusList.get(i))) {
                        crawlerList.get(i).awaitTermination();
                        crawlerStatusList.set(i, Constants.DONE);
                        final String sid = crawlerList.get(i).getCrawlerContext().getSessionId();
                        saveCrawlResult(sid, crawlerList.get(i).getCrawlerContext().getAccessCount());
                        indexUpdater.addFinishedSessionId(sid);
                        activeCrawlerNum--;
                    }
                }
                ThreadUtil.sleep(crawlingExecutionInterval);
            }

            boolean finishedAll = false;
            while (!finishedAll) {
                finishedAll = true;
                for (int i = 0; i < crawlerList.size(); i++) {
                    final Crawler crawler = crawlerList.get(i);
                    crawler.awaitTermination(crawlingExecutionInterval);
                    saveProgress(crawlerStatusList);
                    if (crawler.getCrawlerContext().getStatus() == CrawlerStatus.DONE && !Constants.DONE.equals(crawlerStatusList.get(i))) {
                        crawlerStatusList.set(i, Constants.DONE);
                        final String sid = crawler.getCrawlerContext().getSessionId();
                        saveCrawlResult(sid, crawler.getCrawlerContext().getAccessCount());
                        indexUpdater.addFinishedSessionId(sid);
                        try {
                            crawler.close();
                        } catch (final Exception e) {
                            logger.warn("Failed to close the crawler.", e);
                        }
                    }
                    if (!Constants.DONE.equals(crawlerStatusList.get(i))) {
                        finishedAll = false;
                    }
                }
            }
        } finally {
            crawlerList.forEach(crawler -> {
                try {
                    crawler.close();
                } catch (final Exception e) {
                    logger.warn("Failed to close the crawler.", e);
                }
            });
        }
        crawlerList.clear();
        crawlerStatusList.clear();

        // put cralwing info
        final CrawlingInfoHelper crawlingInfoHelper = ComponentUtil.getCrawlingInfoHelper();

        final long execTime = systemHelper.getCurrentTimeAsLong() - startTime;
        crawlingInfoHelper.putToInfoMap(Constants.WEB_FS_CRAWLING_EXEC_TIME, Long.toString(execTime));
        if (logger.isInfoEnabled()) {
            logger.info("[EXEC TIME] crawling time: {}ms", execTime);
        }

        indexUpdater.setFinishCrawling(true);
        try {
            indexUpdater.join();
        } catch (final InterruptedException e) {
            logger.warn("Interrupted index update.", e);
        }

        crawlingInfoHelper.putToInfoMap(Constants.WEB_FS_INDEX_EXEC_TIME, Long.toString(indexUpdater.getExecuteTime()));
        crawlingInfoHelper.putToInfoMap(Constants.WEB_FS_INDEX_SIZE, Long.toString(indexUpdater.getDocumentSize()));

        // a forced stop keeps the crawl data
        if (!systemHelper.isForceStop()) {
            for (final String sid : sessionIdList) {
                // remove config
                ComponentUtil.getCrawlingConfigHelper().remove(sid);
                deleteCrawlData(sid);
            }
        }

        // an error has left documents out of the index: the crawl is not a success
        final Throwable indexFailure = indexUpdater.getFailure();
        if (indexFailure != null) {
            throw new FessSystemException("IndexUpdater could not index all the documents.", indexFailure);
        }
        // a forced stop, such as the QueueTimeout of the indexer, interrupts requests to the search engine
        final Throwable crawlFailure = CrawlerLogHelper.getEngineFailure();
        if (crawlFailure != null && !systemHelper.isForceStop()) {
            logger.debug("A request to the search engine failed while URLs were crawled.", crawlFailure);
            throw new FessSystemException("Some URLs were not crawled because a request to the search engine failed: "
                    + CredentialUrlUtil.removeUserInfoInText(crawlFailure.toString()));
        }
        // the other configs have been crawled, but not all of them: the crawl is not a success
        if (!skippedConfigList.isEmpty()) {
            throw new FessSystemException(
                    "Some crawl configs were not crawled because they could not be set up: " + String.join("; ", skippedConfigList));
        }
    }

    /**
     * Gives up a crawl config whose crawler could not be set up, for example because a stored password cannot be
     * decrypted after {@code app.cipher.key} was changed. The other configs are crawled, and its documents are
     * left as they are. What was already set up for its session is removed with that of the other sessions.
     *
     * @param crawler The crawler that was being set up
     * @param name The name of the config
     * @param id The ID of the config
     * @param e Why the crawler could not be set up
     * @return The name and ID of the config, for the message that fails the crawl
     */
    protected String skipCrawlConfig(final Crawler crawler, final String name, final String id, final Exception e) {
        if (e instanceof CipherFailureException) {
            logger.error("[{}] Failed to set up the crawl config, so it is not crawled: id={}, error={}", name, id,
                    CredentialUrlUtil.removeUserInfoInText(e.toString()));
            logger.debug("Failed to set up the crawl config: id={}", id, e);
        } else {
            // nothing says what an unexpected failure is but its stack trace
            logger.error("[{}] Failed to set up the crawl config, so it is not crawled: id={}", name, id, e);
        }
        ComponentUtil.getCrawlingInfoHelper().addSkippedConfig(name, id);
        try {
            crawler.close();
        } catch (final Exception ex) {
            logger.warn("Failed to close the crawler.", ex);
        }
        return "name=" + name + ", id=" + id;
    }

    /**
     * Writes the number of documents the running crawls have processed to the crawl state, at most once
     * per {@code crawler.progress.interval}. The count is the access count of the crawler, which counts
     * the access results it stores, and is also what the previous completed crawl is compared by. It is
     * kept in memory by the crawler, so no query to the search engine is needed.
     *
     * @param crawlerStatusList The statuses of the crawlers, in the order of the crawler list
     */
    protected void saveProgress(final List<String> crawlerStatusList) {
        final long interval = getProgressInterval();
        final long now = System.currentTimeMillis();
        if (now - lastProgressTime < interval) {
            return;
        }
        lastProgressTime = now;
        for (int i = 0; i < crawlerList.size() && i < crawlerStatusList.size(); i++) {
            if (Constants.RUNNING.equals(crawlerStatusList.get(i))) {
                final CrawlerContext crawlerContext = crawlerList.get(i).getCrawlerContext();
                final String sid = crawlerContext.getSessionId();
                try {
                    final CrawlingConfig crawlingConfig = getCrawlingConfig(sid);
                    if (crawlingConfig != null) {
                        // the write happens on the writer thread: this loop must not wait for the search engine
                        getCrawlStateService().saveProgressAsync(crawlingConfig.getConfigId(), crawlerContext::getAccessCount,
                                CrawlStateService.getProgressTtl(Math.max(interval, crawlingExecutionInterval)));
                    }
                } catch (final Exception e) {
                    logger.debug("Failed to save the progress of a crawl: sessionId={}", sid, e);
                }
            }
        }
    }

    /**
     * Writes the result of a finished crawl to the crawl state. The count is the number of access results
     * the crawl stored, and is what the next crawl is compared with. A crawl that was stopped does not
     * replace that count.
     *
     * @param sid The session ID of the finished crawl
     * @param count The number of access results the crawl stored
     */
    protected void saveCrawlResult(final String sid, final long count) {
        try {
            final CrawlingConfig crawlingConfig = getCrawlingConfig(sid);
            if (crawlingConfig == null) {
                return;
            }
            if (ComponentUtil.getSystemHelper().isForceStop()) {
                getCrawlStateService().endProgress(crawlingConfig.getConfigId());
            } else {
                getCrawlStateService().saveCompleted(crawlingConfig.getConfigId(), count);
            }
        } catch (final Exception e) {
            logger.debug("Failed to save the result of a crawl: sessionId={}", sid, e);
        }
    }

    /**
     * Gets how often the progress of the running crawls is written to the crawl state.
     *
     * @return The interval in milliseconds
     */
    protected long getProgressInterval() {
        return ComponentUtil.getFessConfig().getCrawlerProgressIntervalOrDefault();
    }

    /**
     * Makes the include and exclude patterns of a web crawl with {@code config.url.ignore.case} see lower-cased
     * URLs. Call it before the patterns are added.
     *
     * @param crawler the crawler of the configuration
     * @param crawlingConfig the configuration
     */
    protected void setUpUrlFilter(final Crawler crawler, final CrawlingConfig crawlingConfig) {
        if (crawlingConfig.isUrlIgnoreCase()) {
            crawler.setUrlFilter(new LowerCaseUrlFilter(crawler.getUrlFilter()));
        }
    }

    /**
     * Lower-cases a start URL if the crawl config asks for it ({@code config.url.ignore.case}).
     *
     * @param crawlingConfig The crawl configuration
     * @param url The start URL
     * @return The URL to queue
     */
    protected String toStartUrl(final CrawlingConfig crawlingConfig, final String url) {
        return crawlingConfig.isUrlIgnoreCase() ? UrlCaseUtil.toLowerCase(url) : url;
    }

    /**
     * Gets the crawl configuration a crawler session was started for.
     *
     * @param sid The session ID of the crawler
     * @return The crawl configuration, or null if there is none
     */
    protected CrawlingConfig getCrawlingConfig(final String sid) {
        return ComponentUtil.getCrawlingConfigHelper().get(sid);
    }

    /**
     * Gets the service of the crawl state.
     *
     * @return The crawl state service
     */
    protected CrawlStateService getCrawlStateService() {
        return ComponentUtil.getComponent(CrawlStateService.class);
    }

    /**
     * Determines whether the given crawling path carries a protocol that file crawling cannot
     * handle. It is true only when the path starts with a scheme of two or more characters that
     * none of the given file protocols covers, which keeps a local path such as {@code /var/data},
     * a relative path, and a Windows drive letter such as {@code C:\path} out of the report.
     *
     * @param path a path from a file crawling configuration
     * @param fileProtocols the file protocols in use, each ending with a colon, as
     *            {@link ProtocolHelper#getFileProtocols()} returns them
     * @return true if the path carries a protocol that is not in use for file crawling
     */
    static boolean isUnsupportedProtocol(final String path, final String[] fileProtocols) {
        for (final String fileProtocol : fileProtocols) {
            if (path.startsWith(fileProtocol)) {
                return false;
            }
        }
        return SCHEME_PATTERN.matcher(path).find();
    }

    /**
     * Tells which plugin provides the crawler client of a protocol, for the protocols that ship as a
     * plugin and are therefore missing from an installation that has not installed it.
     *
     * @param path a path from a file crawling configuration
     * @return a sentence for a log message, naming the plugin when the protocol is one that has one
     */
    static String protocolPluginHint(final String path) {
        final String lower = path.toLowerCase(Locale.ROOT);
        final String plugin = lower.startsWith("s3:") ? "fess-storage-s3" : lower.startsWith("gcs:") ? "fess-storage-gcs" : null;
        if (plugin == null) {
            return "The plugin that provides this protocol may not be installed.";
        }
        return "The " + plugin + " plugin provides this protocol; install it with bin/fess-setup install plugin " + plugin
                + " and restart Fess.";
    }

    /**
     * Gets the list of available boost document rules.
     *
     * @return List of boost document rules that are currently available
     */
    protected List<BoostDocumentRule> getAvailableBoostDocumentRuleList() {
        return ComponentUtil.getComponent(BoostDocumentRuleBhv.class).selectList(cb -> {
            cb.query().matchAll();
            cb.query().addOrderBy_SortOrder_Asc();
            cb.fetchFirst(ComponentUtil.getFessConfig().getPageDocboostMaxFetchSizeAsInteger());
        });
    }

    /**
     * Deletes crawl data for the specified session ID.
     *
     * @param sid The session ID whose crawl data should be deleted
     */
    protected void deleteCrawlData(final String sid) {
        final OpenSearchUrlFilterService urlFilterService = ComponentUtil.getComponent(OpenSearchUrlFilterService.class);
        final OpenSearchUrlQueueService urlQueueService = ComponentUtil.getComponent(OpenSearchUrlQueueService.class);
        final OpenSearchDataService dataService = ComponentUtil.getComponent(OpenSearchDataService.class);

        try {
            // clear url filter
            urlFilterService.delete(sid);
        } catch (final Exception e) {
            logger.warn("Failed to delete UrlFilter: sessionId={}", sid, e);
        }

        try {
            // clear queue
            urlQueueService.clearCache();
            urlQueueService.delete(sid);
        } catch (final Exception e) {
            logger.warn("Failed to delete UrlQueue: sessionId={}", sid, e);
        }

        try {
            // clear
            dataService.delete(sid);
        } catch (final Exception e) {
            logger.warn("Failed to delete AccessResult: sessionId={}", sid, e);
        }
    }

    /**
     * Sets the maximum number of URLs to access during crawling.
     *
     * @param maxAccessCount The maximum access count
     */
    public void setMaxAccessCount(final long maxAccessCount) {
        this.maxAccessCount = maxAccessCount;
    }

    /**
     * Sets the interval time between crawling executions.
     *
     * @param crawlingExecutionInterval The crawling execution interval in milliseconds
     */
    public void setCrawlingExecutionInterval(final long crawlingExecutionInterval) {
        this.crawlingExecutionInterval = crawlingExecutionInterval;
    }

    /**
     * Sets the thread priority for index updater operations.
     *
     * @param indexUpdaterPriority The index updater thread priority
     */
    public void setIndexUpdaterPriority(final int indexUpdaterPriority) {
        this.indexUpdaterPriority = indexUpdaterPriority;
    }

    /**
     * Sets the thread priority for crawler operations.
     *
     * @param crawlerPriority The crawler thread priority
     */
    public void setCrawlerPriority(final int crawlerPriority) {
        this.crawlerPriority = crawlerPriority;
    }

    /**
     * Warns that a crawling URL carries a user name and password in front of the host. The default HTTP
     * client (HC5) refuses such a URL before a request is sent, so the crawl of the URL fails; the HC4 client
     * ({@code -Dfess.crawler.http.client=hc4}) sends the userinfo as credentials. The Target URL line above
     * does not show the userinfo, so the cause would otherwise not be visible. The credentials of a site
     * belong in the Web Authentication of the crawl configuration.
     *
     * @param url the crawling URL
     */
    protected void warnUserInfo(final String url) {
        if (CredentialUrlUtil.hasUserInfo(url)) {
            logger.warn(
                    "The crawling URL {} has a user name and password. The default HTTP client (HC5) refuses such a URL, and the URL is kept as it is in the index when the crawl succeeds with another client. Register them in Web Authentication of the crawl configuration instead.",
                    CredentialUrlUtil.removeUserInfo(url));
        }
    }

    /**
     * Takes the user name and password out of an smb, smb1 or ftp crawling path, so that the URL the crawler holds,
     * which is the URL the documents are stored with, does not have them. {@code FileConfig} makes the SMB1
     * credentials from the paths of the configuration; the smb and ftp clients do not read them from a URL. Other
     * paths are returned as they are.
     *
     * @param path the crawling path
     * @return the path to crawl
     */
    protected String toCrawlPath(final String path) {
        final String crawlPath = CredentialUrlUtil.removeFileServerUserInfo(path);
        // SMB1 credentials are looked up by "smb1://host/", which the URL of a server without a share does not start with
        if (!crawlPath.equals(path) && crawlPath.startsWith("smb1://") && crawlPath.indexOf('/', "smb1://".length()) < 0) {
            return crawlPath + "/";
        }
        return crawlPath;
    }

    /**
     * Warns that a crawling path carries a user name or password in front of the host, and tells what becomes of
     * it: {@link #toCrawlPath(String)} takes it out of an smb, smb1 or ftp path, and only SMB1 uses it as a
     * credential. The other paths are stored as they are in the url field of the documents, so the userinfo can be
     * shown in search results. The credentials of a file server belong in the File Authentication of the crawl
     * configuration.
     *
     * @param path the crawling path as it is configured
     */
    protected void warnUserInfoInPath(final String path) {
        final String safePath = CredentialUrlUtil.removeUserInfo(path);
        // only a userinfo that can be removed is reported, so that the warning never repeats it
        if (safePath.equals(path)) {
            return;
        }
        final String consequence;
        if (path.startsWith("smb1:")) {
            consequence = "They are not part of the crawled URL, and are used as the SMB1 credential of the server"
                    + " unless File Authentication covers it";
        } else if (path.startsWith("smb:") || path.startsWith("ftp:")) {
            consequence = "They are not part of the crawled URL, and are not used as a credential";
        } else {
            consequence = "They can be kept in the index and shown in search results";
        }
        logger.warn(
                "The crawling path {} has a user name or password. {}. Register them in File Authentication of the crawl configuration instead.",
                safePath, consequence);
    }

    /**
     * Warns that a start URL (or path) of a crawl configuration is itself rejected, either by one of its
     * excluded patterns or because it is among the failure URLs that the crawl skips. The crawler applies
     * the exclusion to the URLs it takes from the queue, the start URLs included, so such a start URL is
     * not fetched and nothing else is logged: the crawl ends without a request.
     *
     * <p>A pattern of the configuration that matches is usually one that was meant for the files a site
     * links to, such as the default {@code (?i).*(css|js|jpeg|jpg|gif|png|bmp|wmv|xml|ico|exe)}, with a start URL
     * like {@code sitemap.xml}; the cure is to change the pattern. A failure URL is a record of a URL that failed
     * as often as the failure count threshold, and it stays until it is deleted, so the cure is to delete the
     * record once the cause is fixed.</p>
     *
     * @param configName the name of the crawl configuration
     * @param kind {@code URL} or {@code path}, as the configuration calls its targets
     * @param startUrl the start URL as it is queued
     * @param excludePatterns the excluded patterns of the configuration that are registered with the crawler
     * @param failureExcludePatterns the patterns (one quoted URL each) of the failure URLs that are registered with the crawler
     */
    protected void warnExcludedStartUrl(final String configName, final String kind, final String startUrl,
            final Collection<String> excludePatterns, final Collection<String> failureExcludePatterns) {
        final String pattern = firstMatch(excludePatterns, startUrl);
        if (pattern != null) {
            logger.warn(
                    "[{}] The start {} {} matches the excluded {} pattern {}. Nothing is crawled from it."
                            + " Change the excluded {}s of the crawl configuration so that they do not match it.",
                    configName, kind, CredentialUrlUtil.removeUserInfo(startUrl), kind, CredentialUrlUtil.removeUserInfoInText(pattern),
                    kind);
            return;
        }
        if (firstMatch(failureExcludePatterns, startUrl) != null) {
            logger.warn(
                    "[{}] The start {} {} is in the failure URLs of the crawl configuration, which the crawl skips, so nothing is crawled"
                            + " from it. Fix the cause, then delete it in System Info > Failure URL.",
                    configName, kind, CredentialUrlUtil.removeUserInfo(startUrl));
        }
    }

    private String firstMatch(final Collection<String> patterns, final String url) {
        for (final String pattern : patterns) {
            try {
                if (Pattern.compile(pattern).matcher(url).matches()) {
                    return pattern;
                }
            } catch (final PatternSyntaxException e) {
                // the crawler skips a pattern that does not compile
            }
        }
        return null;
    }

    /**
     * Reads the included or excluded patterns of a crawl configuration: one pattern per line, blank lines
     * skipped, a line that starts with {@code #} a comment, and every other line URL-encoded unless the
     * comment {@code #DISABLE_URL_ENCODE} comes before it, in which case that one line is used as it is.
     * The configuration form validates its patterns with the same reading.
     *
     * @param text the lines of the configuration (may be null)
     * @param systemHelper the helper that encodes a pattern
     * @return the patterns to hand to the crawler
     */
    public static List<String> toFilterPatterns(final String text, final SystemHelper systemHelper) {
        final List<String> patterns = new ArrayList<>();
        if (StringUtil.isBlank(text)) {
            return patterns;
        }
        boolean encodeDisabled = false;
        for (final String raw : text.split("[\r\n]")) {
            if (StringUtil.isBlank(raw)) {
                continue;
            }
            final String line = raw.trim();
            if (line.startsWith("#")) {
                if (line.startsWith(DISABLE_URL_ENCODE)) {
                    encodeDisabled = true;
                }
                continue;
            }
            patterns.add(encodeDisabled ? line : systemHelper.encodeUrlFilter(line));
            encodeDisabled = false;
        }
        return patterns;
    }
}
