// SPDX-License-Identifier: Apache-2.0
// Executable tests for advance.js — the advanced-search query builder and view.
//
// advance.js imports suggest.js and router.js at module load; both are mocked to
// inert stubs so importing the real, unmodified asset stays side-effect-free and
// the pure query-composition logic can be exercised directly. api.js is mocked so
// getConfig() returns a controllable config for the attach() DOM flow.
//
// The real i18n.t() returns its key unchanged (messages are empty without init),
// so option labels are the raw i18n keys — irrelevant to these query tests.

import { describe, it, expect, beforeEach, afterEach, vi } from "vitest";

// suggest.js is an inert stub for the tests above; "attach: all-words suggest" switches it to the real one.
vi.mock("../../../../main/webapp/themes/bootstrap/assets/suggest.js", () => ({
  attachSuggest: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/router.js", () => ({
  historyState: vi.fn((s) => ({ ...s })),
  markLogout: vi.fn(),
  navigate: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/api.js", () => ({
  getConfig: vi.fn(() => ({})),
  get: vi.fn(),
}));

import {
  quoteIfNeeded,
  quoteFieldValue,
  unquoteFieldValue,
  tokenize,
  compose,
  buildFiletypeOptions,
  TIME_RANGE_QUERY,
  attach,
} from "../../../../main/webapp/themes/bootstrap/assets/advance.js";
import { navigate } from "../../../../main/webapp/themes/bootstrap/assets/router.js";
import { getConfig, get as apiGet } from "../../../../main/webapp/themes/bootstrap/assets/api.js";
import { attachSuggest } from "../../../../main/webapp/themes/bootstrap/assets/suggest.js";
import { resetDom, setLocation } from "../../helpers/dom.js";

const actualSuggest = await vi.importActual("../../../../main/webapp/themes/bootstrap/assets/suggest.js");

// ---------------------------------------------------------------------------
// compose(parts) — the query builder
// ---------------------------------------------------------------------------

describe("compose", () => {
  it("none-words → one NOT per whitespace token", () => {
    expect(compose({ none: "foo bar" })).toBe("NOT foo NOT bar");
  });

  it("any-words with >1 token → parenthesised OR group", () => {
    expect(compose({ any: "a b c" })).toBe("(a OR b OR c)");
  });

  it("any-words with a single token → bare token, no parens/OR", () => {
    expect(compose({ any: "solo" })).toBe("solo");
  });

  it("exact phrase → double-quoted", () => {
    expect(compose({ exact: "fiscal year" })).toBe('"fiscal year"');
  });

  it("filetype → filetype:\"<canonical value>\" (word, never msword)", () => {
    expect(compose({ filetype: "word" })).toBe('filetype:"word"');
    expect(compose({ filetype: "excel" })).toBe('filetype:"excel"');
    expect(compose({ filetype: "powerpoint" })).toBe('filetype:"powerpoint"');
  });

  it("occt prefix with an empty query → empty string (no bare allintitle:)", () => {
    expect(compose({ occt: "allintitle" })).toBe("");
    expect(compose({ occt: "allinurl" })).toBe("");
  });

  it("occt prefix is applied only when there is a query body", () => {
    expect(compose({ all: "x", occt: "allintitle" })).toBe("allintitle:x");
    expect(compose({ all: "x", occt: "allinurl" })).toBe("allinurl:x");
  });

  it("assembles every part in server order with the allintitle: prefix", () => {
    expect(
      compose({
        all: "annual report",
        exact: "fiscal year",
        any: "2023 2024",
        none: "draft old",
        site: "example.com",
        filetype: "word",
        occt: "allintitle",
      })
    ).toBe(
      'allintitle:annual report "fiscal year" (2023 OR 2024) NOT draft NOT old site:example.com filetype:"word"'
    );
  });

  it("site with a space, a backslash or a bracket → quoted, so that it stays one value", () => {
    expect(compose({ site: " /data/My Docs/ " })).toBe('site:"/data/My Docs/"');
    // Actual characters: \\server\share → site:"\\\\server\\share"
    expect(compose({ site: "\\\\server\\share" })).toBe('site:"\\\\\\\\server\\\\share"');
    expect(compose({ site: "/data/report(1)" })).toBe('site:"/data/report(1)"');
  });

  it("site with a path, a port or a wildcard → unquoted, so that the wildcard is kept", () => {
    expect(compose({ site: "/data/files/" })).toBe("site:/data/files/");
    expect(compose({ site: "*.example.com:8080" })).toBe("site:*.example.com:8080");
  });

  it("empty parts → empty string", () => {
    expect(compose({})).toBe("");
  });

  it("owner / last_modifier → quoted field terms after filetype", () => {
    expect(compose({ owner: "alice" })).toBe('owner:"alice"');
    expect(compose({ last_modifier: " Taro Yamada " })).toBe('last_modifier:"Taro Yamada"');
    expect(compose({ all: "x", filetype: "word", owner: "CORP alice", last_modifier: "bob" }))
      .toBe('x filetype:"word" owner:"CORP alice" last_modifier:"bob"');
  });

  it("owner / last_modifier escape inner double quotes and backslashes", () => {
    // Actual characters: CORP\alice → owner:"CORP\\alice"; say "hi" → last_modifier:"say \"hi\""
    expect(compose({ owner: "CORP\\alice" })).toBe('owner:"CORP\\\\alice"');
    expect(compose({ last_modifier: 'say "hi"' })).toBe('last_modifier:"say \\"hi\\""');
  });

  it("whitespace-only owner / last_modifier → omitted", () => {
    expect(compose({ owner: "  ", last_modifier: "" })).toBe("");
  });
});

