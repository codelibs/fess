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
package org.codelibs.fess.app.web.admin.wizard;

import java.util.ArrayList;
import java.util.List;

import org.codelibs.fess.app.service.FileConfigService;
import org.codelibs.fess.app.service.WebConfigService;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.app.service.ScheduledJobService;
import org.codelibs.fess.helper.ProtocolHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.config.exentity.ScheduledJob;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.lastaflute.core.message.UserMessage;
import org.lastaflute.web.validation.exception.ValidationErrorException;
import org.junit.jupiter.api.TestInfo;

/**
 * Test class for AdminWizardAction.
 * Tests the convertCrawlingPath method for various protocol types.
 */
public class AdminWizardActionTest extends UnitFessTestCase {

    private TestableAdminWizardAction wizardAction;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        // Setup protocolHelper with test configuration
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            @Override
            public String getCrawlerWebProtocols() {
                return "http,https";
            }

            @Override
            public String getCrawlerFileProtocols() {
                return "file,smb,smb1,ftp";
            }
        });
        final ProtocolHelper protocolHelper = new ProtocolHelper();
        protocolHelper.init();
        ComponentUtil.register(protocolHelper, "protocolHelper");

        wizardAction = new TestableAdminWizardAction();
    }

    @Override
    protected void tearDown(TestInfo testInfo) throws Exception {
        ComponentUtil.setFessConfig(null);
        super.tearDown(testInfo);
    }

    // Test class to expose protected method for testing
    private static class TestableAdminWizardAction extends AdminWizardAction {
        @Override
        public String convertCrawlingPath(final String path) {
            return super.convertCrawlingPath(path);
        }

        @Override
        public boolean hasUnsupportedScheme(final String path) {
            return super.hasUnsupportedScheme(path);
        }
    }

    @Test
    public void test_crawlingConfigInternal_encodesPath() {
        assertEquals("https://example.com/%E3%81%82%20b", encodeCrawlingPath("https://example.com/あ b"));
        assertEquals("https://example.com/a%F0%9F%98%80b", encodeCrawlingPath("https://example.com/a\uD83D\uDE00b"));
    }

    @Test
    public void test_crawlingConfig_rejectsUnsupportedScheme() throws Exception {
        final AdminWizardAction action = createInjectedAction();
        final CrawlingConfigForm form = createCrawlingConfigForm("ftps://example.com/");

        // no token is prepared, so these errors are raised before the token is used
        assertUnsupportedPathError(Assertions.assertThrows(ValidationErrorException.class, () -> action.crawlingConfig(form)));
        assertUnsupportedPathError(Assertions.assertThrows(ValidationErrorException.class, () -> action.crawlingConfigNext(form)));
    }

    private void assertUnsupportedPathError(final ValidationErrorException e) {
        final UserMessage message = e.getMessages().silentAccessByIteratorOf("crawlingConfigPath").next();
        assertEquals("constraints.UriType.message", message.getMessageKey().replaceAll("[{}]", ""));
        // the item name in the message, which is left as {0} without it
        assertEquals("labels.crawlingConfigPath", message.getValues()[0]);
    }

    private AdminWizardAction createInjectedAction() throws Exception {
        suppressBindingOf(FessLoginAssist.class);
        // their behaviors are not in the unit test container, and the path is rejected before they are used
        suppressBindingOf(WebConfigService.class);
        suppressBindingOf(FileConfigService.class);
        suppressBindingOf(ScheduledJobService.class);
        final AdminWizardAction action = new AdminWizardAction() {
            {
                // fess.xml, which defines systemHelper, is not loaded by the unit test container
                systemHelper = new SystemHelper();
            }
        };
        inject(action);
        return action;
    }

    private CrawlingConfigForm createCrawlingConfigForm(final String path) {
        final CrawlingConfigForm form = new CrawlingConfigForm();
        form.crawlingConfigName = "test";
        form.crawlingConfigPath = path;
        return form;
    }

    // Returns the encoded path crawlingConfigInternal passes to convertCrawlingPath, and stops before anything is stored
    private String encodeCrawlingPath(final String path) {
        final AdminWizardAction action = new AdminWizardAction() {
            @Override
            protected String convertCrawlingPath(final String encodedPath) {
                throw new IllegalStateException(encodedPath);
            }
        };
        final CrawlingConfigForm form = new CrawlingConfigForm();
        form.crawlingConfigName = "test";
        form.crawlingConfigPath = path;
        try {
            action.crawlingConfigInternal(form);
        } catch (final IllegalStateException e) {
            return e.getMessage();
        }
        return null;
    }

    @Test
    public void test_startCrawlerJobs_skipsDisabledJob() {
        final List<String> startedJobs = new ArrayList<>();

        assertTrue(startCrawlerJobs(createJob("job1", false, startedJobs), createJob("job2", true, startedJobs)));
        assertEquals(List.of("job2"), startedJobs);
    }

    @Test
    public void test_startCrawlerJobs_continuesAfterFailure() {
        final List<String> startedJobs = new ArrayList<>();
        final ScheduledJob failingJob = new ScheduledJob() {
            @Override
            public void start() {
                throw new IllegalStateException("already unscheduled");
            }
        };
        failingJob.setId("job1");
        failingJob.setAvailable(true);

        assertTrue(startCrawlerJobs(failingJob, createJob("job2", true, startedJobs)));
        assertEquals(List.of("job2"), startedJobs);
        assertFalse(startCrawlerJobs(failingJob));
    }

    @Test
    public void test_startCrawlerJobs_noEnabledJob() {
        final List<String> startedJobs = new ArrayList<>();

        assertFalse(startCrawlerJobs(createJob("job1", false, startedJobs)));
        assertTrue(startedJobs.isEmpty());
    }

    private static boolean startCrawlerJobs(final ScheduledJob... jobs) {
        final AdminWizardAction action = new AdminWizardAction();
        action.scheduledJobService = new ScheduledJobService() {
            @Override
            public List<ScheduledJob> getCrawlerJobList() {
                return List.of(jobs);
            }
        };
        return action.startCrawlerJobs();
    }

    private static ScheduledJob createJob(final String id, final boolean available, final List<String> startedJobs) {
        final ScheduledJob scheduledJob = new ScheduledJob() {
            @Override
            public void start() {
                startedJobs.add(getId());
            }
        };
        scheduledJob.setId(id);
        scheduledJob.setAvailable(available);
        return scheduledJob;
    }

    // ==================================================================================
    //                                                            convertCrawlingPath Tests
    //                                                            =========================

    @Test
    public void test_hasUnsupportedScheme() {
        assertTrue(wizardAction.hasUnsupportedScheme("ftps://example.com/"));
        assertTrue(wizardAction.hasUnsupportedScheme("storage://bucket/"));
        assertTrue(wizardAction.hasUnsupportedScheme("htp://example.com/"));
        assertTrue(wizardAction.hasUnsupportedScheme("ftps:\\\\example.com\\"));

        assertFalse(wizardAction.hasUnsupportedScheme("http://example.com/"));
        assertFalse(wizardAction.hasUnsupportedScheme("ftp://example.com/"));
        assertFalse(wizardAction.hasUnsupportedScheme("s3://bucket/"));
        assertFalse(wizardAction.hasUnsupportedScheme("file:///home/user"));
        assertFalse(wizardAction.hasUnsupportedScheme("www.example.com"));
        assertFalse(wizardAction.hasUnsupportedScheme("/home/user"));
        assertFalse(wizardAction.hasUnsupportedScheme("//server/share"));
        assertFalse(wizardAction.hasUnsupportedScheme("C:/Users/test"));
    }

    @Test
    public void test_convertCrawlingPath_http_protocol() {
        assertEquals("http://example.com", wizardAction.convertCrawlingPath("http://example.com"));
        assertEquals("http://example.com/path", wizardAction.convertCrawlingPath("http://example.com/path"));
        assertEquals("http://localhost:8080/app", wizardAction.convertCrawlingPath("http://localhost:8080/app"));
    }

    @Test
    public void test_convertCrawlingPath_https_protocol() {
        assertEquals("https://example.com", wizardAction.convertCrawlingPath("https://example.com"));
        assertEquals("https://secure.example.com/path", wizardAction.convertCrawlingPath("https://secure.example.com/path"));
    }

    @Test
    public void test_convertCrawlingPath_smb_protocol() {
        assertEquals("smb://server/share", wizardAction.convertCrawlingPath("smb://server/share"));
        assertEquals("smb://192.168.1.1/path", wizardAction.convertCrawlingPath("smb://192.168.1.1/path"));
    }

    @Test
    public void test_convertCrawlingPath_smb1_protocol() {
        assertEquals("smb1://server/share", wizardAction.convertCrawlingPath("smb1://server/share"));
        assertEquals("smb1://192.168.1.1/path", wizardAction.convertCrawlingPath("smb1://192.168.1.1/path"));
    }

    @Test
    public void test_convertCrawlingPath_ftp_protocol() {
        assertEquals("ftp://ftp.example.com/path", wizardAction.convertCrawlingPath("ftp://ftp.example.com/path"));
        assertEquals("ftp://192.168.1.1/files", wizardAction.convertCrawlingPath("ftp://192.168.1.1/files"));
    }

    @Test
    public void test_convertCrawlingPath_s3_protocol() {
        assertEquals("s3://bucket/path", wizardAction.convertCrawlingPath("s3://bucket/path"));
        assertEquals("s3://my-bucket/folder/file.txt", wizardAction.convertCrawlingPath("s3://my-bucket/folder/file.txt"));
        assertEquals("s3://bucket/", wizardAction.convertCrawlingPath("s3://bucket/"));
        assertEquals("s3://my-bucket-name/deep/nested/path/file.txt",
                wizardAction.convertCrawlingPath("s3://my-bucket-name/deep/nested/path/file.txt"));
    }

    @Test
    public void test_convertCrawlingPath_gcs_protocol() {
        assertEquals("gcs://bucket/path", wizardAction.convertCrawlingPath("gcs://bucket/path"));
        assertEquals("gcs://my-bucket/folder/file.txt", wizardAction.convertCrawlingPath("gcs://my-bucket/folder/file.txt"));
        assertEquals("gcs://bucket/", wizardAction.convertCrawlingPath("gcs://bucket/"));
        assertEquals("gcs://my-bucket-name/deep/nested/path/file.txt",
                wizardAction.convertCrawlingPath("gcs://my-bucket-name/deep/nested/path/file.txt"));
    }

    @Test
    public void test_convertCrawlingPath_www_prefix() {
        assertEquals("http://www.example.com", wizardAction.convertCrawlingPath("www.example.com"));
        assertEquals("http://www.example.com/path", wizardAction.convertCrawlingPath("www.example.com/path"));
    }

    @Test
    public void test_convertCrawlingPath_double_slash_prefix() {
        assertEquals("file:////server/share", wizardAction.convertCrawlingPath("//server/share"));
        assertEquals("file:////192.168.1.1/path", wizardAction.convertCrawlingPath("//192.168.1.1/path"));
    }

    @Test
    public void test_convertCrawlingPath_single_slash_prefix() {
        assertEquals("file:/home/user", wizardAction.convertCrawlingPath("/home/user"));
        assertEquals("file:/var/log/app.log", wizardAction.convertCrawlingPath("/var/log/app.log"));
    }

    @Test
    public void test_convertCrawlingPath_windows_path() {
        assertEquals("file:/C:/Users/test", wizardAction.convertCrawlingPath("C:\\Users\\test"));
        assertEquals("file:/D:/Data/files", wizardAction.convertCrawlingPath("D:\\Data\\files"));
    }

    @Test
    public void test_convertCrawlingPath_file_protocol() {
        assertEquals("file:/path/to/file", wizardAction.convertCrawlingPath("file:/path/to/file"));
        assertEquals("file:///home/user", wizardAction.convertCrawlingPath("file:///home/user"));
    }

    @Test
    public void test_convertCrawlingPath_s3_not_converted() {
        // S3 paths should be returned as-is, not converted
        String s3Path = "s3://my-bucket/path/to/object";
        assertEquals(s3Path, wizardAction.convertCrawlingPath(s3Path));

        // Verify it's not being converted to file: protocol
        assertFalse(wizardAction.convertCrawlingPath(s3Path).startsWith("file:"));
    }

    @Test
    public void test_convertCrawlingPath_gcs_not_converted() {
        // GCS paths should be returned as-is, not converted
        String gcsPath = "gcs://my-bucket/path/to/object";
        assertEquals(gcsPath, wizardAction.convertCrawlingPath(gcsPath));

        // Verify it's not being converted to file: protocol
        assertFalse(wizardAction.convertCrawlingPath(gcsPath).startsWith("file:"));
    }

    @Test
    public void test_convertCrawlingPath_s3_various_formats() {
        // Various S3 bucket and path formats
        assertEquals("s3://bucket/", wizardAction.convertCrawlingPath("s3://bucket/"));
        assertEquals("s3://my-bucket/", wizardAction.convertCrawlingPath("s3://my-bucket/"));
        assertEquals("s3://bucket.with.dots/path", wizardAction.convertCrawlingPath("s3://bucket.with.dots/path"));
        assertEquals("s3://bucket-with-dashes/path", wizardAction.convertCrawlingPath("s3://bucket-with-dashes/path"));
        assertEquals("s3://123bucket/path", wizardAction.convertCrawlingPath("s3://123bucket/path"));
    }

    @Test
    public void test_convertCrawlingPath_gcs_various_formats() {
        // Various GCS bucket and path formats
        assertEquals("gcs://bucket/", wizardAction.convertCrawlingPath("gcs://bucket/"));
        assertEquals("gcs://my-bucket/", wizardAction.convertCrawlingPath("gcs://my-bucket/"));
        assertEquals("gcs://bucket.with.dots/path", wizardAction.convertCrawlingPath("gcs://bucket.with.dots/path"));
        assertEquals("gcs://bucket-with-dashes/path", wizardAction.convertCrawlingPath("gcs://bucket-with-dashes/path"));
        assertEquals("gcs://bucket_with_underscores/path", wizardAction.convertCrawlingPath("gcs://bucket_with_underscores/path"));
    }

    @Test
    public void test_convertCrawlingPath_s3_with_special_characters() {
        // S3 paths with special characters in object keys
        assertEquals("s3://bucket/path/file%20with%20spaces.txt",
                wizardAction.convertCrawlingPath("s3://bucket/path/file%20with%20spaces.txt"));
        assertEquals("s3://bucket/path/ファイル.txt", wizardAction.convertCrawlingPath("s3://bucket/path/ファイル.txt"));
    }

    @Test
    public void test_convertCrawlingPath_gcs_with_special_characters() {
        // GCS paths with special characters in object keys
        assertEquals("gcs://bucket/path/file%20with%20spaces.txt",
                wizardAction.convertCrawlingPath("gcs://bucket/path/file%20with%20spaces.txt"));
        assertEquals("gcs://bucket/path/ファイル.txt", wizardAction.convertCrawlingPath("gcs://bucket/path/ファイル.txt"));
    }
}
