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
package org.codelibs.fess.app.web.admin.backup;

import static org.codelibs.core.stream.StreamUtil.stream;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.apache.commons.text.StringEscapeUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.exception.IORuntimeException;
import org.codelibs.core.io.CopyUtil;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.misc.DynamicProperties;
import org.codelibs.core.misc.Pair;
import org.codelibs.curl.CurlResponse;
import org.codelibs.fess.Constants;
import org.codelibs.fess.annotation.Secured;
import org.codelibs.fess.app.web.base.FessAdminAction;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.config.exbhv.FileConfigBhv;
import org.codelibs.fess.opensearch.config.exbhv.LabelTypeBhv;
import org.codelibs.fess.opensearch.config.exbhv.WebConfigBhv;
import org.codelibs.fess.opensearch.log.exbhv.ChatLogBhv;
import org.codelibs.fess.opensearch.log.exbhv.ClickLogBhv;
import org.codelibs.fess.opensearch.log.exbhv.FavoriteLogBhv;
import org.codelibs.fess.opensearch.log.exbhv.SearchLogBhv;
import org.codelibs.fess.opensearch.log.exbhv.UserInfoBhv;
import org.codelibs.fess.opensearch.log.exentity.ChatLog;
import org.codelibs.fess.opensearch.log.exentity.ClickLog;
import org.codelibs.fess.opensearch.log.exentity.FavoriteLog;
import org.codelibs.fess.opensearch.log.exentity.SearchLog;
import org.codelibs.fess.opensearch.log.exentity.UserInfo;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.GsaConfigParser;
import org.codelibs.fess.util.ParameterUtil;
import org.codelibs.fess.util.RenderDataUtil;
import org.codelibs.fess.util.ResourceUtil;
import org.codelibs.fess.util.SearchEngineUtil;
import org.codelibs.fesen.opensearch.action.get.GetRequest;
import org.codelibs.fesen.opensearch.action.get.GetResponse;
import org.dbflute.bhv.readable.EntityRowHandler;
import org.lastaflute.core.magic.async.AsyncManager;
import org.lastaflute.web.Execute;
import org.lastaflute.web.response.ActionResponse;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.response.StreamResponse;
import org.lastaflute.web.ruts.process.ActionRuntime;
import org.xml.sax.InputSource;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import jakarta.annotation.Resource;

/**
 * Admin action for Backup management.
 *
 */
public class AdminBackupAction extends FessAdminAction {

    /**
     * Default constructor.
     */
    public AdminBackupAction() {
    }

    /**
     * The role for this action.
     */
    public static final String ROLE = "admin-backup";

    private static final Logger logger = LogManager.getLogger(AdminBackupAction.class);

    /**
     * The ndjson extension.
     */
    public static final String NDJSON_EXTENTION = ".ndjson";

    private static final DateTimeFormatter ISO_8601_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS");

    /**
     * The configuration indices, without their prefix, whose documents hold a password in the field
     * of the same name. The services store it encrypted, and so does the export.
     */
    private static final List<String> PASSWORD_INDICES = List.of("web_authentication", "file_authentication");

    /**
     * The index of the HTTP session store, without its prefix. Its documents are the login state of
     * the users, which a bearer of the session id can use, so no export carries them.
     */
    private static final String SESSION_INDEX = "session";

    /**
     * The backup items that a user with only the view role may download: the index definitions and
     * the log exports. Every other item holds credentials, so it needs the backup role itself:
     * system.properties carries the client secrets and keys of the SSO and storage settings in plain
     * text, the configuration bulk files carry the access tokens, and the user bulk file carries the
     * password hashes. An index that is added to {@code index.backup.targets} needs the backup role
     * as well.
     */
    private static final Set<String> VIEWABLE_ITEMS =
            Set.of("fess.json", "doc.json", "chat_log" + NDJSON_EXTENTION, "click_log" + NDJSON_EXTENTION,
                    "favorite_log" + NDJSON_EXTENTION, "search_log" + NDJSON_EXTENTION, "user_info" + NDJSON_EXTENTION);

    @Resource
    private AsyncManager asyncManager;

    @Resource
    private WebConfigBhv webConfigBhv;

    @Resource
    private FileConfigBhv fileConfigBhv;

    @Resource
    private LabelTypeBhv labelTypeBhv;

    @Override
    protected void setupHtmlData(final ActionRuntime runtime) {
        super.setupHtmlData(runtime);
        runtime.registerData("helpLink", systemHelper.getHelpLink(fessConfig.getOnlineHelpNameBackup()));
    }

    @Override
    protected String getActionRole() {
        return ROLE;
    }

