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

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Properties;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.commons.text.StringEscapeUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.io.CopyUtil;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.curl.CurlResponse;
import org.codelibs.fess.Constants;
import org.codelibs.fess.app.web.admin.systeminfo.AdminSysteminfoAction;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.mylasta.direction.FessConfig.SimpleImpl;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.CredentialUrlUtil;
import org.codelibs.fess.util.IpAddressUtil;
import org.codelibs.fess.util.SearchEngineUtil;

/**
 * Helper for the maintenance operations offered by the maintenance screen and the admin API.
 */
public class MaintenanceHelper {

    private static final Logger logger = LogManager.getLogger(MaintenanceHelper.class);

    private static final String[] CAT_NAMES =
            { "aliases", "allocation", "count", "fielddata", "health", "indices", "master", "nodeattrs", "nodes", "pending_tasks",
                    "plugins", "recovery", "repositories", "thread_pool", "shards", "segments", "snapshots", "templates" };

    /**
     * Default constructor.
     */
    public MaintenanceHelper() {
    }

    /**
     * Creates the ID of a diagnostic download, which names the ZIP file and its top directory.
     *
     * @return the diagnostic ID
     */
    public String createDiagnosticId() {
        return "log" + new SimpleDateFormat("yyyyMMddHHmm").format(ComponentUtil.getSystemHelper().getCurrentTime());
    }

