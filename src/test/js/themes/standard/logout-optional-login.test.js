// SPDX-License-Identifier: Apache-2.0
// A logout from the user menu where login is optional: whoever uses the browser next is a
// guest, who must not find the last query and its results still on screen.
//
// Set up as logout-flow.test.js: the real app.js and auth.js, everything else mocked.

import { describe, it, expect, vi } from "vitest";
import { resetDom, setLocation } from "../../helpers/dom.js";

vi.mock("../../../../main/webapp/themes/standard/assets/api.js", () => ({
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
  currentPath: vi.fn(() => "/"),
  redirect: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/standard/assets/error.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/standard/assets/profile.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/standard/assets/help.js", () => ({ attach: vi.fn(async () => {}) }));
vi.mock("../../../../main/webapp/themes/standard/assets/advance.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/standard/assets/cache.js", () => ({ attach: vi.fn() }));

import * as api from "../../../../main/webapp/themes/standard/assets/api.js";
import * as router from "../../../../main/webapp/themes/standard/assets/router.js";
import * as search from "../../../../main/webapp/themes/standard/assets/search.js";

Object.defineProperty(document, "readyState", { configurable: true, get: () => "loading" });
const { main } = await import("../../../../main/webapp/themes/standard/assets/app.js");

/** Let queued microtasks and timers settle so the async click handler completes. */
const flush = () => new Promise((r) => setTimeout(r));

describe("logout on a site where login is optional", () => {
  it("leaves for the top page, showing nothing meanwhile and running nothing again", async () => {
    resetDom();
    setLocation("/search?q=secret");
    document.body.innerHTML = '<ul id="auth-controls"></ul><section id="results-view">Secret report</section>';
    api.get.mockImplementation(async (path) =>
      path === "/auth/me" ? { authenticated: true, user: { name: "Al" } } : { popular_words: [] });
    api.post.mockResolvedValue({ ok: true, csrf_token: "t" });

    await main();
    router.dispatch.mockClear();

    document.getElementById("logout-btn").click();
    await flush();

    expect(document.getElementById("results-view").hasAttribute("hidden")).toBe(true);
    expect(router.redirect).toHaveBeenCalledWith("./", { replace: true });
    expect(router.dispatch).not.toHaveBeenCalled();
    expect(api.init).toHaveBeenCalledTimes(1);
  });
});
