// Bootstrap theme i18n loader. Resolves the runtime locale once at boot: the server's
// ui_locale (?browser_lang=, session, Accept-Language — as on the JSP pages), then
// navigator.language, each by exact or primary-subtag match, then English (spec §4.6).

const SUPPORTED = ["de", "en", "es", "fr", "hi", "id", "it", "ja", "ko", "nl", "pl", "pt-BR", "ru", "tr", "zh-CN", "zh-TW"];
let messages = {};
let locale = "en";
// The requested language tag when no bundle matches it and the UI falls back to English
// (e.g. "sr-Latn"); language names are then still shown in that language.
let unbundledTag = null;

/** The supported locale matching `tag` exactly or by its primary subtag, or null. */
function matchLocale(tag) {
  if (!tag) return null;
  // Case-insensitive exact match first (e.g. "pt-BR", "zh-CN").
  const lower = String(tag).replace(/_/g, "-").toLowerCase();
  for (const s of SUPPORTED) {
    if (s.toLowerCase() === lower) return s;
  }
  const subtags = lower.split("-");
  const primary = subtags[0];
  // Chinese: the script picks the bundle when there is one (zh-Hans-HK → zh-CN, zh-Hant-CN → zh-TW), as the server
  // reads it for its own messages (LocaleUtil#toBundleLocale); without a script the region does
  // (zh-HK, zh-MO, zh-TW → zh-TW; zh, zh-SG → zh-CN).
  if (primary === "zh") {
    if (subtags.includes("hans")) return "zh-CN";
    if (subtags.includes("hant")) return "zh-TW";
    return subtags.some(s => s === "tw" || s === "hk" || s === "mo") ? "zh-TW" : "zh-CN";
  }
  // Primary-subtag match (e.g. "ja-JP" → "ja", "de-AT" → "de"). A bundle that carries a region
  // ("pt-BR") answers its bare language and the other regions ("pt", "pt-PT"), as the server reads them for its own
  // messages (LocaleUtil#toBundleLocale).
  for (const s of SUPPORTED) {
    if (s.toLowerCase() === primary) return s;
  }
  for (const s of SUPPORTED) {
    if (s.toLowerCase().split("-")[0] === primary) return s;
  }
  return null;
}

/**
 * Pick the UI locale: `preferred` (ui_locale from /api/v2/ui/config) when it names a
 * supported locale, otherwise navigator.language, otherwise English.
 *
 * @param {string} [preferred]
 */
export function pickLocale(preferred) {
  return matchLocale(preferred) || matchLocale(navigator.language) || "en";
}

export async function init(preferred) {
  locale = pickLocale(preferred);
  const requested = preferred || navigator.language;
  unbundledTag = !matchLocale(preferred) && !matchLocale(navigator.language) && requested ? requested : null;
  // Bundles load relative to this module, so they are found under any context path.
  try {
    const r = await fetch(new URL(`../i18n/messages.${locale}.json`, import.meta.url).href, { credentials: "same-origin" });
    if (!r.ok) throw new Error("i18n bundle " + locale + " HTTP " + r.status);
    messages = await r.json();
  } catch (e) {
    // Fall back to English on any failure (spec §4.6).
    if (locale !== "en") {
      try {
        const r2 = await fetch(new URL("../i18n/messages.en.json", import.meta.url).href, { credentials: "same-origin" });
        messages = await r2.json();
        locale = "en";
      } catch { messages = {}; }
    }
  }
  document.documentElement.lang = locale;
  // Update document.title from the page.title i18n key when available.
  const pageTitle = messages["page.title"];
  if (pageTitle) document.title = pageTitle;
  applyDom(document);
}

/**
 * Set document.title for a page of the SPA: "<name> - Fess" (the page.search_title pattern the
 * results page uses) or, without a name, the site title (page.title).
 *
 * @param {string} [name] - already translated page name, e.g. t("help.title")
 */
export function setPageTitle(name) {
  document.title = name ? t("page.search_title", [name]) : t("page.title");
}

/** A "{name, plural, one {...} other {...}}" choice of a message (see t()). */
const PLURAL = /\{(\w+),\s*plural,\s*((?:\w+\s*\{[^{}]*\}\s*)+)\}/g;