// ---------------------------------------------------------------------------
// quoteIfNeeded(s)
// ---------------------------------------------------------------------------

describe("quoteIfNeeded", () => {
  it("escapes inner double-quotes with a backslash and wraps the whole", () => {
    // Actual characters: "he said \"hi\""  (each inner " prefixed by one backslash)
    expect(quoteIfNeeded('he said "hi"')).toBe('"he said \\"hi\\""');
  });

  it("passes an already-quoted phrase through unchanged", () => {
    expect(quoteIfNeeded('"already quoted"')).toBe('"already quoted"');
  });

  it("returns empty string for empty / whitespace-only input", () => {
    expect(quoteIfNeeded("")).toBe("");
    expect(quoteIfNeeded("   ")).toBe("");
  });

  it("quotes a plain phrase", () => {
    expect(quoteIfNeeded("plain")).toBe('"plain"');
  });
});

// ---------------------------------------------------------------------------
// quoteFieldValue(s) / unquoteFieldValue(s)
// ---------------------------------------------------------------------------

describe("quoteFieldValue / unquoteFieldValue", () => {
  it("quotes and escapes backslash before quote", () => {
    expect(quoteFieldValue('a\\b "c"')).toBe('"a\\\\b \\"c\\""');
  });

  it("round-trips through unquoteFieldValue", () => {
    for (const v of ["alice", "CORP alice", 'say "hi"', "CORP\\alice", "trailing\\"]) {
      expect(unquoteFieldValue(quoteFieldValue(v))).toBe(v);
    }
  });

  it("returns an unquoted value unchanged", () => {
    expect(unquoteFieldValue("alice")).toBe("alice");
    expect(unquoteFieldValue('"open')).toBe('"open');
    expect(unquoteFieldValue("")).toBe("");
  });
});

// ---------------------------------------------------------------------------
// tokenize(s)
// ---------------------------------------------------------------------------

