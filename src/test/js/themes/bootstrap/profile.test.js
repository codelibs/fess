// SPDX-License-Identifier: Apache-2.0
// Behavioural tests for the profile / password-change view. api.js and
// router.js are mocked (router.js carries module state; api.post is driven per
// test). localizePasswordError moved to auth.js; its tests live in auth.test.js.

import { describe, it, expect, beforeEach, afterEach, vi } from "vitest";
import { resetDom } from "../../helpers/dom.js";

// vi.mock is hoisted, so the paths must be string literals (not the consts below).
vi.mock("../../../../main/webapp/themes/bootstrap/assets/api.js", () => ({
  post: vi.fn(), get: vi.fn(), del: vi.fn(), getConfig: vi.fn(), setCsrfToken: vi.fn(),
}));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/router.js", () => ({ navigate: vi.fn() }));
vi.mock("../../../../main/webapp/themes/bootstrap/assets/auth.js", async (importOriginal) => ({
  ...(await importOriginal()),
  getCurrentUser: vi.fn(),
  promptLogin: vi.fn(),
  endSession: vi.fn(),
}));

import * as api from "../../../../main/webapp/themes/bootstrap/assets/api.js";
import * as router from "../../../../main/webapp/themes/bootstrap/assets/router.js";
import * as auth from "../../../../main/webapp/themes/bootstrap/assets/auth.js";
import { attach } from "../../../../main/webapp/themes/bootstrap/assets/profile.js";

