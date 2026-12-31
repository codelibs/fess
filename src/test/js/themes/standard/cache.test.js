// SPDX-License-Identifier: Apache-2.0
// Executable tests for cache.js — the SPA cache viewer.
//
// Every test does vi.resetModules() + a fresh dynamic import to start clean.
// api.js is mocked (get is a vi.fn resolved/rejected per test); i18n.t and
// format.formatDate are the real modules. The real i18n.t() returns its key
// unchanged (no init), so the rendered text is the exact i18n key.

import { describe, it, expect, beforeEach, afterEach, vi } from "vitest";
import { resetDom, setLocation } from "../../helpers/dom.js";

const API = "../../../../main/webapp/themes/standard/assets/api.js";
const CACHE = "../../../../main/webapp/themes/standard/assets/cache.js";

vi.mock("../../../../main/webapp/themes/standard/assets/api.js", () => ({
  get: vi.fn(),
  ApiError: class extends Error {},
}));

/** Import a fresh cache.js plus the mocked api after resetting module state. */
async function freshModules() {
  vi.resetModules();
  const api = await import(API);
  const cache = await import(CACHE);
  return { api, cache };
}

beforeEach(() => {
  document.body.innerHTML = '<section id="cache-view"></section>';
});

afterEach(() => {
  vi.unstubAllGlobals();
  setLocation("/");
  resetDom();
});

describe("attach: guards", () => {
  it("does nothing when #cache-view is absent", async () => {
    document.body.innerHTML = "";
    const { cache } = await freshModules();
    setLocation("/cache?docId=abc");
    expect(() => cache.attach()).not.toThrow();
  });

  it("renders a not-found alert when docId is missing", async () => {
    const { api, cache } = await freshModules();
    setLocation("/cache");
    cache.attach();

    const alert = document.querySelector("#cache-view .alert.alert-warning");
    expect(alert).not.toBeNull();
    expect(alert.textContent).toBe("labels.cache_not_found");
    // No fetch attempted without a docId.
    expect(api.get).not.toHaveBeenCalled();
  });
});

describe("attach: happy path", () => {
  const env = {
    doc_id: "abc",
    mimetype: "text/html",
    content: "<html><head></head><body>x</body></html>",
    url: "https://site/p",
    created: "2024-01-01T00:00:00",
  };

  it("forwards non-empty hq terms and renders heading, metadata, and a sandboxed iframe", async () => {
    const { api, cache } = await freshModules();
    api.get.mockResolvedValue(env);

    setLocation("/cache?docId=abc&hq=foo&hq=");
    cache.attach();

    const host = document.getElementById("cache-view");
    await vi.waitFor(() => expect(host.querySelector("iframe.cache-frame")).not.toBeNull());

    // hq: empty values filtered out, non-empty forwarded to the cache API.
    expect(api.get).toHaveBeenCalledWith("/cache/abc", { hq: ["foo"] });

    // Heading.
    expect(host.querySelector("h2").textContent).toBe("labels.cache_title");

    // Metadata rows (dt=i18n key, dd=value).
    const dl = host.querySelector("dl.cache-meta");
    expect(dl).not.toBeNull();
    const dds = Array.from(dl.querySelectorAll("dd")).map((d) => d.textContent);
    expect(dds).toEqual(
      expect.arrayContaining([
        "https://site/p", // url
        "text/html;charset=utf-8", // charset-augmented mimetype
        "abc", // doc id
        "2024-01-01 00:00", // formatDate(created)
      ])
    );

    // Sandboxed iframe: exactly the two popup tokens, never scripts/same-origin.
    // jsdom stores an assigned iframe.sandbox as a plain string property (it does
    // not reflect to the attribute); a real browser reflects it into the sandbox
    // DOMTokenList. String() reads the value identically in both.
    const iframe = host.querySelector("iframe.cache-frame");
    expect(String(iframe.sandbox)).toBe("allow-popups allow-popups-to-escape-sandbox");
    expect(String(iframe.sandbox)).not.toContain("allow-scripts");
    expect(String(iframe.sandbox)).not.toContain("allow-same-origin");
    // the document is handed over as srcdoc: a sandboxed frame cannot follow a link within a blob: URL
    expect(iframe.hasAttribute("src")).toBe(false);
    expect(iframe.srcdoc).toContain("<body>x</body>");
  });
});

