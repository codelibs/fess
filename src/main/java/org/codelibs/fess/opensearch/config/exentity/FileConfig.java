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
package org.codelibs.fess.opensearch.config.exentity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.app.service.FileAuthenticationService;
import org.codelibs.fess.crawler.client.CrawlerClientFactory;
import org.codelibs.fess.crawler.client.ftp.FtpAuthentication;
import org.codelibs.fess.crawler.client.smb.SmbAuthentication;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.opensearch.config.bsentity.BsFileConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.CredentialUrlUtil;
import org.codelibs.fess.util.SystemUtil;
import org.codelibs.fess.util.ParameterUtil;
import org.codelibs.fess.util.UrlCaseUtil;
import org.codelibs.jcifs.smb1.NtlmPasswordAuthentication;

/**
 * @author FreeGen
 */
public class FileConfig extends BsFileConfig implements CrawlingConfig {

    private static final Logger logger = LogManager.getLogger(FileConfig.class);

    private static final long serialVersionUID = 1L;

    /** The userinfo, and the host and port, of an SMB1 path. The userinfo ends at the last "@" of the authority. */
    private static final Pattern SMB1_USER_INFO_PATTERN = Pattern.compile("smb1://([^/?#]*)@([^/?#]*)");

    protected volatile Pattern[] includedDocPathPatterns;

    protected volatile Pattern[] excludedDocPathPatterns;

    protected transient volatile Map<ConfigName, Map<String, String>> configParameterMap;

    protected CrawlerClientFactory crawlerClientFactory = null;

    public FileConfig() {
        setBoost(1.0f);
    }

    @Override
    public String getDocumentBoost() {
        return getBoost().toString();
    }

    @Override
    public String getIndexingTarget(final String input) {
        if (includedDocPathPatterns == null || excludedDocPathPatterns == null) {
            initDocPathPattern();
        }

        if (includedDocPathPatterns.length == 0 && excludedDocPathPatterns.length == 0) {
            return Constants.TRUE;
        }

        for (final Pattern pattern : includedDocPathPatterns) {
            if (pattern.matcher(input).matches()) {
                return Constants.TRUE;
            }
        }

        for (final Pattern pattern : excludedDocPathPatterns) {
            if (pattern.matcher(input).matches()) {
                return Constants.FALSE;
            }
        }

        return Constants.TRUE;

    }

    protected synchronized void initDocPathPattern() {
        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();

        if (includedDocPathPatterns == null) {
            if (StringUtil.isNotBlank(getIncludedDocPaths())) {
                final List<Pattern> pathPatterList = new ArrayList<>();
                // the URLs that are matched do not have the userinfo of the paths
                final String[] paths = CredentialUrlUtil.removeFileServerUserInfo(getIncludedDocPaths(), getPaths()).split("[\r\n]");
                for (final String u : paths) {
                    final String v = systemHelper.normalizeConfigPath(u);
                    if (StringUtil.isNotBlank(v)) {
                        pathPatterList.add(Pattern.compile(systemHelper.encodeUrlFilter(v)));
                    }
                }
                includedDocPathPatterns = pathPatterList.toArray(new Pattern[pathPatterList.size()]);
            } else {
                includedDocPathPatterns = new Pattern[0];
            }
        }

        if (excludedDocPathPatterns == null) {
            if (StringUtil.isNotBlank(getExcludedDocPaths())) {
                final List<Pattern> pathPatterList = new ArrayList<>();
                final String[] paths = CredentialUrlUtil.removeFileServerUserInfo(getExcludedDocPaths(), getPaths()).split("[\r\n]");
                for (final String u : paths) {
                    final String v = systemHelper.normalizeConfigPath(u);
                    if (StringUtil.isNotBlank(v)) {
                        pathPatterList.add(Pattern.compile(systemHelper.encodeUrlFilter(v)));
                    }
                }
                excludedDocPathPatterns = pathPatterList.toArray(new Pattern[pathPatterList.size()]);
            } else if (includedDocPathPatterns.length > 0) {
                excludedDocPathPatterns = new Pattern[] { Pattern.compile(".*") };
            } else {
                excludedDocPathPatterns = new Pattern[0];
            }
        }
    }

    public String getBoostValue() {
        if (boost != null) {
            return boost.toString();
        }
        return null;
    }

    public void setBoostValue(final String value) {
        if (value != null) {
            try {
                boost = Float.parseFloat(value);
            } catch (final Exception e) {
                if (logger.isDebugEnabled()) {
                    logger.debug("Invalid boost value, keeping current: value={}, error={}", value, e.getMessage());
                }
            }
        }
    }

    @Override
    public String getConfigId() {
        return ConfigType.FILE.getConfigId(getId());
    }

