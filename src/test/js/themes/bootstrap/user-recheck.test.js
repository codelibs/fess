// SPDX-License-Identifier: Apache-2.0
// Tests for the check auth.js makes of the signed-in user on an open page: another tab logged
// out or in as someone else, the session expired, or the server restarted.
//
// auth.js runs for real with api.js and router.js mocked. The module keeps its state and its
// window/document listeners, so there is one instance for the file: each test puts it into a
// state with probeMe().

import { describe, it, expect, vi, beforeAll, beforeEach, afterEach } from "vitest";
import { resetDom } from "../../helpers/dom.js";

vi.mock("../../../../main/webapp/themes/bootstrap/assets/api.js", () => ({
  get: vi.fn(),
  post: vi.fn(),
  getConfig: vi.fn(() => ({ features: {} })),
  setAuthenticated: vi.fn(),
  setCsrfToken: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/router.js", () => ({
  dropStaleEntry: vi.fn(),
  markLogout: vi.fn(),
  redirect: vi.fn(),
  currentPath: vi.fn(() => "/"),
}));

import * as api from "../../../../main/webapp/themes/bootstrap/assets/api.js";
import * as router from "../../../../main/webapp/themes/bootstrap/assets/router.js";
import { attach, probeMe, endSession, onPasswordChangeRequired } from "../../../../main/webapp/themes/bootstrap/assets/auth.js";

const ALICE = { user_id: "alice", name: "alice" };
const BOB = { user_id: "bob", name: "bob" };

/** Let queued microtasks and timers settle so a check in the background completes. */
const flush = () => new Promise((r) => setTimeout(r));

const deferred = () => {
  let resolve;
  const promise = new Promise((r) => { resolve = r; });
  return { promise, resolve };
};

/** Who the server's session belongs to: a user, or null for a guest. */
let session;
const me = (user) => (user ? { authenticated: true, user } : { authenticated: false });
const server = async (path) => (path === "/auth/me" ? me(session) : { csrf_token: "new-token" });
const requests = (path) => api.get.mock.calls.filter(([p]) => p === path).length;

const logins = vi.fn();
const logouts = vi.fn();
const headerName = () => document.getElementById("user-name")?.textContent;

const focus = () => window.dispatchEvent(new Event("focus"));
const searchAnswered = () => document.dispatchEvent(new CustomEvent("fess:search:after", { detail: {} }));
const pageShow = (persisted) => {
  const event = new Event("pageshow");
  Object.defineProperty(event, "persisted", { value: persisted });
  window.dispatchEvent(event);
};
let visibility = "visible";
const visibilityChange = (state) => {
  visibility = state;
  document.dispatchEvent(new Event("visibilitychange"));
};

/** The page as it is after a startup that found `user` (null for a guest). */
async function openPage(user) {
  resetDom();
  document.body.innerHTML = '<ul id="auth-controls"></ul>';
  session = user;
  await probeMe();
  vi.clearAllMocks();
}

beforeAll(async () => {
  Object.defineProperty(document, "visibilityState", { configurable: true, get: () => visibility });
  api.get.mockImplementation(server);
  resetDom();
  await attach();
  document.addEventListener("fess:auth:login", (ev) => logins(ev.detail));
  document.addEventListener("fess:auth:logout", (ev) => logouts(ev.detail));
});

beforeEach(async () => {
  api.get.mockReset().mockImplementation(server);
  api.post.mockReset();
  await openPage(ALICE);
});

afterEach(async () => {
  await flush();
  visibility = "visible";
});

describe("when the page asks who is signed in", () => {
  it.each([
    ["the page becomes visible", () => visibilityChange("visible")],
    ["the window gets the focus", focus],
    ["the page comes back from the back/forward cache", () => pageShow(true)],
    ["a search is answered", searchAnswered],
  ])("asks when %s", async (_name, trigger) => {
    session = null;

    trigger();
    await flush();

    expect(requests("/auth/me")).toBe(1);
    expect(document.getElementById("login-btn")).not.toBeNull();
  });

  it.each([
    ["the page is hidden", () => visibilityChange("hidden")],
    ["a page is shown for the first time", () => pageShow(false)],
  ])("does not ask when %s", async (_name, trigger) => {
    trigger();
    await flush();

    expect(requests("/auth/me")).toBe(0);
  });

  it("does not ask after a search of a guest", async () => {
    await openPage(null);

    searchAnswered();
    await flush();

    expect(requests("/auth/me")).toBe(0);
  });

  it("asks once while an answer is outstanding, and again afterwards", async () => {
    const answer = deferred();
    api.get.mockImplementation((path) => (path === "/auth/me" ? answer.promise : server(path)));

    focus();
    visibilityChange("visible");
    searchAnswered();
    await flush();
    expect(requests("/auth/me")).toBe(1);

    answer.resolve(me(ALICE));
    await flush();
    focus();
    await flush();
    expect(requests("/auth/me")).toBe(2);
  });
});

