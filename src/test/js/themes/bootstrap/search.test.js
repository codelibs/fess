// SPDX-License-Identifier: Apache-2.0
// Behavioural tests for the bootstrap theme's search.js. api.js and router.js are
// mocked so getConfig/get/isAuthenticated and navigate() are controllable; i18n.js
// and format.js run for real. The real i18n.t() returns its key unchanged (messages
// are empty without init), so assertions match exact i18n keys.

import { describe, it, expect, beforeEach, afterEach, vi } from "vitest";
import { resetDom, mountBody, setLocation } from "../../helpers/dom.js";
import { installFetch, jsonResponse } from "../../helpers/net.js";

vi.mock("../../../../main/webapp/themes/bootstrap/assets/api.js", () => ({
  getConfig: vi.fn(() => null),
  get: vi.fn(async () => ({})),
  post: vi.fn(async () => ({})),
  isAuthenticated: vi.fn(() => false),
  // Same shape as the real api.url (BASE + path + query string).
  url: vi.fn((path, params) => {
    const u = new URLSearchParams();
    for (const [k, v] of Object.entries(params || {})) {
      (Array.isArray(v) ? v : [v]).forEach(x => u.append(k, String(x)));
    }
    return "api/v2" + path + "?" + u.toString();
  }),
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/router.js", () => ({
  historyState: vi.fn((s) => ({ ...s })),
  markLogout: vi.fn(),
  navigate: vi.fn(),
}));

import * as api from "../../../../main/webapp/themes/bootstrap/assets/api.js";
import { navigate } from "../../../../main/webapp/themes/bootstrap/assets/router.js";
import { formatFileSize } from "../../../../main/webapp/themes/bootstrap/assets/format.js";
import {
  safeHref,
  buildGoUrl,
  el,
  buildResultCard,
  renderPopularWords,
  isRepeatedSubmit,
  clearSearchState,
  runFromUrl,
  runSearch,
  renderSearchOptions,
  initSearchOptions,
  syncSearchInputs,
  refresh,
  attach,
  cancelSearch,
  _state,
  initialNum,
  forgetNum,
  ensureOsddLink,
} from "../../../../main/webapp/themes/bootstrap/assets/search.js";
import { attachSuggest } from "../../../../main/webapp/themes/bootstrap/assets/suggest.js";

beforeEach(() => {
  resetDom();
  vi.clearAllMocks();
  sessionStorage.clear();
  api.getConfig.mockReturnValue(null);
  clearSearchState();
});
afterEach(() => setLocation("/"));

// What the server sends as result_link_schemes with the default search.result.link.schemes.
const DEFAULT_LINK_SCHEMES = ["http", "https", "ftp", "ftps", "file", "smb", "smb1", "storage", "s3", "gcs"];

describe("buildGoUrl", () => {
  beforeEach(() => api.getConfig.mockReturnValue({ features: {}, result_link_schemes: DEFAULT_LINK_SCHEMES }));

  it("builds a /go/ URL with rt, docId, queryId and order", () => {
    expect(buildGoUrl("https://ex.com/d", "d1", "q1", 3, 1700000000000))
      .toBe("go/?rt=1700000000000&docId=d1&queryId=q1&order=3");
  });

  it("appends an encoded &hash= for a #fragment URL", () => {
    expect(buildGoUrl("https://ex.com/d#sec-2", "d1", "q1", 3, 1700000000000))
      .toBe("go/?rt=1700000000000&docId=d1&queryId=q1&order=3&hash=%23sec-2");
  });

  it("returns # for javascript: and data: schemes", () => {
    expect(buildGoUrl("javascript:alert(1)", "d1", "q1", 3, 1)).toBe("#");
    expect(buildGoUrl("data:text/html,x", "d1", "q1", 3, 1)).toBe("#");
  });

  it("builds a /go/ URL for file:, smb: and s3: (file-system crawl results)", () => {
    expect(buildGoUrl("file:///data/report.pdf", "d1", "q1", 2, 1700000000000))
      .toBe("go/?rt=1700000000000&docId=d1&queryId=q1&order=2");
    expect(buildGoUrl("smb://host/share/file.docx", "d2", "q2", 1, 1700000000000))
      .toBe("go/?rt=1700000000000&docId=d2&queryId=q2&order=1");
    expect(buildGoUrl("s3://bucket/key.txt", "d3", "q3", 1, 1700000000000))
      .toBe("go/?rt=1700000000000&docId=d3&queryId=q3&order=1");
  });

  it("builds a /go/ URL for a scheme listed in result_link_schemes only", () => {
    const url = "hammerspoon://fessopen?path=smb://h/s/a.pdf";
    expect(buildGoUrl(url, "d1", "q1", 2, 1)).toBe("#");
    api.getConfig.mockReturnValue({ result_link_schemes: ["http", "hammerspoon"] });
    expect(buildGoUrl(url, "d1", "q1", 2, 1)).toBe("go/?rt=1&docId=d1&queryId=q1&order=2");
    expect(buildGoUrl("smb://h/s/a.pdf", "d1", "q1", 2, 1)).toBe("#");
  });

  it("returns # for empty, null and non-string originalUrl", () => {
    expect(buildGoUrl("", "d1", "q1", 3, 1)).toBe("#");
    expect(buildGoUrl(null, "d1", "q1", 3, 1)).toBe("#");
    expect(buildGoUrl(42, "d1", "q1", 3, 1)).toBe("#");
  });

  it("percent-encodes docId and queryId with special characters", () => {
    expect(buildGoUrl("https://ex.com/d", "a b&c", "q 1", 3, 1))
      .toBe("go/?rt=1&docId=a%20b%26c&queryId=q%201&order=3");
  });

  it("defaults order to 0 when omitted", () => {
    expect(buildGoUrl("https://ex.com/d", "d1", "q1", undefined, 1))
      .toBe("go/?rt=1&docId=d1&queryId=q1&order=0");
  });
});

describe("ensureOsddLink", () => {
  const osddLinks = () => document.head.querySelectorAll('link[rel="search"]');

  it("adds the OpenSearch description link when features.osdd_link is on", () => {
    api.getConfig.mockReturnValue({ site_name: "Site", features: { osdd_link: true } });
    ensureOsddLink();
    ensureOsddLink();
    expect(osddLinks().length).toBe(1);
    const link = osddLinks()[0];
    expect(link.getAttribute("href")).toBe("osdd");
    expect(link.getAttribute("type")).toBe("application/opensearchdescription+xml");
    expect(link.getAttribute("title")).toBe("Site");
  });

  it("adds no link when the server does not serve the OSDD (JSP osddLink parity)", () => {
    api.getConfig.mockReturnValue({ features: { osdd_link: false } });
    ensureOsddLink();
    api.getConfig.mockReturnValue({ features: {} });
    ensureOsddLink();
    api.getConfig.mockReturnValue(null);
    ensureOsddLink();
    expect(osddLinks().length).toBe(0);
  });
});

describe("safeHref", () => {
  beforeEach(() => api.getConfig.mockReturnValue({ features: {}, result_link_schemes: DEFAULT_LINK_SCHEMES }));

  it("returns the URL for http/https/ftp/ftps schemes", () => {
    expect(safeHref("https://x.com")).toBe("https://x.com");
    expect(safeHref("http://x.com")).toBe("http://x.com");
    expect(safeHref("ftp://x.com")).toBe("ftp://x.com");
    expect(safeHref("ftps://x.com")).toBe("ftps://x.com");
  });

  it("returns the URL for file/smb/smb1/storage/s3/gcs schemes (file-system crawls)", () => {
    expect(safeHref("file:///data/report.pdf")).toBe("file:///data/report.pdf");
    expect(safeHref("smb://host/share/f.docx")).toBe("smb://host/share/f.docx");
    expect(safeHref("smb1://host/share/f.docx")).toBe("smb1://host/share/f.docx");
    expect(safeHref("storage://area/obj")).toBe("storage://area/obj");
    expect(safeHref("s3://bucket/key")).toBe("s3://bucket/key");
    expect(safeHref("gcs://bucket/key")).toBe("gcs://bucket/key");
  });

  it("returns relative and fragment URLs unchanged (resolve to the page scheme)", () => {
    expect(safeHref("/relative")).toBe("/relative");
    expect(safeHref("relative")).toBe("relative");
    expect(safeHref("#frag")).toBe("#frag");
  });

  it("follows result_link_schemes from the server config (case of the URL scheme ignored)", () => {
    api.getConfig.mockReturnValue({ result_link_schemes: ["hammerspoon", "mailto"] });
    expect(safeHref("hammerspoon://fessopen?path=x")).toBe("hammerspoon://fessopen?path=x");
    expect(safeHref("HammerSpoon://fessopen")).toBe("HammerSpoon://fessopen");
    expect(safeHref("mailto:a@b.com")).toBe("mailto:a@b.com");
    expect(safeHref("https://x.com")).toBe("#");
    api.getConfig.mockReturnValue({ result_link_schemes: [] });
    expect(safeHref("relative")).toBe("#");
  });

  it("returns # for every scheme while the config is not loaded", () => {
    api.getConfig.mockReturnValue(null);
    expect(safeHref("https://x.com")).toBe("#");
    expect(buildGoUrl("https://x.com", "d1", "q1", 1, 1)).toBe("#");
  });

  it("returns # for mailto: and tel: (not in the default scheme list)", () => {
    expect(safeHref("mailto:a@b.com")).toBe("#");
    expect(safeHref("tel:12345")).toBe("#");
  });

  it("returns # for javascript:, data: and vbscript: schemes", () => {
    expect(safeHref("javascript:alert(1)")).toBe("#");
    expect(safeHref("data:text/html,x")).toBe("#");
    expect(safeHref("vbscript:msgbox")).toBe("#");
  });

  it("returns # for a malformed URL, empty/null and non-string input", () => {
    expect(safeHref("http://[bad")).toBe("#");
    expect(safeHref("")).toBe("#");
    expect(safeHref(null)).toBe("#");
    expect(safeHref(42)).toBe("#");
  });
});

describe("el", () => {
  it("creates a detached element with className, text, attrs and dataset", () => {
    const node = el("div", {
      className: "c1 c2",
      text: "hello",
      attrs: { id: "x", "data-uri": "u" },
      dataset: { docId: "d1" },
    });
    expect(node.tagName).toBe("DIV");
    expect(node.className).toBe("c1 c2");
    expect(node.textContent).toBe("hello");
    expect(node.getAttribute("id")).toBe("x");
    expect(node.getAttribute("data-uri")).toBe("u");
    expect(node.dataset.docId).toBe("d1");
    expect(node.parentNode).toBeNull();
  });

  it("returns a bare element when no opts are given", () => {
    const node = el("span");
    expect(node.tagName).toBe("SPAN");
    expect(node.className).toBe("");
    expect(node.textContent).toBe("");
  });
});

describe("buildResultCard", () => {
  beforeEach(() => api.getConfig.mockReturnValue({ features: {}, result_link_schemes: DEFAULT_LINK_SCHEMES }));

  it("builds a detached li#result{order-1} with docId/queryId dataset and title/cite", () => {
    _state.requestedTime = 1700000000000;
    const li = buildResultCard(
      { doc_id: "d1", title: "Hello", url: "https://ex.com/p" }, "q1", 1);

    expect(li.parentNode).toBeNull();
    expect(li.tagName).toBe("LI");
    expect(li.id).toBe("result0");
    expect(li.dataset.docId).toBe("d1");
    expect(li.dataset.queryId).toBe("q1");

    const a = li.querySelector("h3 a");
    expect(a.textContent).toBe("Hello");
    expect(a.getAttribute("href"))
      .toBe("go/?rt=1700000000000&docId=d1&queryId=q1&order=0");
    // JSP parity: /go/ order is the same 0-based value as data-order.
    expect(a.getAttribute("data-order")).toBe("0");
    expect(li.querySelector("cite").textContent).toBe("https://ex.com/p");
    // No thumbnail / cache / similar for a minimal doc.
    expect(li.querySelector("img.thumbnail")).toBeNull();
    expect(li.querySelector("a.cache")).toBeNull();
    expect(li.querySelector("a.similar")).toBeNull();
    // No content_title/description/digest → empty description.
    expect(li.querySelector(".description").textContent).toBe("");
  });

  it("opens the info line of a result when More is clicked (phones hide it until then)", () => {
    const li = buildResultCard({ doc_id: "d1", title: "T", url: "https://ex.com/p", last_modified: "2026-01-02T03:04:05.000Z" }, "q1", 1);
    document.body.appendChild(li);
    expect(li.classList.contains("show-info")).toBe(false);
    const click = new MouseEvent("click", { bubbles: true, cancelable: true });
    li.querySelector(".more a").dispatchEvent(click);
    // No jump to the #result anchor: the details open in place and take the focus.
    expect(click.defaultPrevented).toBe(true);
    expect(li.classList.contains("show-info")).toBe(true);
    expect(document.activeElement).toBe(li.querySelector(".info"));
  });

  it("lets the browser pick the direction of the title and the snippet (dir=auto on the blocks, not on the URL)", () => {
    const li = buildResultCard({ doc_id: "d1", title: "T", url: "https://ex.com/p", content_description: "x" }, "q1", 1);
    expect(li.querySelector("h3").getAttribute("dir")).toBe("auto");
    expect(li.querySelector(".description").getAttribute("dir")).toBe("auto");
    expect(li.querySelector("cite").closest("[dir]")).toBeNull();
  });

  it("tolerates a null config (features default to {})", () => {
    api.getConfig.mockReturnValue(null);
    expect(() => buildResultCard({ doc_id: "d", title: "T", url: "https://e.com" }, "q", 1))
      .not.toThrow();
  });

  it("renders content_title as highlighted markup via innerHTML", () => {
    api.getConfig.mockReturnValue({ features: {} });
    const li = buildResultCard(
      { doc_id: "d2", content_title: "A <strong>hi</strong> B", url: "https://e.com" }, "q", 2);
    const a = li.querySelector("h3 a");
    expect(a.querySelector("strong")).not.toBeNull();
    expect(a.innerHTML).toContain("<strong>hi</strong>");
    expect(a.textContent).toBe("A hi B");
  });

  it("renders a thumbnail only when features.thumbnail_enabled and d.thumbnail are set", () => {
    api.getConfig.mockReturnValue({ features: { thumbnail_enabled: true } });
    const li = buildResultCard(
      { doc_id: "d2", title: "T", url: "https://e.com", thumbnail: "y" }, "q2", 2);
    const img = li.querySelector("img.thumbnail");
    expect(img).not.toBeNull();
    expect(img.getAttribute("src")).toBe("thumbnail/?docId=d2&queryId=q2");
  });

  it("omits the thumbnail when the feature is off even if d.thumbnail is set", () => {
    api.getConfig.mockReturnValue({ features: {} });
    const li = buildResultCard(
      { doc_id: "d2", title: "T", url: "https://e.com", thumbnail: "y" }, "q2", 2);
    expect(li.querySelector("img.thumbnail")).toBeNull();
  });

  it("renders a cache link when has_cache is truthy", () => {
    api.getConfig.mockReturnValue({ features: {} });
    const li = buildResultCard(
      { doc_id: "d3", title: "T", url: "https://e.com", has_cache: "true" }, "q", 1);
    const cache = li.querySelector("a.cache");
    expect(cache).not.toBeNull();
    expect(cache.getAttribute("href")).toMatch(/^cache\/\?docId=d3/);
  });

  describe("Ask about this document link", () => {
    const doc = { doc_id: "d 1", title: "Doc <One>", url: "https://e.com/1" };

    it("is shown only when chat is enabled", () => {
      api.getConfig.mockReturnValue({ features: { rag_chat_enabled: true } });
      const on = buildResultCard(doc, "q", 1).querySelector("a.ask-document");
      expect(on).not.toBeNull();
      expect(on.textContent).toBe("result.ask_document");
      expect(on.getAttribute("href")).toBe("chat?doc_id=d%201");
      expect(on.getAttribute("aria-label")).toBe("result.ask_document - Doc <One>");

      api.getConfig.mockReturnValue({ features: { rag_chat_enabled: false } });
      expect(buildResultCard(doc, "q", 1).querySelector("a.ask-document")).toBeNull();
      api.getConfig.mockReturnValue({ features: {} });
      expect(buildResultCard(doc, "q", 1).querySelector("a.ask-document")).toBeNull();
    });

    it("is omitted for a result without a doc_id", () => {
      api.getConfig.mockReturnValue({ features: { rag_chat_enabled: true } });
      const li = buildResultCard({ title: "T", url: "https://e.com" }, "q", 1);
      expect(li.querySelector("a.ask-document")).toBeNull();
    });

    it("a plain click navigates to /chat with the encoded doc_id and the title as state", () => {
      api.getConfig.mockReturnValue({ features: { rag_chat_enabled: true } });
      const a = buildResultCard(doc, "q", 1).querySelector("a.ask-document");
      const ev = new MouseEvent("click", { bubbles: true, cancelable: true, button: 0 });
      a.dispatchEvent(ev);
      expect(ev.defaultPrevented).toBe(true);
      expect(navigate).toHaveBeenCalledTimes(1);
      expect(navigate).toHaveBeenCalledWith("chat?doc_id=d%201", { state: { docTitle: "Doc <One>" } });
    });

    it("leaves a modified click to the browser (new tab / window)", () => {
      api.getConfig.mockReturnValue({ features: { rag_chat_enabled: true } });
      const a = buildResultCard(doc, "q", 1).querySelector("a.ask-document");
      document.body.appendChild(a);
      // Observe at the document, then cancel there so jsdom does not attempt a page load.
      let handledByLink = null;
      document.addEventListener("click", e => { handledByLink = e.defaultPrevented; e.preventDefault(); }, { once: true });
      a.dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true, button: 0, ctrlKey: true }));
      expect(handledByLink).toBe(false);
      expect(navigate).not.toHaveBeenCalled();
    });
  });

  it("shows the view count between the size and the cache link while search logging is on", () => {
    api.getConfig.mockReturnValue({ features: { search_log_enabled: true } });
    const li = buildResultCard(
      { doc_id: "d5", title: "T", url: "https://e.com", content_length: 2048, click_count: 7, has_cache: "true" }, "q", 1);
    const text = li.querySelector(".info").textContent;
    const size = text.indexOf(formatFileSize(2048));
    const count = text.indexOf("result.click_count");
    const cache = text.indexOf("result.cache");
    expect(size).toBeGreaterThanOrEqual(0);
    expect(count).toBeGreaterThan(size);
    expect(cache).toBeGreaterThan(count);
  });

  it("omits the view count when search logging is off or nothing was clicked", () => {
    const infoText = (doc) => buildResultCard({ title: "T", url: "https://e.com", ...doc }, "q", 1)
      .querySelector(".info").textContent;
    api.getConfig.mockReturnValue({ features: { search_log_enabled: false } });
    expect(infoText({ doc_id: "a", click_count: 7 })).not.toContain("result.click_count");
    api.getConfig.mockReturnValue({ features: { search_log_enabled: true } });
    expect(infoText({ doc_id: "b", click_count: 0 })).not.toContain("result.click_count");
    expect(infoText({ doc_id: "c" })).not.toContain("result.click_count");
  });

  it("shows owner and last modifier after the size and before the cache link", () => {
    api.getConfig.mockReturnValue({ features: {} });
    const li = buildResultCard(
      { doc_id: "d8", title: "T", url: "https://e.com", content_length: 2048, owner: "alice", last_modifier: "Taro Yamada", has_cache: "true" }, "q", 1);
    const text = li.querySelector(".info").textContent;
    const size = text.indexOf(formatFileSize(2048));
    const owner = text.indexOf("result.owner");
    const modifier = text.indexOf("result.last_modifier");
    const cache = text.indexOf("result.cache");
    expect(size).toBeGreaterThanOrEqual(0);
    expect(owner).toBeGreaterThan(size);
    expect(modifier).toBeGreaterThan(owner);
    expect(cache).toBeGreaterThan(modifier);
  });

  it("omits owner / last modifier when missing or empty", () => {
    api.getConfig.mockReturnValue({ features: {} });
    for (const extra of [{}, { owner: "", last_modifier: null }, { owner: [], last_modifier: [""] }]) {
      const text = buildResultCard({ doc_id: "d9", title: "T", url: "https://e.com", ...extra }, "q", 1)
        .querySelector(".info").textContent;
      expect(text).not.toContain("result.owner");
      expect(text).not.toContain("result.last_modifier");
    }
  });

  it("renders a markup-looking owner as text, never as an element", () => {
    api.getConfig.mockReturnValue({ features: {} });
    const info = buildResultCard(
      { doc_id: "d10", title: "T", url: "https://e.com", owner: "<b>x</b>" }, "q", 1).querySelector(".info");
    expect(info.textContent).toContain("result.owner");
    expect(info.querySelector("b")).toBeNull();
  });

  it("renders a similar link only when collapsed_docs_count > 1", () => {
    api.getConfig.mockReturnValue({ features: {} });
    const many = buildResultCard(
      { doc_id: "d4", title: "T", url: "https://e.com", collapsed_docs_count: 3, collapsed_docs_group: "h4" }, "q", 1);
    expect(many.querySelector("a.similar")).not.toBeNull();
    const one = buildResultCard(
      { doc_id: "d5", title: "T", url: "https://e.com", collapsed_docs_count: 1, collapsed_docs_group: "h5" }, "q", 1);
    expect(one.querySelector("a.similar")).toBeNull();
  });

  it("renders no link to a group that has no value to list it by", () => {
    api.getConfig.mockReturnValue({ features: {} });
    const li = buildResultCard(
      { doc_id: "d6", title: "T", url: "https://e.com", collapsed_docs_count: 3 }, "q", 1);
    expect(li.querySelector("a.similar")).toBeNull();
  });

  it("words the link by what the results are collapsed by", () => {
    const text = (collapseType) => {
      api.getConfig.mockReturnValue({ features: { collapse_type: collapseType } });
      return buildResultCard(
        { doc_id: "d7", title: "T", url: "https://e.com", collapsed_docs_count: 3, collapsed_docs_group: "g" }, "q", 1)
        .querySelector("a.similar").textContent;
    };
    // the test i18n has no messages loaded, so t() returns the key
    expect(text("minhash")).toContain("result.similar");
    expect(text("host")).toContain("result.same_host");
    expect(text(undefined)).toContain("result.similar");
  });

  it("escapes a raw digest rather than dropping it (angle-bracket address preserved)", () => {
    api.getConfig.mockReturnValue({ features: {} });
    const li = buildResultCard(
      { doc_id: "d6", title: "T", url: "https://e.com", digest: "Michael <msfroh@example.com>" }, "q", 1);
    const desc = li.querySelector(".description");
    expect(desc.textContent).toBe("Michael <msfroh@example.com>");
    // Escaped, so the address never becomes a child element.
    expect(desc.children.length).toBe(0);
  });

  it("renders the copy-URL control as a real, accessible button", () => {
    api.getConfig.mockReturnValue({ features: { clipboard_copy_icon: true } });
    const li = buildResultCard(
      { doc_id: "d7", title: "T", url: "https://ex.com/p" }, "q1", 1);
    // The focusable element is a real <button>, in the a11y tree, carrying the
    // accessible name and the clipboard payload — not an <i> with role="button".
    const btn = li.querySelector("button.url-copy-btn");
    expect(btn).toBeTruthy();
    expect(btn.getAttribute("type")).toBe("button");
    expect(btn.getAttribute("aria-hidden")).toBeNull();
    expect(btn.getAttribute("aria-label")).toMatch(/./);
    expect(btn.getAttribute("data-clipboard-text")).toBeTruthy();
    expect(btn.classList.contains("d-print-none")).toBe(true);
    // The glyph inside is purely decorative: aria-hidden, no role.
    const glyph = btn.querySelector("i.fa-copy");
    expect(glyph).toBeTruthy();
    expect(glyph.getAttribute("aria-hidden")).toBe("true");
    expect(glyph.getAttribute("role")).toBeNull();
  });
});

describe("renderPopularWords", () => {
  it("renders a label span plus one data-spa anchor per word and removes d-none", () => {
    mountBody('<div id="pw" class="d-none"></div>');
    const target = document.getElementById("pw");
    renderPopularWords(["a", "b"], target);

    expect(target.classList.contains("d-none")).toBe(false);
    const spans = target.querySelectorAll("span");
    expect(spans.length).toBe(1);
    expect(spans[0].className).toBe("me-2");
    const anchors = target.querySelectorAll("a");
    expect(anchors.length).toBe(2);
    expect(anchors[0].getAttribute("href")).toBe("search?q=a");
    expect(anchors[0].hasAttribute("data-spa")).toBe(true);
    expect(anchors[1].getAttribute("href")).toBe("search?q=b");
  });

  it("shows the words from the fourth on only from the sm breakpoint, as inline-flex boxes like the first three", () => {
    // the words are inline-flex boxes (styles.css); the utility that shows them from sm on has to be inline-flex too, because
    // d-sm-inline-block would win over the stylesheet and leave the word at the top of a box that is only min-height 24 px
    mountBody('<div id="pw" class="d-none"></div>');
    const target = document.getElementById("pw");
    renderPopularWords(["a", "b", "c", "d", "e"], target);
    const anchors = Array.from(target.querySelectorAll("a"));
    expect(anchors.map((a) => a.classList.contains("d-none"))).toEqual([false, false, false, true, true]);
    expect(anchors.slice(3).every((a) => a.classList.contains("d-sm-inline-flex"))).toBe(true);
    expect(anchors.some((a) => a.classList.contains("d-sm-inline-block"))).toBe(false);
  });

  it("percent-encodes a word containing a space", () => {
    mountBody('<div id="pw"></div>');
    const target = document.getElementById("pw");
    renderPopularWords(["c d"], target);
    expect(target.querySelector("a").getAttribute("href")).toBe("search?q=c%20d");
  });

  it("clears children and adds d-none for an empty or null word list", () => {
    mountBody('<div id="pw"></div>');
    const target = document.getElementById("pw");
    renderPopularWords(["seed"], target);
    renderPopularWords([], target);
    expect(target.classList.contains("d-none")).toBe(true);
    expect(target.children.length).toBe(0);
    renderPopularWords(["seed"], target);
    renderPopularWords(null, target);
    expect(target.classList.contains("d-none")).toBe(true);
    expect(target.children.length).toBe(0);
  });

  it("does not throw when targetEl is null", () => {
    expect(() => renderPopularWords(["a"], null)).not.toThrow();
  });
});

