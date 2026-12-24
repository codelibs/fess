// SPDX-License-Identifier: Apache-2.0
// Behavioural tests for the bundled bootstrap theme's formatting/sanitizing
// utilities. These import and execute the real, shipped format.js. sanitizeHtml
// returns a DocumentFragment (not a string), so it is serialised through a
// detached <div> to inspect the resulting markup — exactly how callers append it.

import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { describe, it, expect } from "vitest";
import {
  escapeHtml,
  formatFileSize,
  formatDate,
  isSafeHref,
  sanitizeHtml,
  sanitizeAdminHtml,
  renderHighlightedSnippet,
  renderSnippetText,
  base64urlToBuffer,
  bufferToBase64url,
} from "../../../../main/webapp/themes/bootstrap/assets/format.js";

/** Serialise the DocumentFragment sanitizeHtml() returns into an HTML string. */
const clean = (html) => {
  const host = document.createElement("div");
  host.appendChild(sanitizeHtml(html));
  return host.innerHTML;
};

/** Serialise the DocumentFragment sanitizeAdminHtml() returns into an HTML string. */
const cleanAdmin = (html) => {
  const host = document.createElement("div");
  host.appendChild(sanitizeAdminHtml(html));
  return host.innerHTML;
};

describe("escapeHtml", () => {
  it("escapes all five HTML metacharacters", () => {
    expect(escapeHtml("<a href=\"x\">&'</a>")).toBe(
      "&lt;a href=&quot;x&quot;&gt;&amp;&#39;&lt;/a&gt;"
    );
  });

  it("returns empty string for null/undefined", () => {
    expect(escapeHtml(null)).toBe("");
    expect(escapeHtml(undefined)).toBe("");
  });
});

describe("formatFileSize", () => {
  it.each([
    [0, "0 bytes"],
    [1, "1 byte"],
    [1023, "1,023 bytes"],
    [1024, "1.0 kB"],
    [1048576, "1.0 MB"],
  ])("formats %d bytes as %s", (bytes, expected) => {
    expect(formatFileSize(bytes)).toBe(expected);
  });

  it.each([
    ["ja", 578, "578 バイト"],
    ["ru", 578, "578 байт"],
    ["tr", 578, "578 bayt"],
    ["de", 1536, "1,5 kB"],
    ["pl", 578, "578 bajtów"],
  ])("localises the unit and number for %s: %d → %s", (locale, bytes, expected) => {
    expect(formatFileSize(bytes, locale)).toBe(expected);
  });

  it("falls back to English for an invalid locale tag", () => {
    expect(formatFileSize(578, "not a tag!")).toBe("578 bytes");
  });

  it("returns empty string for invalid or negative input", () => {
    expect(formatFileSize(null)).toBe("");
    expect(formatFileSize("")).toBe("");
    expect(formatFileSize("abc")).toBe("");
    expect(formatFileSize(-1)).toBe("");
  });
});

describe("formatDate", () => {
  it("formats an ISO string as YYYY-MM-DD HH:MM in local time", () => {
    // Construct the expectation from the same Date the code uses so the test is
    // independent of the runner's timezone.
    const d = new Date("2026-07-17T09:05:00");
    const pad = (x) => String(x).padStart(2, "0");
    const expected =
      `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ` +
      `${pad(d.getHours())}:${pad(d.getMinutes())}`;
    expect(formatDate("2026-07-17T09:05:00")).toBe(expected);
  });

  it("returns empty string for empty or invalid input", () => {
    expect(formatDate("")).toBe("");
    expect(formatDate(null)).toBe("");
    expect(formatDate("not-a-date")).toBe("");
  });
});

