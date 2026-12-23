// SPDX-License-Identifier: Apache-2.0
// The results view across screen changes, with the real app.js routes, the real router.js and the
// real search.js on the markup of the shipped index.html. Only what is outside the page is replaced:
// api.js (the /search answer is held on a promise the test controls), the config of the server, and
// the modules of the other screens.
//
// The SPA keeps the results view in the DOM while another screen is shown, so a search started later
// must not show the earlier one, and an answer that arrives after the user left must not touch the
// page. These tests look at the page BEFORE the answer, because a check made after a normal
// response cannot tell a page that was emptied from one that was simply repainted. All of a route
// change runs in one JavaScript task, so what is looked at right after navigate()/dispatch() is
// everything the browser could paint of it.

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, it, expect, vi, beforeAll, beforeEach, afterEach } from "vitest";
import { resetDom, setLocation } from "../../helpers/dom.js";

vi.mock("../../../../main/webapp/themes/bootstrap/assets/api.js", () => ({
  init: vi.fn(async () => {}),
  getConfig: vi.fn(() => null),
  get: vi.fn(async () => ({})),
  post: vi.fn(async () => ({})),
  put: vi.fn(async () => ({})),
  del: vi.fn(async () => ({})),
  isAuthenticated: vi.fn(() => false),
  url: vi.fn((path, params) => "api/v2" + path + "?" + new URLSearchParams(params || {}).toString()),
}));
// The page title carries the query, so a title written by the wrong search can be told apart.
vi.mock("../../../../main/webapp/themes/bootstrap/assets/i18n.js", () => ({
  init: vi.fn(async () => {}),
  t: (key, params) => (key === "page.search_title" ? "Search: " + (Array.isArray(params) ? params[0] : "{0}") : key),
  setPageTitle: (name) => { document.title = name ? "Search: " + name : "Home"; },
  applyDom: () => {},
  languageLabel: (v) => v,
  getLocale: () => "en",
  pickLocale: () => "en",
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/auth.js", () => ({
  attach: vi.fn(async () => null),
  isLoginLinkEnabled: () => false,
  probeMe: vi.fn(async () => null),
  buildUserDropdown: () => document.createElement("div"),
  buildLoginLink: () => document.createElement("a"),
  rotateCsrf: vi.fn(async () => {}),
  isLoginGateClosed: vi.fn(() => false),
  isLoginRequired: vi.fn(() => false),
  promptLogin: vi.fn(),
  endSession: vi.fn(async () => {}),
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/suggest.js", () => ({ createSuggestProvider: vi.fn(() => ({ accepts: () => false })) }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/chat.js", () => ({
  attach: vi.fn(), attachInline: vi.fn(), attachStandalone: vi.fn(),
  reset: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/error.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/profile.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/help.js", () => ({ attach: vi.fn(async () => {}) }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/advance.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/cache.js", () => ({ attach: vi.fn() }));

import * as api from "../../../../main/webapp/themes/bootstrap/assets/api.js";
import * as router from "../../../../main/webapp/themes/bootstrap/assets/router.js";

// app.js runs main() at import time when the document is "complete"; report "loading" so the module only
// registers its DOMContentLoaded listener and the routes are registered by the test, once.
Object.defineProperty(document, "readyState", { configurable: true, get: () => "loading" });
const { registerRoutes } = await import("../../../../main/webapp/themes/bootstrap/assets/app.js");

const INDEX_HTML = readFileSync(resolve(import.meta.dirname, "../../../../main/webapp/themes/bootstrap/index.html"), "utf-8");
const settle = () => new Promise((r) => setTimeout(r));
const byId = (id) => document.getElementById(id);
const isShown = (id) => !byId(id).hasAttribute("hidden");
const resultTitles = () => [...document.querySelectorAll("#results h3 a")].map((a) => a.textContent);
const currentUrl = () => location.pathname + location.search;

const CONFIG = {
  features: {},
  sort_options: [{ value: "", label_key: "labels.search_result_sort_score_desc" }],
  num_options: [10, 20],
  lang_options: [],
  label_options: [{ value: "lblA", name: "Label A" }],
};

/** A /search answer for query q, with a card per name and something in every place a search fills. */
function searchEnv(q, names = [q + "1", q + "2"], extra = {}) {
  return {
    query_id: "qid-" + q,
    requested_time: 1700000000000,
    partial: false,
    record_count: 42,
    record_count_relation: "EQUAL_TO",
    start_record_number: 1,
    end_record_number: names.length,
    exec_time: 0.05,
    page_number: 1,
    page_numbers: ["1", "2", "3"],
    prev_page: false,
    next_page: true,
    data: names.map((n) => ({ doc_id: n, title: "Doc " + n, url: "https://ex.com/" + n })),
    facet_field: [{ name: "label", result: [{ value: "lblA", count: 5 }] }],
    facet_query: [],
    ...extra,
  };
}

/** api.get with /search held on promises; every other request is answered at once. */
function holdSearches() {
  const requests = [];
  api.get.mockImplementation((path, params) => {
    if (path === "/search") return new Promise((res, rej) => requests.push({ q: params.q, res, rej, done: false }));
    if (path === "/labels") return Promise.resolve({ labels: [{ value: "lblA", label: "Label A" }] });
    if (path === "/related-queries") return Promise.resolve({ queries: ["related"] });
    if (path === "/related-content") return Promise.resolve({ content: "<p>related</p>" });
    if (path === "/popular-words") return Promise.resolve({ popular_words: [] });
    return Promise.resolve({});
  });
  const latest = (q) => [...requests].reverse().find((r) => r.q === q && !r.done);
  return {
    requested: () => requests.map((r) => r.q),
    answer: async (q, env = searchEnv(q)) => {
      const request = latest(q);
      request.done = true;
      request.res(env);
      await settle();
    },
    fail: async (q, error) => {
      const request = latest(q);
      request.done = true;
      request.rej(error);
      await settle();
    },
  };
}

/** What the home search form does on submit, from a typed query. */
function submitHomeSearch(q) {
  byId("contentQuery").value = q;
  byId("home-search-form").dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
}

/** Nothing of an earlier search is on the page and the spinner is up: the state until the answer. */
function expectOnlyTheSpinner() {
  for (const id of ["results", "pagination", "facet-body", "facet-body-mobile", "active-chips", "current-filters",
    "related-queries", "related-content", "results-popular-words", "similar-doc-banner"]) {
    expect(byId(id).childNodes.length, id + " has no content").toBe(0);
  }
  for (const id of ["results-status", "results-meta", "results-warning", "search-error"]) {
    expect(byId(id).textContent, id + " has no text").toBe("");
  }
  for (const id of ["subfooter", "facet-toggle-wrap", "empty-state", "results-export", "related-queries", "related-content"]) {
    expect(byId(id).classList.contains("d-none"), id + " is hidden").toBe(true);
  }
  expect(byId("facet-body").classList.contains("d-md-block")).toBe(false);
  expect(byId("queryId").value).toBe("");
  expect(byId("search-loading").classList.contains("d-none")).toBe(false);
}

beforeAll(() => {
  registerRoutes();
  router.attach();
});

let server;
beforeEach(() => {
  resetDom();
  vi.clearAllMocks();
  api.getConfig.mockReturnValue(CONFIG);
  document.body.innerHTML = INDEX_HTML.slice(INDEX_HTML.indexOf("<body>"));
  window.scrollTo = () => {};
  setLocation("/");
  server = holdSearches();
});
afterEach(() => setLocation("/"));

/** Top page → search A (answered) → top page: the state in which the results view is kept but hidden. */
async function searchAThenGoHome() {
  setLocation("/?q=A");
  router.dispatch();
  await server.answer("A");
  expect(resultTitles()).toEqual(["Doc A1", "Doc A2"]);
  expect(byId("pagination").children.length).toBeGreaterThan(0);
  expect(byId("facet-body").querySelectorAll("ul.list-group").length).toBeGreaterThan(0);
  router.navigate("/");
  expect(isShown("home-view")).toBe(true);
  expect(isShown("results-view")).toBe(false);
}

describe("T-01: top → search A → top → search B", () => {
  it("shows nothing of A from the moment B's results page is visible until B answers", async () => {
    await searchAThenGoHome();
    // The earlier results are still in the hidden view: that is the situation to be safe in.
    expect(resultTitles()).toEqual(["Doc A1", "Doc A2"]);

    submitHomeSearch("B");
    // The home form carries the option drawer's selections (num) along with the query.
    expect(location.pathname).toBe("/search");
    expect(new URLSearchParams(location.search).get("q")).toBe("B");
    expect(isShown("results-view")).toBe(true);
    expect(isShown("home-view")).toBe(false);
    expect(document.title).toBe("Search: B");
    expectOnlyTheSpinner();
    expect(server.requested()).toEqual(["A", "B"]);

    await settle();
    expectOnlyTheSpinner();

    await server.answer("B");
    expect(resultTitles()).toEqual(["Doc B1", "Doc B2"]);
    expect(byId("queryId").value).toBe("qid-B");
    expect(byId("results-status").textContent).toContain("labels.search_result_status");
    expect(byId("search-loading").classList.contains("d-none")).toBe(true);
    expect(byId("related-queries").textContent).toContain("related");
  });

  it("shows only the error when B fails, with none of A's results, and a later search works", async () => {
    await searchAThenGoHome();
    submitHomeSearch("B");
    expectOnlyTheSpinner();

    await server.fail("B", new Error("boom"));
    expect(byId("search-error").textContent).toBe("error.server");
    expect(byId("search-error").classList.contains("d-none")).toBe(false);
    expect(byId("results").children.length).toBe(0);
    expect(byId("pagination").children.length).toBe(0);
    expect(byId("facet-body").children.length).toBe(0);
    expect(byId("search-loading").classList.contains("d-none")).toBe(true);

    router.navigate("search?q=C");
    expect(byId("search-error").classList.contains("d-none")).toBe(true);
    await server.answer("C");
    expect(resultTitles()).toEqual(["Doc C1", "Doc C2"]);
    expect(byId("search-error").textContent).toBe("");
  });
});

describe("T-07: leaving the results page while a search is in flight", () => {
  it.each([
    ["the top page", "/"],
    ["another screen of the same address space", "/help"],
  ])("A's answer, arriving on %s, changes neither the screen, the address, the title nor the results", async (_name, target) => {
    // The offset only reaches the address bar from a response; /?q=A&start=10 makes A's offset a change.
    setLocation("/?q=A&start=10");
    router.dispatch();
    expect(server.requested()).toEqual(["A"]);
    expectOnlyTheSpinner();

    router.navigate(target);
    const urlAfterLeaving = currentUrl();
    const titleAfterLeaving = document.title;
    expect(isShown("results-view")).toBe(false);
    expect(byId("search-loading").classList.contains("d-none")).toBe(true);

    await server.answer("A", searchEnv("A", ["A1"], { offset: 40, partial: true, shard_failed: true }));
    expect(currentUrl()).toBe(urlAfterLeaving);
    expect(document.title).toBe(titleAfterLeaving);
    expect(isShown("results-view")).toBe(false);
    expect(byId("results").children.length).toBe(0);
    expect(byId("results-warning").classList.contains("d-none")).toBe(true);
    expect(byId("search-loading").classList.contains("d-none")).toBe(true);
    expect(byId("queryId").value).toBe("");
  });

  it("a failure of A that arrives after leaving shows no error and does not ask for login", async () => {
    const authRequired = vi.fn();
    document.addEventListener("fess:auth:required", authRequired);
    try {
      setLocation("/?q=A");
      router.dispatch();
      router.navigate("/");
      await server.fail("A", Object.assign(new Error("auth"), { code: "auth_required" }));
    } finally {
      document.removeEventListener("fess:auth:required", authRequired);
    }
    expect(byId("search-error").textContent).toBe("");
    expect(byId("search-error").classList.contains("d-none")).toBe(true);
    expect(byId("search-loading").classList.contains("d-none")).toBe(true);
    expect(authRequired).not.toHaveBeenCalled();
  });

  it("coming back with another search shows nothing of A, which was never painted", async () => {
    setLocation("/?q=A");
    router.dispatch();
    router.navigate("/");
    await server.answer("A");
    expect(byId("results").children.length).toBe(0);

    submitHomeSearch("B");
    expectOnlyTheSpinner();
    await server.answer("B");
    expect(resultTitles()).toEqual(["Doc B1", "Doc B2"]);
  });
});

describe("T-10: browser history, direct URLs and the same path with and without a query", () => {
  /** Go back or forward and wait for the popstate that router.js turns into a route. */
  async function traverse(direction) {
    const popped = new Promise((res) => window.addEventListener("popstate", res, { once: true }));
    history[direction]();
    await popped;
  }

  it("Back and Forward between two searches show the target search only, with nothing of the other at once", async () => {
    setLocation("/?q=A");
    router.dispatch();
    await server.answer("A");
    router.navigate("search?q=B");
    await server.answer("B");
    expect(resultTitles()).toEqual(["Doc B1", "Doc B2"]);

    await traverse("back");
    expect(currentUrl()).toBe("/?q=A");
    expectOnlyTheSpinner();
    expect(document.title).toBe("Search: A");
    await server.answer("A");
    expect(resultTitles()).toEqual(["Doc A1", "Doc A2"]);

    await traverse("forward");
    expect(currentUrl()).toBe("/search?q=B");
    expectOnlyTheSpinner();
    expect(document.title).toBe("Search: B");
    await server.answer("B");
    expect(resultTitles()).toEqual(["Doc B1", "Doc B2"]);
  });

  it("Back from a results page to the top page shows the top page, and a late answer does not change it", async () => {
    setLocation("/");
    router.dispatch();
    expect(isShown("home-view")).toBe(true);
    router.navigate("search?q=A");
    expect(isShown("results-view")).toBe(true);

    await traverse("back");
    expect(currentUrl()).toBe("/");
    expect(isShown("home-view")).toBe(true);
    expect(isShown("results-view")).toBe(false);
    await server.answer("A", searchEnv("A", ["A1"], { offset: 40 }));
    expect(currentUrl()).toBe("/");
    expect(isShown("home-view")).toBe(true);
    expect(byId("results").children.length).toBe(0);
  });

  it("a direct URL opens straight into the spinner, then the results", async () => {
    setLocation("/search?q=A&num=20");
    router.dispatch();
    expect(isShown("results-view")).toBe(true);
    expectOnlyTheSpinner();
    expect(server.requested()).toEqual(["A"]);
    await server.answer("A");
    expect(resultTitles()).toEqual(["Doc A1", "Doc A2"]);
  });

  it("the same path / is the top page without a query and the results page with one; a late answer for / ?q= does not leak onto the top page", async () => {
    setLocation("/?q=A&start=10");
    router.dispatch();
    expect(isShown("results-view")).toBe(true);
    expect(currentUrl()).toBe("/?q=A&start=10");

    router.navigate("/");
    expect(currentUrl()).toBe("/");
    expect(isShown("home-view")).toBe(true);

    await server.answer("A", searchEnv("A", ["A1"], { offset: 40 }));
    // Same pathname as the search that was running, but another screen: nothing is written to it.
    expect(currentUrl()).toBe("/");
    expect(isShown("home-view")).toBe(true);
    expect(isShown("results-view")).toBe(false);
    expect(byId("results").children.length).toBe(0);
  });

  it("a results URL without a search condition still goes to the top page and starts no search", async () => {
    setLocation("/search?num=10");
    router.dispatch();
    await settle();
    expect(currentUrl()).toBe("/");
    expect(isShown("home-view")).toBe(true);
    expect(server.requested()).toEqual([]);
  });
});

// The loading indicator replaces the status line while a search is in flight. If it sat above the
// options bar (sort, count, language), showing and hiding it would push the bar up and down on every
// paging click or facet choice. jsdom has no layout, so the placement is what can be pinned here.
describe("where the loading indicator sits in the results page", () => {
  const doc = new DOMParser().parseFromString(INDEX_HTML, "text/html");
  const loading = doc.getElementById("search-loading");
  const follows = (a, b) => !!(a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING);

  it("is under the options bar, in the column of the status line and right before it", () => {
    const bar = doc.getElementById("options-bar");
    const status = doc.getElementById("results-status");
    expect(loading, "the loading indicator is in index.html").not.toBeNull();
    expect(follows(bar, loading), "after the options bar").toBe(true);
    expect(loading.parentElement, "in the same column as the status line").toBe(status.parentElement);
    expect(loading.nextElementSibling, "right before the status line").toBe(status);
    expect(loading.closest("#subheader"), "inside the status row").not.toBeNull();
  });

  it("takes the one-line height of the status line: no tall vertical margin of its own", () => {
    expect(loading.className).not.toMatch(/\bmy-\d\b/);
    expect(loading.className).not.toMatch(/\bmt-\d\b/);
  });
});

// The mobile filter panel with the REAL Bootstrap (the one the theme ships). The stand-ins in
// search.test.js close a panel the moment hide() is called; the real Offcanvas does not, and it
// switches its focus trap on when the slide-in ENDS and off at hide(). A hide() while the panel is
// still sliding in leaves the trap on for a closed panel. jsdom runs no CSS transition, so the
// duration Bootstrap reads is supplied (50 ms) and the real timers run.
describe("the mobile filter panel with the real Bootstrap", () => {
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  const panel = () => byId("facetOffcanvas");
  const instance = () => window.bootstrap.Offcanvas.getOrCreateInstance(panel());
  const classes = () => [...panel().classList].filter((c) => c === "show" || c === "showing" || c === "hiding");
  let realComputedStyle;

  beforeAll(() => {
    // The UMD file sets window.bootstrap when it is not loaded as a module.
    (0, eval)(readFileSync(resolve(import.meta.dirname, "../../../../main/webapp/themes/bootstrap/assets/vendor/bootstrap/bootstrap.min.js"), "utf-8"));
  });
  beforeEach(() => {
    realComputedStyle = window.getComputedStyle;
    vi.spyOn(window, "getComputedStyle").mockImplementation((el, pseudo) => {
      const style = realComputedStyle.call(window, el, pseudo);
      return new Proxy(style, {
        get(target, key) {
          if (key === "transitionDuration") return "0.05s";
          if (key === "transitionDelay") return "0s";
          const value = target[key];
          return typeof value === "function" ? value.bind(target) : value;
        },
      });
    });
    const outside = document.createElement("input");
    outside.id = "outside-input";
    document.body.appendChild(outside);
  });
  afterEach(async () => {
    await sleep(120); // let a transition of the test finish before the DOM is replaced
    vi.restoreAllMocks();
  });

  /** Results of A on the page, the panel opened, `slideMs` later a search B starts (or the page is left). */
  async function openPanelThen(slideMs, action) {
    setLocation("/?q=A");
    router.dispatch();
    await server.answer("A");
    instance().show();
    await sleep(slideMs);
    action();
    await sleep(200);
  }

  it("a search that starts while the panel slides in closes it and leaves no focus trap behind", async () => {
    await openPanelThen(10, () => {
      expect(classes(), "the panel is still sliding in when the search starts").toEqual(["showing"]);
      setLocation("/?q=B");
      router.dispatch();
    });
    expect(classes()).toEqual([]);
    expect(panel().hasAttribute("aria-modal")).toBe(false);
    byId("outside-input").focus();
    expect(document.activeElement, "focus is not pulled back into the closed panel").toBe(byId("outside-input"));
  });

  it("a search that starts when the panel is open closes it and leaves no focus trap behind", async () => {
    await openPanelThen(150, () => {
      expect(classes()).toEqual(["show"]);
      setLocation("/?q=B");
      router.dispatch();
    });
    expect(classes()).toEqual([]);
    byId("outside-input").focus();
    expect(document.activeElement).toBe(byId("outside-input"));
  });

  it("leaving the results page with the panel open closes it: no backdrop, no scroll lock, no focus trap", async () => {
    await openPanelThen(150, () => {
      expect(document.querySelector(".offcanvas-backdrop")).not.toBeNull();
      expect(document.body.style.overflow).toBe("hidden");
      router.navigate("/");
    });
    expect(isShown("home-view")).toBe(true);
    expect(classes()).toEqual([]);
    expect(document.querySelector(".offcanvas-backdrop")).toBeNull();
    expect(document.body.style.overflow).toBe("");
    byId("outside-input").focus();
    expect(document.activeElement).toBe(byId("outside-input"));
  });

  it("leaving the results page while the panel slides in closes it too", async () => {
    await openPanelThen(10, () => {
      expect(classes()).toEqual(["showing"]);
      router.navigate("/");
    });
    expect(classes()).toEqual([]);
    expect(document.querySelector(".offcanvas-backdrop")).toBeNull();
    expect(document.body.style.overflow).toBe("");
    byId("outside-input").focus();
    expect(document.activeElement).toBe(byId("outside-input"));
  });
});