describe("isRepeatedSubmit", () => {
  afterEach(() => vi.useRealTimers());

  // The guard keeps one module-level timestamp, so each case starts a long time after the last.
  let epoch = Date.UTC(2031, 0, 1);
  const startAt = () => { epoch += 3600_000; vi.useFakeTimers(); vi.setSystemTime(epoch); };

  it("lets the first search through and ignores the same search again within 3 s", () => {
    startAt();
    setLocation("/search?q=foo&num=10");
    expect(isRepeatedSubmit("?q=foo&num=10")).toBe(false);
    vi.advanceTimersByTime(2999);
    expect(isRepeatedSubmit("?q=foo&num=10")).toBe(true);
  });

  it("lets the same search through again once 3 s have passed since the one that ran", () => {
    startAt();
    setLocation("/search?q=foo&num=10");
    expect(isRepeatedSubmit("?q=foo&num=10")).toBe(false);
    vi.advanceTimersByTime(2000);
    expect(isRepeatedSubmit("?q=foo&num=10")).toBe(true); // ignored: does not restart the window
    vi.advanceTimersByTime(1000);
    expect(isRepeatedSubmit("?q=foo&num=10")).toBe(false);
  });

  it("never ignores a different search, however soon it follows", () => {
    startAt();
    setLocation("/search?q=foo&num=10");
    expect(isRepeatedSubmit("?q=foo&num=10")).toBe(false);
    vi.advanceTimersByTime(100);
    expect(isRepeatedSubmit("?q=bar&num=10")).toBe(false); // another query
    expect(isRepeatedSubmit("?q=foo&num=50")).toBe(false); // the same query with another option
  });

  it("does not ignore a search for a page that is no longer the one shown", () => {
    startAt();
    setLocation("/search?q=foo&num=10");
    expect(isRepeatedSubmit("?q=foo&num=10")).toBe(false);
    setLocation("/search?q=foo&num=10&start=10"); // the user went to page 2 meanwhile
    vi.advanceTimersByTime(100);
    expect(isRepeatedSubmit("?q=foo&num=10")).toBe(false);
  });
});

describe("clearSearchState / _state", () => {
  it("resets every state field to its initial value and clears inputs", () => {
    mountBody(`
      <input id="query" value="stale">
      <input id="contentQuery" value="stale">
      <select id="numSearchOption"><option value="10">10</option><option value="50" selected>50</option></select>
      <select id="sortSearchOption"><option value="">def</option><option value="z" selected>z</option></select>
    `);
    const s = _state;
    s.q = "x"; s.start = 5; s.num = 50; s.sort = "z"; s.lang = ["ja"]; s.collapseGroup = "h";
    s.as = { q: ["x"] };
    s.facets = { a: [1] }; s.fields = { label: ["x"] }; s.facetQueries = ["fq"]; s.exQ = ["e"];
    s.geo = { lat: "1", lon: "2", distance: "3" }; s.requestedTime = 99; s.highlightParams = "&hl";

    clearSearchState();

    expect(_state.q).toBe("");
    expect(_state.start).toBe(0);
    expect(_state.num).toBe(10);
    expect(_state.sort).toBe("");
    expect(_state.lang).toEqual([]);
    expect(_state.collapseGroup).toBe("");
    expect(_state.as).toEqual({});
    expect(_state.facets).toEqual({});
    expect(_state.fields).toEqual({});
    expect(_state.facetQueries).toEqual([]);
    expect(_state.exQ).toEqual([]);
    expect(_state.geo).toEqual({ lat: "", lon: "", distance: "" });
    expect(_state.requestedTime).toBe(0);
    expect(_state.highlightParams).toBe("");

    // Inputs cleared; drawer selects reset to their default index.
    expect(document.getElementById("query").value).toBe("");
    expect(document.getElementById("contentQuery").value).toBe("");
    expect(document.getElementById("numSearchOption").selectedIndex).toBe(0);
    expect(document.getElementById("sortSearchOption").selectedIndex).toBe(0);
  });
});

describe("runFromUrl", () => {
  it("resets in-memory filter stores and navigates home for a filter-less URL", async () => {
    api.getConfig.mockReturnValue(null);
    api.get.mockResolvedValue({ data: [] });
    _state.facets = { label: ["x"] };
    _state.facetQueries = ["fq"];
    _state.collapseGroup = "hash";
    _state.fields = { label: ["y"] };
    setLocation("/search?num=10");

    runFromUrl();
    await Promise.resolve();

    expect(_state.facets).toEqual({});
    expect(_state.facetQueries).toEqual([]);
    expect(_state.collapseGroup).toBe("");
    expect(_state.fields).toEqual({});
    expect(navigate).toHaveBeenCalledWith("./", { replace: true });
    expect(api.get).not.toHaveBeenCalled();
  });

  it("hydrates state from a full search URL, syncs inputs, and issues the search", async () => {
    api.getConfig.mockReturnValue(null);
    api.get.mockResolvedValue({ data: [], query_id: "q" });
    mountBody('<input id="query"><input id="contentQuery"><ul id="results"></ul><div id="results-meta"></div><div id="empty-state"></div>');
    setLocation("/search?q=foo&start=20&num=50&sort=x&lang=ja&lang=en&fields.label=A&ex_q=cl");

    runFromUrl();
    await new Promise((r) => setTimeout(r));

    expect(_state.q).toBe("foo");
    expect(_state.start).toBe(20);
    expect(_state.num).toBe(50);
    expect(_state.sort).toBe("x");
    expect(_state.lang).toEqual(["ja", "en"]);
    expect(_state.fields).toEqual({ label: ["A"] });
    expect(_state.exQ).toEqual(["cl"]);

    expect(document.getElementById("query").value).toBe("foo");
    expect(document.getElementById("contentQuery").value).toBe("foo");

    expect(navigate).not.toHaveBeenCalled();
    expect(api.get).toHaveBeenCalled();
    const searchCall = api.get.mock.calls.find((c) => c[0] === "/search");
    expect(searchCall).toBeTruthy();
    expect(searchCall[1]).toMatchObject({
      q: "foo", start: 20, num: 50, sort: "x",
      lang: ["ja", "en"], "fields.label": ["A"], "ex_q": ["cl"],
    });
  });
});

// ─── Shared fixture + api dispatch for runSearch and its render machinery ─────

/**
 * Full DOM fixture with every id runSearch/renderResults/renderFacets/
 * renderPagination and the option renderers reach for.
 */
const SEARCH_FIXTURE = `
  <input id="query"><input id="contentQuery">
  <input id="queryId"><input id="rt">
  <div id="search-loading" class="d-none"></div>
  <div id="search-error" class="d-none"></div>
  <div id="results-warning" class="d-none"></div>
  <div id="results-status"></div>
  <div id="similar-doc-banner" class="d-none"></div>
  <ul id="results"></ul>
  <div id="results-meta"></div>
  <div id="empty-state" class="d-none"><span id="empty-did-not-match"></span></div>
  <div id="results-popular-words" class="d-none"></div>
  <nav id="subfooter" class="d-none"><ul id="pagination"></ul></nav>
  <div id="facet-body" class="d-none"></div>
  <div id="facet-body-mobile"></div>
  <div id="facet-toggle-wrap"></div>
  <div id="active-chips" class="d-none"></div>
  <ul id="current-filters"></ul>
  <ul id="options-bar"></ul>
  <div id="related-queries" class="d-none"></div>
  <div id="related-content" class="d-none"></div>
  <select id="sortSearchOption"></select>
  <select id="numSearchOption"></select>
  <select id="langSearchOption"></select>
  <fieldset id="labelSearchOptionFieldset"><select id="labelSearchOption"></select></fieldset>
`;

/** A representative api config the option renderers + facets consume. */
const FULL_CFG = {
  features: { popular_word: true, display_label_type: true },
  sort_options: [
    { value: "", label_key: "labels.search_result_sort_score_desc" },
    { value: "last_modified.desc", label_key: "labels.search_result_sort_last_modified_desc" },
  ],
  num_options: [10, 20, 50],
  lang_options: [{ value: "ja" }, { value: "en" }],
  label_options: [{ value: "lblA", name: "Label A" }, { value: "lblB", name: "Label B" }],
  facet_views: [
    {
      group_name: "labels.facet_filetype_title",
      queries: [
        { value: "filetype:html", label_key: "labels.facet_filetype_html" },
        { value: "filetype:pdf", label_key: "labels.facet_filetype_pdf" },
      ],
    },
  ],
};

/** Build a realistic /search envelope. `docs` become result cards. */
function makeSearchEnv(docs, extra = {}) {
  return {
    query_id: "qid-1",
    requested_time: 1700000000000,
    highlight_params: "&hl.q=foo",
    partial: false,
    record_count: docs.length ? 42 : 0,
    record_count_relation: "EQUAL_TO",
    start_record_number: 1,
    end_record_number: docs.length,
    exec_time: 0.05,
    page_number: 1,
    page_numbers: ["1", "2", "3", "4", "5"],
    prev_page: false,
    next_page: docs.length > 0,
    data: docs,
    facet_field: [
      {
        name: "label",
        result: [
          { value: "lblA", count: 5 },
          { value: "lblB", count: 3 },
          { value: "lblZ", count: 0 },
        ],
      },
    ],
    facet_query: [
      { value: "filetype:html", count: 7 },
      { value: "filetype:pdf", count: 0 },
    ],
    ...extra,
  };
}

const SAMPLE_DOCS = [
  { doc_id: "d1", title: "Doc One", url: "https://ex.com/1", last_modified: "2023-01-02T00:00:00Z", content_length: 1234, has_cache: "true" },
  { doc_id: "d2", content_title: "Doc <strong>Two</strong>", url: "https://ex.com/2", digest: "second digest" },
];

/**
 * Install an api.get implementation that dispatches per endpoint. Pass
 * overrides to replace the /search envelope or related payloads.
 */
function installApiDispatch(overrides = {}) {
  const searchEnv = "search" in overrides ? overrides.search : makeSearchEnv(SAMPLE_DOCS);
  api.get.mockImplementation(async (path) => {
    if (path === "/search") return searchEnv;
    if (path === "/labels") return { labels: overrides.labels || [{ value: "lblA", label: "Label A" }, { value: "lblB", label: "Label B" }] };
    if (path === "/popular-words") return { popular_words: overrides.popularWords || ["alpha", "beta", "gamma", "delta"] };
    if (path === "/related-queries") return { queries: overrides.relatedQueries || ["rq1", "rq2"] };
    if (path === "/related-content") return { content: "content" in overrides ? overrides.content : "<p>related</p>" };
    if (path === "/favorites") return { data: overrides.favorites || [] };
    if (path === "/suggest-words") return { suggest_words: overrides.suggestWords || [{ text: "sug1" }, { text: "sug2" }] };
    return {};
  });
}

/** Yield a macrotask so fire-and-forget helpers (popular words, related) settle. */
const settle = () => new Promise((r) => setTimeout(r));

/** How many "/search" API calls have been made so far. */
const searchCalls = () => api.get.mock.calls.filter((c) => c[0] === "/search").length;

describe("runSearch — export menu", () => {
  const EXPORT_FIXTURE = SEARCH_FIXTURE
    + '<div id="results-export" class="d-none"><a id="export-csv" href="#"></a><a id="export-json" href="#"></a></div>';

  beforeEach(() => {
    mountBody(EXPORT_FIXTURE);
    _state.q = "foo";
    _state.start = 20;
    _state.fields = { label: ["lblA"] };
  });

  it("links CSV and JSON to the export endpoint with the search but without paging or facets", async () => {
    api.getConfig.mockReturnValue({ ...FULL_CFG, features: { ...FULL_CFG.features, search_export: true } });
    installApiDispatch();
    await runSearch();
    await settle();
    expect(document.getElementById("results-export").classList.contains("d-none")).toBe(false);
    for (const format of ["csv", "json"]) {
      const href = document.getElementById("export-" + format).getAttribute("href");
      expect(href.startsWith("api/v2/documents/export?")).toBe(true);
      const params = new URLSearchParams(href.split("?")[1]);
      expect(params.get("format")).toBe(format);
      expect(params.get("q")).toBe("foo");
      expect(params.getAll("fields.label")).toEqual(["lblA"]);
      for (const name of ["start", "num", "offset", "facet.field", "facet.query"]) expect(params.has(name)).toBe(false);
    }
  });

  it("stays hidden when the server does not offer the export", async () => {
    api.getConfig.mockReturnValue(FULL_CFG);
    installApiDispatch();
    await runSearch();
    await settle();
    expect(document.getElementById("results-export").classList.contains("d-none")).toBe(true);
  });

  it("is hidden when the search has no results", async () => {
    api.getConfig.mockReturnValue({ ...FULL_CFG, features: { ...FULL_CFG.features, search_export: true } });
    installApiDispatch({ search: makeSearchEnv([]) });
    await runSearch();
    await settle();
    expect(document.getElementById("results-export").classList.contains("d-none")).toBe(true);
  });
});

describe("runSearch — successful render", () => {
  beforeEach(() => {
    api.getConfig.mockReturnValue(FULL_CFG);
    installApiDispatch();
    mountBody(SEARCH_FIXTURE);
    _state.q = "foo";
  });

  it("renders one result card per hit with correct ids and titles", async () => {
    await runSearch();
    await settle();

    const cards = document.querySelectorAll("#results > li");
    expect(cards.length).toBe(2);
    expect(document.getElementById("result0")).not.toBeNull();
    expect(document.getElementById("result1")).not.toBeNull();
    expect(document.querySelector("#result0 h3 a").textContent).toBe("Doc One");
    // content_title on the second doc keeps its highlight markup.
    expect(document.querySelector("#result1 h3 a strong")).not.toBeNull();
    expect(document.getElementById("result0").dataset.docId).toBe("d1");
  });

  it("toggles the loading indicator off and leaves results-meta empty on success", async () => {
    await runSearch();
    await settle();
    expect(document.getElementById("search-loading").classList.contains("d-none")).toBe(true);
    expect(document.getElementById("empty-state").classList.contains("d-none")).toBe(true);
    expect(document.getElementById("results-meta").textContent).toBe("");
  });

  it("populates the results-status banner and the hidden queryId/rt fields", async () => {
    await runSearch();
    await settle();
    const status = document.getElementById("results-status").textContent;
    expect(status).toContain("labels.search_result_status");
    expect(status).toContain("labels.search_result_time");
    expect(document.getElementById("queryId").value).toBe("qid-1");
    expect(document.getElementById("rt").value).toBe("1700000000000");
  });

  it("sets document.title from the query", async () => {
    await runSearch();
    await settle();
    expect(document.title).toBe("page.search_title");
  });

  it("requests /search with facet.field=label and configured facet.query values", async () => {
    await runSearch();
    await settle();
    const call = api.get.mock.calls.find((c) => c[0] === "/search");
    expect(call).toBeTruthy();
    expect(call[1]).toMatchObject({
      q: "foo",
      start: 0,
      num: 10,
      "facet.field": ["label"],
      "facet.query": ["filetype:html", "filetype:pdf"],
    });
    expect(call[2]).toHaveProperty("signal");
  });

  it("requests the auxiliary endpoints (popular-words, labels, related)", async () => {
    await runSearch();
    await settle();
    const paths = api.get.mock.calls.map((c) => c[0]);
    expect(paths).toContain("/popular-words");
    expect(paths).toContain("/labels");
    expect(paths).toContain("/related-queries");
    expect(paths).toContain("/related-content");
  });

  it("renders the label facet group and the filetype query view, suppressing zero counts", async () => {
    await runSearch();
    await settle();
    const body = document.getElementById("facet-body");
    expect(body.classList.contains("d-md-block")).toBe(true);
    const groups = body.querySelectorAll("ul.list-group");
    expect(groups.length).toBe(2);
    // Label group title + Label A / Label B (lblZ count 0 suppressed).
    expect(groups[0].querySelector("li.text-uppercase").textContent).toBe("labels.facet_label_title");
    const labelText = groups[0].textContent;
    expect(labelText).toContain("Label A");
    expect(labelText).toContain("Label B");
    expect(labelText).not.toContain("lblZ");
    // Filetype query view: html kept (count 7), pdf suppressed (count 0).
    expect(groups[1].textContent).toContain("labels.facet_filetype_html");
    expect(groups[1].textContent).not.toContain("labels.facet_filetype_pdf");
    // Counts ARE present here, so the shown option carries a count badge.
    expect(groups[1].querySelector(".badge")).not.toBeNull();
  });

  it("keeps every filetype query option (and drops badges) when the API omits facet_query", async () => {
    // Under rank fusion (and whenever facetResponse is null) the v2 API omits
    // facet_query entirely. The pre-fix code filtered options by `Number(count) > 0`,
    // so with no counts every option was dropped and the group collapsed to a bare
    // header. Recoverability fix: absent counts → keep the full clickable list, no badges.
    installApiDispatch({ search: makeSearchEnv(SAMPLE_DOCS, { facet_query: undefined }) });
    await runSearch();
    await settle();
    const body = document.getElementById("facet-body");
    const groups = body.querySelectorAll("ul.list-group");
    const filetype = Array.from(groups).find((g) => g.textContent.includes("labels.facet_filetype_html"));
    expect(filetype).toBeTruthy();
    // BOTH options survive (html AND pdf), unlike the counts-present zero-suppress path.
    expect(filetype.textContent).toContain("labels.facet_filetype_html");
    expect(filetype.textContent).toContain("labels.facet_filetype_pdf");
    // No counts were sent → the group renders no badges at all.
    expect(filetype.querySelector(".badge")).toBeNull();
  });

  it("mirrors the facet groups into the mobile offcanvas", async () => {
    await runSearch();
    await settle();
    const mobile = document.getElementById("facet-body-mobile");
    expect(mobile.querySelectorAll("ul.list-group").length).toBe(2);
  });

  it("renders pagination: disabled prev, five numbered pages, enabled next", async () => {
    await runSearch();
    await settle();
    expect(document.getElementById("subfooter").classList.contains("d-none")).toBe(false);
    const items = document.querySelectorAll("#pagination > li");
    expect(items.length).toBe(7); // prev + 5 + next
    expect(items[0].className).toContain("disabled"); // prev
    expect(items[1].className).toContain("active"); // page 1
    expect(items[items.length - 1].className).not.toContain("disabled"); // next
    // Far pages (4,5) carry the responsive-hide classes.
    expect(items[4].className).toContain("d-none");
  });

  it("marks only the current page of the pagination with aria-current=page", async () => {
    await runSearch();
    await settle();
    const current = document.querySelectorAll("#pagination [aria-current]");
    expect(current.length).toBe(1);
    expect(current[0].getAttribute("aria-current")).toBe("page");
    expect(current[0].textContent).toBe("1");
    expect(current[0].closest("li").classList.contains("active")).toBe(true);
  });

  it("renders related queries and sanitized related content", async () => {
    await runSearch();
    await settle();
    const rq = document.getElementById("related-queries");
    expect(rq.classList.contains("d-none")).toBe(false);
    expect(rq.textContent).toContain("rq1");
    expect(rq.textContent).toContain("rq2");
    const rc = document.getElementById("related-content");
    expect(rc.classList.contains("d-none")).toBe(false);
    expect(rc.textContent).toContain("related");
  });

  it("keeps the images, classes and styles an administrator put in related content", async () => {
    installApiDispatch({
      content: '<div class="alert alert-info" style="color: red"><img src="https://example.com/banner.png" alt="Banner" width="120"><b>Notice</b><script>window.__rc = 1;</script><img src="x" onerror="window.__rc = 2"></div>',
    });
    await runSearch();
    await settle();
    const rc = document.getElementById("related-content");
    const box = rc.querySelector("div.alert.alert-info");
    expect(box).not.toBeNull();
    expect(box.getAttribute("style")).toBe("color: red");
    const img = rc.querySelector('img[alt="Banner"]');
    expect(img.getAttribute("src")).toBe("https://example.com/banner.png");
    expect(img.getAttribute("width")).toBe("120");
    expect(rc.querySelector("b").textContent).toBe("Notice");
    expect(rc.querySelector("script")).toBeNull();
    expect(rc.innerHTML).not.toContain("onerror");
    expect(window.__rc).toBeUndefined();
  });

  it("renders results popular words when the feature is enabled", async () => {
    await runSearch();
    await settle();
    const rpw = document.getElementById("results-popular-words");
    expect(rpw.classList.contains("d-none")).toBe(false);
    expect(rpw.querySelectorAll("a[data-spa]").length).toBe(4);
  });

  it("renders the options bar with sort/num/lang/label items", async () => {
    await runSearch();
    await settle();
    const items = document.querySelectorAll("#options-bar > li");
    expect(items.length).toBe(4);
    expect(document.getElementById("options-bar").textContent).toContain("search.menu_sort");
    expect(document.getElementById("options-bar").textContent).toContain("search.menu_labels");
  });

  it("shows the timeout warning when the search timed out", async () => {
    installApiDispatch({ search: makeSearchEnv(SAMPLE_DOCS, { partial: true, timed_out: true }) });
    await runSearch();
    await settle();
    const warn = document.getElementById("results-warning");
    expect(warn.classList.contains("d-none")).toBe(false);
    expect(warn.textContent).toBe("labels.process_time_is_exceeded");
  });

  it("does not call a shard failure a timeout", async () => {
    installApiDispatch({ search: makeSearchEnv(SAMPLE_DOCS, { partial: true, shard_failed: true }) });
    await runSearch();
    await settle();
    const warn = document.getElementById("results-warning");
    expect(warn.classList.contains("d-none")).toBe(false);
    expect(warn.textContent).toBe("labels.search_partially_failed");
  });

  it("shows both warnings when a timeout and a shard failure coincide", async () => {
    installApiDispatch({ search: makeSearchEnv(SAMPLE_DOCS, { partial: true, timed_out: true, shard_failed: true }) });
    await runSearch();
    await settle();
    expect(document.getElementById("results-warning").textContent).toBe("labels.process_time_is_exceeded labels.search_partially_failed");
  });

  it("does not call a partial result a timeout when no cause is given", async () => {
    installApiDispatch({ search: makeSearchEnv(SAMPLE_DOCS, { partial: true }) });
    await runSearch();
    await settle();
    expect(document.getElementById("results-warning").textContent).toBe("labels.search_partially_failed");
  });

  it.each([
    ["PENDING", "errors.user_permissions_loading"],
    ["FAILED", "errors.user_permissions_unavailable"],
  ])("tells the user when permissions are %s", async (permissionState, key) => {
    installApiDispatch({ search: makeSearchEnv(SAMPLE_DOCS, { permission_state: permissionState }) });
    await runSearch();
    await settle();
    const warn = document.getElementById("results-warning");
    expect(warn.classList.contains("d-none")).toBe(false);
    expect(warn.textContent).toBe(key);
  });

  it("shows the permission notice when nothing matched", async () => {
    installApiDispatch({ search: makeSearchEnv([], { permission_state: "PENDING" }) });
    await runSearch();
    await settle();
    const warn = document.getElementById("results-warning");
    expect(warn.classList.contains("d-none")).toBe(false);
    expect(warn.textContent).toBe("errors.user_permissions_loading");
  });

  it("puts the permission notice before a partial-result warning", async () => {
    installApiDispatch({ search: makeSearchEnv(SAMPLE_DOCS, { permission_state: "FAILED", partial: true, timed_out: true }) });
    await runSearch();
    await settle();
    expect(document.getElementById("results-warning").textContent)
      .toBe("errors.user_permissions_unavailable labels.process_time_is_exceeded");
  });

  it("hides the banner for resolved permissions and a complete result", async () => {
    const warn = document.getElementById("results-warning");
    warn.classList.remove("d-none");
    installApiDispatch({ search: makeSearchEnv(SAMPLE_DOCS, { permission_state: "RESOLVED" }) });
    await runSearch();
    await settle();
    expect(warn.classList.contains("d-none")).toBe(true);
  });

  it("uses the wording without the query when the search has no keyword", async () => {
    _state.q = "";
    await runSearch();
    await settle();
    const text = document.getElementById("results-status").textContent;
    expect(text).toContain("labels.search_result_status_no_query");
  });

  it("uses the _over wording without the query for an estimated count and no keyword", async () => {
    _state.q = "";
    installApiDispatch({ search: makeSearchEnv(SAMPLE_DOCS, { record_count_relation: "GREATER_THAN_OR_EQUAL_TO" }) });
    await runSearch();
    await settle();
    expect(document.getElementById("results-status").textContent).toContain("labels.search_result_status_over_no_query");
  });

  it("uses the _over status key when record_count_relation is not EQUAL_TO", async () => {
    installApiDispatch({ search: makeSearchEnv(SAMPLE_DOCS, { record_count_relation: "GREATER_THAN_OR_EQUAL_TO" }) });
    await runSearch();
    await settle();
    expect(document.getElementById("results-status").textContent).toContain("labels.search_result_status_over");
  });

  it("puts the focus on the count line when the render has dropped it to <body>", async () => {
    // Enter on a pager link or a facet entry: the render removes the element that held the focus.
    const pager = document.createElement("a");
    pager.href = "#";
    document.getElementById("pagination").appendChild(pager);
    pager.focus();
    expect(document.activeElement).toBe(pager);
    await runSearch();
    await settle();
    expect(pager.isConnected).toBe(false);
    expect(document.activeElement).toBe(document.getElementById("results-status"));
  });

  it("puts the focus on the view when there is no count line", async () => {
    document.body.insertAdjacentHTML("beforeend", '<section id="results-view"></section>');
    const pager = document.createElement("a");
    pager.href = "#";
    document.getElementById("pagination").appendChild(pager);
    pager.focus();
    installApiDispatch({ search: makeSearchEnv([]) });
    await runSearch();
    await settle();
    expect(document.activeElement).toBe(document.getElementById("results-view"));
  });

  it("leaves the focus on <body> when the page was opened by its address", async () => {
    // The first Tab must reach the skip link, not the count line the search just rendered.
    expect(document.activeElement).toBe(document.body);
    await runSearch();
    await settle();
    expect(document.activeElement).toBe(document.body);
  });

  it("leaves the focus alone when it is on another element", async () => {
    const box = document.getElementById("query");
    box.focus();
    await runSearch();
    await settle();
    expect(document.activeElement).toBe(box);
  });

  it("dispatches fess:search:after with the envelope", async () => {
    const spy = vi.fn();
    document.addEventListener("fess:search:after", spy);
    await runSearch();
    await settle();
    document.removeEventListener("fess:search:after", spy);
    expect(spy).toHaveBeenCalledTimes(1);
    expect(spy.mock.calls[0][0].detail.query_id).toBe("qid-1");
  });
});

describe("runSearch — zero results", () => {
  beforeEach(() => {
    api.getConfig.mockReturnValue(FULL_CFG);
    installApiDispatch({ search: makeSearchEnv([], { prev_page: false, next_page: false, page_numbers: [] }) });
    mountBody(SEARCH_FIXTURE);
    _state.q = "zzz";
  });

  it("shows the empty state and clears the results list and status", async () => {
    await runSearch();
    await settle();
    expect(document.getElementById("empty-state").classList.contains("d-none")).toBe(false);
    expect(document.getElementById("empty-did-not-match").textContent).toBe("search.did_not_match");
    expect(document.querySelectorAll("#results > li").length).toBe(0);
    expect(document.getElementById("results-status").textContent).toBe("");
  });

  it("lists the popular words in the empty state with a single request", async () => {
    document.body.insertAdjacentHTML("beforeend", '<div id="popular-words" class="d-none"></div>');
    await runSearch();
    await settle();
    expect(document.getElementById("popular-words").querySelectorAll("a[data-spa]").length).toBe(4);
    expect(api.get.mock.calls.filter((c) => c[0] === "/popular-words").length).toBe(1);
  });

  it("hides the facet sidebar, mobile toggle and pagination", async () => {
    await runSearch();
    await settle();
    expect(document.getElementById("facet-body").classList.contains("d-md-block")).toBe(false);
    expect(document.getElementById("facet-toggle-wrap").classList.contains("d-none")).toBe(true);
    expect(document.getElementById("subfooter").classList.contains("d-none")).toBe(true);
    expect(document.getElementById("results-popular-words").classList.contains("d-none")).toBe(true);
  });

  it("does not say 'did not match' for a partial result with no hit; the warning stays", async () => {
    installApiDispatch({ search: makeSearchEnv([], { partial: true, shard_failed: true, prev_page: false, next_page: false, page_numbers: [] }) });
    await runSearch();
    await settle();
    expect(document.getElementById("empty-state").classList.contains("d-none")).toBe(true);
    const warn = document.getElementById("results-warning");
    expect(warn.classList.contains("d-none")).toBe(false);
    expect(warn.textContent).toContain("labels.search_partially_failed");
  });

  it("asks for the popular words only when the empty state is shown", async () => {
    document.body.insertAdjacentHTML("beforeend", '<div id="popular-words" class="d-none"></div>');
    installApiDispatch({ search: makeSearchEnv([], { partial: true, shard_failed: true, prev_page: false, next_page: false, page_numbers: [] }) });
    await runSearch();
    await settle();
    expect(api.get.mock.calls.filter((c) => c[0] === "/popular-words").length).toBe(0);
    installApiDispatch({ search: makeSearchEnv([]) });
    await runSearch();
    await settle();
    expect(api.get.mock.calls.filter((c) => c[0] === "/popular-words").length).toBe(1);
  });

  it("does NOT clear related queries — loadRelated still populates them", async () => {
    await runSearch();
    await settle();
    // The zero-result branch must leave related alone so the async loadRelated wins.
    const rq = document.getElementById("related-queries");
    expect(rq.classList.contains("d-none")).toBe(false);
    expect(rq.textContent).toContain("rq1");
  });
});

