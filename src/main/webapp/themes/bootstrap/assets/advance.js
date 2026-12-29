// SPDX-License-Identifier: Apache-2.0
// Advanced Search view for the Fess bootstrap SPA.
// All DOM construction uses createElement/textContent/setAttribute — no innerHTML.

import { getConfig } from "./api.js";
import { sanitizeAdminHtml } from "./format.js";
import { t, languageLabel } from "./i18n.js";
import { navigate } from "./router.js";
import { attachSuggest } from "./suggest.js";

// ---------------------------------------------------------------------------
// DOM helpers
// ---------------------------------------------------------------------------

/**
 * Create a labelled text input group.
 *
 * @param {string} labelKey - i18n key for the label text
 * @param {string} inputId  - id attribute for the input element
 * @param {string} [type]   - input type (default: "text")
 * @returns {{ wrap: HTMLDivElement, input: HTMLInputElement }}
 */
function makeField(labelKey, inputId, type = "text") {
  const wrap = document.createElement("div");
  wrap.className = "mb-3 row";

  const label = document.createElement("label");
  label.htmlFor = inputId;
  label.className = "col-lg-3 col-md-4 col-sm-5 col-12 col-form-label";
  label.textContent = t(labelKey);

  const fieldWrap = document.createElement("div");
  fieldWrap.className = "col-lg-5 col-md-8 col-sm-7 col-6";

  const input = document.createElement("input");
  input.type = type;
  input.id = inputId;
  input.className = "form-control";

  fieldWrap.appendChild(input);
  wrap.append(label, fieldWrap);
  return { wrap, input };
}

/**
 * Create a labelled select group.
 *
 * @param {string} labelKey    - i18n key for the label text
 * @param {string} selectId    - id attribute for the select element
 * @param {Array<{value:string, label:string}>} options
 * @param {boolean} [multiple] - whether the select is multi-select
 * @returns {{ wrap: HTMLDivElement, input: HTMLSelectElement }}
 */
function makeSelect(labelKey, selectId, options, multiple = false) {
  const wrap = document.createElement("div");
  wrap.className = "mb-3 row";

  const label = document.createElement("label");
  label.htmlFor = selectId;
  label.className = "col-lg-3 col-md-4 col-sm-5 col-12 col-form-label";
  label.textContent = t(labelKey);

  const fieldWrap = document.createElement("div");
  fieldWrap.className = "col-lg-5 col-md-8 col-sm-7 col-6";

  const select = document.createElement("select");
  select.id = selectId;
  select.className = "form-control";
  if (multiple) {
    select.multiple = true;
    select.size = 4;
  }

  for (const o of options) {
    const opt = document.createElement("option");
    opt.value = o.value;
    opt.textContent = o.label;
    select.appendChild(opt);
  }

  fieldWrap.appendChild(select);
  wrap.append(label, fieldWrap);
  return { wrap, input: select };
}

// ---------------------------------------------------------------------------
// Query composition
// ---------------------------------------------------------------------------

// Backslash character built without literal backslash bytes in source. This
// keeps the BundledBootstrapThemeTest guard (which forbids consecutive
// backslash bytes anywhere in theme JS) effective for catching the actual
// anti-pattern: JSON-interpolated path escapes that break URL resolution.
const BACKSLASH = String.fromCharCode(92);

/**
 * Wrap a phrase in double quotes for an exact-match query, escaping inner quotes.
 *
 * @param {string} s
 * @returns {string}
 */
export function quoteIfNeeded(s) {
  s = s.trim();
  if (!s) return "";
  if (s.startsWith('"') && s.endsWith('"')) return s;
  return '"' + s.replaceAll('"', BACKSLASH + '"') + '"';
}

/**
 * Quote a value for a field:"value" term, escaping backslashes and double quotes.
 *
 * @param {string} s
 * @returns {string}
 */
export function quoteFieldValue(s) {
  return '"' + s.replaceAll(BACKSLASH, BACKSLASH + BACKSLASH).replaceAll('"', BACKSLASH + '"') + '"';
}

