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
package org.codelibs.fess.ds;

import org.codelibs.core.lang.StringUtil;

/**
 * An example setting of a data store, which the admin screen can insert into a data config.
 * A plugin ships it as text files, see {@link DataStoreFactory#getDataStoreTemplates()}.
 *
 * <p>The parameters are {@code key=value} lines and should leave the values the operator has to
 * fill in blank. They should not set {@code script_type}, which the screen keeps as it is.</p>
 */
public class DataStoreTemplate {

    private final String parameters;

    private final String script;

    private boolean clearDefaultPermission;

    /**
     * Creates a template.
     *
     * @param parameters the example parameters, one {@code key=value} per line
     * @param script the example script, one {@code field=expression} per line
     */
    public DataStoreTemplate(final String parameters, final String script) {
        this.parameters = parameters == null ? StringUtil.EMPTY : parameters;
        this.script = script == null ? StringUtil.EMPTY : script;
    }

    /**
     * Returns the example parameters.
     *
     * @return the parameters, never null
     */
    public String getParameters() {
        return parameters;
    }

    /**
     * Returns the example script.
     *
     * @return the script, never null
     */
    public String getScript() {
        return script;
    }

    /**
     * Whether inserting this example also removes the default permission of a data config.
     *
     * @return true if the default permission is removed
     */
    public boolean isClearDefaultPermission() {
        return clearDefaultPermission;
    }

    /**
     * Sets whether inserting this example also removes the default permission of a data config.
     * Set it when the data store adds the permissions of the data config to those it reads from
     * the data source, so that the default permission would leave the documents public.
     *
     * @param clearDefaultPermission true to remove the default permission
     */
    public void setClearDefaultPermission(final boolean clearDefaultPermission) {
        this.clearDefaultPermission = clearDefaultPermission;
    }
}
