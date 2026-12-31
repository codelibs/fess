// SPDX-License-Identifier: Apache-2.0
// What is left of a user once they are gone. The page is never reloaded and its views are only
// hidden, so whatever they hold stays readable in the developer tools unless it is taken out.
//
// The real app.js, auth.js, search.js, cache.js, chat.js, profile.js and router.js run against the
// shipped index.html; the server (api.js), the messages and the router's page load are replaced.
// main() runs once, so the cases share that page and each one opens it again for alice.
// Everything that belongs to alice carries the marker "zzalice".

import { describe, it, expect, vi, beforeAll, beforeEach } from "vitest";
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { resetDom, setLocation } from "../../helpers/dom.js";

vi.mock("../../../../main/webapp/themes/standard/assets/api.js", () => ({
  init: vi.fn(async () => {}),
  getConfig: vi.fn(() => null),
  get: vi.fn(async () => ({})),
  post: vi.fn(async () => ({})),
  put: vi.fn(async () => ({})),
  del: vi.fn(async () => ({})),
  sseStream: vi.fn(() => ({ abort() {} })),
  isAuthenticated: vi.fn(() => false),
  setAuthenticated: vi.fn(),
  getCsrfToken: vi.fn(() => ""),
  setCsrfToken: vi.fn(),
  url: vi.fn((path, params) => "api/v2" + path + "?" + new URLSearchParams(params || {}).toString()),
  ApiError: class extends Error {},
  NetworkError: class extends Error {},
}));
vi.mock("../../../../main/webapp/themes/standard/assets/i18n.js", () => ({
  init: vi.fn(async () => {}),
  t: (key, params) => {
    if (key === "page.search_title") return "{0} - Fess"; // search.js puts the query in
    return params ? key + " " + JSON.stringify(params) : key;
  },
  setPageTitle: (name) => { document.title = name ? "Search: " + name : "Fess"; },
  applyDom: () => {},
  languageLabel: (v) => v,
  getLocale: () => "en",
  pickLocale: () => "en",
}));
vi.mock("../../../../main/webapp/themes/standard/assets/router.js", async (importOriginal) => ({
  ...(await importOriginal()),
  redirect: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/standard/assets/help.js", () => ({ attach: vi.fn(async () => {}) }));

import * as api from "../../../../main/webapp/themes/standard/assets/api.js";
import * as auth from "../../../../main/webapp/themes/standard/assets/auth.js";
import * as chat from "../../../../main/webapp/themes/standard/assets/chat.js";
import * as router from "../../../../main/webapp/themes/standard/assets/router.js";
import * as search from "../../../../main/webapp/themes/standard/assets/search.js";

Object.defineProperty(document, "readyState", { configurable: true, get: () => "loading" });
const { main } = await import("../../../../main/webapp/themes/standard/assets/app.js");

const html = readFileSync(resolve(import.meta.dirname, "../../../../main/webapp/themes/standard/index.html"), "utf-8");

/** Let queued microtasks and timers settle so the async handlers complete. */
const flush = () => new Promise((r) => setTimeout(r));
const byId = (id) => document.getElementById(id);
const hidden = (id) => byId(id).hasAttribute("hidden");

const ALICE = { user_id: "zzalice", name: "zzalice-name" };
const BOB = { user_id: "bob", name: "bob" };

/** Who the server's session belongs to: a user, or null for a guest. */
let session;
/** The /ui/config the page holds: the one of the session at the last api.init(). */
let config = null;
let authenticated = false;
/** Requests answered by the test instead of at once: path prefix -> the pending answers. */
let held;
/** What alice's config and searches hold beyond the usual, where a case needs it. */
let aliceDefaults = {};
let noHits = false;

const isAlice = () => session?.user_id === ALICE.user_id;

function configOf(user) {
  const alice = user?.user_id === ALICE.user_id;
  return {
    features: { popular_word: true, user_tag: true, rag_chat_enabled: true, search_export: true, display_label_type: true },
    label_options: alice ? [{ value: "lbl", name: "zzalice-label" }] : [],
    default_label_values: [],
    num_options: [10, 20],
    sort_options: [],
    lang_options: [],
    facet_views: [],
    result_link_schemes: ["https"],
    ...(alice ? aliceDefaults : {}),
  };
}

/** A /search answer for whoever holds the session. */
function searchEnv() {
  const who = isAlice() ? "zzalice" : session?.user_id || "guest";
  return {
    query_id: who + "-qid",
    record_count: 1,
    start_record_number: 1,
    end_record_number: 1,
    page_number: 1,
    page_numbers: ["1", "2"],
    next_page: true,
    data: [{
      doc_id: who + "-doc",
      title: who + "-title",
      url: "https://ex.com/" + who,
      digest: who + "-digest",
      has_cache: "true",
      tags: isAlice() ? [{ value: "tv1", name: "zzalice-tag", mine: true }] : [],
    }],
    facet_field: isAlice() ? [{ name: "label", result: [{ value: "lbl", count: 1 }] }] : [],
    facet_query: [],
    ...(noHits ? { data: [], record_count: 0 } : {}),
  };
}

function answer(path) {
  const alice = isAlice();
  if (path === "/auth/me") return session ? { authenticated: true, user: session } : { authenticated: false };
  if (path === "/search") return searchEnv();
  if (path === "/labels") return { labels: alice ? [{ value: "lbl", label: "zzalice-label" }] : [] };
  if (path === "/related-queries") return { queries: alice ? ["zzalice-related"] : [] };
  if (path === "/related-content") return { content: alice ? "<p>zzalice-content</p>" : "" };
  if (path === "/popular-words") return { popular_words: alice ? ["zzalice-word"] : [] };
  if (path === "/tags") return { tags: alice ? [{ id: "1", value: "tv1", name: "zzalice-mytag" }] : [] };
  if (path.startsWith("/documents/")) return { tags: alice ? [{ id: "1", value: "tv1", name: "zzalice-tag", mine: true }] : [] };
  if (path.startsWith("/cache/")) {
    return { doc_id: "d1", url: "https://ex.com/zzalice", content: "<html><body>zzalice-cached</body></html>" };
  }
  if (path === "/search-history") return { data: [] };
  return { csrf_token: "t" };
}

/** Hold the requests for `path` until release(); each keeps the answer of the session that made it. */
function hold(path) {
  held[path] = [];
  return {
    release: async () => {
      held[path].forEach((send) => send());
      delete held[path];
      await flush();
    },
  };
}

/** Everything of alice's that is still in the page. */
function leftovers() {
  const found = (document.body.innerHTML.match(/zzalice[-\w]*/g) || []).slice();
  document.querySelectorAll("input, textarea").forEach((input) => {
    if (input.value.includes("zzalice")) found.push("value of #" + input.id);
  });
  if (document.title.includes("zzalice")) found.push("title");
  if (JSON.stringify(search._state).includes("zzalice")) found.push("search state");
  return found;
}

async function go(path, opts) {
  router.navigate(path, opts);
  await flush();
}

/** The page as alice finds it at `path`. */
async function open(path) {
  session = ALICE;
  held = {};
  await auth.probeMe();
  await api.init();
  chat.reset();
  sessionStorage.clear();
  await go(path);
}

/** Alice searches, opens a cached copy and her tags: every view holds something of hers. */
async function useThePage() {
  await open("search?q=zzalice-query");
  byId("my-tags-toggle").click();
  await flush();
  await go("cache/?docId=d1");
  expect(byId("cache-view").querySelector("iframe").srcdoc).toContain("zzalice-cached");
  await go("search?q=zzalice-query");
  expect(byId("results").textContent).toContain("zzalice-title");
  expect(byId("my-tags-panel").textContent).toContain("zzalice-mytag");
}

/** `user` is signed in by now (null: nobody is); come back to this tab. */
async function returnToTab(user) {
  session = user;
  window.dispatchEvent(new Event("focus"));
  await flush();
}

describe("the previous user's data once the signed-in user has changed", () => {
  beforeAll(async () => {
    resetDom();
    setLocation("/");
    document.body.innerHTML = new DOMParser().parseFromString(html, "text/html").body.innerHTML;
    api.init.mockImplementation(async () => { config = configOf(session); });
    api.getConfig.mockImplementation(() => config);
    api.isAuthenticated.mockImplementation(() => authenticated);
    api.setAuthenticated.mockImplementation((value) => { authenticated = value; });
    api.get.mockImplementation((path) => {
      const env = answer(path);
      const prefix = Object.keys(held || {}).find((p) => path.startsWith(p));
      if (!prefix) return Promise.resolve(env);
      return new Promise((res) => held[prefix].push(() => res(env)));
    });
    vi.stubGlobal("bootstrap", { Modal: { getOrCreateInstance: () => ({ show() {}, hide() {} }) } });
    session = ALICE;
    held = {};
    await main();
  });
  beforeEach(() => {
    localStorage.clear();
    aliceDefaults = {};
    noHits = false;
    api.post.mockImplementation(async () => ({}));
  });

  it("is gone after a logout from their menu in another tab", async () => {
    await useThePage();
    router.markLogout();

    await returnToTab(null);

    expect(hidden("home-view")).toBe(false);
    expect(leftovers()).toEqual([]);
  });

  it("is gone when another user has taken over", async () => {
    await useThePage();
    router.markLogout();

    await returnToTab(BOB);

    expect(leftovers()).toEqual([]);
  });

  it("is gone from the hidden views of a session that ended, and the search runs again", async () => {
    await useThePage();

    await returnToTab(null);

    // The conditions stay: the address still has them and the guest's search runs from it.
    expect(location.search).toBe("?q=zzalice-query");
    expect(byId("query").value).toBe("zzalice-query");
    expect(byId("results").textContent).toContain("guest-title");
    expect(byId("results").textContent).not.toContain("zzalice-title");
    expect(byId("cache-view").innerHTML).toBe("");
    expect(byId("my-tags-panel")).toBeNull();
    expect(byId("labelSearchOption").textContent).toBe("");
  });

  it("is gone when the session ended on a page that does not search", async () => {
    await useThePage();
    await go("help");

    await returnToTab(null);

    expect(byId("results").innerHTML).toBe("");
    expect(byId("query").value).toBe("");
    // The address bar is all that still names the search (the "Advanced" link is made from it).
    expect(leftovers()).toEqual([]);
  });

  it("does not name the previous user's tag on a filter badge", async () => {
    await open("search?q=report&fields.tag=tv1");
    expect(byId("active-chips").textContent).toContain("zzalice-tag");

    await returnToTab(null);

    expect(byId("active-chips").textContent).toContain("tv1");
    expect(byId("active-chips").textContent).not.toContain("zzalice");
  });

  it("does not learn the previous user's tag from a tag editor that answers late", async () => {
    await open("search?q=report");
    const tags = hold("/documents/");
    byId("results").querySelector(".tag-add-btn").click();
    await flush();

    await returnToTab(null);
    await tags.release();
    await go("search?q=report&fields.tag=tv1");

    expect(byId("active-chips").textContent).toContain("tv1");
    expect(byId("active-chips").textContent).not.toContain("zzalice");
  });

  it("does not name the document the previous user asked about", async () => {
    await open("help");
    await go("chat?doc_id=d1", { state: { docTitle: "zzalice-doc-title" } });
    expect(byId("chat-view").textContent).toContain("zzalice-doc-title");

    await returnToTab(null);

    expect(hidden("chat-view")).toBe(false);
    expect(byId("chat-view").innerHTML).not.toContain("zzalice");
    expect(history.state?.docTitle).toBeUndefined();
  });

  it("does not come back with a cached copy that answers late", async () => {
    await open("help");
    const cache = hold("/cache/");
    await go("cache/?docId=d1");
    await go("help");
    router.markLogout();

    await returnToTab(null);
    await cache.release();

    expect(leftovers()).toEqual([]);
  });

  it("does not come back with popular words that answer late", async () => {
    await open("help");
    const words = hold("/popular-words");
    await go("./");
    await go("help");

    await returnToTab(null);
    await words.release();

    expect(byId("home-popular-words").textContent).not.toContain("zzalice");
  });

  it("is gone after a password change ended the session, the profile page staying as it is", async () => {
    await useThePage();
    await go("profile");

    session = null;
    await auth.endSession();
    await flush();

    expect(byId("password-form")).not.toBeNull();
    expect(byId("results").innerHTML).toBe("");
    expect(byId("cache-view").innerHTML).toBe("");
    expect(leftovers()).toEqual([]);

    // The guest closes the login dialog and goes on: nothing is drawn again from what alice's page held.
    await go("./");
    await go("search?q=report");
    expect(leftovers()).toEqual([]);
  });

  // /chat is built again for the guest as soon as the session ends, before the guest's config is here.
  it.each([["is fetched", false], ["cannot be fetched", true]])(
    "does not offer the previous user's labels on /chat when the guest's config %s", async (_, fails) => {
      await open("chat");
      expect(byId("chat-view").textContent).toContain("zzalice-label");

      session = null;
      if (fails) api.init.mockImplementationOnce(async () => { throw new Error("offline"); });
      const ended = auth.endSession();
      // Right away, while the config is still on its way.
      expect(byId("chat-view").innerHTML).not.toContain("zzalice");
      await ended;
      await flush();

      expect(byId("chat-view").innerHTML).not.toContain("zzalice");
      // Nor is anything drawn from them on the next visit.
      await go("help");
      await go("chat");
      expect(leftovers()).toEqual([]);
    });

  it("does not draw the previous user's labels again after a logout whose config fetch fails", async () => {
    await open("search?q=report");
    api.init.mockImplementationOnce(async () => { throw new Error("offline"); });
    api.init.mockClear();

    await returnToTab(null);
    expect(api.init).toHaveBeenCalled();
    expect(leftovers()).toEqual([]);

    await go("advance");
    await go("chat");
    await go("./");
    expect(leftovers()).toEqual([]);
  });

  // The password change can be answered after the profile page was left: what is on screen then was
  // emptied too, and has to be built for the guest.
  it.each([
    ["advance", "advance-view", "public-label"],
    ["search?q=report", "results", "guest-title"],
    ["chat", "chat-view", "public-label"],
    ["help", "labelSearchOption", "public-label"],
  ])("builds %s for the guest when a password change is answered there", async (path, id, expected) => {
    await open(path);
    session = null;
    api.init.mockImplementationOnce(async () => {
      config = { ...configOf(null), label_options: [{ value: "pub", name: "public-label" }] };
    });

    await auth.endSession();
    await flush();

    expect(byId(id).textContent).toContain(expected);
    expect(leftovers()).toEqual([]);
  });

  // Nothing is fetched or drawn again here: the page leaves for the identity provider's logout.
  it("leaves nothing of the previous user's page or defaults when no new page follows", async () => {
    aliceDefaults = { default_label_values: ["lbl"], default_sort: "last_modified.desc" };
    noHits = true;
    await open("help");
    await go("search?q=zzalice-query");
    expect(byId("empty-did-not-match").textContent).toContain("zzalice");
    await go("./"); // the top page takes her default labels and sort
    expect(search._state.sort).toBe("last_modified.desc");
    api.post.mockImplementation(async () => ({ redirect_url: "https://idp.example.com/logout" }));
    session = null;

    byId("logout-btn").click();
    await flush();

    expect(leftovers()).toEqual([]);
    expect(search._state.fields).toEqual({});
    expect(search._state.sort).toBe("");
  });

  it("does not leave the previous search in the title behind a login gate", async () => {
    await open("search?q=zzalice-query");
    expect(document.title).toContain("zzalice-query");
    api.init.mockImplementationOnce(async () => { config = { ...configOf(null), login_required: true }; });

    await returnToTab(null);

    expect(document.title).not.toContain("zzalice");
  });

  it("is gone when somebody else signs in over a session that ended under the page", async () => {
    await useThePage();
    // The session has ended without the page noticing, and the next user signs in in its dialog.
    session = BOB;
    api.post.mockImplementation(async (path) => (path === "/auth/login" ? { user: BOB, csrf_token: "t2" } : {}));
    byId("login-modal").dispatchEvent(new Event("show.bs.modal"));
    byId("login-username").value = "bob";
    byId("login-password").value = "secret";

    byId("login-form").dispatchEvent(new Event("submit", { cancelable: true }));
    await flush();

    expect(byId("results").textContent).toContain("bob-title");
    expect(byId("cache-view").innerHTML).toBe("");
    expect(byId("my-tags-panel")).toBeNull();
  });

  it("is gone before the page leaves for the identity provider's logout", async () => {
    await useThePage();
    api.post.mockImplementation(async () => ({ redirect_url: "https://idp.example.com/logout" }));
    session = null;

    byId("logout-btn").click();
    await flush();

    expect(router.redirect).toHaveBeenCalledWith("https://idp.example.com/logout", { replace: true });
    expect(byId("results").innerHTML).toBe("");
    expect(byId("cache-view").innerHTML).toBe("");
    expect(byId("query").value).toBe("");
  });
});
