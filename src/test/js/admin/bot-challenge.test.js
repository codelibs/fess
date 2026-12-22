// SPDX-License-Identifier: Apache-2.0
import { describe, it, expect, beforeEach, afterEach, vi } from "vitest";
import challengeSource from "../../../main/webapp/js/bot-challenge.js?raw";

// The shipped file is a plain script that uses the globals of the page; run it as the page does.
const run = (source) => (0, window.eval)(source);

// What BotChallengeFilter writes: the data of the challenge, and the texts in the language of the browser.
function page(extra = {}) {
  const attributes = { challenge: "c1.test", bits: "0", verify: "/bot-challenge/verify", ...extra };
  const data = Object.entries(attributes).map(([k, v]) => ` data-${k}="${v}"`).join("");
  document.documentElement.innerHTML = `<head></head><body${data}><noscript>JavaScript is required to continue.</noscript></body>`;
}

const settled = () => new Promise((resolve) => setTimeout(resolve, 20));

describe("bot-challenge.js", () => {
  beforeEach(() => {
    vi.stubGlobal("fetch", vi.fn(() => new Promise(() => {})));
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    document.documentElement.innerHTML = "<head></head><body></body>";
  });

  it("says in the language of the page that it is checking the browser, while it computes", async () => {
    page({ checking: "ブラウザを確認しています...", failed: "確認に失敗しました。" });
    run(challengeSource);
    await settled();
    const status = document.querySelector("body > p[role=status]");
    expect(status).not.toBeNull();
    expect(status.textContent).toBe("ブラウザを確認しています...");
    expect(fetch).toHaveBeenCalledTimes(1);
  });

  it("says in the language of the page that the check failed, when the server refuses the answer", async () => {
    page({ checking: "ブラウザを確認しています...", failed: "確認に失敗しました。" });
    fetch.mockResolvedValue({ ok: false });
    run(challengeSource);
    await settled();
    expect(document.body.textContent).toBe("確認に失敗しました。");
  });

  it("says so too when the answer cannot be sent", async () => {
    page({ failed: "Échec de la vérification." });
    fetch.mockRejectedValue(new Error("offline"));
    run(challengeSource);
    await settled();
    expect(document.body.textContent).toBe("Échec de la vérification.");
  });

  it("shows the texts of the page as text, never as markup", async () => {
    page({ checking: "&lt;b&gt;checking&lt;/b&gt;", failed: "&lt;i&gt;failed&lt;/i&gt;" });
    fetch.mockResolvedValueOnce({ ok: false });
    run(challengeSource);
    expect(document.body.querySelector("b")).toBeNull();
    expect(document.body.textContent).toContain("<b>checking</b>");
    await settled();
    expect(document.body.querySelector("i")).toBeNull();
    expect(document.body.textContent).toBe("<i>failed</i>");
  });

  it("falls back to English for a page that carries no texts", async () => {
    page();
    fetch.mockResolvedValueOnce({ ok: false });
    run(challengeSource);
    expect(document.body.textContent).toContain("Checking your browser...");
    await settled();
    expect(document.body.textContent).toBe("Verification failed.");
  });

  it("reloads the page once the server has accepted the answer", async () => {
    page({ checking: "Checking" });
    const reload = vi.fn();
    vi.stubGlobal("location", { reload });
    fetch.mockResolvedValue({ ok: true });
    run(challengeSource);
    await settled();
    expect(reload).toHaveBeenCalledTimes(1);
  });
});