describe("runSearch — error handling", () => {
  beforeEach(() => {
    api.getConfig.mockReturnValue(FULL_CFG);
    mountBody(SEARCH_FIXTURE);
    _state.q = "foo";
    api.get.mockResolvedValue({ data: [] });
  });

  const errBox = () => document.getElementById("search-error");

  it("shows the invalid_request message in the visible banner", async () => {
    api.get.mockRejectedValueOnce(Object.assign(new Error("bad query"), { code: "invalid_request" }));
    await runSearch();
    expect(errBox().textContent).toBe("bad query");
    expect(errBox().classList.contains("d-none")).toBe(false);
  });

  it("treats httpStatus 400 as an invalid request", async () => {
    api.get.mockRejectedValueOnce(Object.assign(new Error("http 400"), { httpStatus: 400 }));
    await runSearch();
    expect(errBox().textContent).toBe("http 400");
    expect(errBox().classList.contains("d-none")).toBe(false);
  });

  it.each([400, 413, 414, 431])("shows error.invalid_request when an error page that is not JSON answers %i", async (status) => {
    // api.js gives such a response an empty message: the text must come from the bundle, never "Invalid JSON".
    api.get.mockRejectedValueOnce(Object.assign(new Error(""), { code: "HTTP_ERROR", httpStatus: status }));
    await runSearch();
    expect(errBox().textContent).toBe("error.invalid_request");
    expect(errBox().classList.contains("d-none")).toBe(false);
  });

  // The output of a search that answered, then a request the server refuses (an unknown sort: the address the
  // user followed, or Back to it): nothing of the previous query may stay under the error.
  const renderedSearch = async () => {
    installApiDispatch({ search: makeSearchEnv(SAMPLE_DOCS) });
    await runSearch();
    await settle();
    expect(document.querySelectorAll("#results > li").length).toBe(2);
    expect(document.getElementById("results-status").textContent).not.toBe("");
    expect(document.querySelectorAll("#pagination > li").length).toBeGreaterThan(0);
  };

  it.each([
    ["invalid_request", { code: "invalid_request" }],
    ["HTTP 400", { httpStatus: 400 }],
    ["HTTP 414", { code: "HTTP_ERROR", httpStatus: 414 }],
  ])("takes the previous search off the page when the server refuses the request (%s)", async (_name, props) => {
    await renderedSearch();
    api.get.mockRejectedValueOnce(Object.assign(new Error("The specified sort bogus is unsupported."), props));
    await runSearch();
    expect(errBox().classList.contains("d-none")).toBe(false);
    expect(errBox().textContent).toBe("The specified sort bogus is unsupported.");
    expect(document.querySelectorAll("#results > li").length).toBe(0);
    expect(document.getElementById("results-status").textContent).toBe("");
    expect(document.getElementById("pagination").children.length).toBe(0);
    expect(document.getElementById("subfooter").classList.contains("d-none")).toBe(true);
    expect(document.getElementById("facet-body").children.length).toBe(0);
    expect(document.getElementById("active-chips").children.length).toBe(0);
    expect(document.getElementById("options-bar").children.length).toBe(0);
    expect(document.getElementById("related-queries").classList.contains("d-none")).toBe(true);
  });

  // Every search empties the view before it asks, so no failure brings the previous results back.
  it.each([
    ["error.server", { code: "HTTP_ERROR", httpStatus: 502 }],
    ["error.network", { name: "NetworkError" }],
  ])("leaves no previous results, but the options bar, when the failure is not the request's (%s)", async (message, props) => {
    await renderedSearch();
    api.get.mockRejectedValueOnce(Object.assign(new Error("failed"), props));
    await runSearch();
    expect(errBox().textContent).toBe(message);
    expect(document.querySelectorAll("#results > li").length).toBe(0);
    expect(document.getElementById("options-bar").children.length).toBeGreaterThan(0);
  });

  it("clears the previous results before it writes the refusal into #results-meta when there is no banner", async () => {
    await renderedSearch();
    errBox().remove();
    api.get.mockRejectedValueOnce(Object.assign(new Error("bad sort"), { code: "invalid_request" }));
    await runSearch();
    expect(document.getElementById("results-meta").textContent).toBe("bad sort");
    expect(document.querySelectorAll("#results > li").length).toBe(0);
  });

  it("also takes off the similar-document banner, the partial-result warning and the export menu", async () => {
    mountBody(SEARCH_FIXTURE + '<div id="results-export" class="d-none"><a id="export-csv" href="#"></a><a id="export-json" href="#"></a></div>');
    api.getConfig.mockReturnValue({ ...FULL_CFG, features: { ...FULL_CFG.features, search_export: true } });
    _state.collapseGroup = "hash";
    installApiDispatch({ search: makeSearchEnv(SAMPLE_DOCS, { partial: true, timed_out: true }) });
    await runSearch();
    await settle();
    const banner = document.getElementById("similar-doc-banner");
    const warning = document.getElementById("results-warning");
    const exportMenu = document.getElementById("results-export");
    expect(banner.classList.contains("d-flex")).toBe(true);
    expect(banner.textContent).not.toBe("");
    expect(warning.classList.contains("d-none")).toBe(false);
    expect(exportMenu.classList.contains("d-none")).toBe(false);
    api.get.mockRejectedValueOnce(Object.assign(new Error("bad sort"), { code: "invalid_request" }));
    await runSearch();
    expect(banner.textContent).toBe("");
    expect(banner.classList.contains("d-none")).toBe(true);
    expect(banner.classList.contains("d-flex")).toBe(false);
    expect(warning.classList.contains("d-none")).toBe(true);
    expect(exportMenu.classList.contains("d-none")).toBe(true);
  });

  it("takes the no-match notice off the page when the next request is refused", async () => {
    installApiDispatch({ search: makeSearchEnv([]) });
    await runSearch();
    await settle();
    expect(document.getElementById("empty-state").classList.contains("d-none")).toBe(false);
    api.get.mockRejectedValueOnce(Object.assign(new Error("bad sort"), { code: "invalid_request" }));
    await runSearch();
    expect(document.getElementById("empty-state").classList.contains("d-none")).toBe(true);
  });

  it("shows error.server when a 5xx page that is not JSON answers", async () => {
    api.get.mockRejectedValueOnce(Object.assign(new Error(""), { code: "HTTP_ERROR", httpStatus: 502 }));
    await runSearch();
    expect(errBox().textContent).toBe("error.server");
  });

  it("shows error.network for a NetworkError", async () => {
    api.get.mockRejectedValueOnce(Object.assign(new Error("net"), { name: "NetworkError" }));
    await runSearch();
    expect(errBox().textContent).toBe("error.network");
  });

  it("shows error.auth_required for AUTH_REQUIRED", async () => {
    api.get.mockRejectedValueOnce(Object.assign(new Error("auth"), { code: "AUTH_REQUIRED" }));
    await runSearch();
    expect(errBox().textContent).toBe("error.auth_required");
  });

  // This arm has NO httpStatus fallback in search.js, so the code string is the
  // only thing standing between an authentication failure and a generic
  // "error.server". The server sends V2ErrorCode.AUTH_REQUIRED's wire code
  // "auth_required" (lowercase snake_case) and api.js passes it through verbatim.
  it("shows error.auth_required for the server's lowercase auth_required wire code", async () => {
    api.get.mockRejectedValueOnce(Object.assign(new Error("auth"), { code: "auth_required" }));
    await runSearch();
    expect(errBox().textContent).toBe("error.auth_required");
  });

  it("announces fess:auth:required for auth_required only", async () => {
    let announced = 0;
    const onRequired = () => { announced += 1; };
    document.addEventListener("fess:auth:required", onRequired);
    try {
      api.get.mockRejectedValueOnce(Object.assign(new Error("auth"), { code: "auth_required" }));
      await runSearch();
      api.get.mockRejectedValueOnce(new Error("boom"));
      await runSearch();
    } finally {
      document.removeEventListener("fess:auth:required", onRequired);
    }
    expect(announced).toBe(1);
  });

  it("shows error.server for a generic failure and clears the spinner", async () => {
    api.get.mockRejectedValueOnce(new Error("boom"));
    await runSearch();
    expect(errBox().textContent).toBe("error.server");
    expect(document.getElementById("search-loading").classList.contains("d-none")).toBe(true);
  });

  it("swallows an AbortError without showing the error banner", async () => {
    api.get.mockRejectedValueOnce(Object.assign(new Error("aborted"), { name: "AbortError" }));
    await runSearch();
    expect(errBox().classList.contains("d-none")).toBe(true);
    expect(errBox().textContent).toBe("");
  });

  it("falls back to #results-meta when there is no #search-error element", async () => {
    errBox().remove();
    api.get.mockRejectedValueOnce(new Error("boom"));
    await runSearch();
    expect(document.getElementById("results-meta").textContent).toBe("error.server");
  });
});

describe("runSearch — active filters, chips and current filters", () => {
  beforeEach(() => {
    api.getConfig.mockReturnValue(FULL_CFG);
    installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1" }]) });
    mountBody(SEARCH_FIXTURE);
    _state.q = "foo";
    _state.sort = "last_modified.desc";
    _state.num = 50;
    _state.lang = ["ja"];
    _state.fields = { label: ["lblB"], filetype: ["pdf"] };
    _state.facets = { label: ["lblA"] };
    _state.facetQueries = ["filetype:html"];
  });

  it("renders an active chip per filter (facet, filetype and facet-query)", async () => {
    await runSearch();
    await settle();
    const chips = document.getElementById("active-chips");
    expect(chips.classList.contains("d-none")).toBe(false);
    const text = chips.textContent;
    expect(text).toContain("facet.active_filters:");
    expect(text).toContain("label: lblA");
    expect(text).toContain("label: lblB");
    expect(text).toContain("labels.facet_filetype_title: labels.facet_filetype_pdf");
    // facet-query chip
    expect(text).toContain("labels.facet_filetype_title: labels.facet_filetype_html");
  });

  it("re-runs the search and drops the filter when a chip remove button is clicked", async () => {
    await runSearch();
    await settle();
    const before = searchCalls();
    // First chip is the label:lblA facet; its remove button clears it.
    const removeBtn = document.querySelector("#active-chips .active-chip-remove");
    removeBtn.click();
    await settle();
    const after = searchCalls();
    expect(after).toBe(before + 1);
  });

  it("renders current-filters badges for sort, non-default num, lang and label", async () => {
    await runSearch();
    await settle();
    // sort + non-default num + lang(ja) + label(lblB) → four badges.
    const badges = document.querySelectorAll("#current-filters > li");
    expect(badges.length).toBe(4);
    const text = document.getElementById("current-filters").textContent;
    expect(text).toContain("labels.search_result_sort_last_modified_desc");
    expect(text).toContain("search.num_format");
    expect(text).toContain("labels.lang_ja");
    expect(text).toContain("Label B");
  });

  it("focuses the drawer control when a current-filter badge is clicked", async () => {
    await runSearch();
    await settle();
    const btn = document.querySelector("#current-filters button");
    btn.click(); // sort badge → focuses #sortSearchOption; just assert no throw
    expect(document.activeElement).toBe(document.getElementById("sortSearchOption"));
  });

  it("shows the label name from label_options, not its value, in the badge and options bar", async () => {
    await runSearch();
    await settle();
    const badges = [...document.querySelectorAll("#current-filters > li")].map((li) => li.textContent);
    expect(badges.some((txt) => txt.includes("Label B"))).toBe(true);
    expect(badges.some((txt) => txt.includes("lblB"))).toBe(false);
    const bar = document.getElementById("options-bar").textContent;
    expect(bar).toContain("Label B");
    expect(bar).not.toContain("lblB");
  });

  it("shows a facet-reset link when filters are active", async () => {
    await runSearch();
    await settle();
    const reset = document.querySelector("#facet-body .facet-reset");
    expect(reset).not.toBeNull();
    const before = searchCalls();
    reset.click();
    await settle();
    expect(searchCalls()).toBe(before + 1);
    expect(_state.facets).toEqual({});
    expect(_state.facetQueries).toEqual([]);
  });

  it("marks the active facet entries with the active class", async () => {
    await runSearch();
    await settle();
    const active = document.querySelectorAll("#facet-body li.list-group-item.active");
    expect(active.length).toBeGreaterThanOrEqual(2); // lblA facet + filetype:html query view
  });
});

describe("runSearch — facet and pagination click handlers", () => {
  beforeEach(() => {
    api.getConfig.mockReturnValue(FULL_CFG);
    mountBody(SEARCH_FIXTURE);
    window.scrollTo = () => {};
    _state.q = "foo";
    _state.num = 10;
  });

  it("toggles a facet value and re-runs the search when a facet entry is clicked", async () => {
    installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1" }]) });
    await runSearch();
    await settle();
    const before = searchCalls();
    document.querySelector("#facet-body ul li.list-group-item a").click();
    await settle();
    expect(searchCalls()).toBe(before + 1);
    expect(_state.facets.label).toContain("lblA");
    expect(_state.start).toBe(0);
  });

  it("advances the page offset and re-runs when the next link is clicked", async () => {
    installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1" }], { prev_page: true, next_page: true, page_number: 2 }) });
    _state.start = 10;
    await runSearch();
    await settle();
    const before = searchCalls();
    document.querySelector("#pagination li:last-child a").click();
    await settle();
    expect(searchCalls()).toBe(before + 1);
    expect(_state.start).toBe(20);
  });

  it("pushes the page offset into the URL without re-dispatching the route", async () => {
    setLocation("/search?q=foo&start=10&num=10");
    installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1" }], { prev_page: true, next_page: true, page_number: 2 }) });
    _state.start = 10;
    await runSearch();
    await settle();
    const before = searchCalls();
    const historyLength = history.length;
    document.querySelector("#pagination li:last-child a").click();
    await settle();
    // JSP parity: paging links carry start=, so reload/back/share keep the page.
    expect(location.pathname).toBe("/search");
    expect(new URLSearchParams(location.search).get("start")).toBe("20");
    expect(new URLSearchParams(location.search).get("q")).toBe("foo");
    expect(history.length).toBe(historyLength + 1);
    // One fetch: the URL is pushed directly, not via navigate() -> runFromUrl().
    expect(navigate).not.toHaveBeenCalled();
    expect(searchCalls()).toBe(before + 1);
  });

  it("drops start from the URL when a facet click resets to the first page", async () => {
    setLocation("/search?q=foo&start=20");
    installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1" }]) });
    _state.start = 20;
    await runSearch();
    await settle();
    const historyLength = history.length;
    document.querySelector("#facet-body ul li.list-group-item a").click();
    await settle();
    expect(_state.start).toBe(0);
    expect(location.search).toBe("?q=foo&ex_q=label%3AlblA");
    // Corrected in place: a filter change is not a new page in history.
    expect(history.length).toBe(historyLength);
  });

  it("writes facet selections to the URL as ex_q and drops them again on deselect", async () => {
    setLocation("/search?q=foo");
    installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1" }]) });
    await runSearch();
    await settle();
    [...document.querySelectorAll("#facet-body li.list-group-item a")].find((a) => a.textContent.startsWith("Label B")).click();
    await settle();
    [...document.querySelectorAll("#facet-body li.list-group-item a")].find((a) => a.textContent.startsWith("labels.facet_filetype_html")).click();
    await settle();
    expect(new URLSearchParams(location.search).getAll("ex_q")).toEqual(["label:lblB", "filetype:html"]);
    document.querySelector("#facet-body li.list-group-item.active a").click();
    await settle();
    expect(new URLSearchParams(location.search).getAll("ex_q")).toEqual(["filetype:html"]);
  });

  it("jumps to a specific page when a numbered page link is clicked", async () => {
    installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1" }], { prev_page: true, next_page: true, page_number: 2 }) });
    _state.start = 10;
    await runSearch();
    await settle();
    // Third page number link → start = (3-1)*10 = 20.
    const pageLinks = document.querySelectorAll("#pagination li.page-item:not([aria-label]) a");
    pageLinks[2].click();
    await settle();
    expect(_state.start).toBe(20);
  });

  it("keeps a disabled Previous or Next out of the Tab order and tells a screen reader it is disabled", async () => {
    installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1" }], { prev_page: false, next_page: true }) });
    _state.start = 0;
    await runSearch();
    await settle();
    const prev = document.querySelector("#pagination li:first-child a");
    const next = document.querySelector("#pagination li:last-child a");
    expect(prev.hasAttribute("href")).toBe(false);
    expect(prev.getAttribute("aria-disabled")).toBe("true");
    expect(prev.getAttribute("role")).toBe("link");
    expect(next.getAttribute("href")).toBe("#");
    expect(next.hasAttribute("aria-disabled")).toBe(false);
    expect(next.hasAttribute("role")).toBe(false);
  });

  it("disables Next the same way on the last page", async () => {
    installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1" }], { prev_page: true, next_page: false, page_number: 2 }) });
    _state.start = 10;
    await runSearch();
    await settle();
    const prev = document.querySelector("#pagination li:first-child a");
    const next = document.querySelector("#pagination li:last-child a");
    expect(prev.getAttribute("href")).toBe("#");
    expect(next.hasAttribute("href")).toBe(false);
    expect(next.getAttribute("aria-disabled")).toBe("true");
    expect(next.getAttribute("role")).toBe("link");
  });

  it("does nothing when the disabled prev link is clicked", async () => {
    installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1" }], { prev_page: false, next_page: true }) });
    _state.start = 0;
    await runSearch();
    await settle();
    const before = searchCalls();
    document.querySelector("#pagination li:first-child a").click();
    await settle();
    expect(searchCalls()).toBe(before);
  });
});

describe("runSearch — carrying the /search offset through paging", () => {
  const DOCS = [{ doc_id: "d1", title: "T", url: "https://e.com/1" }];
  const pagedEnv = (extra = {}) => makeSearchEnv(DOCS, { prev_page: true, next_page: true, page_number: 2, ...extra });
  /** The params object of the n-th (0-based) /search request. */
  const searchParams = (n) => api.get.mock.calls.filter((c) => c[0] === "/search")[n][1];
  const urlParams = () => new URLSearchParams(location.search);

  beforeEach(() => {
    api.getConfig.mockReturnValue(FULL_CFG);
    mountBody(SEARCH_FIXTURE);
    window.scrollTo = () => {};
    _state.q = "foo";
    _state.num = 10;
  });

  it("starts at 0 and takes the offset of every response, 0 when missing or invalid", async () => {
    expect(_state.offset).toBe(0);
    for (const [value, expected] of [[90, 90], ["120", 120], [0, 0], [-5, 0], [1.5, 0], ["abc", 0], [null, 0], [undefined, 0]]) {
      installApiDispatch({ search: makeSearchEnv(DOCS, { offset: value }) });
      _state.offset = 7;
      await runSearch();
      await settle();
      expect(_state.offset, String(value)).toBe(expected);
    }
  });

  it("never sends offset on the first page, even when a previous offset is held", async () => {
    installApiDispatch({ search: pagedEnv({ offset: 90 }) });
    _state.start = 0;
    _state.offset = 90;
    await runSearch();
    await settle();
    expect("offset" in searchParams(0)).toBe(false);
    expect(urlParams().has("offset")).toBe(false);
  });

  it("sends offset only when start > 0 and the offset is positive", async () => {
    installApiDispatch({ search: pagedEnv({ offset: 0 }) });
    _state.start = 100;
    _state.offset = 0;
    await runSearch();
    await settle();
    expect("offset" in searchParams(0)).toBe(false);

    api.get.mockClear();
    installApiDispatch({ search: pagedEnv({ offset: 90 }) });
    _state.start = 100;
    _state.offset = 90;
    await runSearch();
    await settle();
    expect(searchParams(0).offset).toBe(90);
    expect(searchParams(0).start).toBe(100);
  });

  it("echoes the previous response's offset on the next and previous page, and keeps it in the URL", async () => {
    setLocation("/search?q=foo");
    installApiDispatch({ search: pagedEnv({ offset: 90 }) });
    _state.start = 0;
    await runSearch();
    await settle();
    expect(_state.offset).toBe(90);

    // Next page (start 10): request and address bar both carry offset=90.
    document.querySelector("#pagination li:last-child a").click();
    await settle();
    expect(_state.start).toBe(10);
    expect(searchParams(1).offset).toBe(90);
    expect(urlParams().get("start")).toBe("10");
    expect(urlParams().get("offset")).toBe("90");

    // Numbered page 3 (start 20) and Previous (start 10) keep carrying it.
    document.querySelectorAll("#pagination li.page-item:not([aria-label]) a")[2].click();
    await settle();
    expect(searchParams(2).start).toBe(20);
    expect(searchParams(2).offset).toBe(90);
    document.querySelector("#pagination li:first-child a").click();
    await settle();
    expect(searchParams(3).start).toBe(10);
    expect(searchParams(3).offset).toBe(90);
    expect(urlParams().get("offset")).toBe("90");

    // First page: neither the request nor the URL carry it.
    document.querySelectorAll("#pagination li.page-item:not([aria-label]) a")[0].click();
    await settle();
    expect(searchParams(4).start).toBe(0);
    expect("offset" in searchParams(4)).toBe(false);
    expect(urlParams().has("offset")).toBe(false);
    expect(urlParams().has("start")).toBe(false);
  });

  it("resets the offset as soon as paging returns to the first page, before the response arrives", async () => {
    installApiDispatch({ search: pagedEnv({ offset: 90 }) });
    _state.start = 10;
    await runSearch();
    await settle();
    expect(_state.offset).toBe(90);
    api.get.mockImplementation(async (path) => { if (path === "/search") throw new Error("down"); return {}; });
    document.querySelectorAll("#pagination li.page-item:not([aria-label]) a")[0].click();
    await settle();
    expect(_state.start).toBe(0);
    expect(_state.offset).toBe(0);
  });

  it("follows a response that returns a different offset than the URL held", async () => {
    setLocation("/search?q=foo&start=100&offset=90");
    installApiDispatch({ search: pagedEnv({ offset: 40 }) });
    runFromUrl();
    await settle();
    expect(searchParams(0).offset).toBe(90);
    expect(_state.offset).toBe(40);
    expect(urlParams().get("offset")).toBe("40");
  });

  it("leaves another view's URL alone when the response lands after the user navigated away", async () => {
    setLocation("/search?q=foo&start=100&offset=90");
    let release;
    api.get.mockImplementation((path) => (path === "/search"
      ? new Promise((resolve) => { release = () => resolve(pagedEnv({ offset: 40 })); })
      : Promise.resolve({})));
    _state.start = 100;
    _state.offset = 90;
    const pending = runSearch();
    // Leaving the results view goes through showView(), which ends the search in flight.
    setLocation("/chat?x=1");
    cancelSearch();
    release();
    await pending;
    await settle();
    expect(location.pathname).toBe("/chat");
    expect(location.search).toBe("?x=1");
  });

  it("drops the offset from the URL when the latest response has none", async () => {
    setLocation("/search?q=foo&start=100&offset=90");
    installApiDispatch({ search: pagedEnv() });
    runFromUrl();
    await settle();
    expect(_state.offset).toBe(0);
    expect(urlParams().get("start")).toBe("100");
    expect(urlParams().has("offset")).toBe(false);
  });

  it("resets the offset with the page when a facet click returns to the first page", async () => {
    setLocation("/search?q=foo&start=100&offset=90");
    installApiDispatch({ search: pagedEnv({ offset: 90 }) });
    _state.start = 100;
    _state.offset = 90;
    await runSearch();
    await settle();
    expect(urlParams().get("offset")).toBe("90");
    // The follow-up search is a first-page one: it must not echo the stale offset.
    installApiDispatch({ search: makeSearchEnv(DOCS) });
    document.querySelector("#facet-body ul li.list-group-item a").click();
    await settle();
    expect(_state.start).toBe(0);
    expect(_state.offset).toBe(0);
    expect("offset" in searchParams(1)).toBe(false);
    expect(urlParams().has("offset")).toBe(false);
    expect(urlParams().has("start")).toBe(false);
  });

  it("clearSearchState resets the offset", () => {
    _state.offset = 90;
    clearSearchState();
    expect(_state.offset).toBe(0);
  });

  describe("runFromUrl", () => {
    it("reads offset back with start", async () => {
      installApiDispatch({ search: pagedEnv({ offset: 90 }) });
      setLocation("/search?q=foo&start=100&offset=90");
      runFromUrl();
      await settle();
      expect(searchParams(0).start).toBe(100);
      expect(searchParams(0).offset).toBe(90);
    });

    it("treats a missing or invalid offset as 0", async () => {
      installApiDispatch({ search: pagedEnv() });
      for (const bad of ["", "&offset=abc", "&offset=-3", "&offset=1.5", "&offset="]) {
        api.get.mockClear();
        setLocation("/search?q=foo&start=100" + bad);
        runFromUrl();
        await settle();
        expect("offset" in searchParams(0), bad).toBe(false);
      }
    });

    it("does not send an offset that arrived without start", async () => {
      installApiDispatch({ search: makeSearchEnv(DOCS) });
      setLocation("/search?q=foo&offset=90");
      runFromUrl();
      await settle();
      expect("offset" in searchParams(0)).toBe(false);
      expect(urlParams().has("offset")).toBe(false);
    });
  });
});

