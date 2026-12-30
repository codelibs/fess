// SPDX-License-Identifier: Apache-2.0
// Cross-module test for what the page does when auth.js finds that the signed-in user changed
// without a login or logout in this tab.
//
// The real app.js, auth.js, chat.js, profile.js and router.js run against the shipped
// index.html; the router's redirect (a page load) and the other modules are mocked. main()
// runs once, so the cases share that page and each one opens it again for alice.

import { describe, it, expect, vi, beforeAll, beforeEach } from "vitest";
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { resetDom, setLocation } from "../../helpers/dom.js";

vi.mock("../../../../main/webapp/themes/standard/assets/api.js", () => ({
  init: vi.fn(async () => {}),
  getConfig: vi.fn(() => ({ features: {} })),
  get: vi.fn(),
  post: vi.fn(async () => ({})),
  sseStream: vi.fn(() => ({ abort() {} })),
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
  attachSearchHistory: vi.fn(),
  renderPopularWords: vi.fn(),
  initSearchOptions: vi.fn(),
  forgetNum: vi.fn(),
  dropUserData: vi.fn(),
  cancelSearch: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/standard/assets/suggest.js", () => ({ attachSuggest: vi.fn(), createSuggestProvider: vi.fn(() => ({ accepts: () => false })) }));
vi.mock("../../../../main/webapp/themes/standard/assets/router.js", async (importOriginal) => ({
  ...(await importOriginal()),
  redirect: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/standard/assets/error.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/standard/assets/help.js", () => ({ attach: vi.fn(async () => {}) }));
vi.mock("../../../../main/webapp/themes/standard/assets/advance.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/standard/assets/cache.js", () => ({ attach: vi.fn() }));

import * as api from "../../../../main/webapp/themes/standard/assets/api.js";
import * as i18n from "../../../../main/webapp/themes/standard/assets/i18n.js";
import * as auth from "../../../../main/webapp/themes/standard/assets/auth.js";
import * as chat from "../../../../main/webapp/themes/standard/assets/chat.js";
import * as router from "../../../../main/webapp/themes/standard/assets/router.js";
import * as search from "../../../../main/webapp/themes/standard/assets/search.js";

Object.defineProperty(document, "readyState", { configurable: true, get: () => "loading" });
const { main } = await import("../../../../main/webapp/themes/standard/assets/app.js");

const html = readFileSync(resolve(import.meta.dirname, "../../../../main/webapp/themes/standard/index.html"), "utf-8");

/** Let queued microtasks and timers settle so the async handlers complete. */
const flush = () => new Promise((r) => setTimeout(r));

const ALICE = { user_id: "alice", name: "alice" };
const BOB = { user_id: "bob", name: "bob" };

/** Who the server's session belongs to: a user, or null for a guest. */
let session;
let features;
let loginRequired;
/** Whether that session has to change its password before it may do anything else. */
let heldBack;
const modalShow = vi.fn();

const hidden = (id) => document.getElementById(id).hasAttribute("hidden");
const headerName = () => document.getElementById("user-name")?.textContent;

/** The notice shown in place of a page that needs a login; returns its button. */
function loginNotice() {
  const view = document.getElementById("error-view");
  expect(view.hasAttribute("hidden")).toBe(false);
  expect(view.querySelector('[role="status"]').textContent).toBe("flash.login_required");
  const button = view.querySelector("button");
  expect(button.textContent).toBe("auth.login");
  return button;
}

/** The page as alice left it at `path`. */
async function open(path, config = {}) {
  features = config.features || {};
  loginRequired = !!config.loginRequired;
  session = ALICE;
  heldBack = false;
  await auth.probeMe();
  chat.reset();
  router.navigate(path);
  await flush();
  vi.clearAllMocks();
}

/** `user` is signed in by now (null: nobody is); come back to this tab. */
async function returnToTab(user) {
  session = user;
  window.dispatchEvent(new Event("focus"));
  await flush();
}

describe("a change of the signed-in user found by a check", () => {
  beforeAll(async () => {
    resetDom();
    setLocation("/");
    document.body.innerHTML = new DOMParser().parseFromString(html, "text/html").body.innerHTML;
    api.getConfig.mockImplementation(() => ({ login_required: loginRequired, features }));
    api.get.mockImplementation(async (path) => {
      if (path === "/auth/me") {
        return session ? { authenticated: true, user: session, password_change_required: heldBack } : { authenticated: false };
      }
      return { csrf_token: "t" };
    });
    vi.stubGlobal("bootstrap", { Modal: { getOrCreateInstance: () => ({ show: modalShow, hide() {} }) } });
    features = {};
    session = ALICE;
    await main();
  });
  beforeEach(() => {
    localStorage.clear();
  });

  it("drops the previous user's conversation and fetches the new user's config", async () => {
    await open("chat", { features: { rag_chat_enabled: true } });
    const ask = (q) => {
      const input = document.getElementById("standalone-chat-input");
      input.value = q;
      input.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", bubbles: true }));
    };
    ask("alice's question");
    api.sseStream.mock.calls.at(-1)[2]({ type: "done", data: { session_id: "sess-alice" } });

    await returnToTab(BOB);

    expect(headerName()).toBe("bob");
    expect(api.init).toHaveBeenCalledTimes(1);
    expect(document.querySelectorAll(".chat-msg-wrap").length).toBe(0);
    ask("bob's question");
    expect(api.sseStream.mock.calls.at(-1)[1]).toEqual({ message: "bob's question" });
  });

  it("shows the page of the user a refused chat question finds, and sends nothing again", async () => {
    await open("chat", { features: { rag_chat_enabled: true } });
    const input = document.getElementById("standalone-chat-input");
    input.value = "alice's question";
    input.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", bubbles: true }));
    session = BOB;

    // The server refuses the token alice's page holds.
    api.sseStream.mock.calls.at(-1)[3]({ httpStatus: 403, code: "forbidden" });
    await flush();

    expect(headerName()).toBe("bob");
    expect(document.querySelectorAll(".chat-msg-wrap").length).toBe(0);
    expect(api.sseStream).toHaveBeenCalledTimes(1);
  });

  it("only drops the previous user's page while another user's session has to change its password", async () => {
    await open("search?q=secret");
    heldBack = true;

    await returnToTab(BOB);

    expect(headerName()).toBeUndefined();
    expect(hidden("results-view")).toBe(true);
    expect(search.clearSearchState).toHaveBeenCalled();
    expect(i18n.setPageTitle).toHaveBeenLastCalledWith();
    loginNotice();
    // Nothing that the server would refuse, and no logout: that would end the session.
    expect(search.runFromUrl).not.toHaveBeenCalled();
    expect(api.post).not.toHaveBeenCalled();

    // The password is changed in the other tab: the page takes bob on.
    heldBack = false;
    await returnToTab(BOB);
    expect(headerName()).toBe("bob");
    expect(search.runFromUrl).toHaveBeenCalledTimes(1);
  });

  it("drops the previous user's conversation then too", async () => {
    await open("chat", { features: { rag_chat_enabled: true } });
    const input = document.getElementById("standalone-chat-input");
    input.value = "alice's question";
    input.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", bubbles: true }));
    api.sseStream.mock.calls.at(-1)[2]({ type: "done", data: { session_id: "sess-alice" } });
    heldBack = true;

    await returnToTab(BOB);

    expect(hidden("chat-view")).toBe(true);
    expect(document.querySelectorAll(".chat-msg-wrap").length).toBe(0);
    loginNotice();
  });

  it("forgets the previous user's page size and runs the search once for the new user", async () => {
    await open("search?q=report");

    await returnToTab(BOB);

    expect(search.forgetNum).toHaveBeenCalledTimes(1);
    expect(api.init).toHaveBeenCalledTimes(1);
    expect(search.runFromUrl).toHaveBeenCalledTimes(1);
  });

  it("runs the search again, for a guest, after a session that ended", async () => {
    await open("search?q=report");

    await returnToTab(null);

    expect(headerName()).toBeUndefined();
    expect(location.search).toBe("?q=report");
    expect(search.forgetNum).toHaveBeenCalledTimes(1);
    expect(search.runFromUrl).toHaveBeenCalledTimes(1);
  });

  it("leaves the previous user's search after a logout from their menu in another tab", async () => {
    await open("search?q=secret");
    router.markLogout();

    await returnToTab(BOB);

    expect(headerName()).toBe("bob");
    expect(location.pathname + location.search).toBe("/");
    expect(search.runFromUrl).not.toHaveBeenCalled();
    expect(hidden("results-view")).toBe(true);
    expect(router.redirect).not.toHaveBeenCalled();
  });

  it.each([
    ["shown", "sso/"],
    ["disabled", false],
  ])("does not leave for the identity provider from a page that requires login, and offers the login (login link %s)", async (_name, link) => {
    await open("search?q=secret", { loginRequired: true, features: { sso_enabled: true, login_link: link } });
    expect(hidden("results-view")).toBe(false);

    await returnToTab(null);

    expect(router.redirect).not.toHaveBeenCalled();
    expect(hidden("results-view")).toBe(true);
    expect(search.clearSearchState).toHaveBeenCalled();
    expect(search.runFromUrl).not.toHaveBeenCalled();
    expect(document.getElementById("login-btn")?.getAttribute("href")).toBe(link || undefined);
    // Neither does the tab title name what was searched for.
    expect(i18n.setPageTitle).toHaveBeenLastCalledWith();
    loginNotice().click();
    expect(router.redirect).toHaveBeenCalledWith("sso/?q=secret");

    // The user signs in again in another tab: the page comes back.
    await returnToTab(ALICE);
    expect(hidden("error-view")).toBe(true);
    expect(hidden("results-view")).toBe(false);
    expect(search.runFromUrl).toHaveBeenCalledTimes(1);
  });

  it("gates as before after a logout made in this tab on a page that requires login", async () => {
    await open("search?q=secret", { loginRequired: true, features: { sso_enabled: true, login_link: "sso/" } });

    await auth.endSession();
    document.dispatchEvent(new CustomEvent("fess:auth:logout"));
    await flush();

    expect(router.redirect).toHaveBeenCalledWith("sso/?q=secret");
  });

  it("runs the search again for a guest where login is optional, with SSO too", async () => {
    await open("search?q=report", { features: { sso_enabled: true, login_link: "sso/" } });

    await returnToTab(null);

    expect(hidden("results-view")).toBe(false);
    expect(search.runFromUrl).toHaveBeenCalledTimes(1);
  });

  it("keeps showing a page that needs no login, where the others require one", async () => {
    await open("help", { loginRequired: true, features: { sso_enabled: true, login_link: "sso/" } });

    await returnToTab(null);

    expect(hidden("help-view")).toBe(false);
    expect(router.redirect).not.toHaveBeenCalled();
  });

  it("does not leave for the identity provider from the profile page", async () => {
    await open("profile", { features: { sso_enabled: true, login_link: "sso/" } });
    expect(document.getElementById("password-form")).not.toBeNull();

    await returnToTab(null);

    expect(router.redirect).not.toHaveBeenCalled();
    expect(document.getElementById("password-form")).toBeNull();
    expect(hidden("profile-view")).toBe(true);
    loginNotice().click();
    expect(router.redirect).toHaveBeenCalledWith("sso/");
  });

  it("asks for a login in the dialog where login is required without SSO", async () => {
    await open("search?q=secret", { loginRequired: true });

    await returnToTab(null);

    expect(modalShow).toHaveBeenCalledTimes(1);
    expect(router.redirect).not.toHaveBeenCalled();
    expect(hidden("results-view")).toBe(true);
  });
});
