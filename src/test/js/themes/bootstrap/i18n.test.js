// SPDX-License-Identifier: Apache-2.0
// Behavioural tests for the bootstrap theme i18n loader.
//
// The pure describes (pickLocale / t / languageLabel / applyDom) use a single
// static import: that instance is never init()ed, so its `messages` stays {}
// and its `locale` stays "en". With empty messages the real t(key) returns the
// key string unchanged, which lets us assert exact i18n keys.
//
// The init-driven cases import a FRESH module (vi.resetModules) and drive a
// stubbed global fetch, because init() mutates module-level `messages`/`locale`
// and the shared document (<html lang>, <title>). resetDom() between tests
// keeps that document mutation from leaking.

import { describe, it, expect, beforeEach, afterEach, vi } from "vitest";
import { readFileSync, readdirSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { installFetch, jsonResponse } from "../../helpers/net.js";
import { resetDom } from "../../helpers/dom.js";
import {
  pickLocale,
  t,
  languageLabel,
  applyDom,
} from "../../../../main/webapp/themes/bootstrap/assets/i18n.js";

const I18N = "../../../../main/webapp/themes/bootstrap/assets/i18n.js";

/** navigator.language is read-only; redefine it for pickLocale/init. */
function setLanguage(value) {
  Object.defineProperty(navigator, "language", { value, configurable: true });
}

beforeEach(resetDom);
afterEach(() => vi.unstubAllGlobals());

// A change refused during a rebuild of the configuration indices reads as the admin pages say it
// (errors.read_only_during_rebuild), in every locale the theme ships.
describe("error.rebuild_in_progress", () => {
  const repoRoot = resolve(dirname(fileURLToPath(import.meta.url)), "../../../../..");
  const bundleDir = resolve(repoRoot, "src/main/webapp/themes/bootstrap/i18n");
  const locales = readdirSync(bundleDir).map((f) => f.slice("messages.".length, -".json".length));

  it("is checked against all 16 bundles", () => expect(locales).toHaveLength(16));

  it.each(locales)("says in %s what fess_message says", (locale) => {
    const properties = readFileSync(
      resolve(repoRoot, `src/main/resources/fess_message_${locale.replace("-", "_")}.properties`), "utf8");
    const expected = properties.split("\n").find((line) => line.startsWith("errors.read_only_during_rebuild="));
    const bundle = JSON.parse(readFileSync(resolve(bundleDir, `messages.${locale}.json`), "utf8"));
    expect(bundle["error.rebuild_in_progress"]).toBe(expected.slice(expected.indexOf("=") + 1));
  });
});

describe("pickLocale", () => {
  it.each([
    ["ja-JP", "ja"],       // primary-subtag match
    ["de-AT", "de"],       // primary-subtag match
    ["pt-BR", "pt-BR"],    // case-insensitive exact match
    ["PT-br", "pt-BR"],    // exact match, differing case
    ["pt", "pt-BR"],       // the only Portuguese bundle answers the bare language
    ["pt-PT", "pt-BR"],    // ...and the other region
    ["zh-CN", "zh-CN"],    // exact match
    ["en-US", "en"],       // primary-subtag match
    ["xx", "en"],          // no match → English fallback
    ["xx-YY", "en"],       // no primary match → English fallback
    ["zh-Hant", "zh-TW"],  // Traditional script → zh-TW
    ["zh-HK", "zh-TW"],    // Traditional-script region → zh-TW
    ["zh-Hant-HK", "zh-TW"],
    ["zh-MO", "zh-TW"],
    ["zh-Hans", "zh-CN"],  // Simplified script → zh-CN
    ["zh-Hans-HK", "zh-CN"], // the script wins over the region, as on the server (LocaleUtil)
    ["zh-Hans-TW", "zh-CN"],
    ["zh-Hant-CN", "zh-TW"],
    ["zh-SG", "zh-CN"],
    ["zh", "zh-CN"],
    ["zh_TW", "zh-TW"],    // underscore variant
  ])("navigator.language %s → %s", (lang, expected) => {
    setLanguage(lang);
    expect(pickLocale()).toBe(expected);
  });

  it("falls back to en when navigator.language is empty", () => {
    setLanguage("");
    expect(pickLocale()).toBe("en");
  });

  it.each([
    ["ja", "de-DE", "ja"],        // ui_locale wins over the browser language
    ["pt-BR", "en-US", "pt-BR"],  // exact match
    ["zh-TW", "en-US", "zh-TW"],  // exact match
    ["fr-CA", "en-US", "fr"],     // primary-subtag match
    ["", "de-DE", "de"],          // unknown on the server → browser language
    [undefined, "de-DE", "de"],   // no preference → browser language
    ["xx", "ko-KR", "ko"],        // unsupported preference → browser language
  ])("preferred %s with navigator.language %s → %s", (preferred, lang, expected) => {
    setLanguage(lang);
    expect(pickLocale(preferred)).toBe(expected);
  });
});

describe("t", () => {
  it("returns the key unchanged when the message is missing", () => {
    expect(t("some.unknown.key")).toBe("some.unknown.key");
  });

  it("substitutes a named param: {x}", () => {
    expect(t("a {x} b", { x: "Z" })).toBe("a Z b");
  });

  it("substitutes positional params from an array: {0}-{1}", () => {
    expect(t("{0}-{1}", ["p", "q"])).toBe("p-q");
  });

  it("renders a null or undefined value as an empty string", () => {
    expect(t("{v}", { v: null })).toBe("");
    expect(t("{v}", { v: undefined })).toBe("");
  });

  it("leaves placeholders untouched when params is omitted", () => {
    expect(t("a {x} b")).toBe("a {x} b");
  });
});

describe("t — plural choice", () => {
  const MSG = "{n, plural, one {# view} other {# views}}";

  it("picks the form of the number (English)", () => {
    expect(t(MSG, { n: 1 })).toBe("1 view");
    expect(t(MSG, { n: 0 })).toBe("0 views");
    expect(t(MSG, { n: 2 })).toBe("2 views");
  });

  it("takes the number from a positional param as well", () => {
    expect(t("{0, plural, one {# row} other {# rows}}", [1])).toBe("1 row");
    expect(t("{0, plural, one {# row} other {# rows}}", [3])).toBe("3 rows");
  });

  it("keeps the other placeholders of the message", () => {
    expect(t("{n, plural, one {# view} other {# views}} of {name}", { n: 1, name: "x" })).toBe("1 view of x");
  });

  it("falls back to the other form when the locale's category is not listed", () => {
    expect(t("{n, plural, other {# views}}", { n: 1 })).toBe("1 views");
  });

  it("keeps a form without # and the other placeholders apart", () => {
    expect(t("{n, plural, one {Dokument} other {Dokumente}}: {name}", { n: 1, name: "a" })).toBe("Dokument: a");
    expect(t("{n, plural, one {Dokument} other {Dokumente}}: {name}", { n: 3, name: "a" })).toBe("Dokumente: a");
  });

  it("does not print NaN for a value that is not a plain number", () => {
    expect(t(MSG, { n: "1,234" })).toBe("1,234 views");
    expect(t(MSG, { n: null })).toBe(" views");
    expect(t(MSG, {})).toBe(" views");
  });

  async function inLocale(locale, messages) {
    vi.resetModules();
    installFetch(async () => jsonResponse(messages));
    setLanguage(locale);
    const m = await import(I18N);
    await m.init();
    return m;
  }

  it("uses the plural categories of the UI locale (Russian: one, few, many)", async () => {
    const m = await inLocale("ru", { k: "{n, plural, one {# просмотр} few {# просмотра} many {# просмотров} other {# просмотра}}" });
    expect(m.t("k", { n: 1 })).toBe("1 просмотр");
    expect(m.t("k", { n: 2 })).toBe("2 просмотра");
    expect(m.t("k", { n: 5 })).toBe("5 просмотров");
    expect(m.t("k", { n: 21 })).toBe("21 просмотр");
    expect(m.t("k", { n: 11 })).toBe("11 просмотров");
  });

  it("uses the French rule that 0 is singular", async () => {
    const m = await inLocale("fr", { k: "{n, plural, one {# vue} other {# vues}}" });
    expect(m.t("k", { n: 0 })).toBe("0 vue");
    expect(m.t("k", { n: 1 })).toBe("1 vue");
    expect(m.t("k", { n: 2 })).toBe("2 vues");
  });
});

describe("bundled count messages", () => {
  // fileURLToPath gets the URL as a string: under jsdom the global URL is a foreign class.
  const bundleOf = (loc) => JSON.parse(readFileSync(resolve(dirname(fileURLToPath(import.meta.url)),
    `../../../../main/webapp/themes/bootstrap/i18n/messages.${loc}.json`), "utf-8"));
  const KEYS = ["result.click_count", "tag.path_count", "labels.chat_hit_count"];

  it.each(["de", "en", "es", "fr", "hi", "id", "it", "ja", "ko", "nl", "pl", "pt-BR", "ru", "tr", "zh-CN", "zh-TW"])(
    "%s: every count message renders for 0, 1, 2, 5, 21 and 1000 without a brace, hash or NaN", async (loc) => {
      const bundle = bundleOf(loc);
      vi.resetModules();
      installFetch(async () => jsonResponse(bundle));
      setLanguage(loc);
      const m = await import(I18N);
      await m.init();
      for (const key of KEYS) {
        for (const n of [0, 1, 2, 5, 21, 1000]) {
          const text = m.t(key, { n, count: n });
          expect(text, `${loc} ${key} ${n}`).not.toMatch(/[{}#]|NaN|undefined/);
          expect(text.trim(), `${loc} ${key} ${n}`).not.toBe("");
          expect(text, `${loc} ${key} ${n}`).toContain(String(n));
        }
      }
    });

  it("English says 1 view and 1 document, not 1 views or 1 documents", async () => {
    const bundle = bundleOf("en");
    vi.resetModules();
    installFetch(async () => jsonResponse(bundle));
    setLanguage("en");
    const m = await import(I18N);
    await m.init();
    expect(m.t("result.click_count", { n: 1 })).toBe("1 view");
    expect(m.t("result.click_count", { n: 2 })).toBe("2 views");
    expect(m.t("tag.path_count", { n: 1 })).toBe("1 document");
    expect(m.t("tag.path_count", { n: 0 })).toBe("0 documents");
    expect(m.t("labels.chat_hit_count", { count: 1 })).toBe("1 document found");
  });
});

describe("languageLabel", () => {
  it("empty value → fallback, then value, then ''", () => {
    expect(languageLabel("", "Fallback")).toBe("Fallback");
    expect(languageLabel("")).toBe("");
  });

  it("uses Intl.DisplayNames for a code with no theme i18n key", () => {
    const name = languageLabel("ar");
    expect(name).not.toBe("ar");
    expect(name.length).toBeGreaterThan(0);
  });

  it("normalises underscore variants (pt_BR) before Intl lookup", () => {
    const name = languageLabel("pt_BR");
    expect(name).not.toBe("pt_BR");
    expect(name).not.toBe("pt-BR");
  });

  it("prefers a theme i18n key when the loaded messages define one", async () => {
    vi.resetModules();
    installFetch(async () => jsonResponse({ "labels.lang_ar": "Arabic (custom)" }));
    setLanguage("en");
    const m = await import(I18N);
    await m.init();
    expect(m.languageLabel("ar")).toBe("Arabic (custom)");
  });

  it("names languages in a browser language that has no theme bundle", async () => {
    vi.resetModules();
    installFetch(async () => jsonResponse({ "labels.lang_ja": "Japanese" }));
    setLanguage("sr-Latn");
    const m = await import(I18N);
    await m.init();
    expect(m.getLocale()).toBe("en");
    expect(m.languageLabel("ja")).toBe("japanski");
  });

  it("uses the bundle names when the browser language has a bundle", async () => {
    vi.resetModules();
    installFetch(async () => jsonResponse({ "labels.lang_ja": "Japonés" }));
    setLanguage("es-MX");
    const m = await import(I18N);
    await m.init();
    expect(m.languageLabel("ja")).toBe("Japonés");
  });
});

describe("setPageTitle", () => {
  it("titles a page '<name> - Fess' from page.search_title, or with the site title when no name is given", async () => {
    vi.resetModules();
    installFetch(async () => jsonResponse({ "page.title": "Fess Search", "page.search_title": "{0} - Fess" }));
    setLanguage("en");
    const m = await import(I18N);
    await m.init();
    m.setPageTitle("Help");
    expect(document.title).toBe("Help - Fess");
    m.setPageTitle();
    expect(document.title).toBe("Fess Search");
    m.setPageTitle("");
    expect(document.title).toBe("Fess Search");
  });

  it("puts a name that contains a placeholder-like or $ sequence in as written", async () => {
    vi.resetModules();
    installFetch(async () => jsonResponse({ "page.title": "Fess Search", "page.search_title": "{0} - Fess" }));
    setLanguage("en");
    const m = await import(I18N);
    await m.init();
    m.setPageTitle("$& {0}");
    expect(document.title).toBe("$& {0} - Fess");
  });
});

describe("applyDom", () => {
  it("sets textContent / placeholder / aria-label / alt from data-i18n* keys", () => {
    const root = document.createElement("div");
    root.innerHTML =
      '<span data-i18n="k.text">old</span>' +
      '<input data-i18n-placeholder="k.ph">' +
      '<button data-i18n-aria-label="k.aria">b</button>' +
      '<img data-i18n-alt="k.alt">';
    applyDom(root);
    expect(root.querySelector("[data-i18n]").textContent).toBe("k.text");
    expect(root.querySelector("[data-i18n-placeholder]").getAttribute("placeholder")).toBe("k.ph");
    expect(root.querySelector("[data-i18n-aria-label]").getAttribute("aria-label")).toBe("k.aria");
    expect(root.querySelector("[data-i18n-alt]").getAttribute("alt")).toBe("k.alt");
  });

  it("leaves a subtree with no data-i18n* markers unchanged", () => {
    const root = document.createElement("div");
    root.innerHTML = "<p>plain</p>";
    expect(() => applyDom(root)).not.toThrow();
    expect(root.querySelector("p").textContent).toBe("plain");
  });
});

describe("init", () => {
  it("resolves the locale, loads its bundle, and sets <html lang>, title, and the DOM", async () => {
    vi.resetModules();
    const fetchMock = installFetch(async () =>
      jsonResponse({ "page.title": "My Fess", "k.hello": "Hello" })
    );
    setLanguage("ja-JP");
    document.body.innerHTML = '<span data-i18n="k.hello">x</span>';
    const m = await import(I18N);
    await m.init();
    expect(m.getLocale()).toBe("ja");
    expect(document.documentElement.lang).toBe("ja");
    expect(document.title).toBe("My Fess");
    expect(document.querySelector("[data-i18n]").textContent).toBe("Hello");
    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringMatching(/\/themes\/bootstrap\/i18n\/messages\.ja\.json$/),
      { credentials: "same-origin" }
    );
  });

  it("loads the bundle of the preferred locale passed by the app", async () => {
    vi.resetModules();
    const fetchMock = installFetch(async () => jsonResponse({ "page.title": "Fess KO" }));
    setLanguage("ja-JP");
    const m = await import(I18N);
    await m.init("ko");
    expect(m.getLocale()).toBe("ko");
    expect(document.documentElement.lang).toBe("ko");
    expect(fetchMock.mock.calls[0][0]).toMatch(/\/i18n\/messages\.ko\.json$/);
  });

  it("falls back to the English bundle when the primary locale bundle is not ok", async () => {
    vi.resetModules();
    const calls = [];
    installFetch(async (url) => {
      calls.push(url);
      if (url.includes("messages.de.json")) return jsonResponse({}, { ok: false, status: 404 });
      return jsonResponse({ "page.title": "EN Title" });
    });
    setLanguage("de-DE"); // → primary "de"
    const m = await import(I18N);
    await m.init();
    expect(m.getLocale()).toBe("en");
    expect(document.documentElement.lang).toBe("en");
    expect(document.title).toBe("EN Title");
    expect(calls[0]).toContain("messages.de.json");
    expect(calls[1]).toContain("messages.en.json");
  });

  it("leaves messages empty (no throw) when both primary and English fetches fail", async () => {
    vi.resetModules();
    installFetch(async () => { throw new Error("offline"); });
    setLanguage("fr-FR"); // → primary "fr"
    const m = await import(I18N);
    await expect(m.init()).resolves.toBeUndefined();
    // English fallback also failed → locale stays at the picked "fr", messages {}.
    expect(m.getLocale()).toBe("fr");
    expect(document.documentElement.lang).toBe("fr");
    expect(m.t("any.key")).toBe("any.key");
  });
});