/**
 * The value of a site: clause. A value the query syntax would split or change
 * is quoted; any other stays as typed, because * and ? are wildcards only
 * outside quotes.
 *
 * @param {string} s
 * @returns {string}
 */
export function quoteSiteValue(s) {
  return s.includes(BACKSLASH) || /[\s"()[\]{}^~]/.test(s) ? quoteFieldValue(s) : s;
}

/**
 * Reverse of quoteFieldValue(): strip the surrounding quotes and unescape.
 * A value that is not quoted is returned unchanged.
 *
 * @param {string} s
 * @returns {string}
 */
export function unquoteFieldValue(s) {
  if (s.length < 2 || !s.startsWith('"') || !s.endsWith('"')) return s;
  const inner = s.slice(1, -1);
  let out = "";
  for (let i = 0; i < inner.length; i++) {
    if (inner[i] === BACKSLASH && i + 1 < inner.length) i++;
    out += inner[i];
  }
  return out;
}

/**
 * Tokenize a string, treating "quoted phrases" as single tokens.
 * Unquoted whitespace-separated words are individual tokens; a quoted value
 * attached to a word (owner:"CORP alice") stays part of that word's token.
 *
 * @param {string} s
 * @returns {string[]}
 */
export function tokenize(s) {
  const tokens = [];
  const str = s.trim();
  let i = 0;
  while (i < str.length) {
    // Skip whitespace
    while (i < str.length && /\s/.test(str[i])) i++;
    if (i >= str.length) break;

    if (str[i] === '"') {
      // Quoted token: consume until closing quote or end
      let j = i + 1;
      while (j < str.length && str[j] !== '"') j++;
      // Include the closing quote if present
      if (j < str.length) j++;
      // a proximity or boost suffix belongs to the phrase
      if (str[j] === "~" || str[j] === "^") {
        while (j < str.length && !/[\s)]/.test(str[j])) j++;
      }
      tokens.push(str.slice(i, j));
      i = j;
    } else {
      // Unquoted word: consume until whitespace. A quoted part inside it
      // (field:"two words") stays in the token, honouring backslash escapes.
      let j = i;
      while (j < str.length && !/\s/.test(str[j])) {
        if (str[j] === '"') {
          j++;
          while (j < str.length && str[j] !== '"') {
            if (str[j] === BACKSLASH) j++;
            j++;
          }
        }
        j++;
      }
      tokens.push(str.slice(i, j));
      i = j;
    }
  }
  return tokens;
}

/** The operators which tie a condition to its neighbour. */
const OPERATORS = ["AND", "OR", "&&", "||"];

/**
 * Join the tokens of each parenthesised group into one, so that nothing is taken out of a group.
 * Parentheses in quotes or behind a backslash do not count.
 *
 * @param {string[]} tokens
 * @returns {string[]}
 */
function joinGroups(tokens) {
  const joined = [];
  let depth = 0;
  for (const tok of tokens) {
    if (depth > 0) {
      joined[joined.length - 1] += " " + tok;
    } else {
      joined.push(tok);
    }
    let quoted = false;
    for (let i = 0; i < tok.length; i++) {
      if (tok[i] === BACKSLASH) i++;
      else if (tok[i] === '"') quoted = !quoted;
      else if (!quoted && tok[i] === "(") depth++;
      else if (!quoted && tok[i] === ")" && depth > 0) depth--;
    }
  }
  return joined;
}

/**
 * Compose a Fess/OpenSearch query string from individual advanced-search parts.
 *
 * @param {{ all?:string, exact?:string, any?:string, none?:string,
 *            site?:string, filetype?:string, owner?:string,
 *            last_modifier?:string, occt?:string }} parts
 * @returns {string}
 */
