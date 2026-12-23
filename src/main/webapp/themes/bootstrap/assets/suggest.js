// SPDX-License-Identifier: Apache-2.0
// Suggest (autocomplete) of the search screens: the candidate provider for /suggest-words and the
// attach of a box that offers only the suggest. Imports only lower-level modules (never search.js) so
// that search.js, app.js and advance.js can all import it without a cycle.

import * as api from "./api.js";
import { attachCandidates } from "./candidates.js";
import { MAX_CANDIDATES } from "./candidate-merge.js";

// Quiet time after the last keystroke before /suggest-words is requested.
const DEBOUNCE_MS = 150;

/**
 * The candidate provider of /suggest-words (see attachCandidates() in candidates.js): candidates for
 * the text in the box, on typing and on ArrowUp/ArrowDown.
 *
 * @param {{
 *   submitOnSelect?: boolean,
 *   lang?: string[] | (() => string[]),
 *   label?: string[] | (() => string[])
 * }} [opts] - submitOnSelect (opt-in): a chosen candidate is put into the input and a submit event is
 *   dispatched on the input's form (home page and results header, like the JSP suggestor.js); without
 *   it the candidate is only put into the input (advanced search: its other fields are still empty).
 *   lang / label: the filters sent with the request, as an array or a function (a getter works too) that
 *   is read on every request, so they follow the screen's current conditions. Nothing is sent while empty.
 * @returns {import("./candidates.js").CandidateProvider}
 */
export function createSuggestProvider(opts = {}) {
  // opts.lang / opts.label are read here, not once at creation time (a getter is read on every access).
  const readFilter = (value) => {
    const filter = typeof value === "function" ? value() : value;
    return Array.isArray(filter) ? filter : [];
  };
  return {
    icon: "fa-solid fa-magnifying-glass",
    labelKey: "aria.search_suggestions",
    debounceMs: DEBOUNCE_MS,
    // A click leaves the suggest closed: an empty box belongs to the recent searches, and typed text
    // gets its candidates from typing or the arrow keys.
    accepts: ({ trigger, query }) => query !== "" && trigger !== "click",
    fetch: async (query, options) => {
      const params = { q: query, num: MAX_CANDIDATES, fn: ["_default", "content", "title"] };
      const lang = readFilter(opts.lang);
      if (lang.length > 0) params.lang = lang;
      const label = readFilter(opts.label);
      if (label.length > 0) params.label = label;
      const env = await api.get("/suggest-words", params, options);
      return (env.suggest_words || []).map((word) => ({ type: "suggest", text: word.text || "", summary: "" }));
    },
    choose: (_candidate, { input }) => {
      if (opts.submitOnSelect) {
        const form = input.form || input.closest("form");
        if (form) form.dispatchEvent(new Event("submit"));
        return;
      }
      input.focus();
    },
  };
}

/**
 * Attach the suggest alone to a text input and its dropdown list.
 *
 * @param {HTMLInputElement} input    - the text field to attach to
 * @param {HTMLElement}      dropdown - a <ul> that will be populated with <li> suggestions
 * @param {Parameters<typeof createSuggestProvider>[0]} [opts]
 * @returns {ReturnType<typeof attachCandidates>}
 */
export function attachSuggest(input, dropdown, opts = {}) {
  return attachCandidates(input, dropdown, [createSuggestProvider(opts)]);
}