describe("runSearch — favorites and similar docs", () => {
  // /api/v2 can only add a favorite (POST /documents/{id}/favorite answers a repeat as an
  // idempotent success; there is no DELETE), so a favorited star is a state, not a toggle.
  const favoriteDocs = [
    { doc_id: "d1", title: "T1", url: "https://e.com/1", favorite_count: 2 },
    { doc_id: "d2", title: "T2", url: "https://e.com/2", favorite_count: 0 },
  ];
  const favoriteBtn = (docId) => document.querySelector('li[data-doc-id="' + docId + '"] .favorite-btn');
  const favoritePosts = () => api.post.mock.calls.filter((c) => c[0].includes("/favorite"));

  async function searchWithFavorites(favorites) {
    api.getConfig.mockReturnValue({ ...FULL_CFG, features: { ...FULL_CFG.features, user_favorite: true } });
    api.isAuthenticated.mockReturnValue(true);
    installApiDispatch({ search: makeSearchEnv(favoriteDocs), favorites });
    mountBody(SEARCH_FIXTURE);
    _state.q = "foo";
    await runSearch();
    await settle();
  }

  it("offers to add a star that is not a favorite yet", async () => {
    await searchWithFavorites(["d1"]);
    const btn = favoriteBtn("d2");
    expect(btn.getAttribute("aria-pressed")).toBe("false");
    expect(btn.getAttribute("aria-label")).toBe("result.favorite_add");
    expect(btn.hasAttribute("aria-disabled")).toBe(false);
    expect(btn.querySelector("i").className).toBe("far fa-star");
  });

  it("shows a star the user already favorited as added and sends nothing when it is clicked", async () => {
    await searchWithFavorites(["d1"]);
    const btn = favoriteBtn("d1");
    // syncFavorites flipped it to favorited (solid star + pressed), and it no longer offers
    // to remove what the API cannot remove.
    expect(btn.getAttribute("aria-pressed")).toBe("true");
    expect(btn.getAttribute("aria-label")).toBe("result.favorite_added");
    expect(btn.getAttribute("aria-disabled")).toBe("true");
    expect(btn.querySelector("i").className).toBe("fas fa-star");
    expect(btn.querySelector(".favorite-count").textContent).toBe("2");
    btn.click();
    await settle();
    expect(favoritePosts()).toHaveLength(0);
    expect(btn.getAttribute("aria-pressed")).toBe("true");
    expect(btn.getAttribute("aria-label")).toBe("result.favorite_added");
    // The other row is not affected.
    expect(favoriteBtn("d2").getAttribute("aria-pressed")).toBe("false");
  });

  it("adds a favorite once: the click posts with the query id, then the star stays added", async () => {
    await searchWithFavorites([]);
    api.post.mockResolvedValue({ favorite: true, count: 1 });
    const btn = favoriteBtn("d2");
    btn.click();
    await settle();
    expect(favoritePosts()).toHaveLength(1);
    expect(favoritePosts()[0][0]).toContain("/documents/d2/favorite");
    expect(favoritePosts()[0][1]).toMatchObject({ query_id: "qid-1" });
    expect(btn.getAttribute("aria-pressed")).toBe("true");
    expect(btn.getAttribute("aria-label")).toBe("result.favorite_added");
    expect(btn.getAttribute("aria-disabled")).toBe("true");
    expect(btn.querySelector("i").className).toBe("fas fa-star");
    expect(btn.querySelector(".favorite-count").textContent).toBe("1");
    // A second click neither posts again nor changes the state.
    btn.click();
    await settle();
    expect(favoritePosts()).toHaveLength(1);
    expect(btn.getAttribute("aria-pressed")).toBe("true");
    expect(btn.getAttribute("aria-label")).toBe("result.favorite_added");
  });

  it("says under the star that a favorite is not accepted during a rebuild, once, until it is added", async () => {
    await searchWithFavorites([]);
    const refusal = { name: "ApiError", code: "service_unavailable", httpStatus: 503, details: { reason: "rebuild_in_progress" } };
    api.post.mockRejectedValueOnce(refusal).mockRejectedValueOnce(refusal).mockResolvedValueOnce({ favorite: true, count: 1 });
    const modalShow = vi.fn();
    window.bootstrap = { Modal: { getOrCreateInstance: vi.fn(() => ({ show: modalShow })) } };
    const btn = favoriteBtn("d2");
    const notes = () => [...document.querySelectorAll('li[data-doc-id="d2"] .favorite-error')];

    btn.click();
    await settle();
    expect(notes()).toHaveLength(1);
    expect(notes()[0].textContent).toBe("error.rebuild_in_progress");
    expect(notes()[0].getAttribute("role")).toBe("alert");
    // Under the row of the star, not inside it: the row is hidden on phones until "more".
    expect(btn.parentElement.nextElementSibling).toBe(notes()[0]);
    expect(btn.getAttribute("aria-pressed")).toBe("false");
    expect(btn.hasAttribute("aria-disabled")).toBe(false);
    expect(document.querySelectorAll('li[data-doc-id="d1"] .favorite-error')).toHaveLength(0);

    btn.click();
    await settle();
    expect(notes()).toHaveLength(1);

    btn.click();
    await settle();
    expect(notes()).toHaveLength(0);
    expect(btn.getAttribute("aria-pressed")).toBe("true");
    expect(modalShow).not.toHaveBeenCalled();
    delete window.bootstrap;
  });

  it.each([
    ["the session has expired", { name: "ApiError", code: "auth_required", httpStatus: 401 }],
    ["the server fails", { name: "ApiError", code: "internal_error", httpStatus: 500 }],
  ])("takes the rebuild line away when a later add fails because %s", async (_why, error) => {
    await searchWithFavorites([]);
    const refusal = { name: "ApiError", code: "service_unavailable", httpStatus: 503, details: { reason: "rebuild_in_progress" } };
    api.post.mockRejectedValueOnce(refusal).mockRejectedValueOnce(error);
    window.bootstrap = { Modal: { getOrCreateInstance: vi.fn(() => ({ show: vi.fn() })) } };
    const btn = favoriteBtn("d2");

    btn.click();
    await settle();
    expect(document.querySelectorAll("#results .favorite-error")).toHaveLength(1);

    btn.click();
    await settle();
    expect(document.querySelectorAll("#results .favorite-error")).toHaveLength(0);
    expect(btn.getAttribute("aria-pressed")).toBe("false");
    delete window.bootstrap;
  });

  it("keeps offering to add when the server did not add the favorite", async () => {
    await searchWithFavorites([]);
    api.post.mockResolvedValue({ favorite: false, count: 0 });
    const btn = favoriteBtn("d2");
    btn.click();
    await settle();
    expect(favoritePosts()).toHaveLength(1);
    expect(btn.getAttribute("aria-pressed")).toBe("false");
    expect(btn.getAttribute("aria-label")).toBe("result.favorite_add");
    expect(btn.hasAttribute("aria-disabled")).toBe(false);
  });

  it("shows the similar-doc banner when state.collapseGroup is set and clears it on close", async () => {
    api.getConfig.mockReturnValue(FULL_CFG);
    installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1" }]) });
    mountBody(SEARCH_FIXTURE);
    _state.q = "foo";
    _state.collapseGroup = "hash-1";
    await runSearch();
    await settle();
    const banner = document.getElementById("similar-doc-banner");
    expect(banner.classList.contains("d-flex")).toBe(true);
    expect(banner.textContent).toContain("labels.similar_doc_result_status");
    const before = searchCalls();
    banner.querySelector("button.btn-close").click();
    await settle();
    expect(_state.collapseGroup).toBe("");
    expect(searchCalls()).toBe(before + 1);
  });

  it("words the banner by what the results are collapsed by", async () => {
    for (const [type, key] of [["host", "labels.same_host_result_status"], ["minhash", "labels.similar_doc_result_status"]]) {
      api.getConfig.mockReturnValue({ ...FULL_CFG, features: { ...FULL_CFG.features, collapse_type: type } });
      installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1" }]) });
      mountBody(SEARCH_FIXTURE);
      _state.q = "foo";
      _state.collapseGroup = "example.com";
      await runSearch();
      await settle();
      expect(document.getElementById("similar-doc-banner").textContent).toContain(key);
    }
  });

  it("keeps the listed collapse group in the address bar, one history entry for opening and closing it", async () => {
    setLocation("/search?q=foo");
    api.getConfig.mockReturnValue(FULL_CFG);
    installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1", collapsed_docs_count: 3, collapsed_docs_group: "example.com" }]) });
    mountBody(SEARCH_FIXTURE);
    _state.q = "foo";
    await runSearch();
    await settle();
    const historyLength = history.length;
    document.querySelector("#result0 a.similar").click();
    await settle();
    expect(new URLSearchParams(location.search).get("collapse_group")).toBe("example.com");
    expect(history.length).toBe(historyLength + 1);

    document.querySelector("#similar-doc-banner button.btn-close").click();
    await settle();
    expect(new URLSearchParams(location.search).get("collapse_group")).toBeNull();
    expect(new URLSearchParams(location.search).get("q")).toBe("foo");
    expect(history.length).toBe(historyLength + 2);
  });

  it("renders a similar link that starts a similarity search on click", async () => {
    api.getConfig.mockReturnValue(FULL_CFG);
    installApiDispatch({ search: makeSearchEnv([{ doc_id: "d1", title: "T", url: "https://e.com/1", collapsed_docs_count: 3, collapsed_docs_group: "h1" }]) });
    mountBody(SEARCH_FIXTURE);
    _state.q = "foo";
    await runSearch();
    await settle();
    const link = document.querySelector("#result0 a.similar");
    expect(link).not.toBeNull();
    const before = searchCalls();
    link.click();
    await settle();
    expect(_state.collapseGroup).toBe("h1");
    expect(searchCalls()).toBe(before + 1);
  });
});

// ─── A search in flight: the previous search's page and answers that arrive late ──────────────
// The results view is kept in the DOM while the user is elsewhere, so a search started later has to
// empty it itself, before the first await. Every test here holds /search (or an auxiliary request)
// on a promise it controls and looks at the page BEFORE the answer, not only after it: a check made
// after a normal response cannot tell a page that was emptied from one that was simply repainted.

const LIFECYCLE_FIXTURE = '<section id="results-view">' + SEARCH_FIXTURE
  + '<div id="results-export" class="d-none"><a id="export-csv" href="#"></a><a id="export-json" href="#"></a></div>'
  + '<div id="popular-words"></div><div id="facetOffcanvas" class="offcanvas show"></div><div id="login-modal"></div>'
  + "</section>";

const LIFECYCLE_CFG = { ...FULL_CFG, features: { ...FULL_CFG.features, search_export: true, user_favorite: true } };

const byId = (id) => document.getElementById(id);
const resultTitles = () => [...document.querySelectorAll("#results h3 a")].map((a) => a.textContent);
const docsNamed = (...names) => names.map((n) => ({ doc_id: n, title: "Doc " + n, url: "https://ex.com/" + n, favorite_count: 0 }));

/**
 * api.get that answers every path as installApiDispatch does, except `heldPaths`: those wait until
 * the test answers or fails them. The held request ignores its AbortSignal, like a response that was
 * already on its way when the search was superseded. n is the order in which the path was requested.
 */
function holdRequests(heldPaths, overrides = {}) {
  installApiDispatch(overrides);
  const normalAnswer = api.get.getMockImplementation();
  const held = {};
  api.get.mockImplementation((path, params, opts) => {
    if (!heldPaths.includes(path)) return normalAnswer(path, params, opts);
    return new Promise((resolve, reject) => {
      (held[path] ||= []).push({ resolve, reject, normal: () => normalAnswer(path, params, opts) });
    });
  });
  return {
    count: (path) => (held[path] || []).length,
    answer: async (path, n = 0, value) => {
      const request = held[path][n];
      request.resolve(value === undefined ? await request.normal() : value);
      await settle();
    },
    fail: async (path, error, n = 0) => {
      held[path][n].reject(error);
      await settle();
    },
  };
}

/** Leave the page showing a finished search that has something in every place a search fills. */
async function showPreviousSearch() {
  _state.q = "old";
  _state.facetQueries = ["filetype:html"];
  _state.collapseGroup = "g1";
  // A sort makes renderCurrentFilters() build a badge; without one #current-filters is empty to begin with.
  _state.sort = "last_modified.desc";
  installApiDispatch({ search: makeSearchEnv(docsNamed("old1", "old2"), { partial: true, shard_failed: true }) });
  await runSearch();
  await settle();
  // The page really shows the old search; otherwise "nothing is shown" below would prove nothing.
  expect(resultTitles()).toEqual(["Doc old1", "Doc old2"]);
  expect(byId("results-status").textContent).not.toBe("");
  // #results-meta is deliberately empty after a successful search (it only carries a failure message
  // for themes without #search-error), so it cannot be a "something was shown" precondition.
  expect(byId("current-filters").childNodes.length).toBeGreaterThan(0);
  expect(byId("options-bar").childNodes.length).toBeGreaterThan(0);
  expect(byId("pagination").children.length).toBeGreaterThan(0);
  expect(byId("facet-body").querySelectorAll("ul.list-group").length).toBeGreaterThan(0);
  expect(byId("facet-body-mobile").querySelectorAll("ul.list-group").length).toBeGreaterThan(0);
  expect(byId("active-chips").children.length).toBeGreaterThan(0);
  expect(byId("results-warning").classList.contains("d-none")).toBe(false);
  expect(byId("similar-doc-banner").classList.contains("d-flex")).toBe(true);
  expect(byId("related-queries").textContent).toContain("rq1");
  expect(byId("results-export").classList.contains("d-none")).toBe(false);
  expect(byId("results-popular-words").classList.contains("d-none")).toBe(false);
  expect(byId("queryId").value).toBe("qid-1");
}

/** The state the page must be in from the moment a search starts until its answer arrives. */
function expectNothingOfAnEarlierSearch({ loading }) {
  for (const id of ["results", "pagination", "facet-body", "facet-body-mobile", "active-chips", "current-filters",
    "related-queries", "related-content", "results-popular-words", "popular-words", "similar-doc-banner"]) {
    expect(byId(id).childNodes.length, id + " has no content").toBe(0);
  }
  for (const id of ["results-status", "results-meta", "results-warning", "search-error"]) {
    expect(byId(id).textContent, id + " has no text").toBe("");
  }
  for (const id of ["subfooter", "facet-toggle-wrap", "active-chips", "current-filters", "related-queries", "related-content",
    "results-popular-words", "similar-doc-banner", "empty-state", "results-warning", "search-error", "results-export"]) {
    expect(byId(id).classList.contains("d-none"), id + " is hidden").toBe(true);
  }
  expect(byId("similar-doc-banner").classList.contains("d-flex")).toBe(false);
  expect(byId("facet-body").classList.contains("d-md-block")).toBe(false);
  expect(byId("queryId").value).toBe("");
  expect(byId("rt").value).toBe("");
  expect(byId("search-loading").classList.contains("d-none"), "the spinner is " + (loading ? "shown" : "hidden")).toBe(!loading);
}

/**
 * Give the inputs the values the user left them with, then (after the search starts) check that
 * starting a search emptied the results and nothing else: the conditions, the inputs and the URL
 * stay, and the options bar is already drawn for the search that is starting.
 */
function setInputsOfTheSearchInProgress() {
  byId("query").value = "old";
  byId("numSearchOption").innerHTML = '<option value="10">10</option><option value="50">50</option>';
  byId("numSearchOption").value = "50";
}

function expectConditionsOfTheSearchKept() {
  expect(byId("query").value).toBe("old");
  expect(byId("numSearchOption").value).toBe("50");
  const params = new URLSearchParams(location.search);
  expect(params.get("q")).toBe("new");
  expect(params.get("collapse_group")).toBe("g1");
  expect(params.getAll("ex_q")).toContain("filetype:html");
  // Only that the bar was not emptied; the reset repaints it from the current state, but a leftover
  // of the earlier search would pass this check too.
  expect(byId("options-bar").childNodes.length, "the options bar is not emptied").toBeGreaterThan(0);
}

/**
 * A stand-in for Bootstrap's Offcanvas on #facetOffcanvas: hide() takes the "show" and "showing"
 * classes off, as the real one does when its transition ends. show() is a spy so a test can tell the
 * panel was reopened.
 */
function installOffcanvasMock() {
  const panel = {
    hide: vi.fn(() => byId("facetOffcanvas")?.classList.remove("show", "showing")),
    show: vi.fn(() => byId("facetOffcanvas")?.classList.add("show")),
  };
  window.bootstrap = { Offcanvas: { getOrCreateInstance: vi.fn(() => panel) } };
  return panel;
}

describe("runSearch — a search in flight shows nothing of an earlier one", () => {
  beforeEach(() => {
    api.getConfig.mockReturnValue(LIFECYCLE_CFG);
    mountBody(LIFECYCLE_FIXTURE);
    window.scrollTo = () => {};
    setLocation("/search?q=new");
  });
  afterEach(() => {
    delete window.bootstrap;
    // The favorite test below replaces api.post; give later tests the usual no-op answer back.
    api.post.mockImplementation(async () => ({}));
  });

  it("T-02: the first search shows only the spinner until its answer, then its own results", async () => {
    const api2 = holdRequests(["/search"]);
    _state.q = "new";
    const search = runSearch();
    expectNothingOfAnEarlierSearch({ loading: true });
    await api2.answer("/search", 0, makeSearchEnv(docsNamed("new1")));
    await search;
    await settle();
    expect(resultTitles()).toEqual(["Doc new1"]);
    expect(byId("search-loading").classList.contains("d-none")).toBe(true);
  });

  it("T-01/T-02: a new search from the results page replaces the earlier one at once and shows only the new answer", async () => {
    await showPreviousSearch();
    const api2 = holdRequests(["/search"]);
    _state.q = "new";
    _state.collapseGroup = "";
    _state.facetQueries = [];
    const search = runSearch();
    expectNothingOfAnEarlierSearch({ loading: true });
    // Still nothing while the request is outstanding, however long it takes.
    await settle();
    expectNothingOfAnEarlierSearch({ loading: true });

    await api2.answer("/search", 0, makeSearchEnv(docsNamed("new1", "new2", "new3")));
    await search;
    await settle();
    expect(resultTitles()).toEqual(["Doc new1", "Doc new2", "Doc new3"]);
    expect(byId("results-warning").classList.contains("d-none")).toBe(true);
    expect(byId("similar-doc-banner").classList.contains("d-none")).toBe(true);
    expect(byId("search-loading").classList.contains("d-none")).toBe(true);
  });

  it("T-02: the same search run again also starts from an empty page", async () => {
    await showPreviousSearch();
    const api2 = holdRequests(["/search"]);
    const search = runSearch();
    expectNothingOfAnEarlierSearch({ loading: true });
    await api2.answer("/search", 0, makeSearchEnv(docsNamed("old1")));
    await search;
    await settle();
    expect(resultTitles()).toEqual(["Doc old1"]);
  });

  it("T-02: paging empties the page until the next page arrives, and keeps the search conditions", async () => {
    await showPreviousSearch();
    setInputsOfTheSearchInProgress();
    const api2 = holdRequests(["/search"]);
    document.querySelector("#pagination li:last-child a").click();
    expectNothingOfAnEarlierSearch({ loading: true });
    expect(_state.q).toBe("old");
    expect(_state.start).toBe(10);
    expect(_state.sort).toBe("last_modified.desc");
    expect(new URLSearchParams(location.search).get("start")).toBe("10");
    expectConditionsOfTheSearchKept();
    await api2.answer("/search", 0, makeSearchEnv(docsNamed("page2"), { prev_page: true, page_number: 2 }));
    await settle();
    expect(resultTitles()).toEqual(["Doc page2"]);
    expect(document.querySelector("#pagination li.active").textContent).toBe("2");
  });

  it.each([
    ["the desktop facet", "#facet-body ul li.list-group-item a"],
    ["a clone of it in the mobile panel", "#facet-body-mobile ul li.list-group-item a"],
  ])("T-02/T-11: choosing %s empties the page and closes the mobile panel at once; the panel stays closed when the narrowed results arrive", async (_name, selector) => {
    await showPreviousSearch();
    const panel = installOffcanvasMock();
    const api2 = holdRequests(["/search"]);
    setInputsOfTheSearchInProgress();
    document.querySelector(selector).click();
    expectNothingOfAnEarlierSearch({ loading: true });
    expect(_state.facets.label).toContain("lblA");
    expect(_state.sort).toBe("last_modified.desc");
    expectConditionsOfTheSearchKept();
    // The panel and its backdrop would hide the spinner and a failure message, so it is closed at the start.
    // What the search is responsible for is the single hide() call and never calling show(); the classes
    // are only a supplementary check, because the mock removes them at once while Bootstrap does so
    // when its transition ends (about 0.3 s later).
    expect(panel.hide).toHaveBeenCalledTimes(1);
    expect(panel.show).not.toHaveBeenCalled();
    expect(byId("facetOffcanvas").classList.contains("show")).toBe(false);
    await api2.answer("/search", 0, makeSearchEnv(docsNamed("narrow1")));
    await settle();
    expect(resultTitles()).toEqual(["Doc narrow1"]);
    expect(byId("facet-body-mobile").querySelectorAll("ul.list-group").length).toBeGreaterThan(0);
    expect(panel.hide).toHaveBeenCalledTimes(1);
    expect(panel.show).not.toHaveBeenCalled();
    expect(byId("facetOffcanvas").classList.contains("show")).toBe(false);
  });

  it("T-02: removing a filter chip empties the page until the widened results arrive", async () => {
    await showPreviousSearch();
    const api2 = holdRequests(["/search"]);
    byId("active-chips").querySelector("button").click();
    expectNothingOfAnEarlierSearch({ loading: true });
    await api2.answer("/search", 0, makeSearchEnv(docsNamed("wide1")));
    await settle();
    expect(resultTitles()).toEqual(["Doc wide1"]);
  });

  it("T-11: while the search is outstanding there is nothing of the earlier search to click", async () => {
    await showPreviousSearch();
    holdRequests(["/search"]);
    runSearch();
    for (const selector of ["#results a, #results button", "#pagination a", "#facet-body a", "#facet-body-mobile a",
      "#active-chips button", "#current-filters button", "#related-queries a", "#empty-state a"]) {
      expect(document.querySelectorAll(selector).length, selector).toBe(0);
    }
    expect(byId("results-export").classList.contains("d-none")).toBe(true);
  });

  it("T-11: once the answer is in, paging, facets and favorites work as before", async () => {
    api.isAuthenticated.mockReturnValue(true);
    const api2 = holdRequests(["/search"]);
    _state.q = "foo";
    const search = runSearch();
    await api2.answer("/search", 0, makeSearchEnv(docsNamed("d1", "d2")));
    await search;
    await settle();
    expect(resultTitles()).toEqual(["Doc d1", "Doc d2"]);

    api.post.mockResolvedValue({ favorite: true, count: 1 });
    document.querySelector('li[data-doc-id="d2"] .favorite-btn').click();
    await settle();
    expect(document.querySelector('li[data-doc-id="d2"] .favorite-btn').getAttribute("aria-pressed")).toBe("true");

    installApiDispatch({ search: makeSearchEnv(docsNamed("d1", "d2")) });
    const before = searchCalls();
    document.querySelector("#pagination li:last-child a").click();
    await settle();
    expect(searchCalls()).toBe(before + 1);
    expect(_state.start).toBe(10);
    document.querySelector("#facet-body ul li.list-group-item a").click();
    await settle();
    expect(searchCalls()).toBe(before + 2);
    expect(_state.facets.label).toContain("lblA");
  });
});

describe("runSearch — the mobile facet panel when a search starts", () => {
  beforeEach(() => {
    api.getConfig.mockReturnValue(LIFECYCLE_CFG);
    mountBody(LIFECYCLE_FIXTURE);
    window.scrollTo = () => {};
    setLocation("/search?q=new");
    _state.q = "new";
  });
  afterEach(() => {
    delete window.bootstrap;
  });

  it("T-02: a search started while the panel is open closes it before the first await, and its spinner is not behind the panel", async () => {
    const panel = installOffcanvasMock();
    expect(byId("facetOffcanvas").classList.contains("show")).toBe(true);
    const api2 = holdRequests(["/search"]);
    const search = runSearch();
    expect(window.bootstrap.Offcanvas.getOrCreateInstance).toHaveBeenCalledWith(byId("facetOffcanvas"));
    // The responsibility under test: one hide() call, and never show(). The class check below is
    // supplementary: the mock drops "show" at once, real Bootstrap does it after its transition.
    expect(panel.hide).toHaveBeenCalledTimes(1);
    expect(byId("facetOffcanvas").classList.contains("show")).toBe(false);
    expect(byId("search-loading").classList.contains("d-none")).toBe(false);
    await api2.answer("/search", 0, makeSearchEnv(docsNamed("new1")));
    await search;
    await settle();
    expect(panel.hide).toHaveBeenCalledTimes(1);
    expect(panel.show).not.toHaveBeenCalled();
  });

  describe("T-02: a panel still sliding in (class \"showing\", not yet \"show\")", () => {
    /** Bootstrap adds "showing" when the open button is pressed and swaps it for "show" (and fires "shown") about 0.3 s later. */
    function slideIn() {
      const panel = installOffcanvasMock();
      byId("facetOffcanvas").classList.remove("show");
      byId("facetOffcanvas").classList.add("showing");
      return panel;
    }
    /** The end of the slide-in, as Bootstrap does it. */
    function endSlideIn() {
      byId("facetOffcanvas").classList.remove("showing");
      byId("facetOffcanvas").classList.add("show");
      byId("facetOffcanvas").dispatchEvent(new Event("shown.bs.offcanvas"));
    }

    it("is not hidden while it slides in (Bootstrap's focus trap is switched on only when the slide ends) but when it has", async () => {
      const panel = slideIn();
      const api2 = holdRequests(["/search"]);
      const search = runSearch();
      expect(panel.hide, "hide() before the slide ends would leave the focus trap on").not.toHaveBeenCalled();
      endSlideIn();
      expect(panel.hide).toHaveBeenCalledTimes(1);
      expect(byId("facetOffcanvas").classList.contains("show")).toBe(false);
      await api2.answer("/search", 0, makeSearchEnv(docsNamed("new1")));
      await search;
      await settle();
      expect(panel.hide).toHaveBeenCalledTimes(1);
      expect(panel.show).not.toHaveBeenCalled();
    });

    it("waits once however many searches start meanwhile, and does not close the panel a second time", async () => {
      const panel = slideIn();
      const api2 = holdRequests(["/search"]);
      const first = runSearch();
      const second = runSearch();
      const third = runSearch();
      expect(panel.hide).not.toHaveBeenCalled();
      endSlideIn();
      expect(panel.hide).toHaveBeenCalledTimes(1);
      await api2.answer("/search", 0, makeSearchEnv(docsNamed("new1")));
      await api2.answer("/search", 1, makeSearchEnv(docsNamed("new2")));
      await api2.answer("/search", 2, makeSearchEnv(docsNamed("new3")));
      await Promise.all([first, second, third]);
      await settle();
      expect(panel.hide).toHaveBeenCalledTimes(1);
    });

    it("a panel that was opened again after the wait ended is closed by the next search as usual", async () => {
      const panel = slideIn();
      installApiDispatch({ search: makeSearchEnv(docsNamed("new1")) });
      await runSearch();
      endSlideIn();
      expect(panel.hide).toHaveBeenCalledTimes(1);
      byId("facetOffcanvas").classList.add("show");
      await runSearch();
      expect(panel.hide).toHaveBeenCalledTimes(2);
    });

    it("a panel that is already open (class \"show\") is closed at once, with no wait", async () => {
      const panel = installOffcanvasMock();
      installApiDispatch({ search: makeSearchEnv(docsNamed("new1")) });
      const search = runSearch();
      expect(panel.hide).toHaveBeenCalledTimes(1);
      await search;
    });
  });

  describe("T-07: leaving the results view with the mobile panel open", () => {
    it("closes the panel, so its backdrop and scroll lock do not stay on the page the user went to", async () => {
      const panel = installOffcanvasMock();
      cancelSearch();
      expect(panel.hide).toHaveBeenCalledTimes(1);
      expect(byId("facetOffcanvas").classList.contains("show")).toBe(false);
    });

    it("waits for the end of the slide-in when the panel is still sliding in", () => {
      const panel = installOffcanvasMock();
      byId("facetOffcanvas").classList.remove("show");
      byId("facetOffcanvas").classList.add("showing");
      cancelSearch();
      expect(panel.hide).not.toHaveBeenCalled();
      byId("facetOffcanvas").classList.remove("showing");
      byId("facetOffcanvas").classList.add("show");
      byId("facetOffcanvas").dispatchEvent(new Event("shown.bs.offcanvas"));
      expect(panel.hide).toHaveBeenCalledTimes(1);
    });

    it("does not touch Bootstrap when the panel is closed", () => {
      installOffcanvasMock();
      byId("facetOffcanvas").classList.remove("show");
      cancelSearch();
      expect(window.bootstrap.Offcanvas.getOrCreateInstance).not.toHaveBeenCalled();
    });
  });

  it("T-02: with the panel closed (always so on desktop widths) the search does not touch Bootstrap", async () => {
    const panel = installOffcanvasMock();
    byId("facetOffcanvas").classList.remove("show");
    installApiDispatch({ search: makeSearchEnv(docsNamed("new1")) });
    await runSearch();
    await settle();
    expect(window.bootstrap.Offcanvas.getOrCreateInstance).not.toHaveBeenCalled();
    expect(panel.hide).not.toHaveBeenCalled();
    expect(resultTitles()).toEqual(["Doc new1"]);
  });

  it.each([
    ["Bootstrap is not loaded", () => { delete window.bootstrap; }],
    ["Bootstrap has no Offcanvas", () => { window.bootstrap = { Modal: {} }; }],
    ["the panel is not in the page", () => { installOffcanvasMock(); byId("facetOffcanvas").remove(); }],
  ])("T-02: when %s the search runs as usual and nothing throws", async (_name, arrange) => {
    arrange();
    installApiDispatch({ search: makeSearchEnv(docsNamed("new1")) });
    await expect(runSearch()).resolves.toBeUndefined();
    await settle();
    expect(resultTitles()).toEqual(["Doc new1"]);
    if (byId("facetOffcanvas")) expect(byId("facetOffcanvas").classList.contains("show")).toBe(true);
    expect(byId("search-error").classList.contains("d-none")).toBe(true);
  });

  it.each([
    ["a server error (500)", (api2) => api2.fail("/search", Object.assign(new Error("boom"), { httpStatus: 500 }))],
    ["zero results", (api2) => api2.answer("/search", 0, makeSearchEnv([], { prev_page: false, next_page: false, page_numbers: [] }))],
    ["an answer after the results view was left", async (api2) => {
      cancelSearch();
      await api2.answer("/search", 0, makeSearchEnv(docsNamed("late1")));
    }],
  ])("T-11: the panel closed at the start is not opened again by %s, and the search does not take the focus into it", async (_name, finish) => {
    const panel = installOffcanvasMock();
    const api2 = holdRequests(["/search"]);
    const search = runSearch();
    expect(panel.hide).toHaveBeenCalledTimes(1);
    await finish(api2);
    await search;
    await settle();
    // The responsibility under test: no further hide() and no show(); the "show" class is supplementary.
    expect(panel.hide).toHaveBeenCalledTimes(1);
    expect(panel.show).not.toHaveBeenCalled();
    expect(byId("facetOffcanvas").classList.contains("show")).toBe(false);
    expect(byId("facetOffcanvas").contains(document.activeElement)).toBe(false);
  });

  it("T-11: a failure is on the results view, which nothing covers, once the panel is closed", async () => {
    installOffcanvasMock();
    const api2 = holdRequests(["/search"]);
    const search = runSearch();
    await api2.fail("/search", Object.assign(new Error("boom"), { httpStatus: 500 }));
    await search;
    expect(byId("search-error").classList.contains("d-none")).toBe(false);
    expect(byId("search-error").textContent).toBe("error.server");
    expect(byId("facetOffcanvas").classList.contains("show")).toBe(false);
  });
});