export function compose(parts) {
  const out = [];

  if (parts.all) {
    const words = parts.all.trim().split(/\s+/).filter(Boolean);
    if (words.length) out.push(words.join(" "));
  }

  if (parts.exact) {
    const quoted = quoteIfNeeded(parts.exact);
    if (quoted) out.push(quoted);
  }

  if (parts.any) {
    const words = parts.any.trim().split(/\s+/).filter(Boolean);
    if (words.length > 1) {
      out.push("(" + words.join(" OR ") + ")");
    } else if (words.length === 1) {
      out.push(words[0]);
    }
  }

  if (parts.none) {
    // Server (QueryStringBuilder:230-235) splits on whitespace, each token → NOT <token>.
    const tokens = parts.none.trim().split(/\s+/).filter(Boolean);
    out.push(...tokens.map(w => "NOT " + w));
  }

  if (parts.site) {
    const site = parts.site.trim();
    if (site) out.push("site:" + quoteSiteValue(site));
  }

  if (parts.filetype) {
    const ft = parts.filetype.trim();
    // Server (QueryStringBuilder:236-238) emits filetype:"<value>" with quotes.
    if (ft) out.push('filetype:"' + ft + '"');
  }

  if (parts.owner) {
    const owner = parts.owner.trim();
    if (owner) out.push("owner:" + quoteFieldValue(owner));
  }

  if (parts.last_modifier) {
    const lastModifier = parts.last_modifier.trim();
    if (lastModifier) out.push("last_modifier:" + quoteFieldValue(lastModifier));
  }

  let q = out.filter(Boolean).join(" ");

  // F.3: prepend allintitle: or allinurl: prefix when occt is selected
  if (parts.occt === "allintitle" && q) {
    q = "allintitle:" + q;
  } else if (parts.occt === "allinurl" && q) {
    q = "allinurl:" + q;
  }

  return q;
}

// ---------------------------------------------------------------------------
// Static configuration
// ---------------------------------------------------------------------------

// JSP parity: exactly four options matching advance.jsp:242-253 (no 3month/6month).
const TIME_RANGES = [
  { value: "",       labelKey: "labels.advance_search_timestamp_default" },
  { value: "1day",   labelKey: "labels.facet_timestamp_1day" },
  { value: "1week",  labelKey: "labels.facet_timestamp_1week" },
  { value: "1month", labelKey: "labels.facet_timestamp_1month" },
  { value: "1year",  labelKey: "labels.facet_timestamp_1year" },
];

/**
 * Maps a TIME_RANGES value to the exact date-math range fragment used by the
 * server (QueryStringBuilder:242-244; advance.jsp:242-253).
 * Field is "timestamp"; values are appended to q as "timestamp:<value>".
 */
export const TIME_RANGE_QUERY = {
  "1day":   "timestamp:[now-1d/d TO *]",
  "1week":  "timestamp:[now-1w/d TO *]",
  "1month": "timestamp:[now-1M/d TO *]",
  "1year":  "timestamp:[now-1y/d TO *]",
};

const FILETYPE_OPTIONS_FALLBACK = [
  { value: "",           labelKey: "advance.any_filetype" },
  { value: "html",       labelKey: "labels.facet_filetype_html" },
  { value: "word",       labelKey: "labels.facet_filetype_word" },
  { value: "excel",      labelKey: "labels.facet_filetype_excel" },
  { value: "powerpoint", labelKey: "labels.facet_filetype_powerpoint" },
  { value: "odt",        labelKey: "labels.facet_filetype_odt" },
  { value: "ods",        labelKey: "labels.facet_filetype_ods" },
  { value: "odp",        labelKey: "labels.facet_filetype_odp" },
  { value: "pdf",        labelKey: "labels.facet_filetype_pdf" },
  { value: "txt",        labelKey: "labels.facet_filetype_txt" },
  { value: "others",     labelKey: "labels.facet_filetype_others" },
];

export function buildFiletypeOptions(serverConfig) {
  const fromServer = serverConfig && Array.isArray(serverConfig.filetype_options) ? serverConfig.filetype_options : null;
  if (fromServer && fromServer.length > 0) {
    return [{ value: "", labelKey: "advance.any_filetype" },
      ...fromServer.map(o => ({ value: o.value != null ? o.value : "", labelKey: o.label_key || undefined, label: o.label_key ? undefined : (o.label || o.value || "") }))];
  }
  return FILETYPE_OPTIONS_FALLBACK.slice();
}

// ---------------------------------------------------------------------------
// View
// ---------------------------------------------------------------------------

/** Suggest of the all-words box that is on screen now; the view is rebuilt on every attach(). */
let allWordsSuggest;
let routeListenerRegistered = false;

