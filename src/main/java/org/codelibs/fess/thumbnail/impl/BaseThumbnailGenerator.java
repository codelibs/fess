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

import static org.codelibs.core.stream.StreamUtil.stream;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.misc.Tuple3;
import org.codelibs.fess.Constants;
import org.codelibs.fess.crawler.builder.RequestDataBuilder;
import org.codelibs.fess.crawler.client.CrawlerClient;
import org.codelibs.fess.crawler.client.CrawlerClientFactory;
import org.codelibs.fess.crawler.client.http.HcHttpClient;
import org.codelibs.fess.crawler.entity.ResponseData;
import org.codelibs.fess.crawler.exception.CrawlingAccessException;
import org.codelibs.fess.exception.ThumbnailGenerationException;
import org.codelibs.fess.helper.CrawlingConfigHelper;
import org.codelibs.fess.helper.IndexingHelper;
import org.codelibs.fess.helper.PathMappingHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.opensearch.config.exbhv.PathMappingBhv;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig.ConfigName;
import org.codelibs.fess.opensearch.config.exentity.DataConfig;
import org.codelibs.fess.opensearch.config.exentity.FileConfig;
import org.codelibs.fess.opensearch.config.exentity.PathMapping;
import org.codelibs.fess.opensearch.config.exentity.WebConfig;
import org.codelibs.fess.thumbnail.ThumbnailGenerator;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.CredentialUrlUtil;
import org.codelibs.fess.util.DocumentUtil;

/**
 * Abstract base class for thumbnail generators.
 * Provides common functionality for thumbnail generation implementations.
 */
public abstract class BaseThumbnailGenerator implements ThumbnailGenerator {
    private static final Logger logger = LogManager.getLogger(BaseThumbnailGenerator.class);

    private static final Pattern SCHEME_AND_AUTHORITY = Pattern.compile("([A-Za-z][A-Za-z0-9+.\\-]*):(?://([^/?#]*))?");

    private static final Pattern UNCLEAR_HTTP_AUTHORITY = Pattern.compile("[\\\\\\s\\p{Cntrl}]|@.*@");

    private static final Pattern UNC_FILE_URL = Pattern.compile("(?i)file:/{4,}([^/?#]+)");

    /** Map of conditions for thumbnail generation. */
    protected final Map<String, String> conditionMap = new HashMap<>();

    /** Length for directory name generation. */
    protected int directoryNameLength = 5;

    /** List of generator names. */
    protected List<String> generatorList;

    /** Map of file paths for thumbnail generation. */
    protected Map<String, String> filePathMap = new HashMap<>();

    /** The name of this thumbnail generator. */
    protected String name;

    /** Maximum number of redirects to follow. */
    protected int maxRedirectCount = 10;

    /** Availability status of this generator. */
    protected Boolean available = null;

    /**
     * Registers this thumbnail generator with the thumbnail manager.
     */
    public void register() {
        ComponentUtil.getThumbnailManager().add(this);
    }

    /**
     * Default constructor for BaseThumbnailGenerator.
     */
    public BaseThumbnailGenerator() {
        // Default constructor
    }

    /**
     * Adds a condition for thumbnail generation.
     * @param key The condition key.
     * @param regex The regex pattern for the condition.
     */
    public void addCondition(final String key, final String regex) {
        final String value = conditionMap.get(key);
        if (StringUtil.isBlank(value)) {
            conditionMap.put(key, regex);
        } else {
            conditionMap.put(key, value + "|" + regex);
        }
    }

    @Override
    public boolean isTarget(final Map<String, Object> docMap) {
        final String thumbnailFieldName = ComponentUtil.getFessConfig().getIndexFieldThumbnail();
        if (logger.isDebugEnabled()) {
            final Object thumbnail = docMap.get(thumbnailFieldName);
            logger.debug("[{}] thumbnail: {}", name, thumbnail instanceof final String s ? CredentialUrlUtil.removeUserInfo(s) : thumbnail);
        }
        if (!docMap.containsKey(thumbnailFieldName)) {
            return false;
        }
        for (final Map.Entry<String, String> entry : conditionMap.entrySet()) {
            if (docMap.get(entry.getKey()) instanceof final String value && value.matches(entry.getValue())) {
                if (logger.isDebugEnabled()) {
                    logger.debug("[{}] match {}:{}", entry.getKey(), name, value);
                }
                return true;
            }
        }
        return false;
    }