describe("runSearch — what follows an earlier search that ended in something other than results", () => {
  beforeEach(() => {
    api.getConfig.mockReturnValue(LIFECYCLE_CFG);
    mountBody(LIFECYCLE_FIXTURE);
    window.scrollTo = () => {};
    _state.q = "first";
  });

  /** Run a search to its end with the given answer (or failure) and leave the page in that state. */
  async function endSearchWith(outcome) {
    installApiDispatch(outcome.error ? {} : { search: outcome.env });
    if (outcome.error) {
      api.get.mockImplementation(async (path) => { if (path === "/search") throw outcome.error; return {}; });
    }
    await runSearch();
    await settle();
  }

  it.each([
    ["zero results", { env: makeSearchEnv([]) }, "empty-state", (box) => !box.classList.contains("d-none")],
    ["a partial result", { env: makeSearchEnv(docsNamed("p1"), { partial: true, timed_out: true }) }, "results-warning", (box) => box.textContent !== ""],
    ["a failure", { error: new Error("boom") }, "search-error", (box) => box.textContent === "error.server"],
  ])("T-03: after %s the next search does not keep the empty state, warning or error", async (_name, outcome, boxId, isShown) => {
    await endSearchWith(outcome);
    expect(isShown(byId(boxId)), boxId + " was shown").toBe(true);

    const api2 = holdRequests(["/search"]);
    _state.q = "second";
    const search = runSearch();
    expectNothingOfAnEarlierSearch({ loading: true });
    await api2.answer("/search", 0, makeSearchEnv(docsNamed("s1")));
    await search;
    await settle();
    expect(resultTitles()).toEqual(["Doc s1"]);
    for (const id of ["empty-state", "results-warning", "search-error"]) {
      expect(byId(id).classList.contains("d-none"), id).toBe(true);
    }
  });

  it("T-04: results followed by a normal zero-result search leave the empty state only", async () => {
    await showPreviousSearch();
    const api2 = holdRequests(["/search"]);
    _state.q = "nothing";
    _state.collapseGroup = "";
    const search = runSearch();
    expectNothingOfAnEarlierSearch({ loading: true });
    await api2.answer("/search", 0, makeSearchEnv([], { prev_page: false, next_page: false, page_numbers: [] }));
    await search;
    await settle();
    expect(byId("empty-state").classList.contains("d-none")).toBe(false);
    expect(byId("results").children.length).toBe(0);
    expect(byId("results-status").textContent).toBe("");
    expect(byId("subfooter").classList.contains("d-none")).toBe(true);
    expect(byId("pagination").children.length).toBe(0);
    expect(byId("results-export").classList.contains("d-none")).toBe(true);
    expect(byId("results-warning").classList.contains("d-none")).toBe(true);
    expect(byId("search-loading").classList.contains("d-none")).toBe(true);
  });

  it("T-04: results followed by a partial result show its warning and only its cards", async () => {
    await showPreviousSearch();
    const api2 = holdRequests(["/search"]);
    _state.q = "partial";
    const search = runSearch();
    expectNothingOfAnEarlierSearch({ loading: true });
    await api2.answer("/search", 0, makeSearchEnv(docsNamed("pt1"), { partial: true, timed_out: true }));
    await search;
    await settle();
    expect(resultTitles()).toEqual(["Doc pt1"]);
    expect(byId("results-warning").classList.contains("d-none")).toBe(false);
    expect(byId("results-warning").textContent).toContain("labels.process_time_is_exceeded");
    expect(byId("results-warning").textContent).not.toContain("labels.search_partially_failed");
  });

  it("T-04: results followed by a partial result without a hit show the warning and not the empty state", async () => {
    await showPreviousSearch();
    const api2 = holdRequests(["/search"]);
    _state.q = "partial";
    const search = runSearch();
    await api2.answer("/search", 0, makeSearchEnv([], { partial: true, shard_failed: true, prev_page: false, next_page: false, page_numbers: [] }));
    await search;
    await settle();
    expect(byId("results").children.length).toBe(0);
    expect(byId("empty-state").classList.contains("d-none")).toBe(true);
    expect(byId("results-warning").textContent).toContain("labels.search_partially_failed");
  });

  it.each([
    ["a server error", new Error("boom"), "error.server"],
    ["a network error", Object.assign(new Error("net"), { name: "NetworkError" }), "error.network"],
    ["an invalid request", Object.assign(new Error("bad query"), { code: "invalid_request" }), "bad query"],
    ["an authentication error", Object.assign(new Error("auth"), { code: "auth_required" }), "error.auth_required"],
  ])("T-05: results followed by %s leave only that error, no old results, and the next search works", async (_name, error, message) => {
    await showPreviousSearch();
    const api2 = holdRequests(["/search"]);
    const link = document.querySelector("#pagination li:last-child a");
    link.focus();
    link.click();
    expect(document.activeElement).toBe(document.body);
    expectNothingOfAnEarlierSearch({ loading: true });

    await api2.fail("/search", error);
    expect(byId("search-error").textContent).toBe(message);
    expect(byId("search-error").classList.contains("d-none")).toBe(false);
    expect(byId("results").children.length).toBe(0);
    expect(byId("pagination").children.length).toBe(0);
    expect(byId("facet-body").children.length).toBe(0);
    expect(byId("results-status").textContent).toBe("");
    expect(byId("search-loading").classList.contains("d-none")).toBe(true);
    // The control that was used is gone; focus goes to the results view, not to the top of the page.
    expect(document.activeElement).toBe(byId("results-view"));

    installApiDispatch({ search: makeSearchEnv(docsNamed("again")) });
    _state.q = "again";
    await runSearch();
    await settle();
    expect(resultTitles()).toEqual(["Doc again"]);
    expect(byId("search-error").classList.contains("d-none")).toBe(true);
    expect(byId("search-error").textContent).toBe("");
  });
});

describe("runSearch — a search that is no longer wanted", () => {
  const eventsOf = (name) => {
    const seen = [];
    const listener = (ev) => seen.push(ev);
    document.addEventListener(name, listener);
    return { seen, stop: () => document.removeEventListener(name, listener) };
  };
  let afterEvents;
  let authEvents;

  beforeEach(() => {
    api.getConfig.mockReturnValue(LIFECYCLE_CFG);
    mountBody(LIFECYCLE_FIXTURE);
    window.scrollTo = () => {};
    setLocation("/search?q=foo");
    afterEvents = eventsOf("fess:search:after");
    authEvents = eventsOf("fess:auth:required");
  });
  afterEach(() => {
    afterEvents.stop();
    authEvents.stop();
  });

  it("T-06: when A answers after B has answered, B's page, offset, URL and event are not touched", async () => {
    const api2 = holdRequests(["/search"]);
    _state.q = "foo";
    const searchA = runSearch();
    _state.q = "bar";
    const searchB = runSearch();
    await api2.answer("/search", 1, makeSearchEnv(docsNamed("b1"), { offset: 0 }));
    await searchB;
    await settle();
    expect(resultTitles()).toEqual(["Doc b1"]);
    expect(afterEvents.seen.length).toBe(1);
    const urlAfterB = location.pathname + location.search;

    await api2.answer("/search", 0, makeSearchEnv(docsNamed("a1", "a2"), { offset: 40, partial: true, shard_failed: true }));
    await searchA;
    await settle();
    expect(resultTitles()).toEqual(["Doc b1"]);
    expect(_state.offset).toBe(0);
    expect(location.pathname + location.search).toBe(urlAfterB);
    expect(byId("results-warning").classList.contains("d-none")).toBe(true);
    expect(byId("queryId").value).toBe("qid-1");
    expect(afterEvents.seen.length).toBe(1);
    expect(afterEvents.seen[0].detail.data[0].doc_id).toBe("b1");
    expect(api.get.mock.calls.filter((c) => c[0] === "/related-queries").length).toBe(1);
    expect(byId("search-loading").classList.contains("d-none")).toBe(true);
  });

  it("T-06: when A answers while B is still outstanding, the page stays empty with the spinner until B answers", async () => {
    const api2 = holdRequests(["/search"]);
    _state.q = "foo";
    const searchA = runSearch();
    _state.q = "bar";
    const searchB = runSearch();
    await api2.answer("/search", 0, makeSearchEnv(docsNamed("a1", "a2"), { offset: 40 }));
    await searchA;
    expectNothingOfAnEarlierSearch({ loading: true });
    expect(_state.offset).toBe(0);
    expect(afterEvents.seen.length).toBe(0);

    await api2.answer("/search", 1, makeSearchEnv(docsNamed("b1")));
    await searchB;
    await settle();
    expect(resultTitles()).toEqual(["Doc b1"]);
    expect(afterEvents.seen.length).toBe(1);
  });

  it("T-07: a search left behind by cancelSearch changes neither the page, the offset, the URL nor the title", async () => {
    await (async () => {
      installApiDispatch({ search: makeSearchEnv(docsNamed("old1")) });
      _state.q = "foo";
      await runSearch();
      await settle();
    })();
    afterEvents.seen.length = 0;
    api.get.mockClear();
    const api2 = holdRequests(["/search"]);
    _state.offset = 90;
    _state.start = 100;
    setLocation("/search?q=foo&start=100&offset=90");
    const search = runSearch();
    expectNothingOfAnEarlierSearch({ loading: true });

    cancelSearch();
    document.title = "Elsewhere";
    expect(byId("search-loading").classList.contains("d-none")).toBe(true);
    await api2.answer("/search", 0, makeSearchEnv(docsNamed("a1"), { offset: 40, partial: true, shard_failed: true }));
    await search;
    await settle();
    expect(byId("results").children.length).toBe(0);
    expect(byId("results-status").textContent).toBe("");
    expect(byId("results-warning").classList.contains("d-none")).toBe(true);
    expect(byId("pagination").children.length).toBe(0);
    expect(byId("queryId").value).toBe("");
    expect(_state.offset).toBe(90);
    expect(location.search).toBe("?q=foo&start=100&offset=90");
    expect(document.title).toBe("Elsewhere");
    expect(byId("search-loading").classList.contains("d-none")).toBe(true);
    expect(afterEvents.seen.length).toBe(0);
    expect(api.get.mock.calls.filter((c) => ["/labels", "/related-queries", "/related-content"].includes(c[0])).length).toBe(0);
  });

  it("T-07: a failure of a search left behind shows no error and announces nothing", async () => {
    const api2 = holdRequests(["/search"]);
    _state.q = "foo";
    const search = runSearch();
    cancelSearch();
    await api2.fail("/search", Object.assign(new Error("auth"), { code: "auth_required" }));
    await search;
    expect(byId("search-error").classList.contains("d-none")).toBe(true);
    expect(byId("search-error").textContent).toBe("");
    expect(byId("search-loading").classList.contains("d-none")).toBe(true);
  });

  it("T-07: after leaving and coming back, the earlier results are not shown while the new search runs", async () => {
    await showPreviousSearch();
    cancelSearch();
    // Leaving does not paint anything: the old page may still be in the DOM, but hidden with its view.
    const api2 = holdRequests(["/search"]);
    _state.q = "again";
    _state.collapseGroup = "";
    runSearch();
    expectNothingOfAnEarlierSearch({ loading: true });
    await api2.answer("/search", 0, makeSearchEnv(docsNamed("again1")));
    await settle();
    expect(resultTitles()).toEqual(["Doc again1"]);
  });

  describe("T-08: the steps after the main answer", () => {
    /** Search A: /search answered, the steps named in `held` still outstanding. */
    async function startSearchA(held, overrides = {}) {
      const api2 = holdRequests(["/search", ...held], overrides);
      _state.q = "foo";
      const search = runSearch();
      await api2.answer("/search", 0, makeSearchEnv(docsNamed("a1", "a2")));
      return { api2, search };
    }

    it("while the labels are outstanding, the results are shown and the loading line is already gone", async () => {
      // One frame with both would show the loading line above results that then jump up when it goes.
      const { api2, search } = await startSearchA(["/labels"]);
      expect(resultTitles()).toEqual(["Doc a1", "Doc a2"]);
      expect(byId("search-loading").classList.contains("d-none")).toBe(true);
      await api2.answer("/labels", 0);
      await search;
      expect(byId("search-loading").classList.contains("d-none")).toBe(true);
    });

    it("while the labels are outstanding, a new search keeps A's facets, chips and event out", async () => {
      const { api2, search } = await startSearchA(["/labels"]);
      expect(afterEvents.seen.length).toBe(0);
      _state.q = "bar";
      const searchB = runSearch();
      await api2.answer("/labels", 0);
      await search;
      expect(byId("facet-body").children.length).toBe(0);
      expect(byId("active-chips").children.length).toBe(0);
      expect(afterEvents.seen.length).toBe(0);
      expect(api.get.mock.calls.filter((c) => c[0] === "/related-queries").length).toBe(0);
      expect(byId("search-loading").classList.contains("d-none")).toBe(false);
      await api2.answer("/search", 1, makeSearchEnv(docsNamed("b1")));
      await api2.answer("/labels", 1);
      await searchB;
      expect(resultTitles()).toEqual(["Doc b1"]);
      expect(afterEvents.seen.length).toBe(1);
    });

    it("while the labels are outstanding, leaving the view stops the facets, related and the event", async () => {
      const { api2, search } = await startSearchA(["/labels"]);
      cancelSearch();
      await api2.answer("/labels", 0);
      await search;
      expect(byId("facet-body").children.length).toBe(0);
      expect(byId("facet-body-mobile").children.length).toBe(0);
      expect(byId("active-chips").children.length).toBe(0);
      expect(afterEvents.seen.length).toBe(0);
      expect(api.get.mock.calls.filter((c) => c[0] === "/related-queries").length).toBe(0);
    });

    it("while the labels are outstanding, a left-behind search does not pull focus to the results", async () => {
      await showPreviousSearch();
      const api2 = holdRequests(["/labels"], { search: makeSearchEnv(docsNamed("a1")) });
      const link = document.querySelector("#pagination li:last-child a");
      link.focus();
      link.click();
      await settle();
      expect(api2.count("/labels")).toBe(1);
      expect(document.activeElement).toBe(document.body);
      cancelSearch();
      await api2.answer("/labels", 0);
      expect(document.activeElement).toBe(document.body);
    });

    it("related queries and content that arrive after a newer search began are not shown", async () => {
      const { api2, search } = await startSearchA(["/related-queries", "/related-content"]);
      await search;
      await settle();
      expect(afterEvents.seen.length).toBe(1);
      _state.q = "bar";
      const searchB = runSearch();
      await api2.answer("/related-queries", 0, { queries: ["from-a"] });
      await api2.answer("/related-content", 0, { content: "<p>from-a</p>" });
      expect(byId("related-queries").textContent).toBe("");
      expect(byId("related-queries").classList.contains("d-none")).toBe(true);
      expect(byId("related-content").textContent).toBe("");
      await api2.answer("/search", 1, makeSearchEnv(docsNamed("b1")));
      await searchB;
    });

    it("related queries and content that arrive after the view was left are not shown", async () => {
      const { api2, search } = await startSearchA(["/related-queries", "/related-content"]);
      await search;
      await settle();
      cancelSearch();
      await api2.answer("/related-queries", 0, { queries: ["from-a"] });
      await api2.answer("/related-content", 0, { content: "<p>from-a</p>" });
      expect(byId("related-queries").textContent).toBe("");
      expect(byId("related-content").textContent).toBe("");
    });

    it("popular words that arrive after a newer search began are not shown", async () => {
      const { api2, search } = await startSearchA(["/popular-words"]);
      await search;
      await settle();
      _state.q = "bar";
      const searchB = runSearch();
      await api2.answer("/popular-words", 0, { popular_words: ["stale"] });
      expect(byId("results-popular-words").classList.contains("d-none")).toBe(true);
      expect(byId("results-popular-words").textContent).toBe("");
      await api2.answer("/search", 1, makeSearchEnv(docsNamed("b1")));
      await searchB;
    });

    it("popular words of the empty state that arrive after the view was left are not shown", async () => {
      const api2 = holdRequests(["/search", "/popular-words"]);
      _state.q = "nothing";
      const search = runSearch();
      await api2.answer("/search", 0, makeSearchEnv([]));
      await search;
      await settle();
      expect(api2.count("/popular-words")).toBe(1);
      cancelSearch();
      await api2.answer("/popular-words", 0, { popular_words: ["stale"] });
      expect(byId("popular-words").textContent).toBe("");
    });

    it("favorites that arrive after the view was left do not mark the cards", async () => {
      api.isAuthenticated.mockReturnValue(true);
      const { api2, search } = await startSearchA(["/favorites"]);
      await search;
      await settle();
      expect(api2.count("/favorites")).toBe(1);
      cancelSearch();
      await api2.answer("/favorites", 0, { data: ["a1"] });
      expect(document.querySelector('li[data-doc-id="a1"] .favorite-btn').getAttribute("aria-pressed")).toBe("false");
    });

    // The failures below arrive late: after the search that asked has been superseded or left.
    // A late success is covered above; a late failure takes the catch paths, which have their own guards.
    it.each([
      ["/related-queries"],
      ["/related-content"],
    ])("a failure of A's %s that arrives after B's related items are shown leaves B's items", async (failingPath) => {
      const api2 = holdRequests(["/search", "/related-queries", "/related-content"]);
      _state.q = "foo";
      const searchA = runSearch();
      await api2.answer("/search", 0, makeSearchEnv(docsNamed("a1")));
      await searchA;
      await settle();
      expect(api2.count("/related-queries")).toBe(1);

      _state.q = "bar";
      const searchB = runSearch();
      await api2.answer("/search", 1, makeSearchEnv(docsNamed("b1")));
      await searchB;
      await settle();
      expect(api2.count("/related-queries")).toBe(2);
      await api2.answer("/related-queries", 1, { queries: ["from-b"] });
      await api2.answer("/related-content", 1, { content: "<p>from-b</p>" });
      // Precondition: B's items are on the page, so "left alone" below means something.
      expect(byId("related-queries").textContent).toContain("from-b");
      expect(byId("related-content").textContent).toBe("from-b");

      await api2.fail(failingPath, new Error("x"), 0);
      expect(byId("related-queries").textContent).toContain("from-b");
      expect(byId("related-queries").classList.contains("d-none")).toBe(false);
      expect(byId("related-content").textContent).toBe("from-b");
      expect(byId("related-content").classList.contains("d-none")).toBe(false);
    });

    it("a failure of A's related items that arrives after the view was left does not touch the page", async () => {
      const api2 = holdRequests(["/search", "/related-queries", "/related-content"]);
      _state.q = "foo";
      const searchA = runSearch();
      await api2.answer("/search", 0, makeSearchEnv(docsNamed("a1")));
      await searchA;
      await settle();
      expect(api2.count("/related-queries")).toBe(1);
      cancelSearch();
      // A marker that only a late renderRelatedQueries([]) / renderRelatedContent("") would wipe out.
      byId("related-queries").textContent = "marker";
      byId("related-content").textContent = "marker";

      await api2.fail("/related-queries", new Error("x"), 0);
      expect(byId("related-queries").textContent).toBe("marker");
      expect(byId("related-content").textContent).toBe("marker");
    });

    it("a failure of A's labels that arrives after B began leaves B's page, spinner and events alone", async () => {
      // A selected filter: were the facets and chips of A painted late, the chips would show it.
      _state.facetQueries = ["filetype:html"];
      const { api2, search } = await startSearchA(["/labels"]);
      expect(api2.count("/labels")).toBe(1);
      _state.q = "bar";
      const searchB = runSearch();
      await api2.fail("/labels", new Error("x"), 0);
      await search;
      expectNothingOfAnEarlierSearch({ loading: true });
      expect(afterEvents.seen.length).toBe(0);
      expect(api.get.mock.calls.filter((c) => c[0] === "/related-queries").length).toBe(0);

      await api2.answer("/search", 1, makeSearchEnv(docsNamed("b1")));
      await api2.answer("/labels", 1);
      await searchB;
      await settle();
      expect(resultTitles()).toEqual(["Doc b1"]);
      expect(afterEvents.seen.length).toBe(1);
      expect(afterEvents.seen[0].detail.data[0].doc_id).toBe("b1");
      expect(byId("active-chips").children.length).toBeGreaterThan(0);
      expect(byId("search-error").classList.contains("d-none")).toBe(true);
      expect(byId("search-loading").classList.contains("d-none")).toBe(true);
    });

    it("a failure of A's labels that arrives after the view was left paints nothing and announces nothing", async () => {
      _state.facetQueries = ["filetype:html"];
      const { api2, search } = await startSearchA(["/labels"]);
      cancelSearch();
      await api2.fail("/labels", new Error("x"), 0);
      await search;
      for (const id of ["facet-body", "facet-body-mobile", "active-chips", "current-filters"]) {
        expect(byId(id).childNodes.length, id).toBe(0);
      }
      expect(afterEvents.seen.length).toBe(0);
      expect(api.get.mock.calls.filter((c) => c[0] === "/related-queries").length).toBe(0);
      expect(byId("search-error").classList.contains("d-none")).toBe(true);
      expect(byId("search-loading").classList.contains("d-none")).toBe(true);
    });
  });

  describe("cancelSearch aborts what is in flight", () => {
    const signalOf = (path) => {
      const call = api.get.mock.calls.find((c) => c[0] === path);
      return call[2].signal;
    };

    it("aborts the signal of the main request of a search that has not been answered", async () => {
      const api2 = holdRequests(["/search"]);
      _state.q = "foo";
      const search = runSearch();
      expect(signalOf("/search").aborted).toBe(false);
      cancelSearch();
      expect(signalOf("/search").aborted).toBe(true);
      await api2.answer("/search", 0, makeSearchEnv(docsNamed("a1")));
      await search;
    });

    it("aborts the signal of the related requests that are still outstanding", async () => {
      const api2 = holdRequests(["/related-queries", "/related-content"], { search: makeSearchEnv(docsNamed("a1")) });
      _state.q = "foo";
      await runSearch();
      await settle();
      expect(api2.count("/related-queries")).toBe(1);
      expect(signalOf("/related-queries").aborted).toBe(false);
      expect(signalOf("/related-content").aborted).toBe(false);
      cancelSearch();
      expect(signalOf("/related-queries").aborted).toBe(true);
      expect(signalOf("/related-content").aborted).toBe(true);
    });
  });

  describe("redirect_url of a search answer", () => {
    // jsdom's location.replace cannot be spied on (its properties are unforgeable), so the global
    // `location` that search.js reads is replaced by a view of the real one with replace() recorded.
    // The proxy's target is a plain object: a Proxy must return the real value of an unforgeable property.
    let replace;
    beforeEach(() => {
      replace = vi.fn();
      const realLocation = window.location;
      vi.stubGlobal("location", new Proxy({}, {
        get(_target, name) {
          if (name === "replace") return replace;
          const value = Reflect.get(realLocation, name);
          return typeof value === "function" ? value.bind(realLocation) : value;
        },
      }));
    });
    afterEach(() => vi.unstubAllGlobals());

    const redirecting = (docs) => makeSearchEnv(docs, { redirect_url: "https://elsewhere.example/?q=bar" });

    it("is followed for the current search, which paints nothing", async () => {
      const api2 = holdRequests(["/search"]);
      _state.q = "bang";
      const search = runSearch();
      await api2.answer("/search", 0, redirecting(docsNamed("r1")));
      await search;
      expect(replace).toHaveBeenCalledTimes(1);
      expect(replace).toHaveBeenCalledWith("https://elsewhere.example/?q=bar");
      expect(resultTitles()).toEqual([]);
    });

    it("is not followed when the answer comes after the view was left", async () => {
      const api2 = holdRequests(["/search"]);
      _state.q = "bang";
      const search = runSearch();
      cancelSearch();
      await api2.answer("/search", 0, redirecting(docsNamed("r1")));
      await search;
      expect(replace).not.toHaveBeenCalled();
    });

    it("is not followed when the answer is of a search that a newer one superseded", async () => {
      const api2 = holdRequests(["/search"]);
      _state.q = "bang";
      const searchA = runSearch();
      _state.q = "bar";
      const searchB = runSearch();
      await api2.answer("/search", 0, redirecting(docsNamed("r1")));
      await searchA;
      expect(replace).not.toHaveBeenCalled();
      await api2.answer("/search", 1, makeSearchEnv(docsNamed("b1")));
      await searchB;
      await settle();
      expect(resultTitles()).toEqual(["Doc b1"]);
      expect(replace).not.toHaveBeenCalled();
    });
  });

  describe("T-09: the end of an earlier search while a newer one runs or has finished", () => {
    const serverError = () => new Error("boom");

    it("a failure of A while B is outstanding shows no error and keeps B's spinner", async () => {
      const api2 = holdRequests(["/search"]);
      _state.q = "foo";
      const searchA = runSearch();
      _state.q = "bar";
      const searchB = runSearch();
      await api2.fail("/search", serverError(), 0);
      await searchA;
      expect(byId("search-error").classList.contains("d-none")).toBe(true);
      expect(byId("search-error").textContent).toBe("");
      expect(byId("search-loading").classList.contains("d-none")).toBe(false);
      await api2.answer("/search", 1, makeSearchEnv(docsNamed("b1")));
      await searchB;
      await settle();
      expect(resultTitles()).toEqual(["Doc b1"]);
      expect(byId("search-error").classList.contains("d-none")).toBe(true);
    });

    it.each([
      ["a server error", serverError()],
      ["an invalid request", Object.assign(new Error("bad query"), { code: "invalid_request" })],
      ["an authentication error", Object.assign(new Error("auth"), { code: "auth_required" })],
    ])("%s of A after B has finished leaves B's results and no error", async (_name, error) => {
      const api2 = holdRequests(["/search"]);
      _state.q = "foo";
      const searchA = runSearch();
      _state.q = "bar";
      const searchB = runSearch();
      await api2.answer("/search", 1, makeSearchEnv(docsNamed("b1")));
      await searchB;
      await settle();
      await api2.fail("/search", error, 0);
      await searchA;
      expect(resultTitles()).toEqual(["Doc b1"]);
      expect(byId("search-error").classList.contains("d-none")).toBe(true);
      expect(byId("search-error").textContent).toBe("");
      expect(byId("search-loading").classList.contains("d-none")).toBe(true);
      expect(byId("results-meta").textContent).toBe("");
    });

    it("the failure of B is the only error shown when A also fails", async () => {
      const api2 = holdRequests(["/search"]);
      _state.q = "foo";
      const searchA = runSearch();
      _state.q = "bar";
      const searchB = runSearch();
      await api2.fail("/search", Object.assign(new Error("net"), { name: "NetworkError" }), 1);
      await searchB;
      await api2.fail("/search", serverError(), 0);
      await searchA;
      expect(byId("search-error").textContent).toBe("error.network");
      expect(byId("search-loading").classList.contains("d-none")).toBe(true);
    });
  });

  describe("X-03: fess:auth:required", () => {
    const authError = () => Object.assign(new Error("auth"), { code: "auth_required" });

    it("is not announced for a search that was superseded, and is for the current one", async () => {
      const api2 = holdRequests(["/search"]);
      _state.q = "foo";
      const searchA = runSearch();
      _state.q = "bar";
      const searchB = runSearch();
      await api2.fail("/search", authError(), 0);
      await searchA;
      expect(authEvents.seen.length).toBe(0);
      await api2.fail("/search", authError(), 1);
      await searchB;
      expect(authEvents.seen.length).toBe(1);
      expect(byId("search-error").textContent).toBe("error.auth_required");
    });

    it("is not announced for a search that was left behind", async () => {
      const api2 = holdRequests(["/search"]);
      _state.q = "foo";
      const search = runSearch();
      cancelSearch();
      await api2.fail("/search", authError());
      await search;
      expect(authEvents.seen.length).toBe(0);
    });
  });
});