    @Override
    public CrawlerClientFactory initializeClientFactory(final Supplier<CrawlerClientFactory> creator) {
        if (crawlerClientFactory != null) {
            return crawlerClientFactory;
        }
        final CrawlerClientFactory factory = creator.get();

        final FileAuthenticationService fileAuthenticationService = ComponentUtil.getComponent(FileAuthenticationService.class);

        //  Parameters
        final Map<String, Object> paramMap = new HashMap<>();
        factory.setInitParameterMap(paramMap);
        // before the client parameters of the config, which can override it
        CrawlingConfig.putCrawlerClientParameters(paramMap, SystemUtil.isCrawlerProcess());

        final Map<String, String> clientConfigMap = getConfigParameterMap(ConfigName.CLIENT);
        if (clientConfigMap != null) {
            paramMap.putAll(clientConfigMap);
        }

        // auth params
        final List<FileAuthentication> fileAuthList = fileAuthenticationService.getFileAuthenticationList(getId());
        final List<SmbAuthentication> smbAuthList = new ArrayList<>();
        final List<org.codelibs.fess.crawler.client.smb1.SmbAuthentication> smb1AuthList = new ArrayList<>();
        final List<FtpAuthentication> ftpAuthList = new ArrayList<>();
        for (final FileAuthentication fileAuth : fileAuthList) {
            if (logger.isDebugEnabled()) {
                logger.debug("FileAuthentication: " + fileAuth.getProtocolScheme() + " " + fileAuth.getHostname() + ":" + fileAuth.getPort()
                        + " " + fileAuth.getUsername());
            }
            if (Constants.SAMBA.equals(fileAuth.getProtocolScheme())) {
                final String password = fileAuth.decryptPassword();
                final SmbAuthentication smbAuth = new SmbAuthentication();
                final Map<String, String> map = ParameterUtil.parse(fileAuth.getParameters(),
                        "file authentication: id=" + fileAuth.getId() + ", fileConfigId=" + fileAuth.getFileConfigId());
                final String domain = map.get("domain");
                smbAuth.setDomain(domain == null ? StringUtil.EMPTY : domain);
                smbAuth.setServer(fileAuth.getHostname());
                smbAuth.setPort(fileAuth.getPort() == null ? -1 : fileAuth.getPort());
                smbAuth.setUsername(fileAuth.getUsername());
                smbAuth.setPassword(password);
                smbAuthList.add(smbAuth);

                final org.codelibs.fess.crawler.client.smb1.SmbAuthentication smb1Auth =
                        new org.codelibs.fess.crawler.client.smb1.SmbAuthentication();
                smb1Auth.setDomain(domain == null ? StringUtil.EMPTY : domain);
                smb1Auth.setServer(fileAuth.getHostname());
                smb1Auth.setPort(fileAuth.getPort() == null ? -1 : fileAuth.getPort());
                smb1Auth.setUsername(fileAuth.getUsername());
                smb1Auth.setPassword(password);
                smb1AuthList.add(smb1Auth);
            } else if (Constants.FTP.equals(fileAuth.getProtocolScheme())) {
                final FtpAuthentication ftpAuth = new FtpAuthentication();
                ftpAuth.setServer(fileAuth.getHostname());
                ftpAuth.setPort(fileAuth.getPort() == null ? -1 : fileAuth.getPort());
                ftpAuth.setUsername(fileAuth.getUsername());
                ftpAuth.setPassword(fileAuth.decryptPassword());
                ftpAuthList.add(ftpAuth);
            }
        }
        addSmb1AuthenticationsOfPaths(smb1AuthList);
        paramMap.put(Param.Client.SMB_AUTHENTICATIONS, smbAuthList.toArray(new SmbAuthentication[smbAuthList.size()]));
        if (logger.isDebugEnabled()) {
            smbAuthList.forEach(smbAuth -> logger
                    .debug("SmbAuthentication: " + smbAuth.getServer() + ":" + smbAuth.getPort() + " " + smbAuth.getUsername()));
        }
        paramMap.put(Param.Client.SMB1_AUTHENTICATIONS,
                smb1AuthList.toArray(new org.codelibs.fess.crawler.client.smb1.SmbAuthentication[smb1AuthList.size()]));
        if (logger.isDebugEnabled()) {
            smb1AuthList.forEach(smb1Auth -> logger
                    .debug("Smb1Authentication: " + smb1Auth.getServer() + ":" + smb1Auth.getPort() + " " + smb1Auth.getUsername()));
        }
        paramMap.put(Param.Client.FTP_AUTHENTICATIONS, ftpAuthList.toArray(new FtpAuthentication[ftpAuthList.size()]));
        if (logger.isDebugEnabled()) {
            ftpAuthList.forEach(ftpAuth -> logger
                    .debug("FtpAuthentication: " + ftpAuth.getServer() + ":" + ftpAuth.getPort() + " " + ftpAuth.getUsername()));
        }

        crawlerClientFactory = factory;
        return factory;
    }

