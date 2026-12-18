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
package org.codelibs.fess.theme;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;

import org.codelibs.fess.Constants;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

import jakarta.servlet.AsyncContext;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpUpgradeHandler;
import jakarta.servlet.http.Part;

public class StaticThemeResponderTest extends UnitFessTestCase {

    private static final String YAML = String.join("\n", //
            "apiVersion: fess.codelibs.org/v1", //
            "kind: StaticTheme", //
            "name: t", //
            "displayName: T", //
            "version: 1.0.0");

    private static ThemeManifest manifest() {
        return ThemeManifest.parse(new ByteArrayInputStream(YAML.getBytes(StandardCharsets.UTF_8)));
    }

    private static void deleteTree(final Path tmp) {
        try {
            Files.walk(tmp).sorted((a, b) -> b.compareTo(a)).forEach(x -> {
                try {
                    Files.delete(x);
                } catch (final Exception ignore) {}
            });
        } catch (final Exception ignore) {}
    }

    // --- analytics (GA4 / GTM) -----------------------

    private static final String ANALYTICS_INDEX = "<html><head><meta http-equiv=\"Content-Security-Policy\""
            + " content=\"default-src 'self'; script-src 'self'; connect-src 'self'\"><title>T</title></head><body></body></html>";

    private CapturingResponse serveWithAnalytics(final String ga4Id, final String gtmId) throws Exception {
        return serveWithAnalytics(ga4Id, gtmId, ANALYTICS_INDEX);
    }

    private CapturingResponse serveWithAnalytics(final String ga4Id, final String gtmId, final String indexHtml) throws Exception {
        final Path tmp = Files.createTempDirectory("tv-analytics-");
        try {
            if (ga4Id != null) {
                ComponentUtil.getSystemProperties().setProperty(Constants.ANALYTICS_GA4_ID_PROPERTY, ga4Id);
            }
            if (gtmId != null) {
                ComponentUtil.getSystemProperties().setProperty(Constants.ANALYTICS_GTM_ID_PROPERTY, gtmId);
            }
            Files.writeString(tmp.resolve("index.html"), indexHtml);
            final CapturingResponse res = new CapturingResponse();
            new StaticThemeResponder().serveIndex(new StubRequest(), res, new Theme("t", tmp, manifest()), "/search");
            assertEquals(res.body().length, (int) res.contentLength);
            return res;
        } finally {
            ComponentUtil.getSystemProperties().remove(Constants.ANALYTICS_GA4_ID_PROPERTY);
            ComponentUtil.getSystemProperties().remove(Constants.ANALYTICS_GTM_ID_PROPERTY);
            deleteTree(tmp);
        }
    }

    @Test
    public void test_analytics_offByDefault() throws Exception {
        final CapturingResponse res = serveWithAnalytics(null, null);
        final String body = new String(res.body(), StandardCharsets.UTF_8);

        assertFalse(body.contains("analytics.js"));
        assertTrue(body.contains("http-equiv=\"Content-Security-Policy\""));
        assertFalse(res.headers.get("Content-Security-Policy").contains("google"));
    }

    @Test
    public void test_analytics_addsScriptAndPolicyWhenConfigured() throws Exception {
        final CapturingResponse res = serveWithAnalytics("G-ABC123", "GTM-XYZ9");
        final String body = new String(res.body(), StandardCharsets.UTF_8);
        final String csp = res.headers.get("Content-Security-Policy");

        assertTrue(
                body.contains("<script src=\"js/analytics.js\" data-ga4-id=\"G-ABC123\" data-gtm-id=\"GTM-XYZ9\" defer></script></head>"));
        assertFalse(body.contains("http-equiv=\"Content-Security-Policy\""));
        assertTrue(csp.contains("script-src 'self' https://www.googletagmanager.com;"));
        assertTrue(
                csp.contains("connect-src 'self' https://www.googletagmanager.com https://*.google-analytics.com https://*.google.com;"));
        assertFalse(csp.contains("unsafe-eval"));
        assertTrue(csp.endsWith("frame-ancestors 'none'"));
    }

    @Test
    public void test_analytics_removesOnlyClosedPolicyMetaElements() throws Exception {
        final String kept = "<meta charset=\"utf-8\"><meta name=\"price\" content=\"$1 \\ each\">";
        final String unclosed = "<meta ".repeat(1000) + "http-equiv=\"Content-Security-Policy\"";
        final CapturingResponse res = serveWithAnalytics("G-ABC123", null, "<html><head>" + kept
                + "<META HTTP-EQUIV = 'content-security-policy' content=\"default-src 'self'\"></head><body></body></html>" + unclosed);
        final String body = new String(res.body(), StandardCharsets.UTF_8);

        assertTrue(body.contains(kept + "<script "), body.substring(0, 200));
        assertFalse(body.contains("HTTP-EQUIV"));
        assertTrue(body.endsWith(unclosed));
    }

    @Test
    public void test_analytics_ignoresMalformedId() throws Exception {
        final CapturingResponse res = serveWithAnalytics("G-1\"><script>alert(1)</script>", null);

        assertFalse(new String(res.body(), StandardCharsets.UTF_8).contains("alert"));
        assertFalse(res.headers.get("Content-Security-Policy").contains("google"));
    }

    // --- serveIndex: normal path -----------------------

