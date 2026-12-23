// SPDX-License-Identifier: Apache-2.0
// Tests for app.js — the bootstrap theme SPA boot module.
//
// app.js runs main() at import time when document.readyState === "complete"
// (the jsdom default). To import the module WITHOUT booting the whole SPA, the
// readyState getter is forced to "loading" BEFORE the (dynamic) import so app.js
// takes the DOMContentLoaded-listener branch instead of calling main(). main()
// is then called explicitly in the tests that exercise the boot flow.
//
// Every sibling module app.js imports is mocked to an inert stub so main() and
// the route handlers are fully controllable and side-effect-free. format.js is
// left REAL because renderHomeFlash / renderNotifications rely on its DOM-safe
// text/sanitize construction. The real i18n.t() is replaced by an identity
// stub, so text assertions target the caller-supplied string / i18n key.

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import { resetDom, setLocation } from "../../helpers/dom.js";

vi.mock("../../../../main/webapp/themes/bootstrap/assets/api.js", () => ({
  init: vi.fn(async () => {}),
  getConfig: vi.fn(() => ({ features: {} })),
  get: vi.fn(async () => ({ popular_words: [] })),
  post: vi.fn(async () => ({})),
  isAuthenticated: vi.fn(() => false),
  setAuthenticated: vi.fn(),
  getCsrfToken: vi.fn(() => ""),
  setCsrfToken: vi.fn(),
  ApiError: class extends Error {},
  NetworkError: class extends Error {},
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/i18n.js", () => ({
  init: vi.fn(async () => {}),
  t: (k) => k,
  setPageTitle: vi.fn(),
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
vi.mock("../../../../main/webapp/themes/bootstrap/assets/search.js", () => ({
  attach: vi.fn(),
  runFromUrl: vi.fn(),
  refresh: vi.fn(),
  clearSearchState: vi.fn(),
  renderPopularWords: vi.fn(),
  initSearchOptions: vi.fn(),
  forgetNum: vi.fn(),
  cancelSearch: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/candidates.js", () => ({ attachCandidates: vi.fn(() => ({ close: () => {} })) }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/chat.js", () => ({
  attach: vi.fn(),
  attachInline: vi.fn(),
  attachStandalone: vi.fn(),
  reset: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/router.js", () => ({
  historyState: vi.fn((s) => ({ ...s })),
  markLogout: vi.fn(),
  register: vi.fn(),
  navigate: vi.fn(),
  attach: vi.fn(),
  dispatch: vi.fn(),
  currentPath: vi.fn(() => "/"),
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/error.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/profile.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/help.js", () => ({ attach: vi.fn(async () => {}) }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/advance.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/cache.js", () => ({ attach: vi.fn() }));

import * as api from "../../../../main/webapp/themes/bootstrap/assets/api.js";
import * as i18n from "../../../../main/webapp/themes/bootstrap/assets/i18n.js";
import * as auth from "../../../../main/webapp/themes/bootstrap/assets/auth.js";
import * as search from "../../../../main/webapp/themes/bootstrap/assets/search.js";
import { attachCandidates } from "../../../../main/webapp/themes/bootstrap/assets/candidates.js";
import { SEARCH_BOX_OPTIONS } from "../../../../main/webapp/themes/bootstrap/assets/candidate-merge.js";
import * as chat from "../../../../main/webapp/themes/bootstrap/assets/chat.js";
import * as router from "../../../../main/webapp/themes/bootstrap/assets/router.js";
import * as errorView from "../../../../main/webapp/themes/bootstrap/assets/error.js";
import * as profile from "../../../../main/webapp/themes/bootstrap/assets/profile.js";
import * as help from "../../../../main/webapp/themes/bootstrap/assets/help.js";
import * as advance from "../../../../main/webapp/themes/bootstrap/assets/advance.js";
import * as cache from "../../../../main/webapp/themes/bootstrap/assets/cache.js";

// CRITICAL: neutralize main() by making readyState report "loading" BEFORE the
// dynamic import, so app.js registers a DOMContentLoaded listener instead of
// auto-running main() at import time.
Object.defineProperty(document, "readyState", { configurable: true, get: () => "loading" });
const { renderHomeFlash, hasSearchQuery, updateAdvanceLinks, registerRoutes, main, isLoginGatedPath } = await import(
  "../../../../main/webapp/themes/bootstrap/assets/app.js"
);

// candidates.js is mocked for the rest of this file; the home suggest tests below switch the mock over to
// the real implementation, so the wiring app.js does is checked against the real thing.
const actualCandidates = await vi.importActual("../../../../main/webapp/themes/bootstrap/assets/candidates.js");

/** Let queued microtasks (deferred focus, async awaits) settle. */
const flush = () => new Promise((r) => setTimeout(r));

/** A full index-like fixture covering every id app.js and its route handlers touch. */
function mountFullDom() {
  document.body.innerHTML = `
    <nav class="navbar fixed-top">
      <ul id="header-nav" class="navbar-nav"></ul>
      <a id="brand-link" class="d-inline-flex"></a>
      <div id="search-form-wrap"></div>
      <li id="chat-nav-item" class="d-none"></li>
      <a id="chat-nav-link" href="/chat"><span data-i18n="nav.chat_ai_mode">Chat</span></a>
    </nav>
    <div id="home-notification"></div>
    <div id="results-notification"></div>
    <div id="advance-notification"></div>
    <h1 id="page-heading" class="visually-hidden">Fess Search</h1>
    <div id="home-view">
      <h1>Home</h1>
      <form id="home-search-form">
        <input id="contentQuery">
        <button type="submit" data-i18n="search.button"></button>
      </form>
      <select id="sortSearchOption"></select>
      <select id="numSearchOption"></select>
      <select id="langSearchOption" multiple></select>
      <div id="home-popular-words"></div>
      <div id="home-flash"></div>
    </div>
    <div id="results-view" hidden></div>
    <div id="advance-view" hidden></div>
    <div id="error-view" hidden></div>
    <div id="profile-view" hidden></div>
    <div id="help-view" hidden></div>
    <div id="chat-view" hidden></div>
    <div id="cache-view" hidden></div>
    <input id="query">
    <a class="adv" href="search/advance">Advanced</a>
    <div id="footer-copyright"></div>
    <div id="back-to-top"></div>
    <div id="searchOptions"></div>`;
}

beforeEach(() => {
  resetDom();
  vi.clearAllMocks();
  // clearAllMocks wipes implementations set inside the mock factory, so restore
  // the ones whose return values main()/handlers depend on.
  api.getConfig.mockReturnValue({ features: {} });
  api.isAuthenticated.mockReturnValue(false);
  api.get.mockResolvedValue({ popular_words: [] });
  api.init.mockResolvedValue(undefined);
  i18n.init.mockResolvedValue(undefined);
  auth.attach.mockResolvedValue(null);
  help.attach.mockResolvedValue(undefined);
  auth.isLoginGateClosed.mockReturnValue(false);
  auth.isLoginRequired.mockReturnValue(false);
  auth.endSession.mockResolvedValue(undefined);
  router.currentPath.mockReturnValue("/");
  setLocation("/");
});
afterEach(resetDom);

// ---------------------------------------------------------------------------
// renderHomeFlash (existing coverage — unchanged)
// ---------------------------------------------------------------------------

describe("renderHomeFlash", () => {
  it("shows an info alert with the message text and no d-none", () => {
    document.body.innerHTML = '<div id="home-flash"></div>';
    renderHomeFlash("Hello");
    const el = document.getElementById("home-flash");
    expect(el.textContent).toBe("Hello");
    expect(el.className).toContain("alert-info");
    expect(el.classList.contains("d-none")).toBe(false);
  });

  it("uses the given level to pick the alert variant", () => {
    document.body.innerHTML = '<div id="home-flash"></div>';
    renderHomeFlash("bad", "danger");
    const el = document.getElementById("home-flash");
    expect(el.className).toContain("alert-danger");
    expect(el.textContent).toBe("bad");
  });

  it("hides the region (d-none, empty) for a null message", () => {
    document.body.innerHTML = '<div id="home-flash">stale</div>';
    renderHomeFlash(null);
    const el = document.getElementById("home-flash");
    expect(el.classList.contains("d-none")).toBe(true);
    expect(el.textContent).toBe("");
  });

  it("hides the region for a blank/whitespace message", () => {
    document.body.innerHTML = '<div id="home-flash"></div>';
    renderHomeFlash("   ");
    const el = document.getElementById("home-flash");
    expect(el.classList.contains("d-none")).toBe(true);
    expect(el.textContent).toBe("");
  });

  it("inserts HTML-looking input as a literal text node (XSS-safe)", () => {
    document.body.innerHTML = '<div id="home-flash"></div>';
    renderHomeFlash("<b>x</b>");
    const el = document.getElementById("home-flash");
    expect(el.textContent).toBe("<b>x</b>");
    expect(el.querySelector("b")).toBeNull();
    expect(el.children.length).toBe(0);
  });

  it("does not throw when #home-flash is absent", () => {
    expect(() => renderHomeFlash("hi")).not.toThrow();
  });
});

// ---------------------------------------------------------------------------
// hasSearchQuery — reads location.search for a non-empty q=
// ---------------------------------------------------------------------------

describe("hasSearchQuery", () => {
  it("returns true for a non-empty q= parameter", () => {
    setLocation("/?q=hello");
    expect(hasSearchQuery()).toBe(true);
  });

  it("returns false when q= is absent", () => {
    setLocation("/");
    expect(hasSearchQuery()).toBe(false);
  });

  it("returns false when q= is present but whitespace-only", () => {
    setLocation("/?q=%20%20");
    expect(hasSearchQuery()).toBe(false);
  });

  it("returns false when q= is empty", () => {
    setLocation("/?q=");
    expect(hasSearchQuery()).toBe(false);
  });

  it("returns true even when other params precede q=", () => {
    setLocation("/?num=20&q=abc");
    expect(hasSearchQuery()).toBe(true);
  });
});

// ---------------------------------------------------------------------------
// updateAdvanceLinks — forwards q/num/sort/lang/fields.label to /search/advance
// ---------------------------------------------------------------------------

describe("updateAdvanceLinks", () => {
  it("forwards the header query and URL paging state onto the advance link", () => {
    document.body.innerHTML =
      '<input id="query" value="hello"><a class="adv" href="search/advance">A</a>';
    setLocation("/?num=20&sort=score&lang=en&fields.label=foo");
    updateAdvanceLinks();
    const href = document.querySelector("a.adv").getAttribute("href");
    expect(href.startsWith("search/advance?")).toBe(true);
    const qs = new URLSearchParams(href.split("?")[1]);
    expect(qs.get("q")).toBe("hello");
    expect(qs.get("num")).toBe("20");
    expect(qs.get("sort")).toBe("score");
    expect(qs.getAll("lang")).toEqual(["en"]);
    expect(qs.getAll("fields.label")).toEqual(["foo"]);
  });

  it("falls back to the URL q= when no input is populated", () => {
    document.body.innerHTML = '<a class="adv" href="search/advance">A</a>';
    setLocation("/?q=urlq");
    updateAdvanceLinks();
    expect(document.querySelector("a.adv").getAttribute("href")).toBe("search/advance?q=urlq");
  });

  it("prefers the header #query value over the home #contentQuery value", () => {
    document.body.innerHTML =
      '<input id="query" value="fromHeader"><input id="contentQuery" value="fromHome">' +
      '<a class="adv" href="search/advance">A</a>';
    setLocation("/");
    updateAdvanceLinks();
    const qs = new URLSearchParams(
      document.querySelector("a.adv").getAttribute("href").split("?")[1]
    );
    expect(qs.get("q")).toBe("fromHeader");
  });

  it("emits a bare search/advance href when there is no query at all", () => {
    document.body.innerHTML = '<a class="adv" href="search/advance">A</a>';
    setLocation("/");
    updateAdvanceLinks();
    expect(document.querySelector("a.adv").getAttribute("href")).toBe("search/advance");
  });

  it("forwards multiple lang and fields.label values", () => {
    document.body.innerHTML = '<a class="adv" href="search/advance">A</a>';
    setLocation("/?q=x&lang=en&lang=ja&fields.label=a&fields.label=b");
    updateAdvanceLinks();
    const qs = new URLSearchParams(
      document.querySelector("a.adv").getAttribute("href").split("?")[1]
    );
    expect(qs.getAll("lang")).toEqual(["en", "ja"]);
    expect(qs.getAll("fields.label")).toEqual(["a", "b"]);
  });
});

// ---------------------------------------------------------------------------
// registerRoutes — the route table wired into router.register
// ---------------------------------------------------------------------------

describe("registerRoutes", () => {
  /** @returns {[Function, Function][]} the (predicate, handler) pairs registered */
  function registered() {
    registerRoutes();
    return router.register.mock.calls;
  }

  it("registers ten routes as (predicate, handler) pairs", () => {
    const calls = registered();
    expect(calls.length).toBe(10);
    for (const [predicate, handler] of calls) {
      expect(typeof predicate).toBe("function");
      expect(typeof handler).toBe("function");
    }
  });

  it("registers the error-meta route first, ahead of every path-based route", () => {
    const calls = registered();
    // No meta tag: the predicate is false regardless of path.
    expect(calls[0][0]("/")).toBe(false);
    expect(calls[0][0]("/search")).toBe(false);
    // With the meta tag present, it matches any path — it must win over every route
    // registered after it, which is only true if it is index 0.
    document.head.insertAdjacentHTML("beforeend", '<meta name="x-fess-error-code" content="429">');
    expect(calls[0][0]("/")).toBe(true);
    expect(calls[0][0]("/search")).toBe(true);
    expect(calls[0][0]("/totally-unknown")).toBe(true);
  });

  it("registers a home route matching '/' only when there is no q=", () => {
    const calls = registered();
    setLocation("/");
    const homeRoute = calls.find(([p]) => p("/") === true);
    expect(homeRoute).toBeTruthy();
    // The home predicate must reject '/' once a q= is present (results take over).
    const homePredicate = calls[1][0];
    setLocation("/");
    expect(homePredicate("/")).toBe(true);
    setLocation("/?q=x");
    expect(homePredicate("/")).toBe(false);
  });

  it("registers a search/results route matching /search and /index paths", () => {
    const calls = registered();
    const searchPredicate = calls[2][0];
    expect(searchPredicate("/search")).toBe(true);
    expect(searchPredicate("/")).toBe(true);
    expect(searchPredicate("/index")).toBe(true);
    expect(searchPredicate("/index.html")).toBe(true);
    expect(searchPredicate("/profile")).toBe(false);
  });

  it("registers predicates covering profile, advance, help, chat, cache and error", () => {
    const calls = registered();
    const matches = (path) => calls.some(([p]) => p(path));
    expect(matches("/profile")).toBe(true);
    expect(matches("/advance")).toBe(true);
    expect(matches("/search/advance")).toBe(true);
    expect(matches("/help")).toBe(true);
    expect(matches("/chat")).toBe(true);
    expect(matches("/cache")).toBe(true);
    expect(matches("/cache/?docId=1")).toBe(true);
    expect(matches("/error")).toBe(true);
    expect(matches("/error/404")).toBe(true);
  });

  it("registers a catch-all fallback predicate returning true for unknown paths", () => {
    const calls = registered();
    const fallback = calls[calls.length - 1][0];
    expect(fallback("/totally-unknown")).toBe(true);
    expect(fallback("")).toBe(true);
  });

  it("focuses the results view itself, not a result title the search is about to replace", async () => {
    mountFullDom();
    const view = document.getElementById("results-view");
    view.insertAdjacentHTML("beforeend", '<ol><li><h3 class="title">old result</h3></li></ol>');
    registered()[2][1]();
    await flush();
    expect(document.activeElement).toBe(view);
  });

  it("focuses the first heading of the other views", async () => {
    mountFullDom();
    const view = document.getElementById("help-view");
    view.insertAdjacentHTML("beforeend", "<h2>Help heading</h2>");
    registered()[5][1]();
    await flush();
    expect(document.activeElement).toBe(view.querySelector("h2"));
  });

  it("route handlers reveal the matching view and hide the rest (no throw)", async () => {
    mountFullDom();
    const calls = registered();
    const isHidden = (id) => document.getElementById(id).hasAttribute("hidden");

    // Home handler (index 1 — index 0 is the error-meta route) reveals home-view and
    // clears search state.
    setLocation("/");
    expect(() => calls[1][1]()).not.toThrow();
    await flush();
    expect(isHidden("home-view")).toBe(false);
    expect(isHidden("results-view")).toBe(true);
    expect(search.clearSearchState).toHaveBeenCalled();
    // One h1: the home view's logo heading, not the page heading as well.
    expect(isHidden("page-heading")).toBe(true);

    // Results handler reveals results-view and runs the URL search.
    calls[2][1]();
    expect(isHidden("results-view")).toBe(false);
    expect(isHidden("home-view")).toBe(true);
    expect(isHidden("page-heading")).toBe(false);
    expect(search.attach).toHaveBeenCalled();
    expect(search.runFromUrl).toHaveBeenCalled();

    // Profile handler.
    calls[3][1]();
    expect(isHidden("profile-view")).toBe(false);
    expect(profile.attach).toHaveBeenCalled();

    // Advance handler. Leaving the profile view drops its password form.
    document.getElementById("profile-view").innerHTML = '<form><input type="password"></form>';
    calls[4][1]();
    expect(isHidden("advance-view")).toBe(false);
    expect(document.getElementById("profile-view").childElementCount).toBe(0);
    expect(advance.attach).toHaveBeenCalled();

    // Help handler.
    calls[5][1]();
    expect(isHidden("help-view")).toBe(false);
    expect(help.attach).toHaveBeenCalled();

    // Chat handler puts the nav link into "Search" mode and mounts standalone chat.
    calls[6][1]();
    expect(isHidden("chat-view")).toBe(false);
    expect(chat.attachStandalone).toHaveBeenCalled();
    expect(document.getElementById("chat-nav-link").getAttribute("href")).toBe("./");

    // Cache handler.
    calls[7][1]();
    expect(isHidden("cache-view")).toBe(false);
    expect(cache.attach).toHaveBeenCalled();

    // Error handler.
    calls[8][1]();
    expect(isHidden("error-view")).toBe(false);
    expect(errorView.attach).toHaveBeenCalled();

    // Fallback handler (last) also lands on the error view.
    calls[calls.length - 1][1]();
    expect(isHidden("error-view")).toBe(false);
  });
});

describe("registerRoutes: leaving the results view", () => {
  // showView() is the one place every route passes through, so it is where the search in flight
  // for the results view is ended. The handlers are the (predicate, handler) pairs registered
  // in order: 0 error-meta, 1 home, 2 results, 3 profile, 4 advance, 5 help, 6 chat, 7 cache, 8 error.
  // The error-meta handler is left out: it sets the module's "meta consumed" flag, which later tests rely on.
  it.each([["home", 1], ["profile", 3], ["advance", 4], ["help", 5], ["chat", 6], ["cache", 7], ["error", 8]])(
    "the %s route ends the search in flight",
    (_name, index) => {
      mountFullDom();
      registerRoutes();
      router.register.mock.calls[index][1]();
      expect(search.cancelSearch).toHaveBeenCalledTimes(1);
    });

  it("the fallback route ends the search in flight", () => {
    mountFullDom();
    registerRoutes();
    const calls = router.register.mock.calls;
    calls[calls.length - 1][1]();
    expect(search.cancelSearch).toHaveBeenCalledTimes(1);
  });

  it("the results route does not end the search it is about to run", () => {
    mountFullDom();
    registerRoutes();
    router.register.mock.calls[2][1]();
    expect(search.runFromUrl).toHaveBeenCalled();
    expect(search.cancelSearch).not.toHaveBeenCalled();
  });

  it("the login gate, which shows no view, also ends it", async () => {
    mountFullDom();
    await main();
    auth.isLoginRequired.mockReturnValue(true);
    search.cancelSearch.mockClear();
    document.dispatchEvent(new CustomEvent("fess:auth:required"));
    await flush();
    expect(auth.promptLogin).toHaveBeenCalled();
    expect(search.cancelSearch).toHaveBeenCalled();
  });
});

describe("registerRoutes: page titles", () => {
  it("titles each view with its own name, and the home view with the site title", () => {
    mountFullDom();
    router.register.mockClear();
    registerRoutes();
    const calls = router.register.mock.calls;
    // calls[0] error meta (its latch is shared with the last test, so it is not run here), [1] home, [2] results, [3] profile, [4] advance, [5] help, [6] chat, [7] cache, [8] error, [9] fallback
    const titleOf = (i) => {
      i18n.setPageTitle.mockClear();
      calls[i][1]();
      return i18n.setPageTitle.mock.calls.map(c => c[0]);
    };
    expect(titleOf(1)).toEqual([undefined]); // site title
    expect(titleOf(3)).toEqual(["profile.title"]);
    expect(titleOf(4)).toEqual(["advance.title"]);
    expect(titleOf(5)).toEqual(["help.title"]);
    expect(titleOf(6)).toEqual(["labels.chat_title"]);
    expect(titleOf(7)).toEqual(["labels.cache_title"]);
  });

  it("leaves the title of the results view to the search, and of the error views to the error page", () => {
    mountFullDom();
    router.register.mockClear();
    registerRoutes();
    const calls = router.register.mock.calls;
    i18n.setPageTitle.mockClear();
    calls[2][1](); // results: search.runFromUrl titles it with the query
    calls[8][1](); // /error/*
    calls[9][1](); // unknown path
    expect(i18n.setPageTitle).not.toHaveBeenCalled();
    expect(errorView.attach).toHaveBeenCalled();
  });
});

describe("home search form", () => {
  it("carries the drawer's sort, page size and labels into the search URL", () => {
    mountFullDom();
    document.getElementById("sortSearchOption").innerHTML = '<option value="last_modified.desc" selected>x</option>';
    document.getElementById("numSearchOption").innerHTML = '<option value="20" selected>20</option>';
    document.getElementById("home-view").insertAdjacentHTML("beforeend",
      '<select id="labelSearchOption" multiple><option value="lblA" selected>A</option><option value="lblB">B</option></select>');
    registerRoutes();
    setLocation("/");
    router.register.mock.calls[1][1](); // the home handler (index 1 — index 0 is the error-meta route) wires the form

    document.getElementById("contentQuery").value = "hello";
    document.getElementById("home-search-form").dispatchEvent(new Event("submit", { cancelable: true }));

    const target = router.navigate.mock.calls.at(-1)[0];
    expect(target.startsWith("search?")).toBe(true);
    const qs = new URLSearchParams(target.slice("search?".length));
    expect(qs.get("q")).toBe("hello");
    expect(qs.get("sort")).toBe("last_modified.desc");
    expect(qs.get("num")).toBe("20");
    expect(qs.getAll("fields.label")).toEqual(["lblA"]);
  });

  it("leaves the home Search button enabled after a search (it is the form's default button: disabled, Enter does nothing on coming back)", () => {
    mountFullDom();
    registerRoutes();
    setLocation("/");
    router.register.mock.calls[1][1]();

    document.getElementById("contentQuery").value = "hello";
    document.getElementById("home-search-form").dispatchEvent(new Event("submit", { cancelable: true }));

    expect(router.navigate).toHaveBeenCalled();
    expect(document.querySelector("#home-search-form button[type=submit]").disabled).toBe(false);
  });

  it("wires one candidate list for the recent searches and the suggest to the home box, once", () => {
    api.getConfig.mockReturnValue({ features: { search_history: true } });
    api.isAuthenticated.mockReturnValue(true);
    mountFullDom();
    document.getElementById("home-search-form").insertAdjacentHTML("beforeend", '<ul id="home-suggest-dropdown"></ul>');
    registerRoutes();
    setLocation("/");
    router.register.mock.calls[1][1]();
    router.register.mock.calls[1][1](); // a second visit to the home view does not wire again

    const input = document.getElementById("contentQuery");
    const dropdown = document.getElementById("home-suggest-dropdown");
    expect(attachCandidates).toHaveBeenCalledTimes(1);
    expect(attachCandidates).toHaveBeenCalledWith(input, dropdown, expect.any(Array), SEARCH_BOX_OPTIONS);
    const [, , providers] = attachCandidates.mock.calls[0];
    expect(providers).toHaveLength(2);
    // The recent searches come first, and both take typed text.
    expect(providers.map((p) => p.labelKey)).toEqual(["search_history.title", "aria.search_suggestions"]);
    expect(providers.map((p) => p.accepts({ trigger: "input", query: "he" }))).toEqual([true, true]);
  });
});

// The home box with the real candidates.js and suggest.js (api.js is still the mock). The controller's close()
// is watched; the history list itself is tested in search-history.test.js.
describe("home suggest (real suggest.js)", () => {
  let closeList;
  let requests;

  beforeEach(() => {
    vi.useFakeTimers();
    attachCandidates.mockImplementation((...args) => {
      const controller = actualCandidates.attachCandidates(...args);
      closeList = vi.fn(controller.close);
      return { ...controller, close: closeList };
    });
    requests = [];
    api.get.mockImplementation((path, params) => {
      if (path !== "/suggest-words") return Promise.resolve({ popular_words: [] });
      return new Promise((resolve) => requests.push({
        params,
        resolve: (words) => resolve({ suggest_words: words.map((text) => ({ text })) }),
      }));
    });
  });
  afterEach(() => {
    attachCandidates.mockReset();
    vi.useRealTimers();
  });

  // One visit of the router to the home route. The view focuses the box in a microtask after the heading
  // took the focus, so a later visit has to wait for it, as the next navigation does in the browser.
  async function visitHome() {
    document.getElementById("home-search-form").insertAdjacentHTML("beforeend", '<ul id="home-suggest-dropdown" class="d-none"></ul>');
    document.getElementById("langSearchOption").innerHTML = '<option value="" >any</option><option value="ja" selected>ja</option><option value="en">en</option>';
    registerRoutes();
    setLocation("/");
    const visit = async () => {
      router.register.mock.calls[1][1]();
      await vi.advanceTimersByTimeAsync(0);
    };
    await visit();
    return {
      visit,
      input: document.getElementById("contentQuery"),
      dd: document.getElementById("home-suggest-dropdown"),
      form: document.getElementById("home-search-form"),
    };
  }
  const typeIn = async (input, text, waitMs = 150) => {
    input.value = text;
    input.dispatchEvent(new Event("input"));
    await vi.advanceTimersByTimeAsync(waitMs);
  };
  const candidates = (dd) => [...dd.querySelectorAll(".candidate-text")].map((el) => el.textContent);
  const pressKey = (input, key) => {
    const ev = new KeyboardEvent("keydown", { key, bubbles: true, cancelable: true });
    input.dispatchEvent(ev);
    return ev;
  };
  async function showCandidates(home) {
    await typeIn(home.input, "he");
    requests.at(-1).resolve(["sug1", "sug2"]);
    await vi.advanceTimersByTimeAsync(0);
    expect(candidates(home.dd)).toEqual(["sug1", "sug2"]);
  }

  it("sends the drawer's language as it is when the request is made, and no label", async () => {
    mountFullDom();
    document.getElementById("home-view").insertAdjacentHTML("beforeend",
      '<select id="labelSearchOption" multiple><option value="lblA" selected>A</option></select>');
    const home = await visitHome();

    await typeIn(home.input, "he");
    expect(requests[0].params).toEqual({ q: "he", num: 10, fn: ["_default", "content", "title"], lang: ["ja"] });

    const langSel = document.getElementById("langSearchOption");
    langSel.options[1].selected = false;
    langSel.options[2].selected = true; // the user picks another language in the drawer after the attach
    await typeIn(home.input, "hel");
    expect(requests[1].params.lang).toEqual(["en"]);
    expect(requests[1].params).not.toHaveProperty("label");

    langSel.options[2].selected = false; // none selected: nothing is sent
    await typeIn(home.input, "hell");
    expect(requests[2].params).not.toHaveProperty("lang");
  });

  it("a click on a candidate runs the search once", async () => {
    mountFullDom();
    const home = await visitHome();
    await showCandidates(home);
    home.dd.querySelectorAll("li")[1].dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
    await vi.advanceTimersByTimeAsync(1000);

    expect(router.navigate).toHaveBeenCalledTimes(1);
    const target = router.navigate.mock.calls[0][0];
    expect(new URLSearchParams(target.slice("search?".length)).get("q")).toBe("sug2");
    expect(home.input.value).toBe("sug2");
    expect(requests).toHaveLength(1);
    expect(home.dd.children.length).toBe(0);
  });

  it.each(["Enter", "Tab"])("%s on a selected candidate runs the search once", async (confirmKey) => {
    mountFullDom();
    const home = await visitHome();
    await showCandidates(home);
    pressKey(home.input, "ArrowDown");
    expect(pressKey(home.input, confirmKey).defaultPrevented).toBe(true);
    await vi.advanceTimersByTimeAsync(1000);

    expect(router.navigate).toHaveBeenCalledTimes(1);
    expect(new URLSearchParams(router.navigate.mock.calls[0][0].slice("search?".length)).get("q")).toBe("sug1");
  });

  describe.each([
    ["the form is submitted", ({ form }) => form.dispatchEvent(new Event("submit", { cancelable: true }))],
    ["the route changes to the results page", () => {
      setLocation("/search?q=he");
      document.dispatchEvent(new CustomEvent("fess:route:change", { detail: { path: "/search" } }));
    }],
    // "/" is the home page or the results page depending on q, so the path cannot be what decides.
    ["the route changes to \"/\" (results page to home page)", () => {
      setLocation("/");
      document.dispatchEvent(new CustomEvent("fess:route:change", { detail: { path: "/" } }));
    }],
    ["the route changes to the advanced search", () => {
      setLocation("/search/advance");
      document.dispatchEvent(new CustomEvent("fess:route:change", { detail: { path: "/search/advance" } }));
    }],
  ])("when %s", (_what, leave) => {
    it("the request that typing only scheduled is never made", async () => {
      mountFullDom();
      const home = await visitHome();
      await typeIn(home.input, "he", 100);
      leave(home);
      await vi.advanceTimersByTimeAsync(1000);
      expect(requests).toHaveLength(0);
      expect(home.dd.classList.contains("d-none")).toBe(true);
    });

    it("the answer of a request in flight does not open the list", async () => {
      mountFullDom();
      const home = await visitHome();
      await typeIn(home.input, "he");
      expect(requests).toHaveLength(1);
      leave(home);
      requests[0].resolve(["late"]);
      await vi.advanceTimersByTimeAsync(1000);
      expect(home.dd.children.length).toBe(0);
      expect(home.dd.classList.contains("d-none")).toBe(true);
    });

    it("closes an open list", async () => {
      mountFullDom();
      const home = await visitHome();
      await showCandidates(home);
      closeList.mockClear();
      leave(home);
      expect(home.dd.children.length).toBe(0);
      expect(closeList).toHaveBeenCalledTimes(1);
    });
  });

  it("visiting the home view again does not wire the box again: one input makes one request and one list", async () => {
    mountFullDom();
    const home = await visitHome();
    await home.visit();
    await home.visit();
    expect(attachCandidates).toHaveBeenCalledTimes(1);

    await typeIn(home.input, "he");
    expect(requests).toHaveLength(1);
    requests[0].resolve(["sug1", "sug2"]);
    await vi.advanceTimersByTimeAsync(0);
    expect(candidates(home.dd)).toEqual(["sug1", "sug2"]);
    pressKey(home.input, "ArrowDown");
    pressKey(home.input, "Enter");
    expect(router.navigate).toHaveBeenCalledTimes(1);
  });

  it("closes the list once per submit however often the home view was visited", async () => {
    mountFullDom();
    const home = await visitHome();
    await home.visit();
    await home.visit();
    closeList.mockClear();
    home.form.dispatchEvent(new Event("submit", { cancelable: true }));
    expect(closeList).toHaveBeenCalledTimes(1);
  });
});

describe("home popular words", () => {
  // /popular-words answers 400 when the server disables popular words
  // (web.api.popularword=false), which /ui/config reports as features.popular_word.
  const popularWordsCalls = () => api.get.mock.calls.filter((c) => c[0] === "/popular-words").length;
  const openHome = async () => {
    mountFullDom();
    registerRoutes();
    setLocation("/");
    router.register.mock.calls[1][1]();
    await flush();
  };

  it("does not request /popular-words when features.popular_word is false", async () => {
    api.getConfig.mockReturnValue({ features: { popular_word: false } });
    await openHome();
    expect(popularWordsCalls()).toBe(0);
    expect(search.renderPopularWords).not.toHaveBeenCalled();
  });

  it("does not request /popular-words when features.popular_word is absent", async () => {
    await openHome();
    expect(popularWordsCalls()).toBe(0);
  });

  it("requests and renders popular words when features.popular_word is true", async () => {
    api.getConfig.mockReturnValue({ features: { popular_word: true } });
    api.get.mockResolvedValue({ popular_words: ["alpha"] });
    await openHome();
    expect(popularWordsCalls()).toBe(1);
    expect(search.renderPopularWords).toHaveBeenCalledWith(["alpha"], document.getElementById("home-popular-words"));
  });
});

// ---------------------------------------------------------------------------
// main — the SPA boot sequence
// ---------------------------------------------------------------------------

describe("main", () => {
  it("boots: awaits api/i18n init, attaches auth+search, wires the router (no throw)", async () => {
    mountFullDom();
    await expect(main()).resolves.toBeUndefined();

    expect(api.init).toHaveBeenCalledTimes(1);
    expect(i18n.init).toHaveBeenCalledTimes(1);
    expect(auth.attach).toHaveBeenCalledTimes(1);
    expect(search.attach).toHaveBeenCalledTimes(1);
    // registerRoutes -> ten router.register calls, then attach + dispatch.
    expect(router.register).toHaveBeenCalledTimes(10);
    expect(router.attach).toHaveBeenCalledTimes(1);
    expect(router.dispatch).toHaveBeenCalledTimes(1);
  });

  it("passes the server's ui_locale to i18n", async () => {
    mountFullDom();
    api.getConfig.mockReturnValue({ features: {}, ui_locale: "ja" });
    await main();
    expect(i18n.init).toHaveBeenCalledWith("ja");
  });

  it("renders EOL + dev-mode warnings and reveals the chat nav item from config", async () => {
    mountFullDom();
    api.getConfig.mockReturnValue({
      features: {
        eoled: true,
        eol_link: "https://example.test/eol",
        development_mode: true,
        installation_link: "https://example.test/install",
        rag_chat_enabled: true,
      },
    });
    await main();
    // Two warning indicators inserted into #header-nav.
    const warnings = document.querySelectorAll("#header-nav li.warning-indicator");
    expect(warnings.length).toBe(2);
    // Chat nav item revealed (d-none removed).
    expect(document.getElementById("chat-nav-item").classList.contains("d-none")).toBe(false);
  });

  it("keeps the chat nav item hidden when chat is not enabled for the user", async () => {
    mountFullDom();
    api.getConfig.mockReturnValue({ features: { rag_chat_enabled: false } });
    await main();
    expect(document.getElementById("chat-nav-item").classList.contains("d-none")).toBe(true);
  });

  it("renders sanitized notification banners from config into the slots", async () => {
    mountFullDom();
    api.getConfig.mockReturnValue({
      features: {},
      notifications: { search_top: "<b>Top</b>", advance_search: "<i>Adv</i>" },
    });
    await main();
    const home = document.getElementById("home-notification");
    expect(home.classList.contains("d-none")).toBe(false);
    expect(home.textContent).toContain("Top");
    const adv = document.getElementById("advance-notification");
    expect(adv.textContent).toContain("Adv");
    // Administrator HTML keeps its markup, as it did on the JSP pages.
    expect(home.querySelector("b").textContent).toBe("Top");
    expect(adv.querySelector("i").textContent).toBe("Adv");
  });

  it("renders the footer copyright with a CodeLibs link", async () => {
    mountFullDom();
    await main();
    const footer = document.getElementById("footer-copyright");
    const link = footer.querySelector("a");
    expect(link).toBeTruthy();
    expect(link.getAttribute("href")).toBe("https://github.com/codelibs");
  });

  it("still completes when api.init() rejects (error is swallowed and logged)", async () => {
    mountFullDom();
    const spy = vi.spyOn(console, "error").mockImplementation(() => {});
    api.init.mockRejectedValueOnce(new Error("config down"));
    await expect(main()).resolves.toBeUndefined();
    // Boot continued past the failed api.init.
    expect(i18n.init).toHaveBeenCalledTimes(1);
    expect(router.dispatch).toHaveBeenCalledTimes(1);
    expect(spy).toHaveBeenCalled();
    spy.mockRestore();
  });

  it("does not throw when booting against a minimal (mostly empty) DOM", async () => {
    document.body.innerHTML = "";
    await expect(main()).resolves.toBeUndefined();
    expect(router.dispatch).toHaveBeenCalledTimes(1);
  });
});

describe("main: the page stays hidden until it is set up", () => {
  const root = document.documentElement;
  const loading = () => root.hasAttribute("data-fess-loading");

  beforeEach(() => {
    mountFullDom();
    root.setAttribute("data-fess-loading", "");
  });

  afterEach(() => {
    root.removeAttribute("data-fess-loading");
  });

  it("is still hidden while a boot request is pending, and shown when the boot ends", async () => {
    let answer;
    auth.attach.mockReturnValueOnce(new Promise((r) => { answer = r; }));
    const booted = main();
    await flush();
    expect(loading()).toBe(true);
    answer(null);
    await booted;
    expect(loading()).toBe(false);
  });

  it("is shown before the microtasks the route queues, so a deferred focus() takes effect", async () => {
    let loadingAtMicrotask;
    router.dispatch.mockImplementationOnce(() => {
      expect(loading()).toBe(true);
      Promise.resolve().then(() => { loadingAtMicrotask = loading(); });
    });
    await main();
    expect(loadingAtMicrotask).toBe(false);
  });

  it("measures the header again after the route, before the page is shown", async () => {
    const header = document.querySelector(".navbar.fixed-top");
    let height = 100;
    let loadingAtLastMeasure;
    Object.defineProperty(header, "offsetHeight", {
      configurable: true,
      get: () => { loadingAtLastMeasure = loading(); return height; },
    });
    router.dispatch.mockImplementationOnce(() => { height = 56; });
    await main();
    // 56px header + the 16px gap; jsdom has no font size of its own.
    expect(document.body.style.paddingTop).toBe("72px");
    expect(loadingAtLastMeasure).toBe(true);
  });

  it("is shown when the boot fails", async () => {
    auth.attach.mockRejectedValueOnce(new Error("boot failed"));
    await expect(main()).rejects.toThrow("boot failed");
    expect(loading()).toBe(false);
  });

  it("is shown when login is asked for instead of running the route", async () => {
    auth.isLoginGateClosed.mockReturnValue(true);
    router.currentPath.mockReturnValue("/search");
    await main();
    expect(auth.promptLogin).toHaveBeenCalledTimes(1);
    expect(loading()).toBe(false);
  });

  it("finishes the boot when the timer of theme-init.js has already shown the page", async () => {
    root.removeAttribute("data-fess-loading");
    await expect(main()).resolves.toBeUndefined();
    expect(router.dispatch).toHaveBeenCalledTimes(1);
    expect(loading()).toBe(false);
  });
});

describe("login gate", () => {
  it.each(["/", "/index", "/index.html", "/search", "/chat", "/cache", "/cache/doc"])("gates %s", (path) => {
    expect(isLoginGatedPath(path)).toBe(true);
  });

  it.each(["/help", "/advance", "/search/advance", "/profile", "/error/404", "/unknown"])("does not gate %s", (path) => {
    expect(isLoginGatedPath(path)).toBe(false);
  });

  it("asks for login instead of running a gated route while the gate is closed", async () => {
    mountFullDom();
    auth.isLoginGateClosed.mockReturnValue(true);
    router.currentPath.mockReturnValue("/search");
    await main();
    expect(auth.promptLogin).toHaveBeenCalledTimes(1);
    expect(router.dispatch).not.toHaveBeenCalled();
  });

  it("runs a route that is not gated even while the gate is closed", async () => {
    mountFullDom();
    auth.isLoginGateClosed.mockReturnValue(true);
    router.currentPath.mockReturnValue("/help");
    await main();
    expect(router.dispatch).toHaveBeenCalledTimes(1);
    expect(auth.promptLogin).not.toHaveBeenCalled();
  });

  it("shows the error page instead of the login prompt when the server marked the response as an error, even on a gated path", async () => {
    // Fix 1: a login-gated path (e.g. "/search") can carry an error response too (a 429 from
    // LoadControlFilter served in place). The meta tag, not the path, must decide: an
    // anonymous visitor must still see the error page, not a login prompt that can never be
    // satisfied by the failing request.
    mountFullDom();
    document.head.insertAdjacentHTML("beforeend", '<meta name="x-fess-error-code" content="429">');
    auth.isLoginGateClosed.mockReturnValue(true);
    auth.isLoginRequired.mockReturnValue(true);
    router.currentPath.mockReturnValue("/search");
    await main();
    expect(auth.promptLogin).not.toHaveBeenCalled();
    expect(router.dispatch).toHaveBeenCalledTimes(1);
  });
});

describe("auth events", () => {
  it("fetches the config again and re-runs the route after a login", async () => {
    mountFullDom();
    await main();
    api.init.mockClear();
    router.dispatch.mockClear();
    document.dispatchEvent(new CustomEvent("fess:auth:login"));
    await flush();
    expect(api.init).toHaveBeenCalled();
    expect(search.initSearchOptions).toHaveBeenCalled();
    expect(router.dispatch).toHaveBeenCalled();
    expect(search.refresh).not.toHaveBeenCalled();
  });

  it("shows the chat nav item when the config fetched after a login enables chat", async () => {
    mountFullDom();
    await main();
    const item = document.getElementById("chat-nav-item");
    expect(item.classList.contains("d-none")).toBe(true);
    api.getConfig.mockReturnValue({ features: { rag_chat_enabled: true } });
    document.dispatchEvent(new CustomEvent("fess:auth:login"));
    await flush();
    expect(item.classList.contains("d-none")).toBe(false);
  });

  it("hides the chat nav item when the config fetched after a logout disables chat", async () => {
    mountFullDom();
    api.getConfig.mockReturnValue({ features: { rag_chat_enabled: true } });
    await main();
    const item = document.getElementById("chat-nav-item");
    expect(item.classList.contains("d-none")).toBe(false);
    api.getConfig.mockReturnValue({ features: { rag_chat_enabled: false } });
    document.dispatchEvent(new CustomEvent("fess:auth:logout"));
    await flush();
    expect(item.classList.contains("d-none")).toBe(true);
  });

  it("forgets the page size and fetches the config again after a logout", async () => {
    mountFullDom();
    await main();
    api.init.mockClear();
    document.dispatchEvent(new CustomEvent("fess:auth:logout"));
    await flush();
    expect(search.forgetNum).toHaveBeenCalled();
    expect(api.init).toHaveBeenCalled();
  });

  it("forgets the page size but does not reload the page for a logout that leaves for the identity provider", async () => {
    mountFullDom();
    await main();
    api.init.mockClear();
    router.dispatch.mockClear();
    document.dispatchEvent(new CustomEvent("fess:auth:logout", { detail: { redirecting: true } }));
    await flush();
    expect(search.forgetNum).toHaveBeenCalled();
    expect(api.init).not.toHaveBeenCalled();
    expect(router.dispatch).not.toHaveBeenCalled();
  });

  it("asks for login again when a search reports auth_required and login is required", async () => {
    mountFullDom();
    await main();
    auth.isLoginRequired.mockReturnValue(true);
    document.dispatchEvent(new CustomEvent("fess:auth:required"));
    await flush();
    expect(auth.endSession).toHaveBeenCalled();
    expect(auth.promptLogin).toHaveBeenCalled();
  });

  it("ignores auth_required when login is optional", async () => {
    mountFullDom();
    await main();
    document.dispatchEvent(new CustomEvent("fess:auth:required"));
    await flush();
    expect(auth.endSession).not.toHaveBeenCalled();
    expect(auth.promptLogin).not.toHaveBeenCalled();
  });
});

// ---------------------------------------------------------------------------
// The header nav below 768px: a menu behind #headerNavToggle (it was d-none with no way to open it).
// ---------------------------------------------------------------------------
describe("header menu below 768px", () => {
  const html = readFileSync(resolve(import.meta.dirname, "../../../../main/webapp/themes/bootstrap/index.html"), "utf-8");

  it("index.html: the nav is a collapse on phones and a flex row from md up, opened by a menu button that names the target", () => {
    document.body.innerHTML = html.slice(html.indexOf("<body>"));
    const nav = document.getElementById("header-nav");
    expect(nav.classList.contains("collapse")).toBe(true);
    expect(nav.classList.contains("d-md-flex")).toBe(true);
    expect(nav.classList.contains("d-none")).toBe(false);
    const toggle = document.getElementById("headerNavToggle");
    expect(toggle.classList.contains("d-md-none")).toBe(true);
    expect(toggle.getAttribute("data-bs-toggle")).toBe("collapse");
    expect(toggle.getAttribute("data-bs-target")).toBe("#header-nav");
    expect(toggle.getAttribute("aria-controls")).toBe("header-nav");
    expect(toggle.getAttribute("aria-expanded")).toBe("false");
    expect(toggle.getAttribute("data-i18n-aria-label")).toBe("nav.menu");
    expect(toggle.getAttribute("aria-label")).toBeTruthy();
  });

  it("closes the open menu when a view opens or the sign-in dialog opens", async () => {
    mountFullDom();
    document.getElementById("header-nav").classList.add("collapse", "show");
    const hide = vi.fn();
    const getOrCreateInstance = vi.fn(() => ({ hide }));
    window.bootstrap = { Collapse: { getOrCreateInstance } };
    try {
      await main();
      for (const type of ["fess:route:change", "show.bs.modal"]) {
        hide.mockClear(); getOrCreateInstance.mockClear();
        document.dispatchEvent(new Event(type));
        expect(getOrCreateInstance.mock.calls.some(([el]) => el.id === "header-nav")).toBe(true);
        expect(hide).toHaveBeenCalled();
      }
      // a menu that is already closed is left alone
      document.getElementById("header-nav").classList.remove("show");
      getOrCreateInstance.mockClear();
      document.dispatchEvent(new Event("show.bs.modal"));
      expect(getOrCreateInstance.mock.calls.some(([el]) => el.id === "header-nav")).toBe(false);
    } finally {
      delete window.bootstrap;
    }
  });
});

// Kept last in this file: the error-meta latch (module-level state in app.js, set the first
// time the route below's handler runs) is never reset between tests, so any test that
// consumes it would otherwise leak into every test that runs after it in this file.
describe("error-meta route wins over a path-based route, then yields once shown (Fix 1)", () => {
  it("renders the error view (not search) at a path the SPA routes, then routes normally on a later dispatch", () => {
    mountFullDom();
    document.head.insertAdjacentHTML("beforeend", '<meta name="x-fess-error-code" content="429">');
    registerRoutes();
    const calls = router.register.mock.calls;
    setLocation("/search");
    const isHidden = (id) => document.getElementById(id).hasAttribute("hidden");
    // Mirrors router.dispatch(): run the first registered route whose predicate matches.
    const dispatch = (path) => calls.find(([predicate]) => predicate(path))[1](path);

    // The meta tag is present and unconsumed: the error-meta route (index 0) must win over
    // the /search route registered after it.
    dispatch("/search");
    expect(isHidden("error-view")).toBe(false);
    expect(isHidden("results-view")).toBe(true);
    expect(errorView.attach).toHaveBeenCalled();
    expect(search.runFromUrl).not.toHaveBeenCalled();

    // The handler set the latch: a later client-side navigate() to the same URL must render
    // the search view normally rather than showing the error view forever (the meta element
    // itself is never removed from the DOM).
    dispatch("/search");
    expect(isHidden("results-view")).toBe(false);
    expect(search.runFromUrl).toHaveBeenCalled();
  });
});