    /**
     * Adds the SMB1 credentials that the paths of this configuration have as their userinfo
     * ({@code smb1://domain;user:password@server/share/}). The crawled URLs do not have it, so the client gets the
     * credentials from here. A File Authentication that covers the server is preferred, and of different userinfos
     * for one server the first is used.
     *
     * @param authList the SMB1 authentications of File Authentication, to which the others are added
     */
    protected void addSmb1AuthenticationsOfPaths(final List<org.codelibs.fess.crawler.client.smb1.SmbAuthentication> authList) {
        if (StringUtil.isBlank(getPaths())) {
            return;
        }
        final List<String> fileAuthPrefixes =
                authList.stream().map(org.codelibs.fess.crawler.client.smb1.SmbAuthentication::getPathPrefix).toList();
        final Map<String, String> userInfoMap = new HashMap<>();
        final boolean urlIgnoreCase = isUrlIgnoreCase();
        for (final String line : getPaths().split("[\r\n]")) {
            final String path = line.trim();
            final Matcher matcher = SMB1_USER_INFO_PATTERN.matcher(urlIgnoreCase ? UrlCaseUtil.toLowerCase(path) : path);
            if (!matcher.lookingAt()) {
                continue;
            }
            final String userInfo = matcher.group(1);
            // the host and port as written, which is how the crawled URLs start
            final String hostPort = matcher.group(2);
            // the client picks any of the authentications whose prefix matches, so none is added beside one of File Authentication
            if (fileAuthPrefixes.stream().anyMatch(("smb1://" + hostPort + "/")::startsWith)) {
                continue;
            }
            final String firstUserInfo = userInfoMap.get(hostPort);
            if (firstUserInfo != null) {
                if (!firstUserInfo.equals(userInfo)) {
                    logger.warn(
                            "[{}] The crawling paths have different user names or passwords for smb1://{}/. Only the first is used. Put the paths that need the others into separate file crawl configurations.",
                            getName(), hostPort);
                }
                continue;
            }
            try {
                authList.add(createSmb1Authentication(hostPort, userInfo));
                userInfoMap.put(hostPort, userInfo);
            } catch (final RuntimeException e) {
                // the message of the exception can quote a part of the password
                logger.warn(
                        "[{}] The user name or password in a crawling path of smb1://{}/ cannot be read, so it is not used. Write a \"%\" in it as \"%25\", or register it in File Authentication. error={}",
                        getName(), hostPort, e.getClass().getSimpleName());
            }
        }
    }

    private static org.codelibs.fess.crawler.client.smb1.SmbAuthentication createSmb1Authentication(final String hostPort,
            final String userInfo) {
        // jcifs reads it as it reads the userinfo of a URL: "domain;user:password" with %xx escapes
        final NtlmPasswordAuthentication authentication = new NtlmPasswordAuthentication(userInfo);
        final org.codelibs.fess.crawler.client.smb1.SmbAuthentication auth = new org.codelibs.fess.crawler.client.smb1.SmbAuthentication() {
            @Override
            public NtlmPasswordAuthentication getAuthentication() {
                return authentication;
            }
        };
        auth.setServer(hostPort);
        auth.setPort(-1);
        // for the debug log of the authentications
        auth.setUsername(authentication.getUsername());
        return auth;
    }

    @Override
    public Map<String, String> getConfigParameterMap(final ConfigName name) {
        if (configParameterMap == null) {
            configParameterMap =
                    ParameterUtil.createConfigParameterMap(getConfigParameter(), "file config: name=" + getName() + ", id=" + getId());
        }

        final Map<String, String> configMap = configParameterMap.get(name);
        if (configMap == null) {
            return Collections.emptyMap();
        }
        return configMap;
    }

    @Override
    public String getId() {
        return asDocMeta().id();
    }

    public void setId(final String id) {
        asDocMeta().id(id);
    }

    public Long getVersionNo() {
        return asDocMeta().version();
    }

    public void setVersionNo(final Long version) {
        asDocMeta().version(version);
    }

    @Override
    public String toString() {
        return "FileConfig [available=" + available + ", boost=" + boost + ", configParameter=" + configParameter + ", createdBy="
                + createdBy + ", createdTime=" + createdTime + ", depth=" + depth + ", excludedDocPaths=" + excludedDocPaths
                + ", excludedPaths=" + excludedPaths + ", includedDocPaths=" + includedDocPaths + ", includedPaths=" + includedPaths
                + ", intervalTime=" + intervalTime + ", timeToLive=" + timeToLive + ", maxAccessCount=" + maxAccessCount + ", name=" + name
                + ", numOfThread=" + numOfThread + ", paths=" + paths + ", permissions=" + Arrays.toString(permissions) + ", sortOrder="
                + sortOrder + ", updatedBy=" + updatedBy + ", updatedTime=" + updatedTime + "]";
    }
}
