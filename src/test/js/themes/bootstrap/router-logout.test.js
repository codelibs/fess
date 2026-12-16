// SPDX-License-Identifier: Apache-2.0
// History entries written before a logout from the user menu: their address holds what the
// user who left had searched for, so Back must not run or show them again.

import { describe, it, expect, beforeEach, afterEach, vi } from "vitest";
import { readFileSync, readdirSync } from "node:fs";
import { resolve } from "node:path";
import { resetDom } from "../../helpers/dom.js";

const ASSETS = resolve(import.meta.dirname, "../../../../main/webapp/themes/bootstrap/assets");
const ROUTER = "../../../../main/webapp/themes/bootstrap/assets/router.js";

/** A router as a newly loaded page has it: no routes, no listeners. */
async function load() {
  vi.resetModules();
  return import(ROUTER);
}

/** Let the history traversal jsdom queued fire popstate. */
async function back() {
  const done = new Promise((r) => window.addEventListener("popstate", r, { once: true }));
  history.back();
  await done;
}

/** Stand in for location.reload, which jsdom does not carry out. */
function stubReload() {
  const real = window.location;
  const reload = vi.fn();
  vi.stubGlobal("location", {
    get pathname() { return real.pathname; },
    get search() { return real.search; },
    get origin() { return real.origin; },
    reload,
  });
  return reload;
}

beforeEach(() => {
  resetDom();
  localStorage.clear();
  history.replaceState(null, "", "/");
});
afterEach(() => vi.unstubAllGlobals());

describe("an entry from before a logout", () => {
  it("is replaced by the top page when Back reaches it", async () => {
    const r = await load();
    const seen = [];
    r.register(() => true, (p) => seen.push(p));
    r.attach();
    r.navigate("search?q=secret");
    r.navigate("search?q=other");
    r.markLogout();
    seen.length = 0;
    const reload = stubReload();
    await back();
    expect(window.history.state).toEqual({ logoutCount: 1 });
    expect(location.pathname + location.search).toBe("/");
    expect(reload).toHaveBeenCalled();
    expect(seen).toEqual([]);
  });

  it("is replaced before anything reads the address of a page loaded on it", async () => {
    const first = await load();
    first.navigate("search?q=secret");
    first.markLogout();
    await load();
    expect(location.pathname + location.search).toBe("/");
  });

  it("is replaced when the page comes back from the back/forward cache", async () => {
    const r = await load();
    r.attach();
    r.navigate("search?q=secret");
    r.markLogout();
    const reload = stubReload();
    window.dispatchEvent(Object.assign(new Event("pageshow"), { persisted: true }));
    expect(location.search).toBe("");
    expect(reload).toHaveBeenCalled();
  });
});

describe("an entry written since the last logout", () => {
  it("runs as before when Back reaches it", async () => {
    const r = await load();
    r.markLogout();
    const seen = [];
    r.register(() => true, (p) => seen.push(p));
    r.attach();
    r.navigate("search?q=mine", { state: { docTitle: "T" } });
    r.navigate("help");
    seen.length = 0;
    await back();
    expect(location.search).toBe("?q=mine");
    expect(history.state).toEqual({ docTitle: "T", logoutCount: 1 });
    expect(seen).toEqual(["/search"]);
  });

  it("is what an address typed or linked after a logout becomes", async () => {
    const first = await load();
    first.markLogout();
    history.pushState(null, "", "/search?q=typed");
    await load();
    expect(location.search).toBe("?q=typed");
    expect(history.state).toEqual({ logoutCount: 1 });
  });
});

describe("history writers", () => {
  it("all stamp the entry they write", () => {
    const unstamped = readdirSync(ASSETS)
      .filter((f) => f.endsWith(".js"))
      .flatMap((f) => readFileSync(resolve(ASSETS, f), "utf-8").split("\n")
        .filter((line) => !/^\s*(\/\/|\*)/.test(line))
        .flatMap((line) => line.match(/history\.(push|replace)State\(\s*[^,)]+/g) || [])
        .filter((call) => !/State\(\s*(router\.)?historyState\(|State\(\s*state$|State\(\s*history\.state/.test(call))
        .map((call) => f + ": " + call));
    expect(unstamped).toEqual([]);
  });
});