describe("what the page does with the answer", () => {
  it("changes nothing for the same user", async () => {
    const dropdown = document.getElementById("user-dropdown");

    focus();
    await flush();

    expect(requests("/ui/config")).toBe(0);
    expect(document.getElementById("user-dropdown")).toBe(dropdown);
    expect(logins).not.toHaveBeenCalled();
    expect(logouts).not.toHaveBeenCalled();
    expect(router.dropStaleEntry).not.toHaveBeenCalled();
  });

  it("changes nothing for a guest who is still a guest", async () => {
    await openPage(null);

    focus();
    await flush();

    expect(requests("/ui/config")).toBe(0);
    expect(logouts).not.toHaveBeenCalled();
  });

  it("takes a new token and then ends the previous user before showing the other one", async () => {
    session = BOB;
    const events = [];
    const record = (name) => () => events.push([name, headerName(), api.setCsrfToken.mock.calls.length]);
    logouts.mockImplementationOnce(record("logout"));
    logins.mockImplementationOnce(record("login"));

    focus();
    await flush();

    expect(api.setCsrfToken).toHaveBeenCalledWith("new-token");
    // As in this tab: a logout first, so that everything a logout drops goes.
    expect(events).toEqual([["logout", undefined, 1], ["login", "bob", 1]]);
    expect(logouts).toHaveBeenCalledWith({ background: true, loginFollows: true, heldBack: false });
    expect(logins).toHaveBeenCalledWith(BOB);
    expect(headerName()).toBe("bob");
    // What alice searched for is left if she logged out from her menu in the other tab.
    expect(router.dropStaleEntry).toHaveBeenCalledTimes(1);
  });

  it("shows a guest header and announces a logout made elsewhere", async () => {
    session = null;

    focus();
    await flush();

    expect(api.setCsrfToken).toHaveBeenCalledWith("new-token");
    expect(headerName()).toBeUndefined();
    expect(document.getElementById("login-btn")).not.toBeNull();
    expect(logouts).toHaveBeenCalledWith({ background: true, loginFollows: false, heldBack: false });
    expect(router.dropStaleEntry).toHaveBeenCalledTimes(1);
    expect(router.redirect).not.toHaveBeenCalled();
  });

  it("shows a login made elsewhere on a guest page, keeping the history entry", async () => {
    await openPage(null);
    session = BOB;

    focus();
    await flush();

    expect(headerName()).toBe("bob");
    expect(logins).toHaveBeenCalledWith(BOB);
    expect(logouts).not.toHaveBeenCalled();
    expect(router.dropStaleEntry).not.toHaveBeenCalled();
  });

  it("asks only once more when the search of the new user is answered", async () => {
    session = BOB;
    focus();
    await flush();
    vi.clearAllMocks();

    searchAnswered();
    await flush();

    expect(requests("/auth/me")).toBe(1);
    expect(requests("/ui/config")).toBe(0);
    expect(logins).not.toHaveBeenCalled();
  });

  it.each([
    ["a guest page", null],
    ["the same user's page", BOB],
  ])("leaves a session that has to change its password alone on %s", async (_name, user) => {
    await openPage(user);
    api.get.mockImplementation(async (path) =>
      (path === "/auth/me" ? { ...me(BOB), password_change_required: true } : server(path)));

    focus();
    await flush();

    expect(headerName()).toBe(user?.name);
    expect(requests("/ui/config")).toBe(0);
    expect(logins).not.toHaveBeenCalled();
    expect(logouts).not.toHaveBeenCalled();
    expect(router.dropStaleEntry).not.toHaveBeenCalled();
  });

  it("only drops the previous user when the session that has to change its password is somebody else's", async () => {
    api.get.mockImplementation(async (path) =>
      (path === "/auth/me" ? { ...me(BOB), password_change_required: true } : server(path)));

    focus();
    await flush();

    expect(headerName()).toBeUndefined();
    expect(document.getElementById("login-btn")).not.toBeNull();
    expect(logouts).toHaveBeenCalledExactlyOnceWith({ background: true, loginFollows: false, heldBack: true });
    expect(logins).not.toHaveBeenCalled();
    expect(router.dropStaleEntry).toHaveBeenCalledTimes(1);
    expect(api.post).not.toHaveBeenCalled();
  });

  it.each([
    ["the network is down", Object.assign(new Error("offline"), { name: "NetworkError" })],
    ["the server fails", Object.assign(new Error("boom"), { httpStatus: 500 })],
    ["the request is refused", Object.assign(new Error("no"), { httpStatus: 401, code: "auth_required" })],
  ])("changes nothing when %s", async (_name, error) => {
    api.get.mockRejectedValue(error);

    focus();
    await flush();

    expect(headerName()).toBe("alice");
    expect(logouts).not.toHaveBeenCalled();
  });
});

