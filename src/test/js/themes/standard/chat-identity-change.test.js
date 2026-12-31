// SPDX-License-Identifier: Apache-2.0
// Cross-module test for what the chat keeps when the user changes. The SPA never reloads the
// page, and chat.js keeps the conversation, the session id and the mounted view in the module,
// so a login, a logout or a session that ended must drop them: otherwise the next person to
// open /chat in the same tab finds the previous user's conversation and sends their session id.
//
// The real app.js, auth.js and chat.js run together; every other module app.js imports is
// mocked as in logout-flow.test.js. main() runs once (see logout-flow.test.js), so the cases
// share that page and each one starts from a reset chat module.

import { describe, it, expect, vi, beforeAll, beforeEach } from "vitest";
import { resetDom, setLocation } from "../../helpers/dom.js";

vi.mock("../../../../main/webapp/themes/standard/assets/api.js", () => ({
  init: vi.fn(async () => {}),
  getConfig: vi.fn(() => ({ features: { rag_chat_enabled: true } })),
  get: vi.fn(async (path) => (path === "/auth/me" ? { authenticated: true, user: { name: "Al" } } : { popular_words: [] })),
  post: vi.fn(async () => ({ ok: true, csrf_token: "t" })),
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
vi.mock("../../../../main/webapp/themes/standard/assets/suggest.js", () => ({ attachSuggest: vi.fn() }));
vi.mock("../../../../main/webapp/themes/standard/assets/router.js", () => ({
  historyState: vi.fn((s) => ({ ...s })),
  markLogout: vi.fn(),
  register: vi.fn(),
  navigate: vi.fn(),
  attach: vi.fn(),
  dispatch: vi.fn(),
  currentPath: vi.fn(() => "/chat"),
  redirect: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/standard/assets/error.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/standard/assets/profile.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/standard/assets/help.js", () => ({ attach: vi.fn(async () => {}) }));
vi.mock("../../../../main/webapp/themes/standard/assets/advance.js", () => ({ attach: vi.fn() }));
vi.mock("../../../../main/webapp/themes/standard/assets/cache.js", () => ({ attach: vi.fn() }));

import * as api from "../../../../main/webapp/themes/standard/assets/api.js";
import * as auth from "../../../../main/webapp/themes/standard/assets/auth.js";
import * as chat from "../../../../main/webapp/themes/standard/assets/chat.js";
import * as router from "../../../../main/webapp/themes/standard/assets/router.js";

Object.defineProperty(document, "readyState", { configurable: true, get: () => "loading" });
const { main } = await import("../../../../main/webapp/themes/standard/assets/app.js");

/** Let queued microtasks and timers settle so the async handlers complete. */
const flush = () => new Promise((r) => setTimeout(r));

const view = () => document.getElementById("chat-view");
const input = () => document.getElementById("standalone-chat-input");
const lastBody = () => api.sseStream.mock.calls.at(-1)[1];
const ask = (q) => {
  input().value = q;
  input().dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", bubbles: true }));
};
const finishAnswer = (sessionId) => api.sseStream.mock.calls.at(-1)[2]({ type: "done", data: { session_id: sessionId } });

/** Mount /chat and hold a conversation that the server answered under the session "sess-al". */
function holdConversation() {
  chat.attachStandalone();
  const box = input();
  ask("first question");
  finishAnswer("sess-al");
  ask("second question");
  // The premise: the conversation really does send its session id.
  expect(lastBody()).toEqual({ message: "second question", session_id: "sess-al" });
  finishAnswer("sess-al");
  expect(document.querySelectorAll(".chat-msg-wrap").length).toBeGreaterThan(0);
  return box;
}

/** What the next person finds when the /chat route runs again after `box` was the old view. */
function expectFreshChat(box) {
  chat.attachStandalone();
  expect(input()).not.toBeNull();
  expect(input()).not.toBe(box);
  expect(document.querySelectorAll(".chat-msg-wrap").length).toBe(0);
  ask("a new user's question");
  expect(lastBody()).toEqual({ message: "a new user's question" });
}

describe("the chat when the user changes", () => {
  beforeAll(async () => {
    resetDom();
    setLocation("/chat");
    document.body.innerHTML = '<ul id="auth-controls"></ul><div id="chat-view" hidden></div>';
    await main();
  });
  beforeEach(() => {
    chat.reset();
    api.sseStream.mockClear();
  });

  it.each([
    ["a login", () => new CustomEvent("fess:auth:login", { detail: { name: "Bo" } })],
    ["a logout", () => new CustomEvent("fess:auth:logout")],
    ["a logout from the user menu", () => new CustomEvent("fess:auth:logout", { detail: { fromUserMenu: true, redirecting: false } })],
    ["a logout that leaves for the identity provider", () => new CustomEvent("fess:auth:logout", { detail: { fromUserMenu: true, redirecting: true } })],
    ["a search refused as auth_required where login is optional", () => new CustomEvent("fess:auth:required")],
  ])("drops the conversation and its session id on %s", async (_name, makeEvent) => {
    const box = holdConversation();

    document.dispatchEvent(makeEvent());
    await flush();

    expect(view().childNodes.length).toBe(0);
    expectFreshChat(box);
  });

  it("drops it on a logout from the user menu button", async () => {
    const box = holdConversation();

    document.getElementById("logout-btn").click();
    await flush();

    expect(api.post).toHaveBeenCalledWith("/auth/logout", {});
    expect(view().childNodes.length).toBe(0);
    expectFreshChat(box);
  });

  // A changed password ends the session with endSession(): no logout or login event follows. /chat
  // can be the page on screen then, opened before the change was answered, so it is built again.
  it("drops it when endSession() ends the session, and /chat shows a fresh chat", async () => {
    const box = holdConversation();
    // What the /chat route does when it is run.
    router.dispatch.mockImplementationOnce(() => chat.attachStandalone());

    await auth.endSession();

    expect(input()).not.toBeNull();
    expect(input()).not.toBe(box);
    expect(document.querySelectorAll(".chat-msg-wrap").length).toBe(0);
    ask("a new user's question");
    expect(lastBody()).toEqual({ message: "a new user's question" });
  });

  it("leaves /chat empty when endSession() ends the session of a site that requires login", async () => {
    holdConversation();
    api.getConfig.mockReturnValue({ login_required: true, features: { rag_chat_enabled: true } });
    router.dispatch.mockClear();

    await auth.endSession();

    expect(view().childNodes.length).toBe(0);
    expect(router.dispatch).not.toHaveBeenCalled();
    api.getConfig.mockReturnValue({ features: { rag_chat_enabled: true } });
  });

  it("does not build the chat on endSession() while another page is on screen", async () => {
    holdConversation();
    router.currentPath.mockReturnValue("/help");

    await auth.endSession();

    expect(view().childNodes.length).toBe(0);
    router.currentPath.mockReturnValue("/chat");
  });
});
