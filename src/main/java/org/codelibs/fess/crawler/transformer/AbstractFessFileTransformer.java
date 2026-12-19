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
package org.codelibs.fess.crawler.transformer;

import static org.codelibs.core.stream.StreamUtil.stream;

import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.misc.Tuple3;
import org.codelibs.fess.Constants;
import org.codelibs.fess.crawler.client.fs.FileSystemClient;
import org.codelibs.fess.crawler.client.ftp.FtpClient;
import org.codelibs.fess.crawler.client.smb.SmbClient;
import org.codelibs.fess.crawler.entity.AccessResultData;
import org.codelibs.fess.crawler.entity.ExtractData;
import org.codelibs.fess.crawler.entity.ResponseData;
import org.codelibs.fess.crawler.entity.ResultData;
import org.codelibs.fess.crawler.entity.UrlQueue;
import org.codelibs.fess.crawler.exception.CrawlerSystemException;
import org.codelibs.fess.crawler.exception.CrawlingAccessException;
import org.codelibs.fess.crawler.extractor.Extractor;
import org.codelibs.fess.crawler.extractor.impl.TikaExtractor;
import org.codelibs.fess.crawler.serializer.DataSerializer;
import org.codelibs.fess.crawler.transformer.impl.AbstractTransformer;
import org.codelibs.fess.crawler.util.CrawlingParameterUtil;
import org.codelibs.fess.crawler.util.FieldConfigs;
import org.codelibs.fess.helper.CrawlingConfigHelper;
import org.codelibs.fess.helper.CrawlingInfoHelper;
import org.codelibs.fess.helper.DocumentHelper;
import org.codelibs.fess.helper.FileTypeHelper;
import org.codelibs.fess.helper.LabelTypeHelper;
import org.codelibs.fess.helper.PathMappingHelper;
import org.codelibs.fess.helper.PermissionHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig.ConfigName;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig.Param.Config;
import org.codelibs.fess.taglib.FessFunctions;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.CredentialUrlUtil;
import org.codelibs.fess.util.DocumentUtil;

/**
 * The abstract transformer for Fess.
 */
public abstract class AbstractFessFileTransformer extends AbstractTransformer implements FessTransformer {

    /**
     * Default constructor.
     */
    public AbstractFessFileTransformer() {
    }

    private static final Logger logger = LogManager.getLogger(AbstractFessFileTransformer.class);

    private static final Pattern CACHE_WHITESPACE_PATTERN = Pattern.compile("[ \\t\\x0B\\f]+");

    private static final Pattern TRAILING_SLASHES_PATTERN = Pattern.compile("/+$");

    /** The reason that the Tika extractor gives for a suspected zip bomb. */
    protected static final String ZIP_BOMB_REASON = "reason=zipBombDetected";

    /** The extracted metadata name holding the last author of a document (Tika's Office.LAST_AUTHOR). */
    protected static final String LAST_AUTHOR_METADATA_NAME = "meta:last-author";

    private static final String HTTP_TOKEN = "[a-zA-Z0-9!#$%&'*+.^_`|~-]+";

    private static final Pattern DISPOSITION_PARAMETER = Pattern.compile(
            ";[ \\t]*(" + HTTP_TOKEN + ")[ \\t]*=[ \\t]*(?:\"([^\"\\r\\n]*)\"|(" + HTTP_TOKEN + "))[ \\t]*");

    private static final Pattern UTF8_FILENAME = Pattern.compile("(?i)UTF-8'[a-z0-9-]*'([a-z0-9!#$%&+.^_`|~-]+)");

    /** Matches a leading "botname:" of an X-Robots-Tag value. */
    private static final Pattern ROBOTS_BOT_PREFIX_PATTERN = Pattern.compile("^\\s*([a-z0-9_-]+)\\s*:");

    /** X-Robots-Tag directives that take a value after a colon; the text before the colon is not a bot name. */
    private static final Set<String> ROBOTS_VALUE_DIRECTIVES =
            Set.of("max-snippet", "max-image-preview", "max-video-preview", "unavailable_after");

    private static final Pattern SMB_SCHEME_PREFIX_PATTERN = Pattern.compile("^smb.?:/+");

    /** The content type of a response that says nothing about what the content is. */
    private static final String OCTET_STREAM_MIMETYPE = "application/octet-stream";

    /**
     * The mapping for meta content.
     */
    protected Map<String, String> metaContentMapping;

    /**
     * The Fess configuration.
     */
    protected FessConfig fessConfig;

    /**
     * The data serializer.
     */
    protected DataSerializer dataSerializer;

    /**
     * Get the extractor.
     * @param responseData The response data.
     * @return The extractor.
     */
    protected abstract Extractor getExtractor(ResponseData responseData);