describe("tokenize", () => {
  it("splits on whitespace and keeps quoted phrases whole (quotes retained)", () => {
    expect(tokenize('foo "bar baz" qux')).toEqual(["foo", '"bar baz"', "qux"]);
  });

  it("collapses runs of whitespace and trims", () => {
    expect(tokenize("  a   b  ")).toEqual(["a", "b"]);
  });

  it("keeps an unterminated quote as a single token", () => {
    expect(tokenize('"unterminated')).toEqual(['"unterminated']);
  });

  it("returns an empty array for an empty string", () => {
    expect(tokenize("")).toEqual([]);
  });

  it("keeps a field:\"quoted value\" whole, including spaces and escaped quotes", () => {
    expect(tokenize('a owner:"CORP alice" b')).toEqual(["a", 'owner:"CORP alice"', "b"]);
    expect(tokenize('last_modifier:"say \\"hi\\" now" x'))
      .toEqual(['last_modifier:"say \\"hi\\" now"', "x"]);
    expect(tokenize('owner:"open ended')).toEqual(['owner:"open ended']);
  });
});

// ---------------------------------------------------------------------------
// buildFiletypeOptions(serverConfig)
// ---------------------------------------------------------------------------

describe("buildFiletypeOptions", () => {
  const canonicalValues = (opts) => opts.map((o) => o.value);

  it("falls back to the canonical list when config is null/empty/empty-array", () => {
    for (const cfg of [null, {}, { filetype_options: [] }]) {
      const opts = buildFiletypeOptions(cfg);
      expect(opts[0]).toEqual({ value: "", labelKey: "advance.any_filetype" });
      expect(canonicalValues(opts)).toEqual(
        expect.arrayContaining(["word", "excel", "powerpoint", "pdf", "html", "txt"])
      );
    }
  });

  it("prefixes a server-supplied list with the empty-value option", () => {
    const opts = buildFiletypeOptions({ filetype_options: [{ value: "csv", label: "CSV" }] });
    expect(opts).toHaveLength(2);
    expect(opts[0]).toEqual({ value: "", labelKey: "advance.any_filetype" });
    expect(opts[1].value).toBe("csv");
    expect(opts[1].label).toBe("CSV");
  });
});

// ---------------------------------------------------------------------------
// TIME_RANGE_QUERY constant
// ---------------------------------------------------------------------------

describe("TIME_RANGE_QUERY", () => {
  it("maps each range value to the server's date-math fragment", () => {
    expect(TIME_RANGE_QUERY).toEqual({
      "1day": "timestamp:[now-1d/d TO *]",
      "1week": "timestamp:[now-1w/d TO *]",
      "1month": "timestamp:[now-1M/d TO *]",
      "1year": "timestamp:[now-1y/d TO *]",
    });
  });
});

// ---------------------------------------------------------------------------
// attach() submit flow — timestamp date-math + unrelated-param preservation
// ---------------------------------------------------------------------------

