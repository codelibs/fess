// SPDX-License-Identifier: Apache-2.0
// Shares the rows of one candidate list between the recent searches and the suggest: drops the
// suggestions that repeat a shown recent search and limits how many of each are shown. It only works on
// the entries of candidates.js, without the DOM or the API.

/** Rows of a list for typed text, and so the number of words the suggest asks for. */
export const MAX_CANDIDATES = 10;

/**
 * The options of attachCandidates() for a box that offers the recent searches next to the suggest. The
 * list of the empty box holds the recent searches alone and shows all of them.
 */
export const SEARCH_BOX_OPTIONS = {
  arrange: (entries, query) => (query === "" ? entries : mergeCandidates(entries, MAX_CANDIDATES)),
  // One of the two requests must not keep the other's candidates waiting for longer than this.
  timeoutMs: 1000,
};

/**
 * The form in which two words are compared: without surrounding whitespace (a recorded search keeps
 * what was sent) and with the ASCII letters lower-cased, the same letters /search-history matches
 * case-insensitively.
 */
const toWordKey = (text) => text.trim().replace(/[A-Z]/g, (letter) => letter.toLowerCase());

/**
 * True when a recent search has no condition of its own, so that it stands for the suggestion of the
 * same word. A search with conditions is another search and leaves that suggestion in the list.
 */
function isUnconditional({ fields, ex_q, sort, lang } = {}) {
  const hasValue = (values) => Boolean(values) && values.length > 0;
  return !Object.values(fields || {}).some(hasValue) && !hasValue(ex_q) && !sort && !hasValue(lang);
}

/**
 * The entries to show, at most `limit`: the recent searches, then the suggestions, each in their own
 * order. Each kind has half of the rows (the recent searches get the odd one) and takes over the rows
 * the other kind cannot fill. A suggestion is dropped only for a recent search that is shown, so a word
 * never disappears from both kinds.
 *
 * @param {import("./candidates.js").CandidateEntry[]} entries - candidates of type "history" and "suggest"
 * @param {number} limit
 * @returns {import("./candidates.js").CandidateEntry[]}
 */
export function mergeCandidates(entries, limit) {
  const history = entries.filter(({ candidate }) => candidate.type === "history");
  const suggestions = entries.filter(({ candidate }) => candidate.type === "suggest");

  let numHistory = Math.min(history.length, Math.ceil(limit / 2));
  // More recent searches shown can drop more suggestions, which frees more rows for recent searches.
  // numHistory only grows, so this ends.
  for (;;) {
    const shownHistory = history.slice(0, numHistory);
    const repeatedWords = new Set(shownHistory
      .filter(({ candidate }) => isUnconditional(candidate.conditions))
      .map(({ candidate }) => toWordKey(candidate.text)));
    const otherSuggestions = suggestions.filter(({ candidate }) => !repeatedWords.has(toWordKey(candidate.text)));
    const numHistoryRoom = limit - Math.min(otherSuggestions.length, Math.floor(limit / 2));
    const nextNumHistory = Math.min(history.length, numHistoryRoom);
    if (nextNumHistory <= numHistory) {
      return [...shownHistory, ...otherSuggestions.slice(0, limit - numHistory)];
    }
    numHistory = nextNumHistory;
  }
}