    @Override
    public ResultData transform(final ResponseData responseData) {
        if (responseData == null || !responseData.hasResponseBody()) {
            final String url = responseData != null ? responseData.getUrl() : "unknown";
            throw new CrawlingAccessException("No response body for URL: " + url + ". Cannot transform empty response.");
        }

        final ResultData resultData = new ResultData();
        resultData.setTransformerName(getName());
        try {
            resultData.setRawData(generateData(responseData));
            resultData.setSerializer(dataSerializer::fromObjectToBinary);
        } catch (final Exception e) {
            // the message of a failed extraction says what failed (for example, reason=zipBombDetected): it is the first line of
            // the error log of the failure url.  The exception is still wrapped, so the error name (the class of the cause) and
            // the log level stay as they were.
            throw new CrawlingAccessException(e instanceof CrawlingAccessException ? e.getMessage() : "Could not serialize object", e);
        }
        resultData.setEncoding(fessConfig.getCrawlerCrawlingDataEncoding());

        return resultData;
    }

    /**
     * Generate the data.
     * @param responseData The response data.
     * @return The data.
     */
    protected Map<String, Object> generateData(final ResponseData responseData) {
        final CrawlingConfigHelper crawlingConfigHelper = ComponentUtil.getCrawlingConfigHelper();
        final CrawlingConfig crawlingConfig = crawlingConfigHelper.get(responseData.getSessionId());
        final Extractor extractor = getExtractor(responseData);
        final String mimeType = responseData.getMimeType();
        final StringBuilder contentMetaBuf = new StringBuilder(1000);
        final Set<String> contentMetaValues = new HashSet<>();
        final Map<String, Object> dataMap = new HashMap<>();
        final Map<String, Object> metaDataMap = new HashMap<>();
        String content;
        final String indexMimeType;
        try (final InputStream in = responseData.getResponseBody()) {
            final ExtractData extractData = getExtractData(extractor, in, createExtractParams(responseData, crawlingConfig));
            content = extractData.getContent();
            indexMimeType = getIndexMimeType(mimeType, extractData);
            if (fessConfig.isCrawlerDocumentFileIgnoreEmptyContent() && StringUtil.isBlank(content)) {
                return null;
            }
            if (getLogger().isDebugEnabled()) {
                getLogger().debug("ExtractData: {}", extractData);
            }
            // meta
            extractData.getKeySet().stream().filter(k -> extractData.getValues(k) != null).forEach(key -> {
                final String[] values = extractData.getValues(key);
                metaDataMap.put(key, values);

                // meta -> content
                if (fessConfig.isCrawlerMetadataContentIncluded(mimeType, key)) {
                    for (final String value : values) {
                        // one value is often stored under several names (e.g. dc:description and Exif IFD0:Image Description)
                        if (StringUtil.isNotBlank(value) && contentMetaValues.add(value.trim())) {
                            if (contentMetaBuf.length() > 0) {
                                contentMetaBuf.append(' ');
                            }
                            contentMetaBuf.append(value.trim());
                        }
                    }
                }

                final Tuple3<String, String, String> mapping = fessConfig.getCrawlerMetadataNameMapping(key);
                if (mapping != null) {
                    if (Constants.MAPPING_TYPE_ARRAY.equalsIgnoreCase(mapping.getValue2())) {
                        dataMap.put(mapping.getValue1(), values);
                    } else if (Constants.MAPPING_TYPE_STRING.equalsIgnoreCase(mapping.getValue2())) {
                        final String joinedValue = StringUtils.join(values, ' ');
                        dataMap.put(mapping.getValue1(), joinedValue.trim());
                    } else if (values.length == 1) {
                        try {
                            if (Constants.MAPPING_TYPE_LONG.equalsIgnoreCase(mapping.getValue2())) {
                                dataMap.put(mapping.getValue1(), Long.parseLong(values[0]));
                            } else if (Constants.MAPPING_TYPE_DOUBLE.equalsIgnoreCase(mapping.getValue2())) {
                                dataMap.put(mapping.getValue1(), Double.parseDouble(values[0]));
                            } else if (Constants.MAPPING_TYPE_DATE.equalsIgnoreCase(mapping.getValue2())
                                    || Constants.MAPPING_TYPE_PDF_DATE.equalsIgnoreCase(mapping.getValue2())) {
                                final String dateFormat;
                                if (StringUtil.isNotBlank(mapping.getValue3())) {
                                    dateFormat = mapping.getValue3();
                                } else if (Constants.MAPPING_TYPE_PDF_DATE.equalsIgnoreCase(mapping.getValue2())) {
                                    dateFormat = Constants.MAPPING_TYPE_PDF_DATE;
                                } else {
                                    dateFormat = Constants.DATE_OPTIONAL_TIME;
                                }
                                final Date dt = FessFunctions.parseDate(values[0], dateFormat);
                                if (dt != null) {
                                    dataMap.put(mapping.getValue1(), FessFunctions.formatDate(dt));
                                } else {
                                    logger.warn("Failed to parse date mapping: {}", mapping);
                                }
                            } else {
                                logger.warn("Unknown mapping type: {}={}", key, mapping);
                            }
                        } catch (final Exception e) {
                            logger.warn("Failed to parse value: {}", values[0], e);
                        }
                    }
                }

            });
        } catch (final Exception e) {
            final CrawlingAccessException rcae = new CrawlingAccessException(
                    CredentialUrlUtil.removeUserInfoInText(
                            "Could not get a text from " + responseData.getUrl() + (e.getMessage() != null ? ": " + e.getMessage() : "")),
                    e);
            rcae.setLogLevel(CrawlingAccessException.WARN);
            throw rcae;
        }
        if (content == null) {
            content = StringUtil.EMPTY;
        }
        final String contentMeta = contentMetaBuf.toString().trim();

        final CrawlingInfoHelper crawlingInfoHelper = ComponentUtil.getCrawlingInfoHelper();
        final String sessionId = crawlingInfoHelper.getCanonicalSessionId(responseData.getSessionId());
        final PathMappingHelper pathMappingHelper = ComponentUtil.getPathMappingHelper();
        final Date documentExpires = crawlingInfoHelper.getDocumentExpires(crawlingConfig);
        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
        final FileTypeHelper fileTypeHelper = ComponentUtil.getFileTypeHelper();
        final DocumentHelper documentHelper = ComponentUtil.getDocumentHelper();
        String url = responseData.getUrl();
        final String indexingTarget =
                isRobotsNoIndex(responseData, crawlingConfig.getConfigParameterMap(ConfigName.CONFIG)) ? Constants.FALSE
                        : crawlingConfig.getIndexingTarget(url);
        url = pathMappingHelper.replaceUrl(sessionId, url);

        final FieldConfigs fieldConfigs = new FieldConfigs(crawlingConfig.getConfigParameterMap(ConfigName.FIELD));

        String urlEncoding;
        final UrlQueue<?> urlQueue = CrawlingParameterUtil.getUrlQueue();
        if (urlQueue != null && urlQueue.getEncoding() != null) {
            urlEncoding = urlQueue.getEncoding();
        } else {
            urlEncoding = responseData.getCharSet();
        }

        // cid
        final String configId = crawlingConfig.getConfigId();
        if (configId != null) {
            putResultDataBody(dataMap, fessConfig.getIndexFieldConfigId(), configId);
        }
        //  expires
        if (documentExpires != null) {
            putResultDataBody(dataMap, fessConfig.getIndexFieldExpires(), documentExpires);
        }
        // segment
        putResultDataBody(dataMap, fessConfig.getIndexFieldSegment(), sessionId);
        // content
        final StringBuilder buf = new StringBuilder(content.length() + 1000);
        if (fessConfig.isCrawlerDocumentFileAppendBodyContent()) {
            buf.append(content);
        }
        if (fessConfig.isCrawlerDocumentFileAppendMetaContent()) {
            if (buf.length() > 0) {
                buf.append(' ');
            }
            buf.append(contentMeta);
        }
        final String fileName = getFileName(url, urlEncoding);
        if (StringUtil.isNotBlank(fileName) && fessConfig.isCrawlerDocumentAppendFilename()) {
            buf.append(' ').append(fileName);
        }
        final String bodyBase = buf.toString().trim();
        responseData.addMetaData(Extractor.class.getSimpleName(), extractor);
        final String body = documentHelper.getContent(crawlingConfig, responseData, bodyBase, dataMap);
        putResultDataBody(dataMap, fessConfig.getIndexFieldContent(), body);
        if ((fieldConfigs.getConfig(fessConfig.getIndexFieldCache())
                .map(org.codelibs.fess.crawler.util.FieldConfigs.Config::isCache)
                .orElse(false) || fessConfig.isCrawlerDocumentCacheEnabled()) && fessConfig.isSupportedDocumentCacheMimetypes(mimeType)) {
            if (responseData.getContentLength() > 0
                    && responseData.getContentLength() <= fessConfig.getCrawlerDocumentCacheMaxSizeAsInteger().longValue()) {

                final String cache = CACHE_WHITESPACE_PATTERN.matcher(content.trim()).replaceAll(" ");

                // text cache
                putResultDataBody(dataMap, fessConfig.getIndexFieldCache(), cache);
                putResultDataBody(dataMap, fessConfig.getIndexFieldHasCache(), Constants.TRUE);
            }
        }
        // digest
        putResultDataBody(dataMap, fessConfig.getIndexFieldDigest(),
                documentHelper.getDigest(responseData, bodyBase, dataMap, fessConfig.getCrawlerDocumentFileMaxDigestLengthAsInteger()));
        // title
        if (!hasTitle(dataMap)) {
            final String titleField = fessConfig.getIndexFieldTitle();
            dataMap.remove(titleField);
            final String dispositionFileName = getContentDispositionFileName(responseData);
            if (dispositionFileName != null) {
                putResultDataBody(dataMap, titleField, dispositionFileName);
            } else if (url.endsWith("/")) {
                if (StringUtil.isNotBlank(content)) {
                    putResultDataBody(dataMap, titleField, documentHelper.getDigest(responseData, body, dataMap,
                            fessConfig.getCrawlerDocumentFileMaxTitleLengthAsInteger()));
                } else {
                    putResultDataBody(dataMap, titleField, fessConfig.getCrawlerDocumentFileNoTitleLabel());
                }
            } else if (StringUtil.isBlank(fileName)) {
                putResultDataBody(dataMap, titleField, decodeUrlAsName(url, url.startsWith("file:")));
            } else {
                putResultDataBody(dataMap, titleField, fileName);
            }
        }
        // host
        putResultDataBody(dataMap, fessConfig.getIndexFieldHost(), getHostOnFile(url));
        // site
        putResultDataBody(dataMap, fessConfig.getIndexFieldSite(), getSiteOnFile(url, urlEncoding));
        // filename
        if (StringUtil.isNotBlank(fileName)) {
            putResultDataBody(dataMap, fessConfig.getIndexFieldFilename(), fileName);
        }
        // url
        putResultDataBody(dataMap, fessConfig.getIndexFieldUrl(), url);
        // created
        final Date now = systemHelper.getCurrentTime();
        putResultDataBody(dataMap, fessConfig.getIndexFieldCreated(), now);
        // TODO anchor
        putResultDataBody(dataMap, fessConfig.getIndexFieldAnchor(), StringUtil.EMPTY);
        // mimetype
        putResultDataBody(dataMap, fessConfig.getIndexFieldMimetype(), indexMimeType);
        if (fileTypeHelper != null) {
            // filetype
            putResultDataBody(dataMap, fessConfig.getIndexFieldFiletype(), fileTypeHelper.get(indexMimeType));
        }
        // content_length
        putResultDataBody(dataMap, fessConfig.getIndexFieldContentLength(), Long.toString(responseData.getContentLength()));
        // last_modified
        final Date lastModified = getLastModified(dataMap, responseData);
        if (lastModified != null) {
            dataMap.put(fessConfig.getIndexFieldLastModified(), lastModified); // overwrite
            // timestamp
            putResultDataBody(dataMap, fessConfig.getIndexFieldTimestamp(), lastModified);
        } else {
            // timestamp
            putResultDataBody(dataMap, fessConfig.getIndexFieldTimestamp(), now);
        }
        // etag
        final String etag = DocumentUtil.getHeaderValue(responseData, "ETag");
        if (etag != null) {
            putResultDataBody(dataMap, fessConfig.getIndexFieldEtag(), etag);
        }
        // owner and last_modifier: a value already mapped from the document metadata is kept
        final Map<String, String> configParamMap = crawlingConfig.getConfigParameterMap(ConfigName.CONFIG);
        final String owner = isConfigEnabled(configParamMap, Config.OWNER_ENABLED, fessConfig.isCrawlerDocumentFileOwnerEnabled())
                ? getOwner(responseData)
                : null;
        if (owner != null && !dataMap.containsKey(fessConfig.getIndexFieldOwner())) {
            putResultDataBody(dataMap, fessConfig.getIndexFieldOwner(), owner);
        }
        if (isConfigEnabled(configParamMap, Config.LAST_MODIFIER_ENABLED, fessConfig.isCrawlerDocumentFileLastModifierEnabled())
                && !dataMap.containsKey(fessConfig.getIndexFieldLastModifier())) {
            // the file owner is the fallback only when it may be indexed, so disabling the owner never leaks it here
            final String lastModifier = getLastModifier(metaDataMap, owner);
            if (lastModifier != null) {
                putResultDataBody(dataMap, fessConfig.getIndexFieldLastModifier(), lastModifier);
            }
        }
        // indexingTarget
        putResultDataBody(dataMap, Constants.INDEXING_TARGET, indexingTarget);
        //  boost
        putResultDataBody(dataMap, fessConfig.getIndexFieldBoost(), crawlingConfig.getDocumentBoost());
        // label: labelType
        final LabelTypeHelper labelTypeHelper = ComponentUtil.getLabelTypeHelper();
        putResultDataBody(dataMap, fessConfig.getIndexFieldLabel(), labelTypeHelper.getMatchedLabelValueSet(url));
        // role: roleType
        final List<String> roleTypeList = getRoleTypes(responseData);
        stream(crawlingConfig.getPermissions()).of(stream -> stream.forEach(p -> roleTypeList.add(p)));
        putResultDataBody(dataMap, fessConfig.getIndexFieldRole(), roleTypeList);
        // virtualHosts
        putResultDataBody(dataMap, fessConfig.getIndexFieldVirtualHost(),
                stream(crawlingConfig.getVirtualHosts()).get(stream -> stream.filter(StringUtil::isNotBlank).collect(Collectors.toList())));
        // TODO date
        // lang
        if (StringUtil.isNotBlank(fessConfig.getCrawlerDocumentFileDefaultLang())) {
            putResultDataBody(dataMap, fessConfig.getIndexFieldLang(), fessConfig.getCrawlerDocumentFileDefaultLang());
        } else {
            // The extractor metadata is appended to the body above, and language detection reads
            // only the first indexer.language.detect.length characters of the field it ends up
            // in. A short document is then classified from its producer metadata rather than
            // from its own text -- a Japanese .docx written by an English tool is reported as
            // English, and its body lands in content_en. Detecting from the extracted text alone
            // settles the language before anything else is mixed into it; LanguageHelper keeps a
            // value that is already on the document.
            final String detectedLang = ComponentUtil.getLanguageHelper().detectLanguage(content);
            if (detectedLang != null) {
                putResultDataBody(dataMap, fessConfig.getIndexFieldLang(), detectedLang);
            }
        }
        // id
        putResultDataBody(dataMap, fessConfig.getIndexFieldId(), crawlingInfoHelper.generateId(dataMap));
        // parentId
        String parentUrl = responseData.getParentUrl();
        if (StringUtil.isNotBlank(parentUrl)) {
            parentUrl = pathMappingHelper.replaceUrl(sessionId, parentUrl);
            putResultDataBody(dataMap, fessConfig.getIndexFieldUrl(), parentUrl);
            putResultDataBody(dataMap, fessConfig.getIndexFieldParentId(), crawlingInfoHelper.generateId(dataMap));
            putResultDataBody(dataMap, fessConfig.getIndexFieldUrl(), url); // set again
        }
        // thumbnail
        putResultDataBody(dataMap, fessConfig.getIndexFieldThumbnail(), responseData.getUrl());

        // from config
        final String scriptType = crawlingConfig.getScriptType();
        final Map<String, String> scriptConfigMap = crawlingConfig.getConfigParameterMap(ConfigName.SCRIPT);
        final Map<String, String> metaConfigMap = crawlingConfig.getConfigParameterMap(ConfigName.META);
        for (final Map.Entry<String, String> entry : metaConfigMap.entrySet()) {
            final String key = entry.getKey();
            final String[] values = entry.getValue().split(",");
            for (final String value : values) {
                putResultDataWithTemplate(dataMap, key, metaDataMap.get(value), scriptConfigMap.get(key), scriptType);
            }
        }
        final Map<String, String> valueConfigMap = crawlingConfig.getConfigParameterMap(ConfigName.VALUE);
        for (final Map.Entry<String, String> entry : valueConfigMap.entrySet()) {
            final String key = entry.getKey();
            putResultDataWithTemplate(dataMap, key, entry.getValue(), scriptConfigMap.get(key), scriptType);
        }

        return processFieldConfigs(dataMap, fieldConfigs);
    }