    /**
     * Show the index page.
     * @return The HTML response.
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public HtmlResponse index() {
        saveToken();
        return asListHtml();
    }

    /**
     * Upload a file.
     * @param form The upload form.
     * @return The HTML response.
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse upload(final UploadForm form) {
        validate(form, messages -> {}, this::asListHtml);
        verifyToken(this::asListHtml);
        final String fileName = form.bulkFile.getFileName();

        if (logger.isDebugEnabled()) {
            logger.debug("Backup file upload initiated: fileName={}", fileName);
        }

        final File tempFile = ComponentUtil.getSystemHelper().createTempFile("fess_restore_", ".tmp");
        try (final InputStream in = form.bulkFile.getInputStream(); final OutputStream out = new FileOutputStream(tempFile)) {
            CopyUtil.copy(in, out);
            asyncImport(fileName, tempFile);

            if (logger.isInfoEnabled()) {
                logger.info("Backup file uploaded successfully and queued for import: fileName={}, tempFile={}", fileName,
                        tempFile.getAbsolutePath());
            }
        } catch (final IOException e) {
            logger.warn("Failed to upload backup file: fileName={}, error={}", fileName, e.getMessage(), e);
            if (tempFile.exists() && !tempFile.delete()) {
                logger.warn("Failed to delete temporary file: {}", tempFile.getAbsolutePath());
            }
            throwValidationError(messages -> messages.addErrorsFileIsNotSupported(GLOBAL, fileName), this::asListHtml);
        }
        saveInfo(messages -> messages.addSuccessBulkProcessStarted(GLOBAL));
        return redirect(getClass()); // no-op
    }

    /**
     * Import the file asynchronously.
     * @param fileName The file name.
     * @param tempFile The temporary file.
     */
    protected void asyncImport(final String fileName, final File tempFile) {
        final int fileType;
        if (fileName.startsWith("system") && fileName.endsWith(".properties")) {
            fileType = 1;
        } else if (fileName.startsWith("gsa") && fileName.endsWith(".xml")) {
            fileType = 2;
        } else if (fileName.endsWith(".bulk")) {
            fileType = 3;
        } else if (fileName.startsWith("fess") && fileName.endsWith(".json")) {
            fileType = 4;
        } else if (fileName.startsWith("doc") && fileName.endsWith(".json")) {
            fileType = 5;
        } else {
            throwValidationError(messages -> messages.addErrorsFileIsNotSupported(GLOBAL, fileName), this::asListHtml);
            return;
        }

        asyncManager.async(() -> {
            switch (fileType) {
            case 1:
                importSystemProperties(fileName, tempFile);
                break;
            case 2:
                importGsaXml(fileName, tempFile);
                break;
            case 3:
                importBulk(fileName, tempFile);
                break;
            case 4:
                importFessJson(fileName, tempFile);
                break;
            case 5:
                importDocJson(fileName, tempFile);
                break;
            default:
                break;
            }
        });
    }

    private void importBulk(final String fileName, final File tempFile) {
        if (logger.isDebugEnabled()) {
            logger.debug("Bulk data import started: fileName={}", fileName);
        }

        final ObjectMapper mapper = new ObjectMapper();
        final AtomicBoolean resetJobs = new AtomicBoolean(false);
        final File bulkFile = ComponentUtil.getSystemHelper().createTempFile("fess_restore_", ".bulk");
        try {
            final int imported = writeNewerThanStored(mapper, tempFile, bulkFile, resetJobs, fileName);
            // lines that are not counted, such as those of a broken file, are posted too, so that they are reported
            if (bulkFile.length() == 0) {
                if (logger.isInfoEnabled()) {
                    logger.info("Bulk data import skipped, nothing is newer than the stored data: fileName={}", fileName);
                }
                return;
            }
            try (CurlResponse response = ComponentUtil.getCurlHelper().post("/_bulk").onConnect((req, con) -> {
                con.setDoOutput(true);
                try (final InputStream in = new FileInputStream(bulkFile); final OutputStream out = con.getOutputStream()) {
                    CopyUtil.copy(in, out);
                } catch (IOException e) {
                    throw new IORuntimeException(e);
                }
            }).execute()) {
                final String content = response.getContentAsString();
                if (logger.isDebugEnabled()) {
                    logger.debug("Bulk Response:\n{}", content);
                }
                // the reason of an error can quote field values, such as a password hash, so the response is only logged at DEBUG
                if (response.getHttpStatusCode() != 200) {
                    logger.warn("Failed to import bulk file, nothing was restored: fileName={}, status={}, type={}", fileName,
                            response.getHttpStatusCode(), getBulkErrorType(mapper, content));
                    return;
                }
                final List<Map<?, ?>> failures = getFailedBulkItems(mapper, content);
                systemHelper.reloadConfiguration(resetJobs.get());

                if (!failures.isEmpty()) {
                    final Map<?, ?> first = failures.get(0);
                    logger.warn("Failed to restore some documents of a bulk file: fileName={}, failed={}, _index={}, _id={}, type={}",
                            fileName, failures.size(), first.get("_index"), first.get("_id"), getErrorType(first.get("error")));
                } else if (logger.isInfoEnabled()) {
                    logger.info("Bulk data import completed successfully: fileName={}, documents={}, resetJobs={}", fileName, imported,
                            resetJobs.get());
                }
            }
        } catch (final Exception e) {
            logger.warn("Failed to import bulk file: fileName={}, error={}", fileName, e.getMessage(), e);
        } finally {
            deleteTempFile(bulkFile);
            deleteTempFile(tempFile);
        }
    }

    /**
     * Returns the items of a _bulk response that failed. The engine answers 200 even if every item failed.
     */
    private List<Map<?, ?>> getFailedBulkItems(final ObjectMapper mapper, final String content) {
        final Map<String, Object> result = mapper.readValue(content, new TypeReference<Map<String, Object>>() {
        });
        if (!Boolean.TRUE.equals(result.get("errors"))) {
            return Collections.emptyList();
        }
        return ((List<?>) result.get("items")).stream()
                .flatMap(item -> ((Map<?, ?>) item).values().stream())
                .<Map<?, ?>> map(item -> (Map<?, ?>) item)
                .filter(item -> item.get("error") != null)
                .collect(Collectors.toList());
    }

