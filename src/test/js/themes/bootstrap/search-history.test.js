// SPDX-License-Identifier: Apache-2.0
// Tests for the recent searches of the bootstrap theme (search-history.js, the provider
// of the candidate list; its wiring into the header search box by search.js attach(), and into the
// home view by app.js). api.js, router.js and app.js's other sibling modules are mocked so the config, the auth state, GET
// /search-history and navigate() are controllable; i18n.js runs for real and
// returns its key unchanged (no messages loaded), so assertions match i18n keys.

import { describe, it, expect, beforeEach, afterEach, vi } from "vitest";
import { resetDom, mountBody, setLocation } from "../../helpers/dom.js";
import { languageLabel } from "../../../../main/webapp/themes/bootstrap/assets/i18n.js";

vi.mock("../../../../main/webapp/themes/bootstrap/assets/api.js", () => ({
  getConfig: vi.fn(() => null),
  get: vi.fn(async () => ({})),
  post: vi.fn(async () => ({})),
  isAuthenticated: vi.fn(() => false),
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/router.js", () => ({
  historyState: vi.fn((s) => ({ ...s })),
  markLogout: vi.fn(),
  navigate: vi.fn(),
  register: vi.fn(),
  attach: vi.fn(),
  dispatch: vi.fn(),
  currentPath: vi.fn(() => "/"),
  redirect: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/auth.js", () => ({ attach: vi.fn(async () => null) }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/chat.js", () => ({ attach: vi.fn(), attachStandalone: vi.fn(), reset: vi.fn() }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/error.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/profile.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/help.js", () => ({ attach: vi.fn(async () => {}) }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/advance.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/cache.js", () => ({ attach: vi.fn() }));

import * as api from "../../../../main/webapp/themes/bootstrap/assets/api.js";
import { navigate } from "../../../../main/webapp/themes/bootstrap/assets/router.js";
import { attachCandidates } from "../../../../main/webapp/themes/bootstrap/assets/candidates.js";
import { createSearchHistoryProvider } from "../../../../main/webapp/themes/bootstrap/assets/search-history.js";
import { createSuggestProvider } from "../../../../main/webapp/themes/bootstrap/assets/suggest.js";
import { SEARCH_BOX_OPTIONS } from "../../../../main/webapp/themes/bootstrap/assets/candidate-merge.js";

const CFG = {
  features: { search_history: true },
  sort_options: [{ value: "last_modified.desc", label_key: "labels.search_result_sort_last_modified_desc" }],
};

const ENTRIES = [
  {
    q: "fess",
    fields: { label: ["docs", "blog"] },
    ex_q: ["filetype:pdf"],
    sort: "last_modified.desc",
    lang: ["ja"],
    requested_at: "2026-10-01T03:00:00Z",
    hit_count: 42,
  },
  { q: "opensearch", requested_at: "2026-10-01T02:59:00Z", hit_count: 5 },
];

const historyCalls = () => api.get.mock.calls.filter((c) => c[0] === "/search-history");
// GET /search-history narrows the entries to those that start with q.
const answerHistory = (params) => ({ data: ENTRIES.filter(({ q }) => q.startsWith(params?.q ?? "")) });
const REQUEST_OPTIONS = { signal: expect.any(AbortSignal) };
const options = (dd) => [...dd.querySelectorAll('[role="option"]')];
const historyItems = (dd) => [...dd.querySelectorAll('[data-candidate-type="history"]')];
const historyItem = (dd) => dd.querySelector('[data-candidate-type="history"]');
const texts = (dd) => options(dd).map((li) => li.querySelector(".candidate-text").textContent);
const activeFlags = (dd) => options(dd).map((li) => li.classList.contains("active"));
const key = (input, k) => input.dispatchEvent(new KeyboardEvent("keydown", { key: k, bubbles: true, cancelable: true }));
const mousedown = (node) => node.dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
const params = (target) => new URLSearchParams(target.slice(target.indexOf("?") + 1));

function mount() {
  mountBody('<form><input id="hq" type="search"><ul id="hqd" class="list-group d-none" role="listbox"></ul></form>');
  const input = document.getElementById("hq");
  const dd = document.getElementById("hqd");
  const history = attachCandidates(input, dd, [createSearchHistoryProvider()]);
  return { input, dd, history };
}

const click = (input) => input.dispatchEvent(new MouseEvent("click", { bubbles: true }));

/** Click into the box (focus + click, as a user does) and let GET /search-history settle. */
async function open(input) {
  input.focus();
  click(input);
  await vi.advanceTimersByTimeAsync(0);
}

beforeEach(() => {
  vi.useFakeTimers();
  resetDom();
  vi.clearAllMocks();
  api.getConfig.mockReturnValue(CFG);
  api.isAuthenticated.mockReturnValue(true);
  api.get.mockImplementation(async (path) => (path === "/search-history" ? { record_count: 2, data: ENTRIES } : {}));
});
afterEach(() => {
  vi.useRealTimers();
  setLocation("/");
});

describe("recent searches", () => {
  it("shows the recent searches under the empty box when the user clicks it", async () => {
    const { input, dd } = mount();
    await open(input);

    expect(historyCalls()).toEqual([["/search-history", undefined, REQUEST_OPTIONS]]);
    expect(dd.classList.contains("d-none")).toBe(false);
    expect(input.getAttribute("aria-expanded")).toBe("true");
    expect(dd.children.length).toBe(2); // the entries only, no heading
    const items = options(dd);
    expect(items.length).toBe(2);
    expect(items.map((li) => li.id)).toEqual(["hq-history-0", "hq-history-1"]);
    expect(items.every((li) => li.classList.contains("list-group-item") && li.getAttribute("aria-selected") === "false")).toBe(true);
  });

  it("renders the query and a muted summary of the conditions as plain text", async () => {
    api.get.mockResolvedValue({ data: [{ ...ENTRIES[0], q: '<img src=x onerror="alert(1)">' }, ENTRIES[1]] });
    const { input, dd } = mount();
    await open(input);

    expect(dd.querySelector("img")).toBeNull();
    const [first, second] = options(dd);
    expect(first.querySelector(".candidate-text").textContent).toBe('<img src=x onerror="alert(1)">');
    const summary = first.querySelector(".candidate-summary").textContent;
    expect(summary).toContain("docs, blog");
    expect(summary).toContain("filetype:pdf");
    expect(summary).toContain("labels.search_result_sort_last_modified_desc");
    expect(first.querySelector(".candidate-summary").classList.contains("text-body-secondary")).toBe(true);
    expect(second.querySelector(".candidate-text").textContent).toBe("opensearch");
    expect(second.querySelector(".candidate-summary")).toBeNull();
  });

  it("marks each entry with the history icon and names its kind, apart from the query", async () => {
    const { input, dd } = mount();
    await open(input);

    for (const item of options(dd)) {
      expect(item.querySelector("i.fa-solid.fa-clock-rotate-left").getAttribute("aria-hidden")).toBe("true");
      expect(item.querySelector(".visually-hidden").textContent).toBe("search_history.title");
    }
    expect(texts(dd)).toEqual(["fess", "opensearch"]);
  });

  it("re-runs the chosen search with its query and conditions through the router", async () => {
    const { input, dd } = mount();
    await open(input);
    mousedown(options(dd)[0]);

    expect(navigate).toHaveBeenCalledTimes(1);
    const target = navigate.mock.calls[0][0];
    expect(target.startsWith("search?")).toBe(true);
    const p = params(target);
    expect(p.get("q")).toBe("fess");
    expect(p.getAll("fields.label")).toEqual(["docs", "blog"]);
    expect(p.getAll("ex_q")).toEqual(["filetype:pdf"]);
    expect(p.get("sort")).toBe("last_modified.desc");
    expect(p.getAll("lang")).toEqual(["ja"]);
    expect([...p.keys()].sort()).toEqual(["ex_q", "fields.label", "fields.label", "lang", "q", "sort"]);
    expect(dd.classList.contains("d-none")).toBe(true);
    expect(dd.children.length).toBe(0);
    expect(input.getAttribute("aria-expanded")).toBe("false");
  });

  it("navigates with only q when the entry has no conditions", async () => {
    const { input, dd } = mount();
    await open(input);
    mousedown(options(dd)[1]);
    expect(navigate).toHaveBeenCalledWith("search?q=opensearch");
  });

  it("moves through the entries with ArrowDown/ArrowUp and runs the highlighted one on Enter", async () => {
    const { input, dd } = mount();
    await open(input);
    const items = options(dd);

    key(input, "ArrowDown");
    expect(items[0].classList.contains("active")).toBe(true);
    expect(items[0].getAttribute("aria-selected")).toBe("true");
    expect(input.getAttribute("aria-activedescendant")).toBe("hq-history-0");
    key(input, "ArrowDown");
    expect(input.getAttribute("aria-activedescendant")).toBe("hq-history-1");
    expect(items[0].classList.contains("active")).toBe(false);
    expect(input.value).toBe("opensearch");
    key(input, "ArrowDown"); // past the last entry: nothing is selected, the typed text is back
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
    expect(input.value).toBe("");
    key(input, "ArrowDown");
    expect(input.getAttribute("aria-activedescendant")).toBe("hq-history-0");
    expect(input.value).toBe("fess");
    key(input, "ArrowUp"); // before the first entry: nothing is selected either
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
    expect(input.value).toBe("");
    key(input, "ArrowUp");
    expect(input.getAttribute("aria-activedescendant")).toBe("hq-history-1");
    expect(input.value).toBe("opensearch");

    key(input, "Enter");
    expect(navigate).toHaveBeenCalledWith("search?q=opensearch");
    expect(dd.classList.contains("d-none")).toBe(true);
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
  });

  it("leaves Enter alone when no entry is highlighted", async () => {
    const { input } = mount();
    await open(input);
    const ev = new KeyboardEvent("keydown", { key: "Enter", bubbles: true, cancelable: true });
    input.dispatchEvent(ev);
    expect(ev.defaultPrevented).toBe(false);
    expect(navigate).not.toHaveBeenCalled();
  });

  it("leaves the keys of an IME composition alone", async () => {
    const { input, dd } = mount();
    await open(input);
    key(input, "ArrowDown");
    expect(input.getAttribute("aria-activedescendant")).toBe("hq-history-0");
    for (const init of [{ isComposing: true }, { keyCode: 229 }]) {
      for (const k of ["ArrowDown", "Enter", "Escape"]) {
        const ev = new KeyboardEvent("keydown", { key: k, bubbles: true, cancelable: true, ...init });
        input.dispatchEvent(ev);
        expect(ev.defaultPrevented).toBe(false);
      }
    }
    expect(input.getAttribute("aria-activedescendant")).toBe("hq-history-0");
    expect(dd.classList.contains("d-none")).toBe(false);
    expect(navigate).not.toHaveBeenCalled();
  });

  it("does not open on focus alone (autofocus, router or skip-link focus)", async () => {
    const { input, dd } = mount();
    input.focus();
    await vi.advanceTimersByTimeAsync(0);
    expect(document.activeElement).toBe(input);
    expect(historyCalls().length).toBe(0);
    expect(dd.classList.contains("d-none")).toBe(true);
  });

  it("opens on ArrowDown in the empty box", async () => {
    const { input, dd } = mount();
    input.focus();
    const ev = new KeyboardEvent("keydown", { key: "ArrowDown", bubbles: true, cancelable: true });
    input.dispatchEvent(ev);
    expect(ev.defaultPrevented).toBe(true);
    await vi.advanceTimersByTimeAsync(0);
    expect(historyCalls().length).toBe(1);
    expect(options(dd).length).toBe(2);
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
    key(input, "ArrowDown"); // the next ArrowDown moves into the list
    expect(input.getAttribute("aria-activedescendant")).toBe("hq-history-0");
  });

  it("does not open on ArrowDown when the key was already taken", async () => {
    const { input } = mount();
    input.focus();
    const taken = new KeyboardEvent("keydown", { key: "ArrowDown", bubbles: true, cancelable: true });
    taken.preventDefault();
    input.dispatchEvent(taken);
    await vi.advanceTimersByTimeAsync(0);
    expect(historyCalls().length).toBe(0);
  });

  it("closes on Escape and opens again when the box is clicked", async () => {
    const { input, dd } = mount();
    await open(input);
    key(input, "Escape");
    expect(dd.classList.contains("d-none")).toBe(true);
    expect(input.getAttribute("aria-expanded")).toBe("false");

    click(input);
    await vi.advanceTimersByTimeAsync(0);
    expect(dd.classList.contains("d-none")).toBe(false);
    expect(historyCalls().length).toBe(2);
  });

  it("does not fetch again while a request is in flight or the list is open", async () => {
    const { input } = mount();
    input.focus();
    click(input);
    key(input, "ArrowDown"); // request still in flight
    await vi.advanceTimersByTimeAsync(0);
    click(input); // already open
    await vi.advanceTimersByTimeAsync(0);
    expect(historyCalls().length).toBe(1);
  });

  it("closes when the box loses focus (outside click)", async () => {
    const { input, dd } = mount();
    await open(input);
    input.blur();
    await vi.advanceTimersByTimeAsync(150);
    expect(dd.classList.contains("d-none")).toBe(true);
    expect(dd.children.length).toBe(0);
  });

  describe("when the tab or window is switched (blur fires, the input stays the activeElement, hasFocus() is false)", () => {
    let hasFocus;
    beforeEach(() => { hasFocus = vi.spyOn(document, "hasFocus").mockReturnValue(false); });
    afterEach(() => { hasFocus.mockRestore(); });

    it("closes the open list after 150 ms", async () => {
      hasFocus.mockReturnValue(true);
      const { input, dd } = mount();
      await open(input);
      expect(historyItem(dd)).not.toBeNull();

      hasFocus.mockReturnValue(false);
      input.dispatchEvent(new Event("blur"));
      expect(document.activeElement).toBe(input);
      await vi.advanceTimersByTimeAsync(149);
      expect(historyItem(dd)).not.toBeNull();
      await vi.advanceTimersByTimeAsync(1);
      expect(dd.classList.contains("d-none")).toBe(true);
      expect(dd.children.length).toBe(0);
    });

    it("does not open for a response that arrives before the 150 ms are over", async () => {
      let resolve;
      api.get.mockImplementation(() => new Promise((r) => { resolve = r; }));
      const { input, dd } = mount();
      input.focus();
      click(input);
      input.dispatchEvent(new Event("blur"));
      await vi.advanceTimersByTimeAsync(50);
      resolve({ data: ENTRIES });
      await vi.advanceTimersByTimeAsync(1000);
      expect(dd.classList.contains("d-none")).toBe(true);
      expect(dd.children.length).toBe(0);
    });

    it("does not open for a response that arrives after the list was closed by the blur, also when the page has the focus back", async () => {
      let resolve;
      api.get.mockImplementation(() => new Promise((r) => { resolve = r; }));
      const { input, dd } = mount();
      input.focus();
      click(input);
      input.dispatchEvent(new Event("blur"));
      await vi.advanceTimersByTimeAsync(150);
      hasFocus.mockReturnValue(true); // back on the page, the input is still the activeElement
      resolve({ data: ENTRIES });
      await vi.advanceTimersByTimeAsync(1000);
      expect(dd.classList.contains("d-none")).toBe(true);
      expect(dd.children.length).toBe(0);
    });
  });

  it("gives way to the normal suggest as soon as the user types", async () => {
    const { input, dd } = mount();
    await open(input);
    input.value = "f";
    input.dispatchEvent(new Event("input"));
    expect(dd.classList.contains("d-none")).toBe(true);
    expect(dd.children.length).toBe(0);
    expect(historyItem(dd)).toBeNull();
    key(input, "ArrowDown");
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
  });

  it("does not open when the user typed before the history arrived", async () => {
    let resolve;
    api.get.mockImplementation(() => new Promise((r) => { resolve = r; }));
    const { input, dd } = mount();
    input.focus();
    click(input);
    input.value = "x";
    resolve({ data: ENTRIES });
    await vi.advanceTimersByTimeAsync(0);
    expect(dd.classList.contains("d-none")).toBe(true);
    expect(dd.children.length).toBe(0);
  });

  it("does not open when the box lost focus before the history arrived", async () => {
    let resolve;
    api.get.mockImplementation(() => new Promise((r) => { resolve = r; }));
    const { input, dd } = mount();
    input.focus();
    click(input);
    input.blur();
    resolve({ data: ENTRIES });
    await vi.advanceTimersByTimeAsync(0);
    expect(dd.classList.contains("d-none")).toBe(true);
  });

  it("does not fetch on a click when the box already holds a query", async () => {
    const { input } = mount();
    input.value = "fess";
    await open(input);
    expect(historyCalls().length).toBe(0);
  });

  it("does not fetch when the server turned search history off", async () => {
    api.getConfig.mockReturnValue({ features: { search_history: false } });
    const { input } = mount();
    await open(input);
    api.getConfig.mockReturnValue(null);
    click(input);
    await vi.advanceTimersByTimeAsync(0);
    expect(historyCalls().length).toBe(0);
  });

  it("does not fetch for a guest", async () => {
    api.isAuthenticated.mockReturnValue(false);
    const { input } = mount();
    await open(input);
    expect(historyCalls().length).toBe(0);
  });

  it("stays closed for an empty history", async () => {
    api.get.mockResolvedValue({ record_count: 0, data: [] });
    const { input, dd } = mount();
    await open(input);
    expect(dd.classList.contains("d-none")).toBe(true);
    expect(input.getAttribute("aria-expanded")).not.toBe("true");
  });

  it("stays closed and silent when the request fails", async () => {
    api.get.mockRejectedValue(Object.assign(new Error("no user session"), { code: "auth_required" }));
    const { input, dd } = mount();
    await open(input);
    expect(dd.classList.contains("d-none")).toBe(true);
    expect(dd.children.length).toBe(0);
    // The failure does not latch: the next click asks again.
    api.get.mockResolvedValue({ data: ENTRIES });
    input.blur();
    await open(input);
    expect(dd.classList.contains("d-none")).toBe(false);
  });

  it("is a no-op when the input or the dropdown is missing", () => {
    expect(() => attachCandidates(null, document.createElement("ul"), [createSearchHistoryProvider()])).not.toThrow();
    expect(() => attachCandidates(document.createElement("input"), null, [createSearchHistoryProvider()])).not.toThrow();
  });
});

describe("createSearchHistoryProvider", () => {
  it.each([
    ["click", "", true],
    ["ArrowDown", "", true],
    ["ArrowUp", "", false],
    ["input", "", false],
    ["click", "fess", false],
    ["input", "fess", true],
    ["ArrowDown", "fess", true],
    ["ArrowUp", "fess", true],
  ])("accepts %s with query %j: %s", (trigger, query, expected) => {
    expect(createSearchHistoryProvider().accepts({ trigger, query })).toBe(expected);
  });

  it("asks for the searches that start with the typed text, with the signal of the request", async () => {
    const options = { signal: new AbortController().signal };
    await createSearchHistoryProvider().fetch("fe", options);
    expect(historyCalls()).toEqual([["/search-history", { q: "fe" }, options]]);
  });

  it("turns an entry into a candidate that keeps its conditions", async () => {
    const [full, bare] = await createSearchHistoryProvider().fetch("");
    expect(full).toEqual({
      type: "history",
      text: "fess",
      summary: "docs, blog, filetype:pdf, labels.search_result_sort_last_modified_desc, "
        + languageLabel("ja"),
      conditions: { fields: ENTRIES[0].fields, ex_q: ENTRIES[0].ex_q, sort: ENTRIES[0].sort, lang: ENTRIES[0].lang },
    });
    expect(bare).toMatchObject({ type: "history", text: "opensearch", summary: "" });
  });

  it.each([{}, { data: null }, { data: "broken" }])("offers nothing for the response %j", async (response) => {
    api.get.mockResolvedValue(response);
    await expect(createSearchHistoryProvider().fetch("")).resolves.toEqual([]);
  });

  it("offers nothing when the session ended while the request was on the way", async () => {
    api.isAuthenticated.mockReturnValue(false);
    await expect(createSearchHistoryProvider().fetch("")).resolves.toEqual([]);
  });

  it.each(["Tab", "Enter"])("%s re-runs the selected search with its conditions", async (confirmKey) => {
    const { input } = mount();
    await open(input);
    key(input, "ArrowDown");
    key(input, confirmKey);
    expect(input.value).toBe("fess");
    expect(navigate).toHaveBeenCalledTimes(1);
    expect(params(navigate.mock.calls[0][0]).getAll("fields.label")).toEqual(["docs", "blog"]);
  });

  it.each(["ctrlKey", "metaKey", "shiftKey"])("leaves a key with %s alone", async (modifier) => {
    const { input } = mount();
    await open(input);
    const ev = new KeyboardEvent("keydown", { key: "ArrowDown", bubbles: true, cancelable: true, [modifier]: true });
    input.dispatchEvent(ev);
    expect(ev.defaultPrevented).toBe(false);
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
  });

  it("does not take ArrowDown when there is no history to offer", () => {
    api.isAuthenticated.mockReturnValue(false);
    const { input } = mount();
    input.focus();
    const ev = new KeyboardEvent("keydown", { key: "ArrowDown", bubbles: true, cancelable: true });
    input.dispatchEvent(ev);
    expect(ev.defaultPrevented).toBe(false);
  });
});

// A request for the recent searches is not in the DOM while it is in flight. Whatever makes it unwanted
// (the owner's close(), typing, Escape) has to drop it, or its answer would open the list later, over
// the next screen or over a box the user emptied again.
describe("recent searches — a request in flight", () => {
  let pending;
  beforeEach(() => {
    pending = [];
    api.get.mockImplementation(() => new Promise((resolve) => pending.push(resolve)));
  });
  const answerWith = async (n, data = ENTRIES) => {
    pending[n]({ data });
    await vi.advanceTimersByTimeAsync(0);
  };

  /** The request n is dropped, and the user can open the recent searches again afterwards. */
  async function expectDroppedThenReopenable({ input, dd }, n = 0) {
    await answerWith(n);
    expect(dd.classList.contains("d-none")).toBe(true);
    expect(dd.children.length).toBe(0);
    expect(input.getAttribute("aria-expanded")).not.toBe("true");

    const before = pending.length;
    input.focus();
    click(input);
    await vi.advanceTimersByTimeAsync(0);
    expect(pending.length).toBe(before + 1); // not stuck in "loading"
    await answerWith(before);
    expect(options(dd).length).toBe(2);
    expect(dd.classList.contains("d-none")).toBe(false);
  }

  it("the owner's close() drops it (a submit or a route change)", async () => {
    const box = mount();
    box.input.focus();
    click(box.input);
    await vi.advanceTimersByTimeAsync(0);
    expect(pending).toHaveLength(1);
    box.history.close();
    await expectDroppedThenReopenable(box);
  });

  it("typing drops it, also when the box is empty again by the time it arrives", async () => {
    const box = mount();
    box.input.focus();
    click(box.input);
    box.input.value = "h";
    box.input.dispatchEvent(new Event("input"));
    box.input.value = "";
    box.input.dispatchEvent(new Event("input"));
    await expectDroppedThenReopenable(box);
  });

  it("Escape drops it, although nothing is shown yet, and leaves the key to the browser", async () => {
    const box = mount();
    box.input.focus();
    click(box.input);
    const ev = new KeyboardEvent("keydown", { key: "Escape", bubbles: true, cancelable: true });
    box.input.dispatchEvent(ev);
    expect(ev.defaultPrevented).toBe(false);
    await expectDroppedThenReopenable(box);
  });

  it("the answer of a dropped request does not end the loading of the request that replaced it", async () => {
    const box = mount();
    box.input.focus();
    click(box.input);
    key(box.input, "Escape"); // request 0 is dropped
    click(box.input); // request 1
    await vi.advanceTimersByTimeAsync(0);
    expect(pending).toHaveLength(2);

    await answerWith(0); // the dropped one arrives while request 1 is still on the way
    click(box.input);
    key(box.input, "ArrowDown");
    await vi.advanceTimersByTimeAsync(0);
    expect(pending).toHaveLength(2); // no third request: request 1 is still loading
    expect(box.dd.children.length).toBe(0);

    await answerWith(1);
    expect(options(box.dd).length).toBe(2);
  });

  it("close() on an open list closes it and the list can be opened again", async () => {
    const box = mount();
    box.input.focus();
    click(box.input);
    await answerWith(0);
    expect(options(box.dd).length).toBe(2);
    box.history.close();
    expect(box.dd.classList.contains("d-none")).toBe(true);
    expect(box.dd.children.length).toBe(0);
    expect(box.input.getAttribute("aria-expanded")).toBe("false");
    expect(box.input.hasAttribute("aria-activedescendant")).toBe(false);

    click(box.input);
    await vi.advanceTimersByTimeAsync(0);
    await answerWith(1);
    expect(options(box.dd).length).toBe(2);
  });

  it("close() with nothing open and nothing in flight is harmless", () => {
    const box = mount();
    expect(() => { box.history.close(); box.history.close(); }).not.toThrow();
    expect(box.dd.children.length).toBe(0);
  });
});

// The home view and the header give one box one list with both providers, the recent searches first.
describe("suggest next to the recent searches", () => {
  const suggestCalls = () => api.get.mock.calls.filter((c) => c[0] === "/suggest-words");

  function mountBoth() {
    mountBody('<form><input id="hq" type="search"><ul id="hqd" class="list-group d-none" role="listbox"></ul></form>');
    const input = document.getElementById("hq");
    const dd = document.getElementById("hqd");
    api.get.mockImplementation(async (path, params) => {
      if (path === "/search-history") return answerHistory(params);
      if (path === "/suggest-words") return { suggest_words: [{ text: "sug1" }, { text: "sug2" }] };
      return {};
    });
    const providers = [createSearchHistoryProvider(), createSuggestProvider({ submitOnSelect: true })];
    attachCandidates(input, dd, providers, SEARCH_BOX_OPTIONS);
    return { input, dd };
  }

  it("opens only the recent searches on ArrowDown in the empty box", async () => {
    const { input, dd } = mountBoth();
    input.focus();
    key(input, "ArrowDown");
    await vi.advanceTimersByTimeAsync(0);
    expect(suggestCalls().length).toBe(0);
    expect(options(dd).length).toBe(2);
    expect(historyItem(dd)).not.toBeNull();
  });

  it("shows the suggest alone on ArrowDown when no recent search starts with the text", async () => {
    const { input, dd } = mountBoth();
    input.focus();
    input.value = "he";
    key(input, "ArrowDown");
    await vi.advanceTimersByTimeAsync(0);
    expect(historyCalls()).toEqual([["/search-history", { q: "he" }, REQUEST_OPTIONS]]);
    expect(suggestCalls().length).toBe(1);
    expect(historyItem(dd)).toBeNull();
    expect(texts(dd)).toEqual(["sug1", "sug2"]);
  });

  it("moves through the recent searches with the same keys as the suggest", async () => {
    const { input, dd } = mountBoth();
    await open(input);
    key(input, "ArrowDown");
    expect(input.getAttribute("aria-activedescendant")).toBe("hq-history-0");
    expect(input.value).toBe("fess");
    key(input, "Escape");
    expect(dd.classList.contains("d-none")).toBe(true);
    expect(input.value).toBe("");
    expect(suggestCalls().length).toBe(0);
  });

  it("selects a recent-searches entry on a mouse move, and drops that selection on mouseleave", async () => {
    const { input, dd } = mountBoth();
    await open(input);
    key(input, "ArrowDown");
    options(dd)[1].dispatchEvent(new MouseEvent("mousemove", { bubbles: true }));
    expect(activeFlags(dd)).toEqual([false, true]);
    expect(input.value).toBe("fess"); // the mouse does not write into the box
    dd.dispatchEvent(new MouseEvent("mouseleave"));
    expect(activeFlags(dd)).toEqual([false, false]);
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
  });

  it("shows the suggest for typed text after the history request failed", async () => {
    const { input, dd } = mountBoth();
    api.get.mockImplementation(async (path) => {
      if (path === "/search-history") throw new Error("down");
      return { suggest_words: [{ text: "sug1" }] };
    });
    await open(input);
    expect(dd.classList.contains("d-none")).toBe(true);
    input.value = "he";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    expect(texts(dd)).toEqual(["sug1"]);
  });

  it.each(["", "   "])("opens the recent searches on ArrowDown right after the box was emptied (%j) and keeps them open", async (text) => {
    const { input, dd } = mountBoth();
    input.focus();
    input.value = "he";
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150); // the suggest is shown
    input.value = text;
    input.dispatchEvent(new Event("input"));
    key(input, "ArrowDown"); // within the suggest's debounce time
    await vi.advanceTimersByTimeAsync(0);
    expect(input.value).toBe(text); // no stale candidate written
    expect(historyCalls().map((c) => c[1])).toEqual([{ q: "he" }, undefined]);
    expect(historyItem(dd)).not.toBeNull();

    await vi.advanceTimersByTimeAsync(500); // the emptied box's timer must not close or replace the history
    expect(dd.classList.contains("d-none")).toBe(false);
    expect(options(dd).length).toBe(2);
    expect(suggestCalls().length).toBe(1);
  });

  it("drops the selection at once on blur and leaves the chosen query in the box", async () => {
    const { input, dd } = mountBoth();
    await open(input);
    key(input, "ArrowDown");
    input.dispatchEvent(new Event("blur"));
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
    expect(activeFlags(dd)).toEqual([false, false]);
    expect(input.value).toBe("fess");
  });

  it("works on the suggest when the recent-searches entries are still there but the list is hidden", async () => {
    const { input, dd } = mountBoth();
    await open(input);
    dd.classList.add("d-none"); // the entries stay in a list that only something else hid
    expect(historyItem(dd)).not.toBeNull();
    input.value = "he";
    const ev = new KeyboardEvent("keydown", { key: "ArrowDown", bubbles: true, cancelable: true });
    input.dispatchEvent(ev);
    await vi.advanceTimersByTimeAsync(0);
    expect(ev.defaultPrevented).toBe(true);
    expect(suggestCalls().length).toBe(1);
    expect(historyItem(dd)).toBeNull();
    expect(dd.classList.contains("d-none")).toBe(false);
  });
});

// attach() wires the header box once per module instance, so this runs against a fresh one.
describe("header search box", () => {
  const HEADER_FIXTURE = `
    <form id="search-form">
      <input id="query" type="search" aria-expanded="false" aria-controls="suggest-dropdown">
      <button id="searchButton" type="submit"></button>
      <ul id="suggest-dropdown" class="list-group d-none" role="listbox"></ul>
    </form>`;

  async function attachHeader() {
    vi.resetModules();
    const freshApi = await import("../../../../main/webapp/themes/bootstrap/assets/api.js");
    const freshRouter = await import("../../../../main/webapp/themes/bootstrap/assets/router.js");
    const fresh = await import("../../../../main/webapp/themes/bootstrap/assets/search.js");
    freshApi.getConfig.mockReturnValue(CFG);
    freshApi.isAuthenticated.mockReturnValue(true);
    freshApi.get.mockImplementation(async (path, params) => {
      if (path === "/search-history") return answerHistory(params);
      if (path === "/suggest-words") return { suggest_words: [{ text: "sug1" }, { text: "sug2" }] };
      return {};
    });
    mountBody(HEADER_FIXTURE);
    fresh.attach();
    return {
      api: freshApi,
      navigate: freshRouter.navigate,
      input: document.getElementById("query"),
      dd: document.getElementById("suggest-dropdown"),
      button: document.getElementById("searchButton"),
    };
  }

  it("shows the history in the header suggest dropdown and keeps the header form out of the way", async () => {
    const h = await attachHeader();
    await open(h.input);
    expect(options(h.dd).length).toBe(2);
    expect(h.dd.children.length).toBe(2); // the entries only, no heading

    // Enter on a highlighted entry runs that search, not the header form submit.
    key(h.input, "ArrowDown");
    expect(h.input.getAttribute("aria-activedescendant")).toBe("query-history-0");
    key(h.input, "Enter");
    expect(h.navigate).toHaveBeenCalledTimes(1);
    expect(params(h.navigate.mock.calls[0][0]).getAll("fields.label")).toEqual(["docs", "blog"]);
    expect(h.button.disabled).toBe(false);
    expect(h.input.value).toBe("fess");

    // A click on an entry does the same.
    h.input.value = ""; // the history is offered for an empty box
    click(h.input);
    await vi.advanceTimersByTimeAsync(0);
    mousedown(options(h.dd)[1]);
    expect(h.navigate).toHaveBeenCalledTimes(2);
    expect(h.navigate.mock.calls[1][0]).toBe("search?q=opensearch");
    expect(h.button.disabled).toBe(false);
  });

  it("selects a recent-searches entry on a mouse move over the header dropdown", async () => {
    const h = await attachHeader();
    await open(h.input);
    key(h.input, "ArrowDown");
    options(h.dd)[1].dispatchEvent(new MouseEvent("mousemove", { bubbles: true }));
    expect(activeFlags(h.dd)).toEqual([false, true]);
    expect(h.input.getAttribute("aria-activedescendant")).toBe("query-history-1");
    h.dd.dispatchEvent(new MouseEvent("mouseleave"));
    expect(activeFlags(h.dd)).toEqual([false, false]);
    expect(h.input.hasAttribute("aria-activedescendant")).toBe(false);
  });

  it.each(["", "   "])("opens the recent searches on ArrowDown right after the header box was emptied (%j) and keeps them open", async (text) => {
    const h = await attachHeader();
    h.input.focus();
    h.input.value = "he";
    h.input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150); // the suggest is shown
    expect(h.dd.querySelectorAll(".list-group-item").length).toBe(2);
    h.input.value = text;
    h.input.dispatchEvent(new Event("input"));
    key(h.input, "ArrowDown"); // within the suggest's debounce time
    await vi.advanceTimersByTimeAsync(0);
    expect(h.input.value).toBe(text);
    expect(historyItem(h.dd)).not.toBeNull();

    await vi.advanceTimersByTimeAsync(500);
    expect(h.dd.classList.contains("d-none")).toBe(false);
    expect(options(h.dd).length).toBe(2);
    expect(h.api.get.mock.calls.filter((c) => c[0] === "/suggest-words").length).toBe(1);
  });

  it("opens on ArrowDown in the empty header box alongside the header suggest keys", async () => {
    const h = await attachHeader();
    h.input.focus();
    await vi.advanceTimersByTimeAsync(0);
    expect(h.api.get).not.toHaveBeenCalled(); // focus alone stays quiet
    key(h.input, "ArrowDown");
    await vi.advanceTimersByTimeAsync(0);
    expect(options(h.dd).length).toBe(2);
    key(h.input, "ArrowDown");
    expect(h.input.getAttribute("aria-activedescendant")).toBe("query-history-0");
  });

  it("does not let a late suggest response replace the history", async () => {
    const h = await attachHeader();
    let resolveSuggest;
    h.api.get.mockImplementation((path) => {
      if (path === "/search-history") return Promise.resolve({ data: ENTRIES });
      if (path === "/suggest-words") return new Promise((r) => { resolveSuggest = r; });
      return Promise.resolve({});
    });
    h.input.focus();
    h.input.value = "he";
    h.input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150); // suggest request now in flight
    h.input.value = "";
    click(h.input);
    await vi.advanceTimersByTimeAsync(0);
    expect(options(h.dd).length).toBe(2); // history shown
    resolveSuggest({ suggest_words: [{ text: "sug1" }] });
    await vi.advanceTimersByTimeAsync(0);
    expect(historyItems(h.dd).length).toBe(2);
    expect(options(h.dd).length).toBe(2);

    key(h.input, "ArrowDown");
    expect(h.input.getAttribute("aria-activedescendant")).toBe("query-history-0");
  });

  it("opens the suggest on ArrowDown for typed text after the recent searches were closed with Escape", async () => {
    const h = await attachHeader();
    await open(h.input);
    key(h.input, "Escape");
    expect(h.dd.classList.contains("d-none")).toBe(true);
    h.input.value = "he";
    key(h.input, "ArrowDown");
    await vi.advanceTimersByTimeAsync(0);

    const suggestCalls = h.api.get.mock.calls.filter((c) => c[0] === "/suggest-words");
    expect(suggestCalls.length).toBe(1);
    expect(historyItem(h.dd)).toBeNull();
    expect(texts(h.dd)).toEqual(["sug1", "sug2"]);
    expect(h.input.hasAttribute("aria-activedescendant")).toBe(false);
  });

  it("opens the suggest on ArrowDown after a search submit closed the recent searches", async () => {
    const h = await attachHeader();
    await open(h.input);
    // A search submit closes the dropdown, and closing removes the history entries from it.
    h.input.value = "he";
    document.getElementById("search-form").dispatchEvent(new Event("submit", { cancelable: true }));
    expect(h.dd.classList.contains("d-none")).toBe(true);
    expect(historyItem(h.dd)).toBeNull();

    const ev = new KeyboardEvent("keydown", { key: "ArrowDown", bubbles: true, cancelable: true });
    h.input.dispatchEvent(ev);
    await vi.advanceTimersByTimeAsync(0);
    expect(ev.defaultPrevented).toBe(true);
    expect(h.dd.classList.contains("d-none")).toBe(false);
    expect(historyItem(h.dd)).toBeNull();
    expect(texts(h.dd)).toEqual(["sug1", "sug2"]);
  });

  it("switches back to the normal suggest when the user types", async () => {
    const h = await attachHeader();
    await open(h.input);
    h.input.value = "he";
    h.input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);

    expect(historyItem(h.dd)).toBeNull();
    expect(texts(h.dd)).toEqual(["sug1", "sug2"]);
    key(h.input, "ArrowDown");
    expect(h.input.getAttribute("aria-activedescendant")).toBe("query-suggest-0");
  });
});

