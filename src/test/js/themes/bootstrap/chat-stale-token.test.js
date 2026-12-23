// SPDX-License-Identifier: Apache-2.0
// Chat requests refused because the CSRF token went stale under the open page: the server drops
// the session's token on every login, so a login in another tab leaves this page with a token
// that no longer works.
//
// The real api.js, auth.js and chat.js run; only fetch is a stand-in for the server, which
// refuses a write whose token is not the session's current one.

import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import { resetDom, mountBody } from "../../helpers/dom.js";
import { jsonResponse, streamResponse, installFetch } from "../../helpers/net.js";

const ASSETS = "../../../../main/webapp/themes/bootstrap/assets/";

const ALICE = { user_id: "alice", name: "alice" };
const BOB = { user_id: "bob", name: "bob" };

/** Let queued microtasks and timers settle so requests and their answers complete. */
const flush = () => new Promise((r) => setTimeout(r));

const ok = (body) => jsonResponse({ response: { status: 0, ...body } });
const refused = (status, error) => jsonResponse({ response: { status: 9, error } }, { status });
const csrfRefusal = () => refused(403, { code: "forbidden", message: "invalid csrf token" });

/** The server's session: who it belongs to (null for a guest) and its CSRF token. */
let server;
/** An answer to /auth/me that replaces the server's own, or null. */
let answerMe;

async function handle(url, options) {
  const path = String(url).replace(/^api\/v2/, "");
  if (path.startsWith("/ui/config")) return ok({ csrf_token: server.token, features: { rag_chat_enabled: true } });
  if (path === "/auth/me") {
    if (answerMe) return answerMe();
    return ok(server.user ? { authenticated: true, user: server.user } : { authenticated: false });
  }
  if (options.headers["X-Fess-CSRF-Token"] !== server.token) return csrfRefusal();
  if (path === "/chat/stream") {
    return streamResponse(['event: chunk\ndata: {"content":"an answer"}\n\nevent: done\ndata: {"session_id":"sess-1"}\n\n']);
  }
  return ok({ cleared: true });
}

let fetchMock;
let chat;
let auth;

const sent = (path) => fetchMock.mock.calls.filter(([url]) => String(url) === "api/v2" + path);
const tokens = (path) => sent(path).map(([, options]) => options.headers["X-Fess-CSRF-Token"]);

const input = () => document.getElementById("standalone-chat-input");
const ask = async (q) => {
  input().value = q;
  input().dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", bubbles: true }));
  await flush();
};
const newChat = () => [...document.querySelectorAll(".card-header button")]
  .find((b) => b.textContent.includes("labels.chat_new_chat")).click();
const errorText = () => document.querySelector(".chat-error-banner span.flex-grow-1").textContent;
const userBubbles = () => document.querySelectorAll(".chat-msg-wrap.user").length;
const answers = () => [...document.querySelectorAll(".chat-msg.assistant")].map((e) => e.textContent.trim());

/** The chat page as `user` (null: a guest) opened it; then the session's token is replaced. */
async function openChat(user) {
  server = { user, token: "t1" };
  const api = await import(ASSETS + "api.js");
  auth = await import(ASSETS + "auth.js");
  chat = await import(ASSETS + "chat.js");
  await api.init();
  await auth.probeMe();
  mountBody('<div id="chat-view" hidden></div>');
  chat.attachStandalone();
  server.token = "t2";
  fetchMock.mockClear();
}

/** Hold back the answer to /auth/me; returns the function that gives it. */
function holdMe() {
  let release;
  const answer = new Promise((resolve) => { release = resolve; });
  answerMe = () => answer;
  return () => release(ok({ authenticated: true, user: ALICE }));
}

