// SPDX-License-Identifier: Apache-2.0
// SPA cache viewer for the Fess standard theme.
// Fetches cached content from /api/v2/cache/{docId} and renders it inside a
// sandboxed iframe (no allow-same-origin, no allow-scripts) so that arbitrary
// crawled HTML is fully isolated from the SPA shell.

import * as api from "./api.js";
import { t } from "./i18n.js";
import { formatDate } from "./format.js";

/**
 * Attributes whose value is a single URL. `data` is only a URL on <object>.
 */
const URL_ATTRS = ["href", "xlink:href", "src", "poster", "action", "formaction", "background"];

/**
 * Resolve a URL reference against {@code base}. Returns the value unchanged when
 * there is nothing to resolve: empty, a fragment-only reference (an anchor inside
 * the cached copy), an absolute URL (any scheme) or a value that cannot be
 * resolved against {@code base}.
 *
 * @param {string} value
 * @param {string|null} base - absolute URL of the original page
 * @returns {string}
 */
function resolveUrl(value, base) {
  const v = value.trim();
  if (v === "" || v.startsWith("#") || /^[a-z][a-z0-9+.-]*:/i.test(v)) return value;
  try {
    return new URL(v, base).href;
  } catch (e) {
    return value;
  }
}

/** Resolve the url(...) and @import "..." references of a CSS text. */
function resolveCssUrls(css, base) {
  // No two parts of the url() pattern may match the same white space: a url( that is never
  // closed would then take the cube of its length to give up on.
  return css
    .replace(/url\((?:\s*(["'])([^"')]*)\1\s*|([^"'()]*))\)/gi, (m, q, quoted, bare) => 'url("' + resolveUrl(quoted ?? bare, base).trim() + '")')
    .replace(/@import\s*(["'])([^"']*)\1/gi, (m, q, u) => '@import "' + resolveUrl(u, base) + '"');
}

/**
 * Resolve the URL of each candidate of a srcset value, keeping the descriptors.
 * A URL that ends with a comma is a candidate without descriptors.
 */
function resolveSrcset(srcset, base) {
  return srcset.replace(/([^\s,]\S*)([^,]*)/g, (m, u, descriptor) => {
    // not /,*$/, which takes quadratic time on a long run of commas
    let end = u.length;
    while (end > 0 && u[end - 1] === ",") end--;
    const commas = u.slice(end);
    const url = resolveUrl(u.slice(0, end), base);
    return url + commas + (commas ? resolveSrcset(descriptor, base) : descriptor);
  });
}

/**
 * A <base> start tag, attribute values included. One which is never closed is matched up to the end,
 * without the group, so that a page full of them is not searched again from each one.
 */
const BASE_TAG = /<base\b(?:"[^"]*"|'[^']*'|[^>"'])*(>)|<base\b(?:"[^"]*(?:"|$)|'[^']*(?:'|$)|[^>"'])*$/gi;

/**
 * Whether following a link would load another document. The frame cannot: the page's
 * policy allows only blob: frames, so the link has to open in a new tab.
 */
function leavesPage(el) {
  const href = el.getAttribute("href") ?? el.getAttribute("xlink:href");
  if (href === null) return false;
  const v = href.trim();
  return v !== "" && !v.startsWith("#") && !v.startsWith("about:srcdoc#") && !/^javascript:/i.test(v);
}

/**
 * Point a link within the page at the frame's own document: "#x" alone resolves
 * against the address of the page around the frame, which the frame cannot load.
 */
function stayInPage(el) {
  const name = el.hasAttribute("href") ? "href" : "xlink:href";
  const v = el.getAttribute(name)?.trim();
  if (v === undefined || (v !== "" && !v.startsWith("#"))) return;
  el.setAttribute(name, "about:srcdoc" + (v || "#"));
  el.removeAttribute("target");
}

/**
 * Every element of a parsed document, those in <template> contents included: DOMParser
 * leaves a declarative shadow root as a template, and the frame attaches it to the page.
 */
function allElements(root, found = []) {
  root.querySelectorAll("*").forEach(el => {
    found.push(el);
    if (el.localName === "template" && el.content) allElements(el.content, found);
  });
  return found;
}

/**
 * Keep the frame from telling anyone where it was opened from. A srcdoc document takes
 * the viewer's address as its referrer, so the document has to carry the policy: its own
 * declarations (and link pings) are dropped, and no-referrer is declared first.
 */
function sendNoReferrer(doc, elements) {
  elements.forEach(el => {
    el.removeAttribute("referrerpolicy");
    el.removeAttribute("ping");
    if (el.localName === "meta" && el.getAttribute("name")?.trim().toLowerCase() === "referrer") el.remove();
  });
  const meta = doc.createElement("meta");
  meta.setAttribute("name", "referrer");
  meta.setAttribute("content", "no-referrer");
  // Not doc.head, nor doc.documentElement below: in Firefox and WebKit an element of the page
  // named so takes its place. <head> is the second element of a parsed document.
  elements[1].prepend(meta);
}

/**
 * Parse a document the way an iframe parses its srcdoc: always in no-quirks mode. The
 * doctype put in front decides the mode, and one that the document has of its own is
 * then ignored.
 */
function parseAsFrame(html) {
  return new DOMParser().parseFromString("<!DOCTYPE html>" + html, "text/html");
}

/**
 * Rewrite the relative URLs of a cached HTML document so that they point at the
 * original site.
 *
 * The cached document starts with <base href="original address"> (cache.hbs),
 * but it is shown in a srcdoc frame that inherits the page's Content-Security-
 * Policy, whose base-uri 'self' makes the browser ignore that element, so the
 * relative links, images and styles of the cached page would resolve against
 * the viewer. They are resolved here instead, against the address the server
 * put in that element (the first <base> wins in a browser, as it did when the
 * cache was a page of its own). <base> elements are dropped because they can no longer take effect
 * and the browser reports each of them as a policy violation. The policy is not
 * relaxed, and the frame stays sandboxed without scripts.
 *
 * The document is parsed with DOMParser, which neither runs scripts nor loads
 * resources, and serialised again; nothing is inserted into the viewer's DOM.
 * A <base> must not reach that parser either: it is subject to the same policy.
 *
 * Links that leave the page open in a new tab, since the frame cannot load them;
 * links within the page are pointed at the frame's own document (stayInPage).
 * All of this applies to <template> contents too (allElements), and the document sends
 * no referrer (sendNoReferrer).
 * Links, image maps and forms are also given rel="noopener noreferrer": the frame lets
 * popups escape the sandbox, so a cached <a target="_blank" rel="opener"> would
 * otherwise open an unsandboxed window that keeps a reference to the viewer.
 * SVG anchors are included. A frame inside the cached page inherits the frame's sandbox,
 * popup escape included, and loads its own document, which cannot be rewritten here:
 * nested iframes are given an empty sandbox (no popups, no scripts), and object, embed
 * and frame elements are removed. Nested iframes lose their srcdoc too: rewriting it
 * means rewriting every depth of it, which a crafted page makes take forever.
 *
 * @param {string} html - cached document
 * @param {string|null} pageUrl - address of the original page
 * @returns {string} html with absolute URLs (not resolved without a page address) and safe link relations
 */
function rewriteDocument(html, pageUrl) {
  const doc = parseAsFrame(html.replace(BASE_TAG, (tag, close) => (close ? "" : tag)));
  const elements = allElements(doc);
  elements.forEach(el => {
    if (!pageUrl) return;
    const attrs = el.localName === "object" ? URL_ATTRS.concat("data") : URL_ATTRS;
    attrs.forEach(name => {
      const value = el.getAttribute(name);
      if (value !== null) el.setAttribute(name, resolveUrl(value, pageUrl));
    });
    ["srcset", "imagesrcset"].forEach(name => {
      const srcset = el.getAttribute(name);
      if (srcset !== null) el.setAttribute(name, resolveSrcset(srcset, pageUrl));
    });
    const style = el.getAttribute("style");
    if (style !== null && /url\(/i.test(style)) el.setAttribute("style", resolveCssUrls(style, pageUrl));
    if (el.localName === "style" && /url\(|@import/i.test(el.textContent)) el.textContent = resolveCssUrls(el.textContent, pageUrl);
  });
  elements.filter(el => el.localName === "iframe").forEach(el => {
    el.setAttribute("sandbox", "");
    el.removeAttribute("srcdoc");
  });
  elements.filter(el => ["object", "embed", "frame"].includes(el.localName) || el.tagName === "BASE").forEach(el => el.remove());
  elements.filter(el => ["a", "area", "form"].includes(el.localName)).forEach(el => {
    const tokens = (el.getAttribute("rel") || "").split(/\s+/).filter(token => token && token.toLowerCase() !== "opener");
    ["noopener", "noreferrer"].forEach(token => {
      if (!tokens.some(existing => existing.toLowerCase() === token)) tokens.push(token);
    });
    el.setAttribute("rel", tokens.join(" "));
    if (el.localName === "form") return;
    if (leavesPage(el)) el.setAttribute("target", "_blank");
    else stayInPage(el);
  });
  sendNoReferrer(doc, elements);
  return "<!DOCTYPE html>" + elements[0].outerHTML;
}

/**
 * Whether a rewritten document keeps its guarantees when it is parsed again. The frame
 * parses the string, not the tree it was serialised from, and markup can come out of
 * that round trip changed: a link that was text the first time is an element the second.
 */
function isSafe(html) {
  return allElements(parseAsFrame(html)).every(el => {
    if (el.hasAttribute("referrerpolicy") || el.hasAttribute("ping")) return false;
    switch (el.localName) {
      case "a":
      case "area":
      case "form": {
        // split as browsers split it: on ASCII white space, not on all that \s matches
        const rel = (el.getAttribute("rel") || "").toLowerCase().split(/[\t\n\f\r ]+/);
        return rel.includes("noopener") && rel.includes("noreferrer") && !rel.includes("opener");
      }
      case "meta":
        return el.getAttribute("name")?.trim().toLowerCase() !== "referrer" || el.getAttribute("content") === "no-referrer";
      case "iframe":
        return el.getAttribute("sandbox") === "" && !el.hasAttribute("srcdoc");
      case "object":
      case "embed":
      case "frame":
        return false;
      default:
        return true;
    }
  });
}

/**
 * Rewrite a cached document until the result is safe as the frame will parse it.
 *
 * @param {string} html - cached document
 * @param {string|null} pageUrl - address of the original page
 * @returns {string} the document to hand to the frame
 * @throws {Error} when three passes do not make it safe, so that nothing is shown
 */
export function resolveRelativeUrls(html, pageUrl) {
  let out = html;
  for (let pass = 0; pass < 3; pass++) {
    out = rewriteDocument(out, pageUrl);
    if (isSafe(out)) return out;
  }
  throw new Error("the cached document cannot be shown safely");
}

/**
 * Render an error state inside the cache-view section.
 *
 * @param {HTMLElement} host - the #cache-view section
 * @param {string} message - user-facing message (plain text)
 * @param {string|null} backHref - optional href for back-to-results link
 */
function renderError(host, message, backHref) {
  while (host.firstChild) host.removeChild(host.firstChild);

  if (backHref) {
    const back = document.createElement("a");
    back.href = backHref;
    back.setAttribute("data-spa", "");
    back.className = "btn btn-outline-secondary btn-sm mb-3";
    back.textContent = t("labels.cache_back_to_results");
    host.appendChild(back);
  }

  const alert = document.createElement("div");
  alert.className = "alert alert-warning";
  alert.setAttribute("role", "status");
  alert.textContent = message;
  host.appendChild(alert);
}

/**
 * Build a metadata <dl> row.
 *
 * @param {HTMLElement} dl
 * @param {string} labelKey - i18n key
 * @param {string} value - plain text value
 */
function appendMeta(dl, labelKey, value) {
  if (!value) return;
  const dt = document.createElement("dt");
  dt.className = "col-sm-3";
  dt.textContent = t(labelKey);
  const dd = document.createElement("dd");
  dd.className = "col-sm-9";
  dd.textContent = value;
  dl.appendChild(dt);
  dl.appendChild(dd);
}

/**
 * The page "back to results" leads to: the referrer when it is a page of this site, otherwise the
 * search page. The path of another site is not a path of this one, and a path that starts with
 * "//" would be read as a link to another host.
 *
 * @returns {string} href of the back link
 */
function backToResultsHref() {
  if (!document.referrer) return "search";
  const url = new URL(document.referrer);
  if (url.origin !== location.origin || url.pathname.startsWith("//")) return "search";
  return url.pathname + url.search;
}

/**
 * Render the cache viewer for the current URL parameters.
 * Reads docId (required) and queryId (optional) from location.search.
 *
 * Called by app.js route handler each time the /cache/* path is dispatched.
 */
export function attach() {
  const host = document.getElementById("cache-view");
  if (!host) return;

  const params = new URLSearchParams(location.search);
  const docId = params.get("docId");

  const backHref = backToResultsHref();

  if (!docId) {
    renderError(host, t("labels.cache_not_found"), backHref);
    return;
  }

  // Show loading indicator while fetching.
  while (host.firstChild) host.removeChild(host.firstChild);

  const backLink = document.createElement("a");
  backLink.href = backHref;
  backLink.setAttribute("data-spa", "");
  backLink.className = "btn btn-outline-secondary btn-sm mb-3";
  backLink.textContent = t("labels.cache_back_to_results");
  host.appendChild(backLink);

  const loading = document.createElement("p");
  loading.className = "text-muted";
  loading.setAttribute("aria-live", "polite");
  loading.textContent = t("labels.cache_loading");
  host.appendChild(loading);

  // Parse hq terms from the current route URL so they can be forwarded to the
  // cache API.  The search link encodes them as repeated &hq= params
  // (state.highlightParams from the search response, or a &hq=<q> fallback).
  // CacheHandler reads req.getParameterValues("hq") and passes the array to
  // ViewHelper.createCacheContent for in-page term highlighting.  [marker: cache-hq-forward]
  const hqValues = params.getAll("hq").filter(v => v !== "");
  const cacheApiParams = hqValues.length > 0 ? { hq: hqValues } : undefined;

  // True when the view was built again, or emptied because the user changed, while the copy was on
  // its way: the answer is for a page that is gone.
  let answered = false;
  const isDropped = () => !answered && loading.parentNode !== host;

  api.get("/cache/" + encodeURIComponent(docId), cacheApiParams)
    .then(env => {
      if (isDropped()) return;
      answered = true;
      // CacheHandler returns { doc_id, mimetype, content, url, created, charset }
      // inside the v2 envelope (url/created/charset added in Phase A).
      const docIdVal = env.doc_id || docId;
      const baseMime = env.mimetype || "text/html";
      const charset = env.charset || "utf-8";
      // Build a charset-aware MIME type for the Blob so the browser decodes the
      // cached document correctly even when the server omits a charset parameter.
      const mimetype = /charset=/i.test(baseMime) ? baseMime : baseMime + ";charset=" + charset;
      const content = env.content || "";
      const cacheUrl = env.url || null;
      // Format the raw stored date string for display. formatDate returns ""
      // for unparseable values, in which case we fall back to the raw string.
      // [marker: cache-created-formatdate]
      const rawCreated = env.created || null;
      const cacheCreated = rawCreated ? (formatDate(rawCreated) || rawCreated) : null;

      // Remove loading indicator.
      while (host.firstChild) host.removeChild(host.firstChild);

      // --- Back link ---
      const back = document.createElement("a");
      back.href = backHref;
      back.setAttribute("data-spa", "");
      back.className = "btn btn-outline-secondary btn-sm mb-3";
      back.textContent = t("labels.cache_back_to_results");
      host.appendChild(back);

      // --- Heading ---
      const h2 = document.createElement("h2");
      h2.textContent = t("labels.cache_title");
      host.appendChild(h2);

      // NOTE: the SPA banner ("This is a cached copy of…") is intentionally
      // suppressed here.  The API response `content` already contains a banner
      // rendered by cache.hbs ({{cache_msg}} / {{{hl_cache}}}).  Rendering a
      // second banner in the SPA shell would show the notice twice.  The metadata
      // block below (URL / mimetype / doc-id) and the back-to-results link are
      // SPA-only additions that do not duplicate anything in the iframe content.
      // The i18n key "labels.search_cache_msg" is intentionally left in the
      // bundle unused (removing it would break LabelMessageThemeParityTest).
      // [marker: cache-banner-suppressed]

      // --- Metadata block ---
      const dl = document.createElement("dl");
      dl.className = "row cache-meta mb-3";

      // URL (from the document metadata returned by the API).
      if (cacheUrl) {
        appendMeta(dl, "labels.cache_url", cacheUrl);
      }
      appendMeta(dl, "labels.cache_mimetype", mimetype);
      appendMeta(dl, "labels.cache_doc_id", docIdVal);
      if (cacheCreated) {
        appendMeta(dl, "labels.cache_indexed_at", cacheCreated);
      }

      if (dl.children.length > 0) {
        host.appendChild(dl);
      }

      // --- Relative URLs ---
      // The srcdoc frame below ignores <base href> (see resolveRelativeUrls), so the
      // cached document's relative links, images and styles are resolved up front.
      const docHtml = resolveRelativeUrls(content, cacheUrl);

      // --- Sandboxed iframe for cached content ---
      // SECURITY: cached HTML is untrusted, arbitrary content. We MUST use a
      // sandboxed iframe without allow-same-origin and without allow-scripts.
      // Never inject content into the SPA DOM directly.
      const iframe = document.createElement("iframe");
      // No allow-same-origin — prevents the iframe document from accessing the
      // parent origin. No allow-scripts — prevents any JS in cached HTML from
      // running. allow-popups lets links open in a new tab; allow-popups-to-
      // escape-sandbox ensures the opened tab is not sandboxed.
      iframe.sandbox = "allow-popups allow-popups-to-escape-sandbox";
      // srcdoc, not a blob: URL: a sandboxed frame may not navigate to its own blob:
      // URL, so no link within the page would work, and WebKit leaves such a frame
      // blank while the page's policy has frame-ancestors 'none'.
      iframe.srcdoc = docHtml;
      iframe.className = "cache-frame";
      iframe.title = t("labels.search_result_cache");
      iframe.setAttribute("aria-label", t("labels.cache_title"));

      host.appendChild(iframe);
    })
    .catch(err => {
      if (isDropped()) return;
      const isNotFound = err && (err.code === "not_found" || err.code === "NOT_FOUND" || err.httpStatus === 404);
      const msg = isNotFound
        ? t("labels.cache_not_found")
        : t("error.server");
      renderError(host, msg, backHref);
    });
}