describe("isSafeHref", () => {
  it.each(["https://example.com", "http://example.com", "mailto:a@b.com", "/relative/path", "#frag"])(
    "accepts %s",
    (href) => expect(isSafeHref(href)).toBe(true)
  );

  it.each([
    "javascript:alert(1)",
    "java\tscript:alert(1)", // tab-obfuscated scheme must still be rejected
    "data:text/html,<script>alert(1)</script>",
    "vbscript:msgbox(1)",
    "http://%", // malformed: new URL() throws, so the catch branch returns false
    "",
  ])("rejects %s", (href) => expect(isSafeHref(href)).toBe(false));

  it("rejects non-string input", () => {
    expect(isSafeHref(null)).toBe(false);
    expect(isSafeHref(undefined)).toBe(false);
  });
});

describe("sanitizeHtml: allowed markup (replaces test_formatJs_sanitizerAllowsHr)", () => {
  it("keeps <hr>", () => {
    expect(clean("<hr>")).toBe("<hr>");
  });

  it("keeps safe structural markup", () => {
    expect(clean("<p>text</p>")).toBe("<p>text</p>");
    expect(clean("<ul><li>a</li></ul>")).toBe("<ul><li>a</li></ul>");
  });

  it("unwraps a disallowed inline tag but keeps its text", () => {
    // <b> is not in ALLOWED_TAGS (only STRONG/EM are), so it is unwrapped.
    expect(clean("<p><b>bold</b></p>")).toBe("<p>bold</p>");
  });
});

describe("sanitizeHtml: DROP_WITH_CONTENT drops the whole subtree (replaces test_formatJs_sanitizerDropsRawTextElementsWithContent)", () => {
  const DROPPED = [
    "IFRAME", "NOEMBED", "NOFRAMES", "PLAINTEXT", "SCRIPT",
    "STYLE", "TEXTAREA", "TITLE", "XMP", "NOSCRIPT", "TEMPLATE",
  ];
  it.each(DROPPED)("%s: the element and its content are both removed", (tag) => {
    const t = tag.toLowerCase();
    const out = clean(`<div>KEEP<${t}>EVIL</${t}></div>`);
    expect(out).toContain("KEEP");
    expect(out).not.toContain("EVIL");
    expect(out.toLowerCase()).not.toContain(`<${t}`);
  });
});

describe("sanitizeHtml: object/embed are NOT dropped whole (replaces test_formatJs_sanitizerDoesNotDropObjectOrEmbedContent)", () => {
  it("preserves <object> fallback prose by unwrapping it", () => {
    const out = clean("<div><object>fallback prose</object></div>");
    expect(out).toContain("fallback prose");
  });

  it("does not leave an <embed> element (void, unwrapped to nothing)", () => {
    const out = clean('<div>KEEP<embed src="x"></div>');
    expect(out).toContain("KEEP");
    expect(out.toLowerCase()).not.toContain("<embed");
  });
});

describe("sanitizeHtml: attribute and scheme filtering", () => {
  it("strips event-handler attributes", () => {
    const out = clean('<img src="x" onerror="alert(1)">');
    expect(out).not.toContain("onerror");
  });

  it("drops a javascript: href", () => {
    const out = clean('<a href="javascript:alert(1)">x</a>');
    expect(out).not.toContain("javascript:");
    expect(out).toContain("x");
  });

  it("keeps a safe href and marks external links", () => {
    const out = clean('<a href="https://example.com">x</a>');
    expect(out).toContain('href="https://example.com"');
    expect(out).toContain('rel="nofollow noopener noreferrer"');
    expect(out).toContain('target="_blank"');
  });

  // The Markdown of a streaming answer already carries target and rel, the server's html_content
  // carries rel="nofollow": either way the link must end up with both.
  it.each([
    ["target and rel", '<a href="https://example.com" target="_blank" rel="nofollow noopener noreferrer">x</a>'],
    ["a rel only", '<a href="https://example.com" rel="nofollow">x</a>'],
    ["a target of its own", '<a href="https://example.com" target="_self">x</a>'],
  ])("marks an external link that came with %s", (_name, html) => {
    const host = document.createElement("div");
    host.appendChild(sanitizeHtml(html));
    const a = host.querySelector("a");
    expect(a.getAttribute("target")).toBe("_blank");
    expect(a.getAttribute("rel")).toBe("nofollow noopener noreferrer");
  });

  it("keeps a safe non-external href without adding target/rel", () => {
    // A relative link is safe but not external, so it gets neither target
    // nor rel (exercises the non-external branch of the href handler).
    expect(clean('<a href="/local/path">x</a>')).toBe('<a href="/local/path">x</a>');
  });

  it("drops a droppable child while unwrapping its disallowed parent", () => {
    // <b> unwraps; its comment child is removed rather than surfaced.
    expect(clean("<b>keep<!-- secret --></b>")).toBe("keep");
  });

  it("removes comment nodes", () => {
    expect(clean("<p>a</p><!-- secret -->")).toBe("<p>a</p>");
  });

  it("unwraps a disallowed element at the top level (no wrapper)", () => {
    // Exercises the fragment-level replace path: the top-level node is itself
    // disallowed and unwraps to its sanitized children.
    expect(clean("<b>bold</b>")).toBe("bold");
  });
});