// The recent searches and the suggest share one list in the header box: what closes the one
// (submit, route change, typing, Escape) must also stop a history request that is still on its way.
describe("header search box — history request in flight", () => {
  const HEADER_FIXTURE = `
    <form id="search-form">
      <input id="query" type="search" aria-expanded="false" aria-controls="suggest-dropdown">
      <button id="searchButton" type="submit"></button>
      <ul id="suggest-dropdown" class="list-group d-none" role="listbox"></ul>
    </form>`;

  async function attachHeader() {
    vi.resetModules();
    const freshApi = await import("../../../../main/webapp/themes/bootstrap/assets/api.js");
    const freshRouter = await import("../../../../main/webapp/themes/bootstrap/assets/router.js");
    const fresh = await import("../../../../main/webapp/themes/bootstrap/assets/search.js");
    freshApi.getConfig.mockReturnValue(CFG);
    freshApi.isAuthenticated.mockReturnValue(true);
    const historyRequests = [];
    freshApi.get.mockImplementation((path, params) => {
      if (path === "/search-history") {
        if (params?.q) return Promise.resolve({ data: [] });
        return new Promise((resolve) => historyRequests.push(resolve));
      }
      if (path === "/suggest-words") return Promise.resolve({ suggest_words: [{ text: "sug1" }, { text: "sug2" }] });
      return Promise.resolve({});
    });
    setLocation("/");
    mountBody(HEADER_FIXTURE);
    fresh.attach();
    return {
      api: freshApi,
      navigate: freshRouter.navigate,
      historyRequests,
      form: document.getElementById("search-form"),
      input: document.getElementById("query"),
      dd: document.getElementById("suggest-dropdown"),
    };
  }
  const submitForm = (h) => h.form.dispatchEvent(new Event("submit", { cancelable: true }));
  const changeRoute = (path) => {
    setLocation(path);
    document.dispatchEvent(new CustomEvent("fess:route:change", { detail: { path } }));
  };

  async function startHistoryRequest(h) {
    h.input.focus();
    click(h.input);
    await vi.advanceTimersByTimeAsync(0);
    expect(h.historyRequests).toHaveLength(1);
  }

  describe.each([
    ["the form is submitted", submitForm],
    ["the route changes to the home page", () => changeRoute("/")],
    ["the route changes to the advanced search", () => changeRoute("/search/advance")],
  ])("when %s", (_what, leave) => {
    it("the history that arrives afterwards is not shown, and the box can open it again", async () => {
      const h = await attachHeader();
      await startHistoryRequest(h);
      leave(h);
      h.historyRequests[0]({ data: ENTRIES });
      await vi.advanceTimersByTimeAsync(1000);
      expect(h.dd.classList.contains("d-none")).toBe(true);
      expect(h.dd.children.length).toBe(0);

      click(h.input);
      await vi.advanceTimersByTimeAsync(0);
      expect(h.historyRequests).toHaveLength(2);
      h.historyRequests[1]({ data: ENTRIES });
      await vi.advanceTimersByTimeAsync(0);
      expect(options(h.dd).length).toBe(2);
    });

    it("an open history is closed and its entries are gone", async () => {
      const h = await attachHeader();
      await startHistoryRequest(h);
      h.historyRequests[0]({ data: ENTRIES });
      await vi.advanceTimersByTimeAsync(0);
      expect(options(h.dd).length).toBe(2);
      leave(h);
      expect(h.dd.classList.contains("d-none")).toBe(true);
      expect(historyItem(h.dd)).toBeNull();
      expect(h.input.getAttribute("aria-expanded")).toBe("false");
    });
  });

  it("typing starts the normal suggest, and the history that arrives after it does not replace it", async () => {
    const h = await attachHeader();
    await startHistoryRequest(h);
    h.input.value = "he";
    h.input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    expect(texts(h.dd)).toEqual(["sug1", "sug2"]);

    h.historyRequests[0]({ data: ENTRIES });
    await vi.advanceTimersByTimeAsync(0);
    expect(historyItem(h.dd)).toBeNull();
    expect(texts(h.dd)).toEqual(["sug1", "sug2"]);
  });

  it("typing and then emptying the box does not bring the old history back", async () => {
    const h = await attachHeader();
    await startHistoryRequest(h);
    for (const text of ["h", ""]) {
      h.input.value = text;
      h.input.dispatchEvent(new Event("input"));
    }
    h.historyRequests[0]({ data: ENTRIES });
    await vi.advanceTimersByTimeAsync(1000);
    expect(historyItem(h.dd)).toBeNull();
    expect(h.dd.classList.contains("d-none")).toBe(true);
  });

  it("Escape drops the history request that is still on its way, and the next click asks again", async () => {
    const h = await attachHeader();
    await startHistoryRequest(h);
    key(h.input, "Escape");
    h.historyRequests[0]({ data: ENTRIES });
    await vi.advanceTimersByTimeAsync(1000);
    expect(historyItem(h.dd)).toBeNull();

    click(h.input);
    await vi.advanceTimersByTimeAsync(0);
    expect(h.historyRequests).toHaveLength(2);
  });

  it("the suggest keeps working next to the history: a search submit, then typing, shows the suggest", async () => {
    const h = await attachHeader();
    await startHistoryRequest(h);
    h.historyRequests[0]({ data: ENTRIES });
    await vi.advanceTimersByTimeAsync(0);
    h.input.value = "he";
    submitForm(h);
    h.input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    expect(texts(h.dd)).toEqual(["sug1", "sug2"]);
    expect(historyItem(h.dd)).toBeNull();
  });

  const changeAuthState = () => document.dispatchEvent(new CustomEvent("fess:auth:state"));

  it("a login state change closes the shown history", async () => {
    const h = await attachHeader();
    await startHistoryRequest(h);
    h.historyRequests[0]({ data: ENTRIES });
    await vi.advanceTimersByTimeAsync(0);
    changeAuthState();
    expect(h.dd.classList.contains("d-none")).toBe(true);
    expect(h.dd.children.length).toBe(0);
  });

  it("a login state change takes back the history query the arrows wrote into the box", async () => {
    const h = await attachHeader();
    await startHistoryRequest(h);
    h.historyRequests[0]({ data: ENTRIES });
    await vi.advanceTimersByTimeAsync(0);
    key(h.input, "ArrowDown");
    expect(h.input.value).toBe(ENTRIES[0].q);
    changeAuthState();
    expect(h.input.value).toBe("");
    expect(h.dd.children.length).toBe(0);
  });

  it("the history of the old session that arrives after a login state change is not shown", async () => {
    const h = await attachHeader();
    await startHistoryRequest(h);
    changeAuthState(); // also a new user: the box still counts as authenticated
    h.historyRequests[0]({ data: ENTRIES });
    await vi.advanceTimersByTimeAsync(0);
    expect(h.dd.children.length).toBe(0);
    expect(h.dd.classList.contains("d-none")).toBe(true);
  });

  it("a guest or a server without history never asks for it, whatever the suggest does", async () => {
    const h = await attachHeader();
    h.api.isAuthenticated.mockReturnValue(false);
    h.input.focus();
    click(h.input);
    key(h.input, "ArrowDown");
    await vi.advanceTimersByTimeAsync(0);
    expect(h.historyRequests).toHaveLength(0);

    h.api.isAuthenticated.mockReturnValue(true);
    h.api.getConfig.mockReturnValue({ features: { search_history: false } });
    click(h.input);
    await vi.advanceTimersByTimeAsync(0);
    expect(h.historyRequests).toHaveLength(0);
  });
});

