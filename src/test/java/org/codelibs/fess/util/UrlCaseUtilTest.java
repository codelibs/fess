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
package org.codelibs.fess.util;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.codelibs.fess.crawler.builder.RequestDataBuilder;
import org.codelibs.fess.crawler.entity.RequestData;
import org.codelibs.fess.opensearch.config.exentity.WebConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

public class UrlCaseUtilTest extends UnitFessTestCase {

    @Test
    public void test_toLowerCase_schemeHostAndPath() {
        assertEquals("http://example.com/foo/bar.html", UrlCaseUtil.toLowerCase("HTTP://Example.COM/Foo/Bar.html"));
        assertEquals("https://example.com:8080/a", UrlCaseUtil.toLowerCase("https://Example.com:8080/A"));
        assertEquals("http://example.com", UrlCaseUtil.toLowerCase("http://Example.com"));
    }

    @Test
    public void test_toLowerCase_keepsUserInfoQueryAndFragment() {
        assertEquals("http://User:PaSs@example.com/path?Key=ValUe#Frag",
                UrlCaseUtil.toLowerCase("http://User:PaSs@Example.com/Path?Key=ValUe#Frag"));
        assertEquals("http://example.com/path#Frag", UrlCaseUtil.toLowerCase("http://example.com/Path#Frag"));
        assertEquals("http://example.com?Q=A", UrlCaseUtil.toLowerCase("http://Example.com?Q=A"));
        assertEquals("http://u@h@example.com/p", UrlCaseUtil.toLowerCase("http://u@h@Example.com/P"));
    }

    @Test
    public void test_toLowerCase_fileAndSmb() {
        assertEquals("file:/c:/docs/a.txt", UrlCaseUtil.toLowerCase("file:/C:/Docs/A.txt"));
        assertEquals("file:///c:/docs", UrlCaseUtil.toLowerCase("FILE:///C:/Docs"));
        assertEquals("smb://server/share/dir/a.txt", UrlCaseUtil.toLowerCase("smb://Server/Share/Dir/A.txt"));
    }

    @Test
    public void test_toLowerCase_keepsCaseSensitiveStorageUrls() {
        assertEquals("s3://Bucket/Key.TXT", UrlCaseUtil.toLowerCase("s3://Bucket/Key.TXT"));
        assertEquals("gcs://Bucket/Key.TXT", UrlCaseUtil.toLowerCase("gcs://Bucket/Key.TXT"));
        assertEquals("S3://Bucket/Key.TXT", UrlCaseUtil.toLowerCase("S3://Bucket/Key.TXT"));
    }

    @Test
    public void test_toLowerCase_nullAndEmpty() {
        assertNull(UrlCaseUtil.toLowerCase(null));
        assertEquals("", UrlCaseUtil.toLowerCase(""));
    }

    @Test
    public void test_toLowerCase_isIndependentOfDefaultLocale() {
        final java.util.Locale locale = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr"));
            assertEquals("http://example.com/index.html", UrlCaseUtil.toLowerCase("HTTP://EXAMPLE.COM/INDEX.HTML"));
        } finally {
            java.util.Locale.setDefault(locale);
        }
    }

    @Test
    public void test_toLowerCaseUrls_childUrlSet() {
        final RequestData first = RequestDataBuilder.newRequestData().get().url("smb://Server/Share/A.txt").weight(2.0f).build();
        first.addHeader("X-Test", "Value");
        final RequestData second = RequestDataBuilder.newRequestData().get().url("smb://server/share/a.txt").weight(2.0f).build();
        second.addHeader("X-Test", "Value");

        final Set<RequestData> lowerCase = UrlCaseUtil.toLowerCaseUrls(new LinkedHashSet<>(List.of(first, second)));

        assertEquals(1, lowerCase.size());
        final RequestData data = lowerCase.iterator().next();
        assertEquals("smb://server/share/a.txt", data.getUrl());
        assertEquals(2.0f, data.getWeight());
        assertEquals(RequestData.Method.GET, data.getMethod());
        assertEquals("Value", data.getHeaders().get("X-Test"));
        assertEquals("the original is not changed", "smb://Server/Share/A.txt", first.getUrl());
    }

    @Test
    public void test_isUrlIgnoreCase_configParameter() {
        // WebConfig caches the parsed parameters, so each case takes its own instance
        assertFalse(new WebConfig().isUrlIgnoreCase());
        assertTrue(webConfig("config.url.ignore.case=true").isUrlIgnoreCase());
        assertFalse(webConfig("config.url.ignore.case=false").isUrlIgnoreCase());
    }

    private WebConfig webConfig(final String configParameter) {
        final WebConfig webConfig = new WebConfig();
        webConfig.setConfigParameter(configParameter);
        return webConfig;
    }
}
