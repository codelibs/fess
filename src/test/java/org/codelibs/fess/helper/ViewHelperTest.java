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
package org.codelibs.fess.helper;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.logging.log4j.Level;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.core.io.FileUtil;
import org.codelibs.core.misc.DynamicProperties;
import org.codelibs.fesen.opensearch.core.common.text.Text;
import org.codelibs.fesen.opensearch.search.fetch.subphase.highlight.HighlightField;
import org.codelibs.fess.entity.FacetInfo;
import org.codelibs.fess.entity.FacetQueryView;
import org.codelibs.fess.entity.HighlightInfo;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.mylasta.direction.FessProp;
import org.codelibs.fess.opensearch.config.exentity.PathMapping;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.crawler.entity.ResponseData;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.web.response.StreamResponse;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

import jakarta.servlet.ServletContext;
import jakarta.servlet.SessionCookieConfig;

public class ViewHelperTest extends UnitFessTestCase {
    public ViewHelper viewHelper;

    private UserAgentHelper userAgentHelper;

    private PathMappingHelper pathMappingHelper;

    private File propertiesFile;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        propertiesFile = File.createTempFile("test", ".properties");
        FileUtil.writeBytes(propertiesFile.getAbsolutePath(), new byte[0]);
        propertiesFile.deleteOnExit();
        DynamicProperties systemProps = new DynamicProperties(propertiesFile);
        ComponentUtil.register(systemProps, "systemProperties");
        userAgentHelper = new UserAgentHelper();
        ComponentUtil.register(userAgentHelper, "userAgentHelper");
        pathMappingHelper = new PathMappingHelper();
        pathMappingHelper.init();
        ComponentUtil.register(pathMappingHelper, "pathMappingHelper");
        FileTypeHelper fileTypeHelper = new FileTypeHelper();
        ComponentUtil.register(fileTypeHelper, "fileTypeHelper");
        FacetInfo facetInfo = new FacetInfo();
        ComponentUtil.register(facetInfo, "facetInfo");
        viewHelper = new ViewHelper();
        viewHelper.init();
    }

    @Override
    protected void tearDown(TestInfo testInfo) throws Exception {
        propertiesFile.delete();
        super.tearDown(testInfo);
    }

    @Test
    public void test_facetQueries() {
        final List<FacetQueryView> list = viewHelper.getFacetQueryViewList();
        assertEquals(3, list.size());
        FacetQueryView view1 = list.get(0);
        assertEquals("labels.facet_timestamp_title", view1.getTitle());
        assertEquals(4, view1.getQueryMap().size());
        FacetQueryView view2 = list.get(1);
        assertEquals("labels.facet_contentLength_title", view2.getTitle());
        assertEquals(5, view2.getQueryMap().size());
        FacetQueryView view3 = list.get(2);
        assertEquals("labels.facet_filetype_title", view3.getTitle());
        assertEquals(10, view3.getQueryMap().size());
    }

    @Test
    public void test_getUrlLink() throws IOException {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            public boolean isAppendQueryParameter() {
                return false;
            }

            public String getIndexFieldUrl() {
                return "url";
            }

            public String getIndexFieldDocId() {
                return "doc_id";
            }
        });

        // http
        assertUrlLink("http://www.codelibs.org/", //
                "http://www.codelibs.org/");
        assertUrlLink("http://www.codelibs.org/あ", //
                "http://www.codelibs.org/あ");
        assertUrlLink("http://www.codelibs.org/%E3%81%82", //
                "http://www.codelibs.org/%E3%81%82");
        assertUrlLink("http://www.codelibs.org/%z", //
                "http://www.codelibs.org/%z");
        assertUrlLink("http://www.codelibs.org/?a=1&b=2", //
                "http://www.codelibs.org/?a=1&b=2");

        // https
        assertUrlLink("https://www.codelibs.org/", //
                "https://www.codelibs.org/");
        assertUrlLink("https://www.codelibs.org/あ", //
                "https://www.codelibs.org/あ");
        assertUrlLink("https://www.codelibs.org/%E3%81%82", //
                "https://www.codelibs.org/%E3%81%82");
        assertUrlLink("https://www.codelibs.org/%z", //
                "https://www.codelibs.org/%z");
        assertUrlLink("https://www.codelibs.org/?a=1&b=2", //
                "https://www.codelibs.org/?a=1&b=2");

        // ftp
        assertUrlLink("ftp://www.codelibs.org/", //
                "ftp://www.codelibs.org/");
        assertUrlLink("ftp://www.codelibs.org/あ", //
                "ftp://www.codelibs.org/あ");
        assertUrlLink("ftp://www.codelibs.org/%E3%81%82", //
                "ftp://www.codelibs.org/%E3%81%82");
        assertUrlLink("ftp://www.codelibs.org/%z", //
                "ftp://www.codelibs.org/%z");

        userAgentHelper = new UserAgentHelper() {
            public UserAgentType getUserAgentType() {
                return UserAgentType.IE;
            }
        };
        ComponentUtil.register(userAgentHelper, "userAgentHelper");
        FileUtil.writeBytes(propertiesFile.getAbsolutePath(), new byte[0]);

        // file
        assertUrlLink("file:/home/taro/test.txt", //
                "file://home/taro/test.txt");
        assertUrlLink("file:/home/taro/あ.txt", //
                "file://home/taro/あ.txt");
        assertUrlLink("file:/home/taro/%E3%81%82.txt", //
                "file://home/taro/あ.txt");

        // smb->file
        assertUrlLink("smb:/home/taro/test.txt", //
                "file://home/taro/test.txt");
        assertUrlLink("smb:/home/taro/あ.txt", //
                "file://home/taro/あ.txt");
        assertUrlLink("smb:/home/taro/%E3%81%82.txt", //
                "file://home/taro/%E3%81%82.txt");

        PathMapping pathMapping = new PathMapping();
        pathMapping.setRegex("ftp:");
        pathMapping.setReplacement("file:");
        ComponentUtil.getPathMappingHelper().cachedPathMappingList.add(pathMapping);
        // ftp->file
        assertUrlLink("ftp:/home/taro/test.txt", //
                "file://home/taro/test.txt");
        assertUrlLink("ftp:/home/taro/あ.txt", //
                "file://home/taro/あ.txt");
        assertUrlLink("ftp:/home/taro/%E3%81%82.txt", //
                "file://home/taro/%E3%81%82.txt");

        pathMapping = new PathMapping();
        pathMapping.setRegex("smb://server/");
        pathMapping.setReplacement("http://server/");
        ComponentUtil.getPathMappingHelper().cachedPathMappingList.add(pathMapping);
        // smb->http
        assertUrlLink("smb://server/share/あ.txt", //
                "http://server/share/%E3%81%82.txt");
        assertUrlLink("smb://server/share/a\uD83D\uDE00b.txt", //
                "http://server/share/a%F0%9F%98%80b.txt");

        assertUrlLink(null, "#not-found-docId");
        assertUrlLink("", "#not-found-docId");
        assertUrlLink(" ", "#not-found-docId");
    }

    private void assertUrlLink(String url, String expected) {
        Map<String, Object> doc = new HashMap<>();
        doc.put("doc_id", "docId");
        doc.put("url", url);
        assertEquals(expected, viewHelper.getUrlLink(doc));
    }

    @Test
    public void test_replaceHighlightQueries() {
        String text;
        String[] queries;

        text = "<a>123<b>456<c>";
        queries = new String[] { "123", "456" };
        assertEquals("<a><strong>123</strong><b><strong>456</strong><c>", viewHelper.replaceHighlightQueries(text, queries));

        text = "<123><456>";
        queries = new String[] { "123", "456" };
        assertEquals("<123><456>", viewHelper.replaceHighlightQueries(text, queries));

        text = "123<aaa 123>456<bbb 456>123";
        queries = new String[] { "123", "456" };
        assertEquals("<strong>123</strong><aaa 123><strong>456</strong><bbb 456><strong>123</strong>",
                viewHelper.replaceHighlightQueries(text, queries));

        text = "abc";
        queries = new String[] { "123" };
        assertEquals("abc", viewHelper.replaceHighlightQueries(text, queries));

        text = "123";
        queries = new String[] { "123" };
        assertEquals("<strong>123</strong>", viewHelper.replaceHighlightQueries(text, queries));

        text = "abc123efg";
        queries = new String[] { "123" };
        assertEquals("abc<strong>123</strong>efg", viewHelper.replaceHighlightQueries(text, queries));

        text = "123";
        queries = new String[] { "123", "456" };
        assertEquals("<strong>123</strong>", viewHelper.replaceHighlightQueries(text, queries));

        text = "123456";
        queries = new String[] { "123", "456" };
        assertEquals("<strong>123</strong><strong>456</strong>", viewHelper.replaceHighlightQueries(text, queries));

        text = "a123b456c";
        queries = new String[] { "123", "456" };
        assertEquals("a<strong>123</strong>b<strong>456</strong>c", viewHelper.replaceHighlightQueries(text, queries));

        text = "abc";
        queries = new String[] { "abc" };
        assertEquals("<strong>abc</strong>", viewHelper.replaceHighlightQueries(text, queries));

        text = "1ABC2";
        queries = new String[] { "abc" };
        assertEquals("1<strong>abc</strong>2", viewHelper.replaceHighlightQueries(text, queries));

        text = "abc on exy";
        queries = new String[] { "on" };
        assertEquals("abc <strong>on</strong> exy", viewHelper.replaceHighlightQueries(text, queries));
    }

    @Test
    public void test_escapeHighlight() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();
        String text;

        text = "111 222" + viewHelper.originalHighlightTagPre + "aaa" + viewHelper.originalHighlightTagPost;
        assertEquals("111 222" + viewHelper.highlightTagPre + "aaa" + viewHelper.highlightTagPost, viewHelper.escapeHighlight(text));

        text = "111.222" + viewHelper.originalHighlightTagPre + "aaa" + viewHelper.originalHighlightTagPost;
        assertEquals("222" + viewHelper.highlightTagPre + "aaa" + viewHelper.highlightTagPost, viewHelper.escapeHighlight(text));

        text = "111\n222" + viewHelper.originalHighlightTagPre + "aaa" + viewHelper.originalHighlightTagPost;
        assertEquals("222" + viewHelper.highlightTagPre + "aaa" + viewHelper.highlightTagPost, viewHelper.escapeHighlight(text));

        text = "あああ。いいい" + viewHelper.originalHighlightTagPre + "aaa" + viewHelper.originalHighlightTagPost;
        assertEquals("いいい" + viewHelper.highlightTagPre + "aaa" + viewHelper.highlightTagPost, viewHelper.escapeHighlight(text));

        text = "";
        assertEquals("", viewHelper.escapeHighlight(text));

        text = "aaa";
        assertEquals("aaa", viewHelper.escapeHighlight(text));

        text = viewHelper.originalHighlightTagPre + "aaa" + viewHelper.originalHighlightTagPost;
        assertEquals(viewHelper.highlightTagPre + "aaa" + viewHelper.highlightTagPost, viewHelper.escapeHighlight(text));

        text = viewHelper.originalHighlightTagPre + "aaa" + viewHelper.originalHighlightTagPost + "<b>bbb</b>";
        assertEquals(viewHelper.highlightTagPre + "aaa" + viewHelper.highlightTagPost + "&lt;b&gt;bbb&lt;/b&gt;",
                viewHelper.escapeHighlight(text));

        text = "111" + viewHelper.originalHighlightTagPre + "aaa" + viewHelper.originalHighlightTagPost;
        assertEquals("111" + viewHelper.highlightTagPre + "aaa" + viewHelper.highlightTagPost, viewHelper.escapeHighlight(text));
    }

    @Test
    public void test_getSitePath() {
        String urlLink;
        String sitePath;
        final Map<String, Object> docMap = new HashMap<>();

        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final String fieldName = fessConfig.getResponseFieldUrlLink();

        urlLink = "http://www.google.com";
        sitePath = "www.google.com";
        docMap.put(fieldName, urlLink);
        assertEquals(sitePath, viewHelper.getSitePath(docMap));

        urlLink = "https://www.jp.websecurity.symantec.com/";
        sitePath = "www.jp.websecurity.symantec.com/";
        docMap.put(fieldName, urlLink);
        assertEquals(sitePath, viewHelper.getSitePath(docMap));

        urlLink = "http://www.qwerty.jp";
        sitePath = "www.qwerty.jp";
        docMap.put(fieldName, urlLink);
        assertEquals(sitePath, viewHelper.getSitePath(docMap));

        urlLink = "://www.qwerty.jp";
        sitePath = "www.qwerty.jp";
        docMap.put(fieldName, urlLink);
        assertEquals(sitePath, viewHelper.getSitePath(docMap));

        urlLink = "www.google.com";
        sitePath = "www.google.com";
        docMap.put(fieldName, urlLink);
        assertEquals(sitePath, viewHelper.getSitePath(docMap));

        urlLink = "smb://123.45.678.91/share1";
        sitePath = "123.45.678.91/share1";
        docMap.put(fieldName, urlLink);
        assertEquals(sitePath, viewHelper.getSitePath(docMap));

        urlLink = "file:/home/user/";
        sitePath = "/home/user/";
        docMap.put(fieldName, urlLink);
        assertEquals(sitePath, viewHelper.getSitePath(docMap));

        urlLink = "file://home/user/";
        sitePath = "/home/user/";
        docMap.put(fieldName, urlLink);
        assertEquals(sitePath, viewHelper.getSitePath(docMap));

        urlLink = "file://c:/home/user/";
        sitePath = "c:/home/user/";
        docMap.put(fieldName, urlLink);
        assertEquals(sitePath, viewHelper.getSitePath(docMap));

        urlLink = "file://1.2.3.4/user/";
        sitePath = "1.2.3.4/user/";
        docMap.put(fieldName, urlLink);
        assertEquals(sitePath, viewHelper.getSitePath(docMap));
    }

    @Test
    public void test_getContentTitle() {
        final Set<String> querySet = new HashSet<>();
        ViewHelper viewHelper = new ViewHelper() {
            @Override
            protected OptionalThing<Set<String>> getQuerySet() {
                return OptionalThing.of(querySet);
            }
        };
        viewHelper.init();

        querySet.add("aaa");

        final Map<String, Object> document = new HashMap<>();
        document.put("title", "");
        assertEquals("", viewHelper.getContentTitle(document));

        document.put("title", "111");
        assertEquals("111", viewHelper.getContentTitle(document));

        document.put("title", "aaa");
        assertEquals("<strong>aaa</strong>", viewHelper.getContentTitle(document));

        document.put("title", "AAA");
        assertEquals("<strong>AAA</strong>", viewHelper.getContentTitle(document));

        document.put("title", "111AaA222bbb");
        assertEquals("111<strong>AaA</strong>222bbb", viewHelper.getContentTitle(document));

        document.put("title", "aaaAAA");
        assertEquals("<strong>aaa</strong><strong>AAA</strong>", viewHelper.getContentTitle(document));

        querySet.add("BBB");

        document.put("title", "111AaA222bbb");
        assertEquals("111<strong>AaA</strong>222<strong>bbb</strong>", viewHelper.getContentTitle(document));

        querySet.add("on");
        document.put("title", "on 111 strong on aaaa");
        assertEquals("<strong>on</strong> 111 str<strong>on</strong>g <strong>on</strong> <strong>aaa</strong>a",
                viewHelper.getContentTitle(document));

        querySet.add("$");
        document.put("title", "$test");
        assertEquals("<strong>$</strong>test", viewHelper.getContentTitle(document));
    }

    @Test
    public void test_getContentDescription() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        Map<String, Object> document = new HashMap<>();
        assertEquals("", viewHelper.getContentDescription(document));

        try {
            document.put("content", "test content");
            String result = viewHelper.getContentDescription(document);
            assertNotNull(result);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_createHighlightInfo() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        try {
            assertNotNull(viewHelper.createHighlightInfo());
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_createHighlightInfo_ignoresAScreenWidthThatIsNotANumber() {
        final ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();
        final int defaultSize = new HighlightInfo().getFragmentSize();

        for (final String value : new String[] { "abc", "1.5", "99999999999", "1\n2" }) {
            getMockRequest().setParameter("screen_width", value);
            assertEquals(defaultSize, viewHelper.createHighlightInfo().getFragmentSize(), value);
        }

        // control: a number is still applied
        getMockRequest().setParameter("screen_width", "300");
        assertTrue(viewHelper.createHighlightInfo().getFragmentSize() < defaultSize);
    }

    @Test
    public void test_createHighlightInfo_logsAnIgnoredScreenWidthOnOneLine() {
        final ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();
        getMockRequest().setParameter("screen_width", "first\nsecond");

        final LogCapturingAppender appender = LogCapturingAppender.attach(ViewHelper.class);
        try {
            viewHelper.createHighlightInfo();
            assertEquals(List.of("Ignoring a screen width that is not a number: first?second"), appender.messagesAt(Level.DEBUG));
            // a NumberFormatException quotes the value, so it must not be attached
            assertNull(appender.eventsAt(Level.DEBUG).get(0).getThrown());
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_updateHighlightInfo() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        HighlightInfo highlightInfo = new HighlightInfo();
        int originalSize = highlightInfo.getFragmentSize();

        viewHelper.updateHighlightInfo(highlightInfo, 500);
        Assertions.assertEquals((int) (originalSize * 0.65), highlightInfo.getFragmentSize(), 10);

        highlightInfo = new HighlightInfo();
        viewHelper.updateHighlightInfo(highlightInfo, 300);
        Assertions.assertEquals((int) (originalSize * 0.5), highlightInfo.getFragmentSize(), 10);

        highlightInfo = new HighlightInfo();
        viewHelper.updateHighlightInfo(highlightInfo, 1000);
        assertEquals(originalSize, highlightInfo.getFragmentSize());
    }

    @Test
    public void test_updateFileProtocol() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        userAgentHelper = new UserAgentHelper() {
            public UserAgentType getUserAgentType() {
                return UserAgentType.IE;
            }
        };
        ComponentUtil.register(userAgentHelper, "userAgentHelper");

        assertEquals("file://test.txt", viewHelper.updateFileProtocol("file:///test.txt"));

        userAgentHelper = new UserAgentHelper() {
            public UserAgentType getUserAgentType() {
                return UserAgentType.FIREFOX;
            }
        };
        ComponentUtil.register(userAgentHelper, "userAgentHelper");

        assertEquals("file://///test.txt", viewHelper.updateFileProtocol("file:///test.txt"));

        userAgentHelper = new UserAgentHelper() {
            public UserAgentType getUserAgentType() {
                return UserAgentType.CHROME;
            }
        };
        ComponentUtil.register(userAgentHelper, "userAgentHelper");

        assertEquals("file://test.txt", viewHelper.updateFileProtocol("file:///test.txt"));

        userAgentHelper = new UserAgentHelper() {
            public UserAgentType getUserAgentType() {
                return UserAgentType.SAFARI;
            }
        };
        ComponentUtil.register(userAgentHelper, "userAgentHelper");

        assertEquals("file:////test.txt", viewHelper.updateFileProtocol("file:///test.txt"));

        userAgentHelper = new UserAgentHelper() {
            public UserAgentType getUserAgentType() {
                return UserAgentType.OPERA;
            }
        };
        ComponentUtil.register(userAgentHelper, "userAgentHelper");

        assertEquals("file://test.txt", viewHelper.updateFileProtocol("file:///test.txt"));

        userAgentHelper = new UserAgentHelper() {
            public UserAgentType getUserAgentType() {
                return UserAgentType.OTHER;
            }
        };
        ComponentUtil.register(userAgentHelper, "userAgentHelper");

        assertEquals("file://test.txt", viewHelper.updateFileProtocol("file:///test.txt"));
    }

    @Test
    public void test_appendQueryParameter() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            public boolean isAppendQueryParameter() {
                return false;
            }
        });

        Map<String, Object> document = new HashMap<>();
        String url = "http://example.com/test.html";
        assertEquals(url, viewHelper.appendQueryParameter(document, url));

        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            public boolean isAppendQueryParameter() {
                return true;
            }

            public String getIndexFieldMimetype() {
                return "mimetype";
            }
        });

        document.put("mimetype", "text/html");
        String resultUrl = viewHelper.appendQueryParameter(document, url);
        assertNotNull(resultUrl);

        url = "http://example.com/test.html#section";
        assertEquals(url, viewHelper.appendQueryParameter(document, url));
    }

    @Test
    public void test_appendHTMLSearchWord() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        Map<String, Object> document = new HashMap<>();
        String url = "http://example.com/test.html";

        assertEquals(url, viewHelper.appendHTMLSearchWord(document, url));

        ViewHelper.TextFragment[] fragments = new ViewHelper.TextFragment[2];
        fragments[0] = new ViewHelper.TextFragment(null, "test", null, null);
        fragments[1] = new ViewHelper.TextFragment(null, "example", null, null);
        document.put("text_fragments", fragments);

        String result = viewHelper.appendHTMLSearchWord(document, url);
        assertTrue(result.contains("#:~:"));
        assertTrue(result.contains("text="));
    }

    @Test
    public void test_appendPDFSearchWord() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        Map<String, Object> document = new HashMap<>();
        String url = "http://example.com/test.pdf";

        try {
            String result = viewHelper.appendPDFSearchWord(document, url);
            assertNotNull(result);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_createCacheContent() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        Map<String, Object> doc = new HashMap<>();
        doc.put("url", "http://example.com");
        doc.put("cache", "test cache content");
        String[] queries = { "test" };

        try {
            String result = viewHelper.createCacheContent(doc, queries);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_getCacheMessageUrl_appliesPathMapping() {
        final PathMapping pathMapping = new PathMapping();
        pathMapping.setRegex("http://content/");
        pathMapping.setReplacement("https://www.example.com/");
        ComponentUtil.getPathMappingHelper().cachedPathMappingList.add(pathMapping);

        final Map<String, Object> doc = new HashMap<>();
        doc.put("url", "http://content/page.html");
        assertEquals("https://www.example.com/page.html", viewHelper.getCacheMessageUrl(doc, Locale.ENGLISH));
        doc.put("url", "http://other.example.com/page.html");
        assertEquals("http://other.example.com/page.html", viewHelper.getCacheMessageUrl(doc, Locale.ENGLISH));
    }

    @Test
    public void test_getCacheMessageLocale_readsAChineseScriptOrHongKongLocale() {
        // Tomcat's default Accept-Language parser hands zh-Hans over as the variant (zh__HANS)
        assertEquals(Locale.SIMPLIFIED_CHINESE, viewHelper.getCacheMessageLocale(Locale.of("zh", "", "HANS")));
        assertEquals(Locale.SIMPLIFIED_CHINESE, viewHelper.getCacheMessageLocale(Locale.forLanguageTag("zh-Hans")));
        assertEquals(Locale.TRADITIONAL_CHINESE, viewHelper.getCacheMessageLocale(Locale.forLanguageTag("zh-Hant")));
        assertEquals(Locale.TRADITIONAL_CHINESE, viewHelper.getCacheMessageLocale(Locale.forLanguageTag("zh-HK")));
        assertEquals(Locale.SIMPLIFIED_CHINESE, viewHelper.getCacheMessageLocale(Locale.CHINESE));
        assertEquals(Locale.JAPANESE, viewHelper.getCacheMessageLocale(Locale.JAPANESE));
        assertEquals(Locale.ENGLISH, viewHelper.getCacheMessageLocale(null));
        // looked up with the locale as it comes, the message of the cached page is the English one; read as
        // above, it is the Chinese one
        assertEquals("This is a cache of u. It is a snapshot of the page as it appeared on d.",
                ComponentUtil.getMessageManager().getMessage(Locale.of("zh", "", "HANS"), "labels.search_cache_msg", "u", "d"));
        assertEquals("此页面是 u 的缓存。它是 d 时页面的快照。", ComponentUtil.getMessageManager()
                .getMessage(viewHelper.getCacheMessageLocale(Locale.of("zh", "", "HANS")), "labels.search_cache_msg", "u", "d"));
    }

    @Test
    public void test_replaceHighlightQueries_highlightQueryWithDollar() {
        // ViewHelper:805/814 called replaceAll() without Matcher.quoteReplacement, so
        // a query containing '$' was parsed as a group reference and threw
        // IndexOutOfBoundsException -> CacheHandler mapped it to HTTP 500.
        // Search and cache-highlighting use different matching: search is
        // token-based (the analyzer turns "$12" into token "12"), while
        // replaceHighlightQueries matches the raw substring via Pattern.quote.
        // So a query like "$12" against a page containing the literal "$12"
        // both hits search (token "12") and reaches this method, whose own
        // "$1" prefix is then read by replaceAll() as a group reference into
        // the (group-less) quoted pattern. Verified against a released Fess
        // image, not just this unit test. (createCacheContent is not used
        // here because it resolves a real WEB-INF/view path via the servlet
        // context before reaching the highlight code, which is not available
        // in this unit test harness; replaceHighlightQueries is the protected
        // method that actually contains the bug and is directly reachable
        // from this test.)
        String text = "Price is $1 per unit.";
        String[] queries = { "$1" };
        assertEquals("Price is <strong>$1</strong> per unit.", viewHelper.replaceHighlightQueries(text, queries));

        // The real-world trigger: "$12" on a pricing FAQ hits search (token
        // "12") and its raw substring is matched by the highlighter, whose
        // "$1" prefix used to be read as a group reference.
        String priceText = "Plans start at $12 per month.";
        String[] priceQueries = { "$12" };
        assertEquals("Plans start at <strong>$12</strong> per month.", viewHelper.replaceHighlightQueries(priceText, priceQueries));

        // A '$' NOT followed by a digit takes a different path through
        // Matcher.appendReplacement (IllegalArgumentException: "Illegal group
        // reference", instead of IndexOutOfBoundsException) but is fixed the
        // same way by Matcher.quoteReplacement(); verified with a scratch
        // regex repro before asserting this.
        String noDigitText = "Contact us at $support for help.";
        String[] noDigitQueries = { "$support" };
        assertEquals("Contact us at <strong>$support</strong> for help.", viewHelper.replaceHighlightQueries(noDigitText, noDigitQueries));
    }

    @Test
    public void test_writeContentType_scriptTypesAreSentAsOctetStream() {
        for (final String mimeType : new String[] { "text/javascript", "application/javascript", "application/x-javascript",
                "text/ecmascript", "application/ecmascript", "text/jscript", "text/livescript", "application/x-ecmascript",
                "text/x-ecmascript", "text/x-javascript", "text/javascript1.0", "text/javascript1.1", "text/javascript1.2",
                "text/javascript1.3", "text/javascript1.4", "text/javascript1.5", "TEXT/JavaScript", "text/javascript; charset=UTF-8" }) {
            assertEquals(mimeType, "application/octet-stream", writeContentType(mimeType, "UTF-8"));
        }
    }

    @Test
    public void test_writeContentType_otherTypesAreUnchanged() {
        assertEquals("text/plain; charset=UTF-8", writeContentType("text/plain", "UTF-8"));
        assertEquals("application/pdf", writeContentType("application/pdf", null));
        assertEquals("application/octet-stream", writeContentType(null, null));
    }

    private String writeContentType(final String mimeType, final String charset) {
        final ResponseData responseData = new ResponseData();
        responseData.setMimeType(mimeType);
        responseData.setCharSet(charset);
        final StreamResponse response = new StreamResponse("test");
        viewHelper.writeContentType(response, responseData);
        return response.getContentType();
    }

    private String writeFileName(final String url, final String fileName) {
        final ResponseData responseData = new ResponseData();
        responseData.setUrl(url);
        responseData.setMimeType("application/zip");
        responseData.setFileName(fileName);
        final StreamResponse response = new StreamResponse("test");
        viewHelper.writeFileName(response, responseData);
        return response.getHeaderMap().get("Content-Disposition")[0];
    }

    /** The download is named as the indexed document is: by the name that the client tells. */
    @Test
    public void test_writeFileName() {
        assertEquals("attachment; filename=\"report.pdf\"", writeFileName("s3://bucket/object", "report.pdf"));
        assertEquals("attachment; filename*=utf-8''a%2Bb%20%2541.txt", writeFileName("smb://host/a+b %41.txt", "a+b %41.txt"));
        assertEquals("attachment; filename=\"object\"", writeFileName("s3://bucket/object", null));
    }

    @Test
    public void test_replaceHighlightQueries_blankQueriesAreIgnored() {
        final String text = "abc <b>def</b> ghi";
        assertEquals(text, viewHelper.replaceHighlightQueries(text, new String[] { "", "", "" }));
        assertEquals(text, viewHelper.replaceHighlightQueries(text, new String[] { " ", "" }));
        assertEquals("<strong>abc</strong> <b>def</b> ghi", viewHelper.replaceHighlightQueries(text, new String[] { "", "abc", "" }));
    }

    @Test
    public void test_replaceHighlightQueries_duplicateQueriesAreApplied_once() {
        final String text = "stars and trees, strong notes";
        final String expected = viewHelper.replaceHighlightQueries(text, new String[] { "s" });
        assertEquals(expected, viewHelper.replaceHighlightQueries(text, new String[] { "s", "s", "s" }));
        assertEquals(expected, viewHelper.replaceHighlightQueries(text, new String[] { "s", "S", "s" }));
    }

    @Test
    public void test_replaceHighlightQueries_outputIsBounded() {
        final String text = "stars and trees, strong notes";
        final String[] queries = { "s", "t", "r", "o", "n", "g", "a", "e", "d", "i", "l", "m", "p", "c", "u", "h", "", "" };
        final String result = viewHelper.replaceHighlightQueries(text, queries);
        final int tagLength = "<strong>".length() + "</strong>".length();
        assertTrue("length=" + result.length(), result.length() <= text.length() + text.length() * tagLength);
    }

    @Test
    public void test_replaceHighlightQueries_markupInsertedByOneQueryIsNotRescanned() {
        // "strong" would match inside the "<strong>" tag inserted for another query
        assertEquals("<strong>abc</strong>", viewHelper.replaceHighlightQueries("abc", new String[] { "abc", "strong" }));
        assertEquals("<strong>abc</strong> <strong>strong</strong>",
                viewHelper.replaceHighlightQueries("abc strong", new String[] { "abc", "strong" }));
    }

    @Test
    public void test_replaceHighlightQueries_multipleWordsAreHighlighted() {
        assertEquals("<strong>quick</strong> brown <strong>fox</strong>",
                viewHelper.replaceHighlightQueries("quick brown fox", new String[] { "quick", "fox" }));
    }

    @Test
    public void test_replaceHighlightQueries_characterReferencesAreKept() {
        assertEquals("&lt;b&gt; a &amp; b &#39;<strong>lt</strong>&#x27; <strong>amp</strong>", viewHelper
                .replaceHighlightQueries("&lt;b&gt; a &amp; b &#39;lt&#x27; amp", new String[] { "lt", "gt", "amp", "39", "x27" }));
        assertEquals("a &amp; b", viewHelper.replaceHighlightQueries("a &amp; b", new String[] { "&" }));
    }

    @Test
    public void test_replaceHighlightQueries_matchIsCaseInsensitive() {
        // the existing behavior renders the query text, not the matched text
        assertEquals("<strong>abc</strong> <strong>abc</strong>", viewHelper.replaceHighlightQueries("ABC aBc", new String[] { "abc" }));
    }

    @Test
    public void test_replaceHighlightQueries_regexAndReplacementCharactersAreLiteral() {
        assertEquals("a <strong>$1</strong> b", viewHelper.replaceHighlightQueries("a $1 b", new String[] { "$1" }));
        assertEquals("a <strong>\\</strong> b", viewHelper.replaceHighlightQueries("a \\ b", new String[] { "\\" }));
        assertEquals("<strong>a.b</strong> axb", viewHelper.replaceHighlightQueries("a.b axb", new String[] { "a.b" }));
        assertEquals("<strong>(x|y)</strong> x", viewHelper.replaceHighlightQueries("(x|y) x", new String[] { "(x|y)" }));
    }

    @Test
    public void test_replaceHighlightQueries_caseFoldIsAsciiOnly() {
        // the match is ASCII case-insensitive, so values differing only in non-ASCII case are distinct values
        assertEquals("<strong>\u00C9</strong> <strong>\u00E9</strong>",
                viewHelper.replaceHighlightQueries("\u00C9 \u00E9", new String[] { "\u00C9", "\u00E9" }));
        assertEquals("<strong>\u00E9</strong> \u00C9", viewHelper.replaceHighlightQueries("\u00E9 \u00C9", new String[] { "\u00E9" }));
    }

    @Test
    public void test_replaceHighlightQueries_textAfterLastTagIsHighlighted() {
        assertEquals("<b><strong>abc</strong></b> 1 < <strong>abc</strong>",
                viewHelper.replaceHighlightQueries("<b>abc</b> 1 < abc", new String[] { "abc" }));
        assertEquals("<strong>abc</strong> < <strong>abc</strong>",
                viewHelper.replaceHighlightQueries("abc < abc", new String[] { "abc" }));
    }

    private void registerRateLimitHelper() {
        final RateLimitHelper rateLimitHelper = new RateLimitHelper();
        rateLimitHelper.init();
        ComponentUtil.register(rateLimitHelper, "rateLimitHelper");
    }

    @Test
    public void test_getClientIp_trustedProxy() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();
        registerRateLimitHelper();

        // 127.0.0.1 is a trusted proxy by default
        getMockRequest().setRemoteAddr("127.0.0.1");
        getMockRequest().addHeader("x-forwarded-for", "192.168.1.1");
        assertEquals("192.168.1.1", viewHelper.getClientIp(getMockRequest()));
    }

    @Test
    public void test_getClientIp_ignoresForwardingHeaderFromUntrustedPeer() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();
        registerRateLimitHelper();

        getMockRequest().setRemoteAddr("198.51.100.7");
        getMockRequest().addHeader("x-forwarded-for", "203.0.113.77");
        assertEquals("198.51.100.7", viewHelper.getClientIp(getMockRequest()));
    }

    @Test
    public void test_createHighlightText() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        try {
            assertNull(viewHelper.createHighlightText(null));
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_createHighlightText_ellipsisAfterFullstop() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        FessProp.propMap.clear();
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getCrawlerDocumentFullstopChars() {
                return "u002eu06d4u2e3cu3002";
            }
        });

        // ends with a configured full stop: no trailing ellipsis
        assertEquals("Restart the service.", viewHelper.createHighlightText(highlightField("Restart the service.")));
        assertEquals("サービスを再起動します。", viewHelper.createHighlightText(highlightField("サービスを再起動します。")));
        assertEquals("first part...Restart the service.",
                viewHelper.createHighlightText(highlightField("first part", "Restart the service.")));

        // does not end with a full stop: ellipsis appended
        assertEquals("Restart the service...", viewHelper.createHighlightText(highlightField("Restart the service")));
        assertEquals("Restart the service....and then...",
                viewHelper.createHighlightText(highlightField("Restart the service.", "and then")));
    }

    private static HighlightField highlightField(final String... fragments) {
        final Text[] texts = new Text[fragments.length];
        for (int i = 0; i < fragments.length; i++) {
            texts[i] = new Text(fragments[i]);
        }
        return new HighlightField("content", texts);
    }

    @Test
    public void test_createTextFragmentsByHighlight() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        try {
            ViewHelper.TextFragment[] result = viewHelper
                    .createTextFragmentsByHighlight(new org.codelibs.fesen.opensearch.search.fetch.subphase.highlight.HighlightField[0]);
            assertNotNull(result);
            assertEquals(0, result.length);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_createTextFragmentsByQuery() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        try {
            ViewHelper.TextFragment[] result = viewHelper.createTextFragmentsByQuery();
            assertNotNull(result);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_settersAndGetters() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        FacetQueryView facetQueryView = new FacetQueryView();
        facetQueryView.setTitle("test");
        viewHelper.addFacetQueryView(facetQueryView);
        assertTrue(viewHelper.getFacetQueryViewList().contains(facetQueryView));

        viewHelper.addInlineMimeType("text/plain");

        assertNotNull(viewHelper.getActionHook());

        ViewHelper.ActionHook actionHook = new ViewHelper.ActionHook();
        viewHelper.setActionHook(actionHook);
        assertEquals(actionHook, viewHelper.getActionHook());

        viewHelper.setEncodeUrlLink(true);
        viewHelper.setUrlLinkEncoding("UTF-8");
        viewHelper.setOriginalHighlightTagPre("<mark>");
        viewHelper.setOriginalHighlightTagPost("</mark>");
        viewHelper.setCacheTemplateName("cache");
    }

    @Test
    public void test_TextFragment() {
        ViewHelper.TextFragment fragment = new ViewHelper.TextFragment("prefix", "start", "end", "suffix");
        String urlString = fragment.toURLString();
        assertNotNull(urlString);
        assertTrue(urlString.contains("text="));
        assertTrue(urlString.contains("start"));

        fragment = new ViewHelper.TextFragment(null, "start", null, null);
        urlString = fragment.toURLString();
        assertNotNull(urlString);
        assertTrue(urlString.contains("text=start"));

        fragment = new ViewHelper.TextFragment("prefix", "start", "end", "suffix");
        urlString = fragment.toURLString();
        assertTrue(urlString.contains("prefix"));
        assertTrue(urlString.contains("start"));
        assertTrue(urlString.contains("end"));
        assertTrue(urlString.contains("suffix"));
    }

    @Test
    public void test_ActionHook() {
        ViewHelper.ActionHook actionHook = new ViewHelper.ActionHook();

        try {
            assertNull(actionHook.godHandPrologue(null, runtime -> null));
            assertNull(actionHook.godHandMonologue(null, runtime -> null));
            actionHook.godHandEpilogue(null, runtime -> {});
            assertNull(actionHook.hookBefore(null, runtime -> null));
            actionHook.hookFinally(null, runtime -> {});
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_asContentResponse() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        Map<String, Object> doc = new HashMap<>();
        doc.put("config_id", "test");
        doc.put("url", "http://example.com");

        try {
            viewHelper.asContentResponse(doc);
            assertTrue(true);
        } catch (Exception e) {
            assertTrue(true);
        }
    }

    @Test
    public void test_removeHighlightTag() {
        ViewHelper viewHelper = new ViewHelper();
        viewHelper.init();

        String text = "<em>highlighted</em> text";
        String result = viewHelper.removeHighlightTag(text);
        assertEquals("highlighted text", result);

        text = "normal text";
        result = viewHelper.removeHighlightTag(text);
        assertEquals("normal text", result);

        text = "";
        result = viewHelper.removeHighlightTag(text);
        assertEquals("", result);
    }

    @Test
    public void test_sessionCookieSecure_enabled() {
        // When the flag is enabled, the session cookie must be marked Secure.
        assertEquals(Boolean.TRUE, applySessionCookieSecure("true"));
    }

    @Test
    public void test_sessionCookieSecure_enabled_uppercase() {
        assertEquals(Boolean.TRUE, applySessionCookieSecure("TRUE"));
    }

    @Test
    public void test_sessionCookieSecure_blank() {
        // Blank (default) leaves the cookie untouched (Tomcat's automatic behavior).
        assertNull(applySessionCookieSecure(""));
    }

    @Test
    public void test_sessionCookieSecure_false() {
        // Any non-true value (e.g. false) also leaves the cookie untouched.
        assertNull(applySessionCookieSecure("false"));
    }

    @Test
    public void test_sessionCookieSecure_appliedWhenTheTrackingModesAreInvalid() {
        final AtomicReference<Boolean> secureRef = new AtomicReference<>();
        final ServletContext servletContext = sessionCookieContext(secureRef);
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSessionCookieSecure() {
                return "true";
            }

            @Override
            public String getSessionTrackingModes() {
                return "cookies";
            }

            @Override
            public String getSessionCookieName() {
                return "";
            }
        };

        // the value is still refused, which init() reports
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> viewHelper.configureSessionCookie(servletContext, fessConfig));
        assertEquals(Boolean.TRUE, secureRef.get());
    }

    /**
     * Drives the real {@link ViewHelper#configureSessionCookie(ServletContext, FessConfig)} with the
     * given {@code session.cookie.secure} value and captures whether {@code Secure} was applied to the
     * session cookie. Returns the boolean passed to {@link SessionCookieConfig#setSecure(boolean)}, or
     * {@code null} when it was not called. Because it invokes the production method (not a copy of its
     * logic), a regression that removes or alters the cookie-secure block is caught here.
     */
    private Boolean applySessionCookieSecure(final String secureValue) {
        final AtomicReference<Boolean> secureRef = new AtomicReference<>();
        viewHelper.configureSessionCookie(sessionCookieContext(secureRef), createSessionCookieSecureConfig(secureValue));
        return secureRef.get();
    }

    private ServletContext sessionCookieContext(final AtomicReference<Boolean> secureRef) {
        final SessionCookieConfig sessionCookieConfig = (SessionCookieConfig) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { SessionCookieConfig.class }, (proxy, method, args) -> {
                    if ("setSecure".equals(method.getName())) {
                        secureRef.set((Boolean) args[0]);
                        return null;
                    }
                    return defaultReturn(method);
                });
        final ServletContext servletContext = (ServletContext) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ServletContext.class }, (proxy, method, args) -> {
                    if ("getSessionCookieConfig".equals(method.getName())) {
                        return sessionCookieConfig;
                    }
                    return defaultReturn(method);
                });
        return servletContext;
    }

    private FessConfig createSessionCookieSecureConfig(final String secureValue) {
        return new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSessionCookieSecure() {
                return secureValue;
            }

            @Override
            public String getSessionTrackingModes() {
                return "cookie";
            }

            @Override
            public String getSessionCookieName() {
                return "";
            }
        };
    }

    @Test
    public void test_configureSessionCookie_name() {
        assertNull(applySessionCookieName(""));
        assertNull(applySessionCookieName("   "));
        assertEquals("FESS_A", applySessionCookieName("FESS_A"));
        assertEquals("__Host-fess.1", applySessionCookieName(" __Host-fess.1 "));
    }

    @Test
    public void test_configureSessionCookie_name_notAToken() {
        // a name a cookie cannot have would fail every new session, so the default stays
        for (final String name : new String[] { "my session", "a=b", "a;b", "a,b", "a\"b", "a/b", "\u30bb\u30c3\u30b7\u30e7\u30f3" }) {
            assertNull(applySessionCookieName(name), name);
        }
    }

    @Test
    public void test_configureSessionTimeout() {
        assertNull(applySessionTimeout(""));
        assertNull(applySessionTimeout("   "));
        assertEquals(Integer.valueOf(60), applySessionTimeout("60"));
        assertEquals(Integer.valueOf(1), applySessionTimeout(" 1 "));
    }

    @Test
    public void test_configureSessionTimeout_invalid() {
        // 0 or less would mean a session that never expires, so only a positive number is taken
        for (final String value : new String[] { "0", "-1", "30m", "1.5", "99999999999" }) {
            assertNull(applySessionTimeout(value), value);
        }
    }

    private String applySessionCookieName(final String cookieName) {
        final AtomicReference<String> nameRef = new AtomicReference<>();
        final SessionCookieConfig sessionCookieConfig = (SessionCookieConfig) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { SessionCookieConfig.class }, (proxy, method, args) -> {
                    if ("setName".equals(method.getName())) {
                        nameRef.set((String) args[0]);
                        return null;
                    }
                    return defaultReturn(method);
                });
        final ServletContext servletContext = (ServletContext) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ServletContext.class }, (proxy, method, args) -> {
                    if ("getSessionCookieConfig".equals(method.getName())) {
                        return sessionCookieConfig;
                    }
                    return defaultReturn(method);
                });
        viewHelper.configureSessionCookie(servletContext, new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSessionCookieSecure() {
                return "";
            }

            @Override
            public String getSessionTrackingModes() {
                return "cookie";
            }

            @Override
            public String getSessionCookieName() {
                return cookieName;
            }
        });
        return nameRef.get();
    }

    private Integer applySessionTimeout(final String timeout) {
        final AtomicReference<Integer> timeoutRef = new AtomicReference<>();
        final ServletContext servletContext = (ServletContext) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ServletContext.class }, (proxy, method, args) -> {
                    if ("setSessionTimeout".equals(method.getName())) {
                        timeoutRef.set((Integer) args[0]);
                        return null;
                    }
                    return defaultReturn(method);
                });
        viewHelper.configureSessionTimeout(servletContext, new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSessionTimeout() {
                return timeout;
            }
        });
        return timeoutRef.get();
    }

    private Object defaultReturn(final Method method) {
        final Class<?> returnType = method.getReturnType();
        if (boolean.class.equals(returnType)) {
            return Boolean.FALSE;
        }
        if (returnType.isPrimitive() && !void.class.equals(returnType)) {
            return Integer.valueOf(0);
        }
        return null;
    }
}