    /**
     * Builds the directories a {@code ${path}} generator command is looked for in.
     * <p>
     * The bin directory of this installation comes first: the packages put the generator scripts
     * next to the startup script, and the ZIP -- which is unpacked anywhere and started with
     * {@code bin/fess} -- has no other way of being found. {@code /usr/share/fess/bin} keeps the
     * RPM and DEB layout working when {@code fess.home} is not set, and {@code PATH} is searched
     * last so a generator installed system-wide is still picked up.
     * </p>
     *
     * @return the directories to search, in order
     */
    protected List<String> getSearchPathList() {
        final List<String> pathList = new ArrayList<>();
        final String fessHome = System.getProperty(Constants.FESS_HOME);
        if (StringUtil.isNotBlank(fessHome)) {
            pathList.add(new File(fessHome, "bin").getAbsolutePath());
        }
        pathList.add("/usr/share/fess/bin");
        String path = System.getenv("PATH");
        if (path == null) {
            path = System.getenv("Path");
        }
        if (path == null) {
            path = System.getenv("path");
        }
        if (path != null) {
            stream(path.split(File.pathSeparator)).of(stream -> stream.map(String::trim).forEach(pathList::add));
        }
        return pathList;
    }

    /**
     * Returns the file name suffixes appended to a {@code ${path}} generator command when it is looked for.
     * <p>
     * Windows cannot start the shell script {@code generate-thumbnail}, so its batch file counterpart
     * {@code generate-thumbnail.bat} is looked for instead, and the shell script is not used there.
     * </p>
     *
     * @return the suffixes to try, in order
     */
    protected List<String> getCommandSuffixList() {
        if (isWindows()) {
            return List.of(".bat", ".cmd", ".exe");
        }
        return List.of("");
    }

    /**
     * Checks whether this process runs on Windows.
     *
     * @return true if the operating system is Windows
     */
    protected boolean isWindows() {
        return System.getProperty("os.name", StringUtil.EMPTY).toLowerCase(Locale.ROOT).startsWith("windows");
    }

    @Override
    public boolean isAvailable() {
        if (available != null) {
            return available;
        }
        if (generatorList != null && !generatorList.isEmpty()) {
            final List<String> pathList = getSearchPathList();
            if (logger.isDebugEnabled()) {
                logger.debug("search paths: {}", pathList);
            }
            available = generatorList.stream().map(s -> {
                if (s.startsWith("${path}")) {
                    final List<String> suffixList = getCommandSuffixList();
                    for (final String p : pathList) {
                        for (final String suffix : suffixList) {
                            final File f = new File(s.replace("${path}", p) + suffix);
                            if (f.isFile()) {
                                final String filePath = f.getAbsolutePath();
                                filePathMap.put(s, filePath);
                                if (logger.isDebugEnabled()) {
                                    logger.debug("generator path: {}", filePath);
                                }
                                return filePath;
                            }
                        }
                    }
                }
                if (logger.isDebugEnabled()) {
                    logger.debug("generator path: {}", s);
                }
                return s;
            }).allMatch(s -> {
                final boolean found = new File(s).isFile();
                if (found && logger.isDebugEnabled()) {
                    logger.debug("Generator command found: {}", s);
                }
                return found;
            });
        } else {
            available = true;
        }
        return available;
    }