    /**
     * Writes the diagnostic logs and system information as a ZIP file.
     *
     * @param out the stream to write the ZIP file to
     * @param diagnosticId the ID returned by {@link #createDiagnosticId()}
     * @throws IOException if the ZIP file cannot be written
     */
    public void writeDiagnostic(final OutputStream out, final String diagnosticId) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            writeLogFiles(zos, diagnosticId);
            writeSystemProperties(zos, diagnosticId);
            writeFessBasicConfig(zos, diagnosticId);
            writeFessConfig(zos, diagnosticId);
            writeFesenCat(zos, diagnosticId);
            writeFesenJson(zos, diagnosticId);
        }
    }

    /**
     * Writes OpenSearch JSON API responses to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     */
    protected void writeFesenJson(final ZipOutputStream zos, final String id) {
        writeElastisearchJsonApi(zos, id, "cluster", "health");
        writeElastisearchJsonApi(zos, id, "cluster", "state");
        writeElastisearchJsonApi(zos, id, "cluster", "stats");
        writeElastisearchJsonApi(zos, id, "cluster", "pending_tasks");
        writeElastisearchJsonApi(zos, id, "nodes", "stats");
        writeElastisearchJsonApi(zos, id, "nodes", "_all");
        writeElastisearchJsonApi(zos, id, "nodes", "usage");
        writeElastisearchJsonApi(zos, id, "remote", "info");
        writeElastisearchJsonApi(zos, id, "tasks", "");
        writeElastisearchJsonApi(zos, id, "nodes", "hot_threads");
    }

    /**
     * Writes a specific OpenSearch API response to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     * @param v1 the first part of the API path (e.g., "cluster", "nodes")
     * @param v2 the second part of the API path (e.g., "health", "stats")
     */
    protected void writeElastisearchJsonApi(final ZipOutputStream zos, final String id, final String v1, final String v2) {
        final ZipEntry entry = new ZipEntry(id + "/es_" + v1 + "_" + v2 + ".json");
        try {
            zos.putNextEntry(entry);
            try (CurlResponse response = ComponentUtil.getCurlHelper().get("/_" + v1 + "/" + v2).execute()) {
                CopyUtil.copy(response.getContentAsStream(), zos);
            }
        } catch (final Exception e) {
            logger.warn("Failed to access /_{}/{}", v1, v2, e);
        }
    }

    /**
     * Writes OpenSearch CAT API responses to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     */
    protected void writeFesenCat(final ZipOutputStream zos, final String id) {
        Arrays.stream(CAT_NAMES).forEach(name -> {
            final ZipEntry entry = new ZipEntry(id + "/es_cat_" + name + ".txt");
            try {
                zos.putNextEntry(entry);
                try (CurlResponse response = ComponentUtil.getCurlHelper().get("/_cat/" + getCatEndpoint(name)).param("v", "").execute()) {
                    CopyUtil.copy(response.getContentAsStream(), zos);
                }
            } catch (final Exception e) {
                logger.warn("Failed to access /_cat/{}", name, e);
            }
        });
    }

    /**
     * Returns the CAT endpoint that serves the given diagnostic name. {@code _cat/master} is a deprecated alias of
     * {@code _cat/cluster_manager}, and the engine logs a deprecation for every use of it; the entry in the ZIP keeps
     * the name {@code master}.
     *
     * @param name the diagnostic name in {@link #CAT_NAMES}
     * @return the name of the CAT endpoint to request
     */
    protected String getCatEndpoint(final String name) {
        return "master".equals(name) ? "cluster_manager" : name;
    }

    /**
     * Writes Fess configuration properties to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     */
    protected void writeFessConfig(final ZipOutputStream zos, final String id) {
        final FessConfig fessConfig = fessConfig();
        if (fessConfig instanceof SimpleImpl) {
            final Properties prop = new Properties();
            ((SimpleImpl) fessConfig).keySet().stream().forEach(k -> prop.setProperty(k, maskIfSensitive(k, fessConfig.get(k))));

            final ZipEntry entry = new ZipEntry(id + "/fess_config.properties");
            try {
                zos.putNextEntry(entry);
                prop.store(zos, getHostInfo());
            } catch (final IOException e) {
                logger.warn("Failed to access fess_config.properties.", e);
            }
        }
    }

    /**
     * Writes Fess basic configuration data in bulk format to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     */
    protected void writeFessBasicConfig(final ZipOutputStream zos, final String id) {
        final String index = "fess_basic_config";
        final ZipEntry entry = new ZipEntry(id + "/fess_basic_config.bulk");
        try {
            zos.putNextEntry(entry);
            SearchEngineUtil.scroll(index, hit -> {
                if (isAccessTokenIndex(hit.getIndex())) {
                    // The diagnostic is sent to support, and a token is a credential of the admin API.
                    return true;
                }
                final String data = "{\"index\":{\"_index\":\"" + index + "\",\"_id\":\"" + StringEscapeUtils.escapeJson(hit.getId())
                        + "\"}}\n" + hit.getSourceAsString() + "\n";
                try {
                    zos.write(data.getBytes(Constants.CHARSET_UTF_8));
                } catch (final IOException e) {
                    logger.warn("Failed to access /{}/{}.", index, hit.getId(), e);
                }
                return true;
            });
        } catch (final IOException e) {
            logger.warn("Failed to access /{}.", index, e);
        }
    }

    /**
     * Writes system properties to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     */
    protected void writeSystemProperties(final ZipOutputStream zos, final String id) {
        final ZipEntry entry = new ZipEntry(id + "/system.properties");
        try {
            zos.putNextEntry(entry);
            final Properties prop = new Properties();
            ComponentUtil.getSystemProperties()
                    .entrySet()
                    .forEach(e -> prop.setProperty(e.getKey().toString(), maskIfSensitive(e.getKey().toString(), e.getValue().toString())));
            prop.store(zos, getHostInfo());
        } catch (final IOException e) {
            logger.warn("Failed to access system.properties.", e);
        }
    }

    /**
     * Replaces the value of a sensitive key with the placeholder shown on the system info screen.
     * The key stays so that the diagnostic still tells which settings exist. Any other value has the
     * userinfo of the URLs in it removed, as the system info screen shows it.
     *
     * @param key the property key
     * @param value the property value
     * @return the placeholder if the key is sensitive, otherwise the value without URL userinfo
     */
    protected static String maskIfSensitive(final String key, final String value) {
        return AdminSysteminfoAction.isMaskedValue(key) ? AdminSysteminfoAction.MASKED_VALUE
                : CredentialUrlUtil.removeUserInfoInText(value);
    }

    /**
     * Checks if an index of fess_basic_config holds access tokens.
     *
     * @param index the name of the index a document was read from
     * @return true if the index holds access tokens
     */
    protected static boolean isAccessTokenIndex(final String index) {
        return index != null && index.contains(".access_token");
    }

    /**
     * Writes log files from the log directory to the ZIP output stream.
     *
     * @param zos the ZIP output stream to write to
     * @param id the diagnostic ID for organizing files in the ZIP
     */
    protected void writeLogFiles(final ZipOutputStream zos, final String id) {
        final String logFilePath = ComponentUtil.getSystemHelper().getLogFilePath();
        if (StringUtil.isNotBlank(logFilePath)) {
            final Path logDirPath = Paths.get(logFilePath);
            try (Stream<Path> stream = Files.list(logDirPath)) {
                stream.filter(entry -> isLogFilename(entry.getFileName().toString())).forEach(filePath -> {
                    final ZipEntry entry = new ZipEntry(id + "/" + filePath.getFileName().toString());
                    try {
                        zos.putNextEntry(entry);
                        final long len = Files.copy(filePath, zos);
                        if (logger.isDebugEnabled()) {
                            logger.debug("Log file: name={}, size={}", filePath.getFileName(), len);
                        }
                    } catch (final IOException e) {
                        logger.warn("Failed to access {}", filePath, e);
                    }
                });
            } catch (final Exception e) {
                logger.warn("Failed to access log files.", e);
            }
        }
    }

    /**
     * Gets host information including hostname and IP address.
     *
     * @return formatted string containing hostname and IP address
     */
    protected String getHostInfo() {
        final StringBuilder buf = new StringBuilder();
        try {
            final InetAddress ia = InetAddress.getLocalHost();
            final String hostname = ia.getHostName();
            if (StringUtil.isNotBlank(hostname)) {
                buf.append(hostname);
            }
            final String ip = IpAddressUtil.getUrlHost(ia);
            if (StringUtil.isNotBlank(ip)) {
                if (buf.length() > 0) {
                    buf.append(" : ");
                }
                buf.append(ip);
            }
        } catch (final Exception e) {
            // ignore
        }
        return buf.toString();
    }

    /**
     * Checks if the given filename is a log file based on its extension.
     *
     * @param name the filename to check
     * @return true if the file is a log file (.log or .log.gz), false otherwise
     */
    protected boolean isLogFilename(final String name) {
        return name.endsWith(".log") || name.endsWith(".log.gz");
    }

    /**
     * Returns the Fess configuration.
     *
     * @return the Fess configuration
     */
    protected FessConfig fessConfig() {
        return ComponentUtil.getFessConfig();
    }
}