/**
 * Translate a message key with optional parameter substitution.
 *
 * Substitution supports two modes:
 *  - Named placeholders (Object): {name} is replaced by params.name.
 *    e.g. t("result.click_count", { n: 42 }) → "42 views"
 *  - Positional placeholders (Array): {0}, {1}, … are replaced by params[0], params[1], …
 *    e.g. t("labels.search_result_status", [total, start, end, query])
 *    → "Results 1 - 10 of 100 for foo"
 *
 * Both modes use the same {key} syntax (matching JSP MessageFormat style for
 * positional indices). Numeric string keys in an Object are also treated as
 * positional by the pattern, so { "0": "foo" } replaces {0}.
 *
 * A message can choose its wording by a number, as ICU MessageFormat does:
 *   "{n, plural, one {# view} other {# views}}"  with { n: 1 } → "1 view"
 * The categories (zero, one, two, few, many, other) are those of Intl.PluralRules for the UI
 * locale, so each language lists the forms it has; "other" is the fallback and "#" stands for
 * the number (a value that is not a number takes "other" and is shown as it is). A form cannot contain braces. A language without plural forms (Japanese) keeps
 * a plain "{n}" message.
 *
 * WARNING: substituted values are treated as plain text and must not contain
 * curly-brace placeholder patterns themselves (e.g. "{n}"). If a value might
 * contain braces, escape it before passing: val.replace(/\{/g, "&#123;").
 *
 * @param {string} key
 * @param {Array|object} [params] - positional array or named key→value map
 * @returns {string}
 */
export function t(key, params) {
  let s = messages[key] || key;
  if (params != null) {
    s = s.replace(PLURAL, (_, name, forms) => {
      const v = Array.isArray(params) ? params[Number(name)] : params[name];
      // A value that is not a number (an already formatted "1,234") takes the "other" form and is shown as it is.
      const n = v == null || v === "" ? NaN : Number(v);
      const byCategory = {};
      for (const m of forms.matchAll(/(\w+)\s*\{([^{}]*)\}/g)) byCategory[m[1]] = m[2];
      const text = byCategory[Number.isNaN(n) ? "other" : new Intl.PluralRules(locale).select(n)] ?? byCategory.other ?? "";
      return text.replace(/#/g, v == null ? "" : String(v));
    });
    s = s.replace(/\{([^{}]+)\}/g, (_, k) => {
      const v = Array.isArray(params) ? params[Number(k)] : params[k];
      return v == null ? "" : String(v);
    });
  }
  return s;
}

export function getLocale() { return locale; }

/**
 * Return a human-readable language name for a BCP-47 or underscore-variant code.
 *
 * Resolution order:
 *  0. When the requested language has no theme bundle (the UI fell back to English),
 *     Intl.DisplayNames in that language — the JSP pages named languages in the
 *     browser's locale, e.g. "japanski" for sr-Latn.
 *  1. Theme i18n key "labels.lang_<value>" — used when it resolves to something
 *     other than the raw key string.
 *  2. Intl.DisplayNames in the current UI locale — robust for the ~53 server
 *     language codes that the theme i18n files do not cover.
 *  3. fallbackLabel or value as last resort.
 *
 * @param {string} value         - language code from the server (e.g. "ar", "pt_BR", "zh_CN")
 * @param {string} [fallbackLabel] - label supplied by server (used when i18n + Intl both fail)
 * @returns {string}
 */
export function languageLabel(value, fallbackLabel) {
  if (!value) return fallbackLabel || value || "";

  // Normalize underscore variants (e.g. pt_BR → pt-BR) for Intl
  const normalized = value.replace(/_/g, "-");

  // Step 0: a requested language without a theme bundle
  if (unbundledTag) {
    const name = intlLanguageName(unbundledTag, normalized, value);
    if (name) return name;
  }

  // Step 1: try theme i18n key
  const key = "labels.lang_" + value;
  const translated = t(key);
  if (translated !== key) return translated;

  // Step 2: Intl in the UI locale
  const name = intlLanguageName(locale, normalized, value);
  if (name) return name;

  // Step 3: fallback
  return fallbackLabel || value;
}

/** Intl.DisplayNames name of `normalized` in `displayLocale`, or null when Intl has none. */
function intlLanguageName(displayLocale, normalized, value) {
  try {
    const dn = new Intl.DisplayNames([displayLocale, "en"], { type: "language" });
    const name = dn.of(normalized);
    if (name && name !== normalized && name !== value) return name;
  } catch (e) {
    // Intl.DisplayNames not supported or invalid tag — fall through
  }
  return null;
}

/**
 * Apply i18n translations to all data-i18n* elements within root.
 * Call this on any dynamically-inserted subtree to localise new content.
 *
 * @param {Document|Element} root
 */
export function applyDom(root) {
  root.querySelectorAll("[data-i18n]").forEach(el => { el.textContent = t(el.dataset.i18n); });
  root.querySelectorAll("[data-i18n-placeholder]").forEach(el => { el.setAttribute("placeholder", t(el.dataset.i18nPlaceholder)); });
  root.querySelectorAll("[data-i18n-aria-label]").forEach(el => { el.setAttribute("aria-label", t(el.dataset.i18nAriaLabel)); });
  root.querySelectorAll("[data-i18n-alt]").forEach(el => { el.setAttribute("alt", t(el.dataset.i18nAlt)); });
}