describe("runSearch — the login modal after a result-card action", () => {
  let modalShow;
  const pendingPost = () => {
    const request = {};
    api.post.mockImplementation(() => new Promise((resolve, reject) => { request.reject = reject; }));
    return request;
  };
  const authFailure = (status) => ({ code: status === 401 ? "auth_required" : "forbidden", httpStatus: status, message: "no" });

  beforeEach(async () => {
    modalShow = vi.fn();
    window.bootstrap = { Modal: { getOrCreateInstance: vi.fn(() => ({ show: modalShow })) } };
    api.getConfig.mockReturnValue(LIFECYCLE_CFG);
    api.isAuthenticated.mockReturnValue(true);
    mountBody(LIFECYCLE_FIXTURE);
    window.scrollTo = () => {};
    installApiDispatch({ search: makeSearchEnv(docsNamed("d1", "d2")) });
    _state.q = "foo";
    await runSearch();
    await settle();
  });
  afterEach(() => {
    delete window.bootstrap;
    api.post.mockImplementation(async () => ({}));
  });

  const favoriteButton = () => document.querySelector('li[data-doc-id="d1"] .favorite-btn');

  it.each([401, 403])("X-01(a): a %i that arrives after a newer search replaced the cards opens no modal", async (status) => {
    const post = pendingPost();
    favoriteButton().click();
    await runSearch();
    await settle();
    post.reject(authFailure(status));
    await settle();
    expect(modalShow).not.toHaveBeenCalled();
  });

  it.each([401, 403])("X-01(b): a %i that arrives after the results view was left opens no modal, though the card is still in the page", async (status) => {
    const post = pendingPost();
    const button = favoriteButton();
    button.click();
    cancelSearch();
    expect(button.isConnected).toBe(true);
    post.reject(authFailure(status));
    await settle();
    expect(modalShow).not.toHaveBeenCalled();
  });

  it.each([401, 403])("X-01(c): a %i while the same search is shown still opens the login modal", async (status) => {
    const post = pendingPost();
    favoriteButton().click();
    post.reject(authFailure(status));
    await settle();
    expect(modalShow).toHaveBeenCalledTimes(1);
  });
});

describe("refresh", () => {
  it("re-runs the current search", async () => {
    api.getConfig.mockReturnValue(FULL_CFG);
    installApiDispatch();
    mountBody(SEARCH_FIXTURE);
    _state.q = "foo";
    refresh();
    await settle();
    expect(api.get.mock.calls.some((c) => c[0] === "/search")).toBe(true);
    expect(document.querySelectorAll("#results > li").length).toBe(2);
  });
});

describe("syncSearchInputs", () => {
  it("writes the query into both the header and home inputs", () => {
    mountBody('<input id="query"><input id="contentQuery">');
    syncSearchInputs("hello world");
    expect(document.getElementById("query").value).toBe("hello world");
    expect(document.getElementById("contentQuery").value).toBe("hello world");
  });

  it("does not throw when the inputs are absent", () => {
    expect(() => syncSearchInputs("x")).not.toThrow();
  });
});

describe("renderSearchOptions / initSearchOptions", () => {
  beforeEach(() => {
    mountBody(SEARCH_FIXTURE);
  });

  it("populates sort, num, lang and label selects from config", () => {
    api.getConfig.mockReturnValue(FULL_CFG);
    _state.sort = "last_modified.desc";
    _state.num = 20;
    _state.lang = ["ja"];
    _state.fields = { label: ["lblB"] };
    renderSearchOptions();

    const sort = document.getElementById("sortSearchOption");
    expect(sort.options.length).toBe(2); // placeholder + last_modified.desc
    expect(sort.value).toBe("last_modified.desc");

    const num = document.getElementById("numSearchOption");
    expect(Array.from(num.options).map((o) => o.value)).toEqual(["10", "20", "50"]);
    expect(num.value).toBe("20");

    const lang = document.getElementById("langSearchOption");
    expect(lang.hasAttribute("multiple")).toBe(true);
    expect(lang.getAttribute("size")).toBe("4");
    // Intl.DisplayNames resolves the human names for ja/en.
    const langText = lang.textContent;
    expect(langText).toContain("Japanese");
    expect(langText).toContain("English");
    expect(Array.from(lang.selectedOptions).map((o) => o.value)).toContain("ja");

    const label = document.getElementById("labelSearchOption");
    expect(Array.from(label.options).map((o) => o.textContent)).toEqual(["Label A", "Label B"]);
    expect(Array.from(label.selectedOptions).map((o) => o.value)).toEqual(["lblB"]);
    expect(document.getElementById("labelSearchOptionFieldset").classList.contains("d-none")).toBe(false);
  });

  it("falls back to a single default sort option when config has none", () => {
    api.getConfig.mockReturnValue({ features: {} });
    _state.sort = "";
    renderSearchOptions();
    const sort = document.getElementById("sortSearchOption");
    // placeholder (value="") + the score.desc fallback.
    expect(Array.from(sort.options).map((o) => o.value)).toEqual(["", "score.desc"]);
  });

  it("falls back to [10,20,50] num options when config has none", () => {
    api.getConfig.mockReturnValue({ features: {} });
    renderSearchOptions();
    expect(Array.from(document.getElementById("numSearchOption").options).map((o) => o.value)).toEqual(["10", "20", "50"]);
  });

  it("does not add its own All-Languages option when the server supplies an all sentinel", () => {
    api.getConfig.mockReturnValue({ features: {}, lang_options: [{ value: "all" }, { value: "ja" }] });
    _state.lang = [];
    renderSearchOptions();
    const opts = Array.from(document.getElementById("langSearchOption").options);
    // server "all" is mapped to value="" — exactly one empty-value option, not two.
    expect(opts.filter((o) => o.value === "").length).toBe(1);
  });

  it("hides the label fieldset when display_label_type is disabled", () => {
    api.getConfig.mockReturnValue({ features: { display_label_type: false }, label_options: [{ value: "lblA", name: "A" }] });
    renderSearchOptions();
    expect(document.getElementById("labelSearchOptionFieldset").classList.contains("d-none")).toBe(true);
    expect(document.getElementById("labelSearchOption").options.length).toBe(0);
  });

  it("initSearchOptions delegates to renderSearchOptions", () => {
    api.getConfig.mockReturnValue(FULL_CFG);
    initSearchOptions();
    expect(document.getElementById("numSearchOption").options.length).toBe(3);
  });
});

describe("attachSuggest", () => {
  afterEach(() => vi.useRealTimers());

  function mountSuggest() {
    mountBody('<form><input id="sg"><ul id="sgd" class="d-none"></ul></form>');
    return { input: document.getElementById("sg"), dd: document.getElementById("sgd"), form: document.querySelector("form") };
  }

  it("renders suggestion items after the 150ms debounce and marks the input expanded", async () => {
    vi.useFakeTimers();
    api.get.mockResolvedValue({ suggest_words: [{ text: "sug1" }, { text: "sug2" }] });
    const { input, dd } = mountSuggest();
    attachSuggest(input, dd);
    input.value = "he";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    const items = dd.querySelectorAll("li.list-group-item");
    expect(items.length).toBe(2);
    expect(items[0].querySelector(".candidate-text").textContent).toBe("sug1");
    expect(items[0].id).toBe("sg-suggest-0");
    expect(dd.classList.contains("d-none")).toBe(false);
    expect(input.getAttribute("aria-expanded")).toBe("true");
  });

  it("requests /suggest-words with the debounced query and default fields", async () => {
    vi.useFakeTimers();
    api.get.mockResolvedValue({ suggest_words: [{ text: "x" }] });
    const { input, dd } = mountSuggest();
    attachSuggest(input, dd);
    input.value = "  foo  ";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    const call = api.get.mock.calls.find((c) => c[0] === "/suggest-words");
    expect(call[1]).toMatchObject({ q: "foo", num: 10, fn: ["_default", "content", "title"] });
  });

  it("includes lang params when opts.lang is a getter returning codes", async () => {
    vi.useFakeTimers();
    api.get.mockResolvedValue({ suggest_words: [{ text: "x" }] });
    const { input, dd } = mountSuggest();
    attachSuggest(input, dd, { lang: () => ["ja", "en"] });
    input.value = "foo";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    const call = api.get.mock.calls.find((c) => c[0] === "/suggest-words");
    expect(call[1].lang).toEqual(["ja", "en"]);
  });

  it("hides the dropdown when the query becomes empty", async () => {
    vi.useFakeTimers();
    api.get.mockResolvedValue({ suggest_words: [{ text: "x" }] });
    const { input, dd } = mountSuggest();
    attachSuggest(input, dd);
    input.value = "";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    expect(dd.classList.contains("d-none")).toBe(true);
    expect(api.get).not.toHaveBeenCalled();
  });

  it("hides the dropdown when the API returns no suggestions", async () => {
    vi.useFakeTimers();
    api.get.mockResolvedValue({ suggest_words: [] });
    const { input, dd } = mountSuggest();
    attachSuggest(input, dd);
    input.value = "he";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    expect(dd.classList.contains("d-none")).toBe(true);
  });

  it("fills the input and keeps focus on mousedown-select (no submit by default)", async () => {
    vi.useFakeTimers();
    api.get.mockResolvedValue({ suggest_words: [{ text: "picked" }] });
    const { input, dd, form } = mountSuggest();
    const submitSpy = vi.fn();
    form.addEventListener("submit", (e) => { e.preventDefault(); submitSpy(); });
    attachSuggest(input, dd);
    input.value = "pi";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    dd.querySelector("li").dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
    expect(input.value).toBe("picked");
    expect(dd.classList.contains("d-none")).toBe(true);
    expect(submitSpy).not.toHaveBeenCalled();
  });

  it("submits the form on select when submitOnSelect is set", async () => {
    vi.useFakeTimers();
    api.get.mockResolvedValue({ suggest_words: [{ text: "picked" }] });
    const { input, dd, form } = mountSuggest();
    const submitSpy = vi.fn();
    form.addEventListener("submit", (e) => { e.preventDefault(); submitSpy(); });
    attachSuggest(input, dd, { submitOnSelect: true });
    input.value = "pi";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    dd.querySelector("li").dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
    expect(input.value).toBe("picked");
    expect(submitSpy).toHaveBeenCalledTimes(1);
  });

  it("clears the dropdown on blur after the grace delay", async () => {
    vi.useFakeTimers();
    api.get.mockResolvedValue({ suggest_words: [{ text: "x" }] });
    const { input, dd } = mountSuggest();
    attachSuggest(input, dd);
    input.value = "he";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    expect(dd.classList.contains("d-none")).toBe(false);
    input.dispatchEvent(new Event("blur"));
    await vi.advanceTimersByTimeAsync(150);
    expect(dd.classList.contains("d-none")).toBe(true);
  });

  it("is a no-op when input or dropdown is missing", () => {
    expect(() => attachSuggest(null, document.createElement("ul"))).not.toThrow();
    expect(() => attachSuggest(document.createElement("input"), null)).not.toThrow();
  });
});

// The arrow-key handling is shared by attachSuggest() (home, advanced search) and the header
// suggest that attach() wires, so the same cases run against both.
const SUGGEST_WORDS = ["sug1", "sug2"];

function pressKey(input, key, init = {}) {
  const ev = new KeyboardEvent("keydown", { key, bubbles: true, cancelable: true, ...init });
  input.dispatchEvent(ev);
  return ev;
}

/** Mount a suggest box of the given kind; `getMock` is the /suggest-words transport of that module instance. */
async function mountSuggestBox(kind) {
  const common = (getMock, input, dd, form, itemId) => {
    getMock.mockImplementation(async (path) => (
      path === "/suggest-words" ? { suggest_words: SUGGEST_WORDS.map((text) => ({ text })) } : {}
    ));
    const submitted = vi.fn();
    form.addEventListener("submit", submitted);
    return {
      input, dd, form, itemId, submitted, getMock,
      suggestCalls: () => getMock.mock.calls.filter((c) => c[0] === "/suggest-words"),
      items: () => [...dd.querySelectorAll(".list-group-item")],
      isShown: () => !dd.classList.contains("d-none"),
    };
  };
  if (kind === "attachSuggest") {
    mountBody('<form id="f"><input id="sg" type="search"><ul id="sgd" class="d-none"></ul></form>');
    const input = document.getElementById("sg");
    const dd = document.getElementById("sgd");
    const box = common(api.get, input, dd, document.getElementById("f"), (i) => "sg-suggest-" + i);
    attachSuggest(input, dd, { submitOnSelect: true });
    return box;
  }
  vi.resetModules(); // attach() wires once per module instance
  const freshApi = await import("../../../../main/webapp/themes/bootstrap/assets/api.js");
  const fresh = await import("../../../../main/webapp/themes/bootstrap/assets/search.js");
  freshApi.getConfig.mockReturnValue(null);
  mountBody('<form id="search-form"><input id="query" type="search"><ul id="suggest-dropdown" class="d-none"></ul></form>');
  const box = common(
    freshApi.get, document.getElementById("query"), document.getElementById("suggest-dropdown"),
    document.getElementById("search-form"), (i) => "query-suggest-" + i,
  );
  fresh.attach();
  return box;
}

/** Type `text` into the box and let the debounced suggest render. */
async function typeAndShow(box, text) {
  box.input.value = text;
  box.input.dispatchEvent(new Event("input"));
  await vi.advanceTimersByTimeAsync(150);
}

