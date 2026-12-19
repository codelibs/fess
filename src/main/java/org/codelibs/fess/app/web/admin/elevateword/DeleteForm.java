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
package org.codelibs.fess.app.web.admin.elevateword;

import org.lastaflute.web.validation.Required;
import org.lastaflute.web.validation.theme.conversion.ValidateTypeFailure;

import jakarta.validation.constraints.Size;

/**
 * The form for deleting an elevate word from its details page.
 * It holds what that page sends back, but puts no rule on the word itself: a stored word that the create and edit
 * forms would refuse, such as one longer than they allow, has to stay deletable.
 */
public class DeleteForm {

    /**
     * Creates a new DeleteForm instance.
     */
    public DeleteForm() {
        // Default constructor
    }

    /**
     * The CRUD mode of the page.
     */
    @ValidateTypeFailure
    public Integer crudMode;

    /**
     * The unique identifier of the elevate word to delete.
     */
    @Required
    @Size(max = 1000)
    public String id;

    /**
     * The version number of the elevate word entry.
     */
    @Required
    @ValidateTypeFailure
    public Long versionNo;

    /**
     * The stored elevate word, shown on the page.
     */
    public String suggestWord;

    /**
     * The reading of the elevate word, shown on the page.
     */
    public String reading;

    /**
     * The permissions of the elevate word, shown on the page.
     */
    public String permissions;

    /**
     * The boost score of the elevate word, shown on the page.
     */
    @ValidateTypeFailure
    public Float boost;

    /**
     * The username of the user who created this elevate word entry.
     */
    @Size(max = 1000)
    public String createdBy;

    /**
     * The timestamp when this elevate word entry was created.
     */
    @ValidateTypeFailure
    public Long createdTime;
}