describe("attach: submit builds the /search URL", () => {
  beforeEach(() => {
    document.body.innerHTML = '<div id="advance-view"></div>';
  });
  afterEach(() => {
    navigate.mockClear();
    setLocation("/");
    resetDom();
  });

  it("does nothing when #advance-view is absent", () => {
    document.body.innerHTML = "";
    expect(() => attach()).not.toThrow();
    expect(navigate).not.toHaveBeenCalled();
  });

  it("exposes the all-words box as a combobox of its suggest list, like the header and home boxes", () => {
    attach();
    const input = document.getElementById("adv-all");
    const list = document.getElementById("adv-all-suggest");
    expect(input.getAttribute("role")).toBe("combobox");
    expect(input.getAttribute("aria-controls")).toBe("adv-all-suggest");
    expect(input.getAttribute("aria-autocomplete")).toBe("list");
    expect(input.getAttribute("aria-haspopup")).toBe("listbox");
    expect(input.getAttribute("aria-expanded")).toBe("false");
    expect(list.getAttribute("role")).toBe("listbox");
    expect(list.getAttribute("aria-label")).toBe("aria.search_suggestions"); // t() returns the key here
  });

  it("labels each label checkbox with the label name, not its value", () => {
    getConfig.mockReturnValue({ label_options: [{ value: "dept1", name: "Planning" }, { value: "dept2" }] });
    try {
      attach();
    } finally {
      getConfig.mockReturnValue({});
    }
    expect(document.querySelector('label[for="adv-label-dept1"]').textContent).toBe("Planning");
    // A label without a name falls back to its value.
    expect(document.querySelector('label[for="adv-label-dept2"]').textContent).toBe("dept2");
  });

  it("preserves unrelated params, drops advance-owned ones, appends timestamp date-math", () => {
    // theme/keepme are unrelated (preserved); start is advance-owned (dropped).
    setLocation("/advance?theme=custom&keepme=1&start=50&offset=40");
    attach();

    document.getElementById("adv-all").value = "hello";
    document.getElementById("adv-time").value = "1month";

    const form = document.getElementById("advance-form");
    form.dispatchEvent(new window.Event("submit", { bubbles: true, cancelable: true }));

    expect(navigate).toHaveBeenCalledTimes(1);
    const target = navigate.mock.calls[0][0];
    expect(target.startsWith("search?")).toBe(true);

    const p = new URLSearchParams(target.slice(target.indexOf("?") + 1));
    // timestamp date-math appended to the composed q
    expect(p.get("q")).toBe("hello timestamp:[now-1M/d TO *]");
    // unrelated params survive
    expect(p.get("theme")).toBe("custom");
    expect(p.get("keepme")).toBe("1");
    // advance-owned param removed
    expect(p.has("start")).toBe(false);
    expect(p.has("offset")).toBe(false);
    // the submit button is left enabled: it is the form's default button, and the form is rebuilt
    // (not reloaded) when the user comes back to it
    expect(form.querySelector('button[type="submit"]').disabled).toBe(false);
  });

  it("renders owner / last-modifier inputs and composes them into q", () => {
    attach();
    expect(document.querySelector('label[for="adv-owner"]').textContent).toBe("advance.owner");
    expect(document.querySelector('label[for="adv-last-modifier"]').textContent).toBe("advance.last_modifier");

    document.getElementById("adv-all").value = "report";
    document.getElementById("adv-owner").value = "CORP alice";
    document.getElementById("adv-last-modifier").value = 'Taro "T" Yamada';
    document.getElementById("advance-form")
      .dispatchEvent(new window.Event("submit", { bubbles: true, cancelable: true }));

    const target = navigate.mock.calls[0][0];
    const p = new URLSearchParams(target.slice(target.indexOf("?") + 1));
    expect(p.get("q")).toBe('report owner:"CORP alice" last_modifier:"Taro \\"T\\" Yamada"');
  });

  it("re-populates owner / last-modifier from an existing q (round trip)", () => {
    const q = 'report filetype:"word" owner:"CORP alice" last_modifier:"Taro \\"T\\" Yamada"';
    setLocation("/advance?q=" + encodeURIComponent(q));
    attach();
    expect(document.getElementById("adv-owner").value).toBe("CORP alice");
    expect(document.getElementById("adv-last-modifier").value).toBe('Taro "T" Yamada');
    expect(document.getElementById("adv-all").value).toBe("report");

    document.getElementById("advance-form")
      .dispatchEvent(new window.Event("submit", { bubbles: true, cancelable: true }));
    const target = navigate.mock.calls[0][0];
    const p = new URLSearchParams(target.slice(target.indexOf("?") + 1));
    expect(p.get("q")).toBe(q);
  });

  it("re-populates a quoted site from an existing q (round trip)", () => {
    const q = 'report site:"\\\\\\\\server\\\\My Docs"';
    setLocation("/advance?q=" + encodeURIComponent(q));
    attach();
    expect(document.getElementById("adv-site").value).toBe("\\\\server\\My Docs");
    expect(document.getElementById("adv-all").value).toBe("report");

    document.getElementById("advance-form")
      .dispatchEvent(new window.Event("submit", { bubbles: true, cancelable: true }));
    const target = navigate.mock.calls[0][0];
    const p = new URLSearchParams(target.slice(target.indexOf("?") + 1));
    expect(p.get("q")).toBe(q);
  });

  it.each([
    'NOT site:"a b" foo',
    "x NOT site:example.com",
    'NOT filetype:"word" x',
    'NOT owner:"alice" x',
    'NOT last_modifier:"bob" x',
    'NOT "old draft" report',
    'NOT title:"old draft" report',
    'NOT label:"x y" report',
  ])("keeps a negated condition with its NOT: %s", (q) => {
    setLocation("/advance?q=" + encodeURIComponent(q));
    attach();
    expect(document.getElementById("adv-all").value).toBe(q);

    document.getElementById("advance-form")
      .dispatchEvent(new window.Event("submit", { bubbles: true, cancelable: true }));
    const target = navigate.mock.calls[0][0];
    const p = new URLSearchParams(target.slice(target.indexOf("?") + 1));
    expect(p.get("q")).toBe(q);
  });

  it.each([
    "NOT (site:a OR site:b) foo",
    "x NOT (a OR b)",
    "! site:a foo",
    "! (site:a OR site:b) foo",
    "site:(/a OR /b) foo",
    'x (owner:"a (b" OR title:c) y',
    "site:a OR site:b",
    'foo OR filetype:"word"',
    "owner:alice OR report",
    'filetype:"zip" report',
    "site:a AND foo",
    "foo && owner:alice",
    "foo || site:a",
    "NOT foo OR baz",
    "baz OR NOT foo",
    "NOT foo AND baz",
    'c OR "a b"~3',
    '"a b"~3 report',
    '"a b"^2 report',
    "BELIEVE IT OR NOT",
    "foo OR NOT",
    "foo AND !",
  ])("leaves a query the form cannot take apart as it is: %s", (q) => {
    setLocation("/advance?q=" + encodeURIComponent(q));
    attach();
    expect(document.getElementById("adv-all").value).toBe(q);
    expect(document.getElementById("adv-site").value).toBe("");
    expect(document.getElementById("adv-none").value).toBe("");

    document.getElementById("advance-form")
      .dispatchEvent(new window.Event("submit", { bubbles: true, cancelable: true }));
    const target = navigate.mock.calls[0][0];
    const p = new URLSearchParams(target.slice(target.indexOf("?") + 1));
    expect(p.get("q")).toBe(q);
  });

  it("keeps a second site in all-words instead of dropping the first", () => {
    setLocation("/advance?q=" + encodeURIComponent("site:a site:b"));
    attach();
    expect(document.getElementById("adv-site").value).toBe("a");
    expect(document.getElementById("adv-all").value).toBe("site:b");
  });

  it("parses an unquoted owner:value and keeps a second owner term in all-words", () => {
    setLocation("/advance?q=" + encodeURIComponent('owner:alice owner:"bob"'));
    attach();
    expect(document.getElementById("adv-owner").value).toBe("alice");
    expect(document.getElementById("adv-all").value).toBe('owner:"bob"');
  });
});