// The viewer shows the cached HTML in a srcdoc frame that inherits the page's CSP
// (base-uri 'self'), so a <base href> in the cached copy has no effect there.
// cache.js therefore resolves the relative URLs itself, against the address the
// server reports for the document (the same one cache.hbs puts in <base href>).
describe("attach: relative URLs of the cached copy", () => {
  const PAGE = "https://site.example/docs/guide/page.html?x=1";

  /** Run attach() for a cached document and return the HTML handed to the iframe, parsed. */
  async function cachedDoc(content, url = PAGE) {
    const { api, cache } = await freshModules();
    api.get.mockResolvedValue({ doc_id: "abc", mimetype: "text/html", content, url, created: "2024-01-01T00:00:00" });
    setLocation("/cache?docId=abc");
    cache.attach();
    const host = document.getElementById("cache-view");
    await vi.waitFor(() => expect(host.querySelector("iframe.cache-frame")).not.toBeNull());
    const text = host.querySelector("iframe.cache-frame").srcdoc;
    return { text, doc: new DOMParser().parseFromString(text, "text/html") };
  }

  // What cache.hbs produces: the <base> first, then the banner, then the page itself.
  const hbs = (page) =>
    '<!DOCTYPE html>\n<meta http-equiv="Content-Type" content="text/html; charset=UTF-8">\n' +
    '<base href="https://site.example/docs/guide/page.html?x=1">\n<div>banner</div>\n' + page;

  it("points relative links, images and form targets at the original site", async () => {
    const { doc } = await cachedDoc(hbs(
      '<html><head><title>t</title></head><body>' +
      '<a id="rel" href="next.html">n</a><a id="up" href="../top.html#s">u</a><a id="root" href="/r/x.html">r</a>' +
      '<a id="proto" href="//cdn.example/y">p</a><a id="q" href="?page=2">q</a>' +
      '<img id="img" src="img/a.png"><video id="vid" poster="p.png" src="v.mp4"></video>' +
      '<form id="frm" action="send.cgi"></form>' +
      '<iframe id="ifr" src="frame.html"></iframe>' +
      '</body></html>'));
    const attr = (id, name) => doc.getElementById(id).getAttribute(name);
    expect(attr("rel", "href")).toBe("https://site.example/docs/guide/next.html");
    expect(attr("up", "href")).toBe("https://site.example/docs/top.html#s");
    expect(attr("root", "href")).toBe("https://site.example/r/x.html");
    expect(attr("proto", "href")).toBe("https://cdn.example/y");
    expect(attr("q", "href")).toBe("https://site.example/docs/guide/page.html?page=2");
    expect(attr("img", "src")).toBe("https://site.example/docs/guide/img/a.png");
    expect(attr("vid", "poster")).toBe("https://site.example/docs/guide/p.png");
    expect(attr("vid", "src")).toBe("https://site.example/docs/guide/v.mp4");
    expect(attr("frm", "action")).toBe("https://site.example/docs/guide/send.cgi");
    expect(attr("ifr", "src")).toBe("https://site.example/docs/guide/frame.html");
  });

  it("resolves srcset candidates and keeps their descriptors", async () => {
    const { doc } = await cachedDoc(hbs(
      '<img id="a" srcset="s/a.png 1x, s/b.png 2x" src="s/a.png">' +
      '<img id="b" srcset="s/c.png 100w,/s/d.png 200w,https://o.example/e.png 300w">' +
      '<img id="c" srcset="s/f.png, s/g.png">' +
      '<img id="d" srcset="data:image/png;base64,AAAA 1x, s/h.png 2x">'));
    const srcset = (id) => doc.getElementById(id).getAttribute("srcset");
    expect(srcset("a")).toBe("https://site.example/docs/guide/s/a.png 1x, https://site.example/docs/guide/s/b.png 2x");
    expect(srcset("b")).toBe("https://site.example/docs/guide/s/c.png 100w,https://site.example/s/d.png 200w,https://o.example/e.png 300w");
    expect(srcset("c")).toBe("https://site.example/docs/guide/s/f.png, https://site.example/docs/guide/s/g.png");
    expect(srcset("d")).toBe("data:image/png;base64,AAAA 1x, https://site.example/docs/guide/s/h.png 2x");
  });

  it("resolves url() in style attributes and <style> elements", async () => {
    const { doc } = await cachedDoc(hbs(
      '<style>.h{background:url(img/h.png)} .g{background:url( "/g.png" ) no-repeat} .d{background:url(data:image/png;base64,AAAA)}</style>' +
      '<div id="x" style="background-image:url(\'img/x.png\');color:red">x</div>'));
    const css = doc.querySelector("style").textContent;
    expect(css).toContain('url("https://site.example/docs/guide/img/h.png")');
    expect(css).toContain('url("https://site.example/g.png") no-repeat');
    expect(css).toContain('url("data:image/png;base64,AAAA")');
    expect(doc.getElementById("x").getAttribute("style")).toBe('background-image:url("https://site.example/docs/guide/img/x.png");color:red');
  });

  // A crawled page decides how much the patterns have to go through, and the tab waits for them.
  it("resolves an unquoted url() with spaces, and does not stall on one that is never closed", async () => {
    const started = performance.now();
    const { doc } = await cachedDoc(hbs(
      "<style>.s{background:url( img/s.png )}</style><style>.t{background:url(" + " ".repeat(2000) + "}</style>"));
    expect(performance.now() - started).toBeLessThan(1000);
    expect(doc.querySelector("style").textContent).toContain('url("https://site.example/docs/guide/img/s.png")');
  });

  // Firefox and WebKit let an element named like a property of the document take its place.
  it("declares no-referrer whatever the page names its elements", async () => {
    const parse = DOMParser.prototype.parseFromString;
    const spy = vi.spyOn(DOMParser.prototype, "parseFromString").mockImplementation(function (html, type) {
      const parsed = parse.call(this, html, type);
      for (const name of ["head", "documentElement"]) {
        const named = parsed.querySelector(`img[name="${name}"]`);
        if (named) Object.defineProperty(parsed, name, { value: named, configurable: true });
      }
      return parsed;
    });
    let text;
    try {
      ({ text } = await cachedDoc(hbs('<img name="head" src="a.png"><img name="documentElement" src="b.png">')));
    } finally {
      spy.mockRestore();
    }
    const doc = new DOMParser().parseFromString(text, "text/html");
    const meta = doc.querySelector("head > meta:first-child");
    expect(meta?.getAttribute("name")).toBe("referrer");
    expect(meta?.getAttribute("content")).toBe("no-referrer");
    expect(doc.body.textContent).toContain("banner");
  });

  it("leaves absolute URLs and other schemes alone", async () => {
    const { doc } = await cachedDoc(hbs(
      '<a id="abs" href="https://other.example/a">1</a><a id="mail" href="mailto:a@b.example">3</a>' +
      '<a id="js" href="javascript:void(0)">4</a><a id="tel" href="tel:+81">6</a>' +
      '<img id="data" src="data:image/gif;base64,R0lGODlhAQABAAAAACw=">'));
    const href = (id) => doc.getElementById(id).getAttribute("href");
    expect(href("abs")).toBe("https://other.example/a");
    expect(href("mail")).toBe("mailto:a@b.example");
    expect(href("js")).toBe("javascript:void(0)");
    expect(href("tel")).toBe("tel:+81");
    expect(doc.getElementById("data").getAttribute("src")).toBe("data:image/gif;base64,R0lGODlhAQABAAAAACw=");
  });

  it("drops every <base href> (the policy ignores it and reports it) and keeps the doctype", async () => {
    const { text, doc } = await cachedDoc(hbs(
      '<html><head><base href="/other/"><base target="_top" href=\'x>y\'></head><body><a href="z.html">z</a></body></html>'));
    expect(doc.querySelectorAll("base[href]").length).toBe(0);
    expect(text).not.toMatch(/<base\b[^>]*\bhref/i);
    expect(text.startsWith("<!DOCTYPE html>")).toBe(true);
    expect(doc.compatMode).toBe("CSS1Compat");
    // the first <base> was the server's: its address, not the page's own <base>, is the base
    expect(doc.querySelector("a").getAttribute("href")).toBe("https://site.example/docs/guide/z.html");
    // a stray fragment of a <base> tag must not leak into the page as text
    expect(doc.body.textContent).not.toContain("y'>");
  });

  it("leaves a <base that is never closed, and what follows it, as it is", async () => {
    const { doc } = await cachedDoc('<base href="x/"><p>before</p><script>var s = "<base href=\'";</script><p>after</p>');
    expect(doc.body.textContent).toContain("before");
    expect(doc.body.textContent).toContain("after");
    expect(doc.querySelector("script").textContent).toBe('var s = "<base href=\'";');
  });

  it("drops a <base> which follows a <base with an unclosed quote in a script", async () => {
    const { doc } = await cachedDoc(hbs(
      '<html><head><script>var s = "<base href=\'";</script><base href="/other/" target="_top"></head><body>text</body></html>'));
    expect(doc.querySelectorAll("base").length).toBe(0);
    expect(doc.body.textContent).toContain("text");
  });

  it("keeps what follows a <base> in an svg, where it is not a void element", async () => {
    const { doc } = await cachedDoc(hbs(
      // the unclosed quote of the script keeps the pattern from the tag in the svg
      '<html><head><script>var s = "<base href=\'";</script></head><body><svg><base href="/o/"><circle r="1"></circle></svg></body></html>'));
    expect(doc.querySelectorAll("circle").length).toBe(1);
  });

  it("keeps the rest of the document: banner, text, scripts stay as they were", async () => {
    const { doc } = await cachedDoc(hbs(
      '<html><head><title>T</title><script>window.__x=1</script></head><body><p id="p">Hello &amp; <em>world</em></p></body></html>'));
    expect(doc.getElementById("p").innerHTML).toBe("Hello &amp; <em>world</em>");
    expect(doc.querySelector("div").textContent).toBe("banner");
    expect(doc.querySelector("script").textContent).toBe("window.__x=1");
    expect(doc.title).toBe("T");
  });

  it("leaves the URLs as they are when the server reports no address", async () => {
    const { doc } = await cachedDoc('<base href="x/"><img src="a.png"><a href="b.html">b</a>', null);
    expect(doc.querySelector("img").getAttribute("src")).toBe("a.png");
    expect(doc.querySelector("a").getAttribute("href")).toBe("b.html");
    expect(doc.querySelectorAll("base[href]").length).toBe(0);
  });

  it("opens no link or form target with a reference to the viewer (rel=noopener noreferrer)", async () => {
    const { doc } = await cachedDoc(hbs(
      '<a id="a1" href="https://x/" target="_blank" rel="opener">1</a>' +
      '<a id="a2" href="https://x/" rel="nofollow">2</a>' +
      '<a id="a3" href="https://x/" rel="OPENER nofollow noopener">3</a>' +
      '<a id="a4" href="https://x/">4</a>' +
      '<a id="a5" name="anchor">5</a>' +
      '<map><area id="m1" href="https://x/" target="_blank" rel="opener"></map>' +
      '<form id="f1" action="https://x/" target="_blank"></form>'));
    const tokens = (id) => doc.getElementById(id).getAttribute("rel").split(/\s+/).sort();
    expect(tokens("a1")).toEqual(["noopener", "noreferrer"]);
    expect(tokens("a2")).toEqual(["nofollow", "noopener", "noreferrer"]);
    expect(tokens("a3")).toEqual(["nofollow", "noopener", "noreferrer"]);
    expect(tokens("a4")).toEqual(["noopener", "noreferrer"]);
    expect(tokens("m1")).toEqual(["noopener", "noreferrer"]);
    expect(tokens("f1")).toEqual(["noopener", "noreferrer"]);
    // an anchor without href is never followed, but is given the same relation rather than skipped
    expect(tokens("a5")).toEqual(["noopener", "noreferrer"]);
  });

  it("also covers SVG anchors, which keep their address in xlink:href", async () => {
    const { doc } = await cachedDoc(hbs(
      '<svg xmlns:xlink="http://www.w3.org/1999/xlink"><a id="s1" xlink:href="https://x/" target="_blank" rel="opener">' +
      '<text>link</text></a><a id="s2" href="https://x/" rel="nofollow"><text>link</text></a></svg>'));
    expect(doc.getElementById("s1").namespaceURI).toBe("http://www.w3.org/2000/svg");
    expect(doc.getElementById("s1").getAttribute("rel").split(/\s+/).sort()).toEqual(["noopener", "noreferrer"]);
    expect(doc.getElementById("s2").getAttribute("rel").split(/\s+/).sort()).toEqual(["nofollow", "noopener", "noreferrer"]);
  });

  it("gives nested frames an empty sandbox, whatever they ask for, and keeps their src but not their srcdoc", async () => {
    const { doc } = await cachedDoc(hbs(
      '<p id="p">text <img id="i" src="a.png"></p>' +
      '<iframe id="f1" src="frame.html"></iframe>' +
      '<iframe id="f2" srcdoc="&lt;a rel=opener target=_blank href=x&gt;x&lt;/a&gt;"></iframe>' +
      '<iframe id="f3" src="frame.html" sandbox="allow-scripts allow-popups allow-popups-to-escape-sandbox"></iframe>'));
    for (const id of ["f1", "f2", "f3"]) expect(doc.getElementById(id).getAttribute("sandbox")).toBe("");
    expect(doc.getElementById("f1").getAttribute("src")).toBe("https://site.example/docs/guide/frame.html");
    // a srcdoc would have to be rewritten too, at whatever depth the page nests them
    expect(doc.getElementById("f2").hasAttribute("srcdoc")).toBe(false);
    // the rest of the document is as it was
    expect(doc.getElementById("p").textContent).toBe("text ");
    expect(doc.getElementById("i").getAttribute("src")).toBe("https://site.example/docs/guide/a.png");
  });

  it("removes object, embed and frame elements", async () => {
    const { doc } = await cachedDoc(hbs(
      '<p id="p">before</p><object id="o" data="a.swf"><param name="x" value="y"></object><embed id="e" src="a.swf">' +
      '<span id="after">after</span>'));
    expect(doc.getElementById("o")).toBeNull();
    expect(doc.getElementById("e")).toBeNull();
    expect(doc.querySelectorAll("object, embed, param").length).toBe(0);
    expect(doc.getElementById("p").textContent).toBe("before");
    expect(doc.getElementById("after").textContent).toBe("after");
    const framed = await cachedDoc(
      '<!DOCTYPE html><html><head></head><frameset cols="50%,50%"><frame id="fr" src="a.html"><frame src="b.html"></frameset></html>');
    expect(framed.doc.querySelectorAll("frame").length).toBe(0);
  });

  it("sets rel=noopener noreferrer also when the server reports no address", async () => {
    const { doc } = await cachedDoc(
      '<a id="a1" href="https://x/" target="_blank" rel="opener nofollow">1</a><form id="f1" target="_blank"></form>', null);
    expect(doc.getElementById("a1").getAttribute("rel").split(/\s+/).sort()).toEqual(["nofollow", "noopener", "noreferrer"]);
    expect(doc.getElementById("f1").getAttribute("rel").split(/\s+/).sort()).toEqual(["noopener", "noreferrer"]);
  });

  // A link within the page has to name the frame's own document: "#main" alone resolves against
  // the address of the page around the frame.
  it("keeps links within the page in the frame", async () => {
    for (const url of [PAGE, null]) {
      const { doc } = await cachedDoc(
        '<a id="frag" href="#main">1</a><a id="blank" href=" #main" target="_blank" rel="opener">2</a>' +
        '<a id="empty" href="">3</a><map><area id="area" href="#x"></map>' +
        '<svg><a id="svg" xlink:href="#y"><text>s</text></a><use id="use" href="#icon"></use></svg><p id="main">m</p>', url);
      const href = (id) => doc.getElementById(id).getAttribute("href");
      expect(href("frag")).toBe("about:srcdoc#main");
      expect(href("blank")).toBe("about:srcdoc#main");
      expect(doc.getElementById("blank").hasAttribute("target")).toBe(false);
      expect(href("empty")).toBe("about:srcdoc#");
      expect(href("area")).toBe("about:srcdoc#x");
      expect(doc.getElementById("svg").getAttribute("xlink:href")).toBe("about:srcdoc#y");
      // not a link: it names an element of the drawing
      expect(href("use")).toBe("#icon");
    }
  });

  it("points a relative SVG anchor at the original site", async () => {
    const { doc } = await cachedDoc(hbs('<svg><a id="s" xlink:href="e.html"><text>s</text></a></svg>'));
    expect(doc.getElementById("s").getAttribute("xlink:href")).toBe("https://site.example/docs/guide/e.html");
  });

  // DOMParser leaves a declarative shadow root as a <template>; the frame turns it into part of the page.
  it("treats the content of declarative shadow roots like the rest, nested ones too", async () => {
    const { doc } = await cachedDoc(hbs(
      '<div><template shadowrootmode="open"><a id="s1" target="_blank" rel="opener" href="b.html">x</a>' +
      '<iframe id="i1" src="f.html" sandbox="allow-popups"></iframe><object id="o1"></object><embed id="e1">' +
      '<div><template shadowrootmode="closed"><a id="s2" href="https://x/" rel="opener">y</a></template></div>' +
      '</template></div>'));
    const outer = doc.querySelector("template").content;
    const inner = outer.querySelector("template").content;
    const tokens = (a) => a.getAttribute("rel").split(/\s+/).sort();
    expect(outer.querySelector("#s1").getAttribute("href")).toBe("https://site.example/docs/guide/b.html");
    expect(outer.querySelector("#s1").getAttribute("target")).toBe("_blank");
    expect(tokens(outer.querySelector("#s1"))).toEqual(["noopener", "noreferrer"]);
    expect(outer.querySelector("#i1").getAttribute("sandbox")).toBe("");
    expect(outer.querySelectorAll("object, embed").length).toBe(0);
    expect(tokens(inner.querySelector("#s2"))).toEqual(["noopener", "noreferrer"]);
    expect(inner.querySelector("#s2").getAttribute("target")).toBe("_blank");
  });

  // A srcdoc document takes the address of the page around it as its referrer.
  it("declares no-referrer and drops whatever the page says about referrers", async () => {
    for (const url of [PAGE, null]) {
      const { doc } = await cachedDoc(
        '<!DOCTYPE html><html><head><meta name="Referrer " content="unsafe-url"></head><body>' +
        '<meta name="referrer" content="unsafe-url"><img id="i" referrerpolicy="unsafe-url" src="https://x/i.png">' +
        '<a id="a" href="https://x/" ping="/p">a</a>' +
        '<div><template shadowrootmode="open"><meta name="referrer" content="unsafe-url">' +
        '<img id="s" referrerpolicy="unsafe-url" src="https://x/s.png"></template></div></body></html>', url);
      const shadow = doc.querySelector("template").content;
      const metas = [...doc.querySelectorAll("meta[name]"), ...shadow.querySelectorAll("meta[name]")];
      expect(metas.map((m) => [m.getAttribute("name"), m.getAttribute("content")])).toEqual([["referrer", "no-referrer"]]);
      // declared before anything that could load
      expect(doc.head.firstElementChild).toBe(metas[0]);
      expect(doc.getElementById("i").hasAttribute("referrerpolicy")).toBe(false);
      expect(shadow.querySelector("#s").hasAttribute("referrerpolicy")).toBe(false);
      expect(doc.getElementById("a").hasAttribute("ping")).toBe(false);
    }
  });

  // What stays relative in a srcdoc frame is requested from the viewer's own server.
  it("resolves @import and imagesrcset too", async () => {
    const { doc } = await cachedDoc(hbs(
      '<style>@import "a.css"; @import \'/b.css\'; @import url(c.css);@import"/d.css";</style>' +
      '<link id="l" rel="preload" as="image" imagesrcset="s/a.png 1x, /s/b.png 2x">'));
    const css = doc.querySelector("style").textContent;
    expect(css).toContain('@import "https://site.example/docs/guide/a.css"');
    expect(css).toContain('@import "https://site.example/b.css"');
    expect(css).toContain('@import url("https://site.example/docs/guide/c.css")');
    expect(css).toContain('@import "https://site.example/d.css"');
    expect(doc.getElementById("l").getAttribute("imagesrcset"))
      .toBe("https://site.example/docs/guide/s/a.png 1x, https://site.example/s/b.png 2x");
  });

  // Serialised markup can parse differently from the tree it was written from: what follows
  // this prefix is the text of a <style> the first time and elements the second.
  it("keeps the guarantees in the document as the frame parses it", async () => {
    const { doc } = await cachedDoc(hbs(
      '<a id="frag" href="#main">f</a><form><math><mtext></form><form><mglyph><style></math>' +
      '<a id="m" target="_blank" rel="opener" href="https://x/">x</a>' +
      '<img id="i" referrerpolicy="unsafe-url" src="https://x/i.png">' +
      '<meta name="referrer" content="unsafe-url"><object id="o"></object><iframe id="f" src="y"></iframe>'));
    const link = doc.getElementById("m");
    expect(link.getAttribute("rel").split(/\s+/).sort()).toEqual(["noopener", "noreferrer"]);
    expect(doc.getElementById("i").hasAttribute("referrerpolicy")).toBe(false);
    expect([...doc.querySelectorAll("meta[name=referrer]")].map((m) => m.getAttribute("content"))).toEqual(["no-referrer"]);
    expect(doc.getElementById("o")).toBeNull();
    expect(doc.getElementById("f").getAttribute("sandbox")).toBe("");
    // and a second pass leaves a link within the page as it was
    expect(doc.getElementById("frag").getAttribute("href")).toBe("about:srcdoc#main");
    expect(doc.getElementById("frag").hasAttribute("target")).toBe(false);
  });

  // A frame reads its srcdoc in no-quirks mode, where <table> ends an open <p>; a document
  // without a doctype is otherwise read differently.
  it("reads a document without a doctype as the frame does", async () => {
    const { text } = await cachedDoc('<math><mtext><p><table></table><mglyph><style>' +
      '<img referrerpolicy="unsafe-url" src="https://x/i.png">');
    const framed = new DOMParser().parseFromString("<!DOCTYPE html>" + text, "text/html");
    expect([...framed.querySelectorAll("img")].filter((i) => i.hasAttribute("referrerpolicy"))).toEqual([]);
  });

  // Browsers split rel on ASCII white space only, so this is one unknown token to them.
  it("does not take a no-break space to separate the tokens of rel", async () => {
    const { doc } = await cachedDoc(hbs(
      '<form><math><mtext></form><form><mglyph><style></math>' +
      '<a id="m" target="w" rel="noopener&nbsp;noreferrer" href="https://x/">x</a>'));
    const tokens = doc.getElementById("m").getAttribute("rel").split(/[\t\n\f\r ]+/);
    expect(tokens).toContain("noopener");
    expect(tokens).toContain("noreferrer");
  });

  it("shows nothing when the document cannot be made to keep them", async () => {
    const { api, cache } = await freshModules();
    api.get.mockResolvedValue({ doc_id: "abc", mimetype: "text/html", content: "<p>x</p>", url: PAGE });
    const parse = DOMParser.prototype.parseFromString;
    // every parse finds a link with an opener again
    const spy = vi.spyOn(DOMParser.prototype, "parseFromString")
      .mockImplementation(function () { return parse.call(this, '<a rel="opener" href="x">x</a>', "text/html"); });
    try {
      setLocation("/cache?docId=abc");
      cache.attach();
      const host = document.getElementById("cache-view");
      await vi.waitFor(() => expect(host.querySelector(".alert.alert-warning")).not.toBeNull());
      expect(host.querySelector("iframe")).toBeNull();
    } finally {
      spy.mockRestore();
    }
  });

  it("does not touch the viewer's own DOM while resolving", async () => {
    const before = document.getElementById("cache-view");
    await cachedDoc(hbs('<img src="a.png">'));
    expect(document.getElementById("cache-view")).toBe(before);
    expect(document.querySelectorAll("img").length).toBe(0);
  });
});