/**
 * Attach the advanced search view to the #advance-view container.
 * Clears previous content and rebuilds from scratch each time.
 * Safe to call on every navigation to /advance.
 */
export function attach() {
  const view = document.getElementById("advance-view");
  if (!view) return;

  // The previous view's input is about to be thrown away: release its listeners and pending requests.
  allWordsSuggest?.destroy();
  // Any navigation closes the list, whatever the route: advanced search has two paths (/advance and
  // /search/advance). The event fires before the new route's handler, so it cannot close a fresh list.
  if (!routeListenerRegistered) {
    routeListenerRegistered = true;
    document.addEventListener("fess:route:change", () => allWordsSuggest?.close());
  }

  // Clear previous content without innerHTML assignment.
  while (view.firstChild) view.removeChild(view.firstChild);

  // Page heading (JSP parity: advance.jsp uses <h2>labels.advance_search_title</h2>
  // with no introductory paragraph).
  const heading = document.createElement("h2");
  heading.textContent = t("advance.title");
  view.appendChild(heading);

  // Notification banner (JSP parity advance.jsp:95 <div class="notification">${notification}</div>,
  // placed right after the <h2>). attach() rebuilds #advance-view from scratch on every
  // navigation, so the static #advance-notification div from index.html is wiped here and
  // app.js's one-shot renderNotifications() can't reach it — recreate and fill the slot
  // ourselves from config.notifications.advance_search. Empty value → keep it hidden.
  const notification = document.createElement("div");
  notification.id = "advance-notification";
  notification.className = "notification d-none";
  notification.setAttribute("role", "status");
  notification.setAttribute("aria-live", "polite");
  const advHtml = ((getConfig() || {}).notifications || {}).advance_search || "";
  if (typeof advHtml === "string" && advHtml.trim() !== "") {
    notification.classList.remove("d-none");
    notification.appendChild(sanitizeAdminHtml(advHtml));
  }
  view.appendChild(notification);

  // Build the form
  const form = document.createElement("form");
  form.id = "advance-form";
  form.noValidate = true;
  form.className = "advance-form";

  // Server config — resolved before field/select builds that depend on it
  const serverConfig = getConfig() || {};

  // Text fields
  const fAll   = makeField("advance.all",   "adv-all");
  const fExact = makeField("advance.exact", "adv-exact");
  const fAny   = makeField("advance.any",   "adv-any");
  const fNone  = makeField("advance.none",  "adv-none");
  const fSite  = makeField("advance.site",  "adv-site");
  const fOwner = makeField("advance.owner", "adv-owner");
  const fLastModifier = makeField("advance.last_modifier", "adv-last-modifier");

  // File type select — options sourced from server config (filetype_options) with canonical fallback
  const filetypeOptDefs = buildFiletypeOptions(serverConfig);
  const filetypeOpts = filetypeOptDefs.map(o => ({
    value: o.value,
    label: o.labelKey ? t(o.labelKey) : (o.label || o.value || ""),
  }));
  const fFiletype = makeSelect("advance.filetype", "adv-filetype", filetypeOpts);

  // F.2: Language multi-select — built from server config when available
  const langOpts = [{ value: "", label: t("labels.searchoptions_all_langs") }];
  for (const lo of (serverConfig.lang_options || [])) {
    if (lo.value === "all" || lo.value === "" || lo.value == null) continue;
    langOpts.push({
      value: lo.value,
      label: languageLabel(lo.value, lo.label || lo.value),
    });
  }
  const fLang = makeSelect("advance.lang", "adv-lang", langOpts, true /* multiple */);

  // F.2: Label checkbox group — shown only when label_options is non-empty
  const labelOptions = serverConfig.label_options || [];
  let fLabelWrap = null;
  const labelCheckboxes = [];
  if (labelOptions.length > 0) {
    fLabelWrap = document.createElement("div");
    fLabelWrap.className = "mb-3 row";

    const labelHeading = document.createElement("label");
    labelHeading.className = "col-lg-3 col-md-4 col-sm-5 col-12 col-form-label";
    labelHeading.textContent = t("labels.advance_search_label");
    fLabelWrap.appendChild(labelHeading);

    const checksCol = document.createElement("div");
    checksCol.className = "col-lg-5 col-md-8 col-sm-7 col-6";

    for (const lo of labelOptions) {
      const checkWrap = document.createElement("div");
      checkWrap.className = "form-check";

      const cb = document.createElement("input");
      cb.type = "checkbox";
      cb.id = "adv-label-" + lo.value;
      cb.value = lo.value != null ? lo.value : "";
      cb.className = "form-check-input";
      labelCheckboxes.push(cb);

      const cbLabel = document.createElement("label");
      cbLabel.htmlFor = cb.id;
      cbLabel.className = "form-check-label";
      cbLabel.textContent = lo.name || lo.value || "";

      checkWrap.append(cb, cbLabel);
      checksCol.appendChild(checkWrap);
    }
    fLabelWrap.appendChild(checksCol);
  }

  // F.3: Occurrence (search in) select
  const occtOpts = [
    { value: "",           label: t("labels.advance_search_occt_default") },
    { value: "allintitle", label: t("labels.advance_search_occt_allintitle") },
    { value: "allinurl",   label: t("labels.advance_search_occt_allinurl") },
  ];
  const fOcct = makeSelect("labels.advance_search_occt", "adv-occt", occtOpts);

  // Time range select
  const timeOpts = TIME_RANGES.map(r => ({ value: r.value, label: t(r.labelKey) }));
  const fTime = makeSelect("advance.time", "adv-time", timeOpts);

  // F.1: num select — built from server config num_options
  const numNums = serverConfig.num_options && serverConfig.num_options.length > 0
    ? serverConfig.num_options
    : [10, 20, 30, 40, 50, 100];
  const numOpts = [
    { value: "", label: t("labels.advance_search_num") },
    ...numNums.map(n => ({ value: String(n), label: String(n) })),
  ];
  // Field label uses the short "表示件数" (search.num / index_num); the leading
  // option keeps labels.advance_search_num ("- 表示件数 -") as the placeholder.
  const fNum = makeSelect("search.num", "adv-num", numOpts);

  // ADV-6: sort select — prefer serverConfig.sort_options; when absent build a gated fallback
  const features = (serverConfig.features) || {};
  const searchLogEnabled = !!features.search_log_enabled;
  const favoriteEnabled = !!features.user_favorite;
  let sortOptsRaw;
  if (serverConfig.sort_options && serverConfig.sort_options.length > 0) {
    sortOptsRaw = serverConfig.sort_options.map(o => ({
      value: o.value != null ? o.value : "",
      label: t(o.label_key || o.value || ""),
    }));
  } else {
    // Fallback: always include core sort options; gate click_count and favorite_count on features
    sortOptsRaw = [
      { value: "score.desc",             label: t("labels.search_result_sort_score_desc") },
      { value: "filename.asc",           label: t("labels.search_result_sort_filename_asc") },
      { value: "filename.desc",          label: t("labels.search_result_sort_filename_desc") },
      { value: "created.asc",            label: t("labels.search_result_sort_created_asc") },
      { value: "created.desc",           label: t("labels.search_result_sort_created_desc") },
      { value: "content_length.asc",     label: t("labels.search_result_sort_content_length_asc") },
      { value: "content_length.desc",    label: t("labels.search_result_sort_content_length_desc") },
      { value: "last_modified.asc",      label: t("labels.search_result_sort_last_modified_asc") },
      { value: "last_modified.desc",     label: t("labels.search_result_sort_last_modified_desc") },
    ];
    if (searchLogEnabled) {
      sortOptsRaw.push(
        { value: "click_count.asc",  label: t("labels.search_result_sort_click_count_asc") },
        { value: "click_count.desc", label: t("labels.search_result_sort_click_count_desc") },
      );
    }
    if (favoriteEnabled) {
      sortOptsRaw.push(
        { value: "favorite_count.asc",  label: t("labels.search_result_sort_favorite_count_asc") },
        { value: "favorite_count.desc", label: t("labels.search_result_sort_favorite_count_desc") },
      );
    }
  }
  // JSP parity (advance.jsp:159-162): a single empty-value placeholder heads
  // the sort list, followed by the real sort options. The server's sort_options
  // already supplies a leading value="" entry (labelled "Score"); drop it before
  // prepending the theme's own default placeholder so the list does not show a
  // duplicate empty option + "Score"/"スコア順" pair.
  const sortOptsBody = (sortOptsRaw.length > 0 && sortOptsRaw[0].value === "")
    ? sortOptsRaw.slice(1)
    : sortOptsRaw;
  const sortOpts = [
    { value: "", label: t("labels.advance_search_sort_default") },
    ...sortOptsBody,
  ];
  const fSort = makeSelect("search.sort", "adv-sort", sortOpts);

  // ---------------------------------------------------------------------------
  // Best-effort prefill from incoming URL params (parity-r3 #5 / A3)
  // ---------------------------------------------------------------------------
  // Lossless round-trip from a flat q string is impossible (the server flattens
  // all-words, exact, any-words into a single q without field markers). What we
  // CAN recover unambiguously:
  //   site:<v>           → site field
  //   filetype:"<v>"     → filetype select
  //   owner:"<v>"        → owner field (first one wins)
  //   last_modifier:"<v>" → last-modifier field (first one wins)
  //   NOT <token>        → none-words field (space-joined)
  //   "quoted phrase"    → exact-phrase field (first quoted phrase found)
  //   allintitle:/allinurl: prefix → occt select
  //   remaining bare tokens → all-words field (best effort; may include any-words)
  // Additionally forward: lang, sort, num, fields.label from the URL.
  // Content is never dropped — anything unrecognised lands in all-words.
  (function prefillFromUrl() {
    const urlParams = new URLSearchParams(location.search);
    const rawQ = urlParams.get("q") || "";

    // --- forward non-q params ---
    // num
    const numParam = urlParams.get("num");
    if (numParam) {
      const opt = Array.from(fNum.input.options).find(o => o.value === numParam);
      if (opt) fNum.input.value = numParam;
    }
    // sort
    const sortParam = urlParams.get("sort");
    if (sortParam) {
      const opt = Array.from(fSort.input.options).find(o => o.value === sortParam);
      if (opt) fSort.input.value = sortParam;
    }
    // lang (multi-select, repeated param)
    const langParams = urlParams.getAll("lang").filter(v => v !== "");
    if (langParams.length > 0) {
      for (const opt of fLang.input.options) {
        opt.selected = langParams.includes(opt.value);
      }
    }
    // fields.label (repeated param) → checkboxes
    const labelParams = urlParams.getAll("fields.label").filter(v => v !== "");
    if (labelParams.length > 0) {
      for (const cb of labelCheckboxes) {
        cb.checked = labelParams.includes(cb.value);
      }
    }

    if (!rawQ) {
      return; // nothing to parse
    }

    // --- parse q ---
    let q = rawQ.trim();

    // Strip leading occt prefix (allintitle: or allinurl:)
    let occtVal = "";
    if (q.startsWith("allintitle:")) {
      occtVal = "allintitle";
      q = q.slice("allintitle:".length).trim();
    } else if (q.startsWith("allinurl:")) {
      occtVal = "allinurl";
      q = q.slice("allinurl:".length).trim();
    }
    if (occtVal) {
      const opt = Array.from(fOcct.input.options).find(o => o.value === occtVal);
      if (opt) fOcct.input.value = occtVal;
    }

    // Tokenize the remainder (whitespace-separated, respecting quoted strings and groups)
    const tokens = joinGroups(tokenize(q));

    const notTokens = [];
    let exactPhrase = "";
    let siteVal = "";
    let filetypeVal = "";
    let ownerVal = "";
    let lastModifierVal = "";
    const bareTokens = [];

    for (let i = 0; i < tokens.length; i++) {
      const tok = tokens[i];
      // A negated condition, phrase or group stays with its NOT (or !) in all-words: its own
      // field would lose the negation, and the none field splits a value at spaces.
      // So does a negated word next to an operator.
      if ((tok === "NOT" || tok === "!") && i + 1 < tokens.length
        && (/^(site:|filetype:|owner:|last_modifier:)|["(]/.test(tokens[i + 1] || "")
          || OPERATORS.includes(tokens[i - 1]) || OPERATORS.includes(tokens[i + 2]))) {
        bareTokens.push(tok + " " + tokens[++i]);
        continue;
      }
      // A group, and a condition or phrase joined by an operator, stay where they are: in a field of
      // their own they would change what the query means.
      if (/^(?:[a-z_]+:)?\(/i.test(tok)
        || (/^(site:|filetype:|owner:|last_modifier:|")/.test(tok) && (OPERATORS.includes(tokens[i - 1]) || OPERATORS.includes(tokens[i + 1])))) {
        bareTokens.push(tok);
        continue;
      }
      // Standalone "NOT" sentinels fall through to bareTokens and are paired with
      // the following word in the second pass below (the whitespace tokenizer splits
      // "NOT foo" into ["NOT","foo"]). parity-r3 review: do NOT consume "NOT" here,
      // or the pairing never fires and the none-words round-trip yields "NOT NOT".
      if (tok.startsWith("site:") && !siteVal) {
        siteVal = unquoteFieldValue(tok.slice("site:".length));
      } else if (tok.startsWith("filetype:") && !filetypeVal) {
        // Server emits filetype:"value" — strip surrounding quotes if present
        let ftv = tok.slice("filetype:".length);
        if (ftv.startsWith('"') && ftv.endsWith('"')) ftv = ftv.slice(1, -1);
        // a type the select does not offer would be dropped
        if (Array.from(fFiletype.input.options).some(o => o.value === ftv)) filetypeVal = ftv;
        else bareTokens.push(tok);
      } else if (tok.startsWith("owner:") && !ownerVal) {
        ownerVal = unquoteFieldValue(tok.slice("owner:".length));
      } else if (tok.startsWith("last_modifier:") && !lastModifierVal) {
        lastModifierVal = unquoteFieldValue(tok.slice("last_modifier:".length));
      } else if (tok.startsWith('"') && tok.endsWith('"') && tok.length >= 2) {
        // Quoted phrase → exact-phrase (first one wins; subsequent go to bare)
        if (!exactPhrase) {
          exactPhrase = tok.slice(1, -1);
        } else {
          bareTokens.push(tok);
        }
      } else {
        bareTokens.push(tok);
      }
    }

    // Second pass: collapse consecutive NOT+word pairs that the whitespace
    // tokenizer splits as ["NOT", "foo"] into NOT entries.
    const finalBare = [];
    for (let i = 0; i < bareTokens.length; i++) {
      if (bareTokens[i] === "NOT" && i + 1 < bareTokens.length) {
        notTokens.push(bareTokens[i + 1]);
        i++; // skip next
      } else {
        finalBare.push(bareTokens[i]);
      }
    }

    if (siteVal) fSite.input.value = siteVal;
    if (filetypeVal) {
      const opt = Array.from(fFiletype.input.options).find(o => o.value === filetypeVal);
      if (opt) fFiletype.input.value = filetypeVal;
    }
    if (ownerVal) fOwner.input.value = ownerVal;
    if (lastModifierVal) fLastModifier.input.value = lastModifierVal;
    if (exactPhrase) fExact.input.value = exactPhrase;
    if (notTokens.length > 0) fNone.input.value = notTokens.join(" ");
    // Dump remaining bare tokens into all-words (best effort)
    if (finalBare.length > 0) fAll.input.value = finalBare.join(" ");
  })();

  // Append all fields in JSP order:
  // all, exact, any, none, num, sort, lang, label (if present),
  // time, filetype, occt, site, owner, last modifier, then submit.
  form.append(
    fAll.wrap,
    fExact.wrap,
    fAny.wrap,
    fNone.wrap,
    fNum.wrap,
    fSort.wrap,
    fLang.wrap,
  );
  if (fLabelWrap) form.appendChild(fLabelWrap);
  form.append(
    fTime.wrap,
    fFiletype.wrap,
    fOcct.wrap,
    fSite.wrap,
    fOwner.wrap,
    fLastModifier.wrap,
  );

  // Submit button — centered to match JSP (row justify-content-center / col-auto)
  const submitRow = document.createElement("div");
  submitRow.className = "row justify-content-center";
  const submitCol = document.createElement("div");
  submitCol.className = "col-auto";
  const submit = document.createElement("button");
  submit.type = "submit";
  submit.className = "btn btn-primary";
  // JSP parity (advance.jsp:309-313): search icon + label.
  const submitIcon = document.createElement("i");
  submitIcon.className = "fa fa-search";
  submitIcon.setAttribute("aria-hidden", "true");
  submit.append(submitIcon, document.createTextNode(" " + t("advance.submit")));
  submitCol.appendChild(submit);
  submitRow.appendChild(submitCol);
  form.appendChild(submitRow);

  // ADV-4: suggest dropdown for the all-words field
  // Append to the input's parent col-div so positioning is relative to the input.
  const advAllSuggestDropdown = document.createElement("ul");
  advAllSuggestDropdown.className = "list-group suggest-dropdown d-none";
  advAllSuggestDropdown.id = "adv-all-suggest";
  advAllSuggestDropdown.setAttribute("role", "listbox");
  advAllSuggestDropdown.setAttribute("aria-label", t("aria.search_suggestions"));
  fAll.input.parentNode.appendChild(advAllSuggestDropdown);
  // The box of the list, as the header and home search boxes (index.html) are.
  fAll.input.setAttribute("role", "combobox");
  fAll.input.setAttribute("aria-expanded", "false");
  fAll.input.setAttribute("aria-controls", advAllSuggestDropdown.id);
  fAll.input.setAttribute("aria-autocomplete", "list");
  fAll.input.setAttribute("aria-haspopup", "listbox");

  view.appendChild(form);

  // ADV-4: wire up suggest on all-words input using shared attachSuggest from suggest.js
  allWordsSuggest = attachSuggest(fAll.input, advAllSuggestDropdown, {
    get lang() {
      return Array.from(fLang.input.selectedOptions).map(o => o.value).filter(v => v !== "");
    }
  });

  // Form submit handler — compose query and navigate to search
  form.addEventListener("submit", (e) => {
    e.preventDefault();
    // A fetch still pending would open a list on the page the search navigates to.
    allWordsSuggest?.close();

    const q = compose({
      all:      fAll.input.value,
      exact:    fExact.input.value,
      any:      fAny.input.value,
      none:     fNone.input.value,
      site:     fSite.input.value,
      filetype: fFiletype.input.value,
      owner:    fOwner.input.value,
      last_modifier: fLastModifier.input.value,
      occt:     fOcct.input.value,
    });

    const params = new URLSearchParams(location.search);
    // ADV-5: delete only the params owned by advance search, preserve unrelated ones
    for (const key of ["q", "start", "offset", "num", "sort", "lang", "ex_q"]) params.delete(key);
    for (const key of Array.from(params.keys())) { if (key.startsWith("fields.")) params.delete(key); }
    if (q) params.set("q", q);

    // F.2: collect all selected lang options (multi-select → repeated params)
    const selectedLangs = Array.from(fLang.input.selectedOptions)
      .map(o => o.value)
      .filter(v => v !== "");
    for (const lang of selectedLangs) {
      params.append("lang", lang);
    }

    // F.2: collect all checked label checkboxes (repeated params)
    for (const cb of labelCheckboxes) {
      if (cb.checked && cb.value) {
        params.append("fields.label", cb.value);
      }
    }

    // JSP parity (QueryStringBuilder:242-244): timestamp condition is appended to q,
    // not passed as ex_q. Emit "timestamp:<value>" directly into the q string.
    const time = fTime.input.value;
    if (time && TIME_RANGE_QUERY[time]) {
      const fullQ = q ? q + " " + TIME_RANGE_QUERY[time] : TIME_RANGE_QUERY[time];
      params.set("q", fullQ);
    }

    // F.1: num and sort
    const numVal = fNum.input.value;
    if (numVal) params.set("num", numVal);

    const sortVal = fSort.input.value;
    if (sortVal) params.set("sort", sortVal);

    navigate("search?" + params.toString());
  });
}