describe("renderHighlightedSnippet: server snippet is parsed, not re-escaped", () => {
  it("keeps the highlight tags <strong>/<em>", () => {
    expect(renderHighlightedSnippet("a <strong>b</strong> c")).toBe("a <strong>b</strong> c");
    expect(renderHighlightedSnippet("<em>x</em>")).toBe("<em>x</em>");
  });

  it("unwraps any tag outside SNIPPET_TAGS", () => {
    expect(renderHighlightedSnippet("<p>x</p>")).toBe("x");
  });

  it("drops a raw-text element whole (no source leak)", () => {
    expect(renderHighlightedSnippet("<script>alert(1)</script>tail")).toBe("tail");
  });

  it("decodes server entities without double-escaping", () => {
    // The server sends a literal quote as the entity &#034;; parsing decodes it
    // back to " rather than painting the literal text &#034;.
    expect(renderHighlightedSnippet("&#034;q&#034;")).toBe('"q"');
  });

  it("returns empty string for empty input", () => {
    expect(renderHighlightedSnippet("")).toBe("");
    expect(renderHighlightedSnippet(null)).toBe("");
  });
});

describe("renderSnippetText: server snippet reduced to plain text", () => {
  it("strips markup and keeps the text", () => {
    expect(renderSnippetText("a <strong>b</strong> c")).toBe("a b c");
  });

  it("drops raw-text element content entirely", () => {
    expect(renderSnippetText("<script>x</script>after")).toBe("after");
  });

  it("decodes entities to their characters", () => {
    expect(renderSnippetText("AT&amp;T")).toBe("AT&T");
  });

  it("returns empty string for empty input", () => {
    expect(renderSnippetText("")).toBe("");
    expect(renderSnippetText(null)).toBe("");
  });
});

describe("shared-asset header comment is theme-neutral", () => {
  const read = (rel) =>
    readFileSync(fileURLToPath(new URL(rel, import.meta.url)), "utf8").split("\n");
  it("format.js line 2 names no specific theme", () => {
    const line2 = read("../../../../main/webapp/themes/bootstrap/assets/format.js")[1];
    expect(line2).toContain("Fess theme SPA");
    expect(line2).not.toContain("bootstrap");
  });
  it("markdown.js line 2 names no specific theme", () => {
    const line2 = read("../../../../main/webapp/themes/bootstrap/assets/markdown.js")[1];
    expect(line2).toContain("Fess theme SPA");
    expect(line2).not.toContain("bootstrap");
  });
});

