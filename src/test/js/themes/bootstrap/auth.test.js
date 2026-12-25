// SPDX-License-Identifier: Apache-2.0
// Executable tests for the bootstrap theme auth.js.
//
// api.js is mocked so config and network are driven per test; the real i18n.js
// and format.js are used. The real i18n.t() returns the requested key unchanged
// (messages are empty without init), so the tests assert exact i18n keys.
//
// Silent catches in the source mean behaviour is only observable through side
// effects (api.setAuthenticated / api.setCsrfToken calls, DOM mutations, and
// dispatched CustomEvents); the assertions target those.

import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";

vi.mock("../../../../main/webapp/themes/bootstrap/assets/api.js", () => ({
  get: vi.fn(),
  post: vi.fn(),
  getConfig: vi.fn(),
  setAuthenticated: vi.fn(),
  setCsrfToken: vi.fn(),
  ApiError: class extends Error {},
  NetworkError: class extends Error {},
}));

vi.mock("../../../../main/webapp/themes/bootstrap/assets/router.js", () => ({
  historyState: vi.fn((s) => ({ ...s })),
  markLogout: vi.fn(),
  redirect: vi.fn(),
  currentPath: vi.fn(() => "/"),
}));

import * as api from "../../../../main/webapp/themes/bootstrap/assets/api.js";
import * as router from "../../../../main/webapp/themes/bootstrap/assets/router.js";
import {
  isLoginLinkEnabled,
  buildUserDropdown,
  buildLoginLink,
  rotateCsrf,
  probeMe,
  attach,
  getCurrentUser,
  isLoginRequired,
  isLoginGateClosed,
  promptLogin,
  endSession,
  isSessionGone,
  isSessionEnded,
  isCsrfRefusal,
  localizePasswordError,
  isPasskeyEnabled,
  isPasskeyLoginAvailable,
  isPasskeyCancel,
  toPasskeyRequestOptions,
  toPasskeyCreationOptions,
  passkeyCredentialToJson,
  onPasswordChangeRequired,
} from "../../../../main/webapp/themes/bootstrap/assets/auth.js";
import { resetDom } from "../../helpers/dom.js";
import { installFetch, jsonResponse } from "../../helpers/net.js";

/** Let queued microtasks/timers settle so async submit handlers complete. */
const flush = () => new Promise((r) => setTimeout(r));