describe("attach: error path", () => {
  it("shows cache_not_found on a 404 rejection", async () => {
    const { api, cache } = await freshModules();
    api.get.mockRejectedValue({ httpStatus: 404 });

    setLocation("/cache?docId=missing");
    cache.attach();

    const host = document.getElementById("cache-view");
    await vi.waitFor(() =>
      expect(host.querySelector(".alert.alert-warning")).not.toBeNull()
    );
    expect(host.querySelector(".alert.alert-warning").textContent).toBe("labels.cache_not_found");
  });

  it("shows the generic server error for a non-404 rejection", async () => {
    const { api, cache } = await freshModules();
    api.get.mockRejectedValue({ code: "X" });

    setLocation("/cache?docId=boom");
    cache.attach();

    const host = document.getElementById("cache-view");
    await vi.waitFor(() =>
      expect(host.querySelector(".alert.alert-warning")).not.toBeNull()
    );
    expect(host.querySelector(".alert.alert-warning").textContent).toBe("error.server");
  });
});

describe("attach: back to results link", () => {
  /** Render the not-found view, which needs no fetch, for a given referrer and return the back link. */
  async function backHrefFor(referrer) {
    vi.spyOn(document, "referrer", "get").mockReturnValue(referrer);
    const { cache } = await freshModules();
    setLocation("/cache");
    cache.attach();
    return document.querySelector("#cache-view a[data-spa]").getAttribute("href");
  }

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("goes back to a page of this site", async () => {
    expect(await backHrefFor(`${location.origin}/search/?q=fess`)).toBe("/search/?q=fess");
  });

  it("goes to the search page without a referrer", async () => {
    expect(await backHrefFor("")).toBe("search");
  });

  it("ignores the path of a referrer on another site", async () => {
    expect(await backHrefFor("https://other.example/portal?x=1")).toBe("search");
  });

  it("never links to another host through a path that starts with two slashes", async () => {
    expect(await backHrefFor("https://other.example//elsewhere.example/")).toBe("search");
    expect(await backHrefFor(`${location.origin}//elsewhere.example/`)).toBe("search");
  });
});
