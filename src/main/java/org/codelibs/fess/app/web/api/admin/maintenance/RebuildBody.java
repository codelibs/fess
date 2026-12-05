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
package org.codelibs.fess.app.web.api.admin.maintenance;

/**
 * Request body of {@code PUT /api/admin/maintenance/rebuild}. At least one of the targets must be true.
 */
public class RebuildBody {

    /** Whether to rebuild the configuration indices. */
    public Boolean rebuildConfigIndex;

    /** Whether to rebuild the user indices. */
    public Boolean rebuildUserIndex;

    /** Whether to rebuild the log indices. */
    public Boolean rebuildLogIndex;

    /** Whether to load the bundled bulk data. */
    public Boolean loadBulkData;

    /** Default constructor. */
    public RebuildBody() {
    }
}
