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
package org.codelibs.fess.opensearch.config.exentity;

import java.util.List;

import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class ElevateWordTest extends UnitFessTestCase {

    @Test
    public void test_getSuggestTags_addsTheVirtualHostsOfTheLabels() {
        final ElevateWord elevateWord =
                elevateWordWith(label("global", null), label("blank", ""), label("first", "vhost1"), label("second", "vhost1"));

        Assertions.assertArrayEquals(new String[] { "global", "blank", "first", "vhost1", "second" }, elevateWord.getSuggestTags());
        // the labels themselves are unchanged: they are what the admin pages and the CSV export show
        Assertions.assertArrayEquals(new String[] { "global", "blank", "first", "second" }, elevateWord.getLabelTypeValues());
    }

    @Test
    public void test_getSuggestTags_withoutLabels() {
        Assertions.assertArrayEquals(new String[0], elevateWordWith().getSuggestTags());
    }

    private static ElevateWord elevateWordWith(final LabelType... labelTypes) {
        return new ElevateWord() {
            @Override
            public List<LabelType> getLabelTypeList() {
                return List.of(labelTypes);
            }
        };
    }

    private static LabelType label(final String value, final String virtualHost) {
        final LabelType labelType = new LabelType();
        labelType.setValue(value);
        labelType.setVirtualHost(virtualHost);
        return labelType;
    }
}