// The home view autofocuses its box on every visit; that focus must not open the list.
describe("home view (app.js)", () => {
  it("does not fetch the history when the home view autofocuses the box, but does on a click", async () => {
    vi.resetModules();
    const freshApi = await import("../../../../main/webapp/themes/bootstrap/assets/api.js");
    const freshRouter = await import("../../../../main/webapp/themes/bootstrap/assets/router.js");
    freshApi.getConfig.mockReturnValue(CFG);
    freshApi.isAuthenticated.mockReturnValue(true);
    freshApi.get.mockImplementation(async (path) => (path === "/search-history" ? { data: ENTRIES } : {}));
    // Keep app.js from running main() at import time (see app.test.js).
    const readyState = Object.getOwnPropertyDescriptor(Document.prototype, "readyState");
    Object.defineProperty(document, "readyState", { configurable: true, get: () => "loading" });
    let app;
    try {
      app = await import("../../../../main/webapp/themes/bootstrap/assets/app.js");
    } finally {
      delete document.readyState;
      expect(Object.getOwnPropertyDescriptor(Document.prototype, "readyState")).toEqual(readyState);
    }
    mountBody(`
      <section id="home-view" hidden>
        <form id="home-search-form">
          <input id="contentQuery" type="search">
          <ul id="home-suggest-dropdown" class="list-group d-none" role="listbox"></ul>
        </form>
        <div id="home-flash"></div>
      </section>`);
    app.registerRoutes();
    freshRouter.register.mock.calls[1][1](); // the home route (index 0 is the error-meta route)
    await vi.advanceTimersByTimeAsync(0);

    const input = document.getElementById("contentQuery");
    const dd = document.getElementById("home-suggest-dropdown");
    expect(document.activeElement).toBe(input); // autofocused
    expect(freshApi.get.mock.calls.filter((c) => c[0] === "/search-history").length).toBe(0);
    expect(dd.classList.contains("d-none")).toBe(true);

    click(input);
    await vi.advanceTimersByTimeAsync(0);
    expect(historyItems(dd).length).toBe(2);
  });
});

