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
package org.codelibs.fess.opensearch.client;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

import org.apache.logging.log4j.Level;
import org.codelibs.fesen.opensearch.OpenSearchStatusException;
import org.codelibs.fesen.opensearch.core.rest.RestStatus;
import org.codelibs.fesen.opensearch.transport.client.AdminClient;
import org.codelibs.fesen.opensearch.transport.client.Client;
import org.codelibs.fesen.opensearch.transport.client.IndicesAdminClient;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

public class SearchEngineClientRebuildTest extends UnitFessTestCase {

    private TestSearchEngineClient testClient;

    private Set<String> allTargetPrefixes() {
        return Set.of("fess_config", "fess_user", "fess_log");
    }

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        final TestFessConfig fessConfig = new TestFessConfig();
        ComponentUtil.setFessConfig(fessConfig);
        testClient = new TestSearchEngineClient();
        testClient.addIndexConfig("fess/doc");
        testClient.addIndexConfig("fess_config.scheduled_job/scheduled_job");
        testClient.addIndexConfig("fess_config.access_token/access_token");
        testClient.addIndexConfig("fess_user.user/user");
        testClient.addIndexConfig("fess_log.search_log/search_log");
    }

    @Override
    protected void tearDown(TestInfo testInfo) throws Exception {
        ComponentUtil.setFessConfig(null);
        super.tearDown(testInfo);
    }

    // ==========================================================================
    // addMapping overload delegation
    // ==========================================================================

    @Test
    public void test_addMapping_threeArgDelegatesToFourArgWithLoadBulkDataTrue() {
        testClient.addMapping("fess_config.scheduled_job", "scheduled_job", "fess_config.scheduled_job");

        assertEquals(1, testClient.addMappingCalls.size());
        assertEquals("fess_config.scheduled_job", testClient.addMappingCalls.get(0)[0]);
        assertEquals("scheduled_job", testClient.addMappingCalls.get(0)[1]);
        assertEquals("fess_config.scheduled_job", testClient.addMappingCalls.get(0)[2]);
        assertTrue(testClient.lastLoadBulkData);
    }

    @Test
    public void test_addMapping_fourArgWithLoadBulkDataFalse() {
        testClient.addMapping("fess_config.scheduled_job", "scheduled_job", "fess_config.scheduled_job", false);

        assertEquals(1, testClient.addMappingCalls.size());
        assertFalse(testClient.lastLoadBulkData);
    }

    @Test
    public void test_addMapping_fourArgWithLoadBulkDataTrue() {
        testClient.addMapping("fess_config.scheduled_job", "scheduled_job", "fess_config.scheduled_job", true);

        assertEquals(1, testClient.addMappingCalls.size());
        assertTrue(testClient.lastLoadBulkData);
    }

    // ==========================================================================
    // insertBulkData with createOnly parameter
    // ==========================================================================

    @Test
    public void test_insertBulkData_createOnlyFalse() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        testClient.insertBulkData(fessConfig, "fess_config.scheduled_job", "test.bulk", false);

        assertEquals(1, testClient.insertBulkDataCalls.size());
        assertFalse(testClient.lastCreateOnly);
    }

    @Test
    public void test_insertBulkData_createOnlyTrue() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        testClient.insertBulkData(fessConfig, "fess_config.scheduled_job", "test.bulk", true);

        assertEquals(1, testClient.insertBulkDataCalls.size());
        assertTrue(testClient.lastCreateOnly);
    }

    // ==========================================================================
    // reindexConfigIndices - full rebuild flow
    // ==========================================================================

    @Test
    public void test_reindexConfigIndices_skipsDocIndex() {
        testClient.existsIndexResult = true;
        testClient.documentCount = 10;
        testClient.aliasCount = 2;

        testClient.reindexConfigIndices(false, allTargetPrefixes());

        // "fess" (DOC_INDEX) should never appear in created or reindexed indices
        for (final String index : testClient.createdIndices) {
            assertFalse(index.equals("fess"), "DOC_INDEX 'fess' should be skipped");
        }
    }

    @Test
    public void test_reindexConfigIndices_missingIndexCreatesNew() {
        testClient.existsIndexResult = false;
        testClient.createIndexResult = true;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        assertTrue(result);
        // Should have created 4 indices (config x2, user x1, log x1)
        assertEquals(4, testClient.createdIndices.size());
        // Should have called addMapping for each created index
        assertEquals(4, testClient.addMappingCalls.size());
        // Each index is created by the request that takes its aliases
        assertEquals(4, testClient.indicesCreatedWithAliases.size());
        // No reindex calls since indices are new
        assertEquals(0, testClient.reindexPairs.size());
    }

    @Test
    public void test_reindexConfigIndices_keepsSessionIndex() {
        testClient.addIndexConfig("fess_config.session/session");

        assertTrue(testClient.reindexConfigIndices(true, allTargetPrefixes()));

        // the sessions are written while the rebuild runs, so their index is neither copied nor deleted
        assertTrue(testClient.createdIndices.stream().noneMatch(index -> index.startsWith("fess_config.session")),
                testClient.createdIndices.toString());
        assertTrue(testClient.deletedIndices.stream().noneMatch(index -> index.startsWith("fess_config.session")),
                testClient.deletedIndices.toString());
        assertTrue(testClient.reindexPairs.stream().noneMatch(pair -> pair[0].startsWith("fess_config.session")));
        // the other indices are still rebuilt
        assertEquals(8, testClient.reindexPairs.size());
    }

    @Test
    public void test_reindexConfigIndices_keepsCoordinatorIndex() {
        testClient.addIndexConfig("fess_config.coordinator/coordinator");

        assertTrue(testClient.reindexConfigIndices(true, allTargetPrefixes()));

        // every node writes its heartbeat to it, and it holds the lock of the rebuild
        assertTrue(testClient.createdIndices.stream().noneMatch(index -> index.startsWith("fess_config.coordinator")),
                testClient.createdIndices.toString());
        assertTrue(testClient.deletedIndices.stream().noneMatch(index -> index.startsWith("fess_config.coordinator")),
                testClient.deletedIndices.toString());
        assertEquals(8, testClient.reindexPairs.size());
    }

    @Test
    public void test_reindexConfigIndices_createsMissingSessionIndex() {
        testClient.addIndexConfig("fess_config.session/session");
        testClient.existsIndexResult = false;

        assertTrue(testClient.reindexConfigIndices(false, allTargetPrefixes()));

        assertTrue(testClient.createdIndices.contains("fess_config.session"), testClient.createdIndices.toString());
    }

    @Test
    public void test_reindexConfigIndices_normalRebuildFlow() {
        testClient.existsIndexResult = true;
        testClient.createIndexResult = true;
        testClient.deleteIndexResult = true;
        testClient.reindexResult = true;
        testClient.documentCount = 10;
        testClient.aliasCount = 2;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        assertTrue(result);
        assertEquals("4 indices × 2 creates each (backup + rebuild)", 8, testClient.createdIndices.size());
        assertEquals("4 indices × 2 reindexes each (to backup + from backup)", 8, testClient.reindexPairs.size());
        assertEquals("4 indices × 2 deletes each (old + backup)", 8, testClient.deletedIndices.size());
    }

    @Test
    public void test_reindexConfigIndices_returnsFalseWhenIndexFails() {
        testClient.existsIndexResult = true;
        testClient.createIndexResult = false;
        testClient.documentCount = 10;
        testClient.aliasCount = 2;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        assertFalse(result);
    }

    @Test
    public void test_reindexConfigIndices_returnsTrueWhenAllSucceed() {
        testClient.existsIndexResult = true;
        testClient.createIndexResult = true;
        testClient.deleteIndexResult = true;
        testClient.reindexResult = true;
        testClient.documentCount = 10;
        testClient.aliasCount = 2;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        assertTrue(result);
    }

    @Test
    public void test_reindexConfigIndices_loadBulkDataTrue() {
        testClient.existsIndexResult = true;
        testClient.createIndexResult = true;
        testClient.deleteIndexResult = true;
        testClient.reindexResult = true;
        testClient.documentCount = 10;

        final boolean result = testClient.reindexConfigIndices(true, allTargetPrefixes());

        assertTrue(result);
        // During rebuild, addMapping is always called with loadBulkData=false
        // because bulk data is loaded separately with createOnly=true via insertBulkData.
        for (final String[] call : testClient.addMappingCalls) {
            assertNotNull(call);
        }
        // The loadBulkData=true path triggers getResourcePath + ResourceUtil.isExist checks.
        // In test environment resource files don't exist, so insertBulkData won't be called,
        // but the overall flow should still succeed.
        assertTrue(testClient.calledMethods.contains("addMapping"));
    }

    @Test
    public void test_reindexConfigIndices_loadBulkDataIsReadFromTheResourceType() {
        // the plugin-less types keep their definitions in _vanilla, and cloud is reported as vanilla
        final String[][] types = { { "cloud", "vanilla" }, { "aws", "vanilla" }, { "vanilla", "vanilla" }, { "default", "default" },
                { "opensearch", "opensearch" }, { "", "" } };
        for (final String[] type : types) {
            final TestFessConfig fessConfig = new TestFessConfig();
            fessConfig.fesenType = type[0];
            fessConfig.appExtensionNames = "ext";
            ComponentUtil.setFessConfig(fessConfig);
            final TestSearchEngineClient client = new TestSearchEngineClient();
            client.addIndexConfig("fess_config.scheduled_job/scheduled_job");

            assertTrue(type[0], client.reindexConfigIndices(true, allTargetPrefixes()));

            // the alias files of the index, its bulk data file, and the one of the app extension
            assertEquals(type[0], List.of(type[1], type[1], type[1]), client.resourceTypes);
        }
    }

    @Test
    public void test_reindexConfigIndices_loadBulkDataFalse() {
        testClient.existsIndexResult = true;
        testClient.createIndexResult = true;
        testClient.deleteIndexResult = true;
        testClient.reindexResult = true;
        testClient.documentCount = 10;
        testClient.aliasCount = 2;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        assertTrue(result);
        // With loadBulkData=false, the bulk data loading block is skipped entirely
        assertEquals(0, testClient.insertBulkDataCalls.size());
    }

    // ==========================================================================
    // reindexConfigIndices - index filtering
    // ==========================================================================

    @Test
    public void test_reindexConfigIndices_onlyConfigTarget() {
        testClient.existsIndexResult = true;
        testClient.createIndexResult = true;
        testClient.deleteIndexResult = true;
        testClient.reindexResult = true;
        testClient.documentCount = 10;
        testClient.aliasCount = 2;

        final Set<String> configOnly = Set.of("fess_config");
        final boolean result = testClient.reindexConfigIndices(false, configOnly);

        assertTrue(result);
        // Only fess_config indices should be rebuilt (2 config indices: scheduled_job, access_token)
        // Each creates 2 indices (backup + rebuild) = 4 creates
        assertEquals("Only fess_config indices should be rebuilt", 4, testClient.createdIndices.size());
        // Verify no user/log indices were touched
        for (final String index : testClient.createdIndices) {
            assertFalse(index.contains("fess_user"), "fess_user should not be rebuilt");
            assertFalse(index.contains("fess_log"), "fess_log should not be rebuilt");
        }
    }

    @Test
    public void test_reindexConfigIndices_emptyTargetDoesNothing() {
        testClient.existsIndexResult = true;
        testClient.createIndexResult = true;

        final Set<String> empty = Set.of();
        final boolean result = testClient.reindexConfigIndices(false, empty);

        assertTrue(result);
        assertEquals("No indices should be created with empty targets", 0, testClient.createdIndices.size());
        assertEquals("No reindex should occur with empty targets", 0, testClient.reindexPairs.size());
    }

    // ==========================================================================
    // reindexConfigIndices - error handling
    // ==========================================================================

    @Test
    public void test_reindexConfigIndices_backupCreationFailureContinues() {
        testClient.existsIndexResult = true;
        testClient.documentCount = 10;
        testClient.aliasCount = 2;
        // First createIndex (backup) fails
        testClient.createIndexResult = false;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        assertFalse(result);
        // Should still attempt all indices (4 config indices)
        assertEquals(4, testClient.createdIndices.size());
    }

    @Test
    public void test_reindexConfigIndices_reindexToBackupFailureCleansUp() {
        testClient.existsIndexResult = true;
        testClient.createIndexResult = true;
        testClient.reindexResult = false;
        testClient.documentCount = 10;
        testClient.aliasCount = 2;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        assertFalse(result);
        // Should delete backup indices when reindex fails
        assertTrue(testClient.deletedIndices.size() > 0, "Backup indices should be cleaned up");
    }

    @Test
    public void test_reindexConfigIndices_documentCountMismatch() {
        testClient.existsIndexResult = true;
        testClient.createIndexResult = true;
        testClient.reindexResult = true;
        testClient.aliasCount = 2;
        // Source count is 10, but backup count will be different
        testClient.documentCount = 10;
        testClient.backupDocumentCount = 5;
        testClient.useBackupDocumentCount = true;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        assertFalse(result);
        // Backup indices should be cleaned up on count mismatch
        assertTrue(testClient.deletedIndices.size() > 0);
    }

    @Test
    public void test_reindexConfigIndices_deleteFailureAfterRebuild() {
        testClient.existsIndexResult = true;
        testClient.createIndexResult = true;
        testClient.reindexResult = true;
        testClient.deleteIndexResult = false;
        testClient.documentCount = 10;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        // Even if delete fails, the rebuild itself succeeded (aliases are recreated)
        assertTrue(result);
    }

    @Test
    public void test_reindexConfigIndices_newIndexCreationFailureCleansUp() {
        testClient.existsIndexResult = true;
        testClient.reindexResult = true;
        testClient.deleteIndexResult = true;
        testClient.documentCount = 10;
        testClient.aliasCount = 2;
        // First createIndex (backup) succeeds, second (new) fails
        testClient.createIndexFailOnNth = 2;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        assertFalse(result);
        // Backup should be cleaned up
        assertTrue(testClient.deletedIndices.size() > 0, "Backup indices should be cleaned up");
    }

    @Test
    public void test_reindexConfigIndices_restoreFailureKeepsBackup() {
        testClient.documentCount = 10;
        // First reindex (to backup) succeeds, second (from backup) fails
        testClient.reindexFailOnNth = 2;

        assertRestoreFailureKeepsBackups();
    }

    @Test
    public void test_reindexConfigIndices_restoreExceptionKeepsBackup() {
        testClient.documentCount = 10;
        // The client reports a timeout by throwing instead of returning false
        testClient.reindexThrowOnNth = 2;

        assertRestoreFailureKeepsBackups();
    }

    @Test
    public void test_reindexConfigIndices_restoreCountMismatchKeepsBackup() {
        testClient.documentCount = 10;
        testClient.restoredDocumentCount = 9L;

        assertRestoreFailureKeepsBackups();
    }

    @Test
    public void test_reindexConfigIndices_restoreCountUnknownKeepsBackup() {
        testClient.documentCount = 10;
        testClient.restoredDocumentCount = -1L;

        assertRestoreFailureKeepsBackups();
    }

    @Test
    public void test_reindexConfigIndices_restoreCountHigherKeepsBackupWithoutError() {
        testClient.documentCount = 10;
        // Documents written while restoring, such as search logs
        testClient.restoredDocumentCount = 11L;

        final LogCapturingAppender appender = LogCapturingAppender.attach(SearchEngineClient.class);
        try {
            final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

            assertFalse(result);
            for (final String deleted : testClient.deletedIndices) {
                assertFalse(deleted.contains(".backup."), "Backup must be kept: " + deleted);
            }
            // Nothing is known to be missing, so no notification is sent, but the backup is still named
            assertEquals(0, appender.eventsOnThisThreadAt(Level.ERROR).size());
            assertEquals(4,
                    appender.eventsOnThisThreadAt(Level.WARN)
                            .stream()
                            .map(event -> event.getMessage().getFormattedMessage())
                            .filter(message -> message.contains(".backup."))
                            .count());
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_reindexConfigIndices_recreateExceptionKeepsBackupWithError() {
        testClient.documentCount = 10;
        // createIndex throws, for example while ConfigSync is unavailable
        testClient.createIndexThrowOnNth = 2;

        final LogCapturingAppender appender = LogCapturingAppender.attach(SearchEngineClient.class);
        try {
            final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

            assertFalse(result);
            for (final String deleted : testClient.deletedIndices) {
                assertFalse(deleted.contains(".backup."), "Backup must be kept: " + deleted);
            }
            final List<String> errors =
                    appender.eventsOnThisThreadAt(Level.ERROR).stream().map(event -> event.getMessage().getFormattedMessage()).toList();
            assertEquals(4, errors.size());
            assertTrue(errors.stream().allMatch(message -> message.contains("Keeping backup: ")), errors.toString());
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_reindexConfigIndices_missingMappingOfRecreatedIndexRestoresAndKeepsBackup() {
        testClient.documentCount = 10;
        // Restoring into an unmapped index gives the right counts with guessed field types
        testClient.recreatedMappingMissing = true;

        assertRestoreFailureKeepsBackups();
        // Restored anyway: an empty index would be filled with the default data, and nothing else, by the next job
        assertEquals(8, testClient.reindexPairs.size());
    }

    @Test
    public void test_reindexConfigIndices_mappingLookupFailureRestoresAndKeepsBackup() {
        testClient.documentCount = 10;
        testClient.recreatedMappingLookupFails = true;

        assertRestoreFailureKeepsBackups();
        assertEquals(8, testClient.reindexPairs.size());
    }

    @Test
    public void test_reindexConfigIndices_missingMappingOfBackupKeepsOriginal() {
        testClient.documentCount = 10;
        testClient.backupMappingMissing = true;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        assertFalse(result);
        assertEquals(0, testClient.reindexPairs.size());
        // the four unusable backups are removed, the originals are not touched
        assertEquals(4, testClient.deletedIndices.size());
        for (final String deleted : testClient.deletedIndices) {
            assertTrue(deleted.contains(".backup."), "Original must be kept: " + deleted);
        }
    }

    @Test
    public void test_reindexConfigIndices_unknownSourceCountKeepsIndex() {
        // Without the source count neither the backup nor the restore can be verified
        testClient.documentCountError = true;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        assertFalse(result);
        assertEquals(0, testClient.createdIndices.size());
        assertEquals(0, testClient.deletedIndices.size());
    }

    private void assertRestoreFailureKeepsBackups() {
        final LogCapturingAppender appender = LogCapturingAppender.attach(SearchEngineClient.class);
        try {
            final boolean result = testClient.reindexConfigIndices(true, allTargetPrefixes());

            assertFalse(result);
            for (final String deleted : testClient.deletedIndices) {
                assertFalse(deleted.contains(".backup."), "Backup must be kept: " + deleted);
            }
            final List<String> rebuilt =
                    List.of("fess_config.scheduled_job", "fess_config.access_token", "fess_user.user", "fess_log.search_log");
            // Aliases are created with the index, so it stays reachable
            assertEquals(rebuilt, testClient.indicesCreatedWithAliases);
            // Bulk data would recreate the admin user with the initial password
            assertEquals(0, testClient.insertBulkDataCalls.size());
            // The operator is told which index holds the documents
            final List<String> errors =
                    appender.eventsOnThisThreadAt(Level.ERROR).stream().map(event -> event.getMessage().getFormattedMessage()).toList();
            assertEquals(rebuilt.size(), errors.size());
            for (int i = 0; i < rebuilt.size(); i++) {
                assertTrue(errors.get(i).contains(rebuilt.get(i) + ".backup."), errors.get(i));
            }
        } finally {
            appender.detach();
        }
    }

    // ==========================================================================
    // reindexConfigIndices - same-name recreation flow
    // ==========================================================================

    @Test
    public void test_reindexConfigIndices_recreatesWithSameName() {
        testClient.existsIndexResult = true;
        testClient.createIndexResult = true;
        testClient.deleteIndexResult = true;
        testClient.reindexResult = true;
        testClient.documentCount = 10;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        assertTrue(result);
        // Verify that each index is recreated with its original name (not .rebuild.xxx)
        for (final String index : testClient.createdIndices) {
            assertFalse(index.contains(".rebuild."), "Index should not contain .rebuild.: " + index);
        }
        // Verify reindex targets are original names (not .rebuild.xxx)
        for (final String[] pair : testClient.reindexPairs) {
            assertFalse(pair[1].contains(".rebuild."), "Reindex target should not contain .rebuild.: " + pair[1]);
        }
    }

    @Test
    public void test_reindexConfigIndices_deletesOldBeforeRecreate() {
        testClient.existsIndexResult = true;
        testClient.createIndexResult = true;
        testClient.deleteIndexResult = true;
        testClient.reindexResult = true;
        testClient.documentCount = 10;

        final boolean result = testClient.reindexConfigIndices(false, allTargetPrefixes());

        assertTrue(result);
        // For each of 4 indices: delete old + delete backup = 8 deletes
        assertEquals(8, testClient.deletedIndices.size());
        // Verify original index names appear in deleted list (old index deletion at step 3)
        boolean foundOriginalDelete = false;
        for (final String deleted : testClient.deletedIndices) {
            if (!deleted.contains(".backup.") && !deleted.contains(".rebuild.")) {
                foundOriginalDelete = true;
                break;
            }
        }
        assertTrue(foundOriginalDelete, "Original index should be deleted before recreate");
    }

    @Test
    public void test_reindexConfigIndices_backupKeptOnRecreateFailure() {
        testClient.existsIndexResult = true;
        testClient.reindexResult = true;
        testClient.deleteIndexResult = true;
        testClient.documentCount = 10;
        // First createIndex (backup) succeeds, second (recreate) fails
        testClient.createIndexFailOnNth = 2;

        final LogCapturingAppender appender = LogCapturingAppender.attach(SearchEngineClient.class);
        final List<String> errors;
        final boolean result;
        try {
            result = testClient.reindexConfigIndices(false, allTargetPrefixes());
            errors = appender.eventsOnThisThreadAt(Level.ERROR).stream().map(event -> event.getMessage().getFormattedMessage()).toList();
        } finally {
            appender.detach();
        }

        assertFalse(result);
        // Backup should NOT be deleted when recreate fails (kept for recovery)
        boolean backupDeleted = false;
        for (final String deleted : testClient.deletedIndices) {
            if (deleted.contains(".backup.")) {
                backupDeleted = true;
                break;
            }
        }
        assertFalse(backupDeleted, "Backup should be kept for recovery when recreate fails");
        // The backup holds the only copy, so the operator has to be told
        assertEquals(4, errors.size());
        assertTrue(errors.stream().allMatch(message -> message.contains(".backup.")), errors.toString());
    }

    @Test
    public void test_reindexConfigIndices_noSwitchAliasesCalled() {
        testClient.existsIndexResult = true;
        testClient.createIndexResult = true;
        testClient.deleteIndexResult = true;
        testClient.reindexResult = true;
        testClient.documentCount = 10;

        testClient.reindexConfigIndices(false, allTargetPrefixes());

        // switchAliases should NOT be called in the new same-name recreation flow
        assertEquals(0, testClient.switchAliasesCalls.size());
        assertFalse(testClient.calledMethods.contains("switchAliases"));
    }

    // ==========================================================================
    // reindexConfigIndices - writes to the user indices while they are rebuilt
    // ==========================================================================

    @Test
    public void test_reindexConfigIndices_blocksWritesToUserIndexWhileRebuilding() {
        testClient.documentCount = 10;
        testClient.addIndexConfig("fess_user.role/role");
        testClient.addIndexConfig("fess_user.group/group");
        testClient.addIndexConfig("fess_user.passkey/passkey");

        assertTrue(testClient.reindexConfigIndices(false, allTargetPrefixes()));

        // only the user indices: the system itself writes to the configuration and log indices all the time
        final List<String> userIndices = List.of("fess_user.user", "fess_user.role", "fess_user.group", "fess_user.passkey");
        assertEquals(userIndices, testClient.blockedIndices);
        // the block went with each deleted index
        assertEquals(List.of(), testClient.unblockedIndices);
        final List<String> operations = testClient.operations;
        final int blocked = operations.indexOf("block:fess_user.user");
        // blocked before the count and the copy, so what they see cannot change afterwards
        assertTrue(blocked < operations.indexOf("count:fess_user.user"), operations.toString());
    }

    @Test
    public void test_reindexConfigIndices_doesNotUnblockDeletedUserIndex() {
        testClient.documentCount = 10;
        // the original is deleted, and creating it again fails
        testClient.createIndexFailOnNth = 2;

        assertFalse(testClient.reindexConfigIndices(false, allTargetPrefixes()));

        assertEquals(List.of("fess_user.user"), testClient.blockedIndices);
        assertEquals(List.of(), testClient.unblockedIndices);
    }

    // the responses of OpenSearch 3.10.1 to PUT /<index>/_block/write
    @Test
    public void test_isWriteBlockAdded() {
        assertTrue(SearchEngineClient.isWriteBlockAdded(
                Map.of("acknowledged", true, "shards_acknowledged", true, "indices", List.of(Map.of("name", "a", "blocked", true)))));
        // blocked already, as after a rebuild that Fess did not finish
        assertTrue(SearchEngineClient.isWriteBlockAdded(Map.of("acknowledged", true, "shards_acknowledged", false, "indices", List.of())));
        // a shard did not confirm the block
        assertFalse(SearchEngineClient.isWriteBlockAdded(
                Map.of("acknowledged", true, "shards_acknowledged", false, "indices", List.of(Map.of("name", "a", "blocked", false)))));
        assertFalse(
                SearchEngineClient.isWriteBlockAdded(Map.of("acknowledged", false, "shards_acknowledged", false, "indices", List.of())));
        assertFalse(SearchEngineClient.isWriteBlockAdded(Map.of()));
    }

    @Test
    public void test_unblockWrites_missingIndexIsNotAnError() {
        assertEquals(0, errorsOfUnblockWrites(RestStatus.NOT_FOUND));
    }

    @Test
    public void test_unblockWrites_failureIsAnError() {
        assertEquals(1, errorsOfUnblockWrites(RestStatus.SERVICE_UNAVAILABLE));
    }

    private int errorsOfUnblockWrites(final RestStatus status) {
        final IndicesAdminClient indices = proxy(IndicesAdminClient.class, name -> {
            throw new OpenSearchStatusException(name, status, (Throwable) null);
        });
        final AdminClient admin = proxy(AdminClient.class, name -> indices);
        final SearchEngineClient searchEngineClient = new SearchEngineClient() {
            {
                client = proxy(Client.class, name -> admin);
            }
        };
        final LogCapturingAppender appender = LogCapturingAppender.attach(SearchEngineClient.class);
        try {
            searchEngineClient.unblockWrites("fess_user.user");
            return appender.eventsOnThisThreadAt(Level.ERROR).size();
        } finally {
            appender.detach();
        }
    }

    private static <T> T proxy(final Class<T> type, final Function<String, Object> handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (instance, method, args) -> handler.apply(method.getName())));
    }

    @Test
    public void test_reindexConfigIndices_keepsUserIndexWhenWritesCannotBeBlocked() {
        testClient.documentCount = 10;
        testClient.blockWritesResult = false;

        assertFalse(testClient.reindexConfigIndices(false, allTargetPrefixes()));

        assertFalse(testClient.deletedIndices.contains("fess_user.user"), testClient.deletedIndices.toString());
        assertTrue(testClient.createdIndices.stream().noneMatch(name -> name.startsWith("fess_user.")),
                testClient.createdIndices.toString());
        // a refused request may still have left the block on some shards
        assertEquals(List.of("fess_user.user"), testClient.unblockedIndices);
        // the other indices are rebuilt as usual
        assertEquals(6, testClient.reindexPairs.size());
    }

    @Test
    public void test_reindexConfigIndices_unblocksUserIndexWhenCopyThrows() {
        testClient.documentCount = 10;
        testClient.reindexThrowOnNth = 1;

        assertFalse(testClient.reindexConfigIndices(false, allTargetPrefixes()));

        assertEquals(List.of("fess_user.user"), testClient.unblockedIndices);
    }

    @Test
    public void test_reindexConfigIndices_unblocksUserIndexWhenCopyFails() {
        testClient.documentCount = 10;
        testClient.reindexResult = false;

        assertFalse(testClient.reindexConfigIndices(false, allTargetPrefixes()));

        assertEquals(List.of("fess_user.user"), testClient.unblockedIndices);
    }

    @Test
    public void test_reindexConfigIndices_unblocksUserIndexWhenItCannotBeDeleted() {
        testClient.documentCount = 10;
        testClient.deleteIndexResult = false;
        // creating an index that still exists fails
        testClient.createIndexFailOnNth = 2;

        assertFalse(testClient.reindexConfigIndices(false, allTargetPrefixes()));

        assertEquals(List.of("fess_user.user"), testClient.unblockedIndices);
    }

    // ==========================================================================
    // aliases of the rebuilt indices
    // ==========================================================================

    @Test
    public void test_reindexConfigIndices_recreatesAnIndexWithItsAliases() {
        assertTrue(testClient.reindexConfigIndices(false, Set.of("fess_config", "fess_user", "fess_log")));

        // Fess stopped during the copy back would otherwise leave an index that Admin > Backup skips
        assertCreatedBeforeRestore("fess_config.access_token", "[fess_basic_config, fess_config]");
        assertCreatedBeforeRestore("fess_user.user", "[fess_user]");
        assertCreatedBeforeRestore("fess_log.search_log", "[]");
        // a backup index in an alias would be read by Admin > Backup as well
        assertTrue(testClient.operations.stream()
                .filter(op -> op.startsWith("create:") && op.contains(".backup."))
                .allMatch(op -> op.endsWith(":[]")), testClient.operations.toString());
    }

    @Test
    public void test_reindexConfigIndices_createsAMissingIndexWithItsAliases() {
        testClient.existsIndexResult = false;

        assertTrue(testClient.reindexConfigIndices(false, Set.of("fess_config", "fess_user")));

        assertTrue(testClient.operations.contains("create:fess_config.access_token:[fess_basic_config, fess_config]"),
                testClient.operations.toString());
        assertTrue(testClient.operations.contains("create:fess_user.user:[fess_user]"), testClient.operations.toString());
    }

    private void assertCreatedBeforeRestore(final String indexName, final String aliases) {
        final int created = testClient.operations.indexOf("create:" + indexName + ":" + aliases);
        assertTrue(created >= 0, testClient.operations.toString());
        final int restored = testClient.operations.stream()
                .filter(op -> op.startsWith("reindex:" + indexName + ".backup.") && op.endsWith(">" + indexName))
                .map(testClient.operations::indexOf)
                .findFirst()
                .orElse(-1);
        assertTrue(created < restored, testClient.operations.toString());
    }

    // ==========================================================================
    // getDocumentCount and getAliasCount edge cases
    // ==========================================================================

    @Test
    public void test_getDocumentCount_returnsNegativeOneOnError() {
        // The real getDocumentCount returns -1 on error; our test double tracks this
        testClient.documentCountError = true;
        final long count = testClient.getDocumentCount("nonexistent_index");
        assertEquals(-1L, count);
    }

    @Test
    public void test_getAliasCount_returnsZeroOnError() {
        // The real getAliasCount returns 0 on error; our test double tracks this
        testClient.aliasCountError = true;
        final int count = testClient.getAliasCount("nonexistent_index");
        assertEquals(0, count);
    }

    // ==========================================================================
    // Test double: TestSearchEngineClient
    // ==========================================================================

    private static class TestSearchEngineClient extends SearchEngineClient {

        // Track method calls
        List<String> calledMethods = new ArrayList<>();

        // Index operations in call order, as "operation:index"
        List<String> operations = new ArrayList<>();
        List<String> blockedIndices = new ArrayList<>();
        List<String> unblockedIndices = new ArrayList<>();
        boolean blockWritesResult = true;

        // Control behavior
        boolean createIndexResult = true;
        boolean deleteIndexResult = true;
        boolean reindexResult = true;
        boolean existsIndexResult = true;
        long documentCount = 10;
        int aliasCount = 2;

        // For simulating backup document count mismatch
        long backupDocumentCount = 10;
        boolean useBackupDocumentCount = false;

        // The count of an index read after it was deleted and recreated, i.e. after the restore
        Long restoredDocumentCount;

        // For simulating post-rebuild alias count difference
        int postRebuildAliasCount = 2;
        boolean usePostRebuildAliasCount = false;

        // For error simulation
        boolean documentCountError = false;
        boolean aliasCountError = false;

        // For nth-call failure simulation
        int createIndexFailOnNth = -1;
        int reindexFailOnNth = -1;
        int reindexThrowOnNth = -1;
        int createIndexThrowOnNth = -1;

        // For simulating a mapping that addMapping failed to apply
        boolean backupMappingMissing = false;
        boolean recreatedMappingMissing = false;
        boolean recreatedMappingLookupFails = false;
        private int createIndexCallCount = 0;
        private int reindexCallCount = 0;

        // Track whether loadBulkData was triggered in reindexConfigIndices
        boolean loadBulkDataTriggered = false;

        // Track specific call arguments
        List<String> createdIndices = new ArrayList<>();
        List<String> deletedIndices = new ArrayList<>();
        List<String[]> reindexPairs = new ArrayList<>();
        List<String[]> addMappingCalls = new ArrayList<>();
        // the indices created by the request that takes their aliases
        List<String> indicesCreatedWithAliases = new ArrayList<>();
        List<String[]> insertBulkDataCalls = new ArrayList<>();
        boolean lastLoadBulkData = false;
        boolean lastCreateOnly = false;
        boolean switchAliasesResult = true;
        List<String[]> switchAliasesCalls = new ArrayList<>();

        // The resource type of each getResourcePath call, in call order
        List<String> resourceTypes = new ArrayList<>();

        // Track which indices "exist" for fine-grained control
        Set<String> existingIndices = new HashSet<>();
        boolean useExistingIndicesSet = false;

        // Track document count calls to distinguish source vs backup
        private int getDocumentCountCallIndex = 0;

        // Track alias count calls to distinguish pre vs post rebuild
        private int getAliasCountCallIndex = 0;

        @Override
        public boolean createIndex(final String index, final String indexName) {
            calledMethods.add("createIndex");
            return recordCreateIndex(indexName, Set.of());
        }

        @Override
        public boolean createIndex(final String index, final String indexName, final String numberOfShards, final String autoExpandReplicas,
                final boolean uploadConfig) {
            calledMethods.add("createIndex5");
            return recordCreateIndex(indexName, Set.of());
        }

        @Override
        protected boolean createIndex(final String index, final String indexName, final String numberOfShards,
                final String autoExpandReplicas, final boolean uploadConfig, final Map<String, Object> aliases) {
            calledMethods.add("createIndex6");
            indicesCreatedWithAliases.add(indexName);
            return recordCreateIndex(indexName, aliases.keySet());
        }

        private boolean recordCreateIndex(final String indexName, final Set<String> aliases) {
            createdIndices.add(indexName);
            operations.add("create:" + indexName + ":" + new TreeSet<>(aliases));
            createIndexCallCount++;
            if (createIndexThrowOnNth > 0 && (createIndexCallCount % createIndexThrowOnNth) == 0) {
                throw new IllegalStateException("simulated ConfigSync failure");
            }
            if (createIndexFailOnNth > 0 && (createIndexCallCount % createIndexFailOnNth) == 0) {
                return false;
            }
            return createIndexResult;
        }

        @Override
        public boolean deleteIndex(final String indexName) {
            calledMethods.add("deleteIndex");
            deletedIndices.add(indexName);
            return deleteIndexResult;
        }

        @Override
        public boolean reindex(final String fromIndex, final String toIndex, final boolean waitForCompletion) {
            calledMethods.add("reindex");
            reindexPairs.add(new String[] { fromIndex, toIndex });
            operations.add("reindex:" + fromIndex + ">" + toIndex);
            reindexCallCount++;
            if (reindexThrowOnNth > 0 && (reindexCallCount % reindexThrowOnNth) == 0) {
                throw new IllegalStateException("simulated reindex timeout");
            }
            if (reindexFailOnNth > 0 && (reindexCallCount % reindexFailOnNth) == 0) {
                return false;
            }
            return reindexResult;
        }

        @Override
        public boolean existsIndex(final String indexName) {
            calledMethods.add("existsIndex");
            if (useExistingIndicesSet) {
                return existingIndices.contains(indexName);
            }
            return existsIndexResult;
        }

        @Override
        public long getDocumentCount(final String indexName) {
            calledMethods.add("getDocumentCount");
            operations.add("count:" + indexName);
            if (documentCountError) {
                return -1;
            }
            getDocumentCountCallIndex++;
            if (useBackupDocumentCount && indexName.contains(".backup.")) {
                return backupDocumentCount;
            }
            if (restoredDocumentCount != null && deletedIndices.contains(indexName)) {
                return restoredDocumentCount;
            }
            return documentCount;
        }

        @Override
        protected boolean blockWrites(final String indexName) {
            operations.add("block:" + indexName);
            blockedIndices.add(indexName);
            return blockWritesResult;
        }

        @Override
        protected void unblockWrites(final String indexName) {
            operations.add("unblock:" + indexName);
            unblockedIndices.add(indexName);
        }

        @Override
        public int getAliasCount(final String indexName) {
            calledMethods.add("getAliasCount");
            if (aliasCountError) {
                return 0;
            }
            getAliasCountCallIndex++;
            if (usePostRebuildAliasCount && getAliasCountCallIndex % 2 == 0) {
                return postRebuildAliasCount;
            }
            return aliasCount;
        }

        @Override
        protected String getResourcePath(final String basePath, final String type, final String path) {
            resourceTypes.add(type);
            return super.getResourcePath(basePath, type, path);
        }

        @Override
        public void addMapping(final String index, final String docType, final String indexName) {
            // Delegate to 4-arg version with loadBulkData=true, same as real implementation
            addMapping(index, docType, indexName, true);
        }

        @Override
        public void addMapping(final String index, final String docType, final String indexName, final boolean loadBulkData) {
            calledMethods.add("addMapping");
            addMappingCalls.add(new String[] { index, docType, indexName });
            lastLoadBulkData = loadBulkData;
            if (loadBulkData) {
                loadBulkDataTriggered = true;
            }
        }

        @Override
        protected boolean hasMapping(final String indexName) {
            calledMethods.add("hasMapping");
            if (recreatedMappingLookupFails && !indexName.contains(".backup.")) {
                throw new IllegalStateException("simulated mapping lookup failure");
            }
            return indexName.contains(".backup.") ? !backupMappingMissing : !recreatedMappingMissing;
        }

        @Override
        protected boolean switchAliases(final String configIndex, final String oldIndexName, final String newIndexName) {
            calledMethods.add("switchAliases");
            switchAliasesCalls.add(new String[] { configIndex, oldIndexName, newIndexName });
            return switchAliasesResult;
        }

        @Override
        protected void insertBulkData(final FessConfig fessConfig, final String configIndex, final String dataPath) {
            insertBulkData(fessConfig, configIndex, dataPath, false);
        }

        @Override
        protected void insertBulkData(final FessConfig fessConfig, final String configIndex, final String dataPath,
                final boolean createOnly) {
            calledMethods.add("insertBulkData");
            insertBulkDataCalls.add(new String[] { configIndex, dataPath });
            lastCreateOnly = createOnly;
        }
    }

    // ==========================================================================
    // Test double: TestFessConfig
    // ==========================================================================

    private static class TestFessConfig extends FessConfig.SimpleImpl {
        private static final long serialVersionUID = 1L;

        @Override
        public String getIndexConfigIndex() {
            return "fess_config";
        }

        @Override
        public String getIndexUserIndex() {
            return "fess_user";
        }

        @Override
        public String getIndexLogIndex() {
            return "fess_log";
        }

        @Override
        public String getIndexDocumentUpdateIndex() {
            return "fess.update";
        }

        String fesenType = "";

        String appExtensionNames = "";

        @Override
        public String getFesenType() {
            return fesenType;
        }

        @Override
        public String getAppExtensionNames() {
            return appExtensionNames;
        }

        @Override
        public String getIndexReindexSize() {
            return "100";
        }

        @Override
        public String getIndexNumberOfShards() {
            return "1";
        }

        @Override
        public String getIndexAutoExpandReplicas() {
            return "0-1";
        }
    }
}