    /**
     * Get the last modified date.
     * @param dataMap The data map.
     * @param responseData The response data.
     * @return The last modified date.
     */
    protected Date getLastModified(final Map<String, Object> dataMap, final ResponseData responseData) {
        final Object lastModifiedObj = dataMap.get(fessConfig.getIndexFieldLastModified());
        if (lastModifiedObj instanceof Date) {
            return (Date) lastModifiedObj;
        }
        if (lastModifiedObj instanceof String) {
            final Date lastModified = FessFunctions.parseDate(lastModifiedObj.toString());
            if (lastModified != null) {
                return lastModified;
            }
        } else if (lastModifiedObj instanceof final String[] lastModifieds && lastModifieds.length > 0) {
            final Date lastModified = FessFunctions.parseDate(lastModifieds[0]);
            if (lastModified != null) {
                return lastModified;
            }
        }

        return responseData.getLastModified();
    }

    /**
     * Check whether a feature is enabled, preferring the crawl config parameter over the default.
     * @param configParamMap The config.* parameters of the crawl config (may be null).
     * @param key The parameter key without the config. prefix.
     * @param defaultValue The value used when the parameter is not set.
     * @return true if the feature is enabled.
     */
    protected boolean isConfigEnabled(final Map<String, String> configParamMap, final String key, final boolean defaultValue) {
        if (configParamMap != null) {
            final String value = configParamMap.get(key);
            if (StringUtil.isNotBlank(value)) {
                return Boolean.parseBoolean(value.trim());
            }
        }
        return defaultValue;
    }