beforeEach(() => {
  resetDom();
  api.post.mockReset();
  api.get.mockReset();
  api.del.mockReset();
  api.getConfig.mockReset();
  api.setCsrfToken.mockReset();
  router.navigate.mockReset();
  auth.getCurrentUser.mockReset().mockReturnValue({ name: "Al", editable: true });
  auth.promptLogin.mockReset();
  auth.endSession.mockReset().mockResolvedValue(undefined);
});
afterEach(() => {
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

// ---------------------------------------------------------------------------
// attach(): DOM scaffold.
// ---------------------------------------------------------------------------

// Mount the #profile-view container and run attach(); shared by both attach blocks.
const mountProfile = () => {
  document.body.innerHTML = '<div id="profile-view"></div>';
  attach();
};

describe("attach (structure)", () => {
  it("does nothing (and does not throw) when #profile-view is absent", () => {
    expect(() => attach()).not.toThrow();
    expect(document.getElementById("password-form")).toBeNull();
  });

  it("renders the password-change form scaffold with the expected controls", () => {
    mountProfile();

    expect(document.getElementById("password-form")).not.toBeNull();

    const pwInputs = document.querySelectorAll('#password-form input[type="password"]');
    expect(pwInputs.length).toBe(3);
    expect(document.getElementById("old-password")).not.toBeNull();
    expect(document.getElementById("new-password").getAttribute("minlength")).toBe("8");
    expect(document.getElementById("confirm-password")).not.toBeNull();

    expect(document.querySelector('#password-form button[type="submit"]')).not.toBeNull();
    expect(document.querySelector("#password-form a.btn-secondary").getAttribute("href")).toBe("./");

    expect(document.getElementById("profile-error").classList.contains("d-none")).toBe(true);
    expect(document.getElementById("profile-success").classList.contains("d-none")).toBe(true);
  });
});

describe("attach (who may change a password)", () => {
  it("asks a guest to log in instead of showing the form", () => {
    auth.getCurrentUser.mockReturnValue(null);
    mountProfile();
    expect(document.getElementById("password-form")).toBeNull();
    expect(document.querySelector("#profile-view .alert").textContent).toBe("flash.login_required");
    expect(auth.promptLogin).toHaveBeenCalledTimes(1);
  });

  it("sends a user whose password is managed elsewhere back home", () => {
    auth.getCurrentUser.mockReturnValue({ name: "ldap", editable: false });
    mountProfile();
    expect(document.getElementById("password-form")).toBeNull();
    expect(router.navigate).toHaveBeenCalledWith("./", { replace: true });
    expect(auth.promptLogin).not.toHaveBeenCalled();
  });
});

// ---------------------------------------------------------------------------
// attach(): form-submit flows. The submit handler is async, so post-dispatch
// assertions flush via vi.waitFor / fake-timer advance.
// ---------------------------------------------------------------------------
describe("attach (submit)", () => {
  const setPasswords = (oldP, newP, confP) => {
    document.getElementById("old-password").value = oldP;
    document.getElementById("new-password").value = newP;
    document.getElementById("confirm-password").value = confP;
  };
  const submitForm = () =>
    document
      .getElementById("password-form")
      .dispatchEvent(new Event("submit", { cancelable: true, bubbles: true }));

  it("shows a mismatch error and never calls the API when new != confirm", () => {
    mountProfile();
    setPasswords("current", "aaaaaaaa", "bbbbbbbb");

    submitForm();

    const err = document.getElementById("profile-error");
    expect(err.classList.contains("d-none")).toBe(false);
    expect(err.textContent).toBe("profile.error_mismatch");
    expect(api.post).not.toHaveBeenCalled();
  });

  it("on success shows the success alert and resets the form", async () => {
    api.post.mockResolvedValue({});
    mountProfile();
    setPasswords("current", "newpass1", "newpass1");

    submitForm();

    const ok = document.getElementById("profile-success");
    await vi.waitFor(() => expect(ok.classList.contains("d-none")).toBe(false));
    expect(ok.textContent).toBe("profile.success");
    expect(api.post).toHaveBeenCalledTimes(1);
    expect(document.getElementById("new-password").value).toBe(""); // form.reset()
  });

  it("after a re_login_required success ends the session and asks for a login, keeping the message", async () => {
    api.post.mockResolvedValue({ re_login_required: true });
    mountProfile();
    setPasswords("current", "newpass1", "newpass1");

    submitForm();

    await vi.waitFor(() => expect(auth.promptLogin).toHaveBeenCalledTimes(1));
    expect(auth.endSession).toHaveBeenCalledTimes(1);
    expect(document.getElementById("profile-success").textContent).toBe("profile.success");
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it("treats a 401 without a reason as an ended session", async () => {
    api.post.mockRejectedValue({ code: "auth_required" });
    mountProfile();
    setPasswords("current", "newpass1", "newpass1");

    submitForm();

    await vi.waitFor(() => expect(auth.promptLogin).toHaveBeenCalledTimes(1));
    expect(auth.endSession).toHaveBeenCalledTimes(1);
    expect(document.getElementById("profile-error").textContent).toBe("flash.login_required");
  });

  it("treats the 403 of the CSRF token of an ended session as an ended session", async () => {
    api.post.mockRejectedValue({ code: "forbidden", httpStatus: 403 });
    api.get.mockResolvedValue({ authenticated: false });
    mountProfile();
    setPasswords("current", "newpass1", "newpass1");

    submitForm();

    await vi.waitFor(() => expect(auth.promptLogin).toHaveBeenCalledTimes(1));
    expect(api.get).toHaveBeenCalledWith("/auth/me");
    expect(auth.endSession).toHaveBeenCalledTimes(1);
    expect(document.getElementById("profile-error").textContent).toBe("flash.login_required");
  });

  it("keeps the session when a 403 comes while the user is still signed in", async () => {
    api.post.mockRejectedValue({ code: "forbidden", httpStatus: 403 });
    api.get.mockResolvedValue({ authenticated: true, user: { name: "Al" } });
    mountProfile();
    setPasswords("current", "newpass1", "newpass1");

    submitForm();

    const err = document.getElementById("profile-error");
    await vi.waitFor(() => expect(err.classList.contains("d-none")).toBe(false));
    expect(err.textContent).toBe("error.server");
    expect(auth.endSession).not.toHaveBeenCalled();
    expect(auth.promptLogin).not.toHaveBeenCalled();
  });

  // The same user logged in again in another tab, so the token of this page is stale.
  const staleToken = (signedInUserId, me = {}) => {
    auth.getCurrentUser.mockReturnValue({ name: "Al", user_id: "al", editable: true });
    api.post.mockRejectedValueOnce({ code: "forbidden", httpStatus: 403 }).mockResolvedValue({});
    api.get.mockImplementation(async (path) => path === "/ui/config"
      ? { csrf_token: "new-token" }
      : { authenticated: true, ...me, user: { user_id: signedInUserId } });
    mountProfile();
    setPasswords("current", "newpass1", "newpass1");
    submitForm();
  };

  it("sends the password again with a new token when the token of the same user went stale", async () => {
    staleToken("al");

    const ok = document.getElementById("profile-success");
    await vi.waitFor(() => expect(ok.textContent).toBe("profile.success"));
    expect(api.setCsrfToken).toHaveBeenCalledWith("new-token");
    expect(api.post).toHaveBeenCalledTimes(2);
  });

  it("does not repeat a write refused for another reason than the token", async () => {
    auth.getCurrentUser.mockReturnValue({ name: "Al", user_id: "al", editable: true });
    api.post.mockRejectedValue({ code: "password_change_required", httpStatus: 403 });
    api.get.mockResolvedValue({ authenticated: true, user: { user_id: "al" } });
    mountProfile();
    setPasswords("current", "newpass1", "newpass1");

    submitForm();

    const err = document.getElementById("profile-error");
    await vi.waitFor(() => expect(err.classList.contains("d-none")).toBe(false));
    expect(api.post).toHaveBeenCalledTimes(1);
  });

  it("does not send the password again when another user is signed in now", async () => {
    staleToken("bo");

    const err = document.getElementById("profile-error");
    await vi.waitFor(() => expect(err.textContent).toBe("error.server"));
    expect(api.post).toHaveBeenCalledTimes(1);
    expect(api.setCsrfToken).not.toHaveBeenCalled();
  });

  it("sends the password again also while the user has to change it", async () => {
    staleToken("al", { password_change_required: true });

    const ok = document.getElementById("profile-success");
    await vi.waitFor(() => expect(ok.textContent).toBe("profile.success"));
    expect(api.post).toHaveBeenCalledTimes(2);
  });

  it("keeps the session when only the current password is wrong", async () => {
    api.post.mockRejectedValue({ code: "auth_required", details: { reason: "invalid_current_password" } });
    mountProfile();
    setPasswords("wrong", "newpass1", "newpass1");

    submitForm();

    const err = document.getElementById("profile-error");
    await vi.waitFor(() => expect(err.classList.contains("d-none")).toBe(false));
    expect(err.textContent).toBe("profile.error_wrong_current");
    expect(auth.endSession).not.toHaveBeenCalled();
    expect(auth.promptLogin).not.toHaveBeenCalled();
  });

  it("says that the change is not accepted during a rebuild and keeps the session", async () => {
    api.post.mockRejectedValue({ name: "ApiError", code: "service_unavailable", httpStatus: 503, details: { reason: "rebuild_in_progress" } });
    mountProfile();
    setPasswords("current", "newpass1", "newpass1");

    submitForm();

    const err = document.getElementById("profile-error");
    await vi.waitFor(() => expect(err.classList.contains("d-none")).toBe(false));
    expect(err.textContent).toBe("error.rebuild_in_progress");
    expect(auth.endSession).not.toHaveBeenCalled();
    expect(auth.promptLogin).not.toHaveBeenCalled();
    expect(api.post).toHaveBeenCalledTimes(1);
  });

  it("shows the localized API error when the request rejects", async () => {
    api.post.mockRejectedValue({ code: "RATE_LIMITED" });
    mountProfile();
    setPasswords("current", "newpass1", "newpass1");

    submitForm();

    const err = document.getElementById("profile-error");
    await vi.waitFor(() => expect(err.classList.contains("d-none")).toBe(false));
    expect(err.textContent).toBe("auth.error_rate_limited");
    expect(router.navigate).not.toHaveBeenCalled();
  });
});

// ---------------------------------------------------------------------------
// Passkeys section.
// ---------------------------------------------------------------------------
describe("passkey section", () => {
  const flush = () => new Promise((r) => setTimeout(r));
  const LIST = {
    can_register: true,
    passkeys: [
      { id: "AQ", label: "<img src=x onerror=alert(1)>", created_at: 1700000000000, last_used_at: null },
      { id: "Ag", label: "Work laptop", created_at: 1700000000000, last_used_at: 1700003600000 },
    ],
  };
  let create;

  beforeEach(() => {
    api.getConfig.mockReturnValue({ features: { passkey_enabled: true } });
    api.get.mockResolvedValue(LIST);
    create = vi.fn();
    vi.stubGlobal("PublicKeyCredential", function PublicKeyCredential() {});
    Object.defineProperty(navigator, "credentials", { value: { create }, configurable: true });
  });
  afterEach(() => {
    delete navigator.credentials;
  });

  const mountAndLoad = async () => {
    mountProfile();
    await flush();
  };
  const submitPasskeyForm = (label, password) => {
    document.getElementById("passkey-label").value = label;
    document.getElementById("passkey-current-password").value = password;
    document.getElementById("passkey-form").dispatchEvent(new Event("submit", { cancelable: true, bubbles: true }));
  };

  it("renders no section when passkeys are disabled", async () => {
    api.getConfig.mockReturnValue({ features: { passkey_enabled: false } });
    await mountAndLoad();
    expect(document.getElementById("passkey-card")).toBeNull();
    expect(api.get).not.toHaveBeenCalled();
  });

  it("lists passkeys with label as text, never as markup", async () => {
    await mountAndLoad();
    const items = document.querySelectorAll("#passkey-list li");
    expect(items.length).toBe(2);
    expect(document.getElementById("passkey-card").classList.contains("d-none")).toBe(false);
    expect(items[0].querySelector(".fw-bold").textContent).toBe("<img src=x onerror=alert(1)>");
    expect(document.querySelector("#passkey-list img")).toBeNull();
    // i18n is empty in the tests, so t() returns the keys: created and last-used are both shown.
    expect(items[0].querySelector("small").textContent).toBe("profile.passkey_created / profile.passkey_last_used");
    expect(document.getElementById("passkey-form").classList.contains("d-none")).toBe(false);
  });

  it("hides the registration form when the session cannot register", async () => {
    api.get.mockResolvedValue({ can_register: false, passkeys: LIST.passkeys });
    await mountAndLoad();
    expect(document.getElementById("passkey-form").classList.contains("d-none")).toBe(true);
    expect(document.querySelectorAll("#passkey-list li").length).toBe(2);
  });

  it("hides the whole section for a session with no passkeys that cannot register", async () => {
    api.get.mockResolvedValue({ can_register: false, passkeys: [] });
    await mountAndLoad();
    expect(document.getElementById("passkey-card").classList.contains("d-none")).toBe(true);
  });

  it("hides the registration form when the browser has no PublicKeyCredential", async () => {
    vi.stubGlobal("PublicKeyCredential", undefined);
    await mountAndLoad();
    expect(document.getElementById("passkey-form").classList.contains("d-none")).toBe(true);
  });

  it("registers: options with the password, credentials.create, verify with label and credential, then reloads", async () => {
    api.post.mockImplementation(async (path) =>
      path === "/auth/passkey/register/options"
        ? { status: 0, challenge: "AQI", rp: { id: "example.com", name: "Fess" }, user: { id: "AwQ", name: "al", displayName: "al" }, excludeCredentials: [] }
        : { passkey: { id: "AQ" } });
    create.mockResolvedValue({
      id: "AQ", rawId: new Uint8Array([1]).buffer, type: "public-key",
      response: { clientDataJSON: new Uint8Array([2]).buffer, attestationObject: new Uint8Array([3]).buffer, getTransports: () => ["internal"] },
      getClientExtensionResults: () => ({}),
    });
    await mountAndLoad();

    submitPasskeyForm("  My phone ", "secret");
    await flush();

    expect(api.post.mock.calls[0]).toEqual(["/auth/passkey/register/options", { current_password: "secret" }]);
    expect(Array.from(new Uint8Array(create.mock.calls[0][0].publicKey.user.id))).toEqual([3, 4]);
    expect(api.post.mock.calls[1][0]).toBe("/auth/passkey/register/verify");
    expect(api.post.mock.calls[1][1].label).toBe("My phone");
    expect(api.post.mock.calls[1][1].credential.response).toEqual({ clientDataJSON: "Ag", attestationObject: "Aw", transports: ["internal"] });
    expect(document.getElementById("passkey-success").textContent).toBe("profile.passkey_registered");
    expect(api.get).toHaveBeenCalledTimes(2); // reloaded
    expect(document.getElementById("passkey-current-password").value).toBe(""); // password not kept
  });

  it("tells a wrong current password without asking the browser or ending the session", async () => {
    api.post.mockRejectedValue({ name: "ApiError", code: "auth_required", httpStatus: 401, details: { reason: "invalid_current_password" } });
    await mountAndLoad();

    submitPasskeyForm("My phone", "wrong");
    await flush();

    expect(create).not.toHaveBeenCalled();
    expect(document.getElementById("passkey-error").textContent).toBe("profile.error_wrong_current");
    expect(auth.endSession).not.toHaveBeenCalled();
  });

  it("treats a 401 without a reason as an ended session", async () => {
    api.post.mockRejectedValue({ name: "ApiError", code: "auth_required", httpStatus: 401 });
    await mountAndLoad();

    submitPasskeyForm("My phone", "secret");
    await flush();

    expect(auth.endSession).toHaveBeenCalledTimes(1);
    expect(auth.promptLogin).toHaveBeenCalledTimes(1);
  });

  it("treats the 403 of the CSRF token of an ended session as an ended session", async () => {
    api.post.mockRejectedValue({ name: "ApiError", code: "forbidden", httpStatus: 403 });
    await mountAndLoad();
    api.get.mockReset().mockResolvedValue({ authenticated: false });

    submitPasskeyForm("My phone", "secret");
    await flush();

    expect(api.get).toHaveBeenCalledWith("/auth/me");
    expect(auth.endSession).toHaveBeenCalledTimes(1);
    expect(auth.promptLogin).toHaveBeenCalledTimes(1);
    expect(document.getElementById("passkey-error").classList.contains("d-none")).toBe(true);
  });

  it("shows the error of a 403 while the user is still signed in", async () => {
    api.post.mockRejectedValue({ name: "ApiError", code: "forbidden", httpStatus: 403 });
    await mountAndLoad();
    api.get.mockReset().mockResolvedValue({ authenticated: true, user: { name: "Al" } });

    submitPasskeyForm("My phone", "secret");
    await flush();

    expect(auth.endSession).not.toHaveBeenCalled();
    expect(auth.promptLogin).not.toHaveBeenCalled();
    expect(document.getElementById("passkey-error").textContent).toBe("error.server");
  });

  it("says that the passkey operation did not complete when the user dismisses the browser prompt", async () => {
    api.post.mockResolvedValue({ challenge: "AQI", user: { id: "AwQ" } });
    create.mockRejectedValue(Object.assign(new Error("cancelled"), { name: "NotAllowedError" }));
    await mountAndLoad();

    submitPasskeyForm("My phone", "secret");
    await flush();

    expect(api.post).toHaveBeenCalledTimes(1);
    expect(document.getElementById("passkey-error").classList.contains("d-none")).toBe(false);
    expect(document.getElementById("passkey-error").textContent).toBe("auth.passkey_not_completed");
    expect(document.getElementById("passkey-success").classList.contains("d-none")).toBe(true);
  });

  it("clears the current password when the registration fails", async () => {
    api.post.mockRejectedValue({ name: "ApiError", code: "auth_required", httpStatus: 401, details: { reason: "invalid_current_password" } });
    await mountAndLoad();

    submitPasskeyForm("My phone", "wrong");
    await flush();

    expect(document.getElementById("passkey-current-password").value).toBe("");
  });

  it("clears the current password when the user dismisses the browser prompt", async () => {
    api.post.mockResolvedValue({ challenge: "AQI", user: { id: "AwQ" } });
    create.mockRejectedValue(Object.assign(new Error("cancelled"), { name: "NotAllowedError" }));
    await mountAndLoad();

    submitPasskeyForm("My phone", "secret");
    await flush();

    expect(document.getElementById("passkey-current-password").value).toBe("");
  });

  it("tells that a name of spaces only is missing, without calling the server", async () => {
    await mountAndLoad();
    const labelInput = document.getElementById("passkey-label");
    const invalid = vi.fn();
    labelInput.addEventListener("invalid", invalid);

    submitPasskeyForm("   ", "secret");
    await flush();

    expect(api.post).not.toHaveBeenCalled();
    expect(labelInput.value).toBe("");
    expect(invalid).toHaveBeenCalledTimes(1);
    expect(document.activeElement).toBe(labelInput);
    // the password is kept: nothing was sent yet
    expect(document.getElementById("passkey-current-password").value).toBe("secret");
  });

  it("tells a refused name or the passkey limit as a failed registration", async () => {
    for (const reason of ["label_invalid_characters", "too_many_passkeys"]) {
      api.post.mockReset();
      api.post.mockRejectedValue({ name: "ApiError", code: "invalid_request", httpStatus: 400, details: { reason } });
      await mountAndLoad();

      submitPasskeyForm("My phone", "secret");
      await flush();

      expect(document.getElementById("passkey-error").textContent).toBe("profile.passkey_error_register");
    }
  });

  it("shows a registration failure when the authenticator refuses", async () => {
    api.post.mockResolvedValue({ challenge: "AQI", user: { id: "AwQ" } });
    create.mockRejectedValue(Object.assign(new Error("already registered"), { name: "InvalidStateError" }));
    await mountAndLoad();

    submitPasskeyForm("My phone", "secret");
    await flush();

    expect(document.getElementById("passkey-error").textContent).toBe("profile.passkey_error_register");
  });

  it("deletes after a confirmation, and not when the confirmation is declined", async () => {
    api.del.mockResolvedValue({ ok: true });
    await mountAndLoad();
    const button = () => document.querySelectorAll("#passkey-list li button")[1];

    vi.stubGlobal("confirm", vi.fn().mockReturnValue(false));
    button().click();
    await flush();
    expect(api.del).not.toHaveBeenCalled();

    vi.stubGlobal("confirm", vi.fn().mockReturnValue(true));
    button().click();
    await flush();
    expect(window.confirm).toHaveBeenCalledWith("profile.passkey_delete_confirm");
    expect(api.del).toHaveBeenCalledWith("/auth/passkey/Ag");
    expect(document.getElementById("passkey-success").textContent).toBe("profile.passkey_deleted");
    expect(api.get).toHaveBeenCalledTimes(2);
  });

  const REBUILD = { name: "ApiError", code: "service_unavailable", httpStatus: 503, details: { reason: "rebuild_in_progress" } };

  it("says that a registration is not accepted during a rebuild, without asking the browser", async () => {
    api.post.mockRejectedValue(REBUILD);
    await mountAndLoad();

    submitPasskeyForm("My phone", "secret");
    await flush();

    expect(create).not.toHaveBeenCalled();
    expect(document.getElementById("passkey-error").textContent).toBe("error.rebuild_in_progress");
    expect(auth.endSession).not.toHaveBeenCalled();
  });

  it("says so too when the rebuild starts before the verification", async () => {
    api.post.mockImplementation(async (path) => {
      if (path === "/auth/passkey/register/options") return { challenge: "AQI", user: { id: "AwQ" } };
      throw REBUILD;
    });
    create.mockResolvedValue({
      id: "AQ", rawId: new Uint8Array([1]).buffer, type: "public-key",
      response: { clientDataJSON: new Uint8Array([2]).buffer, attestationObject: new Uint8Array([3]).buffer },
      getClientExtensionResults: () => ({}),
    });
    await mountAndLoad();

    submitPasskeyForm("My phone", "secret");
    await flush();

    expect(api.post).toHaveBeenCalledTimes(2);
    expect(document.getElementById("passkey-error").textContent).toBe("error.rebuild_in_progress");
    expect(document.getElementById("passkey-success").classList.contains("d-none")).toBe(true);
  });

  it("says that a deletion is not accepted during a rebuild and keeps the passkey listed", async () => {
    api.del.mockRejectedValue(REBUILD);
    vi.stubGlobal("confirm", vi.fn(() => true));
    await mountAndLoad();

    document.querySelector("#passkey-list li button").click();
    await flush();

    expect(document.getElementById("passkey-error").textContent).toBe("error.rebuild_in_progress");
    expect(document.getElementById("passkey-error").classList.contains("d-none")).toBe(false);
    expect(document.querySelectorAll("#passkey-list li").length).toBe(2);
    expect(auth.endSession).not.toHaveBeenCalled();
  });

  it("deletes with a new token when the token of the same user went stale", async () => {
    auth.getCurrentUser.mockReturnValue({ name: "Al", user_id: "al", editable: true });
    api.get.mockImplementation(async (path) => {
      if (path === "/ui/config") return { csrf_token: "new-token" };
      return path === "/auth/me" ? { authenticated: true, user: { user_id: "al" } } : LIST;
    });
    api.del.mockRejectedValueOnce({ code: "forbidden", httpStatus: 403 }).mockResolvedValue({});
    vi.stubGlobal("confirm", vi.fn(() => true));
    await mountAndLoad();

    document.querySelector("#passkey-list li button").click();

    const ok = document.getElementById("passkey-success");
    await vi.waitFor(() => expect(ok.textContent).toBe("profile.passkey_deleted"));
    expect(api.del).toHaveBeenCalledTimes(2);
    expect(api.setCsrfToken).toHaveBeenCalledWith("new-token");
  });

  it("does not delete again while the user has to change the password", async () => {
    auth.getCurrentUser.mockReturnValue({ name: "Al", user_id: "al", editable: true });
    api.get.mockImplementation(async (path) => {
      if (path === "/ui/config") return { csrf_token: "new-token" };
      return path === "/auth/me" ? { authenticated: true, password_change_required: true, user: { user_id: "al" } } : LIST;
    });
    api.del.mockRejectedValue({ code: "forbidden", httpStatus: 403 });
    vi.stubGlobal("confirm", vi.fn(() => true));
    await mountAndLoad();

    document.querySelector("#passkey-list li button").click();

    const err = document.getElementById("passkey-error");
    await vi.waitFor(() => expect(err.classList.contains("d-none")).toBe(false));
    expect(api.del).toHaveBeenCalledTimes(1);
    expect(api.setCsrfToken).not.toHaveBeenCalled();
    expect(auth.endSession).not.toHaveBeenCalled();
  });

  it("names each Delete button after its passkey, so a screen reader can tell them apart", async () => {
    await mountAndLoad();
    const buttons = Array.from(document.querySelectorAll("#passkey-list li button"));
    const names = buttons.map((b) => b.getAttribute("aria-labelledby").split(" ").map((id) => document.getElementById(id).textContent).join(" "));
    expect(names).toEqual(["profile.passkey_delete <img src=x onerror=alert(1)>", "profile.passkey_delete Work laptop"]);
    expect(new Set(buttons.map((b) => b.id)).size).toBe(2);
  });

  it("keeps the Delete label on one line when the line is narrow (no shrinking, no wrapping)", async () => {
    await mountAndLoad();
    for (const b of document.querySelectorAll("#passkey-list li button")) {
      expect(b.classList.contains("flex-shrink-0")).toBe(true);
      expect(b.classList.contains("text-nowrap")).toBe(true);
    }
  });

  it("gives the focus back to the Register button after a registration took it away", async () => {
    api.post.mockImplementation(async (path) =>
      path === "/auth/passkey/register/options" ? { challenge: "AQI", user: { id: "AwQ" }, excludeCredentials: [] } : { passkey: { id: "AQ" } });
    create.mockImplementation(async () => {
      // the button was disabled for the request and the browser dropped the focus (jsdom keeps it on a disabled control, so take it away)
      const stray = document.createElement("button");
      document.body.appendChild(stray);
      stray.focus();
      stray.remove();
      expect(document.activeElement).toBe(document.body);
      return { id: "AQ", rawId: new Uint8Array([1]).buffer, type: "public-key", response: { clientDataJSON: new Uint8Array([2]).buffer, attestationObject: new Uint8Array([3]).buffer }, getClientExtensionResults: () => ({}) };
    });
    await mountAndLoad();
    const add = document.querySelector("#passkey-form button[type=submit]");
    add.focus();

    submitPasskeyForm("My phone", "secret");
    await flush();

    expect(document.activeElement).toBe(add);
  });

  it("does not take the focus from a dialog that opened because the session had ended", async () => {
    api.post.mockRejectedValue({ name: "ApiError", code: "auth_required", httpStatus: 401 });
    await mountAndLoad();
    const dialog = document.createElement("div");
    dialog.className = "modal show";
    const field = document.createElement("input");
    dialog.appendChild(field);
    document.body.appendChild(dialog);
    auth.promptLogin.mockImplementation(() => {});   // the real one opens the dialog; the focus moves into it a moment later

    submitPasskeyForm("My phone", "secret");
    await flush();

    expect(document.activeElement).not.toBe(document.querySelector("#passkey-form button[type=submit]"));
    dialog.remove();
  });

  it("keeps the focus inside the card after a deletion removed the pressed button", async () => {
    api.del.mockResolvedValue({ ok: true });
    vi.stubGlobal("confirm", vi.fn().mockReturnValue(true));
    await mountAndLoad();
    const first = document.querySelectorAll("#passkey-list li button")[0];
    first.focus();
    api.get.mockResolvedValue({ can_register: true, passkeys: [LIST.passkeys[1]] });

    first.click();
    await flush();

    const rest = document.querySelectorAll("#passkey-list li button");
    expect(rest.length).toBe(1);
    expect(document.activeElement).toBe(rest[0]);
  });

  it("falls back to the name field when the last passkey was deleted and registration is possible", async () => {
    api.del.mockResolvedValue({ ok: true });
    vi.stubGlobal("confirm", vi.fn().mockReturnValue(true));
    api.get.mockResolvedValue({ can_register: true, passkeys: [LIST.passkeys[0]] });
    await mountAndLoad();
    const only = document.querySelector("#passkey-list li button");
    only.focus();
    api.get.mockResolvedValue({ can_register: true, passkeys: [] });

    only.click();
    await flush();

    expect(document.activeElement).toBe(document.getElementById("passkey-label"));
  });
});
