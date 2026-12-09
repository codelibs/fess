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
package org.codelibs.fess.entity;

import java.util.Locale;

import org.codelibs.fess.mylasta.direction.FessConfig;

/**
 * What the search results are collapsed by: the {@code result.collapsed} setting.
 *
 * <p>A collapsed search returns one hit for each value of the collapse field, and the hit carries
 * the number of documents that share the value. The {@code collapse_group} search parameter
 * expands one such group.</p>
 */
public enum CollapseType {

    /** The results are not collapsed. */
    NONE("none"),

    /** Documents with a similar content are collapsed; needs the CodeLibs plugins of the search engine. */
    MINHASH("minhash"),

    /** Documents of the same host are collapsed. */
    HOST("host"),

    /** Documents of the same site are collapsed. */
    SITE("site");

    private final String value;

    CollapseType(final String value) {
        this.value = value;
    }

    /**
     * Returns the value stored in the setting.
     *
     * @return the lower-case name of the type
     */
    public String getValue() {
        return value;
    }

    /**
     * Parses the value of the setting. The values {@code true} and {@code on} are what the setting
     * held while it was a switch, and mean {@link #MINHASH}. A blank or unknown value means
     * {@link #NONE}.
     *
     * @param value the stored or submitted value
     * @return the type
     */
    public static CollapseType parse(final String value) {
        if (value == null) {
            return NONE;
        }
        final String name = value.trim().toLowerCase(Locale.ROOT);
        if ("true".equals(name) || "on".equals(name)) {
            return MINHASH;
        }
        for (final CollapseType type : values()) {
            if (type.value.equals(name)) {
                return type;
            }
        }
        return NONE;
    }

    /**
     * Tells whether the groups of a collapsed search can be counted: the collapse field is a keyword,
     * which the content signature is not.
     *
     * @return true for {@link #HOST} and {@link #SITE}
     */
    public boolean isCountable() {
        return this == HOST || this == SITE;
    }

    /**
     * Returns the field the results are collapsed by.
     *
     * @param fessConfig the Fess configuration
     * @return the name of the index field, or {@code null} for {@link #NONE}
     */
    public String getField(final FessConfig fessConfig) {
        return switch (this) {
        case MINHASH -> fessConfig.getIndexFieldContentMinhashBits();
        case HOST -> fessConfig.getIndexFieldHost();
        case SITE -> fessConfig.getIndexFieldSite();
        default -> null;
        };
    }

    /**
     * Returns the field that the {@code collapse_group} search parameter filters on: the field the
     * results are collapsed by, or the content signature while they are not collapsed.
     *
     * @param fessConfig the Fess configuration
     * @return the name of the index field, or {@code null} if the search engine has none to offer
     */
    public static String getGroupField(final FessConfig fessConfig) {
        final CollapseType type = fessConfig.getResultCollapseType();
        if (type != NONE) {
            return type.getField(fessConfig);
        }
        return fessConfig.isFesenPluginless() ? null : MINHASH.getField(fessConfig);
    }
}