    /**
     * Check whether the response carries an X-Robots-Tag HTTP header with a noindex (or none) directive.
     * The value is a list of directives separated by commas or, as for the robots meta tag of an HTML page,
     * by whitespace. A directive that takes a value after a colon is compared as a whole, so
     * {@code max-image-preview:none} is not a noindex. Each line of a repeated header is checked on its own,
     * and a line that starts with the name of a crawler ({@code googlebot: noindex}) is a rule for that crawler
     * and is ignored.
     * A document that is not HTML has no meta tag, so the header is its only way to ask not to be indexed.
     * The document is still stored as an access result, with indexing disabled.
     * @param responseData The response data.
     * @param configParamMap The config.* parameters of the crawl config (may be null).
     * @return true if the document must not be indexed.
     */
    protected boolean isRobotsNoIndex(final ResponseData responseData, final Map<String, String> configParamMap) {
        if (isConfigEnabled(configParamMap, Config.IGNORE_ROBOTS_TAGS, fessConfig.isCrawlerIgnoreRobotsTags())) {
            return false;
        }
        // each line of a repeated header is a rule of its own: "googlebot: noindex" does not cover the next line
        for (final String value : DocumentUtil.getHeaderValues(responseData, "X-Robots-Tag")) {
            if (hasNoIndexDirective(value)) {
                logger.info("HEADER(robots=noindex): {}", CredentialUrlUtil.removeUserInfo(responseData.getUrl()));
                return true;
            }
        }
        return false;
    }