// The home box with the real app.js, candidates.js and both providers: the history and the suggest share its list.
describe("home view (app.js) — history and suggest together", () => {
  async function loadHome() {
    vi.resetModules();
    const freshApi = await import("../../../../main/webapp/themes/bootstrap/assets/api.js");
    const freshRouter = await import("../../../../main/webapp/themes/bootstrap/assets/router.js");
    freshApi.getConfig.mockReturnValue(CFG);
    freshApi.isAuthenticated.mockReturnValue(true);
    const historyRequests = [];
    freshApi.get.mockImplementation((path, params) => {
      if (path === "/search-history") {
        if (params?.q) return Promise.resolve({ data: [] });
        return new Promise((resolve) => historyRequests.push(resolve));
      }
      if (path === "/suggest-words") return Promise.resolve({ suggest_words: [{ text: "sug1" }, { text: "sug2" }] });
      return Promise.resolve({});
    });
    const readyState = Object.getOwnPropertyDescriptor(Document.prototype, "readyState");
    Object.defineProperty(document, "readyState", { configurable: true, get: () => "loading" });
    let app;
    try {
      app = await import("../../../../main/webapp/themes/bootstrap/assets/app.js");
    } finally {
      delete document.readyState;
      expect(Object.getOwnPropertyDescriptor(Document.prototype, "readyState")).toEqual(readyState);
    }
    mountBody(`
      <section id="home-view" hidden>
        <form id="home-search-form">
          <input id="contentQuery" type="search">
          <ul id="home-suggest-dropdown" class="list-group d-none" role="listbox"></ul>
        </form>
        <div id="home-flash"></div>
      </section>`);
    setLocation("/");
    app.registerRoutes();
    const visit = async () => {
      freshRouter.register.mock.calls[1][1](); // the home route (index 0 is the error-meta route)
      await vi.advanceTimersByTimeAsync(0);
    };
    await visit();
    return {
      api: freshApi,
      navigate: freshRouter.navigate,
      visit,
      historyRequests,
      form: document.getElementById("home-search-form"),
      input: document.getElementById("contentQuery"),
      dd: document.getElementById("home-suggest-dropdown"),
    };
  }
  const changeRoute = (path) => {
    setLocation(path);
    document.dispatchEvent(new CustomEvent("fess:route:change", { detail: { path } }));
  };

  async function startHistoryRequest(h) {
    click(h.input);
    await vi.advanceTimersByTimeAsync(0);
    expect(h.historyRequests).toHaveLength(1);
  }

  describe.each([
    ["the form is submitted", (h) => h.form.dispatchEvent(new Event("submit", { cancelable: true }))],
    ["the route changes to the results page", () => changeRoute("/search")],
    ["the route changes to \"/\" (results page to home page)", () => changeRoute("/")],
  ])("when %s", (_what, leave) => {
    it("the history that is still on its way is not shown afterwards, and the box can open it again", async () => {
      const h = await loadHome();
      await startHistoryRequest(h);
      leave(h);
      h.historyRequests[0]({ data: ENTRIES });
      await vi.advanceTimersByTimeAsync(1000);
      expect(h.dd.classList.contains("d-none")).toBe(true);
      expect(h.dd.children.length).toBe(0);

      click(h.input);
      await vi.advanceTimersByTimeAsync(0);
      expect(h.historyRequests).toHaveLength(2);
      h.historyRequests[1]({ data: ENTRIES });
      await vi.advanceTimersByTimeAsync(0);
      expect(options(h.dd).length).toBe(2);
    });

    it("an open history is closed and a suggest request that typing scheduled is never made", async () => {
      const h = await loadHome();
      await startHistoryRequest(h);
      h.historyRequests[0]({ data: ENTRIES });
      await vi.advanceTimersByTimeAsync(0);
      expect(options(h.dd).length).toBe(2);
      h.input.value = "he";
      h.input.dispatchEvent(new Event("input")); // the suggest is scheduled, the history is closed
      leave(h);
      await vi.advanceTimersByTimeAsync(1000);
      expect(h.dd.children.length).toBe(0);
      expect(h.api.get.mock.calls.filter((c) => c[0] === "/suggest-words")).toHaveLength(0);
    });
  });

  it("re-runs the chosen search once with its query and conditions, and closes the list", async () => {
    const h = await loadHome();
    await startHistoryRequest(h);
    h.historyRequests[0]({ data: ENTRIES });
    await vi.advanceTimersByTimeAsync(0);

    mousedown(options(h.dd)[0]);
    await vi.advanceTimersByTimeAsync(1000);
    expect(h.navigate).toHaveBeenCalledTimes(1);
    const p = params(h.navigate.mock.calls[0][0]);
    expect(p.get("q")).toBe("fess");
    expect(p.getAll("fields.label")).toEqual(["docs", "blog"]);
    expect(p.getAll("ex_q")).toEqual(["filetype:pdf"]);
    expect(p.get("sort")).toBe("last_modified.desc");
    expect(p.getAll("lang")).toEqual(["ja"]);
    expect(h.dd.children.length).toBe(0);
    expect(h.api.get.mock.calls.filter((c) => c[0] === "/suggest-words")).toHaveLength(0);
  });

  it("typing turns the history into the normal suggest, and a click on a suggestion searches once", async () => {
    const h = await loadHome();
    await startHistoryRequest(h);
    h.historyRequests[0]({ data: ENTRIES });
    await vi.advanceTimersByTimeAsync(0);
    h.input.value = "he";
    h.input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
    expect(historyItem(h.dd)).toBeNull();
    expect(texts(h.dd)).toEqual(["sug1", "sug2"]);

    mousedown(h.dd.querySelectorAll(".list-group-item")[0]);
    await vi.advanceTimersByTimeAsync(1000);
    expect(h.navigate).toHaveBeenCalledTimes(1);
    expect(params(h.navigate.mock.calls[0][0]).get("q")).toBe("sug1");
  });

  it.each([
    ["while the history is shown", true],
    ["while the history is on its way", false],
  ])("a login state change %s leaves no history of the old session", async (_when, answeredFirst) => {
    const h = await loadHome();
    await startHistoryRequest(h);
    const answer = async () => {
      h.historyRequests[0]({ data: ENTRIES });
      await vi.advanceTimersByTimeAsync(0);
    };
    if (answeredFirst) await answer();
    document.dispatchEvent(new CustomEvent("fess:auth:state"));
    if (!answeredFirst) await answer();
    expect(h.dd.classList.contains("d-none")).toBe(true);
    expect(h.dd.children.length).toBe(0);
  });

  it("a login state change takes back the history query the arrows wrote into the box", async () => {
    const h = await loadHome();
    await startHistoryRequest(h);
    h.historyRequests[0]({ data: ENTRIES });
    await vi.advanceTimersByTimeAsync(0);
    key(h.input, "ArrowDown");
    expect(h.input.value).toBe(ENTRIES[0].q);
    document.dispatchEvent(new CustomEvent("fess:auth:state"));
    expect(h.input.value).toBe("");
    expect(h.dd.children.length).toBe(0);
  });

  it("visiting the home view again does not duplicate the history list or its request", async () => {
    const h = await loadHome();
    await h.visit();
    await h.visit();
    click(h.input);
    await vi.advanceTimersByTimeAsync(0);
    expect(h.historyRequests).toHaveLength(1);
    h.historyRequests[0]({ data: ENTRIES });
    await vi.advanceTimersByTimeAsync(0);
    expect(h.dd.children.length).toBe(2);
    expect(options(h.dd).length).toBe(2);
  });
});