beforeEach(() => {
  resetDom();
  vi.clearAllMocks();
  // Default: no config unless a test overrides it.
  api.getConfig.mockReturnValue(null);
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("isLoginLinkEnabled", () => {
  it("returns true when getConfig() is null (missing config)", () => {
    api.getConfig.mockReturnValue(null);
    expect(isLoginLinkEnabled()).toBe(true);
  });

  it("returns true when config has no features ({})", () => {
    api.getConfig.mockReturnValue({});
    expect(isLoginLinkEnabled()).toBe(true);
  });

  it("returns false only when login_link === false", () => {
    api.getConfig.mockReturnValue({ features: { login_link: false } });
    expect(isLoginLinkEnabled()).toBe(false);
  });

  it("returns true for a truthy login_link value (e.g. an SSO URL)", () => {
    api.getConfig.mockReturnValue({ features: { login_link: "/sso" } });
    expect(isLoginLinkEnabled()).toBe(true);
  });
});

describe("buildUserDropdown", () => {
  it("renders the toggle (#userMenu) and always a #logout-btn", () => {
    const w = buildUserDropdown({ name: "Al" });
    expect(w.querySelector("#userMenu")).not.toBeNull();
    expect(w.querySelector("#logout-btn")).not.toBeNull();
    // Detached node: not attached to the live document.
    expect(w.isConnected).toBe(false);
  });

  it("uses user.name for #user-name", () => {
    const w = buildUserDropdown({ name: "Al", username: "ignored" });
    expect(w.querySelector("#user-name").textContent).toBe("Al");
  });

  it("falls back name -> username -> user_id -> empty string", () => {
    expect(buildUserDropdown({ username: "u1" }).querySelector("#user-name").textContent).toBe("u1");
    expect(buildUserDropdown({ user_id: "uid7" }).querySelector("#user-name").textContent).toBe("uid7");
    expect(buildUserDropdown({}).querySelector("#user-name").textContent).toBe("");
  });

  it("includes the profile item unless editable === false", () => {
    expect(buildUserDropdown({ name: "Al" }).querySelector('a[href="profile"]')).not.toBeNull();
    expect(buildUserDropdown({ name: "Al", editable: true }).querySelector('a[href="profile"]')).not.toBeNull();
    expect(buildUserDropdown({ name: "Al", editable: false }).querySelector('a[href="profile"]')).toBeNull();
  });

  it("includes the admin item only when admin === true", () => {
    expect(buildUserDropdown({ name: "Al", admin: true }).querySelector('a[href="admin/"]')).not.toBeNull();
    // Truthy-but-not-true values do not qualify (strict ===).
    expect(buildUserDropdown({ name: "Al", admin: 1 }).querySelector('a[href="admin/"]')).toBeNull();
    expect(buildUserDropdown({ name: "Al" }).querySelector('a[href="admin/"]')).toBeNull();
  });

  it("labels items with the exact i18n keys", () => {
    const w = buildUserDropdown({ name: "Al", admin: true });
    expect(w.querySelector('a[href="profile"]').textContent).toBe("nav.profile");
    expect(w.querySelector('a[href="admin/"]').textContent).toBe("nav.administration");
    expect(w.querySelector("#logout-btn").textContent).toBe("auth.logout");
  });
});

describe("buildLoginLink", () => {
  it("links directly to features.login_link when SSO is enabled", () => {
    api.getConfig.mockReturnValue({ features: { sso_enabled: true, login_link: "/sso" } });
    const a = buildLoginLink();
    expect(a.getAttribute("href")).toBe("/sso");
    expect(a.id).toBe("login-btn");
    // Direct link: no modal wiring.
    expect(a.hasAttribute("data-bs-toggle")).toBe(false);
    expect(a.hasAttribute("data-bs-target")).toBe(false);
  });

  it("opens the login modal when SSO is not fully configured", () => {
    api.getConfig.mockReturnValue({});
    const a = buildLoginLink();
    expect(a.getAttribute("href")).toBe("login");
    expect(a.getAttribute("data-bs-toggle")).toBe("modal");
    expect(a.getAttribute("data-bs-target")).toBe("#login-modal");
    expect(a.querySelector("span").textContent).toBe("auth.login");
  });

  it("opens the modal when sso_enabled is set but login_link is missing", () => {
    api.getConfig.mockReturnValue({ features: { sso_enabled: true } });
    const a = buildLoginLink();
    expect(a.getAttribute("href")).toBe("login");
    expect(a.getAttribute("data-bs-target")).toBe("#login-modal");
  });
});

describe("rotateCsrf", () => {
  it("uses the token from the logout envelope without an extra request", async () => {
    await rotateCsrf({ csrf_token: "X" });
    expect(api.setCsrfToken).toHaveBeenCalledWith("X");
    expect(api.get).not.toHaveBeenCalled();
  });

  it("falls back to GET /ui/config when the envelope has no token", async () => {
    api.get.mockResolvedValue({ csrf_token: "Y" });
    await rotateCsrf(null);
    expect(api.get).toHaveBeenCalledWith("/ui/config");
    expect(api.setCsrfToken).toHaveBeenCalledWith("Y");
  });

  it("swallows a failed fallback fetch (no throw, token left as-is)", async () => {
    api.get.mockRejectedValue(new Error("boom"));
    await expect(rotateCsrf(null)).resolves.toBeUndefined();
    expect(api.setCsrfToken).not.toHaveBeenCalled();
  });
});

describe("probeMe", () => {
  it("renders the user dropdown and marks authenticated when logged in", async () => {
    document.body.innerHTML = '<ul id="auth-controls"></ul>';
    api.getConfig.mockReturnValue({});
    const user = { name: "Al", admin: true };
    api.get.mockResolvedValue({ authenticated: true, user });

    const result = await probeMe();

    expect(result).toEqual(user);
    expect(api.get).toHaveBeenCalledWith("/auth/me");
    expect(api.setAuthenticated).toHaveBeenCalledWith(true);
    expect(document.getElementById("user-dropdown")).not.toBeNull();
    expect(document.getElementById("userMenu")).not.toBeNull();
    expect(document.querySelector('#user-dropdown a[href="admin/"]')).not.toBeNull();
  });

  it("treats AUTH_REQUIRED as logged out and shows the login link", async () => {
    document.body.innerHTML = '<ul id="auth-controls"></ul>';
    api.getConfig.mockReturnValue({});
    api.get.mockRejectedValue({ code: "AUTH_REQUIRED" });

    const result = await probeMe();

    expect(result).toBeNull();
    expect(api.setAuthenticated).toHaveBeenCalledWith(false);
    expect(document.getElementById("login-btn")).not.toBeNull();
    expect(document.getElementById("user-dropdown")).toBeNull();
  });

  // V2ErrorCode.AUTH_REQUIRED puts the wire code "auth_required" (lowercase
  // snake_case) on the envelope, and api.js copies err.code through verbatim —
  // nothing in the SPA normalises the case. No httpStatus is supplied here, so
  // the `|| e.httpStatus === 401` fallback cannot mask a failure to recognise
  // the code itself. Both the AUTH_REQUIRED branch and the generic fallback log
  // the user out, so the distinguishing observable is that the expected-and-silent
  // branch emits no console warning.
  it("treats the server's lowercase auth_required wire code as logged out, silently", async () => {
    document.body.innerHTML = '<ul id="auth-controls"></ul>';
    api.getConfig.mockReturnValue({});
    const warn = vi.spyOn(console, "warn").mockImplementation(() => {});
    api.get.mockRejectedValue({ code: "auth_required" });

    const result = await probeMe();

    expect(result).toBeNull();
    expect(api.setAuthenticated).toHaveBeenCalledWith(false);
    expect(document.getElementById("login-btn")).not.toBeNull();
    expect(warn).not.toHaveBeenCalled();
    warn.mockRestore();
  });

  it("surfaces a network/server (5xx) error without flipping auth state", async () => {
    document.body.innerHTML = '<div id="results-meta"></div><ul id="auth-controls"></ul>';
    let networkEvent = null;
    document.addEventListener("fess:auth:network-error", (e) => { networkEvent = e; });
    api.get.mockRejectedValue({ httpStatus: 503 });

    const result = await probeMe();

    expect(result).toBeNull();
    // Auth state is unknown, not confirmed gone — must NOT be set to false.
    expect(api.setAuthenticated).not.toHaveBeenCalledWith(false);
    expect(document.getElementById("results-meta").textContent).toBe("error.network");
    expect(networkEvent).not.toBeNull();
    expect(networkEvent.detail.error).toEqual({ httpStatus: 503 });
    // No login link rendered in the network-error branch.
    expect(document.getElementById("login-btn")).toBeNull();
  });
});

describe("attach — login form submit", () => {
  const LOGIN_FIXTURE = `
    <ul id="auth-controls"></ul>
    <form id="login-form">
      <input id="login-username" value="bob">
      <input id="login-password" value="pw">
    </form>
    <div id="login-error" class="d-none"></div>`;

  beforeEach(() => {
    api.getConfig.mockReturnValue({});
    // Initial probeMe() fired by attach() resolves to a clean logged-out state.
    api.get.mockRejectedValue({ code: "AUTH_REQUIRED" });
  });

  it("logs in: posts credentials, rotates CSRF, renders the dropdown", async () => {
    document.body.innerHTML = LOGIN_FIXTURE;
    await attach(); // attach() returns probeMe() — await the initial probe.
    api.post.mockResolvedValue({ user: { name: "Bob" }, csrf_token: "Z" });

    let loginEvent = null;
    document.addEventListener("fess:auth:login", (e) => { loginEvent = e; });

    document.getElementById("login-form").dispatchEvent(new Event("submit"));
    await flush();

    expect(api.post).toHaveBeenCalledWith("/auth/login", { username: "bob", password: "pw" });
    expect(api.setCsrfToken).toHaveBeenCalledWith("Z");
    expect(document.getElementById("user-dropdown")).not.toBeNull();
    expect(document.querySelector("#user-dropdown #user-name").textContent).toBe("Bob");
    expect(loginEvent).not.toBeNull();
  });

  it("shows the rate-limited message on HTTP 429", async () => {
    document.body.innerHTML = LOGIN_FIXTURE;
    await attach();
    api.post.mockRejectedValue({ httpStatus: 429 });

    document.getElementById("login-form").dispatchEvent(new Event("submit"));
    await flush();

    const err = document.getElementById("login-error");
    expect(err.textContent).toBe("auth.error_rate_limited");
    expect(err.classList.contains("d-none")).toBe(false);
  });

  // The 429 case above is carried by the httpStatus fallback alone. This one pins
  // the code arm against the string the server actually sends
  // (V2ErrorCode.RATE_LIMITED → "rate_limited"), with no httpStatus to fall back on.
  it("shows the rate-limited message for the server's lowercase rate_limited wire code", async () => {
    document.body.innerHTML = LOGIN_FIXTURE;
    await attach();
    api.post.mockRejectedValue({ code: "rate_limited" });

    document.getElementById("login-form").dispatchEvent(new Event("submit"));
    await flush();

    const err = document.getElementById("login-error");
    expect(err.textContent).toBe("auth.error_rate_limited");
    expect(err.classList.contains("d-none")).toBe(false);
  });

  // POST /auth/login answers 503 with V2ErrorCode.SERVICE_UNAVAILABLE ("service_unavailable") when the search engine is
  // out of reach, and when the LDAP directory fails after the bind (LoginHandler). The credentials were not checked,
  // so the dialog must not say that they are wrong, nor name a service that may not be the one that failed.
  it.each([
    [{ code: "service_unavailable", httpStatus: 503, message: "search engine is temporarily unable to process the request" }],
    [{ code: "service_unavailable", httpStatus: 503, message: "directory service is unable to process the request" }],
    [{ code: "service_unavailable" }],
    [{ httpStatus: 503 }],
  ])("shows the service-unavailable message for %o", async (rejection) => {
    document.body.innerHTML = LOGIN_FIXTURE;
    await attach();
    api.post.mockRejectedValue(rejection);

    document.getElementById("login-form").dispatchEvent(new Event("submit"));
    await flush();

    const err = document.getElementById("login-error");
    expect(err.textContent).toBe("error.body_503");
    expect(err.classList.contains("d-none")).toBe(false);
  });

  it("shows the invalid-credentials message on a generic failure", async () => {
    document.body.innerHTML = LOGIN_FIXTURE;
    await attach();
    api.post.mockRejectedValue({ code: "BAD_CREDENTIALS" });

    document.getElementById("login-form").dispatchEvent(new Event("submit"));
    await flush();

    const err = document.getElementById("login-error");
    expect(err.textContent).toBe("auth.error_invalid_credentials");
    expect(err.classList.contains("d-none")).toBe(false);
  });
});

describe("passkey option and credential conversion", () => {
  const buf = (...v) => new Uint8Array(v).buffer;
  const arr = (b) => Array.from(new Uint8Array(b));

  it("turns the login options' challenge and allowCredentials ids into ArrayBuffers", () => {
    const o = toPasskeyRequestOptions({
      status: 0, challenge: "AQI", rpId: "example.com", timeout: 300000, userVerification: "required",
      allowCredentials: [{ type: "public-key", id: "_-8", transports: ["usb"] }],
    });
    expect(arr(o.challenge)).toEqual([1, 2]);
    expect(o.allowCredentials[0].type).toBe("public-key");
    expect(arr(o.allowCredentials[0].id)).toEqual([0xff, 0xef]);
    expect(o.allowCredentials[0].transports).toEqual(["usb"]);
    expect(o.rpId).toBe("example.com");
    expect(o.userVerification).toBe("required");
    expect("status" in o).toBe(false); // the envelope's status is not a WebAuthn member
  });

  it("accepts login options with no allowCredentials", () => {
    expect(toPasskeyRequestOptions({ challenge: "AQ" }).allowCredentials).toEqual([]);
  });

  it("turns the registration options' challenge, user.id and excludeCredentials ids into ArrayBuffers", () => {
    const o = toPasskeyCreationOptions({
      status: 0, challenge: "AQI", rp: { id: "example.com", name: "Fess" },
      user: { id: "AwQ", name: "alice", displayName: "alice" },
      pubKeyCredParams: [{ type: "public-key", alg: -7 }],
      excludeCredentials: [{ type: "public-key", id: "BQ" }],
      authenticatorSelection: { residentKey: "required" }, attestation: "none",
    });
    expect(arr(o.challenge)).toEqual([1, 2]);
    expect(arr(o.user.id)).toEqual([3, 4]);
    expect(o.user.name).toBe("alice");
    expect(arr(o.excludeCredentials[0].id)).toEqual([5]);
    expect(o.rp).toEqual({ id: "example.com", name: "Fess" });
    expect(o.pubKeyCredParams).toEqual([{ type: "public-key", alg: -7 }]);
    expect(o.authenticatorSelection).toEqual({ residentKey: "required" });
    expect("status" in o).toBe(false);
  });

  it("encodes a registration credential, with transports inside the response", () => {
    const json = passkeyCredentialToJson({
      id: "AQI", rawId: buf(1, 2), type: "public-key",
      response: { clientDataJSON: buf(3), attestationObject: buf(4, 5), getTransports: () => ["internal", "hybrid"] },
      getClientExtensionResults: () => ({ credProps: { rk: true } }),
    });
    expect(json).toEqual({
      id: "AQI", rawId: "AQI", type: "public-key",
      response: { clientDataJSON: "Aw", attestationObject: "BAU", transports: ["internal", "hybrid"] },
      clientExtensionResults: { credProps: { rk: true } },
    });
  });

  it("encodes an assertion credential, with a null userHandle left out", () => {
    const json = passkeyCredentialToJson({
      id: "AQ", rawId: buf(1), type: "public-key",
      response: { clientDataJSON: buf(2), authenticatorData: buf(3), signature: buf(4), userHandle: buf(5, 6) },
      getClientExtensionResults: () => ({}),
    });
    expect(json.response).toEqual({ clientDataJSON: "Ag", authenticatorData: "Aw", signature: "BA", userHandle: "BQY" });
    expect(passkeyCredentialToJson({
      id: "AQ", rawId: buf(1), type: "public-key",
      response: { clientDataJSON: buf(2), authenticatorData: buf(3), signature: buf(4), userHandle: null },
    }).response.userHandle).toBeUndefined();
  });

  it("classifies a dismissed prompt as a cancel and nothing else", () => {
    expect(isPasskeyCancel({ name: "NotAllowedError" })).toBe(true);
    expect(isPasskeyCancel({ name: "AbortError" })).toBe(true);
    expect(isPasskeyCancel({ name: "InvalidStateError" })).toBe(false);
    expect(isPasskeyCancel({ name: "ApiError", httpStatus: 401 })).toBe(false);
    expect(isPasskeyCancel(null)).toBe(false);
  });
});

describe("passkey login button", () => {
  const FIXTURE = `
    <ul id="auth-controls"></ul>
    <form id="login-form">
      <input id="login-username" value="">
      <input id="login-password" value="">
      <button type="button" id="passkey-login-btn" class="d-none"></button>
    </form>
    <div id="login-error" class="d-none"></div>`;
  const OPTIONS = { status: 0, challenge: "AQI", rpId: "example.com", allowCredentials: [] };
  const CREDENTIAL = {
    id: "AQ", rawId: new Uint8Array([1]).buffer, type: "public-key",
    response: { clientDataJSON: new Uint8Array([2]).buffer, authenticatorData: new Uint8Array([3]).buffer,
      signature: new Uint8Array([4]).buffer, userHandle: new Uint8Array([5]).buffer },
    getClientExtensionResults: () => ({}),
  };
  let get;

  beforeEach(() => {
    api.get.mockRejectedValue({ code: "AUTH_REQUIRED" });
    get = vi.fn().mockResolvedValue(CREDENTIAL);
    vi.stubGlobal("PublicKeyCredential", function PublicKeyCredential() {});
    Object.defineProperty(navigator, "credentials", { value: { get }, configurable: true });
  });
  afterEach(() => {
    delete navigator.credentials;
  });

  const enable = (flag) => api.getConfig.mockReturnValue({ features: { passkey_enabled: flag } });
  const click = () => document.getElementById("passkey-login-btn").dispatchEvent(new Event("click"));

  it("is hidden unless ui-config says passkey_enabled", async () => {
    enable(false);
    document.body.innerHTML = FIXTURE;
    await attach();
    expect(isPasskeyEnabled()).toBe(false);
    expect(document.getElementById("passkey-login-btn").classList.contains("d-none")).toBe(true);
  });

  it("is hidden when the browser has no PublicKeyCredential", async () => {
    enable(true);
    vi.stubGlobal("PublicKeyCredential", undefined);
    document.body.innerHTML = FIXTURE;
    await attach();
    expect(isPasskeyLoginAvailable()).toBe(false);
    expect(document.getElementById("passkey-login-btn").classList.contains("d-none")).toBe(true);
  });

  it("runs options, navigator.credentials.get and verify, then finishes like a password login", async () => {
    enable(true);
    document.body.innerHTML = FIXTURE;
    await attach();
    expect(document.getElementById("passkey-login-btn").classList.contains("d-none")).toBe(false);
    api.post.mockImplementation(async (path) =>
      path === "/auth/passkey/login/options" ? OPTIONS : { user: { name: "Alice" }, csrf_token: "Z" });
    let loginEvent = null;
    document.addEventListener("fess:auth:login", (e) => { loginEvent = e; });

    click();
    await flush();

    expect(api.post.mock.calls.map((c) => c[0])).toEqual(["/auth/passkey/login/options", "/auth/passkey/login/verify"]);
    const publicKey = get.mock.calls[0][0].publicKey;
    expect(Array.from(new Uint8Array(publicKey.challenge))).toEqual([1, 2]);
    expect(get.mock.calls[0][0].mediation).toBeUndefined(); // modal flow only
    expect(api.post.mock.calls[1][1]).toEqual({
      credential: {
        id: "AQ", rawId: "AQ", type: "public-key", clientExtensionResults: {},
        response: { clientDataJSON: "Ag", authenticatorData: "Aw", signature: "BA", userHandle: "BQ" },
      },
    });
    expect(api.setCsrfToken).toHaveBeenCalledWith("Z");
    expect(document.querySelector("#user-dropdown #user-name").textContent).toBe("Alice");
    expect(loginEvent).not.toBeNull();
    expect(document.getElementById("passkey-login-btn").disabled).toBe(false);
  });

  it("says that the passkey operation did not complete when the user dismisses the browser prompt", async () => {
    enable(true);
    document.body.innerHTML = FIXTURE;
    await attach();
    api.post.mockResolvedValue(OPTIONS);
    get.mockRejectedValue(Object.assign(new Error("cancelled"), { name: "NotAllowedError" }));

    click();
    await flush();

    expect(api.post).toHaveBeenCalledTimes(1); // no verify
    const err = document.getElementById("login-error");
    expect(err.classList.contains("d-none")).toBe(false);
    expect(err.textContent).toBe("auth.passkey_not_completed");
    expect(document.getElementById("passkey-login-btn").disabled).toBe(false);
  });

  it("shows the password form's login-failure message when verify fails", async () => {
    enable(true);
    document.body.innerHTML = FIXTURE;
    await attach();
    api.post.mockImplementation(async (path) => {
      if (path === "/auth/passkey/login/options") return OPTIONS;
      throw { code: "auth_required", httpStatus: 401 };
    });

    click();
    await flush();

    const err = document.getElementById("login-error");
    expect(err.textContent).toBe("auth.error_invalid_credentials");
    expect(err.classList.contains("d-none")).toBe(false);
    expect(document.getElementById("user-dropdown")).toBeNull();
  });

  it("shows the same message when the browser fails for another reason", async () => {
    enable(true);
    document.body.innerHTML = FIXTURE;
    await attach();
    api.post.mockResolvedValue(OPTIONS);
    get.mockRejectedValue(Object.assign(new Error("no authenticator"), { name: "NotSupportedError" }));

    click();
    await flush();

    expect(document.getElementById("login-error").textContent).toBe("auth.error_invalid_credentials");
  });
});

describe("login gate", () => {
  beforeEach(() => {
    document.body.innerHTML = '<ul id="auth-controls"></ul>';
  });

  it("reads login_required from the config", () => {
    api.getConfig.mockReturnValue({ login_required: true, features: {} });
    expect(isLoginRequired()).toBe(true);
    api.getConfig.mockReturnValue({ features: { login_required: true } });
    expect(isLoginRequired()).toBe(false);
    api.getConfig.mockReturnValue(null);
    expect(isLoginRequired()).toBe(false);
  });

  it("closes only when login is required and the probe found a guest", async () => {
    api.getConfig.mockReturnValue({ login_required: true, features: {} });
    api.get.mockRejectedValue({ code: "auth_required" });
    await probeMe();
    expect(isLoginGateClosed()).toBe(true);
    expect(getCurrentUser()).toBeNull();
    api.getConfig.mockReturnValue({ login_required: false, features: {} });
    expect(isLoginGateClosed()).toBe(false);
  });

  it("stays open for a logged-in user, whose user object is kept", async () => {
    api.getConfig.mockReturnValue({ login_required: true, features: {} });
    api.get.mockResolvedValue({ authenticated: true, user: { name: "Al", editable: true } });
    await probeMe();
    expect(isLoginGateClosed()).toBe(false);
    expect(getCurrentUser()).toEqual({ name: "Al", editable: true });
  });

  it("stays open when the probe failed on the network, so a broken server cannot loop through login", async () => {
    api.getConfig.mockReturnValue({ login_required: true, features: {} });
    api.get.mockRejectedValue({ code: "auth_required" });
    await probeMe(); // a confirmed guest first
    const warn = vi.spyOn(console, "warn").mockImplementation(() => {});
    api.get.mockRejectedValue({ httpStatus: 503 });
    await probeMe();
    warn.mockRestore();
    expect(isLoginGateClosed()).toBe(false);
  });
});

describe("promptLogin", () => {
  const MODAL = `
    <div id="login-modal">
      <button type="button" id="login-close" data-bs-dismiss="modal"></button>
      <button type="button" id="login-cancel" data-bs-dismiss="modal"></button>
    </div>`;
  let show;
  beforeEach(() => {
    show = vi.fn();
    vi.stubGlobal("bootstrap", { Modal: { getOrCreateInstance: vi.fn(() => ({ show, hide: vi.fn() })) } });
  });

  it("sends the user to the SSO login when SSO is served", () => {
    document.body.innerHTML = MODAL;
    api.getConfig.mockReturnValue({ login_required: true, features: { sso_enabled: true, login_link: false } });
    promptLogin();
    expect(router.redirect).toHaveBeenCalledWith("sso/");
    expect(show).not.toHaveBeenCalled();
  });

  it("carries the search the user opened to the SSO login", () => {
    document.body.innerHTML = MODAL;
    api.getConfig.mockReturnValue({ login_required: true, features: { sso_enabled: true, login_link: "sso/" } });
    router.currentPath.mockReturnValue("/search");
    window.history.pushState({}, "", "/search/?q=kerberos&num=20&sort=score.desc");
    try {
      promptLogin();
      expect(router.redirect).toHaveBeenCalledWith("sso/?q=kerberos&num=20&sort=score.desc");
    } finally {
      window.history.pushState({}, "", "/");
    }
  });

  it("carries no query string from a page other than the search results", () => {
    document.body.innerHTML = MODAL;
    api.getConfig.mockReturnValue({ login_required: true, features: { sso_enabled: true, login_link: "sso/" } });
    router.currentPath.mockReturnValue("/cache");
    window.history.pushState({}, "", "/cache/?docId=abc");
    try {
      promptLogin();
      expect(router.redirect).toHaveBeenCalledWith("sso/");
    } finally {
      window.history.pushState({}, "", "/");
    }
  });

  it("opens a modal without close controls while login is required", () => {
    document.body.innerHTML = MODAL;
    api.getConfig.mockReturnValue({ login_required: true, features: {} });
    promptLogin();
    expect(show).toHaveBeenCalledTimes(1);
    expect(document.getElementById("login-close").classList.contains("d-none")).toBe(true);
    expect(document.getElementById("login-cancel").classList.contains("d-none")).toBe(true);
  });

  it("opens a modal that can be closed when login is optional", () => {
    document.body.innerHTML = MODAL;
    api.getConfig.mockReturnValue({ features: {} });
    promptLogin();
    expect(show).toHaveBeenCalledTimes(1);
    expect(document.getElementById("login-cancel").classList.contains("d-none")).toBe(false);
    expect(router.redirect).not.toHaveBeenCalled();
  });
});

describe("attach — locked login modal", () => {
  const FIXTURE = `
    <ul id="auth-controls"></ul>
    <div id="login-modal">
      <form id="login-form">
        <button type="button" id="login-cancel" data-bs-dismiss="modal"></button>
        <input id="login-username" value="bob">
        <input id="login-password" value="pw">
        <div id="login-error" class="d-none"></div>
      </form>
    </div>`;
  let hide;
  const hideEvent = () => {
    const ev = new Event("hide.bs.modal", { cancelable: true });
    document.getElementById("login-modal").dispatchEvent(ev);
    return ev;
  };

  beforeEach(() => {
    hide = vi.fn();
    vi.stubGlobal("bootstrap", { Modal: { getOrCreateInstance: vi.fn(() => ({ show: vi.fn(), hide })) } });
    api.getConfig.mockReturnValue({ login_required: true, features: {} });
    api.get.mockRejectedValue({ code: "auth_required" });
  });

  it("refuses to close while login is required, and closes after a login", async () => {
    document.body.innerHTML = FIXTURE;
    await attach();
    promptLogin();
    expect(hideEvent().defaultPrevented).toBe(true);

    api.post.mockResolvedValue({ user: { name: "Bob" }, csrf_token: "Z" });
    document.getElementById("login-form").dispatchEvent(new Event("submit"));
    await flush();

    expect(hide).toHaveBeenCalled();
    expect(document.getElementById("login-cancel").classList.contains("d-none")).toBe(false);
    expect(hideEvent().defaultPrevented).toBe(false);
  });
});

// What shows data of the logged-in user drops it on this event, so it must not depend on the header
// having #auth-controls.
describe("fess:auth:state", () => {
  let listener;
  beforeEach(() => {
    listener = vi.fn();
    document.addEventListener("fess:auth:state", listener);
  });
  afterEach(() => document.removeEventListener("fess:auth:state", listener));

  it.each([
    ["a login", { authenticated: true, user: { name: "Al" } }],
    ["a guest", { authenticated: false }],
  ])("is sent for %s, also without #auth-controls", async (_what, me) => {
    api.get.mockResolvedValueOnce(me);
    await probeMe();
    expect(listener).toHaveBeenCalledTimes(1);
  });

  it("is sent by endSession()", async () => {
    api.get.mockResolvedValueOnce({ csrf_token: "fresh" });
    await endSession();
    expect(listener).toHaveBeenCalledTimes(1);
  });
});

describe("endSession", () => {
  it("shows the guest login link and takes a CSRF token for the new session", async () => {
    document.body.innerHTML = '<ul id="auth-controls"></ul>';
    api.getConfig.mockReturnValue({ login_required: true, features: {} });
    api.get.mockResolvedValueOnce({ authenticated: true, user: { name: "Al" } });
    await probeMe();
    api.get.mockResolvedValueOnce({ csrf_token: "fresh" });

    await endSession();

    expect(api.setAuthenticated).toHaveBeenLastCalledWith(false);
    expect(document.getElementById("login-btn")).not.toBeNull();
    expect(api.setCsrfToken).toHaveBeenCalledWith("fresh");
    expect(getCurrentUser()).toBeNull();
    expect(isLoginGateClosed()).toBe(true);
  });
});

describe("logout", () => {
  /**
   * Log in, click logout, and return the fess:auth:logout event (null when none was sent)
   * and the order in which the event and router.redirect happened.
   */
  async function logInThenLogOut(logoutEnv, config = { features: {} }) {
    document.body.innerHTML = '<ul id="auth-controls"></ul>';
    api.getConfig.mockReturnValue(config);
    api.get.mockResolvedValueOnce({ authenticated: true, user: { name: "Al" } });
    await probeMe();
    api.post.mockResolvedValue(logoutEnv);
    const order = [];
    let event = null;
    const onLogout = (ev) => { event = ev; order.push("logout"); };
    router.redirect.mockImplementation(() => { order.push("redirect"); });
    document.addEventListener("fess:auth:logout", onLogout);
    try {
      document.getElementById("logout-btn").click();
      await flush();
    } finally {
      document.removeEventListener("fess:auth:logout", onLogout);
    }
    return { event, order };
  }

  it("continues to the identity provider's logout URL after announcing a logout that redirects", async () => {
    const { event, order } = await logInThenLogOut({ ok: true, csrf_token: "t", redirect_url: "https://idp.example.com/logout?id=1" });
    expect(event).not.toBeNull();
    expect(event.detail.redirecting).toBe(true);
    expect(router.redirect).toHaveBeenCalledTimes(1);
    expect(router.redirect).toHaveBeenCalledWith("https://idp.example.com/logout?id=1", { replace: true });
    expect(order).toEqual(["logout", "redirect"]);
  });

  it("marks the logout before announcing it, so that the entries written so far are not shown again", async () => {
    const calls = [];
    router.markLogout.mockClear();
    router.markLogout.mockImplementation(() => calls.push("mark"));
    const { order } = await logInThenLogOut({ ok: true, csrf_token: "t" });
    expect(router.markLogout).toHaveBeenCalledTimes(1);
    expect(calls).toEqual(["mark"]);
    expect(order).toEqual(["logout"]);
    router.markLogout.mockImplementation(() => {});
  });

  it("does not follow a redirect_url that is not http(s)", async () => {
    const { event, order } = await logInThenLogOut({ ok: true, csrf_token: "t", redirect_url: "javascript:alert(1)" });
    expect(event).not.toBeNull();
    expect(event.detail.redirecting).toBe(false);
    expect(router.redirect).not.toHaveBeenCalled();
    expect(order).toEqual(["logout"]);
  });

  it("does not follow an http(s) redirect_url that is not a valid URL", async () => {
    const { event, order } = await logInThenLogOut({ ok: true, csrf_token: "t", redirect_url: "https://" });
    expect(event).not.toBeNull();
    expect(event.detail.redirecting).toBe(false);
    expect(router.redirect).not.toHaveBeenCalled();
    expect(order).toEqual(["logout"]);
  });

  it("stays on the page without a redirect_url", async () => {
    const { event, order } = await logInThenLogOut({ ok: true, csrf_token: "t" });
    expect(event).not.toBeNull();
    expect(event.detail.redirecting).toBe(false);
    expect(router.redirect).not.toHaveBeenCalled();
    expect(order).toEqual(["logout"]);
    expect(document.getElementById("login-btn")).not.toBeNull();
  });

  const SSO_REQUIRED = { login_required: true, features: { sso_enabled: true } };

  it("ends on the login page, not on /sso/, when SSO is served and login is required", async () => {
    const { event, order } = await logInThenLogOut({ ok: true, csrf_token: "t" }, SSO_REQUIRED);
    expect(event.detail.redirecting).toBe(true);
    expect(router.redirect).toHaveBeenCalledTimes(1);
    expect(router.redirect).toHaveBeenCalledWith("login/", { replace: true });
    expect(order).toEqual(["logout", "redirect"]);
  });

  it("still prefers the identity provider's logout URL when SSO is served and login is required", async () => {
    await logInThenLogOut({ ok: true, csrf_token: "t", redirect_url: "https://idp.example.com/logout" }, SSO_REQUIRED);
    expect(router.redirect).toHaveBeenCalledTimes(1);
    expect(router.redirect).toHaveBeenCalledWith("https://idp.example.com/logout", { replace: true });
  });

  it.each([
    ["SSO without required login", { login_required: false, features: { sso_enabled: true } }],
    ["required login without SSO", { login_required: true, features: { sso_enabled: false } }],
  ])("stays on the page with %s", async (_name, config) => {
    const { event } = await logInThenLogOut({ ok: true, csrf_token: "t" }, config);
    expect(event.detail.redirecting).toBe(false);
    expect(router.redirect).not.toHaveBeenCalled();
  });

  describe("when the request fails", () => {
    const refused = () => Object.assign(new Error("invalid csrf token"), { name: "ApiError", code: "forbidden", httpStatus: 403 });
    const offline = () => Object.assign(new Error("offline"), { name: "NetworkError" });
    let alerted;

    /** What /auth/me answers after the failure; /ui/config hands out a new token. */
    function answerAfterwards(stillSignedIn) {
      api.get.mockImplementation(async (path) =>
        path === "/auth/me" ? { authenticated: stillSignedIn } : { csrf_token: "fresh" });
    }

    beforeEach(() => {
      alerted = vi.fn();
      vi.stubGlobal("alert", alerted);
    });

    afterEach(() => {
      api.get.mockReset();
      api.post.mockReset();
    });

    it("tries once more with a fresh token when the session is still there", async () => {
      answerAfterwards(true);
      api.post.mockRejectedValueOnce(refused());
      const { event } = await logInThenLogOut({ ok: true, csrf_token: "t" });
      expect(api.post).toHaveBeenCalledTimes(2);
      expect(api.setCsrfToken.mock.calls).toEqual([["fresh"], ["t"]]);
      expect(api.setCsrfToken.mock.invocationCallOrder[0]).toBeLessThan(api.post.mock.invocationCallOrder[1]);
      expect(event).not.toBeNull();
      expect(document.getElementById("user-dropdown")).toBeNull();
      expect(alerted).not.toHaveBeenCalled();
    });

    it.each([
      ["the server keeps refusing", refused, "error.server"],
      ["the server cannot be reached", offline, "error.network"],
    ])("stays signed in and says so when %s", async (_name, failure, message) => {
      answerAfterwards(true);
      api.post.mockRejectedValueOnce(failure()).mockRejectedValueOnce(failure());
      router.markLogout.mockClear();
      const { event } = await logInThenLogOut({ ok: true, csrf_token: "t" });
      expect(api.post).toHaveBeenCalledTimes(2);
      expect(alerted).toHaveBeenCalledWith(`auth.logout: ${message}`);
      expect(event).toBeNull();
      expect(router.markLogout).not.toHaveBeenCalled();
      expect(router.redirect).not.toHaveBeenCalled();
      expect(document.getElementById("user-dropdown")).not.toBeNull();
      expect(getCurrentUser()).not.toBeNull();
    });

    it("goes on as logged out when only the second try finds the session ended", async () => {
      answerAfterwards(false);
      api.post.mockRejectedValueOnce(offline()).mockRejectedValueOnce(refused());
      const { event } = await logInThenLogOut({ ok: true, csrf_token: "t" });
      expect(api.post).toHaveBeenCalledTimes(2);
      expect(event).not.toBeNull();
      expect(document.getElementById("login-btn")).not.toBeNull();
      expect(alerted).not.toHaveBeenCalled();
    });

    it("goes on as logged out when the session has already ended", async () => {
      answerAfterwards(false);
      api.post.mockRejectedValueOnce(refused());
      const { event } = await logInThenLogOut({ ok: true, csrf_token: "t" });
      expect(api.post).toHaveBeenCalledTimes(1);
      expect(api.setCsrfToken).toHaveBeenLastCalledWith("fresh");
      expect(event).not.toBeNull();
      expect(document.getElementById("login-btn")).not.toBeNull();
      expect(alerted).not.toHaveBeenCalled();
    });
  });
});

// ---------------------------------------------------------------------------
// localizePasswordError: error-code / reason → localized message key.
// ---------------------------------------------------------------------------
describe("localizePasswordError", () => {
  it.each([
    [{ name: "NetworkError" }, "error.network"],
    [{ code: "RATE_LIMITED" }, "auth.error_rate_limited"],
    // The server's actual wire code is lowercase snake_case (V2ErrorCode
    // .RATE_LIMITED → "rate_limited"); api.js copies err.code through unchanged.
    // No httpStatus here, so the 429 fallback cannot cover for the code arm.
    [{ code: "rate_limited" }, "auth.error_rate_limited"],
    [{ httpStatus: 429 }, "auth.error_rate_limited"],
    [{ details: { reason: "invalid_current_password" } }, "profile.error_wrong_current"],
    [{ details: { reason: "errors.password_length", min_length: 8 } }, "profile.error_password_length"],
    [{ details: { reason: "errors.password_too_long", max_bytes: 72 } }, "profile.error_password_too_long"],
    [{ details: { reason: "errors.password_no_uppercase" } }, "profile.error_password_no_uppercase"],
    [{ details: { reason: "errors.password_no_lowercase" } }, "profile.error_password_no_lowercase"],
    [{ details: { reason: "errors.password_no_digit" } }, "profile.error_password_no_digit"],
    [{ details: { reason: "errors.password_no_special_char" } }, "profile.error_password_no_special_char"],
    [{ details: { reason: "errors.password_is_blacklisted" } }, "profile.error_password_blacklisted"],
    [{ details: { reason: "errors.blank_password" } }, "profile.error_blank_password"],
    [{ details: { reason: "new_password_required" } }, "profile.error_blank_password"],
    [{ details: { reason: "current_password_required" } }, "profile.error_blank_password"],
    [{ details: { reason: "password_mismatch" } }, "profile.error_mismatch"],
    // Without a reason, auth_required means the session is gone: the user must log in again.
    [{ code: "AUTH_REQUIRED" }, "flash.login_required"],
    // Same wire-code contract for V2ErrorCode.AUTH_REQUIRED → "auth_required".
    [{ code: "auth_required" }, "flash.login_required"],
    [{ httpStatus: 401 }, "flash.login_required"],
    [{ code: "auth_required", details: { reason: "invalid_current_password" } }, "profile.error_wrong_current"],
    [{ code: "SOMETHING_UNMAPPED" }, "error.server"],
    [null, "error.server"],
    // Refused while the configuration indices are rebuilt (503 with this reason).
    [{ code: "service_unavailable", httpStatus: 503, details: { reason: "rebuild_in_progress" } }, "error.rebuild_in_progress"],
  ])("%o → %s", (err, key) => {
    expect(localizePasswordError(err)).toBe(key);
  });
});

describe("isSessionGone", () => {
  it.each([
    [{ code: "auth_required" }, true],
    [{ code: "AUTH_REQUIRED" }, true],
    [{ httpStatus: 401 }, true],
    [{ code: "auth_required", details: { reason: "invalid_current_password" } }, false],
    [{ code: "rate_limited" }, false],
    [{ name: "NetworkError" }, false],
    [null, false],
  ])("%o → %s", (err, expected) => {
    expect(isSessionGone(err)).toBe(expected);
  });
});

describe("isSessionEnded", () => {
  it("is true for what isSessionGone knows, without asking the server", async () => {
    api.get.mockClear();
    expect(await isSessionEnded({ httpStatus: 401 })).toBe(true);
    expect(api.get).not.toHaveBeenCalled();
  });

  it("is true for a 403 when /auth/me says nobody is signed in", async () => {
    api.get.mockResolvedValue({ authenticated: false });
    expect(await isSessionEnded({ httpStatus: 403, code: "forbidden" })).toBe(true);
    expect(api.get).toHaveBeenCalledWith("/auth/me");
  });

  it("is false for a 403 while the user is signed in, or when /auth/me fails", async () => {
    api.get.mockResolvedValue({ authenticated: true });
    expect(await isSessionEnded({ httpStatus: 403 })).toBe(false);
    api.get.mockRejectedValue(new Error("offline"));
    expect(await isSessionEnded({ httpStatus: 403 })).toBe(false);
  });

  it("is false for a 403 with a reason, and for other errors, without asking the server", async () => {
    api.get.mockClear();
    expect(await isSessionEnded({ httpStatus: 403, details: { reason: "chat_not_permitted" } })).toBe(false);
    expect(await isSessionEnded({ httpStatus: 500 })).toBe(false);
    expect(await isSessionEnded(null)).toBe(false);
    expect(api.get).not.toHaveBeenCalled();
  });
});

describe("attach — forced password change", () => {
  // Mirrors index.html: both steps in one form, the password inputs kept in templates.
  const FIXTURE = `
    <ul id="auth-controls"></ul>
    <div id="login-modal">
      <form id="login-form">
        <div id="login-step">
          <button type="button" id="login-cancel" data-bs-dismiss="modal"></button>
          <input id="login-username" value="admin">
          <template class="password-field"><input id="login-password" type="password" required></template>
          <div id="login-error" class="d-none"></div>
        </div>
        <div id="password-change-step" class="d-none">
          <div id="password-change-error" class="d-none"></div>
          <template class="password-field"><input id="password-change-new" type="password" required></template>
          <template class="password-field"><input id="password-change-confirm" type="password" required></template>
          <button type="submit" id="password-change-submit"></button>
        </div>
      </form>
    </div>`;
  const ADMIN = { name: "admin", editable: true };
  let hide;
  let logins;
  const onLogin = () => { logins += 1; };
  const submit = (id) => document.getElementById(id).dispatchEvent(new Event("submit", { cancelable: true }));
  const setNewPassword = (value, confirm = value) => {
    document.getElementById("password-change-new").value = value;
    document.getElementById("password-change-confirm").value = confirm;
  };
  const isShown = (id) => !document.getElementById(id).classList.contains("d-none");

  beforeEach(async () => {
    hide = vi.fn();
    logins = 0;
    vi.stubGlobal("bootstrap", { Modal: { getOrCreateInstance: vi.fn(() => ({ show: vi.fn(), hide })) } });
    api.getConfig.mockReturnValue({ features: {} });
    api.get.mockRejectedValue({ code: "auth_required" });
    document.body.innerHTML = FIXTURE;
    document.addEventListener("fess:auth:login", onLogin);
    await attach();
    document.getElementById("login-modal").dispatchEvent(new Event("show.bs.modal"));
    document.getElementById("login-password").value = "admin";
  });
  afterEach(() => document.removeEventListener("fess:auth:login", onLogin));

  it("puts no password field in the page until the modal opens, and takes it out when the modal closes", async () => {
    document.body.innerHTML = FIXTURE;
    await attach();
    const modal = document.getElementById("login-modal");
    const passwordFields = () => [...document.querySelectorAll('input[type="password"]')].map((el) => el.id);
    expect(passwordFields()).toEqual([]);
    modal.dispatchEvent(new Event("show.bs.modal"));
    // Only the login step's field: the new-password inputs wait for their step.
    expect(passwordFields()).toEqual(["login-password"]);
    modal.dispatchEvent(new Event("show.bs.modal"));
    expect(passwordFields()).toEqual(["login-password"]);
    modal.dispatchEvent(new Event("hidden.bs.modal"));
    expect(passwordFields()).toEqual([]);
  });

  it("switches to the new-password step in the same form after a login whose password must change", async () => {
    api.post.mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true });
    expect(document.getElementById("password-change-new")).toBeNull();
    submit("login-form");
    await flush();
    expect(isShown("password-change-step")).toBe(true);
    expect(isShown("login-step")).toBe(false);
    // The form the password was typed in stays on screen, so a password manager does not take
    // the login as finished and report the default password as weak.
    expect(isShown("login-form")).toBe(true);
    expect(document.getElementById("password-change-new").closest("form").id).toBe("login-form");
    // The current password stays, for a password manager to pair it with the new one.
    expect(document.getElementById("login-password").value).toBe("admin");
    expect(hide).not.toHaveBeenCalled();
    // The page is not told about the login yet: reloading its config and re-running the route
    // would make a password manager take the login as finished and report the default password.
    expect(logins).toBe(0);
    expect(getCurrentUser()).toEqual(ADMIN);
  });

  it("closes the modal as usual when the user's password is not editable", async () => {
    api.post.mockResolvedValueOnce({ user: { name: "ldap", editable: false }, csrf_token: "A", password_change_required: true });
    submit("login-form");
    await flush();
    expect(isShown("password-change-step")).toBe(false);
    expect(hide).toHaveBeenCalled();
    expect(logins).toBe(1);
  });

  it("changes the password with the one just entered, then logs in with the new one", async () => {
    api.post
      .mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true })
      .mockResolvedValueOnce({ re_login_required: true })
      .mockResolvedValueOnce({ user: ADMIN, csrf_token: "B" });
    api.get.mockResolvedValue({ csrf_token: "R" });
    submit("login-form");
    await flush();
    setNewPassword("N3w-password!");
    submit("login-form");
    await flush();

    expect(api.post).toHaveBeenNthCalledWith(2, "/auth/password", {
      current_password: "admin",
      new_password: "N3w-password!",
      confirm_password: "N3w-password!",
    });
    expect(api.setCsrfToken).toHaveBeenCalledWith("R");
    expect(api.post).toHaveBeenNthCalledWith(3, "/auth/login", { username: "admin", password: "N3w-password!" });
    expect(api.setCsrfToken).toHaveBeenLastCalledWith("B");
    expect(hide).toHaveBeenCalled();
    // Announced once, by the login with the new password.
    expect(logins).toBe(1);
  });

  it("closes the modal when the change does not end the session", async () => {
    api.post
      .mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true })
      .mockResolvedValueOnce({});
    submit("login-form");
    await flush();
    setNewPassword("N3w-password!");
    submit("login-form");
    await flush();
    expect(api.post).toHaveBeenCalledTimes(2);
    expect(hide).toHaveBeenCalled();
    // The held login is announced once the change is done.
    expect(logins).toBe(1);
  });

  it("does not send the new password again while the change is in flight", async () => {
    let finishChange;
    api.post
      .mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true })
      .mockImplementationOnce(() => new Promise((resolve) => { finishChange = resolve; }));
    submit("login-form");
    await flush();
    setNewPassword("N3w-password!");
    const button = document.getElementById("password-change-submit");

    submit("login-form");
    expect(button.disabled).toBe(true);
    submit("login-form");
    await flush();
    expect(api.post.mock.calls.filter((c) => c[0] === "/auth/password")).toHaveLength(1);

    finishChange({});
    await flush();
    expect(button.disabled).toBe(false);
    expect(hide).toHaveBeenCalled();
  });

  it("reports a mismatch without calling the API", async () => {
    api.post.mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true });
    submit("login-form");
    await flush();
    setNewPassword("one-password", "another-password");
    submit("login-form");
    await flush();
    expect(api.post).toHaveBeenCalledTimes(1);
    expect(document.getElementById("password-change-error").textContent).toBe("profile.error_mismatch");
    expect(isShown("password-change-error")).toBe(true);
  });

  it("says why the server refused the new password and keeps the form", async () => {
    api.post
      .mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true })
      .mockRejectedValueOnce({ code: "invalid_request", details: { reason: "errors.password_is_blacklisted" } });
    submit("login-form");
    await flush();
    setNewPassword("admin");
    submit("login-form");
    await flush();
    expect(document.getElementById("password-change-error").textContent).toBe("profile.error_password_blacklisted");
    expect(isShown("password-change-step")).toBe(true);
  });

  it("says that the change is not accepted during a rebuild and keeps the form", async () => {
    api.post
      .mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true })
      .mockRejectedValueOnce({ name: "ApiError", code: "service_unavailable", httpStatus: 503, details: { reason: "rebuild_in_progress" } });
    submit("login-form");
    await flush();
    setNewPassword("N3w-password!");
    submit("login-form");
    await flush();
    expect(document.getElementById("password-change-error").textContent).toBe("error.rebuild_in_progress");
    expect(isShown("password-change-error")).toBe(true);
    expect(isShown("password-change-step")).toBe(true);
    expect(hide).not.toHaveBeenCalled();
  });

  it("returns to the login form when the login with the new password fails", async () => {
    api.post
      .mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true })
      .mockResolvedValueOnce({ re_login_required: true })
      .mockRejectedValueOnce({ code: "rate_limited" });
    api.get.mockResolvedValue({ csrf_token: "R" });
    let loggedOut = false;
    const onLogout = () => { loggedOut = true; };
    document.addEventListener("fess:auth:logout", onLogout);
    try {
      submit("login-form");
      await flush();
      setNewPassword("N3w-password!");
      submit("login-form");
      await flush();
    } finally {
      document.removeEventListener("fess:auth:logout", onLogout);
    }
    expect(isShown("login-step")).toBe(true);
    expect(isShown("password-change-step")).toBe(false);
    expect(document.getElementById("login-username").value).toBe("admin");
    // Neither the old nor the new password stays in the form.
    expect(document.getElementById("login-password").value).toBe("");
    expect(document.getElementById("password-change-new")).toBeNull();
    expect(document.getElementById("password-change-confirm")).toBeNull();
    expect(document.getElementById("login-error").textContent).toBe("auth.error_rate_limited");
    expect(api.setAuthenticated).toHaveBeenLastCalledWith(false);
    expect(loggedOut).toBe(true);
    // The first login was never announced and no login followed it.
    expect(logins).toBe(0);
  });

  it("re-locks the modal when the re-login fails on a login-required site", async () => {
    api.getConfig.mockReturnValue({ login_required: true, features: {} });
    api.post
      .mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true })
      .mockResolvedValueOnce({ re_login_required: true })
      .mockRejectedValueOnce({ code: "rate_limited" });
    api.get.mockResolvedValue({ csrf_token: "R" });
    submit("login-form");
    await flush();
    setNewPassword("N3w-password!");
    submit("login-form");
    await flush();

    expect(document.getElementById("login-cancel").classList.contains("d-none")).toBe(true);
    const hideEvent = new Event("hide.bs.modal", { cancelable: true });
    document.getElementById("login-modal").dispatchEvent(hideEvent);
    expect(hideEvent.defaultPrevented).toBe(true);
  });

  it("forgets the password when the modal closes", async () => {
    api.post.mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true });
    submit("login-form");
    await flush();
    expect(logins).toBe(0);
    document.getElementById("login-modal").dispatchEvent(new Event("hidden.bs.modal"));
    // Leaving the step without a change announces the held login, once.
    expect(logins).toBe(1);
    expect(isShown("login-step")).toBe(true);
    expect(isShown("password-change-step")).toBe(false);
    expect(document.querySelectorAll('input[type="password"]')).toHaveLength(0);
    document.getElementById("login-modal").dispatchEvent(new Event("show.bs.modal"));
    expect(document.getElementById("login-password").value).toBe("");
    expect(document.getElementById("password-change-new")).toBeNull();
  });

  it("moves to the new-password field and names the dialog after the step", async () => {
    api.post.mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true });
    const modal = document.getElementById("login-modal");
    submit("login-form");
    await flush();
    expect(document.activeElement).toBe(document.getElementById("password-change-new"));
    expect(modal.getAttribute("aria-labelledby")).toBe("password-change-title");
    modal.dispatchEvent(new Event("hidden.bs.modal"));
    expect(modal.getAttribute("aria-labelledby")).toBe("login-modal-title");
  });

  it("asks for a login when the session ended under the new-password step", async () => {
    // Another tab of the same browser was refused and logged the session out: the change is then
    // rejected by the CSRF check (403, no reason) and /auth/me says nobody is signed in.
    api.post
      .mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true })
      .mockRejectedValueOnce({ code: "forbidden", httpStatus: 403 });
    submit("login-form");
    await flush();
    api.get.mockImplementation((path) => Promise.resolve(path === "/auth/me" ? { authenticated: false } : { csrf_token: "R" }));
    const logouts = vi.fn();
    document.addEventListener("fess:auth:logout", logouts);
    try {
      setNewPassword("N3w-password!");
      submit("login-form");
      await flush();
    } finally {
      document.removeEventListener("fess:auth:logout", logouts);
    }
    expect(isShown("login-step")).toBe(true);
    expect(isShown("password-change-step")).toBe(false);
    expect(document.getElementById("login-error").textContent).toBe("auth.password_change_required");
    expect(document.getElementById("login-password").value).toBe("");
    expect(document.getElementById("password-change-new")).toBeNull();
    expect(api.setAuthenticated).toHaveBeenLastCalledWith(false);
    expect(api.setCsrfToken).toHaveBeenLastCalledWith("R");
    expect(logouts).toHaveBeenCalledTimes(1);
    // The held login is never announced.
    expect(logins).toBe(0);
  });

  it("leaves the new-password step alone when a request is refused with password_change_required", async () => {
    api.post.mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true });
    submit("login-form");
    await flush();
    api.post.mockClear();

    document.dispatchEvent(new CustomEvent("fess:auth:password-change-required"));
    await flush();

    expect(api.post).not.toHaveBeenCalled();
    expect(isShown("password-change-step")).toBe(true);
    expect(getCurrentUser()).toEqual(ADMIN);
  });

  it("ends a session that must change its password and asks for a login when the password is not known", async () => {
    // A reload, or closing the modal, forgets the password the session was opened with, and the
    // change needs it: logging in again leads to the new-password step.
    api.post.mockResolvedValueOnce({ user: ADMIN, csrf_token: "A", password_change_required: true });
    submit("login-form");
    await flush();
    document.getElementById("login-modal").dispatchEvent(new Event("hidden.bs.modal"));
    const logouts = vi.fn();
    document.addEventListener("fess:auth:logout", logouts);
    api.post.mockReset();
    api.post.mockResolvedValueOnce({ csrf_token: "L" });
    bootstrap.Modal.getOrCreateInstance.mockClear();

    try {
      await onPasswordChangeRequired();
    } finally {
      document.removeEventListener("fess:auth:logout", logouts);
    }

    expect(api.post).toHaveBeenCalledTimes(1);
    expect(api.post).toHaveBeenCalledWith("/auth/logout", {});
    expect(api.setCsrfToken).toHaveBeenLastCalledWith("L");
    expect(getCurrentUser()).toBeNull();
    expect(logouts).toHaveBeenCalledTimes(1);
    expect(bootstrap.Modal.getOrCreateInstance).toHaveBeenCalledWith(document.getElementById("login-modal"));
    expect(isShown("login-step")).toBe(true);
    expect(isShown("login-error")).toBe(true);
    expect(document.getElementById("login-error").textContent).toBe("auth.password_change_required");
  });

  it("asks for the login of the local account, not of the identity provider, when SSO is served", async () => {
    api.getConfig.mockReturnValue({ features: { sso_enabled: true } });
    api.post.mockReset();
    api.post.mockResolvedValueOnce({ csrf_token: "L" });
    router.redirect.mockClear();
    bootstrap.Modal.getOrCreateInstance.mockClear();

    await onPasswordChangeRequired();

    expect(router.redirect).not.toHaveBeenCalled();
    expect(bootstrap.Modal.getOrCreateInstance).toHaveBeenCalledWith(document.getElementById("login-modal"));
    expect(document.getElementById("login-error").textContent).toBe("auth.password_change_required");
  });

  it("does not leave for the identity provider while that login is asked for, until the modal closes", async () => {
    api.getConfig.mockReturnValue({ login_required: true, features: { sso_enabled: true } });
    api.post.mockReset();
    let answerLogout;
    api.post.mockReturnValueOnce(new Promise(resolve => { answerLogout = resolve; }));
    router.redirect.mockClear();

    const asked = onPasswordChangeRequired();
    // Another request of the page may be refused while the logout is still in flight.
    promptLogin();
    answerLogout({ csrf_token: "L" });
    await asked;
    // With login.required the page re-runs its route for the guest, which asks for a login.
    promptLogin();

    expect(router.redirect).not.toHaveBeenCalled();
    document.getElementById("login-modal").dispatchEvent(new Event("hidden.bs.modal"));
    promptLogin();
    expect(router.redirect).toHaveBeenCalledTimes(1);
  });
});

