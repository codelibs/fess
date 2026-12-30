// SPDX-License-Identifier: Apache-2.0
// Cross-module test for what stays on the page after the session ends on a login.required
// site without SSO. The login dialog is only an overlay: whatever the page was showing is
// still there behind it unless app.js removes it.
//
// The real app.js and auth.js run against the shipped index.html; every other module app.js
// imports is mocked as in logout-flow.test.js. The cases share the one page main() booted,
// so they run in order.

import { describe, it, expect, vi, beforeAll } from "vitest";
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { resetDom, setLocation } from "../../helpers/dom.js";

vi.mock("../../../../main/webapp/themes/standard/assets/api.js", () => ({
  init: vi.fn(async () => {}),
  getConfig: vi.fn(() => ({ login_required: true, features: {} })),
  get: vi.fn(async (path) => (path === "/auth/me" ? { authenticated: true, user: { name: "Al" } } : {})),
  post: vi.fn(async () => ({ csrf_token: "t" })),
  isAuthenticated: vi.fn(() => false),
  setAuthenticated: vi.fn(),
  getCsrfToken: vi.fn(() => ""),
  setCsrfToken: vi.fn(),
  ApiError: class extends Error {},
  NetworkError: class extends Error {},
}));
vi.mock("../../../../main/webapp/themes/standard/assets/i18n.js", () => ({
  init: vi.fn(async () => {}),
  t: (k) => k,
  setPageTitle: vi.fn(),
  applyDom: () => {},
  languageLabel: (v) => v,
  getLocale: () => "en",
  pickLocale: () => "en",
}));
vi.mock("../../../../main/webapp/themes/standard/assets/search.js", () => ({
  attach: vi.fn(),
  runFromUrl: vi.fn(),
  refresh: vi.fn(),
  clearSearchState: vi.fn(),
  renderPopularWords: vi.fn(),
  initSearchOptions: vi.fn(),
  forgetNum: vi.fn(),
  dropUserData: vi.fn(),
  cancelSearch: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/standard/assets/suggest.js", () => ({ createSuggestProvider: vi.fn(() => ({ accepts: () => false })) }));
vi.mock("../../../../main/webapp/themes/standard/assets/chat.js", () => ({
  attach: vi.fn(),
  attachInline: vi.fn(),
  attachStandalone: vi.fn(),
  reset: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/standard/assets/router.js", () => ({
  historyState: vi.fn((s) => ({ ...s })),
  markLogout: vi.fn(),
  register: vi.fn(),
  navigate: vi.fn(),
  attach: vi.fn(),
  dispatch: vi.fn(),
  currentPath: vi.fn(() => "/search"),
  redirect: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/standard/assets/error.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/standard/assets/profile.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/standard/assets/help.js", () => ({ attach: vi.fn(async () => {}) }));
vi.mock("../../../../main/webapp/themes/standard/assets/advance.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/standard/assets/cache.js", () => ({ attach: vi.fn() }));

import * as api from "../../../../main/webapp/themes/standard/assets/api.js";
import * as router from "../../../../main/webapp/themes/standard/assets/router.js";

Object.defineProperty(document, "readyState", { configurable: true, get: () => "loading" });
const { main } = await import("../../../../main/webapp/themes/standard/assets/app.js");

const html = readFileSync(resolve(import.meta.dirname, "../../../../main/webapp/themes/standard/index.html"), "utf-8");

/** Let queued microtasks and timers settle so the async handlers complete. */
const flush = () => new Promise((r) => setTimeout(r));

/** Put the results view on screen with a result in it, as a search would. */
function showResult() {
  document.getElementById("results-view").removeAttribute("hidden");
  document.getElementById("results").innerHTML = "<li>Secret report</li>";
}

const resultsViewHidden = () => document.getElementById("results-view").hasAttribute("hidden");

describe("the end of a session on a login-required site without SSO", () => {
  beforeAll(async () => {
    resetDom();
    setLocation("/search?q=secret");
    document.body.innerHTML = new DOMParser().parseFromString(html, "text/html").body.innerHTML;
    await main();
  });

  it("leaves for the top page after a logout from the user menu, showing nothing meanwhile", async () => {
    showResult();
    api.init.mockClear();
    document.getElementById("logout-btn").click();
    await flush();

    expect(resultsViewHidden()).toBe(true);
    expect(router.redirect).toHaveBeenCalledTimes(1);
    // Not the current URL: that would carry this search over to the next login.
    // Replacing the entry: Back must not return to the search of the user who logged out.
    expect(router.redirect).toHaveBeenCalledWith("./", { replace: true });
    // The new page fetches the config itself.
    expect(api.init).not.toHaveBeenCalled();
  });

  it("hides the results behind the login dialog when a search finds the session gone", async () => {
    showResult();
    router.redirect.mockClear();
    document.dispatchEvent(new CustomEvent("fess:auth:required"));
    await flush();

    expect(resultsViewHidden()).toBe(true);
    expect(router.redirect).not.toHaveBeenCalled();
  });

  it("hides the results behind the login dialog, without loading the page again, for a logout the page itself made", async () => {
    showResult();
    router.redirect.mockClear();
    // auth.js ends the session itself here and keeps its own message in the login dialog.
    document.dispatchEvent(new CustomEvent("fess:auth:password-change-required"));
    await flush();

    expect(resultsViewHidden()).toBe(true);
    expect(router.redirect).not.toHaveBeenCalled();
  });
});
