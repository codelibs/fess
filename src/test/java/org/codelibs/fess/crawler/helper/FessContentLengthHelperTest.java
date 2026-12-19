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
package org.codelibs.fess.crawler.helper;

import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.lastaflute.di.core.LaContainer;
import org.lastaflute.di.core.factory.LaContainerFactory;

/** Loads the shipped {@code crawler/contentlength.xml} with the settings of fess_config.properties replaced. */
public class FessContentLengthHelperTest extends UnitFessTestCase {

    private static final long XML_DEFAULT = 10_485_760L;

    private static final long XML_HTML = 2_621_440L;

    private ContentLengthHelper load(final String maxLength, final String mimetypes) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getCrawlerDocumentMaxContentLength() {
                return maxLength;
            }

            @Override
            public String getCrawlerDocumentMaxContentLengthMimetypes() {
                return mimetypes;
            }
        });
        final LaContainer container = LaContainerFactory.create("crawler/contentlength.xml");
        container.init();
        return (ContentLengthHelper) container.getComponent("contentLengthHelper");
    }

    @Test
    public void test_blankSettings_keepTheValuesOfTheXml() {
        final ContentLengthHelper helper = load("", "");

        assertTrue(helper instanceof FessContentLengthHelper);
        assertEquals(XML_DEFAULT, helper.getMaxLength("text/plain"));
        assertEquals(XML_DEFAULT, helper.getMaxLength(""));
        assertEquals(XML_HTML, helper.getMaxLength("text/html"));
        assertEquals(XML_DEFAULT, helper.getDefaultMaxLength());
        assertEquals(XML_DEFAULT, helper.getMaxLength());
    }

    /** A MIME type that has an entry of its own in the XML keeps it. */
    @Test
    public void test_maxLength_replacesTheDefaultOnly() {
        final ContentLengthHelper helper = load(" 1000 ", "");

        assertEquals(1000L, helper.getMaxLength("text/plain"));
        assertEquals(1000L, helper.getMaxLength(null));
        assertEquals(1000L, helper.getDefaultMaxLength());
        assertEquals(XML_HTML, helper.getMaxLength("text/html"));
        assertEquals(XML_HTML, helper.getMaxLength());
    }

    @Test
    public void test_mimetypes_overrideTheEntriesOfTheXml() {
        final ContentLengthHelper helper = load("", "text/html=5000\n application/pdf = 20000000 \n");

        assertEquals(5000L, helper.getMaxLength("text/html"));
        assertEquals(20_000_000L, helper.getMaxLength("application/pdf"));
        assertEquals(XML_DEFAULT, helper.getMaxLength("text/plain"));
        assertEquals(20_000_000L, helper.getMaxLength());
    }

    @Test
    public void test_invalidValues_areIgnored() {
        final ContentLengthHelper helper = load("10MB", "text/html\ntext/plain=-1\napplication/pdf=abc\n=5\ntext/csv=7");

        assertEquals(XML_DEFAULT, helper.getDefaultMaxLength());
        assertEquals(XML_HTML, helper.getMaxLength("text/html"));
        assertEquals(XML_DEFAULT, helper.getMaxLength("text/plain"));
        assertEquals(XML_DEFAULT, helper.getMaxLength("application/pdf"));
        assertEquals(7L, helper.getMaxLength("text/csv"));
    }
}
