// SPDX-License-Identifier: Apache-2.0
// Recent searches of the logged-in user: the candidate provider for GET /search-history. Imports only
// lower-level modules so that search.js and app.js can both import it without a cycle.

import * as api from "./api.js";
import { t, languageLabel } from "./i18n.js";
import { navigate } from "./router.js";

/** The search URL that re-runs a /search-history entry, with the parameter names runFromUrl() reads. */
function searchHistoryUrl(entry) {
  const params = new URLSearchParams();
  params.set("q", entry.q);
  for (const [name, values] of Object.entries(entry.fields || {})) {
    (values || []).forEach(v => params.append("fields." + name, v));
  }
  (entry.ex_q || []).forEach(v => params.append("ex_q", v));
  if (entry.sort) params.set("sort", entry.sort);
  (entry.lang || []).forEach(v => params.append("lang", v));
  return "search?" + params.toString();
}

/** A one-line summary of a /search-history entry's conditions; "" when it has none. */
function searchHistorySummary(entry) {
  const parts = [];
  Object.values(entry.fields || {}).forEach(values => parts.push(...(values || [])));
  parts.push(...(entry.ex_q || []));
  if (entry.sort) {
    const opt = ((api.getConfig() || {}).sort_options || []).find(o => o.value === entry.sort);
    parts.push(opt && opt.label_key ? t(opt.label_key) : entry.sort);
  }
  (entry.lang || []).forEach(v => parts.push(languageLabel(v)));
  return parts.join(", ");
}

/**
 * The candidate provider of the recent searches (see attachCandidates() in candidates.js), offered while
 * features.search_history is on and the user is logged in. The empty box gets all of them when the user
 * clicks it or presses ArrowDown in it; focus alone offers nothing, so the home view's autofocus stays
 * quiet. Typed text gets those that start with it, on the same triggers as the suggest. Choosing an entry
 * re-runs that search with its conditions through the router.
 *
 * @returns {import("./candidates.js").CandidateProvider}
 */
export function createSearchHistoryProvider() {
  return {
    icon: "fa-solid fa-clock-rotate-left",
    labelKey: "search_history.title",
    debounceMs: 0,
    accepts: ({ trigger, query }) => {
      const isOfferingTrigger = query === ""
        ? trigger === "click" || trigger === "ArrowDown"
        : trigger !== "click";
      return isOfferingTrigger
        && Boolean(api.getConfig()?.features?.search_history)
        && api.isAuthenticated();
    },
    fetch: async (query, options) => {
      const params = query === "" ? undefined : { q: query };
      const { data } = await api.get("/search-history", params, options);
      // The session may have ended while the request was on the way.
      if (!api.isAuthenticated() || !Array.isArray(data)) return [];
      return data.map((entry) => ({
        type: "history",
        text: entry.q,
        summary: searchHistorySummary(entry),
        conditions: { fields: entry.fields, ex_q: entry.ex_q, sort: entry.sort, lang: entry.lang },
      }));
    },
    choose: ({ text, conditions }) => navigate(searchHistoryUrl({ q: text, ...conditions })),
  };
}
