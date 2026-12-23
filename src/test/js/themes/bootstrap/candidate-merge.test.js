// SPDX-License-Identifier: Apache-2.0
// Unit tests for candidate-merge.js: how the recent searches and the suggestions share one list.

import { describe, it, expect } from "vitest";
import { MAX_CANDIDATES, SEARCH_BOX_OPTIONS, mergeCandidates } from "../../../../main/webapp/themes/bootstrap/assets/candidate-merge.js";

const historyEntry = (text, conditions = {}) => ({ candidate: { type: "history", text, summary: "", conditions } });
const suggestEntry = (text) => ({ candidate: { type: "suggest", text, summary: "" } });
const numbered = (prefix, count, toEntry) => Array.from({ length: count }, (_value, i) => toEntry(prefix + (i + 1)));
const words = (prefix, count) => Array.from({ length: count }, (_value, i) => prefix + (i + 1));

const textsOf = (entries, type) => entries
  .filter(({ candidate }) => candidate.type === type)
  .map(({ candidate }) => candidate.text);

describe("the rows of each kind", () => {
  it.each([
    // [limit, recent searches, suggestions, shown recent searches, shown suggestions]
    [10, 10, 10, 5, 5],
    [10, 3, 10, 3, 7],
    [10, 10, 2, 8, 2],
    [10, 0, 10, 0, 10],
    [10, 10, 0, 10, 0],
    [10, 2, 3, 2, 3],
    [10, 0, 0, 0, 0],
    [9, 10, 10, 5, 4],
    [9, 2, 10, 2, 7],
  ])("with a limit of %i, %i recent searches and %i suggestions shows %i and %i",
    (limit, numHistory, numSuggestions, numShownHistory, numShownSuggestions) => {
      const merged = mergeCandidates([
        ...numbered("h", numHistory, historyEntry),
        ...numbered("s", numSuggestions, suggestEntry),
      ], limit);
      expect(textsOf(merged, "history")).toEqual(words("h", numShownHistory));
      expect(textsOf(merged, "suggest")).toEqual(words("s", numShownSuggestions));
      expect(merged).toHaveLength(numShownHistory + numShownSuggestions);
    });

  it("puts the recent searches first and hands back the entries themselves", () => {
    const suggestion = suggestEntry("s");
    const recent = historyEntry("h");
    const merged = mergeCandidates([suggestion, recent], 10);
    expect(merged).toHaveLength(2);
    expect(merged[0]).toBe(recent);
    expect(merged[1]).toBe(suggestion);
  });
});

describe("a suggestion with the word of a shown recent search", () => {
  it.each([
    ["no conditions", undefined],
    ["empty conditions", {}],
    ["empty values", { fields: {}, ex_q: [], sort: "", lang: [] }],
    ["a field without values", { fields: { label: [] } }],
  ])("is dropped when that search has %s", (_name, conditions) => {
    const recent = { candidate: { type: "history", text: "fess", summary: "", conditions } };
    const merged = mergeCandidates([recent, suggestEntry("fess")], 10);
    expect(textsOf(merged, "history")).toEqual(["fess"]);
    expect(textsOf(merged, "suggest")).toEqual([]);
  });

  it.each([
    ["fields", { fields: { label: ["docs"] } }],
    ["ex_q", { ex_q: ["filetype:pdf"] }],
    ["sort", { sort: "created.desc" }],
    ["lang", { lang: ["ja"] }],
  ])("stays when that search has %s", (_name, conditions) => {
    const merged = mergeCandidates([historyEntry("fess", conditions), suggestEntry("fess")], 10);
    expect(textsOf(merged, "suggest")).toEqual(["fess"]);
  });

  it("is the same word whatever the case of its ASCII letters", () => {
    const merged = mergeCandidates([historyEntry("OpenSearch"), suggestEntry("opensearch")], 10);
    expect(textsOf(merged, "history")).toEqual(["OpenSearch"]);
    expect(textsOf(merged, "suggest")).toEqual([]);
  });

  it("is another word when other letters differ in case or width", () => {
    const merged = mergeCandidates([
      historyEntry("Ärger"),
      historyEntry("ＦＥＳＳ"),
      suggestEntry("ärger"),
      suggestEntry("fess"),
    ], 10);
    expect(textsOf(merged, "suggest")).toEqual(["ärger", "fess"]);
  });

  it.each([
    ["the recent search", "  fess\u3000", "fess"],
    ["the suggestion", "fess", " fess "],
  ])("is compared without the whitespace around %s", (_side, searched, suggested) => {
    const merged = mergeCandidates([historyEntry(searched), suggestEntry(suggested)], 10);
    expect(textsOf(merged, "history")).toEqual([searched]);
    expect(textsOf(merged, "suggest")).toEqual([]);
  });

  it("stays when that search is not shown", () => {
    const merged = mergeCandidates([
      ...numbered("h", 6, historyEntry),
      suggestEntry("h6"),
      ...numbered("s", 9, suggestEntry),
    ], 10);
    expect(textsOf(merged, "history")).toEqual(words("h", 5));
    expect(textsOf(merged, "suggest")).toEqual(["h6", ...words("s", 4)]);
  });

  it("is dropped before the rows are shared, so that a later suggestion takes its place", () => {
    const merged = mergeCandidates([
      ...numbered("h", 10, historyEntry),
      suggestEntry("h1"),
      ...numbered("s", 6, suggestEntry),
    ], 10);
    expect(textsOf(merged, "history")).toEqual(words("h", 5));
    expect(textsOf(merged, "suggest")).toEqual(words("s", 5));
  });

  it("is dropped also for a search shown in a row the suggestions could not fill", () => {
    const merged = mergeCandidates([
      ...numbered("h", 10, historyEntry),
      suggestEntry("h7"),
      suggestEntry("s1"),
      suggestEntry("s2"),
    ], 10);
    // Three suggestions leave seven rows, which shows h7; that drops it and frees an eighth row.
    expect(textsOf(merged, "history")).toEqual(words("h", 8));
    expect(textsOf(merged, "suggest")).toEqual(["s1", "s2"]);
  });
});

describe("the options of a search box", () => {
  const entries = [...numbered("h", 12, historyEntry), ...numbered("s", 12, suggestEntry)];

  it("shows every recent search of the empty box", () => {
    const history = numbered("h", 12, historyEntry);
    expect(SEARCH_BOX_OPTIONS.arrange(history, "")).toEqual(history);
  });

  it("shares the rows of a list for typed text", () => {
    const merged = SEARCH_BOX_OPTIONS.arrange(entries, "x");
    expect(merged).toEqual(mergeCandidates(entries, MAX_CANDIDATES));
    expect(merged).toHaveLength(10);
  });
});