// Typed text in the home and header boxes: the recent searches that start with it, then the suggest.
describe.each([
  ["home", "contentQuery", "home-search-form", "home-suggest-dropdown"],
  ["header", "query", "search-form", "suggest-dropdown"],
])("%s search box — matching recent searches and suggest", (screen, inputId, formId, dropdownId) => {
  const SUGGEST_WORDS = [{ text: "Fess" }, { text: "fessa" }, { text: "OpenSearch" }];
  const calls = (h, path) => h.api.get.mock.calls.filter((c) => c[0] === path);

  async function attachBox() {
    vi.resetModules();
    const freshApi = await import("../../../../main/webapp/themes/bootstrap/assets/api.js");
    const freshRouter = await import("../../../../main/webapp/themes/bootstrap/assets/router.js");
    freshApi.getConfig.mockReturnValue(CFG);
    freshApi.isAuthenticated.mockReturnValue(true);
    freshApi.get.mockImplementation(async (path, params) => {
      if (path === "/search-history") return answerHistory(params);
      if (path === "/suggest-words") return { suggest_words: SUGGEST_WORDS };
      return {};
    });
    setLocation("/");
    const markup = `
      <form id="${formId}">
        <input id="${inputId}" type="search">
        <ul id="${dropdownId}" class="list-group d-none" role="listbox"></ul>
      </form>`;
    if (screen === "header") {
      const search = await import("../../../../main/webapp/themes/bootstrap/assets/search.js");
      mountBody(markup);
      search.attach();
    } else {
      // Keep app.js from running main() at import time (see app.test.js).
      Object.defineProperty(document, "readyState", { configurable: true, get: () => "loading" });
      let app;
      try {
        app = await import("../../../../main/webapp/themes/bootstrap/assets/app.js");
      } finally {
        delete document.readyState;
      }
      mountBody(`<section id="home-view" hidden>${markup}<div id="home-flash"></div></section>`);
      app.registerRoutes();
      freshRouter.register.mock.calls[1][1](); // the home route (index 0 is the error-meta route)
      await vi.advanceTimersByTimeAsync(0);
    }
    return {
      api: freshApi,
      navigate: freshRouter.navigate,
      input: document.getElementById(inputId),
      dd: document.getElementById(dropdownId),
    };
  }

  async function type(h, text) {
    h.input.focus();
    h.input.value = text;
    h.input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(150);
  }

  it("asks both once and shows the recent searches first, without the repeated suggestion", async () => {
    const h = await attachBox();
    await type(h, "f");

    expect(calls(h, "/search-history")).toEqual([["/search-history", { q: "f" }, REQUEST_OPTIONS]]);
    expect(calls(h, "/suggest-words"))
      .toEqual([["/suggest-words", expect.objectContaining({ q: "f" }), REQUEST_OPTIONS]]);
    // "fess" was searched with conditions, so the suggestion of the same word is another search.
    expect(texts(h.dd)).toEqual(["fess", "Fess", "fessa", "OpenSearch"]);
    expect(options(h.dd).map((li) => li.dataset.candidateType)).toEqual(["history", "suggest", "suggest", "suggest"]);
  });

  it("drops the suggestion that repeats a recent search without conditions", async () => {
    const h = await attachBox();
    await type(h, "o");
    expect(texts(h.dd)).toEqual(["opensearch", "Fess", "fessa"]);
  });

  it.each(["ArrowDown", "ArrowUp"])("opens both on %s", async (arrow) => {
    const h = await attachBox();
    h.input.focus();
    h.input.value = "f";
    key(h.input, arrow);
    await vi.advanceTimersByTimeAsync(0);
    expect(texts(h.dd)).toEqual(["fess", "Fess", "fessa", "OpenSearch"]);
  });

  it("stays closed on a click into a box with text", async () => {
    const h = await attachBox();
    h.input.value = "f";
    h.input.focus();
    click(h.input);
    await vi.advanceTimersByTimeAsync(1000);
    expect(calls(h, "/search-history")).toHaveLength(0);
    expect(calls(h, "/suggest-words")).toHaveLength(0);
    expect(h.dd.classList.contains("d-none")).toBe(true);
  });

  it("walks from the recent searches into the suggestions", async () => {
    const h = await attachBox();
    await type(h, "f");
    key(h.input, "ArrowDown");
    expect(h.input.value).toBe("fess");
    key(h.input, "ArrowDown");
    expect(h.input.value).toBe("Fess");
    key(h.input, "ArrowUp");
    expect(h.input.getAttribute("aria-activedescendant")).toBe(inputId + "-history-0");
  });

  it("re-runs a chosen recent search with its conditions", async () => {
    const h = await attachBox();
    await type(h, "f");
    mousedown(options(h.dd)[0]);
    expect(h.navigate).toHaveBeenCalledTimes(1);
    expect(params(h.navigate.mock.calls[0][0]).getAll("fields.label")).toEqual(["docs", "blog"]);
  });

  it.each([
    ["a guest", (h) => h.api.isAuthenticated.mockReturnValue(false)],
    ["a server without search history", (h) => h.api.getConfig.mockReturnValue({ features: { search_history: false } })],
  ])("offers %s the suggest alone", async (_who, arrange) => {
    const h = await attachBox();
    arrange(h);
    await type(h, "f");
    expect(calls(h, "/search-history")).toHaveLength(0);
    expect(texts(h.dd)).toEqual(["Fess", "fessa", "OpenSearch"]);
  });

  it.each([
    ["/search-history", ["Fess", "fessa", "OpenSearch"]],
    ["/suggest-words", ["fess"]],
  ])("shows the other kind when %s fails", async (failing, expected) => {
    const h = await attachBox();
    h.api.get.mockImplementation(async (path, query) => {
      if (path === failing) throw new Error("down");
      return path === "/search-history" ? answerHistory(query) : { suggest_words: SUGGEST_WORDS };
    });
    await type(h, "f");
    expect(texts(h.dd)).toEqual(expected);
  });

  it("aborts a recent-searches request after one second and shows the suggest", async () => {
    const h = await attachBox();
    h.api.get.mockImplementation((path) => (path === "/search-history"
      ? new Promise(() => {})
      : Promise.resolve({ suggest_words: SUGGEST_WORDS })));
    await type(h, "f");
    await vi.advanceTimersByTimeAsync(999);
    expect(h.dd.classList.contains("d-none")).toBe(true);
    await vi.advanceTimersByTimeAsync(1);
    expect(texts(h.dd)).toEqual(["Fess", "fessa", "OpenSearch"]);
    expect(calls(h, "/search-history")[0][2].signal.aborted).toBe(true);
  });

  it("aborts a suggest request after one second and shows the recent searches", async () => {
    const h = await attachBox();
    h.api.get.mockImplementation((path, query) => (path === "/suggest-words"
      ? new Promise(() => {})
      : Promise.resolve(answerHistory(query))));
    await type(h, "f");
    await vi.advanceTimersByTimeAsync(999);
    expect(h.dd.classList.contains("d-none")).toBe(true);
    await vi.advanceTimersByTimeAsync(1);
    expect(texts(h.dd)).toEqual(["fess"]);
    expect(calls(h, "/suggest-words")[0][2].signal.aborted).toBe(true);
  });

  it("closes the history of the empty box as soon as text is typed", async () => {
    const h = await attachBox();
    await open(h.input);
    expect(options(h.dd)).toHaveLength(2);
    h.input.value = "f";
    h.input.dispatchEvent(new Event("input"));
    expect(h.dd.classList.contains("d-none")).toBe(true);
    expect(h.dd.children.length).toBe(0);
  });

  it("shows no recent search that arrives after a logout", async () => {
    const h = await attachBox();
    let resolveHistory;
    h.api.get.mockImplementation((path) => (path === "/search-history"
      ? new Promise((resolve) => { resolveHistory = resolve; })
      : Promise.resolve({ suggest_words: SUGGEST_WORDS })));
    await type(h, "f");
    h.api.isAuthenticated.mockReturnValue(false);
    document.dispatchEvent(new CustomEvent("fess:auth:state"));
    resolveHistory(answerHistory({ q: "f" }));
    await vi.advanceTimersByTimeAsync(1000);
    expect(h.dd.classList.contains("d-none")).toBe(true);
    expect(h.dd.children.length).toBe(0);
  });
});
