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

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.codelibs.fess.Constants;
import org.codelibs.fess.app.service.FileAuthenticationService;
import org.codelibs.fess.crawler.client.CrawlerClientFactory;
import org.codelibs.fess.crawler.client.ftp.FtpAuthentication;
import org.codelibs.fess.crawler.client.smb.SmbAuthentication;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.mylasta.direction.FessProp;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig.Param;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.ParameterUtil;
import org.codelibs.jcifs.smb1.NtlmPasswordAuthentication;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.lastaflute.core.security.exception.CipherFailureException;

public class FileConfigAuthenticationTest extends UnitFessTestCase {

    private static final String UNDECRYPTABLE_VALUE = "00112233445566778899aabbccddeeff";

    @Override
    protected boolean isUseOneTimeContainer() {
        return true;
    }

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        FessProp.propMap.clear();
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public String getAppEncryptPropertyPattern() {
                return ".*password|.*key|.*secret";
            }

            @Override
            public String getCrawlerDocumentFileNameEncoding() {
                return "";
            }
        });
    }

    private FileAuthentication newAuthentication(final String scheme, final String password) {
        final FileAuthentication auth = new FileAuthentication();
        auth.setId("a1");
        auth.setFileConfigId("f1");
        auth.setProtocolScheme(scheme);
        auth.setHostname("host");
        auth.setUsername("user");
        auth.setPassword(password);
        return auth;
    }

    private Map<String, Object> initialize(final FileAuthentication... auths) {
        return initialize(new FileConfig(), auths);
    }

    private Map<String, Object> initialize(final FileConfig config, final FileAuthentication... auths) {
        ComponentUtil.register(new FileAuthenticationService() {
            @Override
            public List<FileAuthentication> getFileAuthenticationList(final String fileConfigId) {
                return Arrays.asList(auths);
            }
        }, FileAuthenticationService.class.getCanonicalName());
        config.setId("f1");
        config.setName("files");
        final Object[] holder = new Object[1];
        config.initializeClientFactory(() -> new CrawlerClientFactory() {
            @Override
            public void setInitParameterMap(final Map<String, Object> params) {
                holder[0] = params;
            }
        });
        @SuppressWarnings("unchecked")
        final Map<String, Object> paramMap = (Map<String, Object>) holder[0];
        return paramMap;
    }

    // The stored passwords are encrypted, and the crawler clients get the plain text.
    @Test
    public void test_initializeClientFactory_decryptsStoredPasswords() {
        final String stored = ParameterUtil.encryptCredential("s3cret");
        final Map<String, Object> params = initialize(newAuthentication(Constants.SAMBA, stored), newAuthentication(Constants.FTP, stored));

        final SmbAuthentication[] smb = (SmbAuthentication[]) params.get(Param.Client.SMB_AUTHENTICATIONS);
        assertEquals(1, smb.length);
        assertEquals("s3cret", smb[0].getPassword());
        final org.codelibs.fess.crawler.client.smb1.SmbAuthentication[] smb1 =
                (org.codelibs.fess.crawler.client.smb1.SmbAuthentication[]) params.get(Param.Client.SMB1_AUTHENTICATIONS);
        assertEquals("s3cret", smb1[0].getPassword());
        final FtpAuthentication[] ftp = (FtpAuthentication[]) params.get(Param.Client.FTP_AUTHENTICATIONS);
        assertEquals("s3cret", ftp[0].getPassword());
    }

    // A password saved before it was encrypted keeps working as it is.
    @Test
    public void test_initializeClientFactory_legacyPlainTextPassword() {
        final Map<String, Object> params =
                initialize(newAuthentication(Constants.SAMBA, "legacy"), newAuthentication(Constants.FTP, "legacy"));

        assertEquals("legacy", ((SmbAuthentication[]) params.get(Param.Client.SMB_AUTHENTICATIONS))[0].getPassword());
        assertEquals("legacy", ((FtpAuthentication[]) params.get(Param.Client.FTP_AUTHENTICATIONS))[0].getPassword());
    }

    // A password encrypted with another app.cipher.key must fail, not authenticate with the ciphertext.
    @Test
    public void test_initializeClientFactory_undecryptablePassword_namesOwnerAndKey() {
        for (final String scheme : new String[] { Constants.SAMBA, Constants.FTP }) {
            final FileAuthentication auth = newAuthentication(scheme, "{cipher}" + UNDECRYPTABLE_VALUE);
            final CipherFailureException e = Assertions.assertThrows(CipherFailureException.class, () -> initialize(auth));
            final String message = e.getMessage();
            assertTrue(message, message.contains("file authentication: id=a1, fileConfigId=f1"));
            assertTrue(message, message.contains("field=password"));
            assertTrue(message, message.contains("app.cipher.key"));
            assertFalse(message, message.contains(UNDECRYPTABLE_VALUE));
        }
    }

    private org.codelibs.fess.crawler.client.smb1.SmbAuthentication[] smb1Authentications(final String paths,
            final FileAuthentication... auths) {
        final FileConfig config = new FileConfig();
        config.setPaths(paths);
        return (org.codelibs.fess.crawler.client.smb1.SmbAuthentication[]) initialize(config, auths).get(Param.Client.SMB1_AUTHENTICATIONS);
    }

    private void assertCredential(final String userInfo, final org.codelibs.fess.crawler.client.smb1.SmbAuthentication auth) {
        final NtlmPasswordAuthentication expected = new NtlmPasswordAuthentication(userInfo);
        final NtlmPasswordAuthentication actual = auth.getAuthentication();
        assertEquals(expected.getDomain(), actual.getDomain());
        assertEquals(expected.getUsername(), actual.getUsername());
        assertEquals(expected.getPassword(), actual.getPassword());
    }

    // The userinfo of an SMB1 path is taken out of the crawled URL, so the client has to be given it.
    @Test
    public void test_initializeClientFactory_smb1UserInfo_becomesTheCredential() {
        final org.codelibs.fess.crawler.client.smb1.SmbAuthentication[] smb1 =
                smb1Authentications("# comment\n smb1://domain;user:p%40ss@server/share/ ");

        assertEquals(1, smb1.length);
        assertEquals("smb1://server/", smb1[0].getPathPrefix());
        final NtlmPasswordAuthentication auth = smb1[0].getAuthentication();
        assertEquals("domain", auth.getDomain());
        assertEquals("user", auth.getUsername());
        assertEquals("p@ss", auth.getPassword());
    }

    @Test
    public void test_initializeClientFactory_smb1UserInfo_isReadAsJcifsReadsIt() {
        for (final String userInfo : new String[] { "domain;user:p%40ss", "user%40dom", "user%40dom:pw", "domain;user", "user:p@ss",
                "DOMAIN%5Cuser:a%3Ab" }) {
            final org.codelibs.fess.crawler.client.smb1.SmbAuthentication[] smb1 =
                    smb1Authentications("smb1://" + userInfo + "@server/share/");
            assertEquals(1, smb1.length, userInfo);
            assertCredential(userInfo, smb1[0]);
        }
    }

    // The smb and ftp clients do not read a userinfo, and are not given one.
    @Test
    public void test_initializeClientFactory_smbAndFtpUserInfo_addsNoAuthentication() {
        final FileConfig config = new FileConfig();
        config.setPaths("smb://user:pw@server/share/\nftp://user:pw@server/dir/\nsmb1://server/share/a@b/\nfile:/data/a@b/");
        final Map<String, Object> params = initialize(config);

        assertEquals(0, ((SmbAuthentication[]) params.get(Param.Client.SMB_AUTHENTICATIONS)).length);
        assertEquals(0, ((org.codelibs.fess.crawler.client.smb1.SmbAuthentication[]) params.get(Param.Client.SMB1_AUTHENTICATIONS)).length);
        assertEquals(0, ((FtpAuthentication[]) params.get(Param.Client.FTP_AUTHENTICATIONS)).length);
    }

    @Test
    public void test_initializeClientFactory_fileAuthenticationWinsOverUserInfo() {
        // the same server
        org.codelibs.fess.crawler.client.smb1.SmbAuthentication[] smb1 =
                smb1Authentications("smb1://other:pw@host/share/", newAuthentication(Constants.SAMBA, "filepw"));
        assertEquals(1, smb1.length);
        assertEquals("user", smb1[0].getUsername());

        // a file authentication without a hostname is the one of every server
        final FileAuthentication anyHost = newAuthentication(Constants.SAMBA, "filepw");
        anyHost.setHostname("");
        smb1 = smb1Authentications("smb1://other:pw@server/share/", anyHost);
        assertEquals(1, smb1.length);
        assertEquals("user", smb1[0].getUsername());

        // the same server and port
        final FileAuthentication withPort = newAuthentication(Constants.SAMBA, "filepw");
        withPort.setPort(445);
        smb1 = smb1Authentications("smb1://other:pw@host:445/share/", withPort);
        assertEquals(1, smb1.length);

        // another server, and a file authentication for FTP
        smb1 = smb1Authentications("smb1://other:pw@server/share/", newAuthentication(Constants.SAMBA, "filepw"));
        assertEquals(2, smb1.length);
        smb1 = smb1Authentications("smb1://other:pw@host/share/", newAuthentication(Constants.FTP, "filepw"));
        assertEquals(1, smb1.length);
        assertCredential("other:pw", smb1[0]);
    }

    @Test
    public void test_initializeClientFactory_differentUserInfoForOneServer_firstIsUsedAndWarned() {
        final LogCapturingAppender appender = LogCapturingAppender.attach(FileConfig.class);
        try {
            final org.codelibs.fess.crawler.client.smb1.SmbAuthentication[] smb1 =
                    smb1Authentications("smb1://alice:s3cret1@server/a/\nsmb1://alice:s3cret1@server/b/\nsmb1://bob:s3cret2@server/c/");

            assertEquals(1, smb1.length);
            assertCredential("alice:s3cret1", smb1[0]);
            final List<String> warnings = appender.warnings();
            assertEquals(1, warnings.size(), warnings.toString());
            assertTrue(warnings.get(0).contains("smb1://server/"), warnings.get(0));
            assertTrue(warnings.get(0).contains("files"), warnings.get(0));
            assertFalse(warnings.get(0).contains("s3cret"), warnings.get(0));
            assertFalse(warnings.get(0).contains("alice") || warnings.get(0).contains("bob"), warnings.get(0));
        } finally {
            appender.detach();
        }
    }

    // A "%" that does not start an escape makes jcifs throw, which must not stop the whole config.
    @Test
    public void test_initializeClientFactory_unreadableUserInfo_isSkippedAndWarned() {
        for (final String password : new String[] { "se%zzcret", "secret%1" }) {
            final LogCapturingAppender appender = LogCapturingAppender.attach(FileConfig.class);
            try {
                final org.codelibs.fess.crawler.client.smb1.SmbAuthentication[] smb1 =
                        smb1Authentications("smb1://alice:" + password + "@bad/share/\nsmb1://bob:pw@good/share/");

                assertEquals(1, smb1.length);
                assertEquals("smb1://good/", smb1[0].getPathPrefix());
                final List<String> warnings = appender.warnings();
                assertEquals(1, warnings.size(), warnings.toString());
                assertTrue(warnings.get(0).contains("smb1://bad/"), warnings.get(0));
                assertFalse(warnings.get(0).contains("alice") || warnings.get(0).contains(password), warnings.get(0));
                assertFalse(warnings.get(0).contains("zz") || warnings.get(0).contains("cret"), warnings.get(0));
            } finally {
                appender.detach();
            }
        }
    }

    // The prefix is what the crawled URL starts with: the host and port as written, lower-cased if the config asks for it.
    @Test
    public void test_initializeClientFactory_smb1UserInfo_prefixIsThatOfTheCrawledUrl() {
        final FileConfig config = new FileConfig();
        config.setConfigParameter("config.url.ignore.case=true");
        config.setPaths("smb1://User:Pw@SERVER:445/Share/");
        final org.codelibs.fess.crawler.client.smb1.SmbAuthentication[] ignoreCase =
                (org.codelibs.fess.crawler.client.smb1.SmbAuthentication[]) initialize(config).get(Param.Client.SMB1_AUTHENTICATIONS);
        assertEquals(1, ignoreCase.length);
        assertEquals("smb1://server:445/", ignoreCase[0].getPathPrefix());
        assertCredential("User:Pw", ignoreCase[0]);

        assertEquals("smb1://SERVER:445/", smb1Authentications("smb1://u:p@SERVER:445/Share/")[0].getPathPrefix());
        assertEquals("smb1://[fe80::1]/", smb1Authentications("smb1://u:p@[fe80::1]/share/")[0].getPathPrefix());
        assertEquals("smb1://[::1]:1445/", smb1Authentications("smb1://u:p@[::1]:1445/share/")[0].getPathPrefix());
        // a server without a share: its crawled URL gets a "/"
        assertEquals("smb1://server/", smb1Authentications("smb1://u:p@server")[0].getPathPrefix());
    }

    // The patterns of the document paths are matched against URLs that no longer hold the userinfo.
    @Test
    public void test_getIndexingTarget_userInfoInDocPaths() {
        ComponentUtil.register(new SystemHelper(), "systemHelper");

        final FileConfig included = new FileConfig();
        included.setPaths("smb1://user:pw@server/share/");
        included.setIncludedDocPaths("smb1://user:pw@server/share/docs/.*");
        assertEquals(Constants.TRUE, included.getIndexingTarget("smb1://server/share/docs/a.txt"));
        assertEquals(Constants.FALSE, included.getIndexingTarget("smb1://server/share/other/a.txt"));

        final FileConfig excluded = new FileConfig();
        excluded.setPaths("smb1://user:pw@server/share/\nsmb://user@server/share/\nftp://user:pw@server/");
        excluded.setExcludedDocPaths("smb1://user:pw@server/share/private/.*\nsmb://user@server/share/private/.*\n"
                + "contains:ftp://user:pw@server/private/\nsmb://server/share/a@b/.*");
        assertEquals(Constants.FALSE, excluded.getIndexingTarget("smb1://server/share/private/a.txt"));
        assertEquals(Constants.FALSE, excluded.getIndexingTarget("smb://server/share/private/a.txt"));
        assertEquals(Constants.FALSE, excluded.getIndexingTarget("ftp://server/private/a.txt"));
        assertEquals(Constants.FALSE, excluded.getIndexingTarget("smb://server/share/a@b/a.txt"));
        assertEquals(Constants.TRUE, excluded.getIndexingTarget("smb://server/share/public/a.txt"));
    }

    // An "@" in a pattern of a config whose paths have no userinfo is not one of a userinfo.
    @Test
    public void test_getIndexingTarget_patternsOfPathsWithoutUserInfo_areKept() {
        ComponentUtil.register(new SystemHelper(), "systemHelper");

        final FileConfig config = new FileConfig();
        config.setPaths("smb://server/share/");
        config.setExcludedDocPaths("smb://.*@eaDir.*\nsmb://[^@]*/private/.*");
        assertEquals(Constants.FALSE, config.getIndexingTarget("smb://server/share/@eaDir/a.txt"));
        assertEquals(Constants.FALSE, config.getIndexingTarget("smb://server/private/a.txt"));
        assertEquals(Constants.TRUE, config.getIndexingTarget("smb://server/share/a.txt"));
    }

    @Test
    public void test_getIndexingTarget_patternsLoseTheUserInfoOfThePaths() {
        ComponentUtil.register(new SystemHelper(), "systemHelper");

        final FileConfig config = new FileConfig();
        config.setPaths("smb1://user:pw@server/share/");
        config.setExcludedDocPaths("smb1://user:pw@server.*@eaDir.*\n\\Qsmb1://user:pw@server/share/a.b/\\E.*");
        assertEquals(Constants.FALSE, config.getIndexingTarget("smb1://server/share/@eaDir/a.txt"));
        assertEquals(Constants.FALSE, config.getIndexingTarget("smb1://server/share/a.b/c.txt"));
        assertEquals(Constants.TRUE, config.getIndexingTarget("smb1://server/share/a.txt"));
    }
}
