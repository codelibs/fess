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
package org.codelibs.fess.rank.fusion;

import java.util.Locale;

import org.codelibs.core.lang.StringUtil;

/**
 * How a document search combines the keyword search with the other searchers, as
 * {@code rank.fusion.mode} names it.
 */
public enum RankFusionMode {

    /**
     * No vector searcher shipped with Fess takes part, so this is keyword search. A searcher that
     * registered itself nevertheless is fused by Fess.
     */
    KEYWORD,

    /** Fess runs every searcher and fuses their results itself. Deprecated. */
    LEGACY,

    /** The search engine fuses the searchers with a hybrid query and a search pipeline. */
    HYBRID,

    /**
     * The search engine fuses the searchers with the {@code fusion} block of a hybrid query,
     * which needs no search pipeline. Experimental.
     */
    FUSION;

    /**
     * Parses a configured value.
     *
     * @param value the configured value, in any case
     * @return the mode, {@link #KEYWORD} for a blank value, or null for an unknown one
     */
    public static RankFusionMode parse(final String value) {
        if (StringUtil.isBlank(value)) {
            return KEYWORD;
        }
        final String name = value.trim().toUpperCase(Locale.ROOT);
        for (final RankFusionMode mode : values()) {
            if (mode.name().equals(name)) {
                return mode;
            }
        }
        return null;
    }
}