describe.each(["attachSuggest", "header"])("suggest arrow keys — %s", (kind) => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => vi.useRealTimers());

  it("ArrowDown on a visible list selects the first candidate", async () => {
    const box = await mountSuggestBox(kind);
    await typeAndShow(box, "he");
    const ev = pressKey(box.input, "ArrowDown");
    expect(ev.defaultPrevented).toBe(true);
    expect(box.items()[0].classList.contains("active")).toBe(true);
    expect(box.input.getAttribute("aria-activedescendant")).toBe(box.itemId(0));
  });

  it("ArrowDown on a hidden list with text in the box fetches and shows the suggest for it", async () => {
    const box = await mountSuggestBox(kind);
    box.input.value = "  he  ";
    const ev = pressKey(box.input, "ArrowDown");
    await vi.advanceTimersByTimeAsync(0); // no debounce wait
    expect(ev.defaultPrevented).toBe(true);
    expect(box.suggestCalls().length).toBe(1);
    expect(box.suggestCalls()[0][1]).toMatchObject({ q: "he" });
    expect(box.isShown()).toBe(true);
    expect(box.items().length).toBe(2);
    expect(box.items().some((li) => li.classList.contains("active"))).toBe(false);
  });

  const selection = (box) => ({
    value: box.input.value,
    active: box.items().findIndex((li) => li.classList.contains("active")),
    activedescendant: box.input.getAttribute("aria-activedescendant"),
  });

  describe("moving the selection", () => {
    it("writes each candidate into the box, and past the ends goes back to the typed text without wrapping", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");

      pressKey(box.input, "ArrowDown");
      expect(selection(box)).toEqual({ value: "sug1", active: 0, activedescendant: box.itemId(0) });
      expect(box.items().map((li) => li.getAttribute("aria-selected"))).toEqual(["true", "false"]);
      pressKey(box.input, "ArrowDown");
      expect(selection(box)).toEqual({ value: "sug2", active: 1, activedescendant: box.itemId(1) });
      pressKey(box.input, "ArrowDown"); // past the last candidate: none selected, the typed text is back
      expect(selection(box)).toEqual({ value: "he", active: -1, activedescendant: null });
      expect(box.items().map((li) => li.getAttribute("aria-selected"))).toEqual(["false", "false"]);
      pressKey(box.input, "ArrowDown"); // no wrap: it starts again from the first one
      expect(selection(box)).toMatchObject({ value: "sug1", active: 0 });
    });

    it("ArrowUp starts at the last candidate and goes back to the typed text before the first", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");

      const ev = pressKey(box.input, "ArrowUp");
      expect(ev.defaultPrevented).toBe(true);
      expect(selection(box)).toEqual({ value: "sug2", active: 1, activedescendant: box.itemId(1) });
      pressKey(box.input, "ArrowUp");
      expect(selection(box)).toMatchObject({ value: "sug1", active: 0 });
      pressKey(box.input, "ArrowUp");
      expect(selection(box)).toEqual({ value: "he", active: -1, activedescendant: null });
    });

    it("remembers the box value untrimmed and does not fetch again for the text it wrote", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, " he ");
      pressKey(box.input, "ArrowDown");
      pressKey(box.input, "ArrowUp"); // back to the typed text
      expect(box.input.value).toBe(" he ");
      await vi.advanceTimersByTimeAsync(500); // writing the box fires no input event
      expect(box.suggestCalls().length).toBe(1);
    });

    // jsdom already puts the caret at the end on an assignment, so this passes without the
    // setSelectionRange() call in the implementation. Only a real browser can show its effect.
    it("has the caret at the end of the written candidate", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      expect([box.input.selectionStart, box.input.selectionEnd]).toEqual([4, 4]);
    });
  });

  describe("Escape", () => {
    it("closes the list, restores the typed text and is prevented when a candidate is selected", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      const ev = pressKey(box.input, "Escape");
      expect(ev.defaultPrevented).toBe(true);
      expect(box.input.value).toBe("he");
      expect(box.isShown()).toBe(false);
      expect(box.input.getAttribute("aria-expanded")).toBe("false");
      expect(box.input.hasAttribute("aria-activedescendant")).toBe(false);
    });

    it("closes the list and is prevented when nothing is selected", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      const ev = pressKey(box.input, "Escape");
      expect(ev.defaultPrevented).toBe(true);
      expect(box.input.value).toBe("he");
      expect(box.isShown()).toBe(false);
    });

    it("does nothing when the list is closed", async () => {
      const box = await mountSuggestBox(kind);
      box.input.value = "he";
      const ev = pressKey(box.input, "Escape");
      expect(ev.defaultPrevented).toBe(false);
      expect(box.input.value).toBe("he");
    });
  });

  describe("Enter and Tab", () => {
    it("Enter on a selected candidate confirms it: search once, list closed, prevented", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      pressKey(box.input, "ArrowDown");
      const ev = pressKey(box.input, "Enter");
      expect(ev.defaultPrevented).toBe(true);
      expect(box.input.value).toBe("sug2"); // kept, not restored
      expect(box.submitted).toHaveBeenCalledTimes(1);
      expect(box.isShown()).toBe(false);
      expect(box.input.hasAttribute("aria-activedescendant")).toBe(false);
    });

    it("Enter without a selection closes the list and leaves the form's own submit alone", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      const ev = pressKey(box.input, "Enter");
      expect(ev.defaultPrevented).toBe(false);
      expect(box.isShown()).toBe(false);
      expect(box.submitted).not.toHaveBeenCalled();
      expect(box.input.value).toBe("he");
    });

    it("Enter does nothing when the list is closed", async () => {
      const box = await mountSuggestBox(kind);
      box.input.value = "he";
      const ev = pressKey(box.input, "Enter");
      expect(ev.defaultPrevented).toBe(false);
      expect(box.submitted).not.toHaveBeenCalled();
    });

    it("Enter cancels the debounce timer that is still waiting, so the list does not reopen", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      box.input.value = "hel";
      box.input.dispatchEvent(new Event("input")); // a fetch for "hel" is now scheduled
      pressKey(box.input, "ArrowDown");
      pressKey(box.input, "Enter");
      await vi.advanceTimersByTimeAsync(500);
      expect(box.suggestCalls().length).toBe(1);
      expect(box.isShown()).toBe(false);
    });

    it("Enter without a selection also cancels the debounce timer that is still waiting", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      box.input.value = "hel";
      box.input.dispatchEvent(new Event("input")); // a fetch for "hel" is now scheduled
      pressKey(box.input, "Enter");
      await vi.advanceTimersByTimeAsync(500);
      expect(box.suggestCalls().length).toBe(1);
      expect(box.isShown()).toBe(false);
    });

    it("Tab cancels the debounce timer that is still waiting, so the list does not reopen", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      box.input.value = "hel";
      box.input.dispatchEvent(new Event("input"));
      pressKey(box.input, "ArrowDown");
      pressKey(box.input, "Tab");
      await vi.advanceTimersByTimeAsync(500);
      expect(box.suggestCalls().length).toBe(1);
      expect(box.isShown()).toBe(false);
    });

    // The request of "hel" is already in flight when the candidate is selected and confirmed;
    // its response must not put the typed "hel" back over the confirmed candidate.
    it.each(["enter", "tab", "mouse"])("a response that arrives after a %s confirmation keeps the confirmed candidate", async (how) => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      const resolvers = [];
      box.getMock.mockImplementation(() => new Promise((resolve) => resolvers.push(resolve)));
      box.input.value = "hel";
      box.input.dispatchEvent(new Event("input"));
      await vi.advanceTimersByTimeAsync(150); // the fetch for "hel" is now in flight
      expect(resolvers.length).toBe(1);

      pressKey(box.input, "ArrowDown");
      expect(box.input.value).toBe("sug1");
      if (how === "mouse") {
        box.items()[0].dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
      } else {
        pressKey(box.input, how === "enter" ? "Enter" : "Tab");
      }
      expect(box.submitted).toHaveBeenCalledTimes(1);

      resolvers[0]({ suggest_words: [{ text: "x" }] });
      await vi.advanceTimersByTimeAsync(0);
      expect(box.input.value).toBe("sug1");
      expect(box.input.hasAttribute("aria-activedescendant")).toBe(false);
    });

    it("Tab on a selected candidate confirms it and keeps the focus in the box", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      const ev = pressKey(box.input, "Tab");
      expect(ev.defaultPrevented).toBe(true);
      expect(box.input.value).toBe("sug1");
      expect(box.submitted).toHaveBeenCalledTimes(1);
      expect(box.isShown()).toBe(false);
    });

    it("Tab without a selection is left to the browser and keeps the list", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      const ev = pressKey(box.input, "Tab");
      expect(ev.defaultPrevented).toBe(false);
      expect(box.submitted).not.toHaveBeenCalled();
      expect(box.isShown()).toBe(true);
    });

    it("Shift+Tab does not confirm the selected candidate", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      const ev = pressKey(box.input, "Tab", { shiftKey: true });
      expect(ev.defaultPrevented).toBe(false);
      expect(box.submitted).not.toHaveBeenCalled();
      expect(box.isShown()).toBe(true);
    });

    it("a mouse click on a candidate confirms it without restoring the typed text", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      box.items()[1].dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
      expect(box.input.value).toBe("sug2");
      expect(box.submitted).toHaveBeenCalledTimes(1);
      await vi.advanceTimersByTimeAsync(500);
      expect(box.input.value).toBe("sug2");
      expect(box.isShown()).toBe(false);
    });
  });

  describe("keys that are not ours", () => {
    it.each([{ ctrlKey: true }, { metaKey: true }, { shiftKey: true }])("ignores the arrows with %o held", async (mod) => {
      const box = await mountSuggestBox(kind);
      box.input.value = "he";
      const closedEv = pressKey(box.input, "ArrowDown", mod);
      await vi.advanceTimersByTimeAsync(0);
      expect(closedEv.defaultPrevented).toBe(false);
      expect(box.suggestCalls().length).toBe(0);

      await typeAndShow(box, "he");
      const openEv = pressKey(box.input, "ArrowDown", mod);
      expect(openEv.defaultPrevented).toBe(false);
      expect(selection(box)).toEqual({ value: "he", active: -1, activedescendant: null });
    });

    it.each([{ isComposing: true }, { keyCode: 229 }])("leaves the keys of an IME composition (%o) alone", async (ime) => {
      const box = await mountSuggestBox(kind);
      box.input.value = "he";
      pressKey(box.input, "ArrowDown", ime);
      await vi.advanceTimersByTimeAsync(0);
      expect(box.suggestCalls().length).toBe(0);

      await typeAndShow(box, "he");
      for (const key of ["ArrowDown", "ArrowUp", "Enter", "Escape"]) {
        expect(pressKey(box.input, key, ime).defaultPrevented).toBe(false);
      }
      expect(selection(box)).toEqual({ value: "he", active: -1, activedescendant: null });
      expect(box.isShown()).toBe(true);
      expect(box.submitted).not.toHaveBeenCalled();
    });

    it("ignores a key that was already handled", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      const taken = new KeyboardEvent("keydown", { key: "ArrowDown", bubbles: true, cancelable: true });
      taken.preventDefault();
      box.input.dispatchEvent(taken);
      expect(selection(box)).toMatchObject({ active: -1 });
    });

    it("leaves Tab to the browser when the list is closed", async () => {
      const box = await mountSuggestBox(kind);
      box.input.value = "he";
      const ev = pressKey(box.input, "Tab");
      expect(ev.defaultPrevented).toBe(false);
      expect(box.submitted).not.toHaveBeenCalled();
      expect(box.input.value).toBe("he");
    });

    it.each([{ ctrlKey: true }, { metaKey: true }, { shiftKey: true }])("does not confirm or close a selected candidate with Enter/Escape/Tab when %o is held", async (mod) => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      for (const k of ["Enter", "Escape", "Tab"]) {
        expect(pressKey(box.input, k, mod).defaultPrevented).toBe(false);
      }
      expect(box.submitted).not.toHaveBeenCalled();
      expect(box.isShown()).toBe(true);
      expect(selection(box)).toEqual({ value: "sug1", active: 0, activedescendant: box.itemId(0) });
    });

    // The arrows selected a candidate and the IME then reports its own Enter/Tab (commit): that key
    // belongs to the IME, so it must neither confirm the candidate nor submit.
    it.each([{ isComposing: true }, { keyCode: 229 }])("an IME key (%o) does not confirm or close a selected candidate", async (ime) => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      for (const k of ["Enter", "Tab", "Escape"]) {
        expect(pressKey(box.input, k, ime).defaultPrevented).toBe(false);
      }
      expect(box.submitted).not.toHaveBeenCalled();
      expect(box.isShown()).toBe(true);
      expect(selection(box)).toEqual({ value: "sug1", active: 0, activedescendant: box.itemId(0) });
    });
  });

  describe("opening the suggest with an arrow key", () => {
    it("opens for ArrowUp too; the next arrow then selects", async () => {
      const box = await mountSuggestBox(kind);
      box.input.value = "he";
      pressKey(box.input, "ArrowUp");
      await vi.advanceTimersByTimeAsync(0);
      expect(box.isShown()).toBe(true);
      expect(box.input.getAttribute("aria-expanded")).toBe("true");
      pressKey(box.input, "ArrowDown");
      expect(selection(box)).toMatchObject({ value: "sug1", active: 0 });
    });

    it.each(["", "   "])("does not fetch or show the suggest for an empty box (%j)", async (text) => {
      const box = await mountSuggestBox(kind);
      box.input.value = text;
      pressKey(box.input, "ArrowDown");
      await vi.advanceTimersByTimeAsync(0);
      expect(box.suggestCalls().length).toBe(0);
      expect(box.isShown()).toBe(false);
    });

    it("cancels the debounce timer of the typing, so the text is fetched once", async () => {
      const box = await mountSuggestBox(kind);
      box.input.value = "he";
      box.input.dispatchEvent(new Event("input"));
      pressKey(box.input, "ArrowDown");
      await vi.advanceTimersByTimeAsync(500);
      expect(box.suggestCalls().length).toBe(1);
    });

    it("stays closed when the suggest has no candidate", async () => {
      const box = await mountSuggestBox(kind);
      box.getMock.mockImplementation(async () => ({ suggest_words: [] }));
      box.input.value = "he";
      pressKey(box.input, "ArrowDown");
      await vi.advanceTimersByTimeAsync(0);
      expect(box.isShown()).toBe(false);
    });

    it("fetches once while an arrow-started fetch is in flight, whatever the arrows pressed", async () => {
      const box = await mountSuggestBox(kind);
      const resolvers = [];
      box.getMock.mockImplementation(() => new Promise((resolve) => resolvers.push(resolve)));
      box.input.value = "he";
      const events = ["ArrowDown", "ArrowDown", "ArrowUp"].map((key) => pressKey(box.input, key));
      expect(events.every((ev) => ev.defaultPrevented)).toBe(true);
      expect(box.suggestCalls().length).toBe(1);

      resolvers[0]({ suggest_words: [{ text: "sug1" }] });
      await vi.advanceTimersByTimeAsync(0);
      expect(box.isShown()).toBe(true);
      expect(box.suggestCalls().length).toBe(1);
    });

    it.each([
      ["failed", async () => { throw new Error("down"); }],
      ["empty", async () => ({ suggest_words: [] })],
      ["successful", async () => ({ suggest_words: [{ text: "sug1" }] })],
    ])("fetches again with the next arrow once the %s fetch has finished", async (_name, respond) => {
      const box = await mountSuggestBox(kind);
      box.getMock.mockImplementation(respond);
      box.input.value = "he";
      pressKey(box.input, "ArrowDown");
      await vi.advanceTimersByTimeAsync(0);
      pressKey(box.input, "Escape"); // close the list a successful fetch opened
      pressKey(box.input, "ArrowDown");
      await vi.advanceTimersByTimeAsync(0);
      expect(box.suggestCalls().length).toBe(2);
    });

    // A route change hides the list with d-none only (nobody discards the selection there).
    it("does not put an old typed text back after the list was hidden behind the selection's back", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      expect(selection(box)).toMatchObject({ value: "sug1", active: 0 });
      box.dd.classList.add("d-none");

      pressKey(box.input, "ArrowDown");
      await vi.advanceTimersByTimeAsync(0);
      expect(box.suggestCalls().map((c) => c[1].q)).toEqual(["he", "sug1"]);
      expect(box.isShown()).toBe(true);
      expect(selection(box)).toEqual({ value: "sug1", active: -1, activedescendant: null });
    });

    it("does not show the response when the box changed meanwhile", async () => {
      const box = await mountSuggestBox(kind);
      let resolveFetch;
      box.getMock.mockImplementation(() => new Promise((resolve) => { resolveFetch = resolve; }));
      box.input.value = "he";
      pressKey(box.input, "ArrowDown");
      box.input.value = "other";
      resolveFetch({ suggest_words: [{ text: "sug1" }] });
      await vi.advanceTimersByTimeAsync(0);
      expect(box.isShown()).toBe(false);
    });

    it("lets the debounce timer set by typing during the fetch run, instead of cancelling it", async () => {
      const box = await mountSuggestBox(kind);
      box.getMock.mockImplementation(() => new Promise(() => {})); // never answers
      box.input.value = "he";
      pressKey(box.input, "ArrowDown");
      box.input.value = "hel";
      box.input.dispatchEvent(new Event("input"));
      const ev = pressKey(box.input, "ArrowDown"); // the first fetch is still in flight
      expect(ev.defaultPrevented).toBe(true);
      await vi.advanceTimersByTimeAsync(150);
      expect(box.suggestCalls().map((c) => c[1].q)).toEqual(["he", "hel"]);
    });
  });

  describe("an emptied box and Escape", () => {
    it.each(["", "   "])("closes the list at once when the box is emptied (%j), so ArrowDown walks nothing", async (text) => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      box.input.value = text;
      box.input.dispatchEvent(new Event("input"));
      expect(box.isShown()).toBe(false); // not after the debounce
      pressKey(box.input, "ArrowDown");
      pressKey(box.input, "ArrowUp");
      expect(selection(box)).toEqual({ value: text, active: -1, activedescendant: null });
      await vi.advanceTimersByTimeAsync(500);
      expect(box.isShown()).toBe(false);
      expect(box.suggestCalls().length).toBe(1);
    });

    it("emptying the box cancels the fetch that typing scheduled", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      box.input.value = "hel";
      box.input.dispatchEvent(new Event("input"));
      box.input.value = "";
      box.input.dispatchEvent(new Event("input"));
      await vi.advanceTimersByTimeAsync(500);
      expect(box.suggestCalls().length).toBe(1);
      expect(box.isShown()).toBe(false);
    });

    it("Escape cancels the fetch that typing scheduled, so the list does not come back", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      box.input.value = "hel";
      box.input.dispatchEvent(new Event("input")); // a fetch for "hel" is now scheduled
      pressKey(box.input, "Escape");
      await vi.advanceTimersByTimeAsync(500);
      expect(box.suggestCalls().length).toBe(1);
      expect(box.isShown()).toBe(false);
    });
  });

  // Each /suggest-words answer is held until the test releases it, so a response can arrive after
  // the event that made it unwanted. The transport ignores any abort, as a mocked api.get does.
  describe("a response that is no longer wanted", () => {
    function holdAnswers(box) {
      const pending = [];
      box.getMock.mockImplementation((path, params) => (path === "/suggest-words"
        ? new Promise((resolve) => pending.push({ q: params.q, resolve }))
        : Promise.resolve({})));
      return {
        answer: async (q, words) => {
          const i = pending.findIndex((p) => p.q === q);
          pending.splice(i, 1)[0].resolve({ suggest_words: words.map((text) => ({ text })) });
          await vi.advanceTimersByTimeAsync(0);
        },
      };
    }
    const shown = (box) => (box.isShown() ? box.items().map((li) => li.querySelector(".candidate-text").textContent) : []);

    it("Escape while the request is in flight: its answer does not reopen the list", async () => {
      const box = await mountSuggestBox(kind);
      const net = holdAnswers(box);
      box.input.value = "he";
      box.input.dispatchEvent(new Event("input"));
      await vi.advanceTimersByTimeAsync(150);
      await net.answer("he", ["he1", "he2"]);
      box.input.value = "hel";
      box.input.dispatchEvent(new Event("input"));
      await vi.advanceTimersByTimeAsync(150); // the request for "hel" is on the wire
      pressKey(box.input, "Escape");
      expect(box.isShown()).toBe(false);
      await net.answer("hel", ["hel1"]);
      expect(box.isShown()).toBe(false);
      expect(box.input.getAttribute("aria-expanded")).toBe("false");
    });

    it("Escape before any list was shown cancels the scheduled fetch and leaves the key to the browser", async () => {
      const box = await mountSuggestBox(kind);
      box.input.value = "he";
      box.input.dispatchEvent(new Event("input"));
      const ev = pressKey(box.input, "Escape");
      expect(ev.defaultPrevented).toBe(false); // type=search may still clear the box
      await vi.advanceTimersByTimeAsync(500);
      expect(box.suggestCalls().length).toBe(0);
      expect(box.isShown()).toBe(false);
    });

    it("Escape before any list was shown drops the answer of a fetch an arrow key started", async () => {
      const box = await mountSuggestBox(kind);
      const net = holdAnswers(box);
      box.input.value = "he";
      pressKey(box.input, "ArrowDown");
      pressKey(box.input, "Escape");
      await net.answer("he", ["he1"]);
      expect(box.isShown()).toBe(false);
    });

    it.skipIf(kind !== "header")("submitting the header form inside the debounce cancels the fetch", async () => {
      const box = await mountSuggestBox(kind);
      box.input.value = "he";
      box.input.dispatchEvent(new Event("input"));
      box.form.dispatchEvent(new Event("submit", { cancelable: true }));
      await vi.advanceTimersByTimeAsync(500);
      expect(box.suggestCalls().length).toBe(0);
      expect(box.isShown()).toBe(false);
    });

    it("leaving the box inside the debounce cancels the fetch", async () => {
      const box = await mountSuggestBox(kind);
      box.input.value = "he";
      box.input.dispatchEvent(new Event("input"));
      box.input.dispatchEvent(new Event("blur"));
      await vi.advanceTimersByTimeAsync(500);
      expect(box.suggestCalls().length).toBe(0);
      expect(box.isShown()).toBe(false);
      expect(box.input.getAttribute("aria-expanded")).toBe("false");
    });

    it("leaving the box while the request is in flight: its answer does not open the list", async () => {
      const box = await mountSuggestBox(kind);
      const net = holdAnswers(box);
      box.input.value = "he";
      box.input.dispatchEvent(new Event("input"));
      await vi.advanceTimersByTimeAsync(150);
      box.input.dispatchEvent(new Event("blur"));
      await vi.advanceTimersByTimeAsync(500);
      await net.answer("he", ["he1"]);
      expect(box.isShown()).toBe(false);
    });

    it("an older answer that arrives last does not replace the list of the newer text", async () => {
      const box = await mountSuggestBox(kind);
      const net = holdAnswers(box);
      box.input.value = "he0";
      box.input.dispatchEvent(new Event("input"));
      await vi.advanceTimersByTimeAsync(150);
      box.input.value = "he1";
      box.input.dispatchEvent(new Event("input"));
      await vi.advanceTimersByTimeAsync(150);
      await net.answer("he1", ["he1x"]);
      await net.answer("he0", ["he0x"]);
      expect(shown(box)).toEqual(["he1x"]);
    });

    it("an older answer that arrives while the newer text waits for its debounce is not shown", async () => {
      const box = await mountSuggestBox(kind);
      const net = holdAnswers(box);
      box.input.value = "he0";
      box.input.dispatchEvent(new Event("input"));
      await vi.advanceTimersByTimeAsync(150);
      box.input.value = "he1";
      box.input.dispatchEvent(new Event("input"));
      await net.answer("he0", ["he0x"]);
      expect(shown(box)).toEqual([]);
      await vi.advanceTimersByTimeAsync(150);
      await net.answer("he1", ["he1x"]);
      expect(shown(box)).toEqual(["he1x"]);
    });

    it("a candidate clicked while a request is in flight: its answer does not reopen the list", async () => {
      const box = await mountSuggestBox(kind);
      const net = holdAnswers(box);
      box.input.value = "he";
      box.input.dispatchEvent(new Event("input"));
      await vi.advanceTimersByTimeAsync(150);
      await net.answer("he", ["he1", "he2"]);
      box.input.value = "hel";
      box.input.dispatchEvent(new Event("input"));
      await vi.advanceTimersByTimeAsync(150);
      box.items()[0].dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
      expect(box.input.value).toBe("he1");
      await net.answer("hel", ["hel1"]);
      expect(box.isShown()).toBe(false);
    });
  });

  describe("the typed text and the selected candidate", () => {
    it("typing while a candidate is selected drops the selection and keeps what was typed", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      box.input.value = "sug1x";
      box.input.dispatchEvent(new Event("input"));
      expect(selection(box)).toEqual({ value: "sug1x", active: -1, activedescendant: null });
      await vi.advanceTimersByTimeAsync(150);
      expect(box.input.value).toBe("sug1x");
      expect(selection(box)).toMatchObject({ active: -1 });
    });

    it("a response that replaces the list restores the typed text and clears the selection", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      box.input.value = "hel";
      box.input.dispatchEvent(new Event("input")); // a fetch for "hel" is scheduled
      pressKey(box.input, "ArrowDown");
      expect(box.input.value).toBe("sug1");
      await vi.advanceTimersByTimeAsync(150);
      expect(box.suggestCalls().length).toBe(2);
      expect(selection(box)).toEqual({ value: "hel", active: -1, activedescendant: null });
      expect(box.items().length).toBe(2);
      expect(box.items().map((li) => li.getAttribute("aria-selected"))).toEqual(["false", "false"]);
    });

    it("an empty response restores the typed text and closes the list", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      box.input.value = "hel";
      box.input.dispatchEvent(new Event("input"));
      pressKey(box.input, "ArrowDown");
      box.getMock.mockImplementation(async () => ({ suggest_words: [] }));
      await vi.advanceTimersByTimeAsync(150);
      expect(box.input.value).toBe("hel");
      expect(box.isShown()).toBe(false);
      expect(box.input.hasAttribute("aria-activedescendant")).toBe(false);
    });

    it("a response leaves the box alone when nothing is selected", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      box.input.value = "hex";
      box.input.dispatchEvent(new Event("input"));
      await vi.advanceTimersByTimeAsync(150);
      expect(box.input.value).toBe("hex");
      box.input.value = "hexa";
      box.input.dispatchEvent(new Event("input"));
      box.getMock.mockImplementation(async () => ({ suggest_words: [] }));
      await vi.advanceTimersByTimeAsync(150);
      expect(box.input.value).toBe("hexa");
    });

    it("leaving the box keeps the candidate, even when a response arrives after the blur", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      box.input.value = "hel";
      box.input.dispatchEvent(new Event("input"));
      pressKey(box.input, "ArrowDown");
      box.input.dispatchEvent(new Event("blur"));
      expect(selection(box)).toEqual({ value: "sug1", active: -1, activedescendant: null }); // dropped at once
      await vi.advanceTimersByTimeAsync(500); // the response and the delayed close
      expect(box.input.value).toBe("sug1");
    });
  });

  // The pointer and the keys share one selection (the .active item): whichever was used last wins.
  // The pointer only selects; it never writes a candidate into the box.
  describe("the mouse and the keys share one selection", () => {
    const moveMouseOver = (box, index) => box.items()[index].dispatchEvent(new MouseEvent("mousemove", { bubbles: true }));
    const leaveList = (box) => box.dd.dispatchEvent(new MouseEvent("mouseleave"));

    it("a mouse move over a candidate selects it without touching the box", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      moveMouseOver(box, 1);
      expect(selection(box)).toEqual({ value: "he", active: 1, activedescendant: box.itemId(1) });
      expect(box.items().map((li) => li.getAttribute("aria-selected"))).toEqual(["false", "true"]);

      moveMouseOver(box, 0); // moving to another candidate moves the selection
      expect(selection(box)).toEqual({ value: "he", active: 0, activedescendant: box.itemId(0) });
      expect(box.items().filter((li) => li.classList.contains("active")).length).toBe(1);
      expect(box.items().map((li) => li.getAttribute("aria-selected"))).toEqual(["true", "false"]);
    });

    it("a redrawn list under a resting pointer selects nothing (no mousemove)", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      for (const type of ["mouseover", "mouseenter"]) {
        box.items()[0].dispatchEvent(new MouseEvent(type, { bubbles: true }));
      }
      expect(selection(box)).toEqual({ value: "he", active: -1, activedescendant: null });
    });

    it("ArrowDown and ArrowUp go on from the candidate the mouse selected", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      moveMouseOver(box, 0);
      pressKey(box.input, "ArrowDown");
      expect(selection(box)).toEqual({ value: "sug2", active: 1, activedescendant: box.itemId(1) });
      pressKey(box.input, "ArrowDown"); // past the end: back to the text that was typed before the keys wrote
      expect(selection(box)).toEqual({ value: "he", active: -1, activedescendant: null });

      moveMouseOver(box, 1);
      pressKey(box.input, "ArrowUp");
      expect(selection(box)).toEqual({ value: "sug1", active: 0, activedescendant: box.itemId(0) });
    });

    it("a mouse move after the keys moves the selection and keeps the written candidate and the typed text", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      moveMouseOver(box, 1);
      expect(selection(box)).toEqual({ value: "sug1", active: 1, activedescendant: box.itemId(1) });
      pressKey(box.input, "ArrowDown"); // past the end: the typed text from before the first key comes back
      expect(selection(box)).toEqual({ value: "he", active: -1, activedescendant: null });
    });

    it("Escape after a mouse-only selection closes the list and leaves the box alone", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      moveMouseOver(box, 0);
      const ev = pressKey(box.input, "Escape");
      expect(ev.defaultPrevented).toBe(true);
      expect(box.isShown()).toBe(false);
      expect(box.input.value).toBe("he");
      expect(box.input.hasAttribute("aria-activedescendant")).toBe(false);
    });

    it.each([["ArrowDown", 1], ["ArrowUp", 0]])("%s past the end after a mouse-only selection just unselects, leaving the box alone", async (key, from) => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      moveMouseOver(box, from);
      pressKey(box.input, key);
      expect(selection(box)).toEqual({ value: "he", active: -1, activedescendant: null });
    });

    it.each(["Enter", "Tab"])("%s confirms the candidate the mouse selected", async (key) => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      moveMouseOver(box, 1);
      const ev = pressKey(box.input, key);
      expect(ev.defaultPrevented).toBe(true);
      expect(box.input.value).toBe("sug2");
      expect(box.submitted).toHaveBeenCalledTimes(1);
      expect(box.isShown()).toBe(false);
    });

    it("leaving the list drops a selection the mouse made", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      moveMouseOver(box, 0);
      leaveList(box);
      expect(selection(box)).toEqual({ value: "he", active: -1, activedescendant: null });
      expect(box.items().map((li) => li.getAttribute("aria-selected"))).toEqual(["false", "false"]);
      expect(box.isShown()).toBe(true);
    });

    it("leaving the list keeps a selection the keys made, also when the pointer only passed over it", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      moveMouseOver(box, 0); // already selected: nothing changes hands
      leaveList(box);
      expect(selection(box)).toEqual({ value: "sug1", active: 0, activedescendant: box.itemId(0) });
    });

    it("a key press after a mouse selection makes it a keys' selection that leaving does not drop", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      moveMouseOver(box, 1);
      pressKey(box.input, "ArrowUp");
      leaveList(box);
      expect(selection(box)).toEqual({ value: "sug1", active: 0, activedescendant: box.itemId(0) });
    });

    it("leaving after the mouse took over from the keys unselects but keeps the typed text for the keys", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      moveMouseOver(box, 1);
      leaveList(box);
      expect(selection(box)).toEqual({ value: "sug1", active: -1, activedescendant: null }); // the box is not touched
      pressKey(box.input, "ArrowDown");
      pressKey(box.input, "ArrowDown");
      pressKey(box.input, "ArrowDown"); // past the end: still the text typed before the first key
      expect(selection(box)).toEqual({ value: "he", active: -1, activedescendant: null });
    });

    it("typing drops a mouse selection", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      moveMouseOver(box, 0);
      box.input.value = "hex";
      box.input.dispatchEvent(new Event("input"));
      expect(selection(box)).toEqual({ value: "hex", active: -1, activedescendant: null });
    });

    it("a click on a candidate after the pointer moved over others confirms the clicked one", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      moveMouseOver(box, 0);
      moveMouseOver(box, 1);
      box.items()[0].dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
      expect(box.input.value).toBe("sug1");
      expect(box.submitted).toHaveBeenCalledTimes(1);
      expect(box.isShown()).toBe(false);
      expect(box.input.hasAttribute("aria-activedescendant")).toBe(false);
      expect(box.items().some((li) => li.classList.contains("active"))).toBe(false);
    });

    it("Escape after the mouse took over from the keys and left the list restores the typed text", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      pressKey(box.input, "ArrowDown");
      moveMouseOver(box, 1);
      leaveList(box);
      pressKey(box.input, "Escape");
      expect(box.input.value).toBe("he");
      expect(box.isShown()).toBe(false);
    });

    it("Enter confirms a mouse-only selection (nothing was selected by the keys)", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      moveMouseOver(box, 1);
      const ev = pressKey(box.input, "Enter");
      expect(ev.defaultPrevented).toBe(true);
      expect(box.input.value).toBe("sug2");
      expect(box.submitted).toHaveBeenCalledTimes(1);
      expect(box.isShown()).toBe(false);
    });

    it("a response that redraws the list drops a mouse selection and leaves the box alone", async () => {
      const box = await mountSuggestBox(kind);
      await typeAndShow(box, "he");
      moveMouseOver(box, 0);
      box.input.value = "hel";
      box.input.dispatchEvent(new Event("input")); // typing drops it; a fetch is scheduled
      moveMouseOver(box, 1); // the old list is still on screen
      await vi.advanceTimersByTimeAsync(150);
      expect(selection(box)).toEqual({ value: "hel", active: -1, activedescendant: null });
    });
  });
});

describe("attachSuggest — arrow keys, input-specific", () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => vi.useRealTimers());

  function mountPlain(opts) {
    mountBody('<form><input id="sg"><ul id="sgd" class="d-none"></ul></form>');
    const input = document.getElementById("sg");
    const dd = document.getElementById("sgd");
    const submitted = vi.fn();
    document.querySelector("form").addEventListener("submit", submitted);
    api.get.mockResolvedValue({ suggest_words: [{ text: "sug1" }, { text: "sug2" }] });
    attachSuggest(input, dd, opts);
    return { input, dd, submitted };
  }

  it("renders every candidate unselected (aria-selected=false)", async () => {
    const { input, dd } = mountPlain();
    input.value = "he";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    expect([...dd.querySelectorAll("li")].map((li) => li.getAttribute("aria-selected"))).toEqual(["false", "false"]);
  });

  it("Enter and Tab on a selected candidate only fill the box without submitOnSelect", async () => {
    const { input, dd, submitted } = mountPlain();
    input.value = "he";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    pressKey(input, "ArrowDown");
    const enter = pressKey(input, "Enter");
    expect(enter.defaultPrevented).toBe(true); // the form is not submitted by the Enter either
    expect(input.value).toBe("sug1");
    expect(dd.classList.contains("d-none")).toBe(true);

    input.value = "he";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    pressKey(input, "ArrowUp");
    const tab = pressKey(input, "Tab");
    expect(tab.defaultPrevented).toBe(true);
    expect(input.value).toBe("sug2");
    expect(submitted).not.toHaveBeenCalled();
  });

  it("uses the lang getter for a fetch an arrow key starts", async () => {
    const { input } = mountPlain({ lang: () => ["ja"] });
    input.value = "he";
    pressKey(input, "ArrowDown");
    await vi.advanceTimersByTimeAsync(0);
    expect(api.get.mock.calls.find((c) => c[0] === "/suggest-words")[1].lang).toEqual(["ja"]);
  });
});