    private Object getBulkErrorType(final ObjectMapper mapper, final String content) {
        try {
            return getErrorType(mapper.readValue(content, new TypeReference<Map<String, Object>>() {
            }).get("error"));
        } catch (final Exception e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Failed to parse the bulk response.", e);
            }
            return null;
        }
    }

    private Object getErrorType(final Object error) {
        return error instanceof final Map<?, ?> map ? map.get("type") : null;
    }

    /**
     * Copies the bulk actions of a backup file to the file to post. A document that carries an
     * updatedTime is copied only when the stored document is missing, has no updatedTime, or is
     * older; so restoring a backup does not roll back what was changed after it was taken, and
     * the jobs a release ships (updatedTime 0) are not replaced by an older release's copy.
     *
     * @param mapper The JSON mapper.
     * @param src The backup file.
     * @param dst The file to write.
     * @param resetJobs Set when a scheduled job is copied.
     * @param fileName The name of the uploaded file, for the log.
     * @return The number of documents copied.
     * @throws IOException If the files cannot be accessed.
     */
    protected int writeNewerThanStored(final ObjectMapper mapper, final File src, final File dst, final AtomicBoolean resetJobs,
            final String fileName) throws IOException {
        int count = 0;
        Map<String, Map<String, String>> pending = null;
        try (final BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(src), Constants.CHARSET_UTF_8));
                final BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(dst), Constants.CHARSET_UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (StringUtil.isBlank(line)) {
                    continue;
                }
                if (pending != null) {
                    final Map<String, String> indexObj = pending.get("index");
                    pending = null;
                    final String index = indexObj.get("_index");
                    final String id = indexObj.get("_id");
                    if (isNewerThanStored(mapper, index, id, line)) {
                        bw.write(mapper.writeValueAsString(Map.of("index", indexObj)));
                        bw.write("\n");
                        bw.write(line);
                        bw.write("\n");
                        count++;
                        if (index.endsWith("scheduled_job")) {
                            resetJobs.set(true);
                        }
                    } else if (logger.isInfoEnabled()) {
                        logger.info("Skipped a document that is not newer than the stored one: index={}, id={}", index, id);
                    }
                    continue;
                }
                final Map<String, Map<String, String>> dataObj;
                if (line.contains("\"_index\"") || line.contains("\"_type\"")) {
                    dataObj = parseObject(mapper, line);
                } else {
                    dataObj = null;
                }
                final Map<String, String> indexObj = dataObj != null ? dataObj.get("index") : null;
                if (indexObj == null) {
                    bw.write(line);
                    bw.write("\n");
                    continue;
                }
                indexObj.remove("_type");
                final String index = indexObj.get("_index");
                if (index != null && index.startsWith(".fess")) {
                    indexObj.put("_index", index.substring(1));
                }
                if (indexObj.get("_index") == null || indexObj.get("_id") == null) {
                    bw.write(mapper.writeValueAsString(dataObj));
                    bw.write("\n");
                } else {
                    pending = dataObj;
                }
            }
        }
        if (pending != null) {
            final Map<String, String> indexObj = pending.get("index");
            logger.warn(
                    "Ignored the last action of a bulk file, which has no document line. The file may be incomplete: fileName={}, index={}, id={}",
                    fileName, indexObj.get("_index"), indexObj.get("_id"));
        }
        return count;
    }

    private boolean isNewerThanStored(final ObjectMapper mapper, final String index, final String id, final String source) {
        if (!source.contains("\"updatedTime\"")) {
            return true;
        }
        try {
            final Object backup = mapper.readValue(source, new TypeReference<Map<String, Object>>() {
            }).get("updatedTime");
            if (!(backup instanceof Number)) {
                return true;
            }
            final Long stored = getStoredUpdatedTime(index, id);
            return stored == null || ((Number) backup).longValue() > stored;
        } catch (final Exception e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Failed to compare updatedTime: index={}, id={}", index, id, e);
            }
            return true;
        }
    }

    /**
     * Get the updatedTime of a stored document.
     *
     * @param index The index name.
     * @param id The document ID.
     * @return The updatedTime, or null if the document or its updatedTime does not exist.
     */
    protected Long getStoredUpdatedTime(final String index, final String id) {
        final GetResponse response = ComponentUtil.getSearchEngineClient().get(new GetRequest(index, id)).actionGet();
        if (!response.isExists()) {
            return null;
        }
        final Object updatedTime = response.getSourceAsMap().get("updatedTime");
        return updatedTime instanceof Number ? ((Number) updatedTime).longValue() : null;
    }

    private void importGsaXml(final String fileName, final File tempFile) {
        if (logger.isDebugEnabled()) {
            logger.debug("GSA XML import started: fileName={}", fileName);
        }

        final GsaConfigParser configParser = ComponentUtil.getComponent(GsaConfigParser.class);
        try (final InputStream in = new FileInputStream(tempFile)) {
            configParser.parse(new InputSource(in));
        } catch (final IOException e) {
            logger.warn("Failed to read GSA XML file: fileName={}, error={}", fileName, e.getMessage(), e);
            deleteTempFile(tempFile);
            return;
        }

        try {
            configParser.getWebConfig().ifPresent(c -> webConfigBhv.insert(c));
            configParser.getFileConfig().ifPresent(c -> fileConfigBhv.insert(c));
            labelTypeBhv.batchInsert(Arrays.stream(configParser.getLabelTypes()).collect(Collectors.toList()));

            if (logger.isInfoEnabled()) {
                logger.info("GSA XML import completed successfully: fileName={}", fileName);
            }
        } catch (final Exception e) {
            logger.warn("Failed to insert GSA XML data into database: fileName={}, error={}", fileName, e.getMessage(), e);
        } finally {
            deleteTempFile(tempFile);
        }
    }

    private void importSystemProperties(final String fileName, final File tempFile) {
        if (logger.isDebugEnabled()) {
            logger.debug("System properties import started: fileName={}", fileName);
        }

        try (final InputStream in = new FileInputStream(tempFile)) {
            final DynamicProperties systemProperties = ComponentUtil.getSystemProperties();
            systemProperties.load(in);
            // load() only replaces the values in memory, so they are lost on restart unless the file is written
            systemProperties.store();

            if (logger.isInfoEnabled()) {
                logger.info("System properties import completed successfully: fileName={}", fileName);
            }
        } catch (final Exception e) {
            logger.warn("Failed to import system.properties file: fileName={}, error={}", fileName, e.getMessage(), e);
        } finally {
            deleteTempFile(tempFile);
        }
    }

    private void importFessJson(final String fileName, final File tempFile) {
        if (logger.isDebugEnabled()) {
            logger.debug("Fess JSON import started: fileName={}", fileName);
        }

        final Path target = getFessJsonPath();
        try (final InputStream in = new FileInputStream(tempFile); final OutputStream out = Files.newOutputStream(target)) {
            CopyUtil.copy(in, out);

            if (logger.isInfoEnabled()) {
                logger.info("Fess JSON import completed successfully: fileName={}, target={}", fileName, target);
            }
        } catch (final IOException e) {
            logger.warn("Failed to import fess.json file: fileName={}, target={}, error={}", fileName, target, e.getMessage(), e);
        } finally {
            deleteTempFile(tempFile);
        }
    }

    private void importDocJson(final String fileName, final File tempFile) {
        if (logger.isDebugEnabled()) {
            logger.debug("Doc JSON import started: fileName={}", fileName);
        }

        final Path target = getDocJsonPath();
        try (final InputStream in = new FileInputStream(tempFile); final OutputStream out = Files.newOutputStream(target)) {
            CopyUtil.copy(in, out);

            if (logger.isInfoEnabled()) {
                logger.info("Doc JSON import completed successfully: fileName={}, target={}", fileName, target);
            }
        } catch (final IOException e) {
            logger.warn("Failed to import doc.json file: fileName={}, target={}, error={}", fileName, target, e.getMessage(), e);
        } finally {
            deleteTempFile(tempFile);
        }
    }

    private Map<String, Map<String, String>> parseObject(final ObjectMapper mapper, final String line) {
        try {
            return mapper.readValue(line, new TypeReference<Map<String, Map<String, String>>>() {
            });
        } catch (final Exception e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Failed to parse {}", line, e);
            }
            return null;
        }
    }

    /**
     * Download a file.
     * @param id The ID of the file.
     * @return The action response.
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public ActionResponse download(final String id) {
        if (logger.isDebugEnabled()) {
            logger.debug("Backup download requested: id={}", id);
        }

        if (!isDownloadable(id)) {
            activityHelper.accessDenied(getUserBean(), requestManager.getRequestPath());
            return redirectToRoot();
        }

        if (stream(fessConfig.getIndexBackupAllTargets()).get(stream -> stream.anyMatch(s -> s.equals(id)))) {
            if ("system.properties".equals(id)) {
                return asStream(id).contentTypeOctetStream().stream(out -> {
                    try (final ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                        ComponentUtil.getSystemProperties().store(baos, id);
                        try (final InputStream in = new ByteArrayInputStream(baos.toByteArray())) {
                            out.write(in);
                        }
                    }
                });
            }
            if (id.endsWith(NDJSON_EXTENTION)) {
                final String name = id.substring(0, id.length() - NDJSON_EXTENTION.length());
                assertBackupIndexReadable(fessConfig.getIndexLogIndex() + "." + name);
                switch (name) {
                case "search_log":
                    return writeNdjsonResponse(id, getSearchLogNdjsonWriteCall());
                case "user_info":
                    return writeNdjsonResponse(id, getUserInfoNdjsonWriteCall());
                case "click_log":
                    return writeNdjsonResponse(id, getClickLogNdjsonWriteCall());
                case "favorite_log":
                    return writeNdjsonResponse(id, getFavoriteLogNdjsonWriteCall());
                case "chat_log":
                    return writeNdjsonResponse(id, getChatLogNdjsonWriteCall());
                case null:
                default:
                    break;
                }
            } else if ("fess.json".equals(id)) {
                return asStream(id).contentTypeOctetStream().stream(out -> {
                    final Path fessJsonPath = getFessJsonPath();
                    try (final InputStream in = Files.newInputStream(fessJsonPath)) {
                        out.write(in);
                    }
                });
            } else if ("doc.json".equals(id)) {
                return asStream(id).contentTypeOctetStream().stream(out -> {
                    final Path fessJsonPath = getDocJsonPath();
                    try (final InputStream in = Files.newInputStream(fessJsonPath)) {
                        out.write(in);
                    }
                });
            } else {
                String index;
                final String filename;
                if (id.endsWith(".bulk")) {
                    index = id.substring(0, id.length() - 5);
                    filename = id;
                } else {
                    index = id;
                    filename = id + ".bulk";
                }
                final String alias = resolveBackupIndex(index);
                assertBackupIndexReadable(alias);
                return asStream(filename).contentTypeOctetStream().stream(out -> {
                    try (final BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(out.stream(), Constants.CHARSET_UTF_8))) {
                        SearchEngineUtil.scroll(alias, hit -> {
                            if (isSessionIndex(hit.getIndex())) {
                                return true;
                            }
                            try {
                                writer.write("{\"index\":{\"_index\":\"" + hit.getIndex() + "\",\"_id\":\""
                                        + StringEscapeUtils.escapeJson(hit.getId()) + "\"}}\n");
                                writer.write(encryptPassword(hit.getIndex(), hit.getSourceAsString()));
                                writer.write("\n");
                            } catch (final IOException e) {
                                throw new IORuntimeException(e);
                            }
                            return true;
                        });
                        writer.flush();
                    } catch (final RuntimeException e) {
                        // The response is committed by now, so the client keeps the truncated file.
                        // Leaving a trace is all that is left to do.
                        logger.warn("Failed to write the backup of {}.", alias, e);
                        throw e;
                    }
                });
            }
        }
        throwValidationError(messages -> messages.addErrorsCouldNotFindBackupIndex(GLOBAL), this::asListHtml);
        return redirect(getClass()); // no-op
    }

    /**
     * Resolves the index or alias to read for a bulk backup item. The ids name the configuration and
     * user indices with their default names, whatever names are configured.
     *
     * @param index The ID of the backup item without its {@code .bulk} suffix.
     * @return The configured name, or the given one if it is not a configuration or user item.
     */
    public static String resolveBackupIndex(final String index) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        if ("fess_config".equals(index)) {
            return fessConfig.getIndexConfigIndex();
        }
        if ("fess_user".equals(index)) {
            return fessConfig.getIndexUserIndex();
        }
        if ("fess_basic_config".equals(index) && !"fess_config".equals(fessConfig.getIndexConfigIndex())) {
            return "basic_" + fessConfig.getIndexConfigIndex();
        }
        return index;
    }

    /**
     * Tells whether a backup item holds no credential, so that a user with only the view role may
     * download it.
     *
     * @param id The ID of the backup item.
     * @return true for the index definitions and the log exports.
     */
    public static boolean isViewableItem(final String id) {
        return id != null && VIEWABLE_ITEMS.contains(id);
    }

    /**
     * Tells whether the current user may download a backup item: any item with the backup role, and
     * only the items of {@link #isViewableItem(String)} with the view role.
     *
     * @param id The ID of the backup item.
     * @return true if the current user may download it.
     */
    protected boolean isDownloadable(final String id) {
        return isViewableItem(id) || isEditable();
    }

    /**
     * Tells whether an index is the HTTP session store, or a copy of it that a rebuild left behind.
     * The store is defined without an alias, but an index that Fess 15.10 created carries the
     * {@code fess_config} alias, so the export of that alias would otherwise write its sessions into the
     * backup file.
     *
     * @param index The index name of the document.
     * @return true for a session index.
     */
    public static boolean isSessionIndex(final String index) {
        if (index == null) {
            return false;
        }
        // index.config.index may contain dots, so the store is also looked up by its configured name
        final String sessionIndex = ComponentUtil.getFessConfig().getIndexConfigIndex() + "." + SESSION_INDEX;
        if (index.equals(sessionIndex) || index.startsWith(sessionIndex + ".")) {
            return true;
        }
        final String[] parts = index.split("\\.");
        return parts.length > 1 && SESSION_INDEX.equals(parts[1]);
    }

    /**
     * Encrypts the password of a web or file authentication for a backup file. The services store the
     * password in the {@code {cipher}} form, so the export carries it as stored; a document saved before
     * that, which still holds the plain text, would otherwise put the password in the file in the clear.
     * An empty password and one that already has the prefix are left as they are, and so is every
     * document of another index. The restore stores the text of the file as it is.
     *
     * @param index The index name of the document.
     * @param source The source of the document.
     * @return The source to write to the backup file.
     */
    public static String encryptPassword(final String index, final String source) {
        if (index == null || source == null || !PASSWORD_INDICES.contains(index.substring(index.lastIndexOf('.') + 1))
                || !source.contains("\"password\"")) {
            return source;
        }
        final ObjectMapper mapper = new ObjectMapper();
        final Map<String, Object> doc = mapper.readValue(source, new TypeReference<Map<String, Object>>() {
        });
        if (!(doc.get("password") instanceof final String password) || password.isEmpty() || password.startsWith(Constants.CIPHER_PREFIX)) {
            return source;
        }
        doc.put("password", ParameterUtil.encryptCredential(password));
        return mapper.writeValueAsString(doc);
    }

    /**
     * Walks one page of the backup target so that an unreadable index fails the request itself.
     *
     * <p>A closed index is routine: reindexing from the maintenance screen closes one, so does a
     * rolling restart, and a malformed Kuromoji entry leaves one behind. Closing a single member of
     * an alias makes the point in time fail, and the walk that discovers that runs inside the
     * stream callback, after the framework has committed 200 and the Content-Disposition header.
     * The browser then saves a named attachment holding nothing, and neither the client nor the log
     * says anything went wrong. Probing here costs one page and moves the failure to a point where
     * the request can still carry it.</p>
     *
     * @param index The index or alias to be written as a bulk file.
     */
    public static void assertBackupIndexReadable(final String index) {
        try {
            SearchEngineUtil.scroll(index, hit -> false);
        } catch (final RuntimeException e) {
            logger.warn("Failed to read the backup index {}.", index, e);
            throw e;
        }
    }

    /**
     * Get the path of the document mapping file.
     * @return The path of doc.json.
     */
    public static Path getDocJsonPath() {
        return getDocJsonPath(ResourceUtil.getClassesPath());
    }

    static Path getDocJsonPath(final Path classesDir) {
        return resolveIndexConfigPath(classesDir, ComponentUtil.getFessConfig().getFesenResourceType(), "fess", "doc.json");
    }

    /**
     * Get the path of the index mapping file.
     * @return The path of fess.json.
     */
    public static Path getFessJsonPath() {
        return getFessJsonPath(ResourceUtil.getClassesPath());
    }

    static Path getFessJsonPath(final Path classesDir) {
        return resolveIndexConfigPath(classesDir, ComponentUtil.getFessConfig().getFesenResourceType(), "fess.json");
    }

    /**
     * Resolves an index definition file the way the search engine client reads it: from the
     * {@code fess_indices/_<type>} directory of the search engine type when the file exists there
     * (the plugin-less types keep theirs in {@code _vanilla}), otherwise from {@code fess_indices}.
     *
     * @param classesDir The directory of the application classes.
     * @param resourceType The resource type of the search engine type.
     * @param names The path components of the file under the index definition directory.
     * @return The path of the index definition file in use.
     */
    protected static Path resolveIndexConfigPath(final Path classesDir, final String resourceType, final String... names) {
        final Path indicesDir = classesDir.resolve("fess_indices");
        final Path typedFile = Paths.get(indicesDir.resolve("_" + resourceType).toString(), names);
        return Files.exists(typedFile) ? typedFile : Paths.get(indicesDir.toString(), names);
    }

    private StreamResponse writeNdjsonResponse(final String id, final Consumer<Writer> writeCall) {
        return asStream(id)//
                .header("Pragma", "no-cache")//
                .header("Cache-Control", "no-cache")//
                .header("Expires", "Thu, 01 Dec 1994 16:00:00 GMT")//
                .header("Content-Type", "application/x-ndjson")//
                .stream(out -> {
                    try (final Writer writer = new BufferedWriter(new OutputStreamWriter(out.stream(), Constants.CHARSET_UTF_8))) {
                        writeCall.accept(writer);
                        writer.flush();
                    } catch (final Exception e) {
                        logger.warn("Failed to write {} to response.", id, e);
                    }
                });
    }

    private static StringBuilder appendJson(final String field, final Object value, final StringBuilder buf) {
        buf.append('"').append(StringEscapeUtils.escapeJson(field)).append('"').append(':');
        if (value == null) {
            buf.append("null");
        } else if (value instanceof LocalDateTime) {
            final String format =
                    ((LocalDateTime) value).atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneId.of("UTC")).format(ISO_8601_FORMATTER);
            buf.append('"').append(StringEscapeUtils.escapeJson(format)).append('"');
        } else if (value instanceof String[]) {
            final String json = Arrays.stream((String[]) value)
                    .map(s -> "\"" + StringEscapeUtils.escapeJson(s) + "\"")
                    .collect(Collectors.joining(","));
            buf.append('[').append(json).append(']');
        } else if (value instanceof List) {
            final String json = ((List<?>) value).stream()
                    .map(s -> "\"" + StringEscapeUtils.escapeJson(s.toString()) + "\"")
                    .collect(Collectors.joining(","));
            buf.append('[').append(json).append(']');
        } else if (value instanceof Map) {
            buf.append('{');
            final String json = ((Map<?, ?>) value).entrySet().stream().map(e -> {
                final StringBuilder tempBuf = new StringBuilder();
                appendJson(e.getKey().toString(), e.getValue(), tempBuf);
                return tempBuf.toString();
            }).collect(Collectors.joining(","));
            buf.append(json);
            buf.append('}');
        } else if (value instanceof Long || value instanceof Integer) {
            buf.append(((Number) value).longValue());
        } else if (value instanceof Number) {
            buf.append(((Number) value).doubleValue());
        } else {
            buf.append('"').append(StringEscapeUtils.escapeJson(value.toString())).append('"');
        }
        return buf;
    }

    /**
     * Get the write call for search log ndjson.
     * @return The write call.
     */
    public static Consumer<Writer> getSearchLogNdjsonWriteCall() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
        final long timeout = fessConfig.getIndexBackupLogLoadTimeoutAsInteger().longValue();
        return writer -> {
            final SearchLogBhv bhv = ComponentUtil.getComponent(SearchLogBhv.class);
            bhv.selectCursor(cb -> {
                cb.query().matchAll();
                cb.query().addOrderBy_RequestedAt_Asc();
            }, new LogEntityRowHandler<SearchLog>("search_log") {
                @Override
                public void handle(final SearchLog entity) {
                    final StringBuilder buf = new StringBuilder();
                    buf.append('{');
                    appendJson("id", entity.getId(), buf).append(',');
                    appendJson("query-id", entity.getQueryId(), buf).append(',');
                    appendJson("user-info-id", entity.getUserInfoId(), buf).append(',');
                    appendJson("user-session-id", entity.getUserSessionId(), buf).append(',');
                    appendJson("user", entity.getUser(), buf).append(',');
                    appendJson("search-word", entity.getSearchWord(), buf).append(',');
                    appendJson("hit-count", entity.getHitCount(), buf).append(',');
                    appendJson("query-page-size", entity.getQueryPageSize(), buf).append(',');
                    appendJson("query-offset", entity.getQueryOffset(), buf).append(',');
                    appendJson("referer", entity.getReferer(), buf).append(',');
                    appendJson("languages", entity.getLanguages(), buf).append(',');
                    appendJson("roles", entity.getRoles(), buf).append(',');
                    appendJson("user-agent", entity.getUserAgent(), buf).append(',');
                    appendJson("client-ip", entity.getClientIp(), buf).append(',');
                    appendJson("access-type", entity.getAccessType(), buf).append(',');
                    appendJson("query-time", entity.getQueryTime(), buf).append(',');
                    appendJson("response-time", entity.getResponseTime(), buf).append(',');
                    appendJson("requested-at", entity.getRequestedAt(), buf).append(',');
                    final Map<String, List<String>> searchFieldMap = entity.getSearchFieldLogList()
                            .stream()
                            .collect(Collectors.groupingBy(Pair::getFirst, Collectors.mapping(Pair::getSecond, Collectors.toList())));
                    appendJson("search-field", searchFieldMap, buf).append(',');
                    final Map<String, List<String>> requestHeaderMap = entity.getRequestHeaderList()
                            .stream()
                            .collect(Collectors.groupingBy(Pair::getFirst, Collectors.mapping(Pair::getSecond, Collectors.toList())));
                    appendJson("headers", requestHeaderMap, buf);
                    buf.append('}');
                    buf.append('\n');
                    try {
                        writer.write(buf.toString());
                    } catch (final IOException e) {
                        throw new IORuntimeException(e);
                    }
                    checkLoad(systemHelper, timeout);
                }
            });
        };
    }

    /**
     * Get the write call for user info ndjson.
     * @return The write call.
     */
    public static Consumer<Writer> getUserInfoNdjsonWriteCall() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
        final long timeout = fessConfig.getIndexBackupLogLoadTimeoutAsInteger().longValue();
        return writer -> {
            final UserInfoBhv bhv = ComponentUtil.getComponent(UserInfoBhv.class);
            bhv.selectCursor(cb -> {
                cb.query().matchAll();
                cb.query().addOrderBy_CreatedAt_Asc();
            }, new LogEntityRowHandler<UserInfo>("user_info") {
                @Override
                public void handle(final UserInfo entity) {
                    final StringBuilder buf = new StringBuilder();
                    buf.append('{');
                    appendJson("id", entity.getId(), buf).append(',');
                    appendJson("created-at", entity.getCreatedAt(), buf).append(',');
                    appendJson("updated-at", entity.getUpdatedAt(), buf);
                    buf.append('}');
                    buf.append('\n');
                    try {
                        writer.write(buf.toString());
                    } catch (final IOException e) {
                        throw new IORuntimeException(e);
                    }
                    checkLoad(systemHelper, timeout);
                }
            });
        };
    }

    /**
     * Get the write call for favorite log ndjson.
     * @return The write call.
     */
    public static Consumer<Writer> getFavoriteLogNdjsonWriteCall() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
        final long timeout = fessConfig.getIndexBackupLogLoadTimeoutAsInteger().longValue();
        return writer -> {
            final FavoriteLogBhv bhv = ComponentUtil.getComponent(FavoriteLogBhv.class);
            bhv.selectCursor(cb -> {
                cb.query().matchAll();
                cb.query().addOrderBy_CreatedAt_Asc();
            }, new LogEntityRowHandler<FavoriteLog>("favorite_log") {
                @Override
                public void handle(final FavoriteLog entity) {
                    final StringBuilder buf = new StringBuilder();
                    buf.append('{');
                    appendJson("id", entity.getId(), buf).append(',');
                    appendJson("created-at", entity.getCreatedAt(), buf).append(',');
                    appendJson("query-id", entity.getQueryId(), buf).append(',');
                    appendJson("user-info-id", entity.getUserInfoId(), buf).append(',');
                    appendJson("doc-id", entity.getDocId(), buf).append(',');
                    appendJson("url", entity.getUrl(), buf);
                    buf.append('}');
                    buf.append('\n');
                    try {
                        writer.write(buf.toString());
                    } catch (final IOException e) {
                        throw new IORuntimeException(e);
                    }
                    checkLoad(systemHelper, timeout);
                }
            });
        };
    }

    /**
     * Get the write call for click log ndjson.
     * @return The write call.
     */
    public static Consumer<Writer> getClickLogNdjsonWriteCall() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
        final long timeout = fessConfig.getIndexBackupLogLoadTimeoutAsInteger().longValue();
        return writer -> {
            final ClickLogBhv bhv = ComponentUtil.getComponent(ClickLogBhv.class);
            bhv.selectCursor(cb -> {
                cb.query().matchAll();
                cb.query().addOrderBy_RequestedAt_Asc();
            }, new LogEntityRowHandler<ClickLog>("click_log") {
                @Override
                public void handle(final ClickLog entity) {
                    final StringBuilder buf = new StringBuilder();
                    buf.append('{');
                    appendJson("id", entity.getId(), buf).append(',');
                    appendJson("query-id", entity.getQueryId(), buf).append(',');
                    appendJson("user-session-id", entity.getUserSessionId(), buf).append(',');
                    appendJson("doc-id", entity.getDocId(), buf).append(',');
                    appendJson("url", entity.getUrl(), buf).append(',');
                    appendJson("order", entity.getOrder(), buf).append(',');
                    appendJson("query-requested-at", entity.getQueryRequestedAt(), buf).append(',');
                    appendJson("search-word", entity.getSearchWord(), buf).append(',');
                    appendJson("access-type", entity.getAccessType(), buf).append(',');
                    appendJson("rank", entity.getRank(), buf).append(',');
                    appendJson("requested-at", entity.getRequestedAt(), buf);
                    buf.append('}');
                    buf.append('\n');
                    try {
                        writer.write(buf.toString());
                    } catch (final IOException e) {
                        throw new IORuntimeException(e);
                    }
                    checkLoad(systemHelper, timeout);
                }
            });
        };
    }

    /**
     * Get the write call for chat log ndjson.
     * @return The write call.
     */
    public static Consumer<Writer> getChatLogNdjsonWriteCall() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
        final long timeout = fessConfig.getIndexBackupLogLoadTimeoutAsInteger().longValue();
        return writer -> {
            final ChatLogBhv bhv = ComponentUtil.getComponent(ChatLogBhv.class);
            bhv.selectCursor(cb -> {
                cb.query().matchAll();
                cb.query().addOrderBy_RequestedAt_Asc();
            }, new LogEntityRowHandler<ChatLog>("chat_log") {
                @Override
                public void handle(final ChatLog entity) {
                    final StringBuilder buf = new StringBuilder();
                    buf.append('{');
                    appendJson("id", entity.getId(), buf).append(',');
                    appendJson("requested-at", entity.getRequestedAt(), buf).append(',');
                    appendJson("user", entity.getUser(), buf).append(',');
                    appendJson("user-session-id", entity.getUserSessionId(), buf).append(',');
                    appendJson("roles", entity.getRoles(), buf).append(',');
                    appendJson("virtual-host", entity.getVirtualHost(), buf).append(',');
                    appendJson("access-type", entity.getAccessType(), buf).append(',');
                    appendJson("chat-type", entity.getChatType(), buf).append(',');
                    appendJson("chat-session-id", entity.getChatSessionId(), buf).append(',');
                    appendJson("search-query-id", entity.getSearchQueryId(), buf).append(',');
                    appendJson("intent", entity.getIntent(), buf).append(',');
                    appendJson("status", entity.getStatus(), buf).append(',');
                    appendJson("error-code", entity.getErrorCode(), buf).append(',');
                    appendJson("llm-name", entity.getLlmName(), buf).append(',');
                    appendJson("model", entity.getModel(), buf).append(',');
                    appendJson("llm-calls", entity.getLlmCalls(), buf).append(',');
                    appendJson("prompt-tokens", entity.getPromptTokens(), buf).append(',');
                    appendJson("completion-tokens", entity.getCompletionTokens(), buf).append(',');
                    appendJson("total-tokens", entity.getTotalTokens(), buf).append(',');
                    appendJson("response-time", entity.getResponseTime(), buf).append(',');
                    appendJson("source-count", entity.getSourceCount(), buf);
                    buf.append('}');
                    buf.append('\n');
                    try {
                        writer.write(buf.toString());
                    } catch (final IOException e) {
                        throw new IORuntimeException(e);
                    }
                    checkLoad(systemHelper, timeout);
                }
            });
        };
    }

    /**
     * Get the backup items.
     * @return The backup items.
     */
    public static List<Map<String, String>> getBackupItems() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return stream(fessConfig.getIndexBackupAllTargets()).get(stream -> stream.map(name -> {
            final Map<String, String> map = new HashMap<>();
            map.put("id", name);
            map.put("name", name);
            return map;
        }).collect(Collectors.toList()));
    }

    private HtmlResponse asListHtml() {
        return asHtml(path_AdminBackup_AdminBackupJsp).useForm(UploadForm.class)
                .renderWith(data -> RenderDataUtil.register(data, "backupItems", getDownloadableItems()));
    }

    /**
     * Get the backup items that the current user may download, which are the ones the list shows.
     * @return The backup items.
     */
    protected List<Map<String, String>> getDownloadableItems() {
        return getBackupItems().stream().filter(item -> isDownloadable(item.get("id"))).collect(Collectors.toList());
    }

    private void deleteTempFile(final File tempFile) {
        if (tempFile != null && !tempFile.delete()) {
            logger.warn("Failed to delete {}", tempFile.getAbsolutePath());
        }
    }

    private static abstract class LogEntityRowHandler<ENTITY> implements EntityRowHandler<ENTITY> {
        protected boolean breakCursor = false;

        private final String name;

        private long rows = 0;

        protected LogEntityRowHandler(final String name) {
            this.name = name;
        }

        /**
         * Counts the row that was just written and stops the cursor if the CPU load stays too high.
         * The response is committed by then, so the client gets a 200 with a shortened file;
         * the warning is the only trace of it.
         *
         * @param systemHelper the system helper
         * @param timeout the time to wait for the load to go down, in milliseconds
         */
        protected void checkLoad(final SystemHelper systemHelper, final long timeout) {
            rows++;
            if (!systemHelper.calibrateCpuLoad(timeout)) {
                breakCursor = true;
                logger.warn(
                        "The backup of {} was cut short after {} rows because the CPU load stayed above adaptive.load.control for {} ms (index.backup.log.load.timeout). The backup is incomplete.",
                        name, rows, timeout);
            }
        }

        @Override
        public boolean isBreakCursor() {
            return breakCursor;
        }
    }
}
