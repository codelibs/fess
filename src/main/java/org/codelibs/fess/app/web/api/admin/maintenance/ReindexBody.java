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

import jakarta.validation.constraints.Size;

/**
 * Request body of {@code PUT /api/admin/maintenance/reindex}. A property that is not sent takes the
 * value the maintenance screen starts with.
 */
public class ReindexBody {

    /** Whether to move the aliases to the new index; true if not sent. */
    public Boolean replaceAliases;

    /** Whether to reset the dictionaries; false if not sent. */
    public Boolean resetDictionaries;

    /** The number of shards of the new index; the configured one if blank. */
    @Size(max = 10)
    public String numberOfShardsForDoc;

    /** The auto expand replicas setting of the new index; the configured one if blank. */
    @Size(max = 10)
    public String autoExpandReplicasForDoc;

    /** Default constructor. */
    public ReindexBody() {
    }
}
