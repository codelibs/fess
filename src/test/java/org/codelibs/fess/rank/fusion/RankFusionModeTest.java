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

import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class RankFusionModeTest extends UnitFessTestCase {

    @Test
    public void test_parse() {
        assertEquals(RankFusionMode.KEYWORD, RankFusionMode.parse(null));
        assertEquals(RankFusionMode.KEYWORD, RankFusionMode.parse(""));
        assertEquals(RankFusionMode.KEYWORD, RankFusionMode.parse(" keyword "));
        assertEquals(RankFusionMode.LEGACY, RankFusionMode.parse("legacy"));
        assertEquals(RankFusionMode.HYBRID, RankFusionMode.parse("Hybrid "));
        assertEquals(RankFusionMode.FUSION, RankFusionMode.parse("fusion"));
        assertNull(RankFusionMode.parse("foo"), "an unknown value has no mode");
    }

    @Test
    public void test_getRankFusionModeType_defaultsToKeyword() {
        assertEquals("keyword", ComponentUtil.getFessConfig().getRankFusionMode());
        assertEquals(RankFusionMode.KEYWORD, ComponentUtil.getFessConfig().getRankFusionModeType());
    }
}