// ---------------------------------------------------------------------------
// attach(): the all-words box with the real suggest.js (only api.js stays a mock)
// ---------------------------------------------------------------------------

describe("attach: all-words suggest", () => {
  let requests;

  beforeEach(() => {
    vi.useFakeTimers();
    attachSuggest.mockReset(); // drop the calls the tests above made
    attachSuggest.mockImplementation(actualSuggest.attachSuggest);
    requests = [];
    apiGet.mockImplementation((path, params) => new Promise((resolve) => requests.push({
      path,
      params,
      resolve: (words) => resolve({ suggest_words: words.map((text) => ({ text })) }),
    })));
    document.body.innerHTML = '<div id="advance-view"></div>';
    setLocation("/advance");
    getConfig.mockReturnValue({
      lang_options: [{ value: "ja" }, { value: "en" }],
      label_options: [{ value: "dept1", name: "Planning" }],
    });
  });
  afterEach(() => {
    attachSuggest.mockReset();
    apiGet.mockReset();
    getConfig.mockReturnValue({});
    navigate.mockClear();
    setLocation("/");
    resetDom();
    vi.useRealTimers();
  });

  const box = () => ({
    input: document.getElementById("adv-all"),
    dd: document.getElementById("adv-all-suggest"),
    form: document.getElementById("advance-form"),
  });
  const typeIn = async (input, text, waitMs = 150) => {
    input.value = text;
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(waitMs);
  };
  const candidates = (dd) => [...dd.querySelectorAll(".candidate-text")].map((el) => el.textContent);
  const pressKey = (input, key) => {
    const ev = new KeyboardEvent("keydown", { key, bubbles: true, cancelable: true });
    input.dispatchEvent(ev);
    return ev;
  };
  const selectLangs = (...codes) => {
    for (const opt of document.getElementById("adv-lang").options) opt.selected = codes.includes(opt.value);
  };
  async function showCandidates() {
    const b = box();
    await typeIn(b.input, "he");
    requests.at(-1).resolve(["sug1", "sug2"]);
    await vi.advanceTimersByTimeAsync(0);
    expect(candidates(b.dd)).toEqual(["sug1", "sug2"]);
    return b;
  }

  it("sends the language selected at the time of the request, and never a label", async () => {
    attach();
    document.getElementById("adv-label-dept1").checked = true;
    selectLangs("ja");
    await typeIn(box().input, "he");
    expect(requests[0].path).toBe("/suggest-words");
    expect(requests[0].params).toEqual({ q: "he", num: 10, fn: ["_default", "content", "title"], lang: ["ja"] });

    selectLangs("en", "ja"); // changed after the attach
    await typeIn(box().input, "hel");
    expect(requests[1].params.lang).toEqual(["ja", "en"]);
    expect(requests[1].params).not.toHaveProperty("label");

    selectLangs(); // "all languages": nothing is sent
    await typeIn(box().input, "hell");
    expect(requests[2].params).not.toHaveProperty("lang");
  });

  describe("a confirmed candidate only fills the all-words box", () => {
    async function withOtherFields() {
      attach();
      document.getElementById("adv-exact").value = "exact phrase";
      document.getElementById("adv-any").value = "x y";
      document.getElementById("adv-none").value = "bad";
      document.getElementById("adv-time").value = "1month";
      selectLangs("ja");
      document.getElementById("adv-label-dept1").checked = true;
      const b = await showCandidates();
      const submitted = vi.fn();
      b.form.addEventListener("submit", submitted);
      return { ...b, submitted };
    }
    function expectOthersKept() {
      expect(document.getElementById("adv-exact").value).toBe("exact phrase");
      expect(document.getElementById("adv-any").value).toBe("x y");
      expect(document.getElementById("adv-none").value).toBe("bad");
      expect(document.getElementById("adv-time").value).toBe("1month");
      expect([...document.getElementById("adv-lang").selectedOptions].map((o) => o.value)).toEqual(["ja"]);
      expect(document.getElementById("adv-label-dept1").checked).toBe(true);
    }

    it("on a click", async () => {
      const b = await withOtherFields();
      b.dd.querySelectorAll("li")[1].dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
      await vi.advanceTimersByTimeAsync(1000);
      expect(b.input.value).toBe("sug2");
      expect(document.activeElement).toBe(b.input);
      expectOthersKept();
      expect(navigate).not.toHaveBeenCalled();
      expect(b.submitted).not.toHaveBeenCalled();
      expect(requests).toHaveLength(1);
      expect(b.dd.children.length).toBe(0);
    });

    it.each(["Enter", "Tab"])("on %s after the arrow key selected it (the key does not submit the form)", async (confirmKey) => {
      const b = await withOtherFields();
      pressKey(b.input, "ArrowDown");
      expect(pressKey(b.input, confirmKey).defaultPrevented).toBe(true);
      await vi.advanceTimersByTimeAsync(1000);
      expect(b.input.value).toBe("sug1");
      expectOthersKept();
      expect(navigate).not.toHaveBeenCalled();
      expect(b.submitted).not.toHaveBeenCalled();
    });
  });

  describe.each([
    ["the form is submitted", ({ form }) => form.dispatchEvent(new window.Event("submit", { bubbles: true, cancelable: true }))],
    ["the route changes to the home page", () => { setLocation("/"); document.dispatchEvent(new CustomEvent("fess:route:change", { detail: { path: "/" } })); }],
    ["the route changes to /search/advance", () => { setLocation("/search/advance"); document.dispatchEvent(new CustomEvent("fess:route:change", { detail: { path: "/search/advance" } })); }],
    ["the route changes to /advance", () => { setLocation("/advance"); document.dispatchEvent(new CustomEvent("fess:route:change", { detail: { path: "/advance" } })); }],
    ["the route changes to the results page", () => { setLocation("/search?q=x"); document.dispatchEvent(new CustomEvent("fess:route:change", { detail: { path: "/search" } })); }],
  ])("when %s", (_what, leave) => {
    it("the request that typing only scheduled is never made", async () => {
      attach();
      await typeIn(box().input, "he", 100);
      leave(box());
      await vi.advanceTimersByTimeAsync(1000);
      expect(requests).toHaveLength(0);
      expect(box().dd.classList.contains("d-none")).toBe(true);
    });

    it("the answer of a request in flight does not open the list", async () => {
      attach();
      await typeIn(box().input, "he");
      expect(requests).toHaveLength(1);
      const b = box();
      leave(b);
      requests[0].resolve(["late"]);
      await vi.advanceTimersByTimeAsync(1000);
      expect(b.dd.children.length).toBe(0);
      expect(b.dd.classList.contains("d-none")).toBe(true);
      expect(b.input.getAttribute("aria-expanded")).toBe("false");
    });

    it("closes a list that is open, and keeps the box that way until the user types again", async () => {
      attach();
      const b = await showCandidates();
      leave(b);
      expect(b.dd.children.length).toBe(0);
      expect(b.input.getAttribute("aria-expanded")).toBe("false");
      await typeIn(b.input, "hel");
      requests.at(-1).resolve(["again"]);
      await vi.advanceTimersByTimeAsync(0);
      expect(candidates(b.dd)).toEqual(["again"]);
    });
  });

  it("rebuilding the view releases the old box: an answer sent to it is ignored, the new box works alone", async () => {
    attach();
    const oldBox = box();
    await typeIn(oldBox.input, "he");
    expect(requests).toHaveLength(1);

    attach(); // the user came back to the advanced search: the view is rebuilt
    const newBox = box();
    expect(newBox.input).not.toBe(oldBox.input);
    expect(oldBox.input.isConnected).toBe(false);

    requests[0].resolve(["stale"]);
    await vi.advanceTimersByTimeAsync(1000);
    expect(oldBox.dd.children.length).toBe(0);
    expect(newBox.dd.children.length).toBe(0);
    expect(newBox.dd.classList.contains("d-none")).toBe(true);

    // The old input no longer listens: a stray event on it asks for nothing.
    await typeIn(oldBox.input, "ghost");
    expect(requests).toHaveLength(1);

    // One input in the new box makes exactly one request.
    await typeIn(newBox.input, "hel");
    expect(requests).toHaveLength(2);
    requests[1].resolve(["fresh"]);
    await vi.advanceTimersByTimeAsync(0);
    expect(candidates(newBox.dd)).toEqual(["fresh"]);
  });

  it("attaching again several times still leaves one listener set: one input, one request", async () => {
    attach();
    attach();
    attach();
    await typeIn(box().input, "he");
    expect(requests).toHaveLength(1);
    requests[0].resolve(["sug1"]);
    await vi.advanceTimersByTimeAsync(0);
    expect(candidates(box().dd)).toEqual(["sug1"]);
    expect(attachSuggest).toHaveBeenCalledTimes(3); // one per view, each for its own new input
  });

  it("a route change closes the list of the view on screen, also after the view was rebuilt", async () => {
    attach();
    attach();
    const b = await showCandidates();
    document.dispatchEvent(new CustomEvent("fess:route:change", { detail: { path: "/search" } }));
    expect(b.dd.children.length).toBe(0);
  });
});