    /**
     * Check whether a line of an X-Robots-Tag header asks every crawler not to index the document.
     * @param value The value of one X-Robots-Tag header line.
     * @return true if the line has a noindex (or none) directive and does not name a crawler.
     */
    public static boolean hasNoIndexDirective(final String value) {
        final String directives = value.toLowerCase(Locale.ROOT);
        final Matcher botPrefix = ROBOTS_BOT_PREFIX_PATTERN.matcher(directives);
        if (botPrefix.find() && !ROBOTS_VALUE_DIRECTIVES.contains(botPrefix.group(1))) {
            // "googlebot: noindex" is a rule for another crawler
            return false;
        }
        for (final String entry : directives.split(",")) {
            final String directive = entry.trim();
            // "max-image-preview:none" is one directive; "noindex nofollow" is accepted as two
            for (final String name : directive.contains(":") ? new String[] { directive } : directive.split("\\s+")) {
                if ("noindex".equals(name) || "none".equals(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Get the owner of the crawled file from the metadata set by the SMB, file system and FTP clients.
     * @param responseData The response data.
     * @return The account name of the owner, or null if it is not available.
     */
    protected String getOwner(final ResponseData responseData) {
        final Map<String, Object> metaDataMap = responseData.getMetaDataMap();
        if (metaDataMap == null) {
            return null;
        }
        Object value = metaDataMap.get(SmbClient.SMB_OWNER_ATTRIBUTES);
        if (value == null) {
            value = metaDataMap.get(org.codelibs.fess.crawler.client.smb1.SmbClient.SMB_OWNER_ATTRIBUTES);
        }
        if (value instanceof final String[] ownerAttributes) {
            // { account name, domain name }
            return ownerAttributes.length > 0 ? normalizeOwner(ownerAttributes[0]) : null;
        }
        value = metaDataMap.get(FileSystemClient.FS_FILE_USER);
        if (value == null) {
            value = metaDataMap.get(FtpClient.FTP_FILE_USER);
        }
        return value != null ? normalizeOwner(value.toString()) : null;
    }

    /**
     * Normalize an owner name to its account name, removing a "DOMAIN\" prefix.
     * @param owner The owner name.
     * @return The account name, or null if it is blank.
     */
    protected String normalizeOwner(final String owner) {
        if (StringUtil.isBlank(owner)) {
            return null;
        }
        String name = owner.trim();
        final int pos = name.lastIndexOf('\\');
        if (pos >= 0) {
            name = name.substring(pos + 1).trim();
        }
        return StringUtil.isNotBlank(name) ? name : null;
    }

    /**
     * Get the last modifier from the extracted document metadata, falling back to the owner.
     * @param metaDataMap The extracted metadata.
     * @param owner The owner of the file (may be null).
     * @return The last modifier, or null if it is not available.
     */
    protected String getLastModifier(final Map<String, Object> metaDataMap, final String owner) {
        if (metaDataMap.get(LAST_AUTHOR_METADATA_NAME) instanceof final String[] values) {
            for (final String value : values) {
                if (StringUtil.isNotBlank(value)) {
                    return value.trim();
                }
            }
        }
        return owner;
    }

    private String getContentDispositionFileName(final ResponseData responseData) {
        final String url = responseData.getUrl();
        if (!url.regionMatches(true, 0, "http://", 0, 7) && !url.regionMatches(true, 0, "https://", 0, 8)) {
            return null;
        }
        final String header = DocumentUtil.getHeaderValue(responseData, "Content-Disposition");
        if (StringUtil.isBlank(header)) {
            return null;
        }
        int offset = header.indexOf(';');
        if (offset < 0 || !header.substring(0, offset).strip().matches(HTTP_TOKEN)) {
            return null;
        }
        String fileName = null;
        String extendedFileName = null;
        final Matcher parameter = DISPOSITION_PARAMETER.matcher(header);
        while (offset < header.length()) {
            if (!parameter.region(offset, header.length()).lookingAt()) {
                return null;
            }
            offset = parameter.end();
            final String name = parameter.group(1);
            final String token = parameter.group(3);
            if ("filename".equalsIgnoreCase(name)) {
                fileName = safeBaseName(token != null ? token : parameter.group(2));
            } else if ("filename*".equalsIgnoreCase(name) && token != null) {
                final Matcher encoded = UTF8_FILENAME.matcher(token);
                if (encoded.matches()) {
                    try {
                        // A literal plus in an extended parameter is not a form-encoded space.
                        extendedFileName = safeBaseName(URLDecoder.decode(encoded.group(1).replace("+", "%2B"), StandardCharsets.UTF_8));
                    } catch (final IllegalArgumentException e) {
                        // Keep the ordinary filename when a percent escape is malformed.
                    }
                }
            }
        }
        return extendedFileName != null ? extendedFileName : fileName;
    }

    private String safeBaseName(final String value) {
        if (value.indexOf('\uFFFD') >= 0 || value.chars().anyMatch(Character::isISOControl)) {
            return null;
        }
        final String name = value.substring(Math.max(value.lastIndexOf('/'), value.lastIndexOf('\\')) + 1).strip();
        return name.isEmpty() || ".".equals(name) || "..".equals(name) ? null : name;
    }

    /**
     * Check if the data map has a title.
     * @param dataMap The data map.
     * @return true if the data map has a title.
     */
    protected boolean hasTitle(final Map<String, Object> dataMap) {
        final Object titleObj = dataMap.get(fessConfig.getIndexFieldTitle());
        if (titleObj != null) {
            if (titleObj instanceof String[]) {
                return stream((String[]) titleObj).get(stream -> stream.anyMatch(StringUtil::isNotBlank));
            }
            return StringUtil.isNotBlank(titleObj.toString());
        }
        return false;
    }

    /**
     * Create the parameters for extraction.
     * @param responseData The response data.
     * @param crawlingConfig The crawling configuration.
     * @return The parameters for extraction.
     */
    protected Map<String, String> createExtractParams(final ResponseData responseData, final CrawlingConfig crawlingConfig) {
        final Map<String, String> configParam = crawlingConfig.getConfigParameterMap(ConfigName.CONFIG);
        final Map<String, String> params = new HashMap<>(configParam);
        params.put(ExtractData.RESOURCE_NAME_KEY, getResourceName(responseData));
        params.put(ExtractData.CONTENT_TYPE, responseData.getMimeType());
        params.put(ExtractData.CONTENT_ENCODING, responseData.getCharSet());
        params.put(ExtractData.URL, responseData.getUrl());
        final String keepOriginalBody = configParam.get(Config.KEEP_ORIGINAL_BODY);
        if (StringUtil.isNotBlank(keepOriginalBody)) {
            params.put(TikaExtractor.NORMALIZE_TEXT, Constants.TRUE.equalsIgnoreCase(keepOriginalBody) ? Constants.FALSE : Constants.TRUE);
        }
        return params;
    }

    /**
     * Get the MIME type to index. A response typed as application/octet-stream does not say what the content is, so the
     * type that the extractor detected is indexed instead. Any other type of the response is indexed as it is.
     * @param mimeType The MIME type of the response.
     * @param extractData The extracted data.
     * @return The MIME type to index.
     */
    protected String getIndexMimeType(final String mimeType, final ExtractData extractData) {
        if (!OCTET_STREAM_MIMETYPE.equalsIgnoreCase(mimeType)) {
            return mimeType;
        }
        final String[] values = extractData.getValues(ExtractData.CONTENT_TYPE);
        if (values == null || values.length == 0) {
            return mimeType;
        }
        // parameters such as charset are not part of the indexed type
        final String detectedType = StringUtils.substringBefore(values[0], ";").trim();
        return detectedType.isEmpty() ? mimeType : detectedType;
    }

    /**
     * Get the extracted data.
     * @param extractor The extractor.
     * @param in The input stream.
     * @param params The parameters.
     * @return The extracted data.
     */
    protected ExtractData getExtractData(final Extractor extractor, final InputStream in, final Map<String, String> params) {
        try {
            return extractor.getText(in, params);
        } catch (final RuntimeException e) {
            // A suspected zip bomb has a setting of its own: unless it is ignored too, the exception is
            // rethrown, so the caller turns it into a CrawlingAccessException and the crawler records
            // the url as a failure url and does not index the document.
            if (!fessConfig.isCrawlerIgnoreContentException() || !fessConfig.isCrawlerIgnoreZipBombException() && isZipBomb(e)) {
                throw e;
            }
            // The document is still indexed, with no text at all, and nothing downstream says
            // so: the crawl is not failed, so no failure url is recorded either. A document that
            // exceeds the maximum content length ends here too, which is the common case. This
            // is the only place the loss can be reported, so it is reported at a level an
            // operator watching the crawler log will see.
            // A broken or encrypted document is expected among crawled files: the message names the
            // reason, and the stack trace is written at debug level only.
            final String url = CredentialUrlUtil.removeUserInfo(params.get(ExtractData.URL));
            logger.warn("Could not extract a text, indexing the document without content: url={}, extractor={}, reason={}", url,
                    extractor.getClass().getSimpleName(), getExtractionFailureReason(e));
            if (logger.isDebugEnabled()) {
                logger.debug("Could not extract a text: url={}", url, e);
            }
        }
        return new ExtractData();
    }

    /**
     * Describes why a text could not be extracted: the message of the exception and, if it has causes, the
     * root cause, on a single line and without the user name and password of any url they quote. An exception
     * without a message is described by its class name.
     *
     * @param e the exception thrown by the extractor
     * @return the reason
     */
    protected String getExtractionFailureReason(final Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        final String message = e.getMessage() != null ? e.getMessage() : e.getClass().getName();
        final String reason = root == e ? message : message + " (" + root + ")";
        // the messages of parser errors can span several lines
        return CredentialUrlUtil.removeUserInfoInText(reason.replaceAll("\\R+", " "));
    }

    /**
     * Checks whether the exception, or one of its causes, reports that the extractor suspected a zip bomb.
     * @param e The exception thrown by the extractor.
     * @return {@code true} if a zip bomb was suspected.
     */
    protected boolean isZipBomb(final Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t.getMessage() != null && t.getMessage().contains(ZIP_BOMB_REASON)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Get the resource name.
     * @param responseData The response data.
     * @return The resource name.
     */
    protected String getResourceName(final ResponseData responseData) {
        String name = responseData.getUrl();
        final String enc = responseData.getCharSet();

        if (name == null || enc == null) {
            return null;
        }

        name = TRAILING_SLASHES_PATTERN.matcher(name).replaceAll(StringUtil.EMPTY);
        final int idx = name.lastIndexOf('/');
        if (idx >= 0) {
            name = name.substring(idx + 1);
        }
        try {
            return URLDecoder.decode(name, enc);
        } catch (final Exception e) {
            return name;
        }
    }

    /**
     * Get the role types.
     * @param responseData The response data.
     * @return The role types.
     */
    protected List<String> getRoleTypes(final ResponseData responseData) {
        final List<String> roleTypeList = new ArrayList<>();
        final PermissionHelper permissionHelper = ComponentUtil.getPermissionHelper();

        roleTypeList.addAll(permissionHelper.getSmbRoleTypeList(responseData));
        roleTypeList.addAll(permissionHelper.getFileRoleTypeList(responseData));
        roleTypeList.addAll(permissionHelper.getFtpRoleTypeList(responseData));

        return roleTypeList;
    }

    /**
     * Get the site on file.
     * @param url The URL.
     * @param encoding The encoding.
     * @return The site on file.
     */
    protected String getSiteOnFile(final String url, final String encoding) {
        if (StringUtil.isBlank(url)) {
            return StringUtil.EMPTY; // empty
        }

        if (url.startsWith("file:////")) {
            final String value = decodeUrlAsName(url.substring(9), true);
            return abbreviateSite("\\\\" + value.replace('/', '\\'));
        }
        if (url.startsWith("file:")) {
            final String value = decodeUrlAsName(url.substring(5), true);
            if (value.length() > 2 && value.charAt(2) == ':') {
                // Windows
                return abbreviateSite(value.substring(1).replace('/', '\\'));
            }
            // Unix
            return abbreviateSite(value);
        }
        if (url.startsWith("smb:") || url.startsWith("smb1:")) {
            final String value = SMB_SCHEME_PREFIX_PATTERN.matcher(url).replaceFirst(StringUtil.EMPTY);
            return abbreviateSite("\\\\" + value.replace('/', '\\'));
        }

        return getSite(url, encoding);
    }

    @Override
    public Object getData(final AccessResultData<?> accessResultData) {
        final byte[] data = accessResultData.getData();
        if (data != null) {
            try {
                return dataSerializer.fromBinaryToObject(data);
            } catch (final Exception e) {
                throw new CrawlerSystemException("Could not create an instanced from bytes.", e);
            }
        }
        return new HashMap<String, Object>();
    }

    /**
     * Add the meta content mapping.
     * @param metaname The meta name.
     * @param dynamicField The dynamic field.
     */
    public void addMetaContentMapping(final String metaname, final String dynamicField) {
        if (metaContentMapping == null) {
            metaContentMapping = new HashMap<>();
        }
        metaContentMapping.put(metaname, dynamicField);
    }

}