// attach() has a module-level `attached` guard, so its body runs exactly once
// for the whole test module. All the wiring it installs is therefore exercised
// inside this single test (subsequent resetDom() calls drop the wired elements).
describe("attach — wiring", () => {
  afterEach(() => vi.useRealTimers());

  const ATTACH_FIXTURE = `
    <form id="search-form">
      <input id="query">
      <button id="searchButton" type="button"></button>
    </form>
    <ul id="suggest-dropdown" class="d-none"></ul>
    <div id="home-view"></div>
    <input id="contentQuery">
    <input id="queryId"><input id="rt">
    <button id="searchOptionsClearButton"></button>
    <div id="searchOptions"><button type="submit">go</button></div>
    <input id="geo-lat"><input id="geo-lon"><input id="geo-distance">
    <div id="popular-words" class="d-none"></div>
    <div id="search-loading" class="d-none"></div>
    <div id="search-error" class="d-none"></div>
    <div id="results-warning" class="d-none"></div>
    <div id="results-status"></div>
    <div id="similar-doc-banner" class="d-none"></div>
    <ul id="results"></ul>
    <div id="results-meta"></div>
    <div id="empty-state" class="d-none"><span id="empty-did-not-match"></span></div>
    <div id="results-popular-words" class="d-none"></div>
    <nav id="subfooter" class="d-none"><ul id="pagination"></ul></nav>
    <div id="facet-body" class="d-none"></div>
    <div id="facet-body-mobile"></div>
    <div id="facet-toggle-wrap"></div>
    <div id="active-chips" class="d-none"></div>
    <ul id="current-filters"></ul>
    <ul id="options-bar"></ul>
    <div id="related-queries" class="d-none"></div>
    <div id="related-content" class="d-none"></div>
    <select id="sortSearchOption"></select>
    <select id="numSearchOption"></select>
    <select id="langSearchOption"></select>
    <fieldset id="labelSearchOptionFieldset"><select id="labelSearchOption"></select></fieldset>
  `;

  it("wires the header form, drawer buttons, facet clear and header suggest", async () => {
    vi.useFakeTimers();
    api.getConfig.mockReturnValue(FULL_CFG);
    installApiDispatch();
    setLocation("/"); // no q → attach() populates the input from nothing
    mountBody(ATTACH_FIXTURE);

    attach();
    await vi.advanceTimersByTimeAsync(0); // flush renderSearchOptions

    // attach() populated the option selects from config.
    expect(document.getElementById("numSearchOption").options.length).toBe(3);
    // The home view fetches the popular words itself; attach() asks for none.
    expect(api.get.mock.calls.filter((c) => c[0] === "/popular-words").length).toBe(0);

    // 1. Header form submit → navigate to search?q=..., syncs inputs.
    // The drawer's labels ride along; a legacy URL's collapse_group and as.* conditions do not.
    setLocation("/search?q=old&collapse_group=h1&as.q=legacy&fields.label=lblB&start=100&offset=90");
    document.getElementById("labelSearchOption").value = "lblA";
    document.getElementById("query").value = "hello";
    document.getElementById("search-form").dispatchEvent(new Event("submit", { cancelable: true }));
    expect(navigate).toHaveBeenCalled();
    const headerTarget = navigate.mock.calls.at(-1)[0];
    expect(headerTarget).toContain("q=hello");
    const headerParams = new URLSearchParams(headerTarget.slice(headerTarget.indexOf("?") + 1));
    expect(headerParams.getAll("fields.label")).toEqual(["lblA"]);
    expect(headerParams.has("collapse_group")).toBe(false);
    expect(headerParams.has("as.q")).toBe(false);
    // A new query starts on the first page: neither start nor the old query's offset rides along.
    expect(headerParams.has("start")).toBe(false);
    expect(headerParams.has("offset")).toBe(false);
    setLocation("/");
    expect(document.getElementById("contentQuery").value).toBe("hello");
    // The button is not disabled after a search: a disabled default button would stop Enter in the box.
    expect(document.getElementById("searchButton").disabled).toBe(false);

    // 2. Drawer "Clear" button → resets the option selects (no re-search).
    const numSel = document.getElementById("numSearchOption");
    numSel.selectedIndex = 2;
    document.getElementById("searchOptionsClearButton").click();
    expect(numSel.selectedIndex).toBe(0);

    // 3. Drawer "Search" button → navigate using the home query (home-view visible).
    navigate.mockClear();
    document.getElementById("contentQuery").value = "drawerq";
    document.querySelector('#searchOptions button[type="submit"]').click();
    expect(navigate).toHaveBeenCalled();
    expect(navigate.mock.calls.at(-1)[0]).toContain("q=drawerq");

    // 3b. On the results view, changing the sort from the drawer keeps the URL's ex_q
    // clauses (a sidebar label facet and a facet query view) instead of dropping them.
    setLocation("/search?q=fess&ex_q=label%3AlblA&ex_q=filetype%3Ahtml&start=20");
    document.getElementById("home-view").setAttribute("hidden", "");
    document.getElementById("query").value = "fess";
    document.getElementById("sortSearchOption").value = "last_modified.desc";
    navigate.mockClear();
    document.querySelector('#searchOptions button[type="submit"]').click();
    const drawerTarget = navigate.mock.calls.at(-1)[0];
    const drawerParams = new URLSearchParams(drawerTarget.slice(drawerTarget.indexOf("?") + 1));
    expect(drawerParams.get("q")).toBe("fess");
    expect(drawerParams.get("sort")).toBe("last_modified.desc");
    expect(drawerParams.getAll("ex_q")).toEqual(["label:lblA", "filetype:html"]);
    expect(drawerParams.has("start")).toBe(false);
    document.getElementById("home-view").removeAttribute("hidden");
    setLocation("/");

    // 4. Header suggest: typing renders items after the 150ms debounce.
    const input = document.getElementById("query");
    input.value = "he";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    const dropdown = document.getElementById("suggest-dropdown");
    expect(dropdown.querySelectorAll(".list-group-item").length).toBe(2);
    expect(dropdown.classList.contains("d-none")).toBe(false);

    // 5. ArrowDown highlights the first item; Escape collapses the dropdown. While an IME
    // composition is open (isComposing, or keyCode 229 as Safari reports the committing Enter)
    // the arrow keys pick a candidate and Enter commits the text: the suggest leaves them alone.
    input.dispatchEvent(new KeyboardEvent("keydown", { key: "ArrowDown", isComposing: true, bubbles: true }));
    input.dispatchEvent(new KeyboardEvent("keydown", { key: "ArrowDown", keyCode: 229, bubbles: true }));
    expect(dropdown.querySelector(".list-group-item.active")).toBeNull();
    input.dispatchEvent(new KeyboardEvent("keydown", { key: "ArrowDown", bubbles: true }));
    expect(dropdown.querySelector(".list-group-item.active")).not.toBeNull();
    expect(input.getAttribute("aria-activedescendant")).toBe("query-suggest-0");
    navigate.mockClear();
    for (const init of [{ isComposing: true }, { keyCode: 229 }]) {
      const commit = new KeyboardEvent("keydown", { key: "Enter", bubbles: true, cancelable: true, ...init });
      input.dispatchEvent(commit);
      expect(commit.defaultPrevented).toBe(false);
    }
    expect(navigate).not.toHaveBeenCalled();
    expect(input.value).toBe("sug1"); // the arrow wrote the candidate; the IME keys changed nothing
    expect(input.getAttribute("aria-activedescendant")).toBe("query-suggest-0");
    input.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", bubbles: true }));
    expect(dropdown.classList.contains("d-none")).toBe(true);

    // 6. Dropdown mousedown selects the item and submits the header form.
    input.value = "he";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    navigate.mockClear();
    dropdown.querySelector(".list-group-item").dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
    expect(input.value).toBe("sug1");
    expect(navigate).toHaveBeenCalled(); // submit handler navigated
  });

  it("header form: a double submit of the same search runs once, another query right after it runs", async () => {
    // attach() wires once per module instance, so this case runs against a fresh one.
    vi.useFakeTimers();
    vi.setSystemTime(Date.UTC(2032, 0, 1));
    vi.resetModules();
    const freshApi = await import("../../../../main/webapp/themes/bootstrap/assets/api.js");
    const freshRouter = await import("../../../../main/webapp/themes/bootstrap/assets/router.js");
    const fresh = await import("../../../../main/webapp/themes/bootstrap/assets/search.js");
    freshApi.getConfig.mockReturnValue(null);
    freshApi.get.mockImplementation(async () => ({}));
    setLocation("/search?q=old");
    mountBody(ATTACH_FIXTURE);
    fresh.attach();
    const form = document.getElementById("search-form");
    const box = document.getElementById("query");
    const submit = () => form.dispatchEvent(new Event("submit", { cancelable: true }));

    box.value = "foo";
    submit();
    expect(freshRouter.navigate).toHaveBeenCalledTimes(1);
    expect(freshRouter.navigate).toHaveBeenLastCalledWith("search?q=foo");

    setLocation("/search?q=foo"); // the router has pushed it
    vi.advanceTimersByTime(100);
    submit(); // double click / held Enter
    expect(freshRouter.navigate).toHaveBeenCalledTimes(1);

    box.value = "bar"; // another query right after the first search is searched
    submit();
    expect(freshRouter.navigate).toHaveBeenCalledTimes(2);
    expect(freshRouter.navigate).toHaveBeenLastCalledWith("search?q=bar");
    expect(document.getElementById("searchButton").disabled).toBe(false);

    setLocation("/search?q=bar");
    vi.advanceTimersByTime(3000); // the same search once the window is over runs again
    submit();
    expect(freshRouter.navigate).toHaveBeenCalledTimes(3);
    vi.useRealTimers();
  });

  it("is idempotent — a second attach() call is a quiet no-op", () => {
    expect(() => attach()).not.toThrow();
  });

  it("does not request /popular-words on the empty state when features.popular_word is false", async () => {
    // attach() wires once per module instance, so this case runs against a fresh one.
    vi.resetModules();
    const freshApi = await import("../../../../main/webapp/themes/bootstrap/assets/api.js");
    const fresh = await import("../../../../main/webapp/themes/bootstrap/assets/search.js");
    freshApi.getConfig.mockReturnValue({ ...FULL_CFG, features: { ...FULL_CFG.features, popular_word: false } });
    freshApi.get.mockImplementation(async (path) => (path === "/popular-words" ? { popular_words: ["alpha"] } : {}));
    setLocation("/");
    mountBody(ATTACH_FIXTURE);

    fresh.attach();
    await settle();

    expect(freshApi.get.mock.calls.filter((c) => c[0] === "/popular-words").length).toBe(0);
    expect(document.getElementById("popular-words").classList.contains("d-none")).toBe(true);
  });
});

// The header's suggest as attach() wires it: the filters it sends, the one search a confirmed
// candidate runs, and the requests that a submit or a route change must drop. attach() wires once per
// module instance, so every case runs against a fresh one.
describe("header suggest — wiring into attach()", () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => vi.useRealTimers());

  async function mountHeader() {
    vi.resetModules();
    const freshApi = await import("../../../../main/webapp/themes/bootstrap/assets/api.js");
    const freshRouter = await import("../../../../main/webapp/themes/bootstrap/assets/router.js");
    const fresh = await import("../../../../main/webapp/themes/bootstrap/assets/search.js");
    freshApi.getConfig.mockReturnValue(null);
    const requests = [];
    freshApi.get.mockImplementation((path, params) => {
      if (path !== "/suggest-words") return Promise.resolve({});
      return new Promise((resolve) => requests.push({
        params,
        resolve: (words) => resolve({ suggest_words: words.map((text) => ({ text })) }),
      }));
    });
    setLocation("/");
    mountBody('<form id="search-form"><input id="query" type="search"><button id="searchButton" type="submit"></button>'
      + '<ul id="suggest-dropdown" class="d-none"></ul></form>');
    fresh.attach();
    return {
      fresh,
      requests,
      navigate: freshRouter.navigate,
      form: document.getElementById("search-form"),
      input: document.getElementById("query"),
      dd: document.getElementById("suggest-dropdown"),
      texts: () => [...document.querySelectorAll("#suggest-dropdown .candidate-text")].map((el) => el.textContent),
    };
  }
  const submitForm = (form) => form.dispatchEvent(new Event("submit", { cancelable: true }));
  const changeRoute = (path) => {
    setLocation(path);
    document.dispatchEvent(new CustomEvent("fess:route:change", { detail: { path } }));
  };
  const typeIn = async (input, text, waitMs = 150) => {
    input.value = text;
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(waitMs);
  };
  const clickCandidate = (dd, i) =>
    dd.querySelectorAll("li")[i].dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));

  it("sends the current language and label of the search state, read again for every request", async () => {
    const h = await mountHeader();
    h.fresh._state.lang = ["ja"];
    h.fresh._state.fields = { label: ["lblA"] };
    await typeIn(h.input, "he");
    expect(h.requests[0].params).toMatchObject({ q: "he", num: 10, lang: ["ja"], label: ["lblA"] });

    h.fresh._state.lang = ["en", "fr"];
    h.fresh._state.fields = { label: ["lblB", "lblC"] };
    await typeIn(h.input, "hel");
    expect(h.requests[1].params).toMatchObject({ q: "hel", lang: ["en", "fr"], label: ["lblB", "lblC"] });
  });

  it("sends neither lang nor label while the state has none", async () => {
    const h = await mountHeader();
    h.fresh._state.lang = [];
    h.fresh._state.fields = {};
    await typeIn(h.input, "he");
    expect(h.requests[0].params).not.toHaveProperty("lang");
    expect(h.requests[0].params).not.toHaveProperty("label");
  });

  describe("a confirmed candidate runs the search once", () => {
    async function withCandidates() {
      const h = await mountHeader();
      await typeIn(h.input, "he");
      h.requests[0].resolve(["sug1", "sug2"]);
      await vi.advanceTimersByTimeAsync(0);
      expect(h.texts()).toEqual(["sug1", "sug2"]);
      return h;
    }

    it("on a click", async () => {
      const h = await withCandidates();
      clickCandidate(h.dd, 1);
      await vi.advanceTimersByTimeAsync(1000);
      expect(h.navigate).toHaveBeenCalledTimes(1);
      expect(h.navigate).toHaveBeenCalledWith("search?q=sug2");
      expect(h.input.value).toBe("sug2");
      expect(h.requests).toHaveLength(1); // confirming does not ask for suggestions of the chosen text
    });

    it.each(["Enter", "Tab"])("on %s after the arrow key selected it", async (confirmKey) => {
      const h = await withCandidates();
      pressKey(h.input, "ArrowDown");
      const ev = pressKey(h.input, confirmKey);
      expect(ev.defaultPrevented).toBe(true);
      await vi.advanceTimersByTimeAsync(1000);
      expect(h.navigate).toHaveBeenCalledTimes(1);
      expect(h.navigate).toHaveBeenCalledWith("search?q=sug1");
    });

    it("on Enter with nothing selected only the form's own submit runs, not a second one from the suggest", async () => {
      const h = await withCandidates();
      pressKey(h.input, "Enter"); // the browser would now submit the form: nothing from the suggest
      expect(h.navigate).not.toHaveBeenCalled();
      submitForm(h.form); // that submit
      expect(h.navigate).toHaveBeenCalledTimes(1);
    });
  });

  describe.each([
    ["the form is submitted", ({ form }) => submitForm(form)],
    ["the route changes from a results page to the home page", () => changeRoute("/")],
    ["the route changes to the advanced search (/search/advance)", () => changeRoute("/search/advance")],
    ["the route changes to the advanced search (/advance)", () => changeRoute("/advance")],
    ["the route changes to another results page", () => changeRoute("/search?q=other")],
  ])("when %s", (_what, leave) => {
    it("the request that typing only scheduled is never made", async () => {
      const h = await mountHeader();
      setLocation("/search?q=old");
      await typeIn(h.input, "he", 100);
      leave(h);
      await vi.advanceTimersByTimeAsync(1000);
      expect(h.requests).toHaveLength(0);
      expect(h.dd.classList.contains("d-none")).toBe(true);
    });

    it("the answer of a request in flight does not open the list", async () => {
      const h = await mountHeader();
      setLocation("/search?q=old");
      await typeIn(h.input, "he");
      expect(h.requests).toHaveLength(1);
      leave(h);
      h.requests[0].resolve(["late"]);
      await vi.advanceTimersByTimeAsync(1000);
      expect(h.dd.children.length).toBe(0);
      expect(h.dd.classList.contains("d-none")).toBe(true);
      expect(h.input.hasAttribute("aria-activedescendant")).toBe(false);
    });

    it("closes a list that is open, and the box suggests again afterwards", async () => {
      const h = await mountHeader();
      await typeIn(h.input, "he");
      h.requests[0].resolve(["sug1"]);
      await vi.advanceTimersByTimeAsync(0);
      expect(h.texts()).toEqual(["sug1"]);
      leave(h);
      expect(h.dd.children.length).toBe(0);
      expect(h.input.getAttribute("aria-expanded")).toBe("false");

      await typeIn(h.input, "hel");
      h.requests[1].resolve(["sug2"]);
      await vi.advanceTimersByTimeAsync(0);
      expect(h.texts()).toEqual(["sug2"]);
    });
  });

  it("attach() called twice still wires the box once: one input makes one request and one list", async () => {
    const h = await mountHeader();
    h.fresh.attach();
    await typeIn(h.input, "he");
    expect(h.requests).toHaveLength(1);
    h.requests[0].resolve(["sug1", "sug2"]);
    await vi.advanceTimersByTimeAsync(0);
    expect(h.texts()).toEqual(["sug1", "sug2"]);
    pressKey(h.input, "ArrowDown");
    pressKey(h.input, "Enter");
    expect(h.navigate).toHaveBeenCalledTimes(1);
  });
});

describe("runFromUrl — facet selections in the URL", () => {
  const searchParams = () => api.get.mock.calls.filter((c) => c[0] === "/search").at(-1)[1];

  beforeEach(() => {
    api.getConfig.mockReturnValue(FULL_CFG);
    installApiDispatch();
    mountBody(SEARCH_FIXTURE);
  });

  it("restores label and facet-query selections as active facets and keeps other clauses", async () => {
    setLocation("/search?q=foo&ex_q=label%3AlblB&ex_q=filetype%3Ahtml&ex_q=timestamp%3A%5Bnow%2Fd-1d+TO+*%5D");
    runFromUrl();
    await settle();
    expect(_state.facets).toEqual({ label: ["lblB"] });
    expect(_state.facetQueries).toEqual(["filetype:html"]);
    expect(_state.exQ).toEqual(["timestamp:[now/d-1d TO *]"]);
    expect(searchParams()["ex_q"]).toEqual(["label:lblB", "filetype:html", "timestamp:[now/d-1d TO *]"]);
    const active = [...document.querySelectorAll("#facet-body li.list-group-item.active")].map((li) => li.textContent);
    expect(active.some((txt) => txt.startsWith("Label B"))).toBe(true);
    expect(active.length).toBe(2);
  });

  it("removes a restored facet when it is clicked, in the request and in the URL", async () => {
    setLocation("/search?q=foo&ex_q=label%3AlblB");
    runFromUrl();
    await settle();
    [...document.querySelectorAll("#facet-body li.list-group-item.active a")].find((a) => a.textContent.startsWith("Label B")).click();
    await settle();
    expect(_state.facets.label).toEqual([]);
    expect(searchParams()).not.toHaveProperty("ex_q");
    expect(new URLSearchParams(location.search).has("ex_q")).toBe(false);
  });

  it("runs a search for a URL carrying only a facet selection", async () => {
    setLocation("/search?ex_q=label%3AlblA");
    runFromUrl();
    await settle();
    expect(navigate).not.toHaveBeenCalled();
    expect(searchParams()["ex_q"]).toEqual(["label:lblA"]);
  });

  it("sends a repeated clause once", async () => {
    setLocation("/search?q=foo&ex_q=label%3AlblA&ex_q=label%3AlblA");
    runFromUrl();
    await settle();
    expect(searchParams()["ex_q"]).toEqual(["label:lblA"]);
  });
});

describe("runFromUrl — default labels, sort and page size", () => {
  const DEFAULTS_CFG = {
    ...FULL_CFG,
    default_label_values: ["lblA"],
    default_sort: "last_modified.desc",
    page_size_default: 20,
    page_size_max: 100,
    num_options: [10, 20, 50],
  };
  const searchParams = () => api.get.mock.calls.find((c) => c[0] === "/search")[1];

  beforeEach(() => {
    api.getConfig.mockReturnValue(DEFAULTS_CFG);
    installApiDispatch();
    mountBody(SEARCH_FIXTURE);
  });

  it("applies the default labels and sort when the URL names none, and shows them in the drawer", async () => {
    setLocation("/search?q=foo");
    runFromUrl();
    await settle();
    expect(searchParams()["fields.label"]).toEqual(["lblA"]);
    expect(searchParams().sort).toBe("last_modified.desc");
    expect(document.getElementById("labelSearchOption").value).toBe("lblA");
    expect(document.getElementById("sortSearchOption").value).toBe("last_modified.desc");
  });

  it("keeps the labels and sort the URL names", async () => {
    setLocation("/search?q=foo&fields.label=lblB&sort=score.desc");
    runFromUrl();
    await settle();
    expect(searchParams()["fields.label"]).toEqual(["lblB"]);
    expect(searchParams().sort).toBe("score.desc");
  });

  it("adds no default label when the URL has an empty fields.label", async () => {
    setLocation("/search?q=foo&fields.label=");
    runFromUrl();
    await settle();
    expect(searchParams()).not.toHaveProperty(["fields.label"]);
  });

  it("narrows the search with a label facet click instead of adding the label to the defaults", async () => {
    setLocation("/search?q=foo");
    runFromUrl();
    await settle();
    api.get.mockClear();
    const facetLink = [...document.querySelectorAll("#facet-body li.list-group-item a")]
      .find((a) => a.textContent.startsWith("Label B"));
    facetLink.click();
    await settle();
    // JSP parity (searchResults.jsp): a facet link adds ex_q=label:<value>, which ANDs.
    expect(searchParams()["fields.label"]).toEqual(["lblA"]);
    expect(searchParams()["ex_q"]).toContain("label:lblB");
  });

  it("does not turn an empty search into a search by applying defaults", () => {
    setLocation("/search?sort=");
    runFromUrl();
    expect(navigate).toHaveBeenCalledWith("./", { replace: true });
    expect(api.get).not.toHaveBeenCalled();
  });

  it("remembers an explicit num for the tab and uses it when the URL has none", async () => {
    setLocation("/search?q=a&num=50");
    runFromUrl();
    await settle();
    expect(sessionStorage.getItem("fess.search.num")).toBe("50");
    api.get.mockClear();
    setLocation("/search?q=b");
    runFromUrl();
    await settle();
    expect(searchParams().num).toBe(50);
  });

  it("starts from page_size_default when nothing is remembered", async () => {
    setLocation("/search?q=a");
    runFromUrl();
    await settle();
    expect(searchParams().num).toBe(20);
  });
});

describe("initialNum / forgetNum", () => {
  const CFG = { page_size_default: 20, page_size_max: 100, num_options: [10, 20, 50] };

  it.each([
    ["50", 50],   // an offered size
    ["30", 20],   // rounded down to an offered size
    ["500", 50],  // capped at page_size_max, then rounded down
    ["5", 10],    // below every offered size → the smallest
    ["abc", 20],  // unreadable → page_size_default
    ["0", 20],    // not positive → page_size_default
  ])("turns a remembered %s into %i", (stored, expected) => {
    api.getConfig.mockReturnValue(CFG);
    sessionStorage.setItem("fess.search.num", stored);
    expect(initialNum()).toBe(expected);
  });

  it("caps a remembered size at page_size_max when no num options are offered", () => {
    api.getConfig.mockReturnValue({ page_size_default: 20, page_size_max: 100 });
    sessionStorage.setItem("fess.search.num", "300");
    expect(initialNum()).toBe(100);
  });

  it("falls back to 10 without config", () => {
    api.getConfig.mockReturnValue(null);
    expect(initialNum()).toBe(10);
  });

  it("forgetNum() drops the remembered size", () => {
    api.getConfig.mockReturnValue(CFG);
    sessionStorage.setItem("fess.search.num", "50");
    forgetNum();
    expect(sessionStorage.getItem("fess.search.num")).toBeNull();
    expect(initialNum()).toBe(20);
  });
});

describe("clearSearchState — home defaults", () => {
  it("pre-selects the default labels, sort and page size", () => {
    api.getConfig.mockReturnValue({
      ...FULL_CFG,
      default_label_values: ["lblA"],
      default_sort: "last_modified.desc",
      page_size_default: 20,
    });
    mountBody(SEARCH_FIXTURE);
    sessionStorage.setItem("fess.search.num", "50");

    clearSearchState();

    expect(_state.num).toBe(50);
    expect(_state.sort).toBe("last_modified.desc");
    expect(_state.fields).toEqual({ label: ["lblA"] });
    expect(document.getElementById("numSearchOption").value).toBe("50");
    expect(document.getElementById("sortSearchOption").value).toBe("last_modified.desc");
    expect(document.getElementById("labelSearchOption").value).toBe("lblA");
  });
});

describe("renderCurrentFilters — default page size", () => {
  it("shows no page-size badge for page_size_default", async () => {
    api.getConfig.mockReturnValue({ ...FULL_CFG, page_size_default: 20 });
    installApiDispatch();
    mountBody(SEARCH_FIXTURE);
    _state.q = "foo";
    _state.num = 20;
    await runSearch();
    await settle();
    expect(document.getElementById("current-filters").textContent).not.toContain("search.num_format");
  });
});

describe("runFromUrl — legacy JSP parameters", () => {
  const searchParams = () => api.get.mock.calls.find((c) => c[0] === "/search")[1];

  beforeEach(() => {
    api.getConfig.mockReturnValue(FULL_CFG);
    installApiDispatch();
    mountBody(SEARCH_FIXTURE);
  });

  it("passes collapse_group and as.* from the URL to the search API", async () => {
    setLocation("/search?q=foo&collapse_group=abc&as.q=bar&as.filetype=pdf&as.filetype=html&as.nq=");
    runFromUrl();
    await settle();
    expect(searchParams().collapse_group).toBe("abc");
    expect(searchParams()["as.q"]).toEqual(["bar"]);
    expect(searchParams()["as.filetype"]).toEqual(["pdf", "html"]);
    expect(Object.keys(searchParams())).not.toContain("as.nq");
  });

  it("runs a search for an advanced-search condition without a keyword", async () => {
    setLocation("/search?as.epq=exact%20phrase");
    runFromUrl();
    await settle();
    expect(navigate).not.toHaveBeenCalled();
    expect(searchParams()["as.epq"]).toEqual(["exact phrase"]);
  });

  it("goes home for as.occt alone, which only narrows a search", () => {
    setLocation("/search?as.occt=title");
    runFromUrl();
    expect(navigate).toHaveBeenCalledWith("./", { replace: true });
    expect(api.get).not.toHaveBeenCalled();
  });

  it("drops collapse_group and as.* once the URL has none", async () => {
    setLocation("/search?q=foo&collapse_group=abc&as.q=bar");
    runFromUrl();
    await settle();
    api.get.mockClear();
    setLocation("/search?q=next");
    runFromUrl();
    await settle();
    expect(Object.keys(searchParams())).not.toContain("collapse_group");
    expect(Object.keys(searchParams()).filter((k) => k.startsWith("as."))).toEqual([]);
  });
});

// Kept last: vi.resetModules() below must not disturb the statically imported suites above.
describe("buildResultCard — owner / last modifier values", () => {
  it("interpolates the value and joins an array with \", \"", async () => {
    vi.resetModules(); // fresh, seedable i18n singleton (api/router stay mocked via vi.mock)
    const i18n = await import("../../../../main/webapp/themes/bootstrap/assets/i18n.js");
    installFetch(async () => jsonResponse({
      "result.owner": "Owner: {name}",
      "result.last_modifier": "Last modified by: {name}",
    }));
    Object.defineProperty(navigator, "language", { value: "en", configurable: true });
    await i18n.init();
    const fresh = await import("../../../../main/webapp/themes/bootstrap/assets/search.js");

    const text = fresh.buildResultCard(
      { doc_id: "d1", title: "T", url: "https://e.com", owner: "CORP alice", last_modifier: ["Taro Yamada", "<b>bob</b>"] }, "q", 1)
      .querySelector(".info").textContent;
    expect(text).toContain("Owner: CORP alice");
    expect(text).toContain("Last modified by: Taro Yamada, <b>bob</b>");

    vi.unstubAllGlobals();
  });
});