// Kept last: vi.resetModules() below must not disturb the statically imported suites above.
describe("localizePasswordError (positional substitution)", () => {
  it("substitutes min_length into the localized password-length message", async () => {
    vi.resetModules(); // fresh, seedable i18n singleton (api/router stay mocked via vi.mock)
    const i18n = await import("../../../../main/webapp/themes/bootstrap/assets/i18n.js");
    installFetch(async () => jsonResponse({ "profile.error_password_length": "Minimum {0} characters" }));
    Object.defineProperty(navigator, "language", { value: "en", configurable: true });
    await i18n.init();
    const freshAuth = await import("../../../../main/webapp/themes/bootstrap/assets/auth.js");

    const msg = freshAuth.localizePasswordError({
      details: { reason: "errors.password_length", min_length: 8 },
    });
    expect(msg).toContain("8");

    vi.unstubAllGlobals();
  });
});

describe("isCsrfRefusal", () => {
  it("is true for a 403 forbidden without a reason", () => {
    expect(isCsrfRefusal({ httpStatus: 403, code: "forbidden" })).toBe(true);
  });

  it.each([
    ["another status", { httpStatus: 400, code: "forbidden" }],
    ["another code", { httpStatus: 403, code: "password_change_required" }],
    ["a refusal that names its reason", { httpStatus: 403, code: "forbidden", details: { reason: "chat_not_permitted" } }],
    ["no error", undefined],
  ])("is false for %s", (_name, err) => {
    expect(isCsrfRefusal(err)).toBe(false);
  });
});