beforeEach(() => {
  vi.resetModules();
  resetDom();
  answerMe = null;
  fetchMock = installFetch(handle);
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("a question refused for a stale CSRF token", () => {
  it.each([
    ["the same user is still signed in", ALICE],
    ["a guest is still a guest", null],
  ])("is sent again with a new token when %s", async (_name, user) => {
    await openChat(user);

    await ask("a question");

    expect(tokens("/chat/stream")).toEqual(["t1", "t2"]);
    expect(sent("/chat/stream")[1][1].body).toBe(sent("/chat/stream")[0][1].body);
    expect(userBubbles()).toBe(1);
    expect(answers()).toEqual(["an answer"]);
    expect(errorText()).toBe("");
    expect(input().disabled).toBe(false);
  });

  it.each([
    ["another user is signed in now", () => { server.user = BOB; }],
    ["the user is signed out", () => { server.user = null; }],
    ["the server cannot say who is signed in", () => { answerMe = () => refused(500, { code: "internal_error" }); }],
  ])("is not sent again when %s", async (_name, change) => {
    await openChat(ALICE);
    change();

    await ask("a question");

    expect(sent("/chat/stream")).toHaveLength(1);
    expect(errorText()).toBe("error.server");
    expect(input().disabled).toBe(false);
  });

  it("is not sent again for a guest when the server cannot say who is signed in", async () => {
    await openChat(null);
    answerMe = () => refused(500, { code: "internal_error" });

    await ask("a question");

    expect(sent("/chat/stream")).toHaveLength(1);
    expect(errorText()).toBe("error.server");
  });

  it.each([
    ["another user is signed in now", () => { server.user = BOB; }, ["fess:auth:logout", "fess:auth:login"]],
    ["the user is signed out", () => { server.user = null; }, ["fess:auth:logout"]],
  ])("is not sent, and the page follows the session, when %s", async (_name, change, expected) => {
    await openChat(ALICE);
    const events = [];
    for (const type of ["fess:auth:logout", "fess:auth:login"]) {
      document.addEventListener(type, () => events.push(type), { once: true });
    }
    change();

    await ask("a question");

    expect(events).toEqual(expected);
    expect(sent("/chat/stream")).toHaveLength(1);
  });

  it("is not sent again while the session has to change its password", async () => {
    await openChat(ALICE);
    // The same user logged in again elsewhere and now has to change the password. The server
    // would refuse the request, and this page would end that session.
    answerMe = () => ok({ authenticated: true, user: ALICE, password_change_required: true });

    await ask("a question");

    expect(sent("/chat/stream")).toHaveLength(1);
    expect(errorText()).toBe("error.server");
  });

  it("shows no error on the previous user's page while it finds out who is signed in", async () => {
    await openChat(ALICE);
    let asked = 0;
    answerMe = () => (++asked === 1 ? ok({ authenticated: true, user: BOB }) : new Promise(() => {}));

    await ask("a question");

    expect(asked).toBe(2);
    expect(errorText()).toBe("");
  });

  it("is sent again only once", async () => {
    await openChat(ALICE);
    fetchMock.mockImplementation(async (url, options) =>
      (String(url) === "api/v2/chat/stream" ? csrfRefusal() : handle(url, options)));

    await ask("a question");

    expect(sent("/chat/stream")).toHaveLength(2);
    expect(errorText()).toBe("error.server");
    expect(input().disabled).toBe(false);
  });

  it.each([
    ["the chat permission gate", 403, { code: "forbidden", details: { reason: "chat_not_permitted" } }],
    ["a failure of the server", 500, { code: "internal_error" }],
    ["a required password change", 403, { code: "password_change_required" }],
  ])("is left alone when it is %s", async (_name, status, error) => {
    await openChat(ALICE);
    fetchMock.mockImplementation(async (url, options) =>
      (String(url) === "api/v2/chat/stream" ? refused(status, error) : handle(url, options)));

    await ask("a question");

    expect(sent("/chat/stream")).toHaveLength(1);
    expect(sent("/auth/me")).toHaveLength(0);
  });

  it.each([
    ["New chat is pressed", () => newChat()],
    ["the chat page is left", () => document.dispatchEvent(new CustomEvent("fess:route:change"))],
    ["the chat is dropped for another user", () => chat.reset()],
  ])("is not sent when %s while the page asks who is signed in", async (_name, cancel) => {
    await openChat(ALICE);
    const release = holdMe();
    await ask("a question");

    cancel();
    release();
    await flush();

    expect(sent("/chat/stream")).toHaveLength(1);
  });
});

describe("the deletion of a chat session refused for a stale CSRF token", () => {
  const SESSION = "/chat/sessions/sess-1";

  /** A conversation the server holds, and then New chat with the token replaced meanwhile. */
  async function clearConversation(change = () => {}) {
    await openChat(ALICE);
    server.token = "t1";
    await ask("a question");
    server.token = "t2";
    change();

    newChat();
    await flush();
  }

  it("is sent again with a new token", async () => {
    await clearConversation();

    expect(tokens(SESSION)).toEqual(["t1", "t2"]);
    expect(sent(SESSION)[1][1].method).toBe("DELETE");
  });

  it("is not sent again when another user is signed in now", async () => {
    await clearConversation(() => { server.user = BOB; });

    expect(sent(SESSION)).toHaveLength(1);
  });

  it("is not sent again when the server no longer holds the session", async () => {
    await clearConversation(() => fetchMock.mockImplementation(async (url, options) =>
      (String(url) === "api/v2" + SESSION ? refused(404, { code: "not_found" }) : handle(url, options))));

    expect(sent(SESSION)).toHaveLength(1);
    expect(sent("/auth/me")).toHaveLength(0);
  });

  it("gives up quietly when refused again", async () => {
    await clearConversation(() => fetchMock.mockImplementation(async (url, options) =>
      (String(url) === "api/v2" + SESSION ? csrfRefusal() : handle(url, options))));

    expect(sent(SESSION)).toHaveLength(2);
    expect(errorText()).toBe("");
  });
});