describe("when the page leaves the session alone", () => {
  it("does not ask while the login state is unknown", async () => {
    api.get.mockRejectedValueOnce(Object.assign(new Error("offline"), { name: "NetworkError" }));
    await probeMe();
    vi.clearAllMocks();

    focus();
    await flush();

    expect(requests("/auth/me")).toBe(0);
  });

  it("does not ask while the login dialog is open", async () => {
    document.body.insertAdjacentHTML("beforeend", '<div id="login-modal" class="show"></div>');
    session = null;

    focus();
    await flush();

    expect(requests("/auth/me")).toBe(0);
    expect(headerName()).toBe("alice");
  });

  it("ignores an answer that arrives after the login dialog opened", async () => {
    const answer = deferred();
    api.get.mockImplementation((path) => (path === "/auth/me" ? answer.promise : server(path)));
    focus();
    document.body.insertAdjacentHTML("beforeend", '<div id="login-modal" class="show"></div>');

    answer.resolve(me(null));
    await flush();

    expect(headerName()).toBe("alice");
    expect(logouts).not.toHaveBeenCalled();
  });

  it("ignores an answer that arrives after this tab ended the session itself", async () => {
    const answer = deferred();
    api.get.mockImplementation((path) => (path === "/auth/me" ? answer.promise : server(path)));
    focus();
    await endSession();

    answer.resolve(me(BOB));
    await flush();

    expect(headerName()).toBeUndefined();
    expect(logins).not.toHaveBeenCalled();
    // The token is the one endSession() took: the late answer asks for no other.
    expect(requests("/ui/config")).toBe(1);
  });

  it("ignores an answer that arrives after this tab signed in itself", async () => {
    await openPage(null);
    const answer = deferred();
    let checks = 0;
    api.get.mockImplementation((path) => (path === "/auth/me" && ++checks === 1 ? answer.promise : server(path)));
    focus();
    session = ALICE;
    await probeMe();

    answer.resolve(me(null));
    await flush();

    expect(headerName()).toBe("alice");
    expect(logouts).not.toHaveBeenCalled();
  });

  it("ignores the answer when this tab ended the session while the new token was on its way", async () => {
    const token = deferred();
    let configRequests = 0;
    api.get.mockImplementation((path) => (path === "/ui/config" && ++configRequests === 1 ? token.promise : server(path)));
    session = BOB;
    focus();
    await flush();
    await endSession();

    token.resolve({ csrf_token: "late-token" });
    await flush();

    expect(headerName()).toBeUndefined();
    expect(logins).not.toHaveBeenCalled();
  });

  it("does not ask while a logout from the user menu is under way", async () => {
    const logout = deferred();
    api.post.mockReturnValue(logout.promise);
    document.getElementById("logout-btn").click();
    session = null;

    focus();
    await flush();

    expect(requests("/auth/me")).toBe(0);
    logout.resolve({});
    await flush();
    expect(logouts).toHaveBeenCalledTimes(1);
    expect(logouts.mock.calls[0][0].fromUserMenu).toBe(true);
  });

  it("asks again after a logout from the user menu failed", async () => {
    vi.spyOn(window, "alert").mockImplementation(() => {});
    api.post.mockRejectedValue(Object.assign(new Error("boom"), { httpStatus: 500 }));
    document.getElementById("logout-btn").click();
    await flush();
    session = null;

    focus();
    await flush();

    expect(logouts).toHaveBeenCalledWith({ background: true, loginFollows: false, heldBack: false });
  });

  it("does not ask while a required password change is ending the session", async () => {
    const logout = deferred();
    api.post.mockReturnValue(logout.promise);
    const ended = onPasswordChangeRequired();
    session = null;

    focus();
    await flush();

    expect(requests("/auth/me")).toBe(0);
    logout.resolve({});
    await ended;
  });
});