    @Override
    public Tuple3<String, String, String> createTask(final String path, final Map<String, Object> docMap) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final String thumbnailId = DocumentUtil.getValue(docMap, fessConfig.getIndexFieldId(), String.class);
        final Tuple3<String, String, String> task = new Tuple3<>(getName(), thumbnailId, path);
        if (logger.isDebugEnabled()) {
            logger.debug("Create thumbnail task: {}", task);
        }
        return task;
    }

    /**
     * Sets the directory name length for thumbnail storage.
     * @param directoryNameLength The directory name length.
     */
    public void setDirectoryNameLength(final int directoryNameLength) {
        this.directoryNameLength = directoryNameLength;
    }

    /**
     * Expands a file path using the file path mapping.
     * @param value The original path value.
     * @return The expanded path or the original value if no mapping exists.
     */
    protected String expandPath(final String value) {
        if (value != null && filePathMap.containsKey(value)) {
            return filePathMap.get(value);
        }
        return value;
    }

    /**
     * Updates the thumbnail field in the search index.
     * @param thumbnailId The thumbnail ID.
     * @param value The thumbnail value to update.
     */
    protected void updateThumbnailField(final String thumbnailId, final String value) {
        // TODO bulk
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        try {
            ComponentUtil.getIndexingHelper()
                    .updateDocument(ComponentUtil.getSearchEngineClient(), thumbnailId, fessConfig.getIndexFieldThumbnail(), value);
        } catch (final Exception e) {
            logger.warn("Failed to update thumbnail field at {}", thumbnailId, e);
        }
    }

    /**
     * Processes thumbnail generation with a consumer function.
     * @param id The document ID.
     * @param consumer The consumer function to process thumbnail and config ID.
     * @return True if processing was successful, false otherwise.
     */
    protected boolean process(final String id, final BiPredicate<String, String> consumer) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final SearchEngineClient searchEngineClient = ComponentUtil.getSearchEngineClient();
        final IndexingHelper indexingHelper = ComponentUtil.getIndexingHelper();
        try {
            final Map<String, Object> doc = indexingHelper.getDocument(searchEngineClient, id,
                    new String[] { fessConfig.getIndexFieldThumbnail(), fessConfig.getIndexFieldConfigId() });
            if (doc == null) {
                throw new ThumbnailGenerationException("Document is not found: " + id);
            }
            final String url = DocumentUtil.getValue(doc, fessConfig.getIndexFieldThumbnail(), String.class);
            if (StringUtil.isBlank(url)) {
                throw new ThumbnailGenerationException("Invalid thumbnail: " + url);
            }
            final String configId = DocumentUtil.getValue(doc, fessConfig.getIndexFieldConfigId(), String.class);
            if (configId == null || configId.length() < 2) {
                throw new ThumbnailGenerationException("Invalid configId: " + configId);
            }
            return consumer.test(configId, url);
        } catch (final ThumbnailGenerationException e) {
            if (e.getCause() == null) {
                logger.debug(e.getMessage());
            } else {
                logger.warn("Failed to process thumbnail: id={}", id, e);
            }
        } catch (final Exception e) {
            logger.warn("Failed to process thumbnail: id={}", id, e);
        }
        return false;
    }

    /**
     * Processes thumbnail generation with a response data consumer.
     * @param id The document ID.
     * @param consumer The consumer function to process response data.
     * @return True if processing was successful, false otherwise.
     */
    protected boolean process(final String id, final Predicate<ResponseData> consumer) {
        return process(id, (configId, url) -> {
            final CrawlingConfigHelper crawlingConfigHelper = ComponentUtil.getCrawlingConfigHelper();
            final CrawlingConfig config = crawlingConfigHelper.getCrawlingConfig(configId);
            if (config == null) {
                throw new ThumbnailGenerationException("No CrawlingConfig: " + configId);
            }

            if (logger.isInfoEnabled()) {
                logger.info("Generating Thumbnail: {}", CredentialUrlUtil.removeUserInfo(url));
            }

            final CrawlerClientFactory crawlerClientFactory =
                    config.initializeClientFactory(() -> ComponentUtil.getComponent(CrawlerClientFactory.class));
            final CrawlerClient client = crawlerClientFactory.getClient(url);
            if (client == null) {
                throw new ThumbnailGenerationException("No CrawlerClient: " + configId + ", url: " + CredentialUrlUtil.removeUserInfo(url));
            }
            final List<String> documentHostUrls = getDocumentHostUrls(id, config, url);
            String u = url;
            for (int i = 0; i < maxRedirectCount; i++) {
                // checked for every redirect as well, so that the next location cannot take the credentials along
                final String target = u;
                final boolean documentHost = documentHostUrls.stream().anyMatch(baseUrl -> isSameHost(baseUrl, target));
                if (!documentHost && !(ComponentUtil.getFessConfig().isThumbnailFetchOtherHostEnabled() && isHttpUrl(u))) {
                    logger.info("Skipped a thumbnail on a host other than the one of its document: id={}, url={}", id,
                            CredentialUrlUtil.removeUserInfo(u));
                    // it would be skipped again, so the document is not to be queued on every view
                    updateThumbnailField(id, StringUtil.EMPTY);
                    throw new ThumbnailGenerationException("Not fetched from another host: " + CredentialUrlUtil.removeUserInfo(u));
                }
                try (final CrawlerClientFactory otherHostFactory = documentHost ? null : createOtherHostClientFactory(config);
                        final ResponseData responseData = (documentHost ? client : otherHostFactory.getClient(u))
                                .execute(RequestDataBuilder.newRequestData().get().url(u).build())) {
                    if (StringUtil.isNotBlank(responseData.getRedirectLocation())) {
                        u = responseData.getRedirectLocation();
                        continue;
                    }
                    if (StringUtil.isBlank(responseData.getUrl())) {
                        throw new ThumbnailGenerationException("Failed to process a thumbnail content: "
                                + CredentialUrlUtil.removeUserInfo(url) + " (Response URL is empty)");
                    }
                    return consumer.test(responseData);
                } catch (final CrawlingAccessException e) {
                    if (logger.isDebugEnabled()) {
                        throw new ThumbnailGenerationException(
                                "Failed to process a thumbnail content: " + CredentialUrlUtil.removeUserInfo(url), e);
                    }
                    throw new ThumbnailGenerationException(e.getMessage());
                } catch (final Exception e) {
                    throw new ThumbnailGenerationException(
                            "Failed to process a thumbnail content: " + CredentialUrlUtil.removeUserInfo(url), e);
                }
            }
            throw new ThumbnailGenerationException(
                    "Failed to process a thumbnail content: " + CredentialUrlUtil.removeUserInfo(url) + " (Redirect Loop)");
        });
    }

    /**
     * Returns the URLs whose hosts count as the one of a document: its thumbnail may be fetched from them
     * with the client of the crawl configuration, which sends the request headers and credentials
     * configured there. The URLs of the crawl configuration count as well as the one of the document,
     * because a path mapping can rewrite the document URL while the thumbnail keeps the crawled one.
     *
     * @param id The document ID.
     * @param config The crawl configuration of the document.
     * @param thumbnailUrl The thumbnail URL of the document.
     * @return The URLs of the crawl configuration and of the document.
     */
    protected List<String> getDocumentHostUrls(final String id, final CrawlingConfig config, final String thumbnailUrl) {
        final List<String> urls = new ArrayList<>();
        final String configUrls;
        if (config instanceof final WebConfig webConfig) {
            configUrls = webConfig.getUrls();
        } else if (config instanceof final FileConfig fileConfig) {
            configUrls = fileConfig.getPaths();
        } else {
            configUrls = null;
        }
        if (configUrls != null) {
            configUrls.lines().map(String::trim).forEach(urls::add);
        }
        final String urlField = ComponentUtil.getFessConfig().getIndexFieldUrl();
        final Map<String, Object> doc =
                ComponentUtil.getIndexingHelper().getDocument(ComponentUtil.getSearchEngineClient(), id, new String[] { urlField });
        if (doc != null) {
            final String documentUrl = DocumentUtil.getValue(doc, urlField, String.class);
            urls.add(documentUrl);
            // A data store has no URL of its own in its configuration. A file it lists keeps the crawled URL
            // as the thumbnail, which is the document itself when a path mapping turns it into the document URL.
            if (config instanceof DataConfig && documentUrl != null && !isSameHost(documentUrl, thumbnailUrl)
                    && documentUrl.equals(replaceByCrawlPathMappings(thumbnailUrl))) {
                urls.add(thumbnailUrl);
            }
        }
        return urls;
    }

    private String replaceByCrawlPathMappings(final String url) {
        // an instance of its own: the map of the shared one is not made for the threads of this process
        final PathMappingHelper pathMappingHelper = new PathMappingHelper();
        final String key = "thumbnail";
        pathMappingHelper.setPathMappingList(key, loadCrawlPathMappings());
        return pathMappingHelper.replaceUrl(key, url);
    }

    /**
     * Loads the path mappings that the crawler applies to document URLs.
     *
     * @return The path mappings.
     */
    protected List<PathMapping> loadCrawlPathMappings() {
        return ComponentUtil.getComponent(PathMappingBhv.class).selectList(cb -> {
            cb.query().addOrderBy_SortOrder_Asc();
            cb.query().setProcessType_InScope(List.of(Constants.PROCESS_TYPE_CRAWLING, Constants.PROCESS_TYPE_BOTH));
            cb.fetchFirst(ComponentUtil.getFessConfig().getPagePathMappingMaxFetchSizeAsInteger());
        });
    }

    /**
     * Checks whether two URLs have the same scheme and authority. A URL over https is also on the host of
     * one over http, but not the other way round.
     *
     * @param baseUrl The URL to compare with.
     * @param url The URL to check.
     * @return True if the URL is on the host of the base URL.
     */
    static boolean isSameHost(final String baseUrl, final String url) {
        final String[] base = toSchemeAndAuthority(baseUrl);
        final String[] target = toSchemeAndAuthority(url);
        if (base == null || target == null || !base[1].equals(target[1])) {
            return false;
        }
        return base[0].equals(target[0]) || "http".equals(base[0]) && "https".equals(target[0]);
    }

    private static String[] toSchemeAndAuthority(final String url) {
        if (url == null) {
            return null;
        }
        final Matcher matcher = SCHEME_AND_AUTHORITY.matcher(url);
        if (!matcher.lookingAt()) {
            return null;
        }
        final String scheme = matcher.group(1).toLowerCase(Locale.ROOT);
        String authority = matcher.group(2) != null ? matcher.group(2) : StringUtil.EMPTY;
        if (("http".equals(scheme) || "https".equals(scheme)) && UNCLEAR_HTTP_AUTHORITY.matcher(authority).find()) {
            // which host such a URL names depends on the parser
            return null;
        }
        if ("file".equals(scheme)) {
            // file:////server/share names a server although its authority is empty
            final Matcher uncMatcher = UNC_FILE_URL.matcher(url);
            if (uncMatcher.lookingAt()) {
                authority = "//" + uncMatcher.group(1);
            }
        }
        authority = authority.substring(authority.lastIndexOf('@') + 1).toLowerCase(Locale.ROOT);
        final String defaultPort = "http".equals(scheme) ? ":80" : "https".equals(scheme) ? ":443" : null;
        if (defaultPort != null && authority.endsWith(defaultPort)) {
            authority = authority.substring(0, authority.length() - defaultPort.length());
        }
        return new String[] { scheme, authority };
    }

    private static boolean isHttpUrl(final String url) {
        final String[] values = toSchemeAndAuthority(url);
        return values != null && ("http".equals(values[0]) || "https".equals(values[0]));
    }

    /**
     * Creates the clients that fetch a thumbnail from a host other than the one of its document.
     *
     * @param config The crawl configuration of the document.
     * @return A client factory without the request headers, authentication and cookies of the crawl configuration.
     */
    protected CrawlerClientFactory createOtherHostClientFactory(final CrawlingConfig config) {
        final CrawlerClientFactory factory = ComponentUtil.getComponent(CrawlerClientFactory.class);
        factory.setInitParameterMap(getOtherHostClientParameters(config));
        return factory;
    }

    /**
     * Returns the parameters of the clients for another host: only the user agent, the robots.txt setting
     * and the proxy are taken over.
     *
     * @param config The crawl configuration of the document.
     * @return The client parameters.
     */
    protected Map<String, Object> getOtherHostClientParameters(final CrawlingConfig config) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final Map<String, String> clientConfigMap = config.getConfigParameterMap(ConfigName.CLIENT);
        final Map<String, Object> paramMap = new HashMap<>();
        paramMap.put(CrawlingConfig.Param.Client.USER_AGENT, fessConfig.getUserAgentName());
        final String robotsTxtEnabled = clientConfigMap.get(CrawlingConfig.Param.Client.ROBOTS_TXT_ENABLED);
        paramMap.put(CrawlingConfig.Param.Client.ROBOTS_TXT_ENABLED,
                robotsTxtEnabled != null ? robotsTxtEnabled : !fessConfig.isCrawlerIgnoreRobotsTxt());
        final String proxyHost = clientConfigMap.get(CrawlingConfig.Param.Client.PROXY_HOST);
        final String proxyPort = clientConfigMap.get(CrawlingConfig.Param.Client.PROXY_PORT);
        if (StringUtil.isNotBlank(proxyHost) && StringUtil.isNotBlank(proxyPort)) {
            paramMap.put(CrawlingConfig.Param.Client.PROXY_HOST, proxyHost);
            paramMap.put(CrawlingConfig.Param.Client.PROXY_PORT, proxyPort);
            final String proxyUsername = clientConfigMap.get(CrawlingConfig.Param.Client.PROXY_USERNAME);
            final String proxyPassword = clientConfigMap.get(CrawlingConfig.Param.Client.PROXY_PASSWORD);
            if (proxyUsername != null && proxyPassword != null) {
                paramMap.put(HcHttpClient.PROXY_CREDENTIALS_PROPERTY, CrawlingConfig.createProxyCredentials(proxyUsername, proxyPassword));
            }
        } else {
            config.initializeDefaultHttpProxy(paramMap);
        }
        return paramMap;
    }

    /**
     * Sets the list of generator names.
     * @param generatorList The list of generator names.
     */
    public void setGeneratorList(final List<String> generatorList) {
        this.generatorList = generatorList;
    }

    @Override
    public String getName() {
        return name;
    }

    /**
     * Sets the name of this thumbnail generator.
     * @param name The generator name.
     */
    public void setName(final String name) {
        this.name = name;
    }

    /**
     * Sets the maximum number of redirects to follow.
     * @param maxRedirectCount The maximum redirect count.
     */
    public void setMaxRedirectCount(final int maxRedirectCount) {
        this.maxRedirectCount = maxRedirectCount;
    }

}