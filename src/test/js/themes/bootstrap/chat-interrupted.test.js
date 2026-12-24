// SPDX-License-Identifier: Apache-2.0
// What the chat view looks like after an answer did not arrive as planned: the chat page was left
// while the answer streamed, the request was refused before the stream, or the server reported an
// error event. Also the accessible name of the copy button.
//
// The real chat.js, auth.js, i18n.js (with the shipped English bundle), format.js and markdown.js
// run; api.js is a double that hands each stream to the test.

import { describe, it, expect, beforeEach, afterEach, vi } from "vitest";
import { readFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { resetDom, mountBody } from "../../helpers/dom.js";
import { jsonResponse } from "../../helpers/net.js";

const ASSETS = "../../../../main/webapp/themes/bootstrap/assets/";

const apiMock = vi.hoisted(() => ({
  getConfig: vi.fn(),
  get: vi.fn(),
  del: vi.fn(),
  sseStream: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/api.js", () => apiMock);

// fileURLToPath gets the URL as a string: under jsdom the global URL is a foreign class.
const en = JSON.parse(readFileSync(resolve(dirname(fileURLToPath(import.meta.url)),
  "../../../../main/webapp/themes/bootstrap/i18n/messages.en.json"), "utf-8"));

let abort;
let showLogin;

beforeEach(() => {
  vi.resetModules();
  resetDom();
  abort = vi.fn();
  showLogin = vi.fn();
  apiMock.getConfig.mockReset().mockReturnValue({ features: { rag_chat_enabled: true } });
  apiMock.get.mockReset();
  apiMock.del.mockReset().mockResolvedValue({ cleared: true });
  apiMock.sseStream.mockReset().mockReturnValue({ abort });
  vi.stubGlobal("fetch", vi.fn(async () => jsonResponse(en)));
  vi.stubGlobal("bootstrap", { Modal: { getOrCreateInstance: vi.fn(() => ({ show: showLogin })) } });
});
afterEach(() => {
  vi.unstubAllGlobals();
});

const VIEWS = {
  standalone: {
    body: '<div id="chat-view" hidden></div><div id="login-modal"></div>',
    attach: (chat) => chat.attachStandalone(),
    input: "standalone-chat-input",
    send: "#standalone-send-btn",
    progress: ".chat-progress-wrap",
  },
  inline: {
    body: '<div id="chat-column" class="d-none"></div><div id="login-modal"></div>',
    attach: (chat) => chat.attachInline(),
    input: "chat-input-inline",
    send: '#chat-form-inline button[type="submit"]',
    progress: null, // the bundled sidebar does not hide its phase text; the app does not mount it
  },
};

/** Mount one of the two chat views and return the things a test looks at. */
async function mount(view) {
  const i18n = await import(ASSETS + "i18n.js");
  await i18n.init("en");
  const chat = await import(ASSETS + "chat.js");
  mountBody(view.body);
  view.attach(chat);
  const input = () => document.getElementById(view.input);
  return {
    input,
    send: () => document.querySelector(view.send),
    status: () => document.querySelector(".chat-status-lozenge").textContent,
    progress: () => document.querySelector(view.progress),
    errorText: () => document.querySelector(".chat-error-banner span.flex-grow-1").textContent,
    questions: () => [...document.querySelectorAll(".chat-msg.user")].map((e) => e.textContent),
    answers: () => [...document.querySelectorAll(".chat-msg.assistant")].map((e) => e.textContent.trim()),
    note: () => document.querySelector(".chat-status-line:not(.d-none)")?.textContent ?? "",
    ask(q) {
      input().value = q;
      input().dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", bubbles: true }));
    },
    emit: (type, data) => apiMock.sseStream.mock.calls.at(-1)[2]({ type, data }),
    fail: (err) => apiMock.sseStream.mock.calls.at(-1)[3](err),
  };
}

const leave = () => document.dispatchEvent(new CustomEvent("fess:route:change", { detail: { path: "/help" } }));

describe.each(Object.entries(VIEWS))("%s chat left while the answer streams", (_name, view) => {
  it("is usable again: input, send button, status and progress", async () => {
    const page = await mount(view);
    page.ask("a question");
    page.emit("phase", { phase: "search", status: "start", keywords: "k" });
    expect(page.input().disabled).toBe(true);
    expect(page.status()).toBe(en["labels.chat_status_thinking"]);

    leave();

    expect(abort).toHaveBeenCalledTimes(1);
    expect(page.input().disabled).toBe(false);
    expect(page.send().disabled).toBe(false);
    expect(page.status()).toBe(en["labels.chat_status_ready"]);
    if (view.progress) expect(page.progress().classList.contains("d-none")).toBe(true);
    // Nothing of the answer had arrived: its "thinking" bubble goes, the question stays.
    expect(page.answers()).toEqual([]);
    expect(page.questions()).toEqual(["a question"]);

    page.ask("another question");
    expect(apiMock.sseStream).toHaveBeenCalledTimes(2);
  });

  it("keeps the part of the answer that had arrived and says it is incomplete", async () => {
    const page = await mount(view);
    page.ask("a question");
    page.emit("chunk", { content: "The first half" });

    leave();

    expect(page.answers()).toEqual(["The first half"]);
    expect(page.note()).toBe(en["labels.chat_warning_generic"]);
    expect(page.input().disabled).toBe(false);
  });
});

describe("a route change with no answer under way", () => {
  it("leaves a finished answer alone", async () => {
    const page = await mount(VIEWS.standalone);
    page.ask("a question");
    page.emit("chunk", { content: "All of it" });
    page.emit("done", { session_id: "s1" });

    leave();

    expect(abort).not.toHaveBeenCalled();
    expect(page.answers()).toEqual(["All of it"]);
    expect(page.note()).toBe("");
  });
});

describe("a question refused before the stream", () => {
  it.each([
    ["the per-user rate limit", { code: "rate_limited" }],
    ["the concurrent request limit", { code: "rate_limited", details: { reason: "concurrent_limit" } }],
    ["a rate limit answered without the envelope", { code: "HTTP_ERROR" }],
  ])("asks the user to slow down for %s", async (_name, error) => {
    const page = await mount(VIEWS.standalone);
    page.ask("a question");

    page.fail({ ...error, httpStatus: 429 });

    expect(page.errorText()).toBe(en["error.rate_limit"]);
    expect(page.input().disabled).toBe(false);
  });
});

describe("an auth_error event: the server's credentials for the AI model were refused", () => {
  it.each(Object.entries(VIEWS))("%s chat reports a setup problem and asks for no login", async (_name, view) => {
    const page = await mount(view);
    page.ask("a question");

    page.emit("error", { error_code: "auth_error" });

    expect(showLogin).not.toHaveBeenCalled();
    expect(page.errorText()).toBe("The chat service is not set up correctly. Please contact your administrator.");
    expect(page.input().disabled).toBe(false);
  });
});

describe("the copy button of an answer", () => {
  it("is named after what it does, not after the result", async () => {
    const page = await mount(VIEWS.standalone);
    page.ask("a question");

    expect(document.querySelector(".chat-copy-btn").getAttribute("aria-label")).toBe("Copy");
    expect(document.querySelector(".chat-copy-btn").textContent.trim()).toBe("");
  });
});