describe("sanitizeAdminHtml: markup an administrator writes survives", () => {
  it("keeps images with an http(s), relative or data:image source", () => {
    const out = cleanAdmin(
      '<img src="https://example.com/a.png" alt="A" width="10" height="20">' +
        '<img src="/images/b.png" alt="B"><img src="data:image/png;base64,AAAA" alt="C">'
    );
    expect(out).toContain('src="https://example.com/a.png"');
    expect(out).toContain('width="10"');
    expect(out).toContain('src="/images/b.png"');
    expect(out).toContain('src="data:image/png;base64,AAAA"');
  });

  it("keeps class, style and inline formatting that sanitizeHtml drops", () => {
    const html = '<div class="card" style="margin: 0"><b>bold</b> <i>it</i> <u>u</u> <small>s</small></div>';
    expect(cleanAdmin(html)).toBe(html);
    expect(clean(html)).toBe("<div>bold it u s</div>");
  });

  it("keeps the administrator's link target and adds noopener to a new tab", () => {
    const out = cleanAdmin('<a href="https://example.com/" target="_blank">x</a><a href="/help">y</a>');
    expect(out).toContain('target="_blank"');
    expect(out).toContain('rel="noopener noreferrer"');
    expect(out).toContain('<a href="/help">y</a>');
  });
});

describe("sanitizeAdminHtml: script still cannot run", () => {
  it("drops script and style elements with their content", () => {
    const out = cleanAdmin("<p>a<script>alert(1)</script><iframe src=\"https://example.com\"></iframe>b</p>");
    expect(out).toBe("<p>ab</p>");
  });

  it("strips event handlers and unsafe URLs", () => {
    const out = cleanAdmin(
      '<img src="javascript:alert(1)" onerror="alert(2)" alt="x"><a href="javascript:alert(3)" onclick="alert(4)">y</a>' +
        '<img src="data:text/html;base64,AAAA" alt="z">'
    );
    expect(out).not.toContain("javascript:");
    expect(out).not.toContain("onerror");
    expect(out).not.toContain("onclick");
    expect(out).not.toContain("data:text/html");
    expect(out).toContain('alt="x"');
  });

  it("does not keep id or form controls, which could collide with the page", () => {
    const out = cleanAdmin('<div id="search-form"><form action="/x"><input name="q"><button>go</button></form></div>');
    expect(out).toBe("<div>go</div>");
  });
});

// ---------------------------------------------------------------------------
// base64urlToBuffer / bufferToBase64url: the WebAuthn binary <-> JSON pair.
// ---------------------------------------------------------------------------
describe("base64url helpers", () => {
  const bytes = (...v) => new Uint8Array(v);

  it("encodes without padding and with the URL-safe alphabet", () => {
    // 0xfb 0xff 0xfe is "+//+" in plain Base64, "-__-" in Base64url.
    expect(bufferToBase64url(bytes(0xfb, 0xff, 0xfe).buffer)).toBe("-__-");
    expect(bufferToBase64url(bytes(1).buffer)).toBe("AQ");
    expect(bufferToBase64url(bytes(1, 2).buffer)).toBe("AQI");
    expect(bufferToBase64url(new ArrayBuffer(0))).toBe("");
  });

  it("decodes padded and unpadded input to the same bytes", () => {
    expect(Array.from(new Uint8Array(base64urlToBuffer("AQI")))).toEqual([1, 2]);
    expect(Array.from(new Uint8Array(base64urlToBuffer("AQI=")))).toEqual([1, 2]);
    expect(Array.from(new Uint8Array(base64urlToBuffer("-__-")))).toEqual([0xfb, 0xff, 0xfe]);
    expect(base64urlToBuffer("").byteLength).toBe(0);
  });

  it("round-trips every byte value", () => {
    const all = new Uint8Array(256).map((_, i) => i);
    expect(Array.from(new Uint8Array(base64urlToBuffer(bufferToBase64url(all.buffer))))).toEqual(Array.from(all));
  });

  it("encodes a typed-array view by its own window of the buffer, not the whole buffer", () => {
    const view = new Uint8Array([9, 9, 1, 2, 9]).subarray(2, 4);
    expect(bufferToBase64url(view)).toBe("AQI");
  });
});