    @Test
    public void test_serveIndex_normal() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-");
        try {
            final String content = "<html><head><title>T</title></head><body>hello</body></html>";
            final String expected = "<html><head><base href=\"/\"><title>T</title></head><body>hello</body></html>";
            Files.writeString(tmp.resolve("index.html"), content);
            final Theme theme = new Theme("t", tmp, manifest());
            final StubRequest req = new StubRequest();
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveIndex(req, res, theme, "/");

            assertEquals(200, res.status);
            assertEquals("text/html; charset=UTF-8", res.contentType);
            assertEquals("no-store", res.headers.get("Cache-Control"));
            assertEquals(StaticThemeResponder.indexCsp(), res.headers.get("Content-Security-Policy"));
            assertEquals("DENY", res.headers.get("X-Frame-Options"));
            assertEquals("same-origin", res.headers.get("Referrer-Policy"));
            assertEquals("inline; filename=\"index.html\"", res.headers.get("Content-Disposition"));
            assertEquals(expected, new String(res.body(), StandardCharsets.UTF_8));
            // Content-Length is the length of what is actually sent.
            assertEquals(expected.getBytes(StandardCharsets.UTF_8).length, (int) res.contentLength);
        } finally {
            deleteTree(tmp);
        }
    }

    /** Installs a {@link FessConfig} whose {@code theme.index.frame.ancestors} is fixed for the test. */
    private void useFrameAncestors(final String value) {
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getThemeIndexFrameAncestors() {
                return value;
            }
        });
    }

    private String indexCspOf(final String path) throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-frame-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<html><head></head><body></body></html>");
            final CapturingResponse res = new CapturingResponse();
            new StaticThemeResponder().serveIndex(new StubRequest(), res, new Theme("t", tmp, manifest()), path);
            assertEquals("X-Frame-Options for " + path, "DENY", res.headers.get("X-Frame-Options"));
            return res.headers.get("Content-Security-Policy");
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_indexCsp_forbidsFramingByDefault() throws Exception {
        // The shipped fess_config.properties value.
        assertEquals("'none'", ComponentUtil.getFessConfig().getThemeIndexFrameAncestors());
        for (final String path : new String[] { "/", "/search", "/error/notFound" }) {
            final String csp = indexCspOf(path);
            assertEquals(path, StaticThemeResponder.INDEX_CSP_BASE + "; frame-ancestors 'none'", csp);
        }
    }

    @Test
    public void test_indexCsp_allowsBlobFramesForThePreviewAndCacheViewers() throws Exception {
        for (final String value : new String[] { "'none'", "", "'self'" }) {
            useFrameAncestors(value);
            final String csp = indexCspOf("/");
            assertTrue(csp.contains("frame-src blob:"), csp);
            assertTrue(csp.contains("child-src blob:"), csp);
        }
    }

    @Test
    public void test_indexCsp_dropsFrameAncestorsWhenTheKeyIsEmpty() throws Exception {
        // WebKit enforces frame-ancestors on the blob: frames of the viewers; with the directive
        // gone X-Frame-Options: DENY (asserted in indexCspOf) is what keeps the page out of frames.
        for (final String value : new String[] { "", "  ", null }) {
            useFrameAncestors(value);
            assertEquals(StaticThemeResponder.INDEX_CSP_BASE, indexCspOf("/search"));
        }
    }

    @Test
    public void test_indexCsp_usesTheConfiguredFrameAncestors() throws Exception {
        useFrameAncestors(" 'self' https://portal.example.com ");
        assertEquals(StaticThemeResponder.INDEX_CSP_BASE + "; frame-ancestors 'self' https://portal.example.com", indexCspOf("/"));
    }

    @Test
    public void test_serveIndex_baseHrefCarriesTheContextPath() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-ctx-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<!DOCTYPE html><html><head><title>T</title></head><body></body></html>");
            final Theme theme = new Theme("t", tmp, manifest());
            final StubRequest req = new StubRequest();
            req.contextPath = "/fess";
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveIndex(req, res, theme, "/search");

            final String body = new String(res.body(), StandardCharsets.UTF_8);
            assertTrue(body.contains("<head><base href=\"/fess/\"><title>"), body);
            assertEquals(res.body().length, (int) res.contentLength);
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveIndex_errorRouteHasBaseHrefAndErrorMeta() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-error-base-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<!DOCTYPE html><html><head><title>Fess</title></head><body></body></html>");
            final Theme theme = new Theme("t", tmp, manifest());
            final StubRequest req = new StubRequest();
            req.contextPath = "/fess";
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveIndex(req, res, theme, "/error/notFound");

            final String body = new String(res.body(), StandardCharsets.UTF_8);
            assertEquals(404, res.status);
            assertTrue(body.contains("<head><base href=\"/fess/\">"), body);
            assertTrue(body.contains("<meta name=\"x-fess-error-code\" content=\"404\">"), body);
            assertEquals(res.body().length, (int) res.contentLength);
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveIndex_missingEntry_returns404() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-missing-");
        try {
            // No index.html created.
            final Theme theme = new Theme("t", tmp, manifest());
            final StubRequest req = new StubRequest();
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveIndex(req, res, theme, "/");

            assertEquals(404, res.status);
            assertEquals("text/plain; charset=UTF-8", res.contentType);
            assertEquals("Not Found", new String(res.body(), StandardCharsets.UTF_8));
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveIndex_blockedEntryThemeYml_returns404() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-blocked-yml-");
        try {
            final String ymlContent = String.join("\n", //
                    "apiVersion: fess.codelibs.org/v1", "kind: StaticTheme", "name: t", "displayName: T", "version: 1.0.0",
                    "entry: theme.yml");
            Files.writeString(tmp.resolve("theme.yml"), ymlContent);
            Files.writeString(tmp.resolve("index.html"), "<html/>");
            final ThemeManifest m = ThemeManifest.parse(new ByteArrayInputStream(ymlContent.getBytes(StandardCharsets.UTF_8)));
            assertEquals("theme.yml", m.getEntry());
            final Theme theme = new Theme("t", tmp, m);
            final StubRequest req = new StubRequest();
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveIndex(req, res, theme, "/");

            assertEquals(404, res.status);
            assertEquals("Not Found", new String(res.body(), StandardCharsets.UTF_8));
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveIndex_blockedEntryDotfile_returns404() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-blocked-dot-");
        try {
            Files.writeString(tmp.resolve(".env"), "SECRET=hunter2");
            final String ymlContent = String.join("\n", //
                    "apiVersion: fess.codelibs.org/v1", "kind: StaticTheme", "name: t", "displayName: T", "version: 1.0.0", "entry: .env");
            final ThemeManifest m = ThemeManifest.parse(new ByteArrayInputStream(ymlContent.getBytes(StandardCharsets.UTF_8)));
            assertEquals(".env", m.getEntry());
            final Theme theme = new Theme("t", tmp, m);
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveIndex(new StubRequest(), res, theme, "/");

            assertEquals(404, res.status);
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveIndex_blockedEntryInDotDirectory_returns404() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-blocked-dotdir-");
        try {
            Files.createDirectories(tmp.resolve(".private"));
            Files.writeString(tmp.resolve(".private/index.html"), "<html><head></head><body>private</body></html>");
            final String ymlContent = String.join("\n", //
                    "apiVersion: fess.codelibs.org/v1", "kind: StaticTheme", "name: t", "displayName: T", "version: 1.0.0",
                    "entry: .private/index.html");
            final ThemeManifest m = ThemeManifest.parse(new ByteArrayInputStream(ymlContent.getBytes(StandardCharsets.UTF_8)));
            assertEquals(".private/index.html", m.getEntry());
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveIndex(new StubRequest(), res, new Theme("t", tmp, m), "/");

            assertEquals(404, res.status);
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveIndex_entryWithDotSegmentOrDottedNameIsServed() throws Exception {
        // "./index.html" normalizes to index.html, and a directory name that merely contains a
        // dot is not a dot directory.
        for (final String entry : new String[] { "./index.html", "pages/v1.2/index.html" }) {
            final Path tmp = Files.createTempDirectory("tv-index-dotentry-");
            try {
                Files.createDirectories(tmp.resolve(entry).getParent());
                Files.writeString(tmp.resolve(entry), "<html><head></head><body>ok</body></html>");
                final String ymlContent = String.join("\n", //
                        "apiVersion: fess.codelibs.org/v1", "kind: StaticTheme", "name: t", "displayName: T", "version: 1.0.0",
                        "entry: " + entry);
                final ThemeManifest m = ThemeManifest.parse(new ByteArrayInputStream(ymlContent.getBytes(StandardCharsets.UTF_8)));
                final CapturingResponse res = new CapturingResponse();

                new StaticThemeResponder().serveIndex(new StubRequest(), res, new Theme("t", tmp, m), "/");

                assertEquals(entry, 200, res.status);
            } finally {
                deleteTree(tmp);
            }
        }
    }

    @Test
    public void test_serveIndex_blockedEntryReadme_returns404() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-blocked-readme-");
        try {
            Files.writeString(tmp.resolve("README.md"), "# My Theme");
            final String ymlContent = String.join("\n", //
                    "apiVersion: fess.codelibs.org/v1", "kind: StaticTheme", "name: t", "displayName: T", "version: 1.0.0",
                    "entry: README.md");
            final ThemeManifest m = ThemeManifest.parse(new ByteArrayInputStream(ymlContent.getBytes(StandardCharsets.UTF_8)));
            assertEquals("README.md", m.getEntry());
            final Theme theme = new Theme("t", tmp, m);
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveIndex(new StubRequest(), res, theme, "/");

            assertEquals(404, res.status);
        } finally {
            deleteTree(tmp);
        }
    }

    // --- serveIndex: error routes -----------------------

    @Test
    public void test_serveIndex_errorRoute_setsStatusAndHeadersAndMeta() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-error-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<!DOCTYPE html><html><head><title>Fess</title></head><body></body></html>");
            final Theme theme = new Theme("t", tmp, manifest());
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveIndex(new StubRequest(), res, theme, "/error/notFound");

            assertEquals(404, res.status);
            assertEquals("text/html; charset=UTF-8", res.contentType);
            assertEquals("error", res.headers.get("X-Fess-Route"));
            assertEquals("404", res.headers.get("X-Fess-Error-Code"));
            assertEquals("no-store", res.headers.get("Cache-Control"));
            assertEquals(StaticThemeResponder.indexCsp(), res.headers.get("Content-Security-Policy"));
            final String body = new String(res.body(), StandardCharsets.UTF_8);
            assertTrue(body.contains("<meta name=\"x-fess-error-code\" content=\"404\">"), body);
            // No message_key supplied -> no detail meta.
            assertFalse(body.contains("x-fess-error-detail-key"));
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveIndex_errorRoute_statusMapping() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-error-map-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<!DOCTYPE html><html><head></head><body></body></html>");
            final Theme theme = new Theme("t", tmp, manifest());
            assertErrorStatus(theme, "/error", 500);
            assertErrorStatus(theme, "/error/notFound", 404);
            assertErrorStatus(theme, "/error/badRequest", 400);
            assertErrorStatus(theme, "/error/busy", 429);
            assertErrorStatus(theme, "/error/system", 500);
            assertErrorStatus(theme, "/error/anything_else", 500);
            assertErrorStatus(theme, "/error/403", 403);
            assertErrorStatus(theme, "/error/forbidden", 403);
            assertErrorStatus(theme, "/error/503", 503);
            assertErrorStatus(theme, "/error/service_unavailable", 503);
            // The numeric codes and snake_case names the SPA's error view knows are the same route.
            assertErrorStatus(theme, "/error/404", 404);
            assertErrorStatus(theme, "/error/400", 400);
            assertErrorStatus(theme, "/error/429", 429);
            assertErrorStatus(theme, "/error/500", 500);
            assertErrorStatus(theme, "/error/not_found", 404);
            assertErrorStatus(theme, "/error/bad_request", 400);
            assertErrorStatus(theme, "/error/internal_server_error", 500);
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveIndex_errorRoute_numericCodeWithoutAPageKeepsItsStatus() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-error-numeric-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<!DOCTYPE html><html><head></head><body></body></html>");
            final Theme theme = new Theme("t", tmp, manifest());
            // The status is the one in the URL; the page shows the code the SPA has a page for,
            // exactly as the error-page servlet reports the same status.
            assertErrorRoute(theme, "/error/401", 401, 403);
            assertErrorRoute(theme, "/error/408", 408, 400);
            assertErrorRoute(theme, "/error/418", 418, 400);
            assertErrorRoute(theme, "/error/502", 502, 500);
            assertErrorRoute(theme, "/error/599", 599, 500);
            // Not an error status: no such route, answered as before.
            assertErrorRoute(theme, "/error/200", 500, 500);
            assertErrorRoute(theme, "/error/302", 500, 500);
            assertErrorRoute(theme, "/error/600", 500, 500);
        } finally {
            deleteTree(tmp);
        }
    }

    private void assertErrorRoute(final Theme theme, final String path, final int status, final int displayCode) throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new StaticThemeResponder().serveIndex(new StubRequest(), res, theme, path);
        assertEquals("status for " + path, status, res.status);
        assertEquals("X-Fess-Error-Code for " + path, String.valueOf(displayCode), res.headers.get("X-Fess-Error-Code"));
        final String body = new String(res.body(), StandardCharsets.UTF_8);
        assertTrue(body.contains("<meta name=\"x-fess-error-code\" content=\"" + displayCode + "\">"),
                "meta code for " + path + ": " + body);
    }

    private void assertErrorStatus(final Theme theme, final String path, final int expected) throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new StaticThemeResponder().serveIndex(new StubRequest(), res, theme, path);
        assertEquals("status for " + path, expected, res.status);
        assertEquals("X-Fess-Error-Code for " + path, String.valueOf(expected), res.headers.get("X-Fess-Error-Code"));
        final String body = new String(res.body(), StandardCharsets.UTF_8);
        assertTrue(body.contains("content=\"" + expected + "\""), "meta code for " + path + ": " + body);
    }

    @Test
    public void test_serveIndex_errorRoute_withMessageKey_injectsDetailMeta() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-msgkey-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<!DOCTYPE html><html><head><title>Fess</title></head><body></body></html>");
            final Theme theme = new Theme("t", tmp, manifest());
            final StubRequest req = new StubRequest();
            req.messageKey = "errors.docid_not_found";
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveIndex(req, res, theme, "/error/notFound");

            assertEquals(404, res.status);
            final String body = new String(res.body(), StandardCharsets.UTF_8);
            assertTrue(body.contains("x-fess-error-detail-key"), body);
            assertTrue(body.contains("content=\"errors.docid_not_found\""), body);
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveIndex_errorRoute_invalidMessageKey_notInjected() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-badkey-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<!DOCTYPE html><html><head><title>Fess</title></head><body></body></html>");
            final Theme theme = new Theme("t", tmp, manifest());
            final StubRequest req = new StubRequest();
            req.messageKey = "<script>alert(1)</script>";
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveIndex(req, res, theme, "/error/notFound");

            final String body = new String(res.body(), StandardCharsets.UTF_8);
            assertFalse(body.contains("x-fess-error-detail-key"), "Unsafe key must not be injected: " + body);
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveIndex_nonErrorRoute_noErrorHeaders() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-noerr-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<html/>");
            final Theme theme = new Theme("t", tmp, manifest());
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveIndex(new StubRequest(), res, theme, "/search");

            assertEquals(200, res.status);
            assertNull(res.headers.get("X-Fess-Route"));
            assertNull(res.headers.get("X-Fess-Error-Code"));
        } finally {
            deleteTree(tmp);
        }
    }

    // --- serveAsset: content types -----------------------

    @Test
    public void test_serveAsset_js() throws Exception {
        assertAssetContentType("assets/app.js", "console.log(1);", "application/javascript; charset=UTF-8", "inline");
    }

    @Test
    public void test_serveAsset_css() throws Exception {
        assertAssetContentType("assets/style.css", "body{}", "text/css; charset=UTF-8", "inline");
    }

    @Test
    public void test_serveAsset_png() throws Exception {
        assertAssetContentType("assets/logo.png", "PNGDATA", "image/png", "inline");
    }

    @Test
    public void test_serveAsset_json() throws Exception {
        assertAssetContentType("assets/data.json", "{}", "application/json; charset=UTF-8", "inline");
    }

    @Test
    public void test_serveAsset_unknownExtension_octetStream() throws Exception {
        assertAssetContentType("assets/file.xyz", "data", "application/octet-stream", "inline");
    }

    @Test
    public void test_serveAsset_html_attachmentDisposition() throws Exception {
        assertAssetContentType("page.html", "<html/>", "text/html; charset=UTF-8", "attachment");
    }

    private void assertAssetContentType(final String assetPath, final String content, final String expectedType,
            final String expectedDispositionType) throws Exception {
        final Path tmp = Files.createTempDirectory("tv-asset-");
        try {
            final Path file = tmp.resolve(assetPath);
            Files.createDirectories(file.getParent());
            Files.writeString(file, content);
            final Theme theme = new Theme("t", tmp, manifest());
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveAsset(new StubRequest(), res, theme, assetPath);

            assertEquals(200, res.status);
            assertEquals(expectedType, res.contentType);
            assertEquals("no-cache", res.headers.get("Cache-Control"));
            assertEquals("Accept-Encoding", res.headers.get("Vary"));
            assertEquals("same-origin", res.headers.get("Referrer-Policy"));
            assertNotNull(res.headers.get("ETag"));
            assertTrue(res.headers.get("ETag").startsWith("W/\""), res.headers.get("ETag"));
            assertNotNull(res.headers.get("Last-Modified"));
            final String fname = file.getFileName().toString();
            assertEquals(expectedDispositionType + "; filename=\"" + fname + "\"", res.headers.get("Content-Disposition"));
            assertEquals(content, new String(res.body(), StandardCharsets.UTF_8));
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveAsset_svg_setsSvgCsp() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-asset-svg-");
        try {
            Files.writeString(tmp.resolve("icon.svg"), "<svg/>");
            final Theme theme = new Theme("t", tmp, manifest());
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveAsset(new StubRequest(), res, theme, "icon.svg");

            assertEquals(200, res.status);
            assertEquals("image/svg+xml; charset=UTF-8", res.contentType);
            assertEquals(StaticThemeResponder.SVG_CSP, res.headers.get("Content-Security-Policy"));
            assertEquals("inline; filename=\"icon.svg\"", res.headers.get("Content-Disposition"));
        } finally {
            deleteTree(tmp);
        }
    }

    // --- serveAsset: conditional GET ---------------------

    @Test
    public void test_serveAsset_ifNoneMatch_returns304() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-asset-inm-");
        try {
            final Path file = tmp.resolve("app.js");
            Files.writeString(file, "console.log(1);");
            final Theme theme = new Theme("t", tmp, manifest());
            final BasicFileAttributes attrs = Files.readAttributes(file, BasicFileAttributes.class);
            final String etag = "W/\"" + attrs.size() + "-" + attrs.lastModifiedTime().toMillis() + "\"";

            final StubRequest req = new StubRequest();
            req.headers.put("If-None-Match", etag);
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveAsset(req, res, theme, "app.js");

            assertEquals(304, res.status);
            assertEquals(0, res.body().length, "304 must have no body");
            // The 304 repeats the validators and Cache-Control so a stored max-age from an earlier release is replaced.
            assertEquals("no-cache", res.headers.get("Cache-Control"));
            assertEquals(etag, res.headers.get("ETag"));
            assertNotNull(res.headers.get("Last-Modified"));
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveAsset_ifModifiedSince_returns304() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-asset-ims-");
        try {
            final Path file = tmp.resolve("app.js");
            Files.writeString(file, "console.log(1);");
            final Theme theme = new Theme("t", tmp, manifest());
            final BasicFileAttributes attrs = Files.readAttributes(file, BasicFileAttributes.class);
            final long mtime = attrs.lastModifiedTime().toMillis();
            // Use a client time 60s in the future so (mtime/1000) <= (clientMtime/1000) holds.
            final String ifModSince = DateTimeFormatter.RFC_1123_DATE_TIME
                    .format(ZonedDateTime.ofInstant(Instant.ofEpochMilli(mtime + 60_000), ZoneOffset.UTC));

            final StubRequest req = new StubRequest();
            req.headers.put("If-Modified-Since", ifModSince);
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveAsset(req, res, theme, "app.js");

            assertEquals(304, res.status);
            assertEquals(0, res.body().length, "304 must have no body");
            assertEquals("no-cache", res.headers.get("Cache-Control"));
            assertNotNull(res.headers.get("ETag"));
            assertNotNull(res.headers.get("Last-Modified"));
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveAsset_ifNoneMatchThatDoesNotMatch_ignoresIfModifiedSince() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-asset-inm-ims-");
        try {
            final Path file = tmp.resolve("app.js");
            Files.writeString(file, "console.log(1);");
            final Theme theme = new Theme("t", tmp, manifest());
            final long mtime = Files.readAttributes(file, BasicFileAttributes.class).lastModifiedTime().toMillis();
            final String ifModSince = DateTimeFormatter.RFC_1123_DATE_TIME
                    .format(ZonedDateTime.ofInstant(Instant.ofEpochMilli(mtime + 60_000), ZoneOffset.UTC));

            final StubRequest req = new StubRequest();
            req.headers.put("If-None-Match", "W/\"1-1\"");
            req.headers.put("If-Modified-Since", ifModSince);
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveAsset(req, res, theme, "app.js");

            assertEquals(200, res.status);
            assertEquals("console.log(1);", new String(res.body(), StandardCharsets.UTF_8));
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_matchesEtag_weakComparisonListAndWildcard() {
        final String etag = "W/\"10-20\"";
        assertTrue(StaticThemeResponder.matchesEtag("W/\"10-20\"", etag));
        // a proxy may send the tag in another strength
        assertTrue(StaticThemeResponder.matchesEtag("\"10-20\"", etag));
        assertTrue(StaticThemeResponder.matchesEtag("\"1-1\", W/\"10-20\" , \"3-3\"", etag));
        assertTrue(StaticThemeResponder.matchesEtag("*", etag));
        assertFalse(StaticThemeResponder.matchesEtag("W/\"10-21\"", etag));
        assertFalse(StaticThemeResponder.matchesEtag("\"1-1\", \"3-3\"", etag));
        assertFalse(StaticThemeResponder.matchesEtag("", etag));
        assertFalse(StaticThemeResponder.matchesEtag(null, etag));
    }

    @Test
    public void test_serveAsset_ifNoneMatchAsStrongTagInAList_returns304() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-asset-inm-list-");
        try {
            final Path file = tmp.resolve("app.js");
            Files.writeString(file, "console.log(1);");
            final Theme theme = new Theme("t", tmp, manifest());
            final BasicFileAttributes attrs = Files.readAttributes(file, BasicFileAttributes.class);
            final StubRequest req = new StubRequest();
            req.headers.put("If-None-Match", "\"0-0\", \"" + attrs.size() + "-" + attrs.lastModifiedTime().toMillis() + "\"");
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveAsset(req, res, theme, "app.js");

            assertEquals(304, res.status);
        } finally {
            deleteTree(tmp);
        }
    }

    // --- serveAsset: path traversal / rejection -------------------

    @Test
    public void test_serveAsset_pathTraversal_returns404() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-asset-trav-");
        try {
            Files.createDirectories(tmp.resolve("inside"));
            Files.writeString(tmp.resolve("inside/file.txt"), "ok");
            final Theme theme = new Theme("t", tmp, manifest());

            assert404(theme, "../etc/passwd");
            assert404(theme, "/etc/passwd");
            assert404(theme, "inside/../../outside");
            assert404(theme, "back\\slash.txt");
            assert404(theme, "null byte.txt");
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveAsset_blockedFilenames_returns404() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-asset-blocked-");
        try {
            Files.writeString(tmp.resolve(".env"), "SECRET");
            Files.writeString(tmp.resolve("theme.yml"), "x");
            Files.writeString(tmp.resolve("README.md"), "x");
            Files.writeString(tmp.resolve("LICENSE"), "x");
            Files.writeString(tmp.resolve("LICENSE.txt"), "x");
            final Theme theme = new Theme("t", tmp, manifest());

            assert404(theme, ".env");
            assert404(theme, "theme.yml");
            assert404(theme, "README.md");
            assert404(theme, "LICENSE");
            assert404(theme, "LICENSE.txt");
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveAsset_belowDotDirectory_returns404() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-asset-dotdir-");
        try {
            Files.createDirectories(tmp.resolve(".git"));
            Files.writeString(tmp.resolve(".git/config"), "x");
            Files.createDirectories(tmp.resolve(".attic-t-1760000000000-1a2b3c4d/assets"));
            Files.writeString(tmp.resolve(".attic-t-1760000000000-1a2b3c4d/index.html"), "x");
            Files.writeString(tmp.resolve(".attic-t-1760000000000-1a2b3c4d/assets/app.js"), "x");
            Files.createDirectories(tmp.resolve("assets/.cache"));
            Files.writeString(tmp.resolve("assets/.cache/app.js"), "x");
            final Theme theme = new Theme("t", tmp, manifest());

            assert404(theme, ".git/config");
            assert404(theme, ".attic-t-1760000000000-1a2b3c4d/index.html");
            assert404(theme, ".attic-t-1760000000000-1a2b3c4d/assets/app.js");
            assert404(theme, "assets/.cache/app.js");
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveAsset_missingFile_returns404() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-asset-missing-");
        try {
            final Theme theme = new Theme("t", tmp, manifest());
            assert404(theme, "missing.txt");
        } finally {
            deleteTree(tmp);
        }
    }

    private void assert404(final Theme theme, final String assetPath) throws Exception {
        final CapturingResponse res = new CapturingResponse();
        new StaticThemeResponder().serveAsset(new StubRequest(), res, theme, assetPath);
        assertEquals("expected 404 for " + assetPath, 404, res.status);
        assertEquals("404 content type for " + assetPath, "text/plain; charset=UTF-8", res.contentType);
        assertEquals("404 body for " + assetPath, "Not Found", new String(res.body(), StandardCharsets.UTF_8));
    }

    // --- resolveAsset (instance helper) -----------------------

    @Test
    public void test_resolveAsset_rejectsTraversalAndAcceptsValid() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-resolve-");
        try {
            Files.createDirectories(tmp.resolve("inside"));
            Files.writeString(tmp.resolve("inside/file.txt"), "ok");
            final Theme theme = new Theme("t", tmp, manifest());
            final StaticThemeResponder viewer = new StaticThemeResponder();

            assertNotNull(viewer.resolveAsset(theme, "inside/file.txt"));
            assertNull(viewer.resolveAsset(theme, "../etc/passwd"));
            assertNull(viewer.resolveAsset(theme, "/etc/passwd"));
            assertNull(viewer.resolveAsset(theme, "inside/../../outside"));
            assertNull(viewer.resolveAsset(theme, null));
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_resolveAsset_rejectsDotDirectoriesButNotDottedNames() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-resolve-dot-");
        try {
            Files.createDirectories(tmp.resolve(".hidden"));
            Files.writeString(tmp.resolve(".hidden/app.js"), "x");
            Files.createDirectories(tmp.resolve("assets/v1.2"));
            Files.writeString(tmp.resolve("assets/v1.2/app.min.js"), "ok");
            Files.writeString(tmp.resolve("assets/a..b.js"), "ok");
            final Theme theme = new Theme("t", tmp, manifest());
            final StaticThemeResponder viewer = new StaticThemeResponder();

            assertNull(viewer.resolveAsset(theme, ".hidden/app.js"));
            assertNotNull(viewer.resolveAsset(theme, "assets/v1.2/app.min.js"));
            assertNotNull(viewer.resolveAsset(theme, "assets/a..b.js"));
            // A "." segment is a no-op, not a dot directory.
            assertNotNull(viewer.resolveAsset(theme, "./assets/v1.2/app.min.js"));
            assertNotNull(viewer.resolveAsset(theme, "assets/./a..b.js"));
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_resolveAsset_rejectsSymlink() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-symlink-");
        final Path target = Files.createTempFile("outside-", ".txt");
        try {
            Files.writeString(target, "secret");
            final Path link = tmp.resolve("escape.txt");
            try {
                Files.createSymbolicLink(link, target);
            } catch (final java.io.IOException | UnsupportedOperationException e) {
                // Symlinks may not be supported on all test environments; skip gracefully.
                return;
            }
            final Theme theme = new Theme("t", tmp, manifest());
            assertNull(new StaticThemeResponder().resolveAsset(theme, "escape.txt"), "Symlink must be rejected");
        } finally {
            Files.deleteIfExists(target);
            deleteTree(tmp);
        }
    }

    @Test
    public void test_resolveAsset_directoryNotRegularFile_returnsNull() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-resolve-dir-");
        try {
            Files.createDirectories(tmp.resolve("assets"));
            final Theme theme = new Theme("t", tmp, manifest());
            assertNull(new StaticThemeResponder().resolveAsset(theme, "assets"));
            assertNull(new StaticThemeResponder().resolveAsset(theme, "missing.txt"));
        } finally {
            deleteTree(tmp);
        }
    }

    // --- static / instance helper unit tests -----------------------

    @Test
    public void test_computeErrorStatus() {
        assertEquals(404, StaticThemeResponder.computeErrorStatus("/error/notFound"));
        assertEquals(404, StaticThemeResponder.computeErrorStatus("/error/notfound"));
        assertEquals(400, StaticThemeResponder.computeErrorStatus("/error/badRequest"));
        assertEquals(400, StaticThemeResponder.computeErrorStatus("/error/badrequest"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/system"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/error"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error"));
        assertEquals(429, StaticThemeResponder.computeErrorStatus("/error/busy"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/anything_else"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/unknown"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus(null));
        // Final review Task 4: /error/403 and /error/503 (and their word forms) must resolve
        // to those statuses -- previously every unknown segment fell to the 500 default, so a
        // bookmarked /error/403 or /error/503 silently rendered as a 500 despite error.js's
        // PATH_TO_CODE (and this method's own javadoc) claiming otherwise.
        assertEquals(403, StaticThemeResponder.computeErrorStatus("/error/403"));
        assertEquals(403, StaticThemeResponder.computeErrorStatus("/error/forbidden"));
        assertEquals(403, StaticThemeResponder.computeErrorStatus("/error/Forbidden"));
        assertEquals(503, StaticThemeResponder.computeErrorStatus("/error/503"));
        assertEquals(503, StaticThemeResponder.computeErrorStatus("/error/serviceUnavailable"));
        assertEquals(503, StaticThemeResponder.computeErrorStatus("/error/service_unavailable"));
    }

    @Test
    public void test_computeErrorStatus_numericCodesAndSnakeCaseNames() {
        // Every status the SPA has a page for, by number.
        assertEquals(400, StaticThemeResponder.computeErrorStatus("/error/400"));
        assertEquals(403, StaticThemeResponder.computeErrorStatus("/error/403"));
        assertEquals(404, StaticThemeResponder.computeErrorStatus("/error/404"));
        assertEquals(429, StaticThemeResponder.computeErrorStatus("/error/429"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/500"));
        assertEquals(503, StaticThemeResponder.computeErrorStatus("/error/503"));
        // A number without a page keeps its own status instead of becoming a 500.
        assertEquals(401, StaticThemeResponder.computeErrorStatus("/error/401"));
        assertEquals(408, StaticThemeResponder.computeErrorStatus("/error/408"));
        assertEquals(418, StaticThemeResponder.computeErrorStatus("/error/418"));
        assertEquals(502, StaticThemeResponder.computeErrorStatus("/error/502"));
        assertEquals(599, StaticThemeResponder.computeErrorStatus("/error/599"));
        assertEquals(404, StaticThemeResponder.computeErrorStatus("/error/404/extra"));
        // Names, as the SPA's error view reads them: case and underscores do not matter.
        assertEquals(404, StaticThemeResponder.computeErrorStatus("/error/not_found"));
        assertEquals(404, StaticThemeResponder.computeErrorStatus("/error/NOT_FOUND"));
        assertEquals(400, StaticThemeResponder.computeErrorStatus("/error/bad_request"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/internal_server_error"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/internalServerError"));
        assertEquals(429, StaticThemeResponder.computeErrorStatus("/error/Busy"));
        // Not an error status, not three digits, or not a number: the 500 default.
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/200"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/399"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/600"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/0404"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/40"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/4_0_4"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/\u0664\u0660\u0664"));
        assertEquals(500, StaticThemeResponder.computeErrorStatus("/error/-404"));
    }

    @Test
    public void test_displayCode() {
        assertEquals(400, StaticThemeResponder.displayCode(400));
        assertEquals(403, StaticThemeResponder.displayCode(403));
        assertEquals(404, StaticThemeResponder.displayCode(404));
        assertEquals(429, StaticThemeResponder.displayCode(429));
        assertEquals(500, StaticThemeResponder.displayCode(500));
        assertEquals(503, StaticThemeResponder.displayCode(503));
        assertEquals(403, StaticThemeResponder.displayCode(401));
        assertEquals(400, StaticThemeResponder.displayCode(418));
        assertEquals(500, StaticThemeResponder.displayCode(502));
    }

    @Test
    public void test_isBlockedFilename() {
        assertTrue(StaticThemeResponder.isBlockedFilename(".env"));
        assertTrue(StaticThemeResponder.isBlockedFilename(".git"));
        assertTrue(StaticThemeResponder.isBlockedFilename("theme.yml"));
        assertTrue(StaticThemeResponder.isBlockedFilename("THEME.YML"));
        assertTrue(StaticThemeResponder.isBlockedFilename("README.md"));
        assertTrue(StaticThemeResponder.isBlockedFilename("CHANGELOG.md"));
        assertTrue(StaticThemeResponder.isBlockedFilename("DESIGN.md"));
        assertTrue(StaticThemeResponder.isBlockedFilename("design.md"));
        assertTrue(StaticThemeResponder.isBlockedFilename("LICENSE"));
        assertTrue(StaticThemeResponder.isBlockedFilename("LICENSE.txt"));
        assertTrue(StaticThemeResponder.isBlockedFilename("license-apache.txt"));
        assertTrue(StaticThemeResponder.isBlockedFilename(null));
        assertTrue(StaticThemeResponder.isBlockedFilename(""));
        assertFalse(StaticThemeResponder.isBlockedFilename("app.js"));
        assertFalse(StaticThemeResponder.isBlockedFilename("index.html"));
        assertFalse(StaticThemeResponder.isBlockedFilename("styles.css"));
    }

    @Test
    public void test_isBlockedPath() {
        // The last segment is judged as isBlockedFilename does.
        assertTrue(StaticThemeResponder.isBlockedPath("theme.yml"));
        assertTrue(StaticThemeResponder.isBlockedPath("a/b/.env"));
        assertTrue(StaticThemeResponder.isBlockedPath("a/LICENSE.txt"));
        assertTrue(StaticThemeResponder.isBlockedPath("a/DESIGN.md"));
        // So is every directory above it: one that starts with a dot hides what is below it.
        assertTrue(StaticThemeResponder.isBlockedPath(".attic-t-1760000000000-1a2b3c4d/index.html"));
        assertTrue(StaticThemeResponder.isBlockedPath(".staging-0a1b2c3d/content/assets/app.js"));
        assertTrue(StaticThemeResponder.isBlockedPath("assets/.cache/app.js"));
        assertTrue(StaticThemeResponder.isBlockedPath(".git/"));
        assertTrue(StaticThemeResponder.isBlockedPath(".git"));
        assertTrue(StaticThemeResponder.isBlockedPath("../index.html"));
        assertTrue(StaticThemeResponder.isBlockedPath(null));
        // A directory named like a blocked file is not blocked; only the file name is.
        assertFalse(StaticThemeResponder.isBlockedPath("license/app.js"));
        assertFalse(StaticThemeResponder.isBlockedPath("readme.md/app.js"));
        // Dots inside a name, "." segments, empty segments and directory requests are no reason.
        assertFalse(StaticThemeResponder.isBlockedPath("assets/v1.2/app.min.js"));
        assertFalse(StaticThemeResponder.isBlockedPath("assets/a..b.js"));
        assertFalse(StaticThemeResponder.isBlockedPath("./assets/app.js"));
        assertFalse(StaticThemeResponder.isBlockedPath("assets//app.js"));
        assertFalse(StaticThemeResponder.isBlockedPath("assets/"));
        assertFalse(StaticThemeResponder.isBlockedPath(""));
        assertFalse(StaticThemeResponder.isBlockedPath("index.html"));
    }

    @Test
    public void test_contentTypeFor_commonExtensions() {
        assertEquals("application/javascript; charset=UTF-8", StaticThemeResponder.contentTypeFor("app.js"));
        assertEquals("application/javascript; charset=UTF-8", StaticThemeResponder.contentTypeFor("app.mjs"));
        assertEquals("application/javascript; charset=UTF-8", StaticThemeResponder.contentTypeFor("App.JS"));
        assertEquals("text/css; charset=UTF-8", StaticThemeResponder.contentTypeFor("styles.css"));
        assertEquals("text/css; charset=UTF-8", StaticThemeResponder.contentTypeFor("Style.CSS"));
        assertEquals("text/html; charset=UTF-8", StaticThemeResponder.contentTypeFor("index.html"));
        assertEquals("application/json; charset=UTF-8", StaticThemeResponder.contentTypeFor("manifest.json"));
        assertEquals("application/manifest+json; charset=UTF-8", StaticThemeResponder.contentTypeFor("app.webmanifest"));
        assertEquals("image/svg+xml; charset=UTF-8", StaticThemeResponder.contentTypeFor("icon.svg"));
        assertEquals("image/svg+xml; charset=UTF-8", StaticThemeResponder.contentTypeFor("logo.SVG"));
        assertEquals("image/png", StaticThemeResponder.contentTypeFor("logo.png"));
        assertEquals("image/jpeg", StaticThemeResponder.contentTypeFor("photo.jpg"));
        assertEquals("image/jpeg", StaticThemeResponder.contentTypeFor("photo.jpeg"));
        assertEquals("image/gif", StaticThemeResponder.contentTypeFor("anim.gif"));
        assertEquals("font/woff2", StaticThemeResponder.contentTypeFor("font.woff2"));
        assertEquals("font/woff", StaticThemeResponder.contentTypeFor("font.woff"));
        assertEquals("application/wasm", StaticThemeResponder.contentTypeFor("module.wasm"));
    }

    @Test
    public void test_contentTypeFor_unknownFallsBackToOctetStream() {
        assertEquals("application/octet-stream", StaticThemeResponder.contentTypeFor("unknown.xyz"));
        assertEquals("application/octet-stream", StaticThemeResponder.contentTypeFor("no-extension"));
        assertEquals("application/octet-stream", StaticThemeResponder.contentTypeFor(""));
        assertEquals("application/octet-stream", StaticThemeResponder.contentTypeFor(null));
    }

    @Test
    public void test_injectErrorCodeMeta_insertsBeforeHeadClose() {
        final String html = "<html><head><title>T</title></head><body></body></html>";
        final byte[] result = StaticThemeResponder.injectErrorCodeMeta(html.getBytes(StandardCharsets.UTF_8), 404);
        final String out = new String(result, StandardCharsets.UTF_8);
        assertTrue(out.contains("<meta name=\"x-fess-error-code\" content=\"404\">"));
        assertTrue(out.indexOf("x-fess-error-code") < out.indexOf("</head>"));
    }

    @Test
    public void test_injectErrorCodeMeta_returnsOriginalWhenNoHeadClose() {
        final String originalHtml = "<html><body>no head</body></html>";
        final byte[] result = StaticThemeResponder.injectErrorCodeMeta(originalHtml.getBytes(StandardCharsets.UTF_8), 500);
        final String resultStr = new String(result, StandardCharsets.UTF_8);
        assertEquals(originalHtml, resultStr);
        assertFalse(resultStr.contains("x-fess-error-code"));
    }

    @Test
    public void test_injectErrorDetailMeta_insertsBeforeHeadClose() {
        final String html = "<html><head><title>T</title></head><body></body></html>";
        final byte[] result = StaticThemeResponder.injectErrorDetailMeta(html.getBytes(StandardCharsets.UTF_8), "errors.docid_not_found");
        final String out = new String(result, StandardCharsets.UTF_8);
        assertTrue(out.contains("<meta name=\"x-fess-error-detail-key\" content=\"errors.docid_not_found\">"));
        assertTrue(out.indexOf("x-fess-error-detail-key") < out.indexOf("</head>"));
    }

    @Test
    public void test_injectErrorDetailMeta_returnsOriginalWhenNoHeadClose() {
        final String originalHtml = "<html><body>no head</body></html>";
        final byte[] result =
                StaticThemeResponder.injectErrorDetailMeta(originalHtml.getBytes(StandardCharsets.UTF_8), "errors.docid_not_found");
        final String resultStr = new String(result, StandardCharsets.UTF_8);
        assertEquals(originalHtml, resultStr);
        assertFalse(resultStr.contains("x-fess-error-detail-key"));
    }

    @Test
    public void test_serveIndex_expandsTheThemePathPlaceholderWithTheThemeName() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-index-themepath-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<html><head><link rel=\"stylesheet\" href=\"{{themePath}}/assets/s.css\"></head>"
                    + "<body><script type=\"module\" src=\"{{themePath}}/assets/app.js\"></script></body></html>");
            final Theme theme = new Theme("my-copy", tmp, manifest());
            final StubRequest req = new StubRequest();
            req.contextPath = "/fess";
            final CapturingResponse res = new CapturingResponse();

            new StaticThemeResponder().serveIndex(req, res, theme, "/search");

            final String body = new String(res.body(), StandardCharsets.UTF_8);
            assertEquals("<html><head><base href=\"/fess/\"><link rel=\"stylesheet\" href=\"themes/my-copy/assets/s.css\"></head>"
                    + "<body><script type=\"module\" src=\"themes/my-copy/assets/app.js\"></script></body></html>", body);
            assertEquals(res.body().length, (int) res.contentLength);
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveErrorPage_expandsTheThemePathPlaceholder() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-errpage-themepath-");
        try {
            Files.writeString(tmp.resolve("index.html"),
                    "<html><head></head><body><img src=\"{{themePath}}/assets/logo.png\"></body></html>");
            final Theme theme = new Theme("my-copy", tmp, manifest());
            final CapturingResponse res = new CapturingResponse();

            assertTrue(new StaticThemeResponder().serveErrorPage(new StubRequest(), res, theme, 404, 404, null));

            final String body = new String(res.body(), StandardCharsets.UTF_8);
            assertTrue(body.contains("<img src=\"themes/my-copy/assets/logo.png\">"), body);
            assertFalse(body.contains("{{themePath}}"), body);
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_expandThemePath_returnsTheSameBytesWithoutAPlaceholder() {
        final byte[] html = "<html><head></head><body><img src=\"themes/other/a.png\"></body></html>".getBytes(StandardCharsets.UTF_8);
        assertSame(html, StaticThemeResponder.expandThemePath(html, "t"));
        assertNull(StaticThemeResponder.expandThemePath(null, "t"));
    }

    @Test
    public void test_injectBaseHref_insertsRightAfterTheHeadStartTag() {
        final String out = new String(StaticThemeResponder.injectBaseHref(
                "<html><head lang=\"en\"><title>T</title></head><body><header>h</header></body></html>".getBytes(StandardCharsets.UTF_8),
                "/fess"), StandardCharsets.UTF_8);
        assertEquals("<html><head lang=\"en\"><base href=\"/fess/\"><title>T</title></head><body><header>h</header></body></html>", out);
    }

    @Test
    public void test_injectBaseHref_returnsOriginalWithoutAHeadTag() {
        final String html = "<html><body><header>no head</header></body></html>";
        assertEquals(html,
                new String(StaticThemeResponder.injectBaseHref(html.getBytes(StandardCharsets.UTF_8), "/fess"), StandardCharsets.UTF_8));
    }

    @Test
    public void test_injectBaseHref_escapesTheContextPath() {
        final String out = new String(StaticThemeResponder.injectBaseHref("<head></head>".getBytes(StandardCharsets.UTF_8), "/a\"b<c>&d"),
                StandardCharsets.UTF_8);
        assertEquals("<head><base href=\"/a&quot;b&lt;c&gt;&amp;d/\"></head>", out);
    }

    @Test
    public void test_injectBaseHref_acceptsALessThanSignInAHeadAttribute() {
        final String out =
                new String(StaticThemeResponder.injectBaseHref("<head data-x=\"a<b\"></head>".getBytes(StandardCharsets.UTF_8), null),
                        StandardCharsets.UTF_8);
        assertEquals("<head data-x=\"a<b\"><base href=\"/\"></head>", out);
    }

    @Test
    public void test_injectBaseHref_leavesUnclosedHeadTagsUnchanged() {
        for (final String html : new String[] { "<html>" + "<head ".repeat(1000), "<html><head" }) {
            assertEquals(html,
                    new String(StaticThemeResponder.injectBaseHref(html.getBytes(StandardCharsets.UTF_8), null), StandardCharsets.UTF_8));
        }
    }

    @Test
    public void test_injectBaseHref_nullContextPathIsTheRoot() {
        final String out = new String(StaticThemeResponder.injectBaseHref("<HEAD></HEAD>".getBytes(StandardCharsets.UTF_8), null),
                StandardCharsets.UTF_8);
        assertEquals("<HEAD><base href=\"/\"></HEAD>", out);
    }

    @Test
    public void test_resolveMessageKey_acceptsSafeAndRejectsUnsafe() {
        final StaticThemeResponder viewer = new StaticThemeResponder();
        final StubRequest safe = new StubRequest();
        safe.messageKey = "errors.docid_not_found";
        assertEquals("errors.docid_not_found", viewer.resolveMessageKey(safe));

        final StubRequest unsafe = new StubRequest();
        unsafe.messageKey = "<script>alert(1)</script>";
        assertNull(viewer.resolveMessageKey(unsafe));

        final StubRequest absent = new StubRequest();
        assertNull(viewer.resolveMessageKey(absent));

        assertNull(viewer.resolveMessageKey(null));
    }

    // --- serveErrorPage -----------------------

    @Test
    public void test_serveErrorPage_writesIndexWithGivenStatusAndMeta() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-errpage-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<!DOCTYPE html><html><head><title>Fess</title></head><body></body></html>");
            final Theme theme = new Theme("t", tmp, manifest());
            final StubRequest req = new StubRequest();
            final CapturingResponse res = new CapturingResponse();

            final boolean written = new StaticThemeResponder().serveErrorPage(req, res, theme, 404, 404, null);

            assertTrue(written);
            assertEquals(404, res.status);
            assertEquals("404", res.headers.get("X-Fess-Error-Code"));
            assertEquals("error", res.headers.get("X-Fess-Route"));
            assertEquals("no-store", res.headers.get("Cache-Control"));
            assertEquals(StaticThemeResponder.indexCsp(), res.headers.get("Content-Security-Policy"));
            assertEquals("DENY", res.headers.get("X-Frame-Options"));
            assertEquals("same-origin", res.headers.get("Referrer-Policy"));
            assertEquals("inline; filename=\"index.html\"", res.headers.get("Content-Disposition"));
            final String html = new String(res.body(), StandardCharsets.UTF_8);
            assertTrue(html.contains("<meta name=\"x-fess-error-code\" content=\"404\">"), html);
            assertTrue(html.contains("<base href=\"/\">"), html);
            assertEquals(res.body().length, (int) res.contentLength);
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveErrorPage_displayCodeMayDifferFromHttpStatus() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-errpage-display-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<!DOCTYPE html><html><head><title>Fess</title></head><body></body></html>");
            final Theme theme = new Theme("t", tmp, manifest());
            final CapturingResponse res = new CapturingResponse();

            final boolean written = new StaticThemeResponder().serveErrorPage(new StubRequest(), res, theme, 401, 403, null);

            assertTrue(written);
            // The status actually sent to the client is the real one (401): a proxy or the
            // browser's own handling of the challenge must see the true status.
            assertEquals(401, res.status);
            // The displayed code (what the SPA shows) can differ: the theme has no dedicated
            // 401 page, so the caller asks for the 403 "forbidden" page to be displayed instead.
            assertTrue(new String(res.body(), StandardCharsets.UTF_8).contains("content=\"403\""));
            assertEquals("403", res.headers.get("X-Fess-Error-Code"));
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveErrorPage_injectsDetailKey() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-errpage-detail-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<!DOCTYPE html><html><head><title>Fess</title></head><body></body></html>");
            final Theme theme = new Theme("t", tmp, manifest());
            final CapturingResponse res = new CapturingResponse();

            final boolean written =
                    new StaticThemeResponder().serveErrorPage(new StubRequest(), res, theme, 500, 500, "errors.not_load_from_server");

            assertTrue(written);
            final String html = new String(res.body(), StandardCharsets.UTF_8);
            assertTrue(html.contains("x-fess-error-detail-key\" content=\"errors.not_load_from_server\""), html);
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveErrorPage_rejectsUnsafeDetailKey() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-errpage-unsafekey-");
        try {
            Files.writeString(tmp.resolve("index.html"), "<!DOCTYPE html><html><head><title>Fess</title></head><body></body></html>");
            final Theme theme = new Theme("t", tmp, manifest());
            final CapturingResponse res = new CapturingResponse();

            final boolean written =
                    new StaticThemeResponder().serveErrorPage(new StubRequest(), res, theme, 500, 500, "errors.x\"><script>");

            assertTrue(written);
            assertFalse(new String(res.body(), StandardCharsets.UTF_8).contains("x-fess-error-detail-key"));
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_serveErrorPage_missingEntryReportsFailure() throws Exception {
        final Path tmp = Files.createTempDirectory("tv-errpage-missing-");
        try {
            // No index.html created: the theme cannot supply its entry file.
            final Theme brokenTheme = new Theme("t", tmp, manifest());
            final CapturingResponse res = new CapturingResponse();

            final boolean written = new StaticThemeResponder().serveErrorPage(new StubRequest(), res, brokenTheme, 500, 500, null);

            assertFalse(written);
            // Nothing must have reached the response: the caller (the error-page servlet) is the
            // one that writes a fallback page in this case.
            assertEquals(0, res.body().length);
            assertEquals(200, res.status);
            assertNull(res.contentType);
            assertTrue(res.headers.isEmpty(), res.headers.toString());
        } finally {
            deleteTree(tmp);
        }
    }

    @Test
    public void test_isSafeMessageKey() {
        assertTrue(StaticThemeResponder.isSafeMessageKey("errors.docid_not_found"));
        assertTrue(StaticThemeResponder.isSafeMessageKey("errors.not_load_from_server"));
        assertFalse(StaticThemeResponder.isSafeMessageKey("errors.x<script>"));
        assertFalse(StaticThemeResponder.isSafeMessageKey("errors.x\"><script>"));
        assertFalse(StaticThemeResponder.isSafeMessageKey(null));
        assertFalse(StaticThemeResponder.isSafeMessageKey(""));
    }

    // ===== Stubs =====

    /**
     * Capturing {@link HttpServletResponse} stub: records status/content-type/headers and
     * buffers the body via a {@link ByteArrayOutputStream}-backed {@link ServletOutputStream}.
     */
    static class CapturingResponse implements HttpServletResponse {
        int status = 200;
        String contentType;
        long contentLength = -1;
        final Map<String, String> headers = new HashMap<>();
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        private final ServletOutputStream out = new ServletOutputStream() {
            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setWriteListener(final WriteListener writeListener) {
            }

            @Override
            public void write(final int b) {
                buffer.write(b);
            }

            @Override
            public void write(final byte[] b, final int off, final int len) {
                buffer.write(b, off, len);
            }
        };

        byte[] body() {
            return buffer.toByteArray();
        }

        @Override
        public void setStatus(final int sc) {
            this.status = sc;
        }

        @Override
        public int getStatus() {
            return status;
        }

        @Override
        public void setContentType(final String type) {
            this.contentType = type;
        }

        @Override
        public String getContentType() {
            return contentType;
        }

        @Override
        public void setContentLength(final int len) {
            this.contentLength = len;
        }

        @Override
        public void setContentLengthLong(final long len) {
            this.contentLength = len;
        }

        @Override
        public void setHeader(final String name, final String value) {
            headers.put(name, value);
        }

        @Override
        public void addHeader(final String name, final String value) {
            headers.put(name, value);
        }

        @Override
        public ServletOutputStream getOutputStream() {
            return out;
        }

        @Override
        public boolean containsHeader(final String name) {
            return headers.containsKey(name);
        }

        @Override
        public String getHeader(final String name) {
            return headers.get(name);
        }

        @Override
        public java.util.Collection<String> getHeaders(final String name) {
            final String v = headers.get(name);
            return v == null ? Collections.emptyList() : java.util.List.of(v);
        }

        @Override
        public java.util.Collection<String> getHeaderNames() {
            return headers.keySet();
        }

        // --- remaining methods: unused ---
        @Override
        public String getCharacterEncoding() {
            return "UTF-8";
        }

        @Override
        public java.io.PrintWriter getWriter() {
            throw new UnsupportedOperationException();
        }

        @Override
        public void setCharacterEncoding(final String s) {
        }

        @Override
        public void setBufferSize(final int size) {
        }

        @Override
        public int getBufferSize() {
            return 0;
        }

        @Override
        public void flushBuffer() {
        }

        @Override
        public void resetBuffer() {
        }

        @Override
        public boolean isCommitted() {
            return false;
        }

        @Override
        public void reset() {
        }

        @Override
        public void setLocale(final java.util.Locale loc) {
        }

        @Override
        public java.util.Locale getLocale() {
            return java.util.Locale.ROOT;
        }

        @Override
        public void addCookie(final jakarta.servlet.http.Cookie cookie) {
        }

        @Override
        public String encodeURL(final String url) {
            return url;
        }

        @Override
        public String encodeRedirectURL(final String url) {
            return url;
        }

        @Override
        public void sendError(final int sc, final String msg) {
            this.status = sc;
        }

        @Override
        public void sendError(final int sc) {
            this.status = sc;
        }

        @Override
        public void sendRedirect(final String location) {
        }

        @Override
        public void sendRedirect(final String location, final int sc, final boolean clearBuffer) {
        }

        @Override
        public void sendRedirect(final String location, final int sc) {
        }

        @Override
        public void sendRedirect(final String location, final boolean clearBuffer) {
        }

        @Override
        public void setDateHeader(final String name, final long date) {
        }

        @Override
        public void addDateHeader(final String name, final long date) {
        }

        @Override
        public void setIntHeader(final String name, final int value) {
            headers.put(name, String.valueOf(value));
        }

        @Override
        public void addIntHeader(final String name, final int value) {
            headers.put(name, String.valueOf(value));
        }
    }

    /**
     * Minimal {@link HttpServletRequest} stub exposing header lookups and the
     * {@code message_key} parameter.
     */
    static class StubRequest implements HttpServletRequest {
        final Map<String, String> headers = new HashMap<>();
        String messageKey;
        String contextPath = "";

        @Override
        public String getHeader(final String name) {
            return headers.get(name);
        }

        @Override
        public String getParameter(final String name) {
            if ("message_key".equals(name)) {
                return messageKey;
            }
            return null;
        }

        @Override
        public String getRequestURI() {
            return "/";
        }

        @Override
        public String getContextPath() {
            return contextPath;
        }

        // --- remaining methods: unused ---
        @Override
        public String getAuthType() {
            return null;
        }

        @Override
        public jakarta.servlet.http.Cookie[] getCookies() {
            return null;
        }

        @Override
        public long getDateHeader(final String name) {
            return -1;
        }

        @Override
        public Enumeration<String> getHeaders(final String name) {
            return Collections.emptyEnumeration();
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            return Collections.emptyEnumeration();
        }

        @Override
        public int getIntHeader(final String name) {
            return -1;
        }

        @Override
        public String getPathInfo() {
            return null;
        }

        @Override
        public String getPathTranslated() {
            return null;
        }

        @Override
        public String getQueryString() {
            return null;
        }

        @Override
        public String getRemoteUser() {
            return null;
        }

        @Override
        public boolean isUserInRole(final String role) {
            return false;
        }

        @Override
        public java.security.Principal getUserPrincipal() {
            return null;
        }

        @Override
        public String getRequestedSessionId() {
            return null;
        }

        @Override
        public StringBuffer getRequestURL() {
            return new StringBuffer("/");
        }

        @Override
        public String getServletPath() {
            return "/";
        }

        @Override
        public HttpSession getSession(final boolean create) {
            return null;
        }

        @Override
        public HttpSession getSession() {
            return null;
        }

        @Override
        public String changeSessionId() {
            return null;
        }

        @Override
        public boolean isRequestedSessionIdValid() {
            return false;
        }

        @Override
        public boolean isRequestedSessionIdFromCookie() {
            return false;
        }

        @Override
        public boolean isRequestedSessionIdFromURL() {
            return false;
        }

        @Override
        public boolean authenticate(final HttpServletResponse response) {
            return false;
        }

        @Override
        public void login(final String username, final String password) {
        }

        @Override
        public void logout() {
        }

        @Override
        public java.util.Collection<Part> getParts() {
            return Collections.emptyList();
        }

        @Override
        public Part getPart(final String name) {
            return null;
        }

        @Override
        public <T extends HttpUpgradeHandler> T upgrade(final Class<T> handlerClass) {
            return null;
        }

        @Override
        public String getMethod() {
            return "GET";
        }

        @Override
        public Object getAttribute(final String name) {
            return null;
        }

        @Override
        public Enumeration<String> getAttributeNames() {
            return Collections.emptyEnumeration();
        }

        @Override
        public String getCharacterEncoding() {
            return null;
        }

        @Override
        public void setCharacterEncoding(final String env) {
        }

        @Override
        public int getContentLength() {
            return 0;
        }

        @Override
        public long getContentLengthLong() {
            return 0;
        }

        @Override
        public String getContentType() {
            return null;
        }

        @Override
        public ServletInputStream getInputStream() {
            throw new UnsupportedOperationException();
        }

        @Override
        public Enumeration<String> getParameterNames() {
            return Collections.emptyEnumeration();
        }

        @Override
        public String[] getParameterValues(final String name) {
            return null;
        }

        @Override
        public Map<String, String[]> getParameterMap() {
            return Collections.emptyMap();
        }

        @Override
        public String getProtocol() {
            return "HTTP/1.1";
        }

        @Override
        public String getScheme() {
            return "http";
        }

        @Override
        public String getServerName() {
            return "localhost";
        }

        @Override
        public int getServerPort() {
            return 8080;
        }

        @Override
        public java.io.BufferedReader getReader() {
            throw new UnsupportedOperationException();
        }

        @Override
        public String getRemoteAddr() {
            return "127.0.0.1";
        }

        @Override
        public String getRemoteHost() {
            return "localhost";
        }

        @Override
        public void setAttribute(final String name, final Object o) {
        }

        @Override
        public void removeAttribute(final String name) {
        }

        @Override
        public java.util.Locale getLocale() {
            return java.util.Locale.ROOT;
        }

        @Override
        public Enumeration<java.util.Locale> getLocales() {
            return Collections.enumeration(java.util.Collections.singleton(java.util.Locale.ROOT));
        }

        @Override
        public boolean isSecure() {
            return false;
        }

        @Override
        public RequestDispatcher getRequestDispatcher(final String path) {
            return null;
        }

        @Override
        public int getRemotePort() {
            return 0;
        }

        @Override
        public String getLocalName() {
            return "localhost";
        }

        @Override
        public String getLocalAddr() {
            return "127.0.0.1";
        }

        @Override
        public int getLocalPort() {
            return 8080;
        }

        @Override
        public ServletContext getServletContext() {
            return null;
        }

        @Override
        public AsyncContext startAsync() {
            throw new UnsupportedOperationException();
        }

        @Override
        public AsyncContext startAsync(final ServletRequest req, final ServletResponse resp) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isAsyncStarted() {
            return false;
        }

        @Override
        public boolean isAsyncSupported() {
            return false;
        }

        @Override
        public AsyncContext getAsyncContext() {
            throw new UnsupportedOperationException();
        }

        @Override
        public DispatcherType getDispatcherType() {
            return DispatcherType.REQUEST;
        }

        @Override
        public String getRequestId() {
            return "";
        }

        @Override
        public String getProtocolRequestId() {
            return "";
        }

        @Override
        public jakarta.servlet.ServletConnection getServletConnection() {
            return null;
        }
    }
}
