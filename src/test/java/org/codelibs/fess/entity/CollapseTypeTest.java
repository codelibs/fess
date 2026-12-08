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

import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

public class CollapseTypeTest extends UnitFessTestCase {

    private static FessConfig fessConfigOfType(final String type) {
        return new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSearchEngineType() {
                return type;
            }

            @Override
            public String getIndexFieldContentMinhashBits() {
                return "content_minhash_bits";
            }

            @Override
            public String getIndexFieldHost() {
                return "host";
            }

            @Override
            public String getIndexFieldSite() {
                return "site";
            }
        };
    }

    @Test
    public void test_parse_types() {
        assertEquals(CollapseType.NONE, CollapseType.parse("none"));
        assertEquals(CollapseType.MINHASH, CollapseType.parse("minhash"));
        assertEquals(CollapseType.HOST, CollapseType.parse("host"));
        assertEquals(CollapseType.SITE, CollapseType.parse("site"));
        assertEquals(CollapseType.HOST, CollapseType.parse(" Host "));
    }

    @Test
    public void test_parse_theSwitchItReplaced() {
        assertEquals(CollapseType.MINHASH, CollapseType.parse("true"));
        assertEquals(CollapseType.MINHASH, CollapseType.parse("on"));
        assertEquals(CollapseType.NONE, CollapseType.parse("false"));
    }

    @Test
    public void test_parse_blankAndUnknownAreNone() {
        assertEquals(CollapseType.NONE, CollapseType.parse(null));
        assertEquals(CollapseType.NONE, CollapseType.parse(""));
        assertEquals(CollapseType.NONE, CollapseType.parse("  "));
        assertEquals(CollapseType.NONE, CollapseType.parse("path"));
    }

    @Test
    public void test_getField() {
        final FessConfig fessConfig = fessConfigOfType("default");
        assertNull(CollapseType.NONE.getField(fessConfig));
        assertEquals("content_minhash_bits", CollapseType.MINHASH.getField(fessConfig));
        assertEquals("host", CollapseType.HOST.getField(fessConfig));
        assertEquals("site", CollapseType.SITE.getField(fessConfig));
    }

    @Test
    public void test_getGroupField_isTheContentSignatureWhileNotCollapsed() {
        assertEquals("content_minhash_bits", CollapseType.getGroupField(fessConfigOfType("default")));
        assertNull(CollapseType.getGroupField(fessConfigOfType("vanilla")));
    }
}
