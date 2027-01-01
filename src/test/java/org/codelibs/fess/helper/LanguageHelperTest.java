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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.apache.tika.langdetect.optimaize.OptimaizeLangDetector;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.codelibs.fesen.opensearch.script.Script;

public class LanguageHelperTest extends UnitFessTestCase {

    private LanguageHelper languageHelper;

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        languageHelper = new LanguageHelper();
        languageHelper.langFields = new String[] { "title", "content" };
        languageHelper.supportedLanguages = new String[] { "ja", "en", "zh", "ko" };
        languageHelper.maxTextLength = 1000;

        // Setup mock FessConfig
        ComponentUtil.setFessConfig(new MockFessConfig());
    }

    private static final String REINDEX_SCRIPT =
            "def docLang=ctx._source['lang'];if(docLang instanceof List){docLang=docLang.isEmpty()?null:docLang[0]}" //
                    + "if(docLang instanceof String){docLang=docLang.toLowerCase(Locale.ROOT).replace('_','-');" //
                    + "if(['ja','en','zh','ko'].contains(docLang)){" //
                    + "ctx._source['title_'+docLang]=ctx._source['title'];ctx._source['content_'+docLang]=ctx._source['content']}}";

    @Test
    public void test_createScript() {
        // the language is read from the indexed document by the script, not from the given document
        Map<String, Object> doc = new HashMap<>();
        assertEquals("aaa;" + REINDEX_SCRIPT, languageHelper.createScript(doc, "aaa").getIdOrCode());

        doc.put("lang", "ja");
        assertEquals("aaa;" + REINDEX_SCRIPT, languageHelper.createScript(doc, "aaa").getIdOrCode());
    }

    @Test
    public void test_createScript_hyphenatedLanguage() {
        languageHelper.supportedLanguages = new String[] { "ja", "zh_CN", "pt_BR" };
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "zh-cn");
        assertEquals(
                "aaa;def docLang=ctx._source['lang'];if(docLang instanceof List){docLang=docLang.isEmpty()?null:docLang[0]}"
                        + "if(docLang instanceof String){docLang=docLang.toLowerCase(Locale.ROOT).replace('_','-');"
                        + "if(['ja','zh-cn','pt-br'].contains(docLang)){"
                        + "ctx._source['title_'+docLang]=ctx._source['title'];ctx._source['content_'+docLang]=ctx._source['content']}}",
                languageHelper.createScript(doc, "aaa").getIdOrCode());
    }

    @Test
    public void test_getReindexScriptSource() {
        assertEquals(REINDEX_SCRIPT, languageHelper.getReindexScriptSource());
    }

    @Test
    public void test_getReindexScriptSource_languagesNormalizedAndFiltered() {
        // a tag is written once, normalized, and only when it can be put into the script as it is
        languageHelper.langFields = new String[] { "title" };
        languageHelper.supportedLanguages = new String[] { "zh_CN", "zh-cn", "ZH-TW", "", "x'y", "a\"b" };
        assertEquals(
                "def docLang=ctx._source['lang'];if(docLang instanceof List){docLang=docLang.isEmpty()?null:docLang[0]}"
                        + "if(docLang instanceof String){docLang=docLang.toLowerCase(Locale.ROOT).replace('_','-');"
                        + "if(['zh-cn','zh-tw'].contains(docLang)){ctx._source['title_'+docLang]=ctx._source['title']}}",
                languageHelper.getReindexScriptSource());
    }

    @Test
    public void test_appendReindexScript() {
        assertEquals("aaa;" + REINDEX_SCRIPT, languageHelper.appendReindexScript("aaa"));
        assertEquals("aaa;" + REINDEX_SCRIPT, languageHelper.appendReindexScript(" aaa \n"));
        // painless rejects ";;" and "};"
        assertEquals("aaa;" + REINDEX_SCRIPT, languageHelper.appendReindexScript("aaa;"));
        assertEquals("if(x){y}" + REINDEX_SCRIPT, languageHelper.appendReindexScript("if(x){y}"));
        // a brace that closes an array initializer ends an expression (the Label Updater job): a semicolon must separate the statements
        assertEquals("ctx._source.label=new String[]{\"a\",\"b\"};" + REINDEX_SCRIPT,
                languageHelper.appendReindexScript("ctx._source.label=new String[]{\"a\",\"b\"}"));
        assertEquals("ctx._source.label=new String[]{};" + REINDEX_SCRIPT,
                languageHelper.appendReindexScript("ctx._source.label=new String[]{}"));
        assertEquals("ctx._source.label=new String[] {\"a\"};" + REINDEX_SCRIPT,
                languageHelper.appendReindexScript("ctx._source.label=new String[] {\"a\"}"));
        assertEquals("if(x){ctx._source.label=new String[]{\"a\"}}" + REINDEX_SCRIPT,
                languageHelper.appendReindexScript("if(x){ctx._source.label=new String[]{\"a\"}}"));
        // braces inside a string literal are not counted
        assertEquals("ctx._source.label=new String[]{\"a}\"};" + REINDEX_SCRIPT,
                languageHelper.appendReindexScript("ctx._source.label=new String[]{\"a}\"}"));
        assertEquals("ctx._source.label=new String[]{\"a{\"};" + REINDEX_SCRIPT,
                languageHelper.appendReindexScript("ctx._source.label=new String[]{\"a{\"}"));
        assertEquals("if(x){y=\"}\"}" + REINDEX_SCRIPT, languageHelper.appendReindexScript("if(x){y=\"}\"}"));
        assertEquals(REINDEX_SCRIPT, languageHelper.appendReindexScript(""));
        assertEquals(REINDEX_SCRIPT, languageHelper.appendReindexScript(null));
    }

    @Test
    public void test_appendReindexScript_nothingToCopy() {
        languageHelper.langFields = new String[] {};
        assertEquals("aaa", languageHelper.appendReindexScript("aaa"));

        languageHelper.langFields = new String[] { "title", "content" };
        languageHelper.supportedLanguages = new String[] {};
        assertEquals("aaa", languageHelper.appendReindexScript("aaa"));
    }

    @Test
    public void test_restoreLanguageFields() {
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "ja");
        doc.put("title", "タイトル");
        doc.put("content", "本文");
        languageHelper.restoreLanguageFields(doc);
        assertEquals("タイトル", doc.get("title_ja"));
        assertEquals("本文", doc.get("content_ja"));
        assertEquals("ja", doc.get("lang"));
    }

    @Test
    public void test_restoreLanguageFields_unnormalizedLanguage() {
        // a document indexed before the tag was normalized holds zh_CN
        languageHelper.supportedLanguages = new String[] { "zh_CN" };
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "zh_CN");
        doc.put("content", "内容");
        languageHelper.restoreLanguageFields(doc);
        assertEquals("内容", doc.get("content_zh-cn"));
        assertNull(doc.get("content_zh_CN"));
    }

    @Test
    public void test_restoreLanguageFields_noOrUnsupportedLanguage() {
        // no language is detected: the detector is not set, and would throw if it were called
        languageHelper.setDetector(null);
        Map<String, Object> doc = new HashMap<>();
        doc.put("content", "This is an English text.");
        languageHelper.restoreLanguageFields(doc);
        assertNull(doc.get("lang"));
        assertEquals(1, doc.size());

        doc.put("lang", "xx");
        languageHelper.restoreLanguageFields(doc);
        assertNull(doc.get("content_xx"));
        assertEquals(2, doc.size());
    }

    @Test
    public void test_restoreLanguageFields_listLanguage() {
        // a document saved on the search list screen holds lang as a list (index.admin.array.fields)
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", java.util.List.of("ja"));
        doc.put("content", "本文");
        languageHelper.restoreLanguageFields(doc);
        assertEquals("本文", doc.get("content_ja"));
    }

    @Test
    public void test_restoreLanguageFields_keepsExistingField() {
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "ja");
        doc.put("content", "本文");
        doc.put("content_ja", "既存");
        languageHelper.restoreLanguageFields(doc);
        assertEquals("既存", doc.get("content_ja"));
    }

    @Test
    public void test_init() {
        try {
            languageHelper.init();
            // Should not throw exception
        } catch (Exception e) {
            fail("init() should not throw an exception: " + e.getMessage());
        }
    }

    @Test
    public void test_updateDocument_withExistingLang() {
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "ja");
        doc.put("title", "タイトル");
        doc.put("content", "コンテンツ");

        languageHelper.updateDocument(doc);

        assertEquals("ja", doc.get("lang"));
        assertEquals("タイトル", doc.get("title_ja"));
        assertEquals("コンテンツ", doc.get("content_ja"));
    }

    @Test
    public void test_updateDocument_noLanguageDetected() {
        Map<String, Object> doc = new HashMap<>();
        doc.put("title", "xyz");
        doc.put("content", "xyz");

        // Without a real detector, this will throw NullPointerException
        try {
            languageHelper.updateDocument(doc);
            fail("Should throw NullPointerException without detector");
        } catch (NullPointerException e) {
            // Expected since we don't have a detector
        }
    }

    @Test
    public void test_updateDocument_emptyDoc() {
        Map<String, Object> doc = new HashMap<>();

        languageHelper.updateDocument(doc);

        // Should not add any language fields
        assertNull(doc.get("lang"));
        assertEquals(0, doc.size());
    }

    @Test
    public void test_updateDocument_skipExistingLangFields() {
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "ja");
        doc.put("title", "タイトル");
        doc.put("title_ja", "既存のタイトル"); // Should not be overwritten
        doc.put("content", "コンテンツ");

        languageHelper.updateDocument(doc);

        assertEquals("ja", doc.get("lang"));
        assertEquals("既存のタイトル", doc.get("title_ja")); // Should remain unchanged
        assertEquals("コンテンツ", doc.get("content_ja"));
    }

    @Test
    public void test_updateDocument_normalizesExistingLang() {
        // <html lang="zh-CN"> reaches the document as zh_CN, the spelling supported.languages uses. The
        // text is copied to content_zh-cn, so lang has to carry the same tag a detected document gets,
        // or lang:zh-cn does not find the page.
        languageHelper.supportedLanguages = new String[] { "ja", "en", "zh_CN", "zh_TW" };
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "zh_CN");
        doc.put("title", "标题");
        doc.put("content", "内容");

        languageHelper.updateDocument(doc);

        assertEquals("zh-cn", doc.get("lang"));
        assertEquals("标题", doc.get("title_zh-cn"));
        assertEquals("内容", doc.get("content_zh-cn"));
        assertNull(doc.get("content_zh_CN"));
    }

    @Test
    public void test_updateDocument_normalizesExistingLangList() {
        // the admin screen and API hold lang as a list (index.admin.array.fields)
        languageHelper.supportedLanguages = new String[] { "ja", "en", "zh_CN", "zh_TW" };
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", List.of("zh_CN", "xx"));
        doc.put("content", "内容");

        languageHelper.updateDocument(doc);

        assertEquals(List.of("zh-cn", "xx"), doc.get("lang"));
        assertEquals("内容", doc.get("content_zh-cn"));
    }

    @Test
    public void test_updateDocument_bareChineseTagIsResolvedByText() {
        // <html lang="zh"> says no script, and there is no analyzer for content_zh
        languageHelper.setDetector(new OptimaizeLangDetector().loadModels());
        languageHelper.supportedLanguages = new String[] { "ja", "en", "zh_CN", "zh_TW", "zh" };
        final String simplified = "全文检索服务器可以帮助企业快速查找内部文档。系统会定期抓取共享目录中的文件并建立索引，方便员工按照关键词搜索需要的资料。";
        final String traditional = "全文檢索伺服器可以協助企業快速查詢內部文件。系統會定期擷取共用目錄中的檔案並建立索引，方便員工依照關鍵字搜尋需要的資料。";

        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "zh");
        doc.put("content", simplified);
        languageHelper.updateDocument(doc);
        assertEquals("zh-cn", doc.get("lang"));
        assertEquals(simplified, doc.get("content_zh-cn"));
        assertNull(doc.get("content_zh"));

        doc = new HashMap<>();
        doc.put("lang", "zh");
        doc.put("content", traditional);
        languageHelper.updateDocument(doc);
        assertEquals("zh-tw", doc.get("lang"));
        assertEquals(traditional, doc.get("content_zh-tw"));
    }

    @Test
    public void test_updateDocument_bareChineseTagIsSimplifiedWhenTextIsNotRecognized() {
        languageHelper.setDetector(new OptimaizeLangDetector().loadModels());
        languageHelper.supportedLanguages = new String[] { "ja", "en", "zh_CN", "zh_TW", "zh" };
        final Map<String, Object> doc = new HashMap<>();
        doc.put("lang", List.of("zh"));
        doc.put("content", "This page says it is Chinese, but its text is written in English.");
        languageHelper.updateDocument(doc);
        assertEquals(List.of("zh-cn"), doc.get("lang"));
        assertNotNull(doc.get("content_zh-cn"));
    }

    @Test
    public void test_updateDocument_bareChineseTagIsKeptWithoutChineseRegions() {
        languageHelper.setDetector(new OptimaizeLangDetector().loadModels());
        final Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "zh");
        doc.put("content", "全文检索服务器可以帮助企业快速查找内部文档。");
        languageHelper.updateDocument(doc);
        assertEquals("zh", doc.get("lang"));
        assertNotNull(doc.get("content_zh"));
    }

    @Test
    public void test_detectLanguage_blank() {
        assertNull(languageHelper.detectLanguage(null));
        assertNull(languageHelper.detectLanguage(""));
        assertNull(languageHelper.detectLanguage("   "));
    }

    @Test
    public void test_detectLanguage_withoutDetector() {
        // Without a real detector, this would cause NullPointerException
        try {
            languageHelper.detectLanguage("This is English text");
            fail("Should throw NullPointerException without detector");
        } catch (NullPointerException e) {
            // Expected
        }
    }

    @Test
    public void test_detectLanguage_concurrentCalls() throws Exception {
        // the detector keeps the text it is given until the result is read, and the crawler threads
        // share one helper: a call must not read the result of the text of another one
        useBundledDetector();
        final String[] texts = { "全文検索サーバーは社内の文書をすばやく見つけるのに役立ちます。定期的にクロールして索引を作成します。",
                "The search server helps a company to find its internal documents quickly. It crawls them and builds an index.",
                "全文檢索伺服器可以協助企業快速查詢內部文件。系統會定期擷取共用目錄中的檔案並建立索引。" };
        final String[] expected = { "ja", "en", "zh-tw" };
        for (int i = 0; i < texts.length; i++) {
            assertEquals(expected[i], languageHelper.detectLanguage(texts[i]));
        }
        final ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            final List<Future<Integer>> futures = new ArrayList<>();
            for (int t = 0; t < 8; t++) {
                final int offset = t;
                futures.add(executor.submit(() -> {
                    int wrong = 0;
                    for (int n = 0; n < 500; n++) {
                        final int i = (offset + n) % texts.length;
                        if (!expected[i].equals(languageHelper.detectLanguage(texts[i]))) {
                            wrong++;
                        }
                    }
                    return wrong;
                }));
            }
            int wrong = 0;
            for (final Future<Integer> future : futures) {
                wrong += future.get();
            }
            assertEquals(0, wrong);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void test_detectLanguage_japanese() {
        // The profiles of the bundled detector were built from text with every hiragana written as
        // U+3042 and every katakana as U+30A2. Unfolded kana match no profile, so a Japanese text was
        // judged by its kanji alone, which the Chinese profiles cover better, or by its Latin words.
        useBundledDetector();
        assertEquals("ja", languageHelper.detectLanguage("社内の文書管理規程について説明します。作成した文書は定められた期間保管してください。"));
        assertEquals("ja", languageHelper.detectLanguage("日本語の設計文書\nこれは日本語だけで書かれた文書です。\n本文には英語の単語はひとつも含まれていません。\n"));
        assertEquals("ja", languageHelper.detectLanguage("第一条 この法律は、個人情報の適正な取扱いに関し、基本理念及び政府による基本方針の作成その他の個人情報の保護に関する施策の基本となる事項を定める。"));
        assertEquals("ja", languageHelper.detectLanguage("PDF 抽出テスト文書\nPDF 抽出器のための本文です。\n"));
        assertEquals("ja", languageHelper.detectLanguage("ダッシュボードでは、Fess がアクセスしている OpenSearch のクラスターとインデックスを管理するウェブ管理ツールを提供します。"));
    }

    @Test
    public void test_detectLanguage_chinese() {
        useBundledDetector();
        assertEquals("zh-cn", languageHelper.detectLanguage("全文检索服务器可以帮助企业快速查找内部文档。系统会定期抓取共享目录中的文件并建立索引，方便员工按照关键词搜索需要的资料。"));
        assertEquals("zh-tw", languageHelper.detectLanguage("全文檢索伺服器可以協助企業快速查詢內部文件。系統會定期擷取共用目錄中的檔案並建立索引，方便員工依照關鍵字搜尋需要的資料。"));
        // Chinese that quotes a Japanese title or brand name keeps its language: the few kana stay
        // below the share at which they are folded.
        assertEquals("zh-tw", languageHelper.detectLanguage("動畫電影《鬼滅の刃》在台灣上映後票房屢創新高，許多觀眾表示劇情感人，畫面也非常精緻。"));
        assertEquals("zh-cn", languageHelper.detectLanguage("优衣库（ユニクロ）宣布将在上海开设全球最大旗舰店，预计明年春季正式营业。"));
        assertEquals("zh-tw", languageHelper.detectLanguage("作家村上春樹的小說《ノルウェイの森》中文譯名為《挪威的森林》，是他最具代表性的作品之一。"));
        assertEquals("zh-tw", languageHelper.detectLanguage("美國前總統喬・拜登今天在白宮接見來訪的外國代表團，雙方就經濟合作與區域安全交換意見。"));
    }

    @Test
    public void test_detectLanguage_english() {
        useBundledDetector();
        assertEquals("en",
                languageHelper.detectLanguage("This document describes the deployment procedure for the internal search service."));
        assertEquals("en", languageHelper.detectLanguage(
                "The Japanese word ありがとう means thank you, and it is one of the first expressions visitors to Tokyo learn."));
    }

    @Test
    public void test_getDetectText_kanaFolding() {
        // kana are 7 of the 10 kana and kanji: folded
        assertEquals("日本語あアアアアああ", languageHelper.getDetectText("日本語のテキストです"));
        // the prolonged sound mark is in the katakana block, as it was when the profiles were built
        assertEquals("アアアア", languageHelper.getDetectText("ラーメン"));
        // kana are 4 of the 32 kana and kanji: left as they are
        final String chinese = "优衣库（ユニクロ）宣布将在上海开设全球最大旗舰店，预计明年春季正式营业。";
        assertEquals(chinese, languageHelper.getDetectText(chinese));
        // no kana at all: the middle dot is not folded either
        assertEquals("喬・拜登", languageHelper.getDetectText("喬・拜登"));
    }

    private void useBundledDetector() {
        languageHelper.setDetector(new OptimaizeLangDetector().loadModels());
        languageHelper.supportedLanguages = new String[] { "ja", "en", "zh_CN", "zh_TW" };
    }

    @Test
    public void test_getDetectText_shortText() {
        String text = "Short text";
        String result = languageHelper.getDetectText(text);
        assertEquals("Short text", result);
    }

    @Test
    public void test_getDetectText_longText() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 1100; i++) {
            sb.append("a");
        }
        String longText = sb.toString();

        String result = languageHelper.getDetectText(longText);
        assertEquals(1000, result.length());
    }

    @Test
    public void test_getDetectText_whitespaceNormalization() {
        String text = "Text   with\tmultiple\n\r  spaces";
        String result = languageHelper.getDetectText(text);
        assertEquals("Text with multiple spaces", result);
    }

    @Test
    public void test_getSupportedLanguage_supported() {
        assertEquals("ja", languageHelper.getSupportedLanguage("ja"));
        assertEquals("en", languageHelper.getSupportedLanguage("en"));
        assertEquals("zh", languageHelper.getSupportedLanguage("zh"));
        assertEquals("ko", languageHelper.getSupportedLanguage("ko"));
    }

    @Test
    public void test_getSupportedLanguage_unsupported() {
        assertNull(languageHelper.getSupportedLanguage("fr"));
        assertNull(languageHelper.getSupportedLanguage("de"));
        assertNull(languageHelper.getSupportedLanguage("unknown"));
    }

    @Test
    public void test_getSupportedLanguage_blank() {
        assertNull(languageHelper.getSupportedLanguage(null));
        assertNull(languageHelper.getSupportedLanguage(""));
        assertNull(languageHelper.getSupportedLanguage("   "));
    }

    @Test
    public void test_setDetector() {
        // Test with null detector
        languageHelper.setDetector(null);
        assertNull(languageHelper.detector);
    }

    @Test
    public void test_createScript_withBlankLanguage() {
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "");

        Script result = languageHelper.createScript(doc, "aaa");
        assertEquals("aaa;" + REINDEX_SCRIPT, result.getIdOrCode());
    }

    @Test
    public void test_createScript_withNullLanguage() {
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", null);

        Script result = languageHelper.createScript(doc, "aaa");
        assertEquals("aaa;" + REINDEX_SCRIPT, result.getIdOrCode());
    }

    @Test
    public void test_createScript_multipleFields() {
        languageHelper.langFields = new String[] { "title", "content", "description" };

        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "ja");

        Script result = languageHelper.createScript(doc, "test");
        assertEquals("test;def docLang=ctx._source['lang'];if(docLang instanceof List){docLang=docLang.isEmpty()?null:docLang[0]}"
                + "if(docLang instanceof String){docLang=docLang.toLowerCase(Locale.ROOT).replace('_','-');"
                + "if(['ja','en','zh','ko'].contains(docLang)){ctx._source['title_'+docLang]=ctx._source['title'];"
                + "ctx._source['content_'+docLang]=ctx._source['content'];ctx._source['description_'+docLang]=ctx._source['description']}}",
                result.getIdOrCode());
    }

    @Test
    public void test_getReindexScriptSource_singleField() {
        languageHelper.langFields = new String[] { "title" };

        String result = languageHelper.getReindexScriptSource();
        assertEquals("def docLang=ctx._source['lang'];if(docLang instanceof List){docLang=docLang.isEmpty()?null:docLang[0]}"
                + "if(docLang instanceof String){docLang=docLang.toLowerCase(Locale.ROOT).replace('_','-');"
                + "if(['ja','en','zh','ko'].contains(docLang)){ctx._source['title_'+docLang]=ctx._source['title']}}", result);
    }

    @Test
    public void test_getReindexScriptSource_multipleFields() {
        languageHelper.langFields = new String[] { "title", "content", "description" };

        String result = languageHelper.getReindexScriptSource();
        assertEquals("def docLang=ctx._source['lang'];if(docLang instanceof List){docLang=docLang.isEmpty()?null:docLang[0]}"
                + "if(docLang instanceof String){docLang=docLang.toLowerCase(Locale.ROOT).replace('_','-');"
                + "if(['ja','en','zh','ko'].contains(docLang)){ctx._source['title_'+docLang]=ctx._source['title'];"
                + "ctx._source['content_'+docLang]=ctx._source['content'];ctx._source['description_'+docLang]=ctx._source['description']}}",
                result);
    }

    @Test
    public void test_updateDocument_withDifferentFieldTypes() {
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "ja");
        doc.put("title", "タイトル");
        doc.put("content", 123); // Non-string content
        doc.put("url", "http://example.com"); // Field not in langFields

        languageHelper.updateDocument(doc);

        assertEquals("ja", doc.get("lang"));
        assertEquals("タイトル", doc.get("title_ja"));
        assertEquals(123, doc.get("content_ja"));
        assertNull(doc.get("url_ja")); // url is not in langFields
    }

    @Test
    public void test_updateDocument_withNullLangFields() {
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "ja");
        doc.put("title", null);
        doc.put("content", "コンテンツ");

        languageHelper.updateDocument(doc);

        assertEquals("ja", doc.get("lang"));
        assertNull(doc.get("title_ja"));
        assertEquals("コンテンツ", doc.get("content_ja"));
    }

    @Test
    public void test_updateDocument_withoutLangFields() {
        languageHelper.langFields = new String[] { "description" }; // Different field

        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "ja");
        doc.put("title", "タイトル");
        doc.put("content", "コンテンツ");

        languageHelper.updateDocument(doc);

        assertEquals("ja", doc.get("lang"));
        assertNull(doc.get("title_ja")); // title is not in langFields
        assertNull(doc.get("content_ja")); // content is not in langFields
    }

    @Test
    public void test_getSupportedLanguage_caseInsensitive() {
        // The same tag arrives written several ways -- the detector reports zh-CN, a document may
        // carry zh_CN of its own -- so the match ignores case, and the configured spelling is
        // what comes back.
        assertEquals("ja", languageHelper.getSupportedLanguage("JA"));
        assertEquals("en", languageHelper.getSupportedLanguage("EN"));
        assertEquals("ja", languageHelper.getSupportedLanguage("ja"));
        assertEquals("en", languageHelper.getSupportedLanguage("en"));
    }

    @Test
    public void test_getSupportedLanguage_regionTagSeparator() {
        // The detector reports zh-CN and pt-BR; supported.languages is written zh_CN because it
        // also names the languages the user interface offers. Both resolve, and what comes back
        // is the suffix the index declares its content_<lang> fields with.
        languageHelper.supportedLanguages = new String[] { "ja", "en", "zh_CN", "zh_TW", "pt_BR" };
        assertEquals("zh-cn", languageHelper.getSupportedLanguage("zh-CN"));
        assertEquals("zh-cn", languageHelper.getSupportedLanguage("zh_CN"));
        assertEquals("zh-tw", languageHelper.getSupportedLanguage("zh-TW"));
        assertEquals("pt-br", languageHelper.getSupportedLanguage("pt-BR"));
        assertNull(languageHelper.getSupportedLanguage("ckb-iq"));
    }

    @Test
    public void test_updateDocument_emptyLangFields() {
        languageHelper.langFields = new String[] {};

        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "ja");
        doc.put("title", "タイトル");
        doc.put("content", "コンテンツ");

        languageHelper.updateDocument(doc);

        assertEquals("ja", doc.get("lang"));
        // No fields should be added since langFields is empty
        assertNull(doc.get("title_ja"));
        assertNull(doc.get("content_ja"));
    }

    @Test
    public void test_createScript_noLangFields() {
        languageHelper.langFields = new String[] {};

        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "ja");

        Script result = languageHelper.createScript(doc, "test");
        assertEquals("test", result.getIdOrCode());
    }

    @Test
    public void test_getReindexScriptSource_noLangFields() {
        languageHelper.langFields = new String[] {};

        String result = languageHelper.getReindexScriptSource();
        // a statement painless accepts on its own, as the script of a reindex
        assertEquals("def docLang=null", result);
    }

    @Test
    public void test_updateDocument_partialFieldsPresent() {
        Map<String, Object> doc = new HashMap<>();
        doc.put("lang", "ja");
        doc.put("title", "タイトル");
        // content field is missing

        languageHelper.updateDocument(doc);

        assertEquals("ja", doc.get("lang"));
        assertEquals("タイトル", doc.get("title_ja"));
        assertNull(doc.get("content_ja")); // content field was not present
    }

    @Test
    public void test_getSupportedLanguage_withWhitespace() {
        // Test that whitespace is not trimmed (as per implementation)
        assertNull(languageHelper.getSupportedLanguage(" ja "));
        assertNull(languageHelper.getSupportedLanguage("ja "));
        assertNull(languageHelper.getSupportedLanguage(" ja"));
    }

    // Mock classes
    private static class MockFessConfig extends FessConfig.SimpleImpl {
        private static final long serialVersionUID = 1L;

        @Override
        public String[] getIndexerLanguageFieldsAsArray() {
            return new String[] { "title", "content" };
        }

        @Override
        public String[] getSupportedLanguagesAsArray() {
            return new String[] { "ja", "en", "zh", "ko" };
        }

        @Override
        public Integer getIndexerLanguageDetectLengthAsInteger() {
            return 1000;
        }

        @Override
        public String getIndexFieldLang() {
            return "lang";
        }
    }
}