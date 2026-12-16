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
package org.codelibs.fess.app.web.admin.plugin;

import java.util.ArrayList;
import java.util.List;

import org.codelibs.fess.exception.PluginException;
import org.codelibs.fess.helper.PluginHelper;
import org.codelibs.fess.helper.PluginHelper.Artifact;
import org.codelibs.fess.helper.PluginHelper.ArtifactType;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class AdminPluginActionTest extends UnitFessTestCase {

    private final List<String> deleted = new ArrayList<>();

    @Test
    public void test_replaceArtifact_removesOtherVersions() {
        registerPluginHelper(false);

        AdminPluginAction.replaceArtifact(new Artifact("fess-ds-test", "2.0.0", "https://localhost/fess-ds-test-2.0.0.jar"));

        assertEquals(List.of("fess-ds-test-1.0.0.jar"), deleted);
    }

    @Test
    public void test_replaceArtifact_keepsInstalledVersionWhenInstallFails() {
        registerPluginHelper(true);

        AdminPluginAction.replaceArtifact(new Artifact("fess-ds-test", "2.0.0", "/tmp/fess-ds-test-2.0.0.jar"));

        assertEquals(List.of(), deleted);
    }

    private void registerPluginHelper(final boolean failOnInstall) {
        ComponentUtil.register(new PluginHelper() {
            @Override
            public Artifact[] getInstalledArtifacts(final ArtifactType artifactType) {
                return new Artifact[] { new Artifact("fess-ds-test", "1.0.0"), new Artifact("fess-ds-other", "1.0.0") };
            }

            @Override
            public void installArtifact(final Artifact artifact) {
                if (failOnInstall) {
                    throw new PluginException("Failed to install the artifact " + artifact.getName());
                }
            }

            @Override
            public void deleteInstalledArtifact(final Artifact artifact) {
                deleted.add(artifact.getFileName());
            }
        }, "pluginHelper");
    }
}
